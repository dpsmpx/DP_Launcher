// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

data class WidgetRecord(val id:Int,val heightDp:Int=160,val half:Boolean=false,
                        val portraitSlot:Int?=null,val landscapeSlot:Int?=null,
                        val portraitSpan:Int?=null,val landscapeSpan:Int?=null,
                        val portraitHeight:Int?=null,val landscapeHeight:Int?=null,
                        val portraitHalf:Boolean?=null,val landscapeHalf:Boolean?=null){
    companion object{const val MAX_COUNT=4}
    fun valid()=id>0&&heightDp in 96..320&&listOfNotNull(portraitSlot,landscapeSlot).all{it in 0..Workspace.MAX_SLOT}&&
        listOfNotNull(portraitSpan,landscapeSpan).all{it in 1..100}&&
        listOfNotNull(portraitHeight,landscapeHeight).all{it in 96..320}
    fun slot(o:Orientation)=if(o==Orientation.PORTRAIT)portraitSlot else landscapeSlot
    fun at(o:Orientation,slot:Int?)=if(o==Orientation.PORTRAIT)copy(portraitSlot=slot)else copy(landscapeSlot=slot)
    fun span(o:Orientation)=if(o==Orientation.PORTRAIT)portraitSpan else landscapeSpan
    fun withSpan(o:Orientation,span:Int?)=if(o==Orientation.PORTRAIT)copy(portraitSpan=span)else copy(landscapeSpan=span)
    fun height(o:Orientation)= (if(o==Orientation.PORTRAIT)portraitHeight else landscapeHeight) ?: heightDp
    fun withHeight(o:Orientation,height:Int?)=if(o==Orientation.PORTRAIT)copy(portraitHeight=height)else copy(landscapeHeight=height)
    fun half(o:Orientation)= (if(o==Orientation.PORTRAIT)portraitHalf else landscapeHalf) ?: half
    fun withHalf(o:Orientation,half:Boolean?)=if(o==Orientation.PORTRAIT)copy(portraitHalf=half)else copy(landscapeHalf=half)
}
data class WidgetTile(val id:Int,val half:Boolean,val minWidth:Int,val minHeight:Int,val preferred:Int,val anchor:Int?=null,val gridSpan:Int?=null)
data class WidgetCell(val id:Int,val span:Int)
data class WidgetRow(val cells:List<WidgetCell>,val height:Int)

/** Deterministic two-column shelf. Width is shared only by adjacent compatible tiles.
 * Rows that cannot meet provider minima are omitted, never delete their bindings.
 */
object WidgetShelfLayout{
    fun plan(width:Int,budget:Int,floor:Int,ceiling:Int,tiles:List<WidgetTile>):List<WidgetRow>{
        if(width<=0||budget<=0||floor<=0||ceiling<floor)return emptyList()
        val valid=tiles.filter{it.minWidth in 0..width&&it.minHeight in 0..ceiling}.distinctBy{it.id}
        val result=mutableListOf<WidgetRow>()
        var remaining=budget
        var i=0
        fun span(tile:WidgetTile)=if(tile.half&&tile.minWidth<=width/2)1 else 2
        while(i<valid.size){
            val first=valid[i++]
            val group=mutableListOf(first)
            if(span(first)==1&&i<valid.size&&span(valid[i])==1)group.add(valid[i++])
            val required=maxOf(floor,group.maxOf{it.minHeight})
            if(required>remaining)continue
            val preferred=group.maxOf{it.preferred}
            val height=preferred.coerceIn(required,minOf(ceiling,remaining))
            result.add(WidgetRow(group.map{WidgetCell(it.id,span(it))},height))
            remaining-=height
        }
        return result
    }
}
