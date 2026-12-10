// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.Manifest
import android.app.Activity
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
    private fun paragraph(value:String,heading:Boolean=false)=TextView(this).apply{
        text=value;textSize=if(heading)20f else 15f;setPadding(dp(8),dp(10),dp(8),dp(4))
        if(heading&&Build.VERSION.SDK_INT>=28)isAccessibilityHeading=true
    }
    private fun heading(id:Int){body.addView(paragraph(getString(id),true))}
    private fun describe(id:Int){body.addView(paragraph(getString(id)))}
    private fun action(id:Int,run:()->Unit)=Button(this).apply{
        text=getString(id);isAllCaps=false;minHeight=dp(48);setOnClickListener{run()}
    }
    private fun choice(title:Int,labels:List<String>,selected:Int,run:(Int)->Unit){
        describe(title)
        val spinner=Spinner(this)
        spinner.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,labels)
        var previous=selected.coerceIn(labels.indices)
        spinner.setSelection(previous)
        spinner.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onNothingSelected(parent:AdapterView<*>?){}
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long){if(position!=previous){previous=position;run(position)}}
        }
        body.addView(spinner,LinearLayout.LayoutParams(-1,dp(48)))
    }
    private fun toggle(title:Int,checked:Boolean,run:(Boolean)->Unit){
        body.addView(Switch(this).apply{
            text=getString(title);isChecked=checked;minHeight=dp(48)
            setOnCheckedChangeListener{_,value->run(value)}
        })
    }
    private fun featureToggle(title:Int,allowed:()->Boolean,selected:()->Boolean,run:(Boolean)->Unit){
        val view=Switch(this).apply{text=getString(title);minHeight=dp(48)}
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
        body.addView(paragraph(getString(title),true));describe(description)
        val status=paragraph("")
        val button=action(R.string.setup_grant,request)
        fun update(){
            val ok=allowed()
            status.text=getString(if(ok)R.string.setup_granted else R.string.setup_not_granted)
            button.isEnabled=!ok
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
        val layout=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(12),dp(12),dp(12),dp(12))}
        setContentView(layout)
        layout.addView(paragraph(getString(R.string.setup_title),true))
        scroll=ScrollView(this)
        body=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        scroll.addView(body);layout.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        describe(R.string.setup_intro)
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
        layout.addView(action(R.string.setup_finish){complete()})
        layout.addView(action(R.string.setup_skip){complete()})
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray){
        super.onRequestPermissionsResult(code,permissions,results)
        if(code==CONTACTS)contacts.edit().putBoolean("enabled",ContactSearch.allowed(this)).apply()
        statusUpdates.forEach{it()}
    }
}
