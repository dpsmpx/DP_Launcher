// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Adapter positions are actual slot IDs, including empty cells. */
object GridSlots{
    fun count(columns:Int,minimumRows:Int,lastExclusive:Int):Int{
        require(columns>0&&minimumRows>0&&lastExclusive in 0..Workspace.MAX_SLOT+1)
        return maxOf(minimumRows,(lastExclusive+columns-1)/columns+1)*columns
    }
    /** A desktop that fits its physical viewport must not gain a blank row
     * merely because a shortcut occupies its bottom row. Keep the spare
     * placement row only for a genuinely overflowing desktop. Folders retain
     * their original count() behavior. */
    fun desktopCount(columns:Int,viewportRows:Int,lastExclusive:Int):Int{
        require(columns>0&&viewportRows>0&&lastExclusive in 0..Workspace.MAX_SLOT+1)
        val capacity=columns*viewportRows
        return if(lastExclusive<=capacity)capacity else count(columns,viewportRows,lastExclusive)
    }
    fun visibleChildIndex(position:Int,first:Int,children:Int):Int?=
        (position-first).takeIf{position>=0&&first>=0&&it in 0 until children}
}
