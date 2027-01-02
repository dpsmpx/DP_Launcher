// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.*
import com.dpsmpx.dplauncher.core.SetupPolicy

/** Local setup; the system owns all grants. No automatic permission prompts. */
class SetupActivity:Activity(){
    companion object {
        const val REQUEST=841
        private const val CONTACTS=1
        private const val CALLS=2
        private const val NOTICES=3
        fun completed(context:Context)=context.getSharedPreferences("setup",MODE_PRIVATE).getBoolean("completed",false)
    }
    private val ui by lazy{getSharedPreferences("ui",MODE_PRIVATE)}
    private val contacts by lazy{getSharedPreferences("contact_search",MODE_PRIVATE)}
    private val material by lazy { DpMaterial(this) }
    private lateinit var page:LinearLayout
    private lateinit var body:LinearLayout
    private lateinit var scroll:ScrollView
    private val statusUpdates=mutableListOf<()->Unit>()
    override fun attachBaseContext(newBase:Context){super.attachBaseContext(AppLanguage.localized(newBase))}
    override fun onCreate(state:Bundle?){
        if(ui.getString("uiTheme","DARK")=="LIGHT")setTheme(R.style.AppThemeLight)
        super.onCreate(state)
        if(Build.VERSION.SDK_INT>=33)onBackInvokedDispatcher.registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT){complete()}
        build()
        val y=state?.getInt("scroll",0) ?: 0
        scroll.post{scroll.scrollTo(0,y)}
    }
    override fun onSaveInstanceState(out:Bundle){out.putInt("scroll",scroll.scrollY);super.onSaveInstanceState(out)}
    override fun onResume(){super.onResume();statusUpdates.forEach{it()}}
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Deprecated("API 26–32 fallback; API 33+ uses OnBackInvokedDispatcher")
    override fun onBackPressed(){if(Build.VERSION.SDK_INT<33)complete()}
    private fun complete(){
        getSharedPreferences("setup",MODE_PRIVATE).edit().putBoolean("completed",true).apply()
        setResult(RESULT_OK)
        finish()
    }
    private fun dp(v:Int)=(v*resources.displayMetrics.density+.5f).toInt()
    private fun paragraph(value:String) = material.text(DpMaterial.Type.SUPPORT,material.colors.secondaryText).apply {
        text=value
        setPaddingRelative(dp(8),dp(6),dp(8),dp(8))
    }
    private fun heading(id:Int){
        body=material.card()
        page.addView(body)
        body.addView(material.section(getString(id)))
    }
    private fun describe(id:Int){body.addView(paragraph(getString(id)))}
    private fun action(id:Int,run:()->Unit) = material.button(when(id){
        R.string.setup_finish -> DpMaterial.Action.FILLED
        R.string.setup_skip -> DpMaterial.Action.TEXT
        else -> DpMaterial.Action.TONAL
    }).apply{
        setText(id)
        setOnClickListener{run()}
        layoutParams=material.fullWidth(4)
    }
    private fun choice(title:Int,labels:List<String>,selected:Int,run:(Int)->Unit){
        var current=selected.coerceIn(labels.indices)
        val control=material.button(DpMaterial.Action.ROW).apply{
            id=View.generateViewId()
            text=labels[current]
            setCompoundDrawablesRelativeWithIntrinsicBounds(0,0,R.drawable.ic_dp_expand,0)
            compoundDrawableTintList=android.content.res.ColorStateList.valueOf(material.colors.primary)
            compoundDrawablePadding=dp(12)
            setOnClickListener{
                AlertDialog.Builder(this@SetupActivity).setTitle(title)
                    .setSingleChoiceItems(labels.toTypedArray(),current){dialog,index->
                        dialog.dismiss()
                        if(current!=index){
                            current=index
                            text=labels[index]
                            run(index)
                        }
                    }.setNegativeButton(android.R.string.cancel,null).show()
            }
        }
        body.addView(paragraph(getString(title)).apply{labelFor=control.id})
        body.addView(control,material.fullWidth())
    }
    private fun toggle(title:Int,checked:Boolean,run:(Boolean)->Unit){
        body.addView(material.toggle().apply{
            text=getString(title);isChecked=checked
            setOnCheckedChangeListener{_,value->run(value)}
        })
    }
    private fun featureToggle(title:Int,allowed:()->Boolean,selected:()->Boolean,run:(Boolean)->Unit){
        val view=material.toggle().apply{text=getString(title)}
        var syncing=false
        fun update(){syncing=true;view.isEnabled=allowed();view.isChecked=allowed()&&selected();syncing=false}
        view.setOnCheckedChangeListener{_,value->if(!syncing&&allowed())run(value)}
        body.addView(view);statusUpdates.add(::update);update()
    }
    private fun launch(intent:Intent){runCatching{startActivity(intent)}.onFailure{
        Toast.makeText(this,R.string.setup_unavailable,Toast.LENGTH_SHORT).show()
    }}
    private fun granted(permission:String)=checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED
    private fun permission(title:Int,description:Int,allowed:()->Boolean,request:()->Unit){
        heading(title);describe(description)
        val status=paragraph("").apply { accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE }
        val button=action(R.string.setup_grant,request)
        fun update(){
            val ok=allowed()
            val state=getString(if(ok)R.string.setup_granted else R.string.setup_not_granted)
            if(status.text!=state) status.text=state
            button.isEnabled=!ok
            button.contentDescription=getString(title)+" · "+button.text
            status.setTextColor(if(ok)material.colors.primary else material.colors.secondaryText)
        }
        body.addView(status);body.addView(button);statusUpdates.add(::update);update()
    }
    private fun homeGranted():Boolean=runCatching{
        if(Build.VERSION.SDK_INT>=29)getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        else packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName==packageName
    }.getOrDefault(false)
    private fun navGranted():Boolean=runCatching{
        val manager=getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        manager.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any{it.resolveInfo.serviceInfo.packageName==packageName&&it.resolveInfo.serviceInfo.name==NavigationGestureService::class.java.name}
    }.getOrDefault(false)
    private fun build(){
        val layout=material.column().apply { setBackgroundColor(material.colors.surface) }
        val metrics=PlatformWindow.current(this)
        val widePad=((metrics.bounds.width()-dp(640))/2).coerceAtLeast(dp(16))
        layout.setPadding(widePad,dp(8),widePad,dp(8))
        if(Build.VERSION.SDK_INT>=35){
            layout.setOnApplyWindowInsetsListener { view,insets ->
                val bars=PlatformWindow.bars(this,insets,false)
                view.setPadding(widePad+bars.left,dp(8)+bars.top,widePad+bars.right,dp(8)+bars.bottom)
                insets
            }
        }
        setContentView(layout)
        PlatformWindow.barContrast(this,material.light)
        scroll=ScrollView(this)
        page=material.column()
        body=page
        scroll.addView(page)
        layout.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        page.addView(material.text(DpMaterial.Type.TITLE).apply{
            setText(R.string.setup_title)
            setPaddingRelative(dp(4),dp(12),dp(4),dp(8))
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_launcher,0,0,0)
            compoundDrawablePadding=dp(12)
        })
        describe(R.string.setup_intro)
        val compact=resources.configuration.fontScale>=1.3f || metrics.bounds.height()<dp(480)
        if(compact)page.addView(action(R.string.setup_skip){complete()})
        heading(R.string.setup_appearance)
        choice(R.string.app_language,listOf(getString(R.string.language_system),"Русский","English"),AppLanguage.choices.indexOf(AppLanguage.selected(this))){index->
            val selected=AppLanguage.choices[index]
            if(selected!=AppLanguage.selected(this)){
                AppLanguage.set(this,selected)
                if(Build.VERSION.SDK_INT<33)recreate()
            }
        }
        choice(R.string.setup_theme,listOf(getString(R.string.setup_dark),getString(R.string.setup_light)),if(ui.getString("uiTheme","DARK")=="LIGHT")1 else 0){i->
            val value=if(i==1)"LIGHT" else "DARK"
            if(ui.getString("uiTheme","DARK")!=value){ui.edit().putString("uiTheme",value).apply();recreate()}
        }
        choice(R.string.setup_density,SetupPolicy.densities.map{getString(R.string.setup_density_value,it.first,it.second)},SetupPolicy.densityIndex(ui.getInt("cellDp",48),ui.getInt("iconDp",32))){i->
            val (cell,icon)=SetupPolicy.densities[i]
            ui.edit().putInt("cellDp",cell).putInt("iconDp",icon).apply()
        }
        toggle(R.string.fixed_desktop,ui.getBoolean("fixedDesktop",false)){ui.edit().putBoolean("fixedDesktop",it).apply()}
        toggle(R.string.setup_auto_categories,ui.getBoolean("autoCategories",true)){ui.edit().putBoolean("autoCategories",it).apply()}
        toggle(R.string.setup_dock,ui.getBoolean("dockEnabled",false)){ui.edit().putBoolean("dockEnabled",it).apply()}
        heading(R.string.setup_navigation)
        describe(R.string.setup_navigation_notice)
        body.addView(action(R.string.nav_title){NavigationSettings.show(this)})
        heading(R.string.setup_permissions)
        describe(R.string.setup_optional)
        permission(R.string.default_home,R.string.setup_home_reason,::homeGranted){
            if(Build.VERSION.SDK_INT>=29){
                val role=getSystemService(RoleManager::class.java)
                if(role.isRoleAvailable(RoleManager.ROLE_HOME))launch(role.createRequestRoleIntent(RoleManager.ROLE_HOME))
                else launch(Intent(Settings.ACTION_HOME_SETTINGS))
            }else launch(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        permission(R.string.search_contacts,R.string.setup_contacts_reason,{granted(Manifest.permission.READ_CONTACTS)}){
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS),CONTACTS)
        }
        featureToggle(R.string.setup_contacts_enable,{ContactSearch.allowed(this)},{contacts.getBoolean("enabled",false)}){v->contacts.edit().putBoolean("enabled",v).apply()}
        permission(R.string.setup_call,R.string.setup_call_reason,{granted(Manifest.permission.CALL_PHONE)}){
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE),CALLS)
        }
        permission(R.string.setup_usage,R.string.setup_usage_reason,{SystemUsage(this).allowed()}){
            launch(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        featureToggle(R.string.setup_usage_enable,{SystemUsage(this).allowed()},{ui.getBoolean("systemUsage",false)}){v->ui.edit().putBoolean("systemUsage",v).apply()}
        permission(R.string.setup_listener,R.string.setup_listener_reason,{NotificationBadges.allowed(this)}){
            launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        featureToggle(R.string.setup_badges,{NotificationBadges.allowed(this)},{ui.getString("badgeMode","OFF")!="OFF"}){v->
            ui.edit().putString("badgeMode",if(v)"DOT" else "OFF").apply()
        }
        if(Build.VERSION.SDK_INT>=33)permission(R.string.setup_notices,R.string.setup_notices_reason,{granted(Manifest.permission.POST_NOTIFICATIONS)}){
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),NOTICES)
        }
        permission(R.string.nav_accessibility,R.string.setup_accessibility_reason,::navGranted){
            launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        permission(R.string.setup_installs,R.string.setup_installs_reason,{packageManager.canRequestPackageInstalls()}){
            launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,android.net.Uri.parse("package:"+packageName)))
        }
        heading(R.string.setup_contextual)
        describe(R.string.setup_contextual_reason)
        describe(R.string.setup_normal_reason)
        (if(compact)page else layout).addView(action(R.string.setup_finish){complete()})
        if(!compact)layout.addView(action(R.string.setup_skip){complete()})
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray){
        super.onRequestPermissionsResult(code,permissions,results)
        if(code==CONTACTS)contacts.edit().putBoolean("enabled",ContactSearch.allowed(this)).apply()
        statusUpdates.forEach{it()}
    }
}
