// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

internal enum class SplitAction { ENTER, SWAP, EXPAND_FIRST, EXPAND_SECOND }
internal data class SplitPair(val first: NavigationTask, val second: NavigationTask) {
    init { require(first.user == second.user && first.id != second.id) }
    fun reversed() = SplitPair(second,first)
}
internal data class SplitRequest(val pair: SplitPair, val action: SplitAction)
internal enum class WindowResult { VERIFIED, UNAVAILABLE, UNCONFIRMED }

/** Only act on a single, visible, unambiguous default-display pair.
 * Ids alone cannot distinguish recycled tasks or another profile. */
internal data class SplitLayout(
    val available: List<NavigationTask>,
    val visibleFullscreen: Set<NavigationTask>,
    val active: SplitPair?,
    val windows: Map<NavigationTask,TaskWindow> = emptyMap()
) {
    fun permits(request: SplitRequest) = when (request.action) {
        SplitAction.ENTER -> active == null && request.pair.first in available && request.pair.second in available
        else -> active == request.pair
    }

    fun confirms(request: SplitRequest): Boolean = when (request.action) {
        SplitAction.ENTER -> active == request.pair
        SplitAction.SWAP -> active == request.pair.reversed()
        SplitAction.EXPAND_FIRST, SplitAction.EXPAND_SECOND -> active == null &&
            request.pair.first in available && request.pair.second in available &&
            (if (request.action == SplitAction.EXPAND_FIRST) request.pair.first else request.pair.second) in visibleFullscreen
    }
}

internal object NavigationSplit {
    private val root = Regex("""RootTask id=(\d+) bounds=(\S+) displayId=(\d+) userId=(\d+)""")
    private val leaf = Regex("""  taskId=(\d+): (\S+) bounds=(\S+) userId=(\d+) visible=(true|false)(?: .*)?""")
    private val rect = Regex("""\[(\d+),(\d+)]\[(\d+),(\d+)]""")
    private data class Child(val task: NavigationTask, val bounds: WindowBox, val visible: Boolean)

    private fun bounds(value: String): WindowBox? {
        val fields = rect.matchEntire(value)?.groupValues ?: return null
        val b = fields.drop(1).map { it.toIntOrNull() ?: return null }
        if (b[0] >= b[2] || b[1] >= b[3]) return null
        return WindowBox(b[0],b[1],b[2],b[3])
    }

    /** Require a complete command group, including an explicit way out. */
    fun supported(help: String, api: Int): Boolean {
        if (api !in 35..36) return false
        val lines = help.lines()
        val at = lines.indices.singleOrNull { lines[it].trim() == "splitscreen" } ?: return false
        if (lines.take(at).none { it.trim() == "Window Manager Shell commands:" }) return false
        val indent = lines[at].indexOfFirst { !it.isWhitespace() }
        val commands = lines.drop(at+1).takeWhile { it.indexOfFirst { c -> !c.isWhitespace() } > indent }
            .map { it.trim() }
        return "moveToSideStage <taskId> <SideStagePosition>" in commands &&
            "switchSplitPosition" in commands && "exitSplitScreen <taskId>" in commands
    }

    /** am stack list reports root bounds and one line per leaf. A split
     * has two distinct, visible leaves in the same root, not two recents. */
    fun layout(stacks: String, snapshot: NavigationTasks.Snapshot, user: Int): SplitLayout? {
        val tasks = snapshot.tasks.filter { it.user == user && it.id in snapshot.resizable }.associateBy { it.id }
        val roots = stacks.split("RootTask id=").drop(1)
        if (roots.isEmpty()) return null
        val seen = mutableSetOf<Int>()
        val fullscreen = mutableSetOf<NavigationTask>()
        val visible = mutableSetOf<NavigationTask>()
        val windows = mutableMapOf<NavigationTask,TaskWindow>()
        var active: SplitPair? = null
        for (block in roots) {
            val lines = block.lines()
            val header = root.matchEntire("RootTask id=" + lines.first())?.groupValues ?: return null
            val children = lines.filter { it.trimStart().startsWith("taskId=") }
            val group = mutableListOf<Child>()
            if (header[3] != "0") continue
            val shownGroup = children.size > 1 && children.any { it.contains(" visible=true") }
            if (header[4].toIntOrNull() != user) {
                if (shownGroup) return null
                continue
            }
            for (line in children) {
                val match = leaf.matchEntire(line)?.groupValues ?: continue
                val id = match[1].toIntOrNull() ?: return null
                if (!seen.add(id)) return null
                val task = tasks[id] ?: continue
                if (match[4].toIntOrNull() != user || !match[2].startsWith(task.pkg+"/")) continue
                group.add(Child(task,bounds(match[3]) ?: continue,match[5] == "true"))
            }
            if (shownGroup) {
                if (active != null || children.size != 2 || group.size != 2) return null
                val box = bounds(header[2]) ?: return null
                if (!group.all { it.visible && it.bounds.inside(box) }) return null
                val (a,b) = group
                active = when {
                    a.bounds.before(b.bounds) -> SplitPair(a.task,b.task)
                    b.bounds.before(a.bounds) -> SplitPair(b.task,a.task)
                    else -> return null
                }
            } else if (children.size == 1 && group.size == 1) {
                val child = group.first()
                if (header[1].toIntOrNull() != child.task.id || bounds(header[2]) != child.bounds) continue
                val config = lines.singleOrNull { it.startsWith(" configuration=") } ?: continue
                val floating = when {
                    " mWindowingMode=fullscreen " in config -> false
                    " mWindowingMode=freeform " in config -> true
                    else -> continue
                }
                if (child.task.id in snapshot.singleLauncher && " mActivityType=standard " in config)
                    windows[child.task] = TaskWindow(child.task,child.bounds,floating,child.visible)
                if (floating) continue
                fullscreen.add(child.task)
                if (child.visible) visible.add(child.task)
            }
        }
        return SplitLayout(snapshot.tasks.filter { it in fullscreen },visible,active,windows)
    }
}
