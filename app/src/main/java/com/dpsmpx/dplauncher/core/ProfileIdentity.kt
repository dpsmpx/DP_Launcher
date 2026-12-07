// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
object ProfileIdentity {
    const val PERSONAL="app:"
    fun scope(namespace:String,serial:Long):String {
        require(namespace.matches(Regex("[a-f0-9-]{36}"))&&serial>=0)
        return "profile:"+namespace+":"+serial+":"
    }
    fun secondary(id:String)=id.startsWith("profile:")
    fun removable(id:String,scopes:Set<String>,preserved:Set<String>)=
        id !in preserved&&scopes.any{id.startsWith(it)}
}
