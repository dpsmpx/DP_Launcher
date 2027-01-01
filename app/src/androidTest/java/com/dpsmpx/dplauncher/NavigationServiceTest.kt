// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.Manifest
import android.app.UiAutomation
import android.app.KeyguardManager
import android.os.PowerManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import org.junit.Assume.assumeTrue
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Point
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.view.InputDevice
import android.view.MotionEvent
import android.graphics.Rect
import com.dpsmpx.dplauncher.core.NavEdge
import com.dpsmpx.dplauncher.core.NavigationAvailability
import com.dpsmpx.dplauncher.core.NavAction
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationServiceTest{
    @Test fun installedServiceIsPermissionProtectedAndDoesNotRequestContent(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val component=ComponentName(context,NavigationGestureService::class.java)
        @Suppress("DEPRECATION")
        val info=context.packageManager.getServiceInfo(component,PackageManager.GET_META_DATA)
        assertEquals(Manifest.permission.BIND_ACCESSIBILITY_SERVICE,info.permission)
        assertTrue(info.exported)
        val manager=context.getSystemService(AccessibilityManager::class.java)
        val installed=manager.installedAccessibilityServiceList.single{service->
            val declaration=service.resolveInfo.serviceInfo
            declaration.packageName==component.packageName&&declaration.name==component.className
        }
        assertEquals(0,installed.eventTypes)
        assertEquals(0,installed.capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT)
        assertEquals(AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES,installed.capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES)
        assertEquals(0,installed.flags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS)
        assertEquals(0,installed.flags and AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE)
        assertEquals(0,installed.flags and AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS)
    }
    @Test fun disposableEmulatorBindsPausesResumesAndRevokesService(){
        // Only the isolated CI emulator uses shell settings; the shipped app never does.
        assumeTrue(InstrumentationRegistry.getArguments().getString("dpDisposable")=="true")
        assertTrue("Refusing to change accessibility on a physical device",
            Build.HARDWARE in listOf("ranchu","goldfish")||Build.FINGERPRINT.startsWith("generic"))
        val inst=InstrumentationRegistry.getInstrumentation()
        val context=inst.targetContext
        val power=context.getSystemService(PowerManager::class.java)
        val keyguard=context.getSystemService(KeyguardManager::class.java)
        assertTrue("Disposable emulator must start awake and unlocked",
            power.isInteractive&&!keyguard.isKeyguardLocked&&!keyguard.isDeviceSecure)
        val automation=inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        fun shell(command:String):String=ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command))
            .bufferedReader().use{it.readText().trim()}
        // UiAutomationConnection uses Runtime.exec(String), not a shell parser.
        // Component names and colon-separated lists are already single arguments.
        // Shell quotes would be stored literally and prevent Android from binding DP.
        fun read(key:String)=shell("settings --user current get secure "+key)
        fun write(key:String,value:String){
            require(value.matches(Regex("[A-Za-z0-9_.$/:+-]+"))){"Invalid settings token"}
            shell("settings --user current put secure "+key+" "+value)
            assertEquals("Secure setting write failed: "+key,value,read(key))
        }
        fun restore(key:String,value:String){
            if(value=="null"||value.isEmpty())shell("settings --user current delete secure "+key)
            else write(key,value)
        }
        val oldServices=read("enabled_accessibility_services")
        val oldEnabled=read("accessibility_enabled")
        val oldShowIme=read("show_ime_with_hard_keyboard")
        val tileComponent=ComponentName(context,NavigationGestureTile::class.java).flattenToString()
        val tileSpec="custom($tileComponent)"
        val oldTiles=read("sysui_qs_tiles")
        val alreadyAdded=oldTiles.split(',').any{spec->
            spec.startsWith("custom(")&&spec.endsWith(")")&&
                ComponentName.unflattenFromString(spec.removePrefix("custom(").removeSuffix(")"))==
                ComponentName(context,NavigationGestureTile::class.java)
        }
        var tileAdded=false
        val prefs=NavigationPrefs.prefs(context)
        val hadPreference=prefs.contains("enabled")
        val oldPreference=NavigationPrefs.enabled(context)
        val oldWidth=prefs.all["edgeDp"]
        val oldHaptic=prefs.all["haptic"]
        val oldFeedback=prefs.all["feedback"]
        val oldIndicator=prefs.all["indicator"]
        val oldTapThrough=prefs.all["tapThrough"]
        val oldActions=listOf("leftAction","rightAction","bottomMode").associateWith{prefs.all[it]}
        val oldLegacyWidths=listOf("homeWidth","recentsWidth","carouselWidth").associateWith{prefs.all[it]}
        val oldCarousel=prefs.all["carouselEnabled"]
        val serviceComponent=ComponentName(context,NavigationGestureService::class.java)
        val component=serviceComponent.flattenToString()
        fun components(value:String)=value.split(':').filter{ComponentName.unflattenFromString(it)!=null}
        val existing=components(oldServices)
        fun listed()=components(read("enabled_accessibility_services")).any{
            ComponentName.unflattenFromString(it)==serviceComponent
        }
        fun waitFor(label:String,condition:()->Boolean){
            val deadline=SystemClock.elapsedRealtime()+20_000
            do{
                var satisfied=false
                inst.runOnMainSync{satisfied=condition()}
                if(satisfied)return
                SystemClock.sleep(100)
            }while(SystemClock.elapsedRealtime()<deadline)
            android.util.Log.e("DPNavigationTest","Enabled="+read("enabled_accessibility_services")+
                " accessibility="+read("accessibility_enabled")+" connected="+NavigationGestureService.connected+
                " active="+NavigationGestureService.active+" zones="+NavigationGestureService.attachedZoneCount)
            android.util.Log.e("DPNavigationTest",shell("dumpsys accessibility").take(12000))
            fail(label)
        }
        fun setEnabled(value:Boolean){inst.runOnMainSync{NavigationPrefs.setEnabled(context,value)}}
        var screenCycleStarted=false
        var shadeOpened=false
        fun wakeAndDismiss(){
            shell("input keyevent KEYCODE_WAKEUP")
            waitFor("Display must wake"){power.isInteractive}
            shell("wm dismiss-keyguard")
            // Non-secure disposable emulators may still show a swipe-only lock screen.
            if(keyguard.isKeyguardLocked)shell("input keyevent 82")
            waitFor("Non-secure emulator must unlock"){power.isInteractive&&!keyguard.isKeyguardLocked}
        }
        fun launchProbe(){
            var previous:NavigationProbeActivity?=null
            fun start(){
                inst.runOnMainSync{
                    previous=NavigationProbeActivity.instance
                    context.startActivity(Intent(context,NavigationProbeActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                }
            }
            start()
            var recovered=false
            val deadline=SystemClock.elapsedRealtime()+25_000
            do{
                var focused=false
                inst.runOnMainSync{focused=NavigationProbeActivity.instance!=null&&NavigationProbeActivity.instance!==previous&&NavigationProbeActivity.resumed&&NavigationProbeActivity.focused}
                if(focused)return
                if(!recovered&&QaWindows.closeStockLauncherAnr(automation)){
                    recovered=true;SystemClock.sleep(500);start()
                }
                SystemClock.sleep(100)
            }while(SystemClock.elapsedRealtime()<deadline)
            val root=automation.rootInActiveWindow
            try{fail("Fresh probe must be foreground and focused; active package="+root?.packageName+"; external ANR recovery="+recovered)}
            finally{root?.recycle()}
        }
        fun finishProbe(){
            // Background Activity destruction is asynchronous and is not the navigation contract.
            // FLAG_ACTIVITY_CLEAR_TASK on the next launch clears any retained old task.
            inst.runOnMainSync{NavigationProbeActivity.instance?.finish()}
            waitFor("Probe must be finishing or closed"){
                NavigationProbeActivity.instance?.isFinishing!=false
            }
        }
        fun imeVisible(probe:NavigationProbeActivity):Boolean{
            val decor=probe.window.decorView
            if(Build.VERSION.SDK_INT>=30)
                return decor.rootWindowInsets?.isVisible(WindowInsets.Type.ime())==true
            // Before typed insets, adjustResize exposes the keyboard via the visible frame.
            val visible=Rect()
            decor.getWindowVisibleDisplayFrame(visible)
            val size=Point()
            @Suppress("DEPRECATION")
            probe.windowManager.defaultDisplay.getRealSize(size)
            return size.y-visible.bottom>100*probe.resources.displayMetrics.density
        }
        fun zonesFitDisplay(probe:NavigationProbeActivity):Boolean{
            val size=Point()
            @Suppress("DEPRECATION")
            probe.windowManager.defaultDisplay.getRealSize(size)
            val zones=NavigationGestureService.currentZoneBounds()
            val left=zones[NavEdge.LEFT] ?: return false
            val right=zones[NavEdge.RIGHT] ?: return false
            val bottom=zones[NavEdge.BOTTOM] ?: return false
            val visible=Rect()
            probe.window.decorView.getWindowVisibleDisplayFrame(visible)
            val keyboard=imeVisible(probe)
            val bottomPositionValid=bottom.centerY()>size.y/2||
                (keyboard&&android.os.Build.VERSION.SDK_INT<30&&visible.height()>0&&
                    bottom.bottom<=visible.bottom+8*probe.resources.displayMetrics.density&&
                    kotlin.math.abs(bottom.bottom-visible.bottom)<=48*probe.resources.displayMetrics.density)
            return NavigationGestureService.active&&zones.values.all{
                it.width()>0&&it.height()>0&&it.left>=0&&it.top>=0&&it.right<=size.x&&it.bottom<=size.y
            }&&left.centerX()<size.x/2&&right.centerX()>size.x/2&&
                bottomPositionValid&&bottom.left<size.x/2&&bottom.right>size.x/2
        }
        fun swipe(edge:NavEdge,hold:Boolean=false,tap:Boolean=false,cancel:Boolean=false,aboveIme:Boolean=false,bottomFraction:Float=0.5f,sideVerticalDp:Float=0f,returnToEdge:Boolean=false,bottomHorizontalDp:Float=0f,switchTarget:SwitchTarget?=null){
            var bounds:Rect?=null
            waitFor("Touch zone must have a laid-out screen rectangle"){
                val candidate=NavigationGestureService.currentZoneBounds()[edge]?.let{Rect(it)}
                if(candidate!=null&&aboveIme&&edge!=NavEdge.BOTTOM){
                    val visible=Rect()
                    NavigationProbeActivity.instance?.window?.decorView?.getWindowVisibleDisplayFrame(visible)
                    // The landscape keyboard can overlap the strip center. Use
                    // the visible vertical extent, without shifting off our own strip.
                    val top=maxOf(candidate.top,visible.top)
                    val bottom=minOf(candidate.bottom,visible.bottom)
                    if(bottom-top>=4){candidate.top=top;candidate.bottom=bottom}else return@waitFor false
                }
                bounds=candidate
                bounds!=null
            }
            val b=requireNotNull(bounds)
            val x=if(edge==NavEdge.BOTTOM)b.left+b.width()*bottomFraction else b.exactCenterX()
            val y=if(edge==NavEdge.BOTTOM&&!tap)b.bottom-2f else b.exactCenterY()
            val distance=100f*context.resources.displayMetrics.density
            val dx=if(tap)0f else when(edge){
                NavEdge.LEFT->distance;NavEdge.RIGHT->-distance
                NavEdge.BOTTOM->(bottomHorizontalDp*context.resources.displayMetrics.density).coerceIn(2f-x,b.right-2f-x)
            }
            val dy=if(!tap&&edge==NavEdge.BOTTOM)-distance else 0f
            val start=SystemClock.uptimeMillis()
            fun send(action:Int,px:Float,py:Float){
                val event=MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,px,py,0)
                event.source=InputDevice.SOURCE_TOUCHSCREEN
                try{assertTrue("Could not inject probe touch",automation.injectInputEvent(event,true))}
                finally{event.recycle()}
            }
            send(MotionEvent.ACTION_DOWN,x,y)
            if(!tap)for(i in 1..8){
                SystemClock.sleep(16)
                send(MotionEvent.ACTION_MOVE,x+dx*i/8f,y+dy*i/8f)
            }
            var endX=x+dx
            var endY=y+dy
            if(edge!=NavEdge.BOTTOM&&(sideVerticalDp!=0f||returnToEdge)){
                inst.runOnMainSync{
                    assertEquals(context.getString(R.string.nav_feedback_back),NavigationGestureService.currentFeedbackText())
                }
                val size=Point()
                inst.runOnMainSync{
                    @Suppress("DEPRECATION")
                    requireNotNull(NavigationProbeActivity.instance).windowManager.defaultDisplay.getRealSize(size)
                }
                endY=(y+sideVerticalDp*context.resources.displayMetrics.density).coerceIn(2f,size.y-2f)
                for(i in 1..8){
                    SystemClock.sleep(16)
                    send(MotionEvent.ACTION_MOVE,endX,y+(endY-y)*i/8f)
                }
                inst.runOnMainSync{
                    assertEquals("Back hint must survive vertical motion",context.getString(R.string.nav_feedback_back),NavigationGestureService.currentFeedbackText())
                }
                if(returnToEdge){
                    for(i in 1..8){
                        SystemClock.sleep(16)
                        send(MotionEvent.ACTION_MOVE,endX+(x-endX)*i/8f,endY)
                    }
                    endX=x
                    inst.runOnMainSync{assertNull("Returning to the edge must remove the hint",NavigationGestureService.currentFeedbackText())}
                }
            }
            if(edge==NavEdge.BOTTOM&&!tap&&!cancel&&switchTarget==null){
                inst.runOnMainSync{
                    assertTrue("Action hint must appear before release",NavigationGestureService.currentFeedbackText() in listOf(context.getString(R.string.nav_feedback_home),context.getString(R.string.nav_feedback_recents)))
                }
            }
            if(hold){
                var sequenceBefore=0L
                inst.runOnMainSync{sequenceBefore=NavigationGestureService.actionSequence}
                if(switchTarget!=null){
                    waitFor("Held swipe must show the DP switcher"){
                        val panel=NavigationGestureService.currentSwitcher() ?: return@waitFor false
                        val target=panel.findViewWithTag<android.view.View>(switchTarget) ?: return@waitFor false
                        if(!target.isShown||target.width<=0||target.height<=0)return@waitFor false
                        val xy=IntArray(2)
                        target.getLocationOnScreen(xy)
                        endX=xy[0]+target.width/2f
                        endY=xy[1]+target.height/2f
                        true
                    }
                    send(MotionEvent.ACTION_MOVE,endX,endY)
                    waitFor("Target must be highlighted before release"){
                        NavigationGestureService.currentSwitcher()?.release(endX,endY)===switchTarget
                    }
                    inst.runOnMainSync{assertEquals(sequenceBefore,NavigationGestureService.actionSequence)}
                }else if(edge==NavEdge.BOTTOM){
                    waitFor("Stationary finger must display Recents before release"){
                        NavigationGestureService.currentFeedbackText()==context.getString(R.string.nav_feedback_recents)
                    }
                    inst.runOnMainSync{assertEquals(sequenceBefore,NavigationGestureService.actionSequence)}
                }else SystemClock.sleep(420)
            }
            send(if(cancel)MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP,endX,endY)
        }
        try{
            setEnabled(false)
            inst.runOnMainSync{prefs.edit().putBoolean("feedback",true).putBoolean("indicator",true).putBoolean("carouselEnabled",false).putBoolean("tapThrough",false)
                .putInt("homeWidth",120).putInt("recentsWidth",120).putInt("carouselWidth",120)
                .putString("leftAction","BACK").putString("rightAction","BACK").putString("bottomMode","DP").apply()}
            // Emulator hardware keyboards must not suppress the software IME.
            write("show_ime_with_hard_keyboard","1")
            write("enabled_accessibility_services",(existing+component).distinct().joinToString(":"))
            // Android may already set this itself when enabling a component.
            if(read("accessibility_enabled")!="1")write("accessibility_enabled","1")
            waitFor("Android must connect the service without active overlays or tap subscription"){
                NavigationGestureService.availability()==NavigationAvailability.PAUSED&&NavigationGestureService.connected&&!NavigationGestureService.active&&NavigationGestureService.attachedZoneCount==0&&
                    !NavigationGestureService.tapAvailable()&&!NavigationGestureService.tapWindowEventsSubscribed()
            }
            setEnabled(true)
            waitFor("All three real overlay windows must attach"){
                NavigationGestureService.availability()==NavigationAvailability.ACTIVE&&NavigationGestureService.active&&NavigationGestureService.attachedZoneCount==3
            }
            var lostGeneration=0L
            inst.runOnMainSync{
                lostGeneration=NavigationGestureService.zoneGeneration
                assertTrue("Remove a real overlay without changing the user preference",
                    NavigationGestureService.detachZoneForQa(NavEdge.BOTTOM))
            }
            waitFor("Detached overlay must recover without switching navigation off/on"){
                NavigationGestureService.active&&NavigationGestureService.zoneGeneration>lostGeneration&&
                    NavigationGestureService.currentZoneBounds().size==3&&NavigationPrefs.enabled(context)
            }
            // Unrelated changes and haptic feedback must not recreate live windows.
            var generation=0L
            var previousWidth=0
            inst.runOnMainSync{
                generation=NavigationGestureService.zoneGeneration
                prefs.edit().putBoolean("haptic",!prefs.getBoolean("haptic",true)).apply()
                assertEquals(generation,NavigationGestureService.zoneGeneration)
                previousWidth=NavigationPrefs.width(context)
                prefs.edit().putInt("edgeDp",if(previousWidth==24)8 else 24).apply()
            }
            waitFor("Changed edge width must rebuild all three usable zones"){
                NavigationGestureService.active&&NavigationGestureService.zoneGeneration>generation&&
                    NavigationGestureService.zoneBounds[NavEdge.LEFT]?.width()==
                    (NavigationPrefs.width(context)*context.resources.displayMetrics.density+0.5f).toInt()
            }
            inst.runOnMainSync{prefs.edit().putInt("edgeDp",previousWidth).apply()}
            waitFor("Restored edge width must be applied"){
                NavigationGestureService.active&&NavigationGestureService.zoneBounds[NavEdge.LEFT]?.width()==
                    (previousWidth*context.resources.displayMetrics.density+0.5f).toInt()
            }
            // Inject actual touch input into each laid-out accessibility window.
            // Back must finish a real foreground activity, not merely return a recognizer enum.
            launchProbe()
            waitFor("Probe has fully laid-out gesture zones"){
                NavigationGestureService.currentGeometryReady()&&NavigationProbeActivity.instance?.let{zonesFitDisplay(it)}==true
            }
            if(Build.VERSION.SDK_INT>=30){
                // Exercise the real window-insets path with an injected reported mode;
                // do not mutate the emulator's global navigation settings.
                var reportedMode=2
                var desktop=true
                var bars:HomeNavigationBar?=null
                try{
                    inst.runOnMainSync{
                        val probe=requireNotNull(NavigationProbeActivity.instance)
                        bars=HomeNavigationBar(probe,{desktop},{reportedMode})
                        bars!!.resume()
                    }
                    waitFor("HOME policy hides the actual window navigation bar"){
                        NavigationProbeActivity.instance?.window?.decorView?.rootWindowInsets
                            ?.isVisible(WindowInsets.Type.navigationBars())==false
                    }
                    setEnabled(false)
                    waitFor("Pausing DP restores native navigation while HOME remains resumed"){
                        !NavigationGestureService.active&&NavigationProbeActivity.instance?.window
                            ?.decorView?.rootWindowInsets?.isVisible(WindowInsets.Type.navigationBars())==true
                    }
                    setEnabled(true)
                    waitFor("Late readiness reattaches HOME bar policy without recreating the activity"){
                        NavigationGestureService.active&&NavigationProbeActivity.instance?.window
                            ?.decorView?.rootWindowInsets?.isVisible(WindowInsets.Type.navigationBars())==false
                    }
                    inst.runOnMainSync{reportedMode=0;bars!!.sync(force=true)}
                    waitFor("Three-button or unknown mode keeps the native bar visible"){
                        NavigationProbeActivity.instance?.window?.decorView?.rootWindowInsets
                            ?.isVisible(WindowInsets.Type.navigationBars())==true
                    }
                    inst.runOnMainSync{reportedMode=2;bars!!.sync(force=true)}
                    waitFor("Gesture mode reasserts the window hide request"){
                        NavigationProbeActivity.instance?.window?.decorView?.rootWindowInsets
                            ?.isVisible(WindowInsets.Type.navigationBars())==false
                    }
                    inst.runOnMainSync{desktop=false;bars!!.sync()}
                    waitFor("Leaving the DP desktop restores the native bar"){
                        NavigationProbeActivity.instance?.window?.decorView?.rootWindowInsets
                            ?.isVisible(WindowInsets.Type.navigationBars())==true
                    }
                }finally{inst.runOnMainSync{bars?.pause()}}
                waitFor("Probe navigation windows settle after bar test"){
                    NavigationGestureService.currentGeometryReady()&&NavigationProbeActivity.instance?.let{zonesFitDisplay(it)}==true
                }
            }
            var interruptBefore=0L
            inst.runOnMainSync{
                generation=NavigationGestureService.zoneGeneration
                interruptBefore=NavigationGestureService.interruptSequence
                context.getSystemService(AccessibilityManager::class.java).interrupt()
            }
            waitFor("System feedback interruption must reach DP without rebuilding healthy windows"){
                NavigationGestureService.interruptSequence>interruptBefore&&NavigationGestureService.currentGeometryReady()
            }
            inst.runOnMainSync{
                assertEquals("Feedback interruption must preserve input generation",generation,NavigationGestureService.zoneGeneration)
                assertFalse(NavigationGestureService.replayInProgress())
            }
            var cancelledSequence=0L
            inst.runOnMainSync{cancelledSequence=NavigationGestureService.actionSequence}
            swipe(NavEdge.LEFT,cancel=true)
            SystemClock.sleep(200)
            inst.runOnMainSync{
                assertTrue("A cancelled swipe must not navigate",NavigationProbeActivity.resumed)
                assertEquals(cancelledSequence,NavigationGestureService.actionSequence)
                assertEquals(0,requireNotNull(NavigationProbeActivity.instance).clickCount)
            }
            // A legacy false setting must not suppress the standard tap behavior.
            waitFor("Active gestures automatically subscribe to window-state invalidation"){
                NavigationGestureService.tapAvailable()&&NavigationGestureService.tapWindowEventsSubscribed()
            }
            SystemClock.sleep(300)
            val tapCases=listOf(NavEdge.LEFT to 0.5f,NavEdge.RIGHT to 0.5f,
                NavEdge.BOTTOM to 0.1f,NavEdge.BOTTOM to 0.5f,NavEdge.BOTTOM to 0.9f)
            for((index,target) in tapCases.withIndex()){
                val (edge,fraction)=target
                swipe(edge,tap=true,bottomFraction=fraction)
                try{waitFor("Exactly one tap reaches probe under "+edge){
                    NavigationProbeActivity.instance?.clickCount==index+1&&!NavigationGestureService.replayInProgress()
                }}catch(e:AssertionError){
                    var diagnostic=""
                    inst.runOnMainSync{diagnostic=NavigationGestureService.replayDiagnostic()+" clicks="+NavigationProbeActivity.instance?.clickCount}
                    throw AssertionError(e.message+"; "+diagnostic,e)
                }
                inst.runOnMainSync{assertEquals(cancelledSequence,NavigationGestureService.actionSequence)}
            }
            swipe(NavEdge.LEFT,tap=true,cancel=true)
            swipe(NavEdge.RIGHT,tap=true,hold=true)
            swipe(NavEdge.LEFT,sideVerticalDp=-180f,returnToEdge=true)
            SystemClock.sleep(350)
            inst.runOnMainSync{
                assertEquals("Cancelled gestures and long presses must not replay",tapCases.size,requireNotNull(NavigationProbeActivity.instance).clickCount)
                assertEquals(cancelledSequence,NavigationGestureService.actionSequence)
                generation=NavigationGestureService.zoneGeneration
                prefs.edit().remove("tapThrough").apply()
                assertEquals("Removing legacy preference must not rebuild zones",generation,NavigationGestureService.zoneGeneration)
                assertTrue(NavigationGestureService.tapAvailable())
                assertTrue(NavigationGestureService.tapWindowEventsSubscribed())
            }
            swipe(NavEdge.BOTTOM,tap=true)
            waitFor("Default without legacy setting relays exactly one bottom tap"){
                NavigationProbeActivity.instance?.clickCount==tapCases.size+1&&!NavigationGestureService.replayInProgress()
            }
            // The first Back with a visible software keyboard must dismiss only the IME.
            waitFor("Probe keyboard starts hidden"){
                NavigationProbeActivity.instance?.let{!imeVisible(it)}==true
            }
            inst.runOnMainSync{
                val probe=requireNotNull(NavigationProbeActivity.instance)
                probe.editor.requestFocus()
                probe.editor.setText("DP IME")
                probe.getSystemService(InputMethodManager::class.java)
                    .showSoftInput(probe.editor,InputMethodManager.SHOW_IMPLICIT)
            }
            waitFor("A real software keyboard must be visible"){
                NavigationProbeActivity.instance?.let{imeVisible(it)}==true
            }
            var imeSequence=0L
            inst.runOnMainSync{imeSequence=NavigationGestureService.actionSequence}
            swipe(NavEdge.LEFT)
            waitFor("Edge Back must be accepted and dismiss IME without closing the probe"){
                NavigationGestureService.actionSequence>imeSequence&&
                    NavigationGestureService.lastAction==NavAction.BACK&&NavigationGestureService.lastActionAccepted&&
                    NavigationProbeActivity.instance?.let{!it.isFinishing&&!imeVisible(it)&&NavigationProbeActivity.resumed&&it.editor.text.toString()=="DP IME"}==true
            }
            // Vertical travel must not disarm a horizontal Back; returning to
            // the start edge must cancel without navigating or leaving a hint.
            inst.runOnMainSync{cancelledSequence=NavigationGestureService.actionSequence}
            swipe(NavEdge.LEFT,sideVerticalDp=-180f,returnToEdge=true)
            swipe(NavEdge.RIGHT,sideVerticalDp=180f,returnToEdge=true)
            inst.runOnMainSync{
                assertEquals(cancelledSequence,NavigationGestureService.actionSequence)
                assertTrue(NavigationProbeActivity.resumed)
            }
            swipe(NavEdge.LEFT,sideVerticalDp=-180f)
            waitFor("Left-edge Back must finish the probe after moving up"){NavigationProbeActivity.instance==null}
            launchProbe()
            swipe(NavEdge.RIGHT,sideVerticalDp=180f)
            waitFor("Right-edge Back must finish the probe after moving down"){NavigationProbeActivity.instance==null}
            launchProbe()
            inst.runOnMainSync{
                val probe=requireNotNull(NavigationProbeActivity.instance)
                probe.editor.requestFocus()
                probe.editor.setText("Rotation IME")
                probe.editor.setSelection(4)
                probe.getSystemService(InputMethodManager::class.java).showSoftInput(probe.editor,InputMethodManager.SHOW_IMPLICIT)
            }
            waitFor("Software IME must be visible before rotation"){
                NavigationProbeActivity.instance?.let{imeVisible(it)}==true
            }
            var orientation=Configuration.ORIENTATION_UNDEFINED
            inst.runOnMainSync{
                val probe=requireNotNull(NavigationProbeActivity.instance)
                orientation=if(probe.resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE)
                    Configuration.ORIENTATION_PORTRAIT else Configuration.ORIENTATION_LANDSCAPE
                probe.requestedOrientation=if(orientation==Configuration.ORIENTATION_LANDSCAPE)
                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            var rotationReadySince=0L
            try{waitFor("Rotated foreground probe must have valid navigation zones"){
                val valid=NavigationProbeActivity.instance?.let{
                    NavigationProbeActivity.resumed&&NavigationProbeActivity.focused&&
                        it.resources.configuration.orientation==orientation&&zonesFitDisplay(it)&&
                        NavigationGestureService.currentGeometryReady()&&it.editor.text.toString()=="Rotation IME"
                }==true
                val now=SystemClock.elapsedRealtime()
                if(!valid){rotationReadySince=0L;false}
                else{if(rotationReadySince==0L)rotationReadySince=now;now-rotationReadySince>=350L}
            }}finally{
                inst.runOnMainSync{
                    val probe=NavigationProbeActivity.instance
                    android.util.Log.i("DPNavigationTest","rotation expected=$orientation actual=${probe?.resources?.configuration?.orientation} resumed=${NavigationProbeActivity.resumed} focused=${NavigationProbeActivity.focused} textRetained=${probe?.editor?.text?.toString()=="Rotation IME"} fit=${probe?.let{zonesFitDisplay(it)}} ${NavigationGestureService.geometryDiagnostic()}")
                }
            }
            // IME insets can change while the rotated window is settling. Do not
            // infer the outcome of Back from a pre-swipe snapshot of the IME.
            fun rotatedBack(){
                var before=0L
                var downs=0L;var cancels=0L;var generation=0L
                inst.runOnMainSync{
                    before=NavigationGestureService.actionSequence
                    downs=NavigationGestureService.touchDownSequence
                    cancels=NavigationGestureService.touchCancelSequence
                    generation=NavigationGestureService.zoneGeneration
                }
                try{
                    swipe(NavEdge.RIGHT,aboveIme=true)
                    waitFor("Rotated right-edge swipe must dispatch accepted BACK"){
                        NavigationGestureService.actionSequence>before&&
                            NavigationGestureService.lastAction==NavAction.BACK&&NavigationGestureService.lastActionAccepted
                    }
                }finally{
                    inst.runOnMainSync{
                        val visible=Rect()
                        NavigationProbeActivity.instance?.window?.decorView?.getWindowVisibleDisplayFrame(visible)
                        android.util.Log.i("DPNavigationTest","rotated touch downs=${NavigationGestureService.touchDownSequence-downs} cancels=${NavigationGestureService.touchCancelSequence-cancels} edge=${NavigationGestureService.lastTouchEdge} generation=$generation->${NavigationGestureService.zoneGeneration} zones=${NavigationGestureService.currentZoneBounds()} visible=$visible")
                    }
                }
            }
            rotatedBack()
            waitFor("First rotated Back must finish the probe or dismiss IME"){
                val probe=NavigationProbeActivity.instance
                probe==null||probe.isFinishing||(!imeVisible(probe)&&probe.editor.text.toString()=="Rotation IME")
            }
            // Give the Activity transition time to complete before deciding if
            // a second accepted Back is needed. Never retry a rejected gesture.
            SystemClock.sleep(500)
            var needsSecond=false
            inst.runOnMainSync{
                val probe=NavigationProbeActivity.instance
                needsSecond=probe!=null&&!probe.isFinishing
                if(needsSecond){
                    assertEquals("Rotation IME",probe!!.editor.text.toString())
                    assertFalse("First Back must leave IME hidden",imeVisible(probe))
                }
            }
            if(needsSecond)rotatedBack()
            waitFor("Right-edge Back must work after rotation"){NavigationProbeActivity.instance==null}
            launchProbe()
            waitFor("Bottom zone returns to the lower display after IME closes"){
                NavigationProbeActivity.instance?.let{!imeVisible(it)&&zonesFitDisplay(it)}==true
            }
            var sequence=0L
            inst.runOnMainSync{
                val probe=requireNotNull(NavigationProbeActivity.instance)
                val size=Point()
                @Suppress("DEPRECATION")
                probe.windowManager.defaultDisplay.getRealSize(size)
                val bounds=requireNotNull(NavigationGestureService.currentZoneBounds()[NavEdge.BOTTOM])
                assertTrue("Full-width zone must ignore legacy width settings: $bounds / $size",bounds.width()>=size.x*0.9f)
                assertTrue(NavigationGestureService.currentIndicatorVisible())
                val before=NavigationGestureService.zoneGeneration
                prefs.edit().putBoolean("indicator",false).apply()
                assertFalse(NavigationGestureService.currentIndicatorVisible())
                assertEquals("Hiding decoration must not recreate touch windows",before,NavigationGestureService.zoneGeneration)
                assertEquals(bounds,NavigationGestureService.currentZoneBounds()[NavEdge.BOTTOM])
                sequence=NavigationGestureService.actionSequence
            }
            swipe(NavEdge.BOTTOM,bottomFraction=0.04f,bottomHorizontalDp=80f)
            waitFor("Bottom swipe must dispatch accepted HOME"){
                NavigationGestureService.actionSequence>sequence&&NavigationGestureService.lastAction==NavAction.HOME&&NavigationGestureService.lastActionAccepted
            }
            waitFor("Bottom Home must leave the foreground probe"){!NavigationProbeActivity.resumed}
            finishProbe()
            // A held bottom swipe must also leave the foreground task. The precise
            // OEM overview UI is not asserted here; its action classification has JVM tests.
            launchProbe()
            inst.runOnMainSync{sequence=NavigationGestureService.actionSequence}
            swipe(NavEdge.BOTTOM,hold=true,bottomFraction=0.96f,bottomHorizontalDp=-80f)
            waitFor("Held bottom swipe must dispatch accepted RECENTS"){
                NavigationGestureService.actionSequence>sequence&&NavigationGestureService.lastAction==NavAction.RECENTS&&NavigationGestureService.lastActionAccepted
            }
            // Launcher3/Quickstep can keep the card Activity RESUMED behind Overview.
            // Focus loss plus the separately asserted accepted RECENTS is the portable contract.
            waitFor("Recents must take focus from the probe"){!NavigationProbeActivity.focused}
            finishProbe()
            // Confirm Home from the opposite corner as well, while the handle remains invisible.
            launchProbe()
            inst.runOnMainSync{sequence=NavigationGestureService.actionSequence;assertFalse(NavigationGestureService.currentIndicatorVisible())}
            swipe(NavEdge.BOTTOM,bottomFraction=0.96f)
            waitFor("Rightmost bottom Home must dispatch accepted HOME"){
                NavigationGestureService.actionSequence>sequence&&NavigationGestureService.lastAction==NavAction.HOME&&NavigationGestureService.lastActionAccepted
            }
            waitFor("Rightmost bottom Home must leave foreground"){!NavigationProbeActivity.resumed}
            finishProbe()
            // A held gesture can be cancelled or pinned without dispatching
            // any global action, even when Usage Access is unavailable.
            inst.runOnMainSync{
                prefs.edit().putString("bottomMode","SWITCHER").apply()
                sequence=NavigationGestureService.actionSequence
            }
            waitFor("Switcher profile attached"){NavigationGestureService.active&&NavigationGestureService.currentGeometryReady()}
            launchProbe()
            swipe(NavEdge.BOTTOM,hold=true,cancel=true,switchTarget=SwitchTarget.Stay)
            waitFor("Cancel must dismiss the switcher"){NavigationGestureService.currentSwitcher()==null}
            swipe(NavEdge.BOTTOM,hold=true,switchTarget=SwitchTarget.Stay)
            waitFor("Stay must leave the panel interactive"){NavigationGestureService.currentSwitcher()?.pinned==true}
            waitFor("Manager available only after pinning and loading"){
                NavigationGestureService.currentSwitcher()?.findViewWithTag<android.view.View>(SwitchTarget.Manager)?.isShown==true
            }
            inst.runOnMainSync{
                val panel=requireNotNull(NavigationGestureService.currentSwitcher())
                assertTrue(requireNotNull(panel.findViewWithTag<android.view.View>(SwitchTarget.Manager)).performClick())
            }
            waitFor("Manager offers system memory without requesting root"){
                val panel=NavigationGestureService.currentSwitcher() ?: return@waitFor false
                val views=ArrayList<android.view.View>()
                panel.findViewsWithText(views,AppLanguage.text(context,R.string.nav_manager_no_root),android.view.View.FIND_VIEWS_WITH_TEXT)
                views.isNotEmpty()
            }
            inst.runOnMainSync{
                val panel=requireNotNull(NavigationGestureService.currentSwitcher())
                assertEquals(sequence,NavigationGestureService.actionSequence)
                assertTrue(requireNotNull(panel.findViewWithTag<android.view.View>(SwitchTarget.Cancel)).performClick())
                assertNull(NavigationGestureService.currentSwitcher())
            }
            waitFor("Hide returns to the same probe"){NavigationProbeActivity.focused}
            swipe(NavEdge.BOTTOM,hold=true,switchTarget=SwitchTarget.Home)
            waitFor("Home row requests HOME and dismisses the switcher"){
                NavigationGestureService.actionSequence==sequence+1&&NavigationGestureService.lastAction==NavAction.HOME&&
                    NavigationGestureService.lastActionAccepted&&NavigationGestureService.currentSwitcher()==null
            }
            waitFor("Selected Home must leave foreground"){!NavigationProbeActivity.resumed}
            finishProbe()
            // Simple presets release disabled side zones, and Recents does not require holding.
            inst.runOnMainSync{prefs.edit().putString("leftAction","OFF").putString("rightAction","OFF").putString("bottomMode","RECENTS").apply()}
            waitFor("Only bottom overlay attached in Recents-only profile"){
                NavigationGestureService.active&&NavigationGestureService.currentZoneBounds().keys==setOf(NavEdge.BOTTOM)
            }
            launchProbe()
            inst.runOnMainSync{sequence=NavigationGestureService.actionSequence}
            swipe(NavEdge.BOTTOM,bottomFraction=0.25f)
            waitFor("Simple upward swipe dispatches RECENTS"){
                NavigationGestureService.actionSequence>sequence&&NavigationGestureService.lastAction==NavAction.RECENTS&&NavigationGestureService.lastActionAccepted
            }
            waitFor("Simple Recents takes focus"){!NavigationProbeActivity.focused}
            finishProbe()
            inst.runOnMainSync{prefs.edit().putString("bottomMode","OFF").apply()}
            waitFor("All disabled edges release every window"){
                NavigationGestureService.availability()==NavigationAvailability.NO_ZONES&&NavigationGestureService.connected&&!NavigationGestureService.active&&NavigationGestureService.currentZoneBounds().isEmpty()
            }
            inst.runOnMainSync{prefs.edit().putString("leftAction","BACK").putString("rightAction","BACK").putString("bottomMode","DP").apply()}
            waitFor("Restore default DP profile"){NavigationGestureService.active&&NavigationGestureService.currentZoneBounds().size==3}
            setEnabled(false)
            waitFor("Pausing must detach every overlay while keeping service connected"){
                NavigationGestureService.connected&&!NavigationGestureService.active&&NavigationGestureService.attachedZoneCount==0
            }
            setEnabled(true)
            waitFor("Resuming must reattach all overlays"){NavigationGestureService.active}
            launchProbe()
            // Open the real SystemUI panel, not a mock tile or launcher settings screen.
            // Shell invocation is confined to CI; the released app never uses these commands.
            shadeOpened=true
            try{
                // Register the tile before expanding the panel. API26 may bind
                // a not-yet-registered custom tile with a null token otherwise.
                // Use SystemUI's tile command, not a direct call to onClick or a prefs mock.
                // The emulator owns its tile list; remove only our tile if added here.
                if(!alreadyAdded){
                    tileAdded=true
                    shell("cmd statusbar add-tile "+tileComponent)
                }
                val tileDeadline=SystemClock.elapsedRealtime()+15000
                while(SystemClock.elapsedRealtime()<tileDeadline&&read("sysui_qs_tiles").split(',').none{
                    it==tileSpec||(it.startsWith("custom(")&&it.endsWith(")")&&
                        ComponentName.unflattenFromString(it.removePrefix("custom(").removeSuffix(")"))==
                        ComponentName(context,NavigationGestureTile::class.java))
                })SystemClock.sleep(100)
                assertTrue("SystemUI must include the DP tile",read("sysui_qs_tiles").split(',').any{
                    it.startsWith("custom(")&&it.endsWith(")")&&
                        ComponentName.unflattenFromString(it.removePrefix("custom(").removeSuffix(")"))==
                        ComponentName(context,NavigationGestureTile::class.java)
                })
                shell("cmd statusbar expand-settings")
                waitFor("Quick Settings must take focus from foreground probe"){
                    !NavigationProbeActivity.focused&&NavigationGestureService.connected
                }
                // A custom tile may initially bind before SystemUI has its token.
                // Reopen the panel once if needed, before sending any click.
                // Actual publication and both click transitions remain mandatory.
                var clicks=0L
                try{
                    fun tileReady():Boolean{
                        var ready=false
                        inst.runOnMainSync{
                            ready=NavigationGestureTile.listeningNow&&NavigationGestureTile.publishedState==android.service.quicksettings.Tile.STATE_ACTIVE
                        }
                        return ready
                    }
                    val initialDeadline=SystemClock.elapsedRealtime()+5000
                    while(!tileReady()&&SystemClock.elapsedRealtime()<initialDeadline)SystemClock.sleep(100)
                    if(!tileReady()){
                        shell("cmd statusbar collapse")
                        waitFor("Quick Settings must close before retry"){NavigationProbeActivity.focused}
                        shell("cmd statusbar expand-settings")
                        waitFor("Reopened Quick Settings must take focus"){!NavigationProbeActivity.focused}
                    }
                    waitFor("SystemUI DP tile must be listening and publish ACTIVE"){
                        NavigationGestureTile.listeningNow&&NavigationGestureTile.publishedState==android.service.quicksettings.Tile.STATE_ACTIVE
                    }
                    inst.runOnMainSync{clicks=NavigationGestureTile.clickSequence}
                    shell("cmd statusbar click-tile "+tileComponent)
                    waitFor("SystemUI tile pauses all DP overlays without revoking accessibility"){
                        NavigationGestureTile.clickSequence>clicks&&!NavigationPrefs.enabled(context)&&NavigationGestureService.connected&&
                            NavigationGestureService.attachedZoneCount==0
                    }
                    waitFor("SystemUI DP tile must publish INACTIVE"){
                        NavigationGestureTile.listeningNow&&NavigationGestureTile.publishedState==android.service.quicksettings.Tile.STATE_INACTIVE
                    }
                    inst.runOnMainSync{clicks=NavigationGestureTile.clickSequence}
                    shell("cmd statusbar click-tile "+tileComponent)
                    waitFor("SystemUI tile restores all DP overlays"){
                        NavigationGestureTile.clickSequence>clicks&&NavigationPrefs.enabled(context)&&NavigationGestureService.active
                    }
                }finally{
                    inst.runOnMainSync{
                        android.util.Log.i("DPNavigationTest","tile listening=${NavigationGestureTile.listeningNow} state=${NavigationGestureTile.publishedState} publishes=${NavigationGestureTile.publishSequence} missingTile=${NavigationGestureTile.missingTileCount} clicks=${NavigationGestureTile.clickSequence} enabled=${NavigationPrefs.enabled(context)} zones=${NavigationGestureService.attachedZoneCount}")
                    }
                }
                shell("cmd statusbar collapse")
                waitFor("Closing Quick Settings must restore focus and valid overlay zones"){
                    NavigationProbeActivity.instance?.let{
                        NavigationProbeActivity.resumed&&NavigationProbeActivity.focused&&zonesFitDisplay(it)
                    }==true
                }
            }finally{
                shell("cmd statusbar collapse")
                shadeOpened=false
            }
            // Verify actual screen power transition, including no active touch strips
            // while non-interactive. Never set or remove a device credential.
            waitFor("Forwarding observes window changes before sleep"){
                NavigationGestureService.tapAvailable()&&NavigationGestureService.tapWindowEventsSubscribed()
            }
            screenCycleStarted=true
            shell("input keyevent KEYCODE_SLEEP")
            waitFor("Screen off must detach all zones without revoking accessibility"){
                NavigationGestureService.availability()==NavigationAvailability.SCREEN_LOCKED&& !power.isInteractive&&NavigationGestureService.connected&&
                    !NavigationGestureService.active&&NavigationGestureService.attachedZoneCount==0&&
                    NavigationGestureService.zoneBounds.isEmpty()&&!NavigationGestureService.tapWindowEventsSubscribed()&&!NavigationGestureService.tapAvailable()
            }
            wakeAndDismiss()
            waitFor("Unlocked interactive display must restore the navigation overlays"){
                NavigationGestureService.connected&&NavigationGestureService.active&&
                    NavigationGestureService.zoneBounds.size==3&&NavigationGestureService.tapAvailable()&&NavigationGestureService.tapWindowEventsSubscribed()
            }
            screenCycleStarted=false
            inst.runOnMainSync{
                assertTrue("Temporary lock must preserve user preference",NavigationPrefs.enabled(context))
                assertFalse("No tap replay may survive screen off",NavigationGestureService.replayInProgress())
            }
            // A second cycle with user navigation paused must not re-enable overlays on wake.
            setEnabled(false)
            screenCycleStarted=true
            shell("input keyevent KEYCODE_SLEEP")
            waitFor("Paused service must remain detached during sleep"){
                !power.isInteractive&&NavigationGestureService.connected&&
                    NavigationGestureService.attachedZoneCount==0&&!NavigationPrefs.enabled(context)
            }
            wakeAndDismiss()
            waitFor("Wake must preserve explicit pause"){
                NavigationGestureService.availability()==NavigationAvailability.PAUSED&&
                    NavigationGestureService.attachedZoneCount==0&&!NavigationGestureService.active&&!NavigationPrefs.enabled(context)&&
                    !NavigationGestureService.tapWindowEventsSubscribed()&&!NavigationGestureService.tapAvailable()
            }
            screenCycleStarted=false
            setEnabled(true)
            waitFor("Explicit resume restores all configured zones"){
                NavigationGestureService.active&&NavigationGestureService.currentZoneBounds().size==3&&
                    NavigationGestureService.tapAvailable()&&NavigationGestureService.tapWindowEventsSubscribed()
            }
            launchProbe()
            waitFor("Post-wake probe must have focus, hidden IME and valid zones"){
                NavigationProbeActivity.instance?.let{
                    NavigationProbeActivity.resumed&&NavigationProbeActivity.focused&&!imeVisible(it)&&zonesFitDisplay(it)&&
                        NavigationGestureService.currentGeometryReady()
                }==true
            }
            var wakeAction=0L
            var wakeDown=0L
            var wakeCancel=0L
            var wakeGeneration=0L
            inst.runOnMainSync{
                wakeAction=NavigationGestureService.actionSequence
                wakeDown=NavigationGestureService.touchDownSequence
                wakeCancel=NavigationGestureService.touchCancelSequence
                wakeGeneration=NavigationGestureService.zoneGeneration
            }
            swipe(NavEdge.RIGHT)
            try{
                waitFor("Post-wake right-edge gesture must dispatch accepted BACK"){
                    NavigationGestureService.actionSequence>wakeAction&&
                        NavigationGestureService.lastAction==NavAction.BACK&&NavigationGestureService.lastActionAccepted&&
                        NavigationGestureService.touchDownSequence>wakeDown&&NavigationGestureService.lastTouchEdge==NavEdge.RIGHT
                }
                waitFor("Back must still work after Quick Settings and screen cycle"){NavigationProbeActivity.instance==null}
            }finally{
                inst.runOnMainSync{
                    android.util.Log.i("DPNavigationTest","post-wake downs=${NavigationGestureService.touchDownSequence-wakeDown} cancels=${NavigationGestureService.touchCancelSequence-wakeCancel} generation=$wakeGeneration->${NavigationGestureService.zoneGeneration} action=${NavigationGestureService.lastAction} accepted=${NavigationGestureService.lastActionAccepted} sequence=$wakeAction->${NavigationGestureService.actionSequence} probe=${NavigationProbeActivity.instance!=null} resumed=${NavigationProbeActivity.resumed} focused=${NavigationProbeActivity.focused} bounds=${NavigationGestureService.currentZoneBounds()}")
                }
            }
            // Revoke only our service; any previous unrelated service setting is restored below.
            val remaining=existing.filterNot{ComponentName.unflattenFromString(it)==serviceComponent}
            // API 26 does not reliably clear the active service list with settings delete.
            // A colon-only list contains zero valid components and survives Runtime.exec tokenization.
            val revoked=remaining.joinToString(":").ifEmpty{":"}
            shell("settings --user current put secure enabled_accessibility_services "+revoked)
            // AccessibilityManager can normalize the list asynchronously. Check component membership
            // and actual detach/unbind rather than requiring the literal provider representation.
            waitFor("Revocation must remove the DP component and all overlays"){
                !NavigationGestureService.connected&&!NavigationGestureService.active&&NavigationGestureService.attachedZoneCount==0
            }
            assertFalse("DP is still listed in enabled_accessibility_services: "+read("enabled_accessibility_services"),listed())
            assertEquals("Revocation must preserve unrelated accessibility services",
                remaining.mapNotNull{ComponentName.unflattenFromString(it)}.toSet(),
                components(read("enabled_accessibility_services")).mapNotNull{ComponentName.unflattenFromString(it)}.toSet())
        }finally{
            // Even a failed lifecycle assertion must not leave the emulator asleep
            // or SystemUI covering subsequent instrumentation tests.
            if(shadeOpened)runCatching{shell("cmd statusbar collapse")}
            if(tileAdded){
                shell("cmd statusbar remove-tile "+tileComponent)
                // Wait for SystemUI's asynchronous removal before restoring its original setting.
                val deadline=SystemClock.elapsedRealtime()+5000
                while(SystemClock.elapsedRealtime()<deadline&&read("sysui_qs_tiles").split(',').any{
                    it.startsWith("custom(")&&it.endsWith(")")&&
                        ComponentName.unflattenFromString(it.removePrefix("custom(").removeSuffix(")"))==
                        ComponentName(context,NavigationGestureTile::class.java)
                })SystemClock.sleep(100)
                if(oldTiles=="null"||oldTiles.isEmpty())shell("settings --user current delete secure sysui_qs_tiles")
                else if(oldTiles.matches(Regex("[A-Za-z0-9_.$/:+(),-]+")))
                    shell("settings --user current put secure sysui_qs_tiles "+oldTiles)
            }
            if(screenCycleStarted)runCatching{wakeAndDismiss()}
                .onFailure{android.util.Log.e("DPNavigationTest","Display cleanup failed",it)}
            inst.runOnMainSync{NavigationProbeActivity.instance?.finish()}
            setEnabled(false)
            try{
                if(components(oldServices).isEmpty()){
                    shell("settings --user current put secure enabled_accessibility_services :")
                    // Restore absence if supported; the empty component list is already safe.
                    if(oldServices=="null"||oldServices.isEmpty())
                        shell("settings --user current delete secure enabled_accessibility_services")
                }else restore("enabled_accessibility_services",oldServices)
            }finally{
                try{restore("accessibility_enabled",oldEnabled)}finally{restore("show_ime_with_hard_keyboard",oldShowIme)}
            }
            inst.runOnMainSync{
                if(hadPreference)NavigationPrefs.setEnabled(context,oldPreference)
                else prefs.edit().remove("enabled").apply()
                prefs.edit().apply{
                    if(oldWidth is Int)putInt("edgeDp",oldWidth)else remove("edgeDp")
                    if(oldHaptic is Boolean)putBoolean("haptic",oldHaptic)else remove("haptic")
                    if(oldFeedback is Boolean)putBoolean("feedback",oldFeedback)else remove("feedback")
                    if(oldIndicator is Boolean)putBoolean("indicator",oldIndicator)else remove("indicator")
                    if(oldTapThrough is Boolean)putBoolean("tapThrough",oldTapThrough)else remove("tapThrough")
                    for((key,value) in oldLegacyWidths){if(value is Int)putInt(key,value)else remove(key)}
                    for((key,value) in oldActions){if(value is String)putString(key,value)else remove(key)}
                    if(oldCarousel is Boolean)putBoolean("carouselEnabled",oldCarousel)else remove("carouselEnabled")
                }.apply()
            }
        }
    }
}
