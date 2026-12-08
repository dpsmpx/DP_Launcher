// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** Debug-only foreground activity in a separate task, never packaged into release. */
class NavigationProbeActivity:Activity(){
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        instance=this
        setContentView(LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            addView(TextView(this@NavigationProbeActivity).apply{text="DP navigation probe"})
            addView(EditText(this@NavigationProbeActivity).apply{hint="Keyboard probe";isSingleLine=true})
            isFocusableInTouchMode=true
            requestFocus()
        })
    }
    override fun onResume(){super.onResume();resumed=true}
    override fun onPause(){resumed=false;super.onPause()}
    override fun onDestroy(){
        if(instance===this)instance=null
        super.onDestroy()
    }
    companion object{
        var instance:NavigationProbeActivity?=null;private set
        var resumed=false;private set
    }
}
