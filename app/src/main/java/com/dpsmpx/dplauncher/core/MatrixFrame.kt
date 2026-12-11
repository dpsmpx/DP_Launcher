// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Reusable, bounded cell geometry and frame data; no Android or per-tick allocations. */
internal class MatrixFrame(val grid:MatrixGrid){
    companion object{
        const val ALPHABET="0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ@#%+=:"
        fun tick(elapsed:Long,speed:Int,still:Boolean):Int=
            if(still||speed<=0)0 else ((elapsed.coerceAtLeast(0)%86_400_000L)*speed.coerceIn(0,200)/100/85).toInt()
        private fun hash(x:Int):Int{
            var v=x;v=(v xor (v ushr 16))*0x45d9f3b;v=(v xor (v ushr 16))*0x45d9f3b
            return (v xor (v ushr 16)) and Int.MAX_VALUE
        }
    }
    val x=FloatArray(grid.columns){(grid.left(it).toLong()+grid.left(it+1))/2f}
    val y=FloatArray(grid.rows){(grid.top(it).toLong()+grid.top(it+1))/2f}
    val glyphs=CharArray(grid.columns*grid.rows)
    val colors=IntArray(glyphs.size)
    private val seeds=IntArray(grid.columns){hash(it+127)}
    private val lengths=IntArray(grid.columns){4+seeds[it]%maxOf(1,grid.rows/2)}
    private val cycles=IntArray(grid.columns){grid.rows+lengths[it]+4+seeds[it]%11}
    private val trailColors=Array(grid.columns){IntArray(lengths[it])}
    private var backgroundColor=0
    private fun color(green:Int,head:Boolean):Int{
        val red=if(head)green*3/4 else green/14
        val blue=if(head)green*3/4 else green/5
        return 0xff000000.toInt() or (red shl 16) or (green shl 8) or blue
    }
    private fun prepareColors(level:Int){
        backgroundColor=color(19*level/100,false)
        for(col in trailColors.indices){
            val palette=trailColors[col]
            for(distance in palette.indices){
                val trail=1f-distance.toFloat()/palette.size
                palette[distance]=color((65+190*trail).toInt()*level/100,distance==0)
            }
        }
    }
    private var lastTick=-1
    private var lastIntensity=-1
    private val heads=IntArray(grid.columns){-1}
    private val trailEpochs=IntArray(grid.columns)
    // Diagnostics are per update, not retained telemetry.
    internal var glyphWrites=0
        private set
    internal var colorWrites=0
        private set
    /** Returns true only if the cell data changed. Same arrays reused for all ticks. */
    fun update(tick:Int,intensity:Int):Boolean{
        require(tick>=0)
        val level=intensity.coerceIn(0,100)
        glyphWrites=0;colorWrites=0
        if(tick==lastTick&&level==lastIntensity)return false
        val first=lastTick<0
        val recolor=lastIntensity!=level
        val backgroundEpoch=tick/12
        val backgroundChanged=first||backgroundEpoch!=lastTick/12
        if(recolor)prepareColors(level)
        for(col in 0 until grid.columns){
            val seed=seeds[col];val length=lengths[col];val cycle=cycles[col]
            val step=(tick.toLong()*(1+seed%3)/2+seed%cycle)
            val head=(step%cycle).toInt()
            // Keep the original Int conversion and overflow semantics of the glyph formula.
            val trailEpoch=step.toInt()/3
            val previousHead=heads[col]
            val trailChanged=first||trailEpoch!=trailEpochs[col]
            val headChanged=first||head!=previousHead
            heads[col]=head;trailEpochs[col]=trailEpoch
            if(!recolor&&!headChanged&&!trailChanged&&!backgroundChanged)continue
            val start=col*grid.rows
            // Outside the old and new trails neither the color nor the symbol
            // can change until the next background epoch (or intensity change).
            val from=if(recolor||backgroundChanged)0 else maxOf(0,minOf(head,previousHead)-length+1)
            val until=if(recolor||backgroundChanged)grid.rows else minOf(grid.rows,maxOf(head,previousHead)+1)
            for(row in from until until){
                val distance=head-row
                val oldDistance=previousHead-row
                val inTrail=distance in 0 until length
                val wasInTrail=!first&&oldDistance in 0 until length
                val i=start+row
                if(recolor||(headChanged&&(inTrail||wasInTrail))){
                    colors[i]=if(inTrail)trailColors[col][distance] else backgroundColor
                    colorWrites++
                }
                if(first||inTrail!=wasInTrail||(if(inTrail)trailChanged else backgroundChanged)){
                    glyphs[i]=ALPHABET[hash(seed xor (row*7919) xor ((if(inTrail)trailEpoch else backgroundEpoch)*31337))%ALPHABET.length]
                    glyphWrites++
                }
            }
        }
        lastTick=tick;lastIntensity=level
        return true
    }
}
