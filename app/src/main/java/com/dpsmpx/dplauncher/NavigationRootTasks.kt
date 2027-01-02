// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.os.SystemClock
import com.dpsmpx.dplauncher.core.NavigationTask
import com.dpsmpx.dplauncher.core.NavigationManager
import com.dpsmpx.dplauncher.core.BatchResult
import com.dpsmpx.dplauncher.core.removeTaskBatch
import com.dpsmpx.dplauncher.core.NavigationTaskPipe
import com.dpsmpx.dplauncher.core.NavigationTasks
import com.dpsmpx.dplauncher.core.RecentRanking
import com.dpsmpx.dplauncher.core.NavigationFreeform
import com.dpsmpx.dplauncher.core.WindowMove
import com.dpsmpx.dplauncher.core.WindowRequest
import com.dpsmpx.dplauncher.core.TaskWindow
import com.dpsmpx.dplauncher.core.NavigationSplit
import com.dpsmpx.dplauncher.core.SplitLayout
import com.dpsmpx.dplauncher.core.SplitPair
import com.dpsmpx.dplauncher.core.SplitAction
import com.dpsmpx.dplauncher.core.SplitRequest
import com.dpsmpx.dplauncher.core.WindowResult
import com.dpsmpx.dplauncher.core.TaskAction
import com.dpsmpx.dplauncher.core.TaskCommand
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/** No retained shell. Even a late grant must pass a fresh consent check before execution. */
internal object NavigationSu {
    const val ENABLED = "rootTasks"

    fun execute(command: TaskCommand, allowed: () -> Boolean, probe: Boolean = false): String? {
        if (!allowed() || Thread.currentThread().isInterrupted) return null
        val timeout = if (probe) 30000L else 3500L
        // Do not execute a stale action after a slow root-manager prompt.
        val mutating = command is TaskCommand.Focus || command is TaskCommand.Remove || command is TaskCommand.Stop ||
            command is TaskCommand.Split || command is TaskCommand.ExitSplit || command === TaskCommand.SwapSplit ||
            command is TaskCommand.WindowMode || command is TaskCommand.Resize
        val deadline = SystemClock.elapsedRealtime() + if (mutating) 1000L else timeout
        val script = """
            [ "$(/system/bin/id -u)" = 0 ] || exit 1
            echo DP_READY
            read -r reply && [ "${'$'}reply" = GO ] || exit 1
            exec ${command.command}
        """.trimIndent()
        val process = try {
            ProcessBuilder("su","-c",script).redirectErrorStream(true).start()
        } catch (_: Exception) { return null }
        val caller = Thread.currentThread()
        val work = FutureTask<String?> {
            process.inputStream.bufferedReader().use { input ->
                val output = NavigationTaskPipe.read(input,process.outputStream) {
                    !caller.isInterrupted && !Thread.currentThread().isInterrupted &&
                        SystemClock.elapsedRealtime() < deadline && allowed()
                } ?: return@FutureTask null
                if (process.waitFor() == 0) output else null
            }
        }
        return try {
            Thread(work,"DP-task-command").apply { isDaemon = true }.start()
            work.get(timeout,TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            caller.interrupt()
            null
        } catch (_: Exception) {
            null
        } finally {
            work.cancel(true)
            process.destroyForcibly()
        }
    }
}

internal data class NavigationTaskGroup(
    val label: String, val icon: Drawable, val tasks: List<NavigationTask>,
    val manageable: Boolean, val removable: Set<Int>,
    val windows: Map<Int,TaskWindow> = emptyMap()
)

internal data class SplitOptions(val labels: Map<NavigationTask,String>, val active: SplitPair?)

/** One short-lived backend per request. Caller owns the cancellation/lock token. */
internal class NavigationRootTasks(
    private val context: Context,
    private val allowed: () -> Boolean,
    private val run: (TaskCommand) -> String? = { NavigationSu.execute(it,allowed) }
) {
    private val pm = context.packageManager
    private val user = Process.myUid() / 100000

    private var transportFailed = false

    private fun query(command: TaskCommand): String? {
        if (Thread.currentThread().isInterrupted || !allowed()) return null
        return run(command).also { if (it == null) transportFailed = true }
    }

    private fun snapshot() = query(TaskCommand.Recents)?.let { NavigationTasks.parse(it,user) }

    private fun application(task: NavigationTask): ApplicationInfo? {
        if (task.user != user) return null
        return application(task.pkg,task.uid)
    }

    private fun application(pkg: String, uid: Int): ApplicationInfo? {
        if (pkg == context.packageName || uid / 100000 != user) return null
        val info = pm.getApplicationInfo(pkg,0)
        if (info.uid != uid || !info.enabled || info.flags and ApplicationInfo.FLAG_SUSPENDED != 0) return null
        if (pm.getLaunchIntentForPackage(pkg) == null) return null
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(pkg)
        if (pm.queryIntentActivities(home,PackageManager.MATCH_DEFAULT_ONLY).isNotEmpty()) return null
        return info
    }

    private fun manageable(info: ApplicationInfo): Boolean =
        info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0 &&
            pm.getPackagesForUid(info.uid)?.singleOrNull() == info.packageName &&
            context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
                .getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .none { it.resolveInfo.serviceInfo.packageName == info.packageName } &&
            context.getSystemService(android.app.admin.DevicePolicyManager::class.java)
                .activeAdmins.orEmpty().none { it.packageName == info.packageName } &&
            android.provider.Settings.Secure.getString(context.contentResolver,
                android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/') != info.packageName

    fun load(): List<NavigationTaskGroup>? {
        val recent = snapshot() ?: return null
        val tasks = recent.tasks
        val stacks = if (Build.VERSION.SDK_INT in 31..36) query(TaskCommand.Stacks).orEmpty() else ""
        val windows = if (Build.VERSION.SDK_INT in 35..36 && NavigationWindowActions.freeformSupported(context))
            NavigationSplit.layout(stacks,recent,user)?.windows.orEmpty() else emptyMap()
        return tasks.groupBy { it.pkg }.values.mapNotNull { group ->
            if (Thread.currentThread().isInterrupted || !allowed()) return null
            runCatching {
                val info = application(group.first()) ?: return@runCatching null
                val safe = runCatching { manageable(info) }.getOrDefault(false)
                val removable = if (!safe) emptySet() else group.filter {
                    NavigationTasks.standalone(stacks,it,Build.VERSION.SDK_INT)
                }.map { it.id }.toSet()
                val controls = if (safe && group.size == 1 && windows.containsKey(group.first()) &&
                    canReframe(group.first())) mapOf(group.first().id to windows.getValue(group.first())) else emptyMap()
                NavigationTaskGroup(pm.getApplicationLabel(info).toString().ifBlank { info.packageName },
                    pm.getApplicationIcon(info),group.filter { it.uid == info.uid },safe,removable,controls)
            }.getOrNull()
        }
    }

    private fun splitSupported() = Build.VERSION.SDK_INT in 35..36 &&
        NavigationSplit.supported(query(TaskCommand.WindowHelp).orEmpty(),Build.VERSION.SDK_INT)

    private fun layout(): SplitLayout? {
        val recent = snapshot() ?: return null
        return NavigationSplit.layout(query(TaskCommand.Stacks) ?: return null,recent,user)
    }

    private fun splitApp(task: NavigationTask): ApplicationInfo? = runCatching {
        application(task)?.takeIf { manageable(it) }
    }.getOrNull()

    /** Reframe only the exact, publicly launchable entry activity of one live task.
     * Never invoke a private activity, a deep link or a document via the shell. */
    private fun canReframe(task: NavigationTask): Boolean = runCatching {
        if (!NavigationFreeform.safeComponent(task.component) || task.user != user) return false
        val name = android.content.ComponentName.unflattenFromString(task.component) ?: return false
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(task.pkg)
        val info = pm.queryIntentActivities(intent,0).map { it.activityInfo }.singleOrNull {
            it.packageName == task.pkg && it.name == name.className
        } ?: return false
        info.applicationInfo.uid == task.uid && info.targetActivity == null && info.exported &&
            info.permission.isNullOrEmpty() && info.documentLaunchMode == 0 &&
            RecentRanking.effectiveEnabled(info.enabled,pm.getComponentEnabledSetting(name))
    }.getOrDefault(false)

    private fun taskWindow(task: NavigationTask): TaskWindow? {
        val recent = snapshot() ?: return null
        if (recent.tasks.singleOrNull { it.pkg == task.pkg } != task) return null
        return NavigationSplit.layout(query(TaskCommand.Stacks) ?: return null,recent,user)?.windows?.get(task)
    }

    /** The caller already launched the shortcut through LauncherApps. Only
     * adjust the exact foreground task during this brief launch transition. */
    fun afterShortcut(name: android.content.ComponentName, uid: Int, deadline: Long): WindowResult {
        if (Build.VERSION.SDK_INT !in 35..36 || uid / 100000 != user || !allowed() ||
            !NavigationWindowActions.freeformSupported(context)) return WindowResult.UNAVAILABLE
        repeat(6) { attempt ->
            if (attempt > 0) Thread.sleep(150)
            if (SystemClock.elapsedRealtime() >= deadline || !allowed()) return WindowResult.UNAVAILABLE
            val tasks = snapshot()?.tasks?.filter { it.pkg == name.packageName } ?: return WindowResult.UNAVAILABLE
            if (tasks.isEmpty()) return@repeat
            val task = tasks.singleOrNull() ?: return WindowResult.UNAVAILABLE
            if (task.uid != uid || android.content.ComponentName.unflattenFromString(task.component) != name ||
                splitApp(task) == null || !canReframe(task)) return WindowResult.UNAVAILABLE
            val current = taskWindow(task) ?: return@repeat
            if (!current.visible || !NavigationTasks.focused(query(TaskCommand.Foreground).orEmpty(),task))
                return@repeat
            if (current.floating) {
                val screen = NavigationWindowActions.screen(context) ?: return WindowResult.UNAVAILABLE
                return if (current.box.inside(screen) && current.box != screen) WindowResult.VERIFIED
                    else WindowResult.UNCONFIRMED
            }
            return performWindow(WindowRequest(current,WindowMove.FLOAT),deadline)
        }
        return WindowResult.UNAVAILABLE
    }

    fun performWindow(request: WindowRequest, focusUntil: Long? = null): WindowResult {
        val task = request.previous.task
        if (Build.VERSION.SDK_INT !in 35..36 || !allowed() || !NavigationWindowActions.freeformSupported(context) ||
            splitApp(task) == null || !canReframe(task)) return WindowResult.UNAVAILABLE
        val screen = NavigationWindowActions.screen(context) ?: return WindowResult.UNAVAILABLE
        val move = request.move
        val target = NavigationFreeform.place(screen,move,request.previous.box)
        val command = when (move) {
            WindowMove.FLOAT, WindowMove.EXPAND -> TaskCommand.WindowMode(task,move == WindowMove.FLOAT)
            else -> TaskCommand.Resize(task.id,target ?: return WindowResult.UNAVAILABLE)
        }
        if (!request.permits(taskWindow(task)) || !canReframe(task) ||
            screen != NavigationWindowActions.screen(context)) return WindowResult.UNAVAILABLE
        if (focusUntil != null && (!NavigationTasks.focused(query(TaskCommand.Foreground).orEmpty(),task) ||
                SystemClock.elapsedRealtime() >= focusUntil)) return WindowResult.UNAVAILABLE
        query(command) ?: return WindowResult.UNCONFIRMED
        repeat(6) { attempt ->
            if (transportFailed || !allowed() || Thread.currentThread().isInterrupted) return WindowResult.UNCONFIRMED
            Thread.sleep(if (attempt == 0) 250 else 200)
            val observed = taskWindow(task)
            if (request.confirmed(observed,screen,target) && allowed()) return WindowResult.VERIFIED
            // Some builds convert the task but leave it at full display size.
            // Revalidate the new mode and identity before applying initial bounds.
            if (attempt >= 1 && move == WindowMove.FLOAT && observed != null &&
                observed.task == task && observed.visible && observed.floating && observed.box == screen &&
                screen == NavigationWindowActions.screen(context)) {
                return when (performWindow(WindowRequest(observed,WindowMove.SMALL),focusUntil)) {
                    WindowResult.VERIFIED -> WindowResult.VERIFIED
                    else -> WindowResult.UNCONFIRMED
                }
            }
        }
        return WindowResult.UNCONFIRMED
    }

    fun splitOptions(): SplitOptions? {
        if (!splitSupported()) return null
        val layout = layout() ?: return null
        val choices = layout.active?.let { listOf(it.first,it.second) } ?: layout.available
        val labels = linkedMapOf<NavigationTask,String>()
        for (task in choices) {
            if (!allowed() || Thread.currentThread().isInterrupted) return null
            val app = splitApp(task) ?: continue
            labels[task] = pm.getApplicationLabel(app).toString().ifBlank { task.pkg }
        }
        if (layout.active != null && labels.size != 2) return null
        return SplitOptions(labels,layout.active)
    }

    fun performSplit(request: SplitRequest): WindowResult {
        val (first,second) = request.pair
        if (!splitSupported() || splitApp(first) == null || splitApp(second) == null ||
            layout()?.permits(request) != true) return WindowResult.UNAVAILABLE
        val command = when (request.action) {
            SplitAction.ENTER -> {
                // The system puts the foreground task in the first stage.
                // Do not launch an intent, or pair a different foreground app.
                if (!perform(first,TaskAction.FOCUS)) return WindowResult.UNCONFIRMED
                if (splitApp(first) == null || splitApp(second) == null ||
                    layout()?.permits(request) != true ||
                    !NavigationTasks.focused(query(TaskCommand.Foreground).orEmpty(),first))
                    return WindowResult.UNCONFIRMED
                TaskCommand.Split(second.id)
            }
            SplitAction.SWAP -> TaskCommand.SwapSplit
            SplitAction.EXPAND_FIRST -> TaskCommand.ExitSplit(first.id)
            SplitAction.EXPAND_SECOND -> TaskCommand.ExitSplit(second.id)
        }
        // SystemUI can acknowledge an unsupported request or post it asynchronously.
        // Never repeat a mutating command. Observe both tasks in fresh snapshots.
        query(command) ?: return WindowResult.UNCONFIRMED
        repeat(6) { attempt ->
            if (transportFailed || !allowed() || Thread.currentThread().isInterrupted)
                return WindowResult.UNCONFIRMED
            Thread.sleep(if (attempt == 0) 250 else 200)
            if (layout()?.confirms(request) == true && allowed()) return WindowResult.VERIFIED
        }
        return WindowResult.UNCONFIRMED
    }

    fun manager(): ManagerSnapshot? {
        val groups = load() ?: return null
        val samples = query(TaskCommand.Processes)?.let {
            NavigationManager.processes(it,user,android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE))
        }
        val services = if (samples == null) null else query(TaskCommand.Services)?.let {
            NavigationManager.services(it,user)
        }
        val byUid = samples.orEmpty().groupBy { it.uid }
        val byPackage = services.orEmpty().groupBy { it.pkg }
        val tasks = groups.associateBy { it.tasks.first().pkg }
        val apps = mutableListOf<ManagedApp>()
        for (uid in (groups.map { it.tasks.first().uid } + byUid.keys).distinct()) {
            if (!allowed() || Thread.currentThread().isInterrupted) return null
            val pkg = runCatching { pm.getPackagesForUid(uid)?.singleOrNull() }.getOrNull() ?: continue
            val group = tasks[pkg]?.takeIf { it.tasks.first().uid == uid }
            val label = group?.label ?: runCatching {
                application(pkg,uid)?.let { pm.getApplicationLabel(it).toString() }
            }.getOrNull() ?: continue
            val processes = if (samples != null) byUid[uid].orEmpty() else null
            val matched = if (services == null) null else byPackage[pkg].orEmpty().filter { service ->
                processes.orEmpty().any { it.pid == service.pid }
            }
            apps.add(ManagedApp(label,pkg,group,processes,matched))
        }
        // Keep tasks with shared or unresolvable UIDs, but never assign ambiguous metrics.
        val known = apps.map { it.pkg }.toSet()
        for ((pkg,group) in tasks) if (pkg !in known) apps.add(ManagedApp(group.label,pkg,group,null,null))
        return ManagerSnapshot.memory(context).copy(apps=apps,processAccess=samples!=null,serviceAccess=services!=null)
    }

    fun closeAll(confirmed: List<NavigationTask>, progress: (Int,Int) -> Unit): BatchResult =
        removeTaskBatch(confirmed,{ allowed() && !transportFailed },progress) { perform(it,TaskAction.REMOVE) }

    fun perform(task: NavigationTask, action: TaskAction): Boolean {
        if (task.user != user || task.pkg == context.packageName) return false
        if (action == TaskAction.REMOVE && !NavigationTasks.standalone(
                query(TaskCommand.Stacks) ?: return false,task,Build.VERSION.SDK_INT)) return false
        if (task !in (snapshot()?.tasks ?: return false)) return false
        val info = application(task) ?: return false
        if (action != TaskAction.FOCUS && !manageable(info)) return false
        val command = when (action) {
            TaskAction.FOCUS -> TaskCommand.Focus(task.id)
            TaskAction.REMOVE -> TaskCommand.Remove(task.id)
            TaskAction.STOP -> TaskCommand.Stop(user,task.pkg)
        }
        val response = query(command) ?: return false
        if (response.isNotBlank() && !(action == TaskAction.FOCUS &&
            response.trim() == "Setting focus to task ${task.id}")) return false
        repeat(3) { attempt ->
            if (attempt > 0) Thread.sleep(150)
            val confirmed = when (action) {
                TaskAction.FOCUS -> NavigationTasks.focused(query(TaskCommand.Foreground) ?: return false,task)
                TaskAction.REMOVE -> task.id !in (snapshot()?.allIds ?: return false)
                TaskAction.STOP -> {
                    val updated = pm.getApplicationInfo(task.pkg,0)
                    updated.uid == task.uid && updated.flags and ApplicationInfo.FLAG_STOPPED != 0 &&
                        NavigationTasks.uidGone(query(TaskCommand.Uids) ?: return false,task.uid)
                }
            }
            if (confirmed) return true
        }
        return false
    }
}
