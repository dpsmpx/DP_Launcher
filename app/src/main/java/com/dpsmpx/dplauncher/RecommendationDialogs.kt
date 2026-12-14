// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.app.Activity
import android.app.AlertDialog
import com.dpsmpx.dplauncher.core.RecommendationSelection

/** Activity-scoped UI; caller owns eligibility, lock, transaction and persistence. */
internal class RecommendationDialogs(private val activity:Activity){
    fun show(labels:List<String>,confirm:(BooleanArray)->Unit){
        if(labels.isEmpty()){
            AlertDialog.Builder(activity).setMessage(R.string.no_recommendations)
                .setPositiveButton(android.R.string.ok,null).show()
            return
        }
        val selected=RecommendationSelection(labels.size)
        val dialog=AlertDialog.Builder(activity).setTitle(R.string.unused_recommendations)
            .setMultiChoiceItems(labels.toTypedArray(),selected.snapshot()){d,index,value->
                selected.set(index,value)
                (d as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled=selected.any
            }
            .setPositiveButton(R.string.archive){_,_->if(selected.any)confirm(selected.snapshot())}
            .setNegativeButton(android.R.string.cancel,null).create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled=false
    }
}
