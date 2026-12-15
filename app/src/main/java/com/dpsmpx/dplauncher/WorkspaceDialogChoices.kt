// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

internal enum class WorkspaceMenuAction(val label:Int){
    SETTINGS(R.string.settings),WALLPAPER(R.string.wallpaper),CREATE_FOLDER(R.string.create_folder),
    SORT(R.string.sort_desktop_apps),WIDGETS(R.string.widgets),EXTRACT(R.string.extract_folder_apps),
    OPEN_STYLE(R.string.folder_open_style),COMPACT(R.string.folder_compact);
    companion object{
        fun available(root:Boolean,locked:Boolean,canExtract:Boolean,openFolder:Boolean=false):List<WorkspaceMenuAction>{
            val common=listOf(SETTINGS,WALLPAPER)
            return if(locked)common else if(root)common+listOf(CREATE_FOLDER,SORT,WIDGETS)
                else common+(if(canExtract)listOf(EXTRACT)else emptyList())+
                    (if(openFolder)listOf(OPEN_STYLE,COMPACT)else emptyList())
        }
    }
}

internal enum class FolderAppearanceAction(val label:Int){
    COLOR(R.string.folder_color),APP_ICON(R.string.folder_app_icon),MODES(R.string.folder_modes),
    SYMBOL(R.string.folder_symbol_choose),EXTRACT(R.string.extract_folder_apps),PANEL(R.string.folder_panel_size);
    companion object{
        fun available(canExtract:Boolean,canPanel:Boolean):List<FolderAppearanceAction> =
            listOf(COLOR,APP_ICON,MODES,SYMBOL)+
                (if(canExtract)listOf(EXTRACT)else emptyList())+
                (if(canPanel)listOf(PANEL)else emptyList())
    }
}

/** Panel choices only; the actual resize must revalidate current grid geometry in HOME. */
internal data class FolderPanelChoices(val widths:List<Int>,val heights:List<Int>){
    companion object{
        fun at(columns:Int,rows:Int,slot:Int):FolderPanelChoices{
            if(columns<=0||rows<=0||slot<0||slot/columns>=rows)return FolderPanelChoices(emptyList(),emptyList())
            return FolderPanelChoices((1..minOf(100,columns-slot%columns)).toList(),
                (1..minOf(100,rows-slot/columns,12)).toList())
        }
        fun selectedIndex(values:List<Int>,initial:Int)=values.indexOf(initial).coerceAtLeast(0)
    }
}
