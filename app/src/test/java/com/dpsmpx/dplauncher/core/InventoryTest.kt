// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class InventoryTest {
    private val item=InventoryItem("com.example.app","Привет, \"мир\"\nLine","com.store","Store\tName")
    @Test fun csvRoundTrip(){assertEquals(listOf(item),Inventory.readDelimited(Inventory.writeDelimited(listOf(item),','),','))}
    @Test fun textRoundTrip(){assertEquals(listOf(item),Inventory.readDelimited(Inventory.writeDelimited(listOf(item),'\t'),'\t'))}
    @Test fun plainPackages(){assertEquals(listOf("com.a","com.b"),Inventory.readDelimited("com.b\ncom.a",',').map{it.packageName})}
    @Test(expected=IllegalArgumentException::class) fun duplicateRejected(){Inventory.validate(listOf(item,item))}
    @Test(expected=IllegalArgumentException::class) fun badPackage(){Inventory.validate(listOf(InventoryItem("../foo")))}
    @Test(expected=IllegalArgumentException::class) fun malformedQuotes(){Inventory.readDelimited("\"com.a",',')}
}
