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
    private var lastTick=-1
    private var lastIntensity=-1
    /** Returns true only if the cell data changed. Same arrays reused for all ticks. */
    fun update(tick:Int,intensity:Int):Boolean{
        require(tick>=0)
        val level=intensity.coerceIn(0,100)
        if(tick==lastTick&&level==lastIntensity)return false
        lastTick=tick;lastIntensity=level
        for(col in 0 until grid.columns){
            val seed=seeds[col];val length=lengths[col];val cycle=cycles[col]
            val step=(tick.toLong()*(1+seed%3)/2+seed%cycle)
            val head=(step%cycle).toInt()
            for(row in 0 until grid.rows){
                val distance=head-row
                val trail=if(distance in 0 until length)1f-distance.toFloat()/length else 0f
                val green=(if(trail>0f)65+190*trail else 19f).toInt()*level/100
                val red=if(distance==0)green*3/4 else green/14
                val blue=if(distance==0)green*3/4 else green/5
                val i=col*grid.rows+row
                colors[i]=0xff000000.toInt() or (red shl 16) or (green shl 8) or blue
                glyphs[i]=ALPHABET[hash(seed xor (row*7919) xor ((if(trail>0f)step.toInt()/3 else tick/12)*31337))%ALPHABET.length]
            }
        }
        return true
    }
}
