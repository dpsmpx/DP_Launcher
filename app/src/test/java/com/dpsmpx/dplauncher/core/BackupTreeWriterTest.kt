// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class BackupTreeWriterTest{
    private class Tree:BackupTreeWriter.Backend{
        data class Doc(var name:String,var bytes:ByteArray)
        val docs=linkedMapOf<String,Doc>()
        var seq=0
        var corruptRename=false
        var failRename=false
        var renamed=false
        var duplicateRename=false
        var reusedCreate:String?=null
        var reusedRename:String?=null
        var loseFinalOnList=false
        var listsAfterRename=0
        var corruptFinalOnRetention=false
        var concurrentName:String?=null
        var conflictingNameAfterWrite:String?=null
        var keepTemporaryOnRename=false
        var falseDeleteSuccess=false
        var onDelete:((String)->Unit)?=null
        var writtenBytes=0
        var onInput:((String)->Unit)?=null
        val directories=mutableSetOf<String>()
        val extraItems=mutableListOf<BackupTreeWriter.Item>()
        val deleted=mutableListOf<String>()
        override fun list():List<BackupTreeWriter.Item>{
            if(renamed&&loseFinalOnList&&++listsAfterRename==2){
                docs.entries.removeAll{it.value.name=="dp-launcher-1700000000000-12345678-1234-1234-1234-123456789abc.json"}
            }
            if(renamed&&corruptFinalOnRetention&&++listsAfterRename==2)
                docs.values.first{it.name.startsWith("dp-launcher-1700000000000-")}.bytes=byteArrayOf(88)
            return docs.map{(id,d)->BackupTreeWriter.Item(id,d.name,id !in directories)}+extraItems
        }
        override fun create(name:String):String{
            reusedCreate?.let{return it}
            val id="id"+(++seq)
            docs[id]=Doc(name,byteArrayOf())
            return id
        }
        override fun output(id:String):OutputStream=object:ByteArrayOutputStream(){
            override fun write(b:ByteArray,off:Int,len:Int){
                super.write(b,off,len);writtenBytes+=len
            }
            override fun close(){
                docs.getValue(id).bytes=toByteArray()
                conflictingNameAfterWrite?.let{add(it,"foreign")}
                super.close()
            }
        }
        override fun input(id:String):InputStream{
            onInput?.invoke(id)
            return ByteArrayInputStream(docs.getValue(id).bytes)
        }
        override fun rename(id:String,name:String):String{
            check(!failRename)
            reusedRename?.let{return it}
            val original=docs.getValue(id)
            val doc=if(keepTemporaryOnRename)original.copy(bytes=original.bytes.copyOf()) else docs.remove(id)!!
            val next="id"+(++seq)
            doc.name=name
            if(corruptRename)doc.bytes=byteArrayOf(99)
            docs[next]=doc
            if(duplicateRename)docs["id"+(++seq)]=Doc(name,byteArrayOf(9))
            renamed=true
            concurrentName?.let{add(it,"concurrent")}
            return next
        }
        override fun delete(id:String):Boolean{
            deleted.add(id)
            if(falseDeleteSuccess)return true
            val removed=docs.remove(id)!=null
            onDelete?.invoke(id)
            return removed
        }
        fun add(name:String,data:String):String=create(name).also{docs.getValue(it).bytes=data.toByteArray()}
    }
    private val uuid=UUID.fromString("12345678-1234-1234-1234-123456789abc")
    private fun name(n:Long)="dp-launcher-"+n+"-"+uuid+".json"
    private fun write(tree:Tree,now:Long=1700000000000L,keep:Int=1,stopped:()->Boolean={false}){
        BackupTreeWriter.write(tree,"new".toByteArray(),false,keep,stopped,now,uuid)
    }
    @Test fun verifiesRenamedBytesAndRotatesOnlyOwnedCopies(){
        val tree=Tree()
        val old=tree.add(name(1699999999999L),"old")
        val other=tree.add("important.json","keep")
        val temp=tree.add("dp-launcher-incomplete-other.tmp","keep")
        write(tree)
        assertFalse(old in tree.docs)
        assertTrue(other in tree.docs&&temp in tree.docs)
        assertEquals("new",String(tree.docs.values.single{it.name==name(1700000000000L)}.bytes))
    }
    @Test fun keepsNewCopyAfterClockRollback(){
        val tree=Tree();val future=tree.add(name(1800000000000L),"future")
        write(tree)
        assertFalse(future in tree.docs)
        assertEquals(name(1700000000000L),tree.docs.values.single().name)
    }
    @Test fun corruptFinalCopyDoesNotRotatePrevious(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old");tree.corruptRename=true
        assertTrue(runCatching{write(tree)}.isFailure)
        assertEquals(setOf(old),tree.docs.keys)
    }
    @Test fun failedRenameRemovesOnlyOwnTemporary(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old");tree.failRename=true
        assertTrue(runCatching{write(tree)}.isFailure)
        assertEquals(setOf(old),tree.docs.keys)
    }
    @Test fun ambiguousProviderOutputDoesNotRotateOrDelete(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old");tree.duplicateRename=true
        assertTrue(runCatching{write(tree)}.isFailure)
        assertTrue(old in tree.docs);assertTrue(tree.deleted.isEmpty())
    }
    @Test fun cancellationAfterRenameDoesNotRotate(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old")
        assertTrue(runCatching{write(tree,stopped={tree.renamed})}.isFailure)
        assertEquals(setOf(old),tree.docs.keys)
    }
    @Test fun reusedCreateIdNeverOverwritesOrDeletesOldCopy(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old")
        tree.reusedCreate=old
        assertTrue(runCatching{write(tree)}.isFailure)
        assertEquals("old",String(tree.docs.getValue(old).bytes))
        assertTrue(tree.deleted.isEmpty())
    }
    @Test fun reusedRenameIdNeverDeletesOldCopy(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old")
        tree.reusedRename=old
        assertTrue(runCatching{write(tree)}.isFailure)
        assertEquals("old",String(tree.docs.getValue(old).bytes))
        assertTrue(tree.deleted.isEmpty())
    }
    @Test fun missingVerifiedCopyStopsRetention(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old")
        tree.loseFinalOnList=true
        assertTrue(runCatching{write(tree)}.isFailure)
        assertTrue(old in tree.docs)
        assertTrue(tree.deleted.isEmpty())
    }
    @Test fun directoriesAndForeignAliasesAreExcludedFromOwnedFiles(){
        val owned=name(1699999999999L)
        val items=listOf(BackupTreeWriter.Item("a",owned),BackupTreeWriter.Item("a","foreign",false),
            BackupTreeWriter.Item("b",name(1699999999998L),false),
            BackupTreeWriter.Item("c",name(1699999999997L)),
            BackupTreeWriter.Item("d",name(1699999999997L),false),
            BackupTreeWriter.Item("e",name(1699999999996L)))
        assertEquals(listOf("e"),BackupTreeWriter.ownedFiles(items).map{it.id})
    }
    @Test fun reusedDirectoryIdNeverOpenedOrDeleted(){
        val tree=Tree();val dir=tree.add("existing directory","old")
        tree.directories.add(dir);tree.reusedCreate=dir
        assertTrue(runCatching{write(tree)}.isFailure)
        assertEquals("old",String(tree.docs.getValue(dir).bytes))
        assertTrue(tree.deleted.isEmpty())
    }
    @Test fun retentionNeverDeletesDirectoriesOrAliasedIds(){
        val tree=Tree()
        val dir=tree.add(name(1699999999998L),"directory")
        tree.directories.add(dir)
        val aliased=tree.add(name(1699999999997L),"aliased")
        tree.extraItems.add(BackupTreeWriter.Item(aliased,"foreign",false))
        val old=tree.add(name(1699999999999L),"old")
        write(tree)
        assertTrue(dir in tree.docs&&aliased in tree.docs)
        assertEquals(listOf(old),tree.deleted)
    }
    @Test fun changedVerifiedBytesStopRetention(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old")
        tree.corruptFinalOnRetention=true
        assertTrue(runCatching{write(tree)}.isFailure)
        assertEquals("old",String(tree.docs.getValue(old).bytes))
        assertTrue(tree.deleted.isEmpty())
    }
    @Test fun concurrentCopyIsNeverRotatedByThisWriter(){
        val tree=Tree();tree.add(name(1699999999999L),"old")
        val concurrent=name(1699999999998L);tree.concurrentName=concurrent
        write(tree)
        assertEquals("concurrent",String(tree.docs.values.single{it.name==concurrent}.bytes))
    }
    @Test fun cancellationDuringStreamingKeepsPreviousCopy(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old")
        assertTrue(runCatching{
            BackupTreeWriter.write(tree,ByteArray(32768),false,1,{tree.writtenBytes>=8192},1700000000000L,uuid)
        }.isFailure)
        assertEquals(8192,tree.writtenBytes)
        assertEquals(setOf(old),tree.docs.keys)
        assertEquals("old",String(tree.docs.getValue(old).bytes))
    }
    @Test fun conflictingFinalNameDuringWritePreventsRename(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old")
        val final=name(1700000000000L)
        tree.conflictingNameAfterWrite=final
        assertTrue(runCatching{write(tree)}.isFailure)
        assertFalse(tree.renamed)
        assertTrue(old in tree.docs)
        assertEquals("foreign",String(tree.docs.values.single{it.name==final}.bytes))
    }
    @Test fun changedOldIdentityDuringVerificationIsNotDeleted(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old")
        var finalReads=0
        tree.onInput={id->
            if(tree.renamed&&tree.docs[id]?.name==name(1700000000000L)&&++finalReads==2){
                tree.docs.getValue(old).name="foreign.json"
            }
        }
        write(tree)
        assertEquals("foreign.json",tree.docs.getValue(old).name)
        assertEquals("old",String(tree.docs.getValue(old).bytes))
        assertTrue(tree.deleted.isEmpty())
    }
    @Test fun finalIdentityChangedDuringReadbackFailsEvenWithoutRotation(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old")
        tree.onInput={id->if(tree.renamed)tree.docs.getValue(id).name="changed.json"}
        assertTrue(runCatching{write(tree,keep=30)}.isFailure)
        assertEquals("old",String(tree.docs.getValue(old).bytes))
        assertTrue(tree.deleted.isEmpty())
    }
    @Test fun finalAliasDuringReadbackFailsWithoutDeletingAmbiguousDocuments(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old")
        tree.onInput={id->if(tree.renamed)tree.extraItems.add(BackupTreeWriter.Item(id,"foreign",false))}
        assertTrue(runCatching{write(tree,keep=30)}.isFailure)
        assertEquals("old",String(tree.docs.getValue(old).bytes))
        assertTrue(tree.deleted.isEmpty())
    }
    @Test fun finalDisappearanceAtReadbackFailsWithoutRotation(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old")
        tree.loseFinalOnList=true
        assertTrue(runCatching{write(tree,keep=30)}.isFailure)
        assertEquals(setOf(old),tree.docs.keys)
        assertTrue(tree.deleted.isEmpty())
    }
    @Test fun renameThatLeavesTemporaryCannotAcknowledgeCompletion(){
        val tree=Tree();val old=tree.add(name(1699999999999L),"old")
        tree.keepTemporaryOnRename=true
        assertTrue(runCatching{write(tree,keep=30)}.isFailure)
        assertEquals("old",String(tree.docs.getValue(old).bytes))
        assertTrue(tree.docs.values.any{it.name.startsWith("dp-launcher-incomplete-")})
        assertFalse(old in tree.deleted)
    }
    @Test fun falseDeleteSuccessStopsRotationAndPreservesVerifiedCopy(){
        val tree=Tree();val a=tree.add(name(1699999999999L),"old-a")
        val b=tree.add(name(1699999999998L),"old-b")
        tree.falseDeleteSuccess=true
        assertTrue(runCatching{write(tree)}.isFailure)
        assertEquals(listOf(a),tree.deleted)
        assertTrue(a in tree.docs&&b in tree.docs)
        assertEquals("new",String(tree.docs.values.single{it.name==name(1700000000000L)}.bytes))
    }
    @Test fun corruptionDuringDeleteStopsFurtherRotation(){
        val tree=Tree();val a=tree.add(name(1699999999999L),"old-a")
        val b=tree.add(name(1699999999998L),"old-b")
        tree.onDelete={id->if(id==a)tree.docs.values.single{it.name==name(1700000000000L)}.bytes=byteArrayOf(99)}
        assertTrue(runCatching{write(tree)}.isFailure)
        assertEquals(listOf(a),tree.deleted)
        assertEquals("old-b",String(tree.docs.getValue(b).bytes))
    }
    @Test fun cancellationDuringDeletePreservesOtherCopies(){
        val tree=Tree();val a=tree.add(name(1699999999999L),"old-a")
        val b=tree.add(name(1699999999998L),"old-b")
        assertTrue(runCatching{write(tree,stopped={tree.deleted.isNotEmpty()})}.isFailure)
        assertEquals(listOf(a),tree.deleted)
        assertTrue(b in tree.docs)
        assertEquals("new",String(tree.docs.values.single{it.name==name(1700000000000L)}.bytes))
    }
    @Test fun emptyPayloadNeverCreatesDocument(){
        val tree=Tree()
        assertTrue(runCatching{BackupTreeWriter.write(tree,byteArrayOf(),false,1,{false},1700000000000L,uuid)}.isFailure)
        assertTrue(tree.docs.isEmpty())
    }
    @Test fun duplicateOldNamesAreNeverDeleted(){
        val tree=Tree()
        val a=tree.add(name(1699999999998L),"a");val b=tree.add(name(1699999999998L),"b")
        val old=tree.add(name(1699999999999L),"old")
        write(tree)
        assertTrue(a in tree.docs&&b in tree.docs);assertFalse(old in tree.docs)
    }
}
