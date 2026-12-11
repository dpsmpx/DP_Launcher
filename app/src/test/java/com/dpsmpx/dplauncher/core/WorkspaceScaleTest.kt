// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core
import org.junit.Assert.*
import org.junit.Test
class WorkspaceScaleTest{
    @Test fun fullSnapshotsAreImmutableAndReusedUntilCommit(){
        val w=Workspace()
        val catalog=(0 until 500).map{CatalogItem("app:pkg.$it","App $it",null)}
        assertTrue(w.reconcile(catalog))
        val first=w.snapshot()
        val removed=w.removedSnapshot()
        assertSame(first,w.snapshot())
        assertSame(removed,w.removedSnapshot())
        assertTrue(w.reconcile(catalog))
        assertSame(first,w.snapshot())
        assertSame(removed,w.removedSnapshot())
        assertTrue(runCatching{(first as MutableList<Entry>).clear()}.isFailure)
        assertTrue(w.reconcile(catalog.drop(1)))
        assertNotSame(first,w.snapshot())
        assertEquals(502,first.size)
        assertEquals(501,w.snapshot().size)
        assertTrue(removed.isEmpty())
        val deleted=w.removedSnapshot()
        assertEquals("app:pkg.0",deleted.single().id)
        assertSame(deleted,w.removedSnapshot())
        w.restoreRemoved(emptyList())
        assertTrue(w.removedSnapshot().isEmpty())
        assertEquals(1,deleted.size)
    }
    @Test fun catalogLifecycleMatrixRetainsDataAcrossProjectionRelease(){
        for(size in listOf(50,200,500,2000)){
            val w=Workspace()
            val apps=(0 until size).map{CatalogItem("app:scale.$it","App $it",null)}
            assertTrue(w.reconcile(apps))
            val original=w.snapshot()
            val search=w.searchEntries()
            val portrait=w.children(Workspace.NEW,Orientation.PORTRAIT)
            val landscape=w.children(Workspace.NEW,Orientation.LANDSCAPE)
            repeat(3){
                w.releaseProjections()
                assertEquals(original,w.snapshot())
                assertEquals(search,w.searchEntries())
                assertEquals(portrait,w.children(Workspace.NEW,Orientation.PORTRAIT))
                assertEquals(landscape,w.children(Workspace.NEW,Orientation.LANDSCAPE))
                assertTrue(w.reconcile(apps.reversed()))
            }
            assertTrue(w.reconcile(apps.drop(1)))
            assertEquals(1,w.removedSnapshot().size)
            assertTrue(w.reconcile(apps))
            assertEquals(size,w.searchEntries().size)
            assertTrue(w.removedSnapshot().isEmpty())
            assertEquals(size,w.children(Workspace.NEW,Orientation.LANDSCAPE).size)
        }
    }
    @Test fun catalog2000(){
        val w=Workspace()
        val apps=(0 until 2000).map{CatalogItem("app:"+it,"App "+it,null)}
        assertTrue(w.reconcile(apps))
        val before=w.snapshot()
        val prepared=w.searchEntries()
        assertTrue(w.reconcile(apps.reversed()))
        assertEquals(before,w.snapshot())
        assertSame("Unchanged catalog must retain search projection",prepared,w.searchEntries())
        assertSame(before.last(),w.get(before.last().id))
        val slots=w.children(Workspace.NEW,Orientation.PORTRAIT).map{it.portrait}
        assertEquals((0 until 2000).toList(),slots)
        assertTrue(w.reconcile(apps.drop(1)))
        assertTrue(w.reconcile(apps))
        assertEquals(2000,w.children(Workspace.NEW,Orientation.PORTRAIT).size)
    }
    @Test fun cachedSearchProjectionInvalidatesForVisibilityAndCommittedMutations(){
        val w=Workspace()
        val work="profile:fixture:10:com.example"
        val folder=Entry("folder:fixture",Kind.FOLDER,"Tools",Workspace.ROOT,1,1)
        val personal=Entry("app:personal",Kind.APP,"Personal",folder.id,0,0)
        val secondary=Entry(work,Kind.APP,"Work",folder.id,1,1)
        assertTrue(w.restore(w.snapshot()+listOf(folder,personal,secondary),true))
        val first=w.searchEntries()
        assertSame(first,w.searchEntries())
        val apps=w.searchEntries()
        assertSame(apps,w.searchEntries())
        assertEquals(listOf(personal),apps)
        assertFalse(first.contains(folder))
        assertFalse(w.moveInto(folder.id,folder.id))
        assertSame(first,w.searchEntries())
        val profiles=mutableSetOf(work)
        w.visibleProfileApps=profiles
        profiles.clear() // caller-owned mutable set must not silently invalidate cache
        val withWork=w.searchEntries()
        assertNotSame(first,withWork)
        assertTrue(withWork.contains(secondary))
        assertTrue(w.rename(folder.id,"Utilities"))
        val renamed=w.searchEntries()
        assertEquals(withWork,renamed)
        assertTrue(renamed.none{it.kind==Kind.FOLDER})
        assertFalse(w.moveInto(folder.id,Workspace.ARCHIVE))
        assertTrue(w.moveInto(personal.id,Workspace.ARCHIVE))
        assertTrue(w.moveInto(secondary.id,Workspace.ARCHIVE))
        assertTrue(w.searchEntries().isEmpty())
        w.includeHidden=true
        assertEquals(2,w.searchEntries().size)
        w.visibleProfileApps=emptySet()
        assertEquals(listOf(personal.id),w.searchEntries().map{it.id})
        assertTrue(w.restore(w.snapshot().filter{it.id!=personal.id},true))
        assertTrue(w.searchEntries().isEmpty())
    }
    @Test fun deleteLargeFolderFillsHolesInBothOrientations(){
        val w=Workspace()
        val folder=Entry("folder:bulk",Kind.FOLDER,"Bulk",Workspace.ROOT,1,1)
        val existing=listOf(Entry("app:keep1",Kind.APP,"Keep1",Workspace.NEW,0,2),
            Entry("app:keep2",Kind.APP,"Keep2",Workspace.NEW,2,0))
        val kids=(0 until 2000).map{i->Entry("app:bulk$i",Kind.APP,"Bulk $i",folder.id,i,1999-i)}
        assertTrue(w.restore(w.snapshot()+listOf(folder)+existing+kids,true))
        val old=w.searchEntries()
        assertTrue(w.deleteFolder(folder.id))
        val expected=(0..2001).filter{it!=0&&it!=2}
        val moved=w.children(Workspace.NEW,Orientation.PORTRAIT).filter{it.id.startsWith("app:bulk")}
        assertEquals(kids.map{it.id},moved.map{it.id})
        assertEquals(expected,moved.map{it.portrait})
        assertEquals(expected,moved.map{it.landscape})
        assertEquals(existing,existing.map{w.get(it.id)})
        assertNotSame(old,w.searchEntries())
        assertNull(w.get(folder.id))
    }
    @Test fun incrementalReconcilePreservesSlotsAndRemovalSnapshot(){
        for(size in listOf(50,200,500,2000)){
            val w=Workspace()
            val apps=(0 until size).map{CatalogItem("app:pkg.$it","App $it",null)}
            assertTrue(w.reconcile(apps))
            assertTrue(w.reconcile(apps.drop(1)))
            val removed=w.removedSnapshot()
            val previous=w.snapshot().associateBy{it.id}
            val renamed=apps.drop(1).map{if(it.id=="app:pkg.1")it.copy(label="Renamed")else it}
            val start=System.nanoTime()
            assertTrue(w.reconcile(renamed.reversed()))
            val renameMs=(System.nanoTime()-start)/1_000_000.0
            assertSame(removed,w.removedSnapshot())
            val additions=listOf(CatalogItem("app:new.b","Zebra",null),CatalogItem("app:new.a","Alpha",null))
            val addedAt=System.nanoTime()
            assertTrue(w.reconcile(renamed+additions))
            val addMs=(System.nanoTime()-addedAt)/1_000_000.0
            for((id,entry) in previous){
                val actual=w.get(id)!!
                assertEquals(entry.parent,actual.parent)
                assertEquals(entry.portrait,actual.portrait)
                assertEquals(entry.landscape,actual.landscape)
            }
            assertTrue(w.get("app:new.a")!!.portrait<w.get("app:new.b")!!.portrait)
            assertTrue(w.get("app:new.a")!!.landscape<w.get("app:new.b")!!.landscape)
            assertEquals("Renamed",w.get("app:pkg.1")!!.label)
            assertSame(removed,w.removedSnapshot())
            println("DP_RECONCILE_SCALE size=$size rename_ms=$renameMs add_two_ms=$addMs")
        }
    }
    @Test fun incrementalReconcileRejectsNonAppCollisionAtomically(){
        val w=Workspace()
        val app=CatalogItem("app:a","A",null)
        assertTrue(w.reconcile(listOf(app)))
        assertTrue(w.createFolder("folder:collision","Folder",Workspace.ROOT))
        val before=w.snapshot()
        assertFalse(w.reconcile(listOf(app.copy(label="Changed"),CatalogItem("folder:collision","Bad",null))))
        assertSame(before,w.snapshot())
    }
    @Test fun noOpReconcileRespectsScopesLabelsAndPreservedIds(){
        val w=Workspace()
        val personal=CatalogItem("app:personal","Personal",null)
        val work=CatalogItem("profile:fixture:10:work","Work",null)
        assertTrue(w.reconcile(listOf(personal,work)))
        w.visibleProfileApps=setOf(work.id)
        val first=w.searchEntries()
        assertTrue(w.reconcile(listOf(personal),authoritativeScopes=setOf("app:")))
        assertSame(first,w.searchEntries())
        assertTrue(w.reconcile(listOf(personal),preserveIds=setOf(work.id)))
        assertSame(first,w.searchEntries())
        assertFalse(w.reconcile(listOf(personal,personal)))
        assertFalse(w.reconcile(listOf(personal),authoritative=false))
        assertSame(first,w.searchEntries())
        assertTrue(w.reconcile(listOf(personal.copy(label="Renamed"),work)))
        val renamed=w.searchEntries()
        assertNotSame(first,renamed)
        assertEquals("Renamed",w.get(personal.id)?.label)
        assertTrue(w.reconcile(listOf(personal.copy(label="Renamed"))))
        assertNull(w.get(work.id))
        assertNotSame(renamed,w.searchEntries())
        assertTrue(w.reconcile(listOf(personal.copy(label="Renamed"),work)))
        assertNotNull(w.get(work.id))
    }
    @Test fun parentIndexTracksMovesVisibilityAndRestore(){
        val w=Workspace()
        val f=Entry("folder:index",Kind.FOLDER,"Index",Workspace.ROOT,1,1)
        val sub=Entry("folder:other",Kind.FOLDER,"Other",Workspace.ROOT,2,2)
        val a=Entry("app:a",Kind.APP,"A",f.id,2,0)
        val b=Entry("profile:fixture:10:b",Kind.APP,"B",sub.id,0,0)
        val c=Entry("app:c",Kind.APP,"C",sub.id,1,1)
        assertTrue(w.restore(w.snapshot()+listOf(f,sub,a,b,c),true))
        val initial=w.snapshot()
        assertEquals(listOf(a),w.children(f.id,Orientation.PORTRAIT))
        assertEquals(listOf(a),w.children(f.id,Orientation.LANDSCAPE))
        assertEquals(listOf(a),w.folderApps(f.id,Orientation.PORTRAIT))
        assertEquals(listOf(b,c),w.children(sub.id,Orientation.PORTRAIT,false))
        w.visibleProfileApps=setOf(b.id)
        assertEquals(listOf(b,c),w.folderApps(sub.id,Orientation.PORTRAIT))
        val rows=FolderRows.build(w,sub.id,Orientation.PORTRAIT,2)
        assertEquals(listOf(b,c),rows.filterIsInstance<FolderRow.Icons>().flatMap{it.entries})
        assertFalse(w.moveInto(f.id,sub.id))
        assertTrue(w.moveInto(c.id,Workspace.NEW))
        assertEquals(listOf(b),w.children(sub.id,Orientation.PORTRAIT))
        assertFalse(w.rename(a.id,"Renamed"))
        assertTrue(w.rename(sub.id,"Renamed"))
        assertEquals("Renamed",w.children(Workspace.ROOT,Orientation.PORTRAIT).last().label)
        assertTrue(w.restore(initial,true))
        assertEquals(listOf(b,c),w.children(sub.id,Orientation.PORTRAIT))
        w.showNew=false
        assertEquals(listOf(f,sub),w.children(Workspace.ROOT,Orientation.PORTRAIT))
        assertTrue(w.children(Workspace.ROOT,Orientation.PORTRAIT,false).any{it.id==Workspace.ARCHIVE})
    }
    @Test fun childProjectionsReuseAndInvalidateWithoutLeakingProfiles(){
        val w=Workspace()
        val f=Entry("folder:cached",Kind.FOLDER,"Folder",Workspace.ROOT,1,1)
        val a=Entry("app:a",Kind.APP,"A",f.id,0,1)
        val b=Entry("profile:fixture:10:b",Kind.APP,"B",f.id,1,0)
        assertTrue(w.restore(w.snapshot()+listOf(f,a,b),true))
        val first=w.children(f.id,Orientation.PORTRAIT)
        assertSame(first,w.children(f.id,Orientation.PORTRAIT))
        assertEquals(listOf(a),first)
        assertTrue(runCatching{(first as MutableList<Entry>).clear()}.isFailure)
        assertEquals(listOf(a,b),w.children(f.id,Orientation.PORTRAIT,false))
        assertFalse(w.moveInto(f.id,f.id))
        assertSame(first,w.children(f.id,Orientation.PORTRAIT))
        w.visibleProfileApps=setOf(b.id)
        assertEquals(listOf(a,b),w.children(f.id,Orientation.PORTRAIT))
        assertEquals(listOf(b,a),w.children(f.id,Orientation.LANDSCAPE))
        w.visibleProfileApps=emptySet()
        assertEquals(listOf(a),w.children(f.id,Orientation.PORTRAIT))
        assertEquals(listOf(a),first)
        val root=w.children(Workspace.ROOT,Orientation.PORTRAIT)
        assertTrue(root.any{it.id==Workspace.NEW})
        w.showNew=false
        assertFalse(w.children(Workspace.ROOT,Orientation.PORTRAIT).any{it.id==Workspace.NEW})
        assertTrue(w.children(Workspace.ROOT,Orientation.PORTRAIT,false).any{it.id==Workspace.NEW})
        assertTrue(w.moveInto(a.id,Workspace.NEW))
        assertTrue(w.children(f.id,Orientation.PORTRAIT).isEmpty())
    }
    @Test fun childProjectionCacheIsBoundedAndAccessOrdered(){
        val w=Workspace()
        val first=w.children(Workspace.NEW,Orientation.PORTRAIT)
        repeat(63){w.children("missing:$it",Orientation.PORTRAIT)}
        assertSame(first,w.children(Workspace.NEW,Orientation.PORTRAIT))
        w.children("overflow",Orientation.PORTRAIT)
        assertSame(first,w.children(Workspace.NEW,Orientation.PORTRAIT))
        repeat(64){w.children("another:$it",Orientation.PORTRAIT)}
        assertNotSame(first,w.children(Workspace.NEW,Orientation.PORTRAIT))
    }
    @Test fun weightedChildAndRowCachesRemainBoundedWithoutTruncation(){
        val w=Workspace()
        val catalog=(0 until 2000).map{CatalogItem("app:pkg.$it","App $it",null)}
        assertTrue(w.reconcile(catalog))
        val first=w.children(Workspace.NEW,Orientation.PORTRAIT)
        val second=w.children(Workspace.NEW,Orientation.LANDSCAPE)
        assertEquals(4000,w.projectionWeights().first)
        assertSame(first,w.children(Workspace.NEW,Orientation.PORTRAIT))
        assertEquals(2000,w.children(Workspace.NEW,Orientation.PORTRAIT,false).size)
        assertSame(first,w.children(Workspace.NEW,Orientation.PORTRAIT))
        assertNotSame(second,w.children(Workspace.NEW,Orientation.LANDSCAPE))
        for(columns in 1..8){
            val rows=w.folderRows(Workspace.NEW,Orientation.PORTRAIT,columns)
            assertEquals(2000,rows.filterIsInstance<FolderRow.Icons>().sumOf{it.entries.size})
            assertTrue(w.projectionWeights().first<=4096)
            assertTrue(w.projectionWeights().second<=4096)
        }
    }
    @Test fun oversizedProjectionsAreNotRetained(){
        val w=Workspace()
        val catalog=(0 until 4100).map{CatalogItem("app:pkg.$it","App $it",null)}
        assertTrue(w.reconcile(catalog))
        val children=w.children(Workspace.NEW,Orientation.PORTRAIT)
        assertEquals(4100,children.size)
        assertNotSame(children,w.children(Workspace.NEW,Orientation.PORTRAIT))
        val rows=w.folderRows(Workspace.NEW,Orientation.PORTRAIT,10)
        assertEquals(4100,rows.filterIsInstance<FolderRow.Icons>().sumOf{it.entries.size})
        assertNotSame(rows,w.folderRows(Workspace.NEW,Orientation.PORTRAIT,10))
        assertEquals(0 to 0,w.projectionWeights())
    }
    @Test fun releasingProjectionsPreservesAuthoritativeStateAndOldSnapshots(){
        val w=Workspace()
        val a=CatalogItem("app:a","A",null)
        val b=CatalogItem("app:b","B",null)
        assertTrue(w.reconcile(listOf(a,b)))
        assertTrue(w.reconcile(listOf(a)))
        val snapshot=w.snapshot()
        val removed=w.removedSnapshot()
        val search=w.searchEntries()
        val children=w.children(Workspace.NEW,Orientation.PORTRAIT)
        val rows=w.folderRows(Workspace.NEW,Orientation.PORTRAIT,2)
        w.releaseProjections()
        assertEquals(0 to 0,w.projectionWeights())
        assertEquals(snapshot,w.snapshot());assertNotSame(snapshot,w.snapshot())
        assertEquals(removed,w.removedSnapshot());assertNotSame(removed,w.removedSnapshot())
        assertEquals(search,w.searchEntries());assertNotSame(search,w.searchEntries())
        assertEquals(children,w.children(Workspace.NEW,Orientation.PORTRAIT))
        assertEquals(rows,w.folderRows(Workspace.NEW,Orientation.PORTRAIT,2))
        assertTrue(w.initialized)
    }
    @Test fun visibilityChangesRetainOnlyUnchangedProjections(){
        val w=Workspace()
        val f=Entry("folder:fixture",Kind.FOLDER,"Folder",Workspace.ROOT,1,1)
        val app=Entry("profile:fixture:10:work",Kind.APP,"Work",f.id,0,0)
        assertTrue(w.restore(w.snapshot()+listOf(f,app),true))
        val raw=w.children(f.id,Orientation.PORTRAIT,false)
        val hidden=w.children(f.id,Orientation.PORTRAIT)
        assertTrue(hidden.isEmpty())
        w.visibleProfileApps=setOf(app.id)
        assertSame(raw,w.children(f.id,Orientation.PORTRAIT,false))
        val visible=w.children(f.id,Orientation.PORTRAIT)
        val rows=w.folderRows(f.id,Orientation.PORTRAIT,2)
        val root=w.children(Workspace.ROOT,Orientation.PORTRAIT)
        val rawRoot=w.children(Workspace.ROOT,Orientation.PORTRAIT,false)
        w.showNew=false
        assertSame(rawRoot,w.children(Workspace.ROOT,Orientation.PORTRAIT,false))
        assertNotSame(root,w.children(Workspace.ROOT,Orientation.PORTRAIT))
        assertSame(visible,w.children(f.id,Orientation.PORTRAIT))
        assertSame(rows,w.folderRows(f.id,Orientation.PORTRAIT,2))
        w.visibleProfileApps=emptySet()
        assertSame(raw,w.children(f.id,Orientation.PORTRAIT,false))
        assertTrue(w.children(f.id,Orientation.PORTRAIT).isEmpty())
        assertTrue(w.folderRows(f.id,Orientation.PORTRAIT,2).isEmpty())
    }
    @Test fun openingAppRetainsOtherFoldersAndInvalidatesSearchAndHighlights(){
        val w=Workspace()
        val a=CatalogItem("app:a","A",null)
        val b=CatalogItem("app:b","B",null)
        assertTrue(w.reconcile(listOf(a)))
        assertTrue(w.createFolder("other","Other",Workspace.ROOT))
        assertTrue(w.moveInto(a.id,"other"))
        assertTrue(w.reconcile(listOf(a,b)))
        val search=w.searchEntries()
        val other=w.folderRows("other",Orientation.PORTRAIT,2)
        val root=w.children(Workspace.ROOT,Orientation.PORTRAIT)
        val before=w.children(Workspace.NEW,Orientation.PORTRAIT)
        assertTrue(w.highlightsNew(b.id));assertTrue(w.highlightsNew(Workspace.NEW))
        assertTrue(w.markOpened(b.id))
        assertFalse(w.highlightsNew(b.id));assertFalse(w.highlightsNew(Workspace.NEW))
        assertSame(other,w.folderRows("other",Orientation.PORTRAIT,2))
        assertSame(root,w.children(Workspace.ROOT,Orientation.PORTRAIT))
        assertNotSame(search,w.searchEntries())
        assertTrue(before.single().unopened)
        assertFalse(w.children(Workspace.NEW,Orientation.PORTRAIT).single().unopened)
        val after=w.snapshot()
        assertFalse(w.markOpened(b.id));assertSame(after,w.snapshot())
    }
    @Test fun rejectsHugeSlot(){
        val w=Workspace();w.reconcile(listOf(CatalogItem("app:a","A",null)))
        val old=w.snapshot();assertFalse(w.place("app:a",Workspace.NEW,Int.MAX_VALUE-2,Orientation.PORTRAIT));assertEquals(old,w.snapshot())
    }
    @Test fun legacyDeepFoldersFlattenWithoutLosing2000Apps(){
        val w=Workspace()
        val folders=(1 until Workspace.MAX_DEPTH).map{i->
            Entry("f:$i",Kind.FOLDER,"F$i",if(i==1)Workspace.ROOT else "f:${i-1}",if(i==1)1 else 0,if(i==1)1 else 0)
        }
        val leaves=(0 until 2000).map{i->Entry("app:deep.$i",Kind.APP,"App $i",folders.last().id,i,i)}
        val base=w.snapshot()
        val legacy=base+leaves+folders.reversed()
        assertFalse(w.restore(legacy,true))
        assertTrue(w.restoreLegacy(legacy,true))
        assertTrue(w.legacyFoldersMigrated)
        assertEquals(legacy.map{it.id}.toSet(),w.snapshot().map{it.id}.toSet())
        assertTrue(w.snapshot().filter{it.kind==Kind.FOLDER}.all{it.parent==Workspace.ROOT})
        assertEquals(leaves,w.children(folders.last().id,Orientation.PORTRAIT))
        val before=w.snapshot()
        val tooDeep=Entry("f:extra",Kind.FOLDER,"Extra",folders.last().id,2000,2000)
        assertFalse(w.restoreLegacy(legacy+tooDeep+Entry("app:overflow",Kind.APP,"Overflow",tooDeep.id,0,0),true))
        assertSame(before,w.snapshot())
        val cycle=folders.map{if(it.id=="f:1")it.copy(parent=folders.last().id,portrait=2000,landscape=2000)else it}
        assertFalse(w.restoreLegacy(base+leaves+cycle,true))
        assertSame(before,w.snapshot())
        assertFalse(w.restoreLegacy(base+leaves+folders.dropLast(1),true))
        assertSame(before,w.snapshot())
        val nonFolder=folders.map{if(it.id==folders.last().id)it.copy(kind=Kind.APP)else it}
        assertFalse(w.restoreLegacy(base+leaves+nonFolder,true))
        assertSame(before,w.snapshot())
    }
    @Test fun archivedLegacyFoldersNeverExposeHiddenContents(){
        val w=Workspace()
        val outer=Entry("folder:archived",Kind.FOLDER,"Hidden group",Workspace.ARCHIVE,0,0,folderIcon="app:hidden")
        val inner=Entry("folder:inner",Kind.FOLDER,"Hidden subgroup",outer.id,0,0)
        val hidden=Entry("app:hidden",Kind.APP,"Hidden",inner.id,0,0,unopened=true)
        val url=WebLink.normalize("https://example.com")!!
        val web=Entry(WebLink.id(url),Kind.WEB,"Web",outer.id,1,1,payload=url)
        val old=Entry("app:old",Kind.APP,"Old",Workspace.ARCHIVE,1,1)
        val legacy=w.snapshot()+listOf(outer,inner,hidden,web,old)
        assertTrue(w.restoreLegacy(legacy,true))
        assertEquals(legacy.map{it.id}.toSet(),w.snapshot().map{it.id}.toSet())
        assertEquals(Workspace.ROOT,w.get(outer.id)?.parent)
        assertEquals(Workspace.ROOT,w.get(inner.id)?.parent)
        assertEquals("Hidden group",w.get(outer.id)?.label)
        assertNull(w.get(outer.id)?.folderIcon)
        assertTrue(w.isArchived(hidden.id));assertTrue(w.isArchived(web.id));assertTrue(w.isArchived(old.id))
        assertTrue(w.searchEntries().isEmpty())
        w.includeHidden=true
        assertEquals(setOf(hidden.id,web.id,old.id),w.searchEntries().map{it.id}.toSet())
        w.restoreRemoved(listOf(Entry("app:removed",Kind.APP,"Removed",inner.id,9,9)))
        assertEquals(Workspace.ARCHIVE,w.removedSnapshot().single().parent)
        val saved=w.snapshot()
        assertTrue(Workspace().restore(saved,true))
    }
    @Test fun folderCannotBeNestedThroughPlacementOrSwap(){
        val w=Workspace()
        assertTrue(w.reconcile(listOf(CatalogItem("app:a","A",null),CatalogItem("app:b","B",null))))
        assertTrue(w.createFolder("folder:a","A",Workspace.ROOT))
        assertTrue(w.createFolder("folder:b","B",Workspace.ROOT))
        val before=w.snapshot()
        for(o in Orientation.entries){
            assertFalse(w.place("folder:a",Workspace.NEW,0,o))
            assertFalse(w.place("app:a",Workspace.ROOT,w.get("folder:a")!!.slot(o),o))
            assertFalse(w.moveInto("folder:a","folder:b",o))
        }
        assertFalse(w.mergeApps("app:a","app:b","folder:bad","Bad"))
        assertSame(before,w.snapshot())
        assertTrue(w.place("folder:a",Workspace.ROOT,w.get("folder:b")!!.portrait,Orientation.PORTRAIT))
    }
    @Test fun lazyReservationProviderOnlyRunsWhenSlotsAreNeeded(){
        val w=Workspace()
        var calls=0
        val reservations={calls++;mapOf(Orientation.PORTRAIT to setOf(1),Orientation.LANDSCAPE to setOf(1,2))}
        val a=CatalogItem("app:a","A","Tools","tools")
        assertTrue(w.reconcile(listOf(a),rootReservationProvider=reservations))
        assertEquals(1,calls)
        val folder=w.get("category:tools")!!
        assertEquals(2,folder.portrait);assertEquals(3,folder.landscape)
        val before=w.snapshot()
        assertTrue(w.reconcile(listOf(a),rootReservationProvider=reservations))
        assertSame(before,w.snapshot());assertEquals(1,calls)
        val renamed=a.copy(label="Renamed")
        assertTrue(w.reconcile(listOf(renamed),rootReservationProvider=reservations))
        assertEquals(1,calls)
        assertTrue(w.reconcile(listOf(renamed,CatalogItem("app:b","B","Games","games")),rootReservationProvider=reservations))
        assertEquals(2,calls)
        assertEquals(3,w.get("category:games")!!.portrait)
        assertEquals(4,w.get("category:games")!!.landscape)
        assertTrue(w.reconcile(listOf(renamed),rootReservationProvider=reservations))
        assertEquals(2,calls)
        assertFalse(w.reconcile(listOf(renamed,renamed),rootReservationProvider=reservations))
        assertEquals(2,calls)
    }
    @Test fun rootCapacityIsMeasuredOnlyWhenRootPlacementNeedsIt(){
        val w=Workspace()
        var calls=0
        val measure={calls++;2}
        val a=CatalogItem("app:a","A",null)
        val b=CatalogItem("app:b","B","Tools","tools")
        val c=CatalogItem("app:c","C","Tools","tools")
        val d=CatalogItem("app:d","D","Games","games")
        assertTrue(w.reconcile(listOf(a),rootCapacityProvider=measure))
        assertEquals(0,calls)
        assertTrue(w.reconcile(listOf(a,b),rootCapacityProvider=measure))
        assertEquals(1,calls)
        assertEquals(1,w.get("category:tools")?.portrait)
        assertTrue(w.reconcile(listOf(a,b,c),rootCapacityProvider=measure))
        assertEquals(1,calls)
        assertEquals("category:tools",w.get(c.id)?.parent)
        val before=w.snapshot()
        assertTrue(w.reconcile(listOf(c,b,a),rootCapacityProvider=measure))
        assertSame(before,w.snapshot())
        assertEquals(1,calls)
        assertTrue(w.reconcile(listOf(a,b,c,d),rootCapacityProvider=measure))
        assertEquals(2,calls)
        assertEquals(Workspace.NEW,w.get(d.id)?.parent)
        assertNull(w.get("category:games"))
        assertTrue(w.reconcile(listOf(a.copy(label="Renamed"),b),rootCapacityProvider=measure))
        assertEquals(2,calls)
        w.locked=true
        assertTrue(w.reconcile(listOf(a,b,d),rootCapacityProvider=measure))
        assertEquals(2,calls)
    }
    @Test fun categoryFolderRequiresRoomInBothOrientations(){
        val w=Workspace()
        val initial=CatalogItem("app:a","A",null)
        assertTrue(w.reconcile(listOf(initial)))
        val reserved=(0..Workspace.MAX_SLOT).toSet()
        val next=CatalogItem("app:b","B","Tools","tools")
        assertTrue(w.reconcile(listOf(initial,next),orientation=Orientation.LANDSCAPE,
            rootReservationProvider={mapOf(Orientation.PORTRAIT to reserved)}))
        assertEquals(Workspace.NEW,w.get(next.id)?.parent)
        assertNull(w.get("category:tools"))
    }
    @Test fun rootReinstallChecksLazyCapacityAndFallsBackWithoutDisplacing(){
        val w=Workspace()
        val a=CatalogItem("app:a","A",null)
        assertTrue(w.reconcile(listOf(a)))
        assertTrue(w.moveInto(a.id,Workspace.ROOT))
        assertTrue(w.reconcile(emptyList()))
        var calls=0
        assertTrue(w.reconcile(listOf(a),rootCapacityProvider={calls++;1}))
        assertEquals(1,calls)
        assertEquals(Workspace.NEW,w.get(a.id)?.parent)
        assertTrue(w.removedSnapshot().isEmpty())
    }
    @Test fun rejectsDuplicateOrientationSlotsAndKeepsSparseArchiveSentinel(){
        val w=Workspace()
        val before=w.snapshot()
        val a=Entry("app:a",Kind.APP,"A",Workspace.NEW,0,0)
        val b=Entry("app:b",Kind.APP,"B",Workspace.NEW,1,0)
        assertFalse(w.restore(before+listOf(a,b),true))
        assertSame(before,w.snapshot())
        assertFalse(w.restore(before+listOf(a,b.copy(portrait=0,landscape=1)),true))
        assertSame(before,w.snapshot())
        assertTrue(w.restore(before+listOf(a,b.copy(landscape=1)),true))
        assertEquals(Int.MAX_VALUE-1,w.get(Workspace.ARCHIVE)!!.portrait)
    }
    @Test fun rejectsTooDeep(){
        val w=Workspace();val items=w.snapshot().toMutableList()
        for(i in 0..Workspace.MAX_DEPTH)items.add(Entry("f"+i,Kind.FOLDER,"F",if(i==0)Workspace.NEW else "f"+(i-1),0,0))
        assertFalse(w.restore(items,true));assertFalse(w.restoreLegacy(items,true))
    }
}
