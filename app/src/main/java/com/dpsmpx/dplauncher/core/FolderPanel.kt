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
    private val emptyPlan=FolderPanelPlan(emptyList(),emptySet())
    /** A preview is pure: do not modify workspace, or write to storage, on each drag. */
    fun proposed(entries:List<Entry>,id:String,o:Orientation,rect:GridRectangle,metrics:GridMetrics,
                 widgetSlots:Set<Int> = emptySet()):Entry?{
        if(id==Workspace.ARCHIVE||!rect.fits(metrics)||rect.anchor in widgetSlots)return null
        val current=entries.firstOrNull{it.id==id} ?: return null
        if(current.kind!=Kind.FOLDER||current.parent!=Workspace.ROOT)return null
        if(entries.any{it.id!=id&&it.parent==Workspace.ROOT&&it.slot(o)==rect.anchor})return null
        val desired=if(rect.columns==1&&rect.rows==1)null
            else (current.panel(o) ?: FolderPanel(rect.columns,rect.rows)).copy(columns=rect.columns,rows=rect.rows)
        if(desired!=null&&!desired.valid())return null
        val next=current.at(o,rect.anchor).withPanel(o,desired)
        val oldPlan=plan(entries,o,metrics,widgetSlots)
        val nextPlan=plan(entries.map{if(it.id==id)next else it},o,metrics,widgetSlots)
        if(!nextPlan.expanded.containsAll(oldPlan.expanded.filter{it.id!=id}))return null
        if(desired!=null&&nextPlan.expanded.none{it.id==id&&it.rectangle==rect})return null
        return next
    }
    /** Preserve all root anchor slots, including invisible profiles and hidden New.
     * System widgets have priority. Conflicting desired panels stay ordinary icons,
     * without mutating their persisted size; later geometry may restore expansion.
     */
    fun plan(entries:List<Entry>,o:Orientation,metrics:GridMetrics,widgetSlots:Set<Int> = emptySet(), hidden:Set<String> = emptySet()):FolderPanelPlan{
        // Ordinary desktops need no occupancy set or sort. With panels, sort
        // only candidates but reserve every root anchor, including hidden ones.
        val candidates=entries.filter{it.parent==Workspace.ROOT&&it.id!=Workspace.ARCHIVE&&
            it.panel(o)!=null&&it.id !in hidden}
        if(candidates.isEmpty())return emptyPlan
        val occupied=hashSetOf<Int>()
        occupied.addAll(widgetSlots)
        for(e in entries)if(e.parent==Workspace.ROOT&&e.id!=Workspace.ARCHIVE)occupied.add(e.slot(o))
        val expanded=mutableListOf<FolderPanelPlacement>()
        val collapsed=linkedSetOf<String>()
        for(e in candidates.sortedWith(compareBy<Entry>{it.slot(o)}.thenBy{it.id})){
            val panel=e.panel(o) ?: continue
            val rect=panel.rect(e.slot(o))
            // Allow precisely this entry's own anchor, unless a widget also claims it.
            if(e.kind!=Kind.FOLDER||!panel.valid()||e.slot(o) in widgetSlots){
                collapsed.add(e.id);continue
            }
            occupied.remove(e.slot(o))
            if(rect.free(metrics,occupied)){
                expanded.add(FolderPanelPlacement(e.id,rect));rect.reserve(metrics.columns,occupied)
            }else{
                collapsed.add(e.id);occupied.add(e.slot(o))
            }
        }
        return FolderPanelPlan(expanded,collapsed)
    }
}
