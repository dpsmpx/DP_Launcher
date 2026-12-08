// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews

/** Debug-only local provider; no network, permissions or production receiver. */
class QaWidgetProvider:AppWidgetProvider(){
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray){
        for(id in ids)manager.updateAppWidget(id,RemoteViews(context.packageName,R.layout.qa_widget))
    }
}
