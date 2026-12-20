// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.GridView
import com.dpsmpx.dplauncher.core.Entry
import com.dpsmpx.dplauncher.core.GridMetrics

/** Resolve the final selector and scrollbar policy during construction.
 * A zero defStyleAttr lets the local style supply the grid defaults. */
internal fun newWorkspaceGrid(context: Context) = GridView(context, null, 0, R.style.WorkspaceGrid)

/** One measured desktop or open folder. Its slot map and dimensions belong to
 * this render only. A folder always uses full cells, including at the bottom. */
internal abstract class WorkspaceGridAdapter(
    private val slots: Map<Int, Entry>,
    private val size: Int,
    private val metrics: GridMetrics,
    private val desktop: Boolean,
    private val emptyLabel: String
) : BaseAdapter() {
    override fun getCount() = size
    override fun getItem(position: Int) = slots[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun getViewTypeCount() = 2
    override fun getItemViewType(position: Int) = if (slots[position] == null) 0 else 1

    protected abstract fun bindIcon(entry: Entry, recycled: View?): View
    protected abstract fun recordReuse(reused: Boolean)

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val entry = slots[position]
        val cell = if (entry == null) {
            val empty = if (convertView != null && convertView.javaClass == View::class.java)
                convertView else View(parent.context)
            if (empty.background != null) empty.background = null
            if (empty.alpha != 1f) empty.alpha = 1f
            if (!TextUtils.equals(empty.contentDescription, emptyLabel)) empty.contentDescription = emptyLabel
            empty
        } else bindIcon(entry, convertView)
        recordReuse(cell === convertView)

        // A recycled cell can move into or out of the viewport's remainder row.
        // Keep matching params untouched to avoid a redundant requestLayout().
        val height = if (desktop) metrics.heightAt(position) else metrics.rowHeight
        val params = cell.layoutParams
        if (params !is AbsListView.LayoutParams || params.width != ViewGroup.LayoutParams.MATCH_PARENT ||
            params.height != height) {
            cell.layoutParams = AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height)
        }
        if (cell.isClickable) cell.isClickable = false
        if (cell.isLongClickable) cell.isLongClickable = false
        if (cell.isFocusable || cell !== convertView) cell.isFocusable = false
        return cell
    }
}
