// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** A gesture proposes an operation; only release may commit it. */
enum class DropAction { NONE, MOVE, CREATE_FOLDER, INTO_FOLDER, SWAP, APPEND_DISPLACED, SHIFT }
object DropPlan {
    const val HOLD_MS = 300L
    const val COLLISION_MS = 500L
    fun resolve(source: Entry, target: Entry?, elapsed: Long, collision: Collision): DropAction {
        if (source.id == target?.id) return DropAction.NONE
        if (target == null) return DropAction.MOVE
        if(source.kind==Kind.FOLDER&&target.parent!=Workspace.ROOT)return DropAction.NONE
        if(target.kind==Kind.FOLDER&&source.parent!=Workspace.ROOT&&elapsed>COLLISION_MS&&collision==Collision.SWAP)return DropAction.NONE
        if (source.kind != Kind.FOLDER && target.kind == Kind.FOLDER && elapsed <= COLLISION_MS) return DropAction.INTO_FOLDER
        if (source.kind != Kind.FOLDER && target.kind != Kind.FOLDER && target.parent==Workspace.ROOT && elapsed <= COLLISION_MS) return DropAction.CREATE_FOLDER
        return when(collision) {
            Collision.SWAP -> DropAction.SWAP
            Collision.APPEND_DISPLACED -> DropAction.APPEND_DISPLACED
            Collision.SHIFT -> DropAction.SHIFT
        }
    }
}
