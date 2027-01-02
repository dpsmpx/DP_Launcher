// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

internal data class WindowBox(val x: Int, val y: Int, val right: Int, val bottom: Int) {
    init { require(x >= 0 && y >= 0 && right > x && bottom > y) }
    val width get() = right - x
    val height get() = bottom - y
    fun inside(box: WindowBox) = x >= box.x && y >= box.y && right <= box.right && bottom <= box.bottom
    fun before(other: WindowBox) =
        (right <= other.x && y == other.y && bottom == other.bottom) ||
        (bottom <= other.y && x == other.x && right == other.right)
}

internal enum class WindowMove { FLOAT, EXPAND, TOP_LEFT, BOTTOM_RIGHT, SMALL, LARGE }
internal data class TaskWindow(val task: NavigationTask, val box: WindowBox, val floating: Boolean, val visible: Boolean)
internal data class WindowRequest(val previous: TaskWindow, val move: WindowMove) {
    fun permits(current: TaskWindow?) = current == previous && when (move) {
        WindowMove.FLOAT -> !previous.floating
        WindowMove.EXPAND -> previous.floating
        else -> previous.floating && previous.visible
    }

    /** Do not count a second task, a re-used id or a fullscreen fallback as success. */
    fun confirmed(current: TaskWindow?, screen: WindowBox, target: WindowBox?): Boolean {
        if (current == null || current.task != previous.task || !current.visible) return false
        if (move == WindowMove.EXPAND) return !current.floating && current.box == screen
        if (!current.floating || !current.box.inside(screen) || current.box == screen) return false
        return move == WindowMove.FLOAT || current.box == target
    }
}

internal object NavigationFreeform {
    // No quoted arguments, package aliases, nested classes or shell metacharacters.
    private val className = Regex("""\.?[A-Za-z_][A-Za-z0-9_]*(?:\.[A-Za-z_][A-Za-z0-9_]*)*""")
    fun safeComponent(value: String) = TaskCommand.packagePattern.matches(value.substringBefore('/')) &&
        className.matches(value.substringAfter('/',""))

    // A public launcher activity can also display a deep link or a document.
    // Only re-launch it if the original task itself came from a launcher intent.
    private val launcher = Regex("""    intent=\{act=android\.intent\.action\.MAIN cat=\[android\.intent\.category\.LAUNCHER] """ +
        """flg=0x([a-fA-F0-9]+) (?:xflg=0x[a-fA-F0-9]+ )?(?:pkg=(\S+) )?cmp=(\S+)(?: bnds=(?:\[-?\d+,-?\d+]){2})?\}""")
    fun launcherIntent(line: String, component: String): Boolean {
        val fields = launcher.matchEntire(line)?.groupValues ?: return false
        val flags = fields[1].toLongOrNull(16) ?: return false
        return flags in 0..0xffffffffL && flags and 0x00080000L == 0L && // FLAG_ACTIVITY_NEW_DOCUMENT
            (fields[2].isEmpty() || fields[2] == component.substringBefore('/')) && fields[3] == component
    }

    /** Keep the title bar reachable and leave room for Android navigation. */
    fun place(screen: WindowBox, move: WindowMove, current: WindowBox? = null): WindowBox? {
        val w = screen.width
        val h = screen.height
        if (w !in 240..32768 || h !in 240..32768) return null
        val wide = w * 92 / 100
        val tall = h * 80 / 100
        val (width,height) = when (move) {
            WindowMove.EXPAND -> return null
            WindowMove.LARGE -> wide to tall
            WindowMove.BOTTOM_RIGHT,WindowMove.TOP_LEFT -> {
                if (current == null) return null
                current.width.coerceAtMost(wide) to current.height.coerceAtMost(tall)
            }
            else -> if (w < h) w * 80 / 100 to h * 60 / 100 else w * 60 / 100 to h * 76 / 100
        }
        val (left,top) = when (move) {
            WindowMove.TOP_LEFT -> w / 25 to h / 10
            WindowMove.BOTTOM_RIGHT -> w - w / 25 - width to h - h / 10 - height
            else -> (w-width)/2 to (h-height)/2
        }
        val x = screen.x + left
        val y = screen.y + top
        return WindowBox(x,y,x+width,y+height)
    }
}
