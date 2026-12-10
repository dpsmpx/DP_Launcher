// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** Debug-only foreground activity in a separate task, never packaged into release. */
class NavigationProbeActivity:Activity(){
    internal var clickCount=0
        private set
    internal lateinit var editor:EditText
        private set
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        instance=this;resumed=false;focused=false
        setContentView(LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            addView(TextView(this@NavigationProbeActivity).apply{text="DP navigation probe"})
            editor=EditText(this@NavigationProbeActivity).apply{hint="Keyboard probe";isSingleLine=true;imeOptions=android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI}
            addView(editor)
            addView(android.widget.Button(this@NavigationProbeActivity).apply{
                text="Tap probe";isAllCaps=false
                setOnClickListener{clickCount++}
            },LinearLayout.LayoutParams(-1,0,1f))
            isFocusableInTouchMode=true
            requestFocus()
        })
        if(state!=null){
            editor.setText(state.getString("probeText").orEmpty())
            editor.setSelection(state.getInt("probeSelection",editor.length()).coerceIn(0,editor.length()))
            if(state.getBoolean("probeFocus"))editor.requestFocus()
        }
    }
    override fun onSaveInstanceState(outState:Bundle){
        outState.putString("probeText",editor.text.toString())
        outState.putInt("probeSelection",editor.selectionStart)
        outState.putBoolean("probeFocus",editor.hasFocus())
        super.onSaveInstanceState(outState)
    }
    override fun onResume(){super.onResume();if(instance===this)resumed=true}
    override fun onPause(){if(instance===this)resumed=false;super.onPause()}
    override fun onWindowFocusChanged(hasFocus:Boolean){super.onWindowFocusChanged(hasFocus);if(instance===this)focused=hasFocus}
    override fun onDestroy(){
        if(instance===this){instance=null;resumed=false;focused=false}
        super.onDestroy()
    }
    companion object{
        var instance:NavigationProbeActivity?=null;private set
        var resumed=false;private set
        var focused=false;private set
    }
}
