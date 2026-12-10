// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Desired folder presentation, stored on the same entry in each orientation.
 * Null represents a 1x1 icon. Offset is in dp and the ID survives reordering.
 */
data class FolderPanel(val columns:Int,val rows:Int,val firstId:String?=null,val firstIndex:Int=0,val offsetDp:Int=0){
    fun valid()=columns in 1..100&&rows in 1..100&&(columns>1||rows>1)&&
        (firstId==null||firstId.isNotBlank()&&firstId.length<=1024)&&firstIndex in 0..Workspace.MAX_SLOT&&offsetDp in 0..2048
    fun rect(anchor:Int)=GridRectangle(anchor,columns,rows)
    fun resolve(children:List<Entry>):Pair<Int,Int>{
        if(children.isEmpty())return 0 to 0
        val match=firstId?.let{id->children.indexOfFirst{it.id==id}} ?: -1
        return (if(match>=0)match else firstIndex.coerceIn(children.indices)) to offsetDp
    }
}
data class FolderPanelPlacement(val id:String,val rectangle:GridRectangle)
data class FolderPanelPlan(val expanded:List<FolderPanelPlacement>,val collapsed:Set<String>){
    fun reserved(gridColumns:Int)=expanded.flatMap{it.rectangle.slots(gridColumns)}.toSet()
}
object FolderPanelGeometry{
    /** Preserve all root anchor slots, including invisible profiles and hidden New.
     * System widgets have priority. Conflicting desired panels stay ordinary icons,
     * without mutating their persisted size; later geometry may restore expansion.
     */
    fun plan(entries:List<Entry>,o:Orientation,metrics:GridMetrics,widgetSlots:Set<Int> = emptySet(), hidden:Set<String> = emptySet()):FolderPanelPlan{
        val root=entries.filter{it.parent==Workspace.ROOT&&it.id!=Workspace.ARCHIVE}
        val occupied=root.mapTo(hashSetOf()){it.slot(o)}.apply{addAll(widgetSlots)}
        val expanded=mutableListOf<FolderPanelPlacement>()
        val collapsed=linkedSetOf<String>()
        for(e in root.sortedWith(compareBy<Entry>{it.slot(o)}.thenBy{it.id})){
            if(e.id in hidden)continue
            val panel=e.panel(o) ?: continue
            val rect=panel.rect(e.slot(o))
            // Allow precisely this entry's own anchor, unless a widget also claims it.
            if(e.kind!=Kind.FOLDER||!panel.valid()||e.slot(o) in widgetSlots){
                collapsed.add(e.id);continue
            }
            occupied.remove(e.slot(o))
            if(rect.free(metrics,occupied)){
                expanded.add(FolderPanelPlacement(e.id,rect));occupied.addAll(rect.slots(metrics.columns))
            }else{
                collapsed.add(e.id);occupied.add(e.slot(o))
            }
        }
        return FolderPanelPlan(expanded,collapsed)
    }
}
