// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

internal data class ProcessSample(val uid: Int, val pid: Int, val rssKiB: Long?, val cpuTime: String?)
internal data class ServiceSample(val pkg: String, val name: String, val pid: Int, val foreground: Boolean)

/** Only retain numeric process data and names of services with a live process record. */
internal object NavigationManager {
    private val spaces = Regex("""\s+""")
    private val cpu = Regex("""(?:\d+-)?\d{1,2}:[0-5]\d:[0-5]\d""")
    private val service = Regex("""  \* ServiceRecord\{[a-fA-F0-9]+ u(\d+) ([\w.]+)/([\w.$:]+)(?: [^\n]*)?\}""")
    private val process = Regex("""    app=ProcessRecord\{[a-fA-F0-9]+ (\d+):.*""")

    fun processes(text: String, user: Int, pageSize: Long): List<ProcessSample>? {
        val lines = text.trim().lineSequence().iterator()
        if (lines.next().split(spaces) != listOf("UID","PID","RSS","TIME")) return null
        val seen = hashSetOf<Int>()
        val samples = mutableListOf<ProcessSample>()
        for (line in lines) {
            val fields = line.trim().split(spaces)
            if (fields.size != 4) return null
            val uid = fields[0].toIntOrNull() ?: return null
            val pid = fields[1].toIntOrNull() ?: return null
            if (pid <= 0 || !seen.add(pid)) return null
            if (uid / 100000 != user || uid % 100000 !in 10000..19999) continue
            // Some versions of toybox convert resident pages assuming 4 KiB.
            val rss = fields[2].toLongOrNull()?.takeIf { pageSize == 4096L && it >= 0 }
            samples.add(ProcessSample(uid,pid,rss,fields[3].takeIf(cpu::matches)))
        }
        return samples.takeIf { seen.isNotEmpty() }
    }

    fun services(text: String, user: Int): List<ServiceSample>? {
        if (!text.startsWith("ACTIVITY MANAGER SERVICES (dumpsys activity services)\n")) return null
        val result = mutableListOf<ServiceSample>()
        var sectionSeen = false
        var active = false
        var record: MatchResult? = null
        var pid: Int? = null
        var foreground = false
        fun finish() {
            val fields = record?.groupValues ?: return
            val id = pid ?: return
            if (id > 0) result.add(ServiceSample(fields[2],fields[3],id,foreground))
        }
        for (line in text.lineSequence()) {
            if (line.startsWith("  ") && !line.startsWith("   ")) {
                finish()
                record = null
                pid = null
                foreground = false
                if (line.startsWith("  User ")) {
                    active = line == "  User $user active services:"
                    if (line.endsWith(" active services:")) sectionSeen = true
                }
                if (active && line.startsWith("  * ServiceRecord{")) {
                    val match = service.matchEntire(line) ?: return null
                    if (match.groupValues[1].toIntOrNull() == user) record = match
                }
            } else if (record != null) {
                if (line.startsWith("    app=")) pid = process.matchEntire(line)?.groupValues?.get(1)?.toIntOrNull()
                if (line.startsWith("    isForeground=true ")) foreground = true
            }
        }
        finish()
        return result.takeIf { sectionSeen || text.trimEnd().endsWith("(nothing)") }
    }
}

internal data class BatchResult(
    val closed: List<NavigationTask>, val unconfirmed: List<NavigationTask>, val skipped: List<NavigationTask>
)

/** Only the identities explicitly confirmed by the user. Never add a new arrival. */
internal fun removeTaskBatch(
    confirmed: List<NavigationTask>, active: () -> Boolean,
    progress: (Int, Int) -> Unit, remove: (NavigationTask) -> Boolean
): BatchResult {
    val plan = confirmed.distinct()
    val closed = mutableListOf<NavigationTask>()
    val failed = mutableListOf<NavigationTask>()
    for ((index,task) in plan.withIndex()) {
        if (!active() || Thread.currentThread().isInterrupted) break
        val success = try {
            remove(task)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        } catch (_: Exception) {
            false
        }
        if (success) closed.add(task) else failed.add(task)
        progress(index + 1,plan.size)
    }
    return BatchResult(closed,failed,plan.drop(closed.size + failed.size))
}
