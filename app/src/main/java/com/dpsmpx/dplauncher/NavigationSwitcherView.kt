// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.dpsmpx.dplauncher.core.SwitcherSelection
import com.dpsmpx.dplauncher.core.NavigationTask
import com.dpsmpx.dplauncher.core.TaskAction
import com.dpsmpx.dplauncher.core.SplitAction
import com.dpsmpx.dplauncher.core.SplitPair
import com.dpsmpx.dplauncher.core.SplitRequest
import com.dpsmpx.dplauncher.core.TaskWindow
import com.dpsmpx.dplauncher.core.WindowMove
import com.dpsmpx.dplauncher.core.WindowRequest
import com.dpsmpx.dplauncher.core.BatchResult
import kotlin.math.roundToInt

internal sealed interface SwitchTarget {
    object Home : SwitchTarget
    object Overview : SwitchTarget
    object Windows : SwitchTarget
    object ToggleSplit : SwitchTarget
    class Split(val request: SplitRequest) : SwitchTarget
    class Reframe(val request: WindowRequest) : SwitchTarget
    class LaunchWindow(val card: NavigationRecents.Card) : SwitchTarget
    object Manager : SwitchTarget
    object LeaveManager : SwitchTarget
    class CloseAll(val tasks: List<NavigationTask>) : SwitchTarget
    object CancelBatch : SwitchTarget
    object Stay : SwitchTarget
    object Cancel : SwitchTarget
    class Task(val task: NavigationTask, val action: TaskAction = TaskAction.FOCUS) : SwitchTarget
    class App(val card: NavigationRecents.Card) : SwitchTarget
}

/** While held, the original strip owns the touch stream. Only an explicit
 * Stay release makes this window touchable. No data from other windows. */
@android.annotation.SuppressLint("ViewConstructor") // Created only by the accessibility service.
internal class NavigationSwitcherView(context: Context, private val choose: (SwitchTarget) -> Unit) :
    FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).roundToInt()
    private val material = DpMaterial(context)
    private val colors = material.colors
    private val navigation = LinearLayout(context)
    private val controls = LinearLayout(context)
    private val panel = LinearLayout(context)
    private val content = material.column()
    private val rows = LinearLayout(context)
    private val scroll = ScrollView(context)
    private val selection = SwitcherSelection<View>(dp(10).toFloat())
    private val bounds = Rect()
    private val location = IntArray(2)
    private var lastX = 0f
    private var lastY = 0f
    private var alignBottom = true
    private val stay: TextView
    private val windowsButton = button(R.string.nav_windows,SwitchTarget.Windows)
    private val managerButton = button(R.string.nav_manager,SwitchTarget.Manager)
    private var restoreList: (() -> Unit)? = null
    private var progressLabel: TextView? = null
    private val heading = label(R.string.nav_switcher_history)
    private var taskGroups: List<NavigationTaskGroup>? = null
    private var back: (() -> Unit)? = null
    var pinned = false
        private set

    private fun label(id: Int, vararg args: Any) = material.text(DpMaterial.Type.SUPPORT,colors.secondaryText).apply {
        text = AppLanguage.text(context,id,*args)
        gravity = Gravity.CENTER
        setPadding(dp(8),dp(6),dp(8),dp(6))
    }

    private fun button(id: Int, target: SwitchTarget, vararg args: Any) = material.button(when {
        id == R.string.nav_switcher_history -> DpMaterial.Action.ROW
        target == SwitchTarget.Stay -> DpMaterial.Action.FILLED
        target == SwitchTarget.Home || target == SwitchTarget.Manager -> DpMaterial.Action.TONAL
        id == R.string.nav_tasks_confirm -> DpMaterial.Action.DANGER
        else -> DpMaterial.Action.TEXT
    }).apply {
        text = AppLanguage.text(context,id,*args)
        tag = target
        isFocusable = true
        setPaddingRelative(dp(6),dp(6),dp(6),dp(6))
        setOnClickListener { if (pinned) choose(target) }
    }

    init {
        setBackgroundColor(0x66000000)
        setOnClickListener { if (pinned) choose(SwitchTarget.Cancel) }
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(dp(10),dp(8),dp(10),dp(8))
        panel.background = material.shape(colors.container,28)
        panel.isClickable = true
        panel.elevation = dp(8).toFloat()
        addView(panel,LayoutParams(-1,-1,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        panel.addView(heading.apply {
            material.type(this,DpMaterial.Type.SECTION)
            setPadding(dp(8),dp(6),dp(8),dp(10))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        },LinearLayout.LayoutParams(-1,-2))
        rows.orientation = LinearLayout.VERTICAL
        content.gravity = Gravity.BOTTOM
        scroll.isFillViewport = true
        content.addView(rows,material.fullWidth())
        scroll.addView(content,LayoutParams(-1,-2))
        panel.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        navigation.addView(button(R.string.nav_action_home,SwitchTarget.Home),LinearLayout.LayoutParams(0,-1,1f))
        navigation.addView(button(R.string.nav_switcher_overview,SwitchTarget.Overview),LinearLayout.LayoutParams(0,-1,1f))
        panel.addView(navigation,LinearLayout.LayoutParams(-1,-2))
        controls.addView(button(R.string.nav_switcher_hide,SwitchTarget.Cancel),LinearLayout.LayoutParams(0,-1,1f))
        stay = button(R.string.nav_switcher_stay,SwitchTarget.Stay)
        controls.addView(stay,LinearLayout.LayoutParams(0,-1,1f))
        windowsButton.visibility = GONE
        controls.addView(windowsButton,LinearLayout.LayoutParams(0,-1,1f))
        managerButton.visibility = GONE
        controls.addView(managerButton,LinearLayout.LayoutParams(0,-1,1f))
        panel.addView(controls,material.fullWidth(4))
        rows.addView(label(R.string.nav_carousel_loading))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val windowWidth = MeasureSpec.getSize(widthMeasureSpec)
        val windowHeight = MeasureSpec.getSize(heightMeasureSpec)
        val pad = if (windowHeight < dp(400) || windowWidth <= dp(340)) dp(4) else dp(16)
        panel.layoutParams.apply {
            this.width = minOf(dp(420),windowWidth-2*pad).coerceAtLeast(1)
            this.height = minOf(dp(600),windowHeight-2*pad).coerceAtLeast(1)
            (this as LayoutParams).bottomMargin = pad
        }
        super.onMeasure(widthMeasureSpec,heightMeasureSpec)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed,left,top,right,bottom)
        if (alignBottom) {
            // Pinning may move several lines of actions below the list.
            // Keep at least the newest row visible, even at 200% in landscape.
            val newest = rows.getChildAt(rows.childCount - 1)?.height ?: 0
            val listHeight = maxOf(newest,scroll.height / 2).coerceAtMost(scroll.height)
            val offset = if (navigation.parent === content) rows.bottom - listHeight else content.height
            scroll.scrollTo(0,offset.coerceAtLeast(0))
            alignBottom = false
        }
    }

    fun showHistory(cards: List<NavigationRecents.Card>, allowed: Boolean) {
        restoreList = { showHistory(cards,allowed) }
        content.gravity = Gravity.BOTTOM
        back = null
        if (pinned) {
            windowsButton.visibility = VISIBLE
            managerButton.visibility = VISIBLE
        }
        // Keep a deliberate hover over stationary controls during a late load.
        if (selection.selected == null || selection.selected?.tag is SwitchTarget.App) clearSelection()
        heading.text = AppLanguage.text(context,R.string.nav_switcher_history)
        rows.removeAllViews()
        val windowActions = pinned && allowed && NavigationWindowActions.freeformSupported(context)
        if (!allowed || cards.isEmpty()) {
            rows.addView(label(if (allowed) R.string.nav_feedback_empty else R.string.nav_switcher_no_access))
        } else for (card in cards.asReversed()) {
            if (!windowActions) addApp(card.label,card.icon,SwitchTarget.App(card))
            else addWithActions(card.label,card.icon,SwitchTarget.App(card)) {
                page(card.label) { showHistory(cards,allowed) }
                info(AppLanguage.text(context,R.string.nav_float_hint))
                rows.addView(button(R.string.nav_float_request,SwitchTarget.LaunchWindow(card)).apply {
                    filterTouchesWhenObscured = true
                })
            }
        }
        alignBottom = true
    }

    private fun appButton(title: String, icon: android.graphics.drawable.Drawable, target: SwitchTarget) =
        button(R.string.nav_switcher_history,target).apply {
            text = title
            maxLines = if (pinned) Int.MAX_VALUE else 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(14),dp(6),dp(14),dp(6))
            compoundDrawablePadding = dp(14)
            icon.setBounds(0,0,dp(34),dp(34))
            if (resources.configuration.layoutDirection == LAYOUT_DIRECTION_RTL)
                setCompoundDrawables(null,null,icon,null)
            else setCompoundDrawables(icon,null,null,null)
        }

    private fun addApp(title: String, icon: android.graphics.drawable.Drawable, target: SwitchTarget) {
        rows.addView(appButton(title,icon,target),LinearLayout.LayoutParams(-1,-2))
    }

    private fun addWithActions(title: String, icon: android.graphics.drawable.Drawable, target: SwitchTarget,
                               onMore: () -> Unit) {
        val line = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        line.addView(appButton(title,icon,target),LinearLayout.LayoutParams(0,-2,1f))
        line.addView(localButton(R.string.nav_tasks_more,click=onMore).apply {
            contentDescription = AppLanguage.text(context,R.string.nav_tasks_details,title)
        },LinearLayout.LayoutParams(dp(56),-2))
        rows.addView(line,LinearLayout.LayoutParams(-1,-2))
    }

    fun loadingTasks() {
        heading.text = AppLanguage.text(context,R.string.nav_tasks_title)
    }

    fun showTasks(groups: List<NavigationTaskGroup>?) {
        if (selection.selected == null || selection.selected?.tag is SwitchTarget.Task) clearSelection()
        restoreList = { showTasks(groups) }
        content.gravity = Gravity.BOTTOM
        back = null
        if (pinned) {
            windowsButton.visibility = VISIBLE
            managerButton.visibility = VISIBLE
        }
        taskGroups = groups
        loadingTasks()
        rows.removeAllViews()
        if (groups.isNullOrEmpty()) {
            rows.addView(label(if (groups == null) R.string.nav_root_failed else R.string.nav_tasks_empty))
        } else for (group in groups.asReversed()) {
            val first = group.tasks.first()
            val title = if (group.tasks.size == 1) group.label else group.label + " (" + group.tasks.size + ")"
            val target = SwitchTarget.Task(first)
            if (!pinned) {
                addApp(title,group.icon,target)
            } else {
                addWithActions(title,group.icon,target) { details(group) }
            }
        }
        alignBottom = true
    }

    private fun localButton(id: Int, vararg args: Any, click: () -> Unit) = button(id,SwitchTarget.Cancel,*args).apply {
        tag = null
        filterTouchesWhenObscured = true
        setOnClickListener { if (pinned) click() }
    }

    private fun page(title: String, previous: () -> Unit) {
        windowsButton.visibility = GONE
        managerButton.visibility = GONE
        content.gravity = Gravity.TOP
        heading.text = title
        rows.removeAllViews()
        back = previous
        rows.addView(localButton(R.string.nav_tasks_back,click=previous))
        alignBottom = false
        scroll.scrollTo(0,0)
    }

    private fun details(group: NavigationTaskGroup, previous: () -> Unit = { showTasks(taskGroups) }) {
        page(group.label,previous)
        rows.addView(label(R.string.nav_tasks_title).apply { text = group.tasks.first().pkg })
        for (task in group.tasks) {
            rows.addView(button(R.string.nav_tasks_open,SwitchTarget.Task(task),task.id))
            group.windows[task.id]?.let { window ->
                rows.addView(localButton(R.string.nav_float_controls,task.id) {
                    windowPage(group,window) { details(group,previous) }
                })
            }
            if (task.id in group.removable) {
                rows.addView(localButton(R.string.nav_tasks_remove,task.id) { confirm(group,task,TaskAction.REMOVE,previous) })
            }
        }
        if (group.manageable) rows.addView(localButton(R.string.nav_tasks_stop) {
            confirm(group,group.tasks.first(),TaskAction.STOP,previous)
        })
        if (group.removable.size != group.tasks.size) rows.addView(label(R.string.nav_tasks_system))
    }

    private fun windowPage(group: NavigationTaskGroup, window: TaskWindow, previous: () -> Unit) {
        page(group.label,previous)
        info(AppLanguage.text(context,R.string.nav_float_status,window.task.id,window.box.width,window.box.height))
        info(AppLanguage.text(context,R.string.nav_float_root))
        fun action(id: Int, move: WindowMove) {
            rows.addView(button(id,SwitchTarget.Reframe(WindowRequest(window,move))).apply {
                filterTouchesWhenObscured = true
            })
        }
        if (!window.floating) action(R.string.nav_float_request,WindowMove.FLOAT)
        else {
            action(R.string.nav_float_full,WindowMove.EXPAND)
            if (window.visible) {
                action(R.string.nav_float_small,WindowMove.SMALL)
                action(R.string.nav_float_large,WindowMove.LARGE)
                action(R.string.nav_float_top,WindowMove.TOP_LEFT)
                action(R.string.nav_float_bottom,WindowMove.BOTTOM_RIGHT)
            } else info(AppLanguage.text(context,R.string.nav_float_hidden))
        }
    }

    private fun confirm(group: NavigationTaskGroup, task: NavigationTask, action: TaskAction, previous: () -> Unit) {
        val stop = action == TaskAction.STOP
        page(group.label) { details(group,previous) }
        rows.addView(label(R.string.nav_tasks_title).apply {
            text = if (stop) AppLanguage.text(context,R.string.nav_tasks_stop_confirm,task.pkg)
                else AppLanguage.text(context,R.string.nav_tasks_remove_confirm,task.id,task.pkg)
        })
        rows.addView(button(R.string.nav_tasks_confirm,SwitchTarget.Task(task,action)).apply {
            filterTouchesWhenObscured = true
        })
    }

    private fun leaveManager() {
        choose(SwitchTarget.LeaveManager)
        restoreList?.invoke() ?: choose(SwitchTarget.Cancel)
    }

    fun loadingWindows() {
        page(AppLanguage.text(context,R.string.nav_windows),::leaveManager)
        rows.addView(label(R.string.nav_carousel_loading))
    }

    private fun taskTitle(options: SplitOptions, task: NavigationTask) =
        AppLanguage.text(context,R.string.nav_split_task,options.labels.getValue(task),task.id)

    private fun splitButton(id: Int, request: SplitRequest, vararg args: Any) =
        button(id,SwitchTarget.Split(request),*args).apply { filterTouchesWhenObscured = true }

    private fun selectSplit(options: SplitOptions, first: NavigationTask?, previous: () -> Unit) {
        page(AppLanguage.text(context,if (first == null) R.string.nav_split_first else R.string.nav_split_second),previous)
        if (first != null) info(AppLanguage.text(context,R.string.nav_split_selected,taskTitle(options,first)))
        for ((task,label) in options.labels) {
            if (task == first) continue
            rows.addView(localButton(R.string.nav_split_task,label,task.id) {
                val back = { selectSplit(options,first,previous) }
                if (first == null) selectSplit(options,task,back)
                else {
                    val pair = SplitPair(first,task)
                    page(AppLanguage.text(context,R.string.nav_split_pair),back)
                    info(AppLanguage.text(context,R.string.nav_split_preview,taskTitle(options,first),taskTitle(options,task)))
                    rows.addView(splitButton(R.string.nav_split_start,SplitRequest(pair,SplitAction.ENTER)))
                }
            })
        }
    }

    fun showWindows(splitAvailable: Boolean, options: SplitOptions? = null) {
        if (!pinned || restoreList == null) return
        page(AppLanguage.text(context,R.string.nav_windows)) { restoreList?.invoke() }
        if (options != null) {
            val pair = options.active
            if (pair != null) {
                val first = taskTitle(options,pair.first)
                val second = taskTitle(options,pair.second)
                info(AppLanguage.text(context,R.string.nav_split_active,first,second))
                rows.addView(splitButton(R.string.nav_split_swap,SplitRequest(pair,SplitAction.SWAP)))
                rows.addView(splitButton(R.string.nav_split_expand,SplitRequest(pair,SplitAction.EXPAND_FIRST),first))
                rows.addView(splitButton(R.string.nav_split_expand,SplitRequest(pair,SplitAction.EXPAND_SECOND),second))
            } else if (options.labels.size >= 2) {
                rows.addView(localButton(R.string.nav_split_pair) {
                    selectSplit(options,null) { showWindows(splitAvailable,options) }
                })
                info(AppLanguage.text(context,R.string.nav_split_root_help))
            } else info(AppLanguage.text(context,R.string.nav_split_need_two))
        }
        if (splitAvailable) {
            info(AppLanguage.text(context,R.string.nav_split_help))
            rows.addView(button(R.string.nav_split_toggle,SwitchTarget.ToggleSplit).apply {
                filterTouchesWhenObscured = true
            })
        } else if (options == null) info(AppLanguage.text(context,R.string.nav_split_unavailable))
        info(AppLanguage.text(context,R.string.nav_windows_overview))
        info(AppLanguage.text(context,if (context.packageManager.hasSystemFeature(
            android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) R.string.nav_home_pip else R.string.nav_home_no_pip))
    }

    fun loadingManager() {
        page(AppLanguage.text(context,R.string.nav_manager),::leaveManager)
        rows.addView(label(R.string.nav_carousel_loading))
    }

    private fun info(textValue: String) {
        rows.addView(label(R.string.nav_manager).apply {
            text = textValue
            gravity = Gravity.START
            setPadding(dp(12),dp(6),dp(12),dp(8))
        },LinearLayout.LayoutParams(-1,-2))
    }

    fun showManager(snapshot: ManagerSnapshot?, refreshDelay: Long = 0L) {
        page(AppLanguage.text(context,R.string.nav_manager),::leaveManager)
        rows.addView(button(R.string.nav_manager_refresh,SwitchTarget.Manager).apply {
            if (refreshDelay > 0) {
                isEnabled = false
                postDelayed({ isEnabled = true },refreshDelay)
            }
        })
        if (snapshot == null) {
            rows.addView(label(R.string.nav_tasks_unconfirmed))
            return
        }
        if (snapshot.totalMiB != null && snapshot.availableMiB != null)
            rows.addView(label(R.string.nav_manager_memory,snapshot.availableMiB,snapshot.totalMiB).apply {
                material.type(this,DpMaterial.Type.BODY,colors.onTonal)
                background = material.shape(colors.tonal,16)
                setPadding(dp(12),dp(14),dp(12),dp(14))
            },material.fullWidth(6))
        else rows.addView(label(R.string.nav_manager_memory_unknown))
        val apps = snapshot.apps
        if (apps == null) {
            rows.addView(label(R.string.nav_manager_no_root))
            return
        }
        val groups = apps.mapNotNull { it.group }
        taskGroups = groups
        restoreList = { showTasks(groups) }
        val plan = groups.removalPlan()
        if (plan.isNotEmpty()) rows.addView(localButton(R.string.nav_manager_all,plan.size) {
            confirmAll(snapshot,plan)
        })
        rows.addView(label(R.string.nav_manager_scope))
        if (!snapshot.processAccess) rows.addView(label(R.string.nav_manager_process_unknown))
        if (!snapshot.serviceAccess) rows.addView(label(R.string.nav_manager_services_unknown))
        if (apps.isEmpty()) rows.addView(label(R.string.nav_tasks_empty))
        for (app in apps) {
            val group = app.group
            if (group != null) {
                val control = appButton(app.label,group.icon,SwitchTarget.Cancel)
                control.tag = null
                control.setOnClickListener { details(group) { showManager(snapshot) } }
                rows.addView(control,LinearLayout.LayoutParams(-1,-2))
            } else info(app.label)
            val unknown = AppLanguage.text(context,R.string.nav_manager_unknown)
            val text = buildString {
                appendLine(app.pkg)
                append(AppLanguage.text(context,R.string.nav_manager_counts,group?.tasks?.size ?: 0,
                    app.processes?.size?.toString() ?: unknown,app.services?.size?.toString() ?: unknown))
                for (process in app.processes.orEmpty()) {
                    val ram = process.rssKiB?.let { AppLanguage.text(context,R.string.nav_manager_rss,it) } ?: unknown
                    append("\n").append(AppLanguage.text(context,R.string.nav_manager_process,
                        process.pid,ram,process.cpuTime ?: unknown))
                    for (service in app.services.orEmpty().filter { it.pid == process.pid }) {
                        val id = if (service.foreground) R.string.nav_manager_foreground else R.string.nav_manager_service
                        append("\n").append(AppLanguage.text(context,id,service.name))
                    }
                }
            }
            rows.addView(label(R.string.nav_manager).apply {
                this.text = text
                gravity = Gravity.START
                background = material.shape(colors.surface,16)
                setPadding(dp(12),dp(10),dp(12),dp(10))
            },material.fullWidth(4))
        }
    }

    private fun confirmAll(snapshot: ManagerSnapshot, plan: List<NavigationTask>) {
        page(AppLanguage.text(context,R.string.nav_manager_all,plan.size)) { showManager(snapshot) }
        rows.addView(label(R.string.nav_manager_all_warning))
        for (task in plan) info(AppLanguage.text(context,R.string.nav_manager_item,task.pkg,task.id))
        rows.addView(button(R.string.nav_tasks_confirm,SwitchTarget.CloseAll(plan)).apply {
            filterTouchesWhenObscured = true
        })
    }

    fun startBatch(total: Int) {
        restoreList = null
        taskGroups = null
        rows.removeAllViews()
        back = { choose(SwitchTarget.CancelBatch) }
        progressLabel = label(R.string.nav_manager_progress,0,total)
        rows.addView(progressLabel)
        rows.addView(button(R.string.nav_manager_cancel,SwitchTarget.CancelBatch))
    }

    fun batchProgress(done: Int, total: Int) {
        progressLabel?.text = AppLanguage.text(context,R.string.nav_manager_progress,done,total)
    }

    fun batchFinished(result: BatchResult) {
        progressLabel = null
        rows.removeAllViews()
        back = { choose(SwitchTarget.Cancel) }
        heading.text = AppLanguage.text(context,R.string.nav_manager)
        rows.addView(label(R.string.nav_manager_result,result.closed.size,result.unconfirmed.size,result.skipped.size))
        fun failures(title: Int, tasks: List<NavigationTask>) {
            if (tasks.isNotEmpty()) rows.addView(label(title))
            for (task in tasks) info(AppLanguage.text(context,R.string.nav_manager_item,task.pkg,task.id))
        }
        failures(R.string.nav_manager_failed,result.unconfirmed)
        failures(R.string.nav_manager_skipped,result.skipped)
        rows.addView(button(R.string.nav_manager_refresh,SwitchTarget.Manager))
        scroll.scrollTo(0,0)
    }

    private fun clearSelection() {
        selection.selected?.isSelected = false
        selection.reset(lastX,lastY)
    }

    private fun containsPoint(view: View, x: Int, y: Int): Boolean {
        if (!view.isShown || !view.getGlobalVisibleRect(bounds)) return false
        return bounds.contains(x,y)
    }

    // Global visible rectangles use root-view coordinates, not display coordinates.
    private fun hit(rawX: Float, rawY: Float, allowScroll: Boolean): View? {
        if (!isAttachedToWindow || isLayoutRequested || !rawX.isFinite() || !rawY.isFinite()) return null
        getLocationOnScreen(location)
        val x = (rawX-location[0]).toInt()
        val y = (rawY-location[1]).toInt()
        if (containsPoint(scroll,x,y)) {
            val edge = minOf(dp(20),scroll.height/4)
            val direction = when {
                y < bounds.top+edge -> -1
                y >= bounds.bottom-edge -> 1
                else -> 0
            }
            if (direction != 0 && scroll.canScrollVertically(direction)) {
                if (allowScroll) {
                    scroll.scrollBy(0,direction*dp(10))
                    clearSelection()
                }
                return null
            }
        }
        for (i in 0 until panel.childCount) {
            val group = if (panel.getChildAt(i) === scroll) rows else panel.getChildAt(i) as? LinearLayout ?: continue
            for (j in 0 until group.childCount) {
                val v = group.getChildAt(j)
                if (v.tag is SwitchTarget && containsPoint(v,x,y)) return v
            }
        }
        return null
    }

    fun begin(x: Float, y: Float) {
        lastX = x
        lastY = y
        clearSelection()
    }

    fun point(x: Float, y: Float, tick: Boolean) {
        lastX = x
        lastY = y
        val target = hit(x,y,tick)
        val previous = selection.selected
        selection.move(x,y,target)
        if (previous !== selection.selected) {
            previous?.isSelected = false
            selection.selected?.isSelected = true
            invalidate()
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        selection.presented()
    }

    fun release(x: Float,y: Float) =
        selection.release(hit(x,y,false))?.tag as? SwitchTarget ?: SwitchTarget.Cancel

    fun pin() {
        if (pinned) return
        clearSelection()
        pinned = true
        stay.visibility = GONE
        // Once the finger has been released, the whole panel can scroll
        // together if a fixed footer would crowd out the list. While holding
        // the gesture, the navigation targets must stay in the same place.
        if (resources.configuration.fontScale >= 1.3f || height in 1 until dp(400)) {
            panel.removeView(heading)
            panel.removeView(navigation)
            panel.removeView(controls)
            heading.maxLines = Int.MAX_VALUE
            content.addView(heading,0,material.fullWidth())
            for (bar in listOf(navigation,controls)) {
                if (resources.configuration.fontScale >= 1.3f) {
                    bar.orientation = LinearLayout.VERTICAL
                    for (i in 0 until bar.childCount) bar.getChildAt(i).layoutParams = material.fullWidth(2)
                }
                content.addView(bar,material.fullWidth(4))
            }
        }
        restoreList?.invoke()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (pinned && event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) back?.invoke() ?: choose(SwitchTarget.Cancel)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus && pinned) post { choose(SwitchTarget.Cancel) }
    }
}
