// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Identity of a system recents entry. The token changes when Android reuses an ID. */
internal data class NavigationTask(
    val user: Int, val id: Int, val token: String, val component: String, val uid: Int
) {
    val pkg get() = component.substringBefore('/')
}

internal enum class TaskAction { FOCUS, REMOVE, STOP }

/** Only fixed operations and validated arguments can reach su. */
internal sealed class TaskCommand(val command: String) {
    object WindowHelp : TaskCommand("$SHELL help")
    class Split(id: Int) : TaskCommand("$SHELL splitscreen moveToSideStage ${positive(id)} 1")
    object SwapSplit : TaskCommand("$SHELL splitscreen switchSplitPosition")
    class ExitSplit(id: Int) : TaskCommand("$SHELL splitscreen exitSplitScreen ${positive(id)}")
    class WindowMode(task: NavigationTask, floating: Boolean) : TaskCommand(
        "/system/bin/am start --user ${task.user.also { require(it in 0..21473) }} --display 0 " +
        "--task ${positive(task.id)} --windowingMode ${if (floating) 5 else 1} -f 0x30000000 " +
        "-a android.intent.action.MAIN -c android.intent.category.LAUNCHER " +
        "-n ${task.component.also { require(NavigationFreeform.safeComponent(it)) }}"
    )
    class Resize(id: Int, box: WindowBox) : TaskCommand(
        "/system/bin/am task resize ${positive(id)} ${box.x} ${box.y} ${box.right} ${box.bottom}"
    )
    object Recents : TaskCommand("/system/bin/dumpsys activity recents")
    object Stacks : TaskCommand("/system/bin/am stack list")
    object Foreground : TaskCommand("/system/bin/dumpsys activity activities")
    object Uids : TaskCommand("/system/bin/ps -A -o UID")
    object Processes : TaskCommand("/system/bin/ps -A -o UID,PID,RSS,TIME")
    object Services : TaskCommand("/system/bin/dumpsys activity services")
    class Focus(id: Int) : TaskCommand("/system/bin/am task focus ${positive(id)}")
    class Remove(id: Int) : TaskCommand("/system/bin/am stack remove ${positive(id)}")
    class Stop(user: Int, pkg: String) : TaskCommand(
        "/system/bin/am force-stop --user ${user.also { require(it >= 0) }} ${pkg.also { require(packagePattern.matches(it)) }}"
    )
    companion object {
        private const val SHELL = "/system/bin/dumpsys activity service com.android.systemui/.SystemUIService WMShell"
        val packagePattern = Regex("""[a-zA-Z][a-zA-Z0-9_]*(?:\.[a-zA-Z][a-zA-Z0-9_]*)+""")
        private fun positive(id: Int) = id.also { require(it > 0) }
    }
}

/** Text formats are not a public API. Reject malformed or ambiguous snapshots. */
internal object NavigationTasks {
    private val header = Regex("""  \* Recent #(\d+): Task(?:Record)?\{([a-fA-F0-9]+) #(\d+)(?: (.*))?\}""")
    private val owner = Regex("""    userId=(\d+) effectiveUid=(\S+) .*""")
    private val uidTag = Regex("""u(\d+)a(\d+)""")
    private val activity = Regex("""    (?:realActivity|mActivityComponent)=([a-zA-Z0-9_.]+/[a-zA-Z0-9_.$]+)""")
    private val resumed = Regex("""(?:topResumedActivity=|mResumedActivity:\s+|ResumedActivity:\s+)ActivityRecord\{\S+ u(\d+) \S+ t(\d+)(?:[ }].*)""")

    data class Snapshot(val tasks: List<NavigationTask>, val allIds: Set<Int>, val resizable: Set<Int> = emptySet(),
                        val singleLauncher: Set<Int> = emptySet())

    private fun appUid(value: String, user: Int): Int? {
        val tagged = uidTag.matchEntire(value)
        val appId = if (tagged != null) {
            if (tagged.groupValues[1].toIntOrNull() != user) return null
            val offset = tagged.groupValues[2].toIntOrNull() ?: return null
            if (offset !in 0..9999) return null
            10000 + offset
        } else {
            val uid = value.toIntOrNull() ?: return null
            if (uid / 100000 != user || uid % 100000 !in 10000..19999) return null
            uid % 100000
        }
        return user * 100000 + appId
    }

    fun parse(text: String, user: Int): Snapshot? {
        if (user !in 0..21473 || !text.startsWith("ACTIVITY MANAGER RECENT TASKS (dumpsys activity recents)\n")) return null
        val ids = mutableSetOf<Int>()
        val tasks = mutableListOf<NavigationTask>()
        var task: MatchResult? = null
        var uid: Int? = null
        var sawOwner = false
        var component: String? = null
        var excluded = false
        var knownComponents = 0
        val resizable = mutableSetOf<Int>()
        val singleLauncher = mutableSetOf<Int>()
        var activities: String? = null
        var baseIntent: String? = null
        var live = false
        var resize = false
        fun finish() {
            val record = task ?: return
            val appUid = uid ?: return
            val name = component ?: return
            if (!excluded && TaskCommand.packagePattern.matches(name.substringBefore('/'))) {
                val id = record.groupValues[3].toInt()
                tasks.add(NavigationTask(user,id,record.groupValues[2],name,appUid))
                if (resize && live) {
                    resizable.add(id)
                    val records = activities.orEmpty()
                    if (NavigationFreeform.launcherIntent(baseIntent.orEmpty(),name) &&
                        records.endsWith("}]") && records.count { it == '{' } == 1 &&
                        " u$user $name t$id}" in records) singleLauncher.add(id)
                }
            }
        }
        for (line in text.lineSequence()) {
            if (line.startsWith("  Visible recent tasks")) break
            if (line.startsWith("  * Recent #")) {
                if (task != null && !sawOwner) return null
                finish()
                val match = header.matchEntire(line) ?: return null
                if (match.groupValues[1].toIntOrNull() != ids.size) return null
                val id = match.groupValues[3].toIntOrNull() ?: return null
                if (!ids.add(id)) return null
                val attrs = match.groupValues[4]
                excluded = id < 1 || (attrs.startsWith("type=") && attrs.substringBefore(' ') != "type=standard")
                uid = null
                component = null
                sawOwner = false
                activities = null
                baseIntent = null
                live = false
                resize = false
                task = match
            } else if (task != null) {
                if (!sawOwner) {
                    val info = owner.matchEntire(line) ?: return null
                    sawOwner = true
                    if (info.groupValues[1].toIntOrNull() == user) uid = appUid(info.groupValues[2],user)
                } else if (line.startsWith("    mActivityComponent=") || line.startsWith("    realActivity=")) {
                    if (component != null) return null
                    component = activity.matchEntire(line)?.groupValues?.get(1) ?: return null
                    knownComponents++
                } else if (line.startsWith("    Activities=")) {
                    activities = line
                    live = line.startsWith("    Activities=[ActivityRecord{")
                } else if (line.startsWith("    mResizeMode=")) {
                    resize = line.endsWith(" isResizeable=true") &&
                        line.substringAfter('=').substringBefore(' ') in setOf(
                            "RESIZE_MODE_RESIZEABLE","RESIZE_MODE_RESIZEABLE_VIA_SDK_VERSION")
                } else if (line.startsWith("    intent={")) {
                    baseIntent = if (baseIntent == null) line else ""
                    val flags = Regex("""\bflg=0x([a-fA-F0-9]+)""").find(line)?.groupValues?.get(1)?.toLongOrNull(16)
                    if (flags != null && flags and 0x00800000L != 0L) excluded = true // EXCLUDE_FROM_RECENTS
                }
            }
        }
        if (ids.isEmpty() || !sawOwner || knownComponents == 0) return null
        finish()
        return Snapshot(tasks,ids,resizable,singleLauncher)
    }

    fun focused(dump: String, task: NavigationTask): Boolean {
        // Each task can have its own topResumedActivity, including the
        // fullscreen activity behind a focused freeform window. AOSP prints
        // getTopResumedActivity() separately as a single global summary.
        fun matches(entry: MatchResult) = entry.groupValues[1].toIntOrNull() == task.user &&
            entry.groupValues[2].toIntOrNull() == task.id
        var summary = false
        var found = false
        var other = false
        for (line in dump.lineSequence()) {
            val value = line.trim()
            if (value.startsWith("ResumedActivity:")) {
                if (summary || !matches(resumed.matchEntire(value) ?: return false)) return false
                summary = true
            } else {
                val entry = resumed.matchEntire(value) ?: continue
                if (matches(entry)) found = true else other = true
            }
        }
        return if (summary) found || !other else found && !other
    }

    // Before Android 12 stack remove can remove an entire stack. Even on
    // newer versions require a standalone root with exactly one matching leaf.
    fun standalone(stacks: String, task: NavigationTask, api: Int): Boolean {
        if (api !in 31..36) return false
        val root = stacks.split("RootTask id=").drop(1).singleOrNull {
            it.startsWith("${task.id} ") && it.substringBefore('\n').endsWith(" displayId=0 userId=${task.user}")
        } ?: return false
        val leaf = root.lineSequence().filter { it.trimStart().startsWith("taskId=") }.singleOrNull() ?: return false
        return leaf.startsWith("  taskId=${task.id}: ${task.pkg}/") && leaf.contains(" userId=${task.user} ")
    }

    fun uidGone(output: String, uid: Int): Boolean {
        val lines = output.trim().lines().map { it.trim() }
        if (lines.first() != "UID" || lines.size < 2) return false
        val ids = lines.drop(1).map { it.toIntOrNull() ?: return false }
        return 0 in ids && uid !in ids
    }
}

/** One readiness marker, then one acknowledgement. Never accept a prompt as task data. */
internal object NavigationTaskPipe {
    const val LIMIT = 2 * 1024 * 1024
    fun read(input: java.io.Reader, reply: java.io.OutputStream, allowed: () -> Boolean): String? {
        for (ch in "DP_READY\n") if (input.read() != ch.code) return null
        if (!allowed()) return null
        reply.use { it.write("GO\n".toByteArray()) }
        val output = StringBuilder()
        val block = CharArray(4096)
        while (true) {
            val count = input.read(block)
            if (count < 0) return output.toString()
            if (output.length + count > LIMIT) return null
            output.append(block,0,count)
        }
    }
}
