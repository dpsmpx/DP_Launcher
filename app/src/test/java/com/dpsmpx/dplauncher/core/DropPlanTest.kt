// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class DropPlanTest {
    private val a=Entry("app:a",Kind.APP,"A",Workspace.ROOT,0,0)
    private val b=Entry("app:b",Kind.APP,"B",Workspace.ROOT,1,1)
    private val f=Entry("folder:f",Kind.FOLDER,"F",Workspace.ROOT,2,2)
    @Test fun threshold(){assertEquals(DropAction.CREATE_FOLDER,DropPlan.resolve(a,b,500,Collision.SWAP));assertEquals(DropAction.SWAP,DropPlan.resolve(a,b,501,Collision.SWAP))}
    @Test fun strategies(){assertEquals(DropAction.APPEND_DISPLACED,DropPlan.resolve(a,b,501,Collision.APPEND_DISPLACED));assertEquals(DropAction.SHIFT,DropPlan.resolve(a,b,501,Collision.SHIFT))}
    @Test fun folderAndEmpty(){assertEquals(DropAction.INTO_FOLDER,DropPlan.resolve(a,f,0,Collision.SWAP));assertEquals(DropAction.MOVE,DropPlan.resolve(a,null,0,Collision.SWAP));assertEquals(DropAction.NONE,DropPlan.resolve(a,a,1000,Collision.SWAP))}
    @Test fun targetsAndScope(){
        val w=Workspace();assertTrue(w.reconcile(listOf(CatalogItem("app:a","A",null),CatalogItem("app:b","B",null))))
        assertFalse(w.createFolder("folder:nested","Nested",Workspace.NEW))
        assertTrue(w.createFolder("folder:f","F",Workspace.ROOT));assertTrue(w.moveInto("app:a","folder:f"))
        assertEquals(listOf("app:b"),w.folderApps(Workspace.NEW,Orientation.PORTRAIT).map{it.id})
        assertFalse(w.canMoveInto("folder:f",Workspace.NEW))
        assertTrue(w.folderTargets(Orientation.PORTRAIT).all{it.second==0})
        assertEquals(DropAction.SWAP,DropPlan.resolve(f,f.copy(id="folder:g"),0,Collision.SWAP))
        assertEquals(DropAction.SWAP,DropPlan.resolve(a.copy(parent=Workspace.NEW),b.copy(parent=Workspace.NEW),0,Collision.SWAP))
        assertEquals(DropAction.NONE,DropPlan.resolve(f,b.copy(parent=Workspace.NEW),0,Collision.SWAP))
    }
}
