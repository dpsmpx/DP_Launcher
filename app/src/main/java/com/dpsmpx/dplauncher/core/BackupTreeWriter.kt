// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/** Provider-neutral write protocol; Android adapter enforces persisted SAF permission. */
object BackupTreeWriter{
    const val MAX_BYTES=12*1024*1024
    data class Item(val id:String,val name:String,val file:Boolean=true)
    /** Count identities across ALL children, including directories and foreign files. */
    fun ownedFiles(items:List<Item>):List<Item>{
        val ids=items.groupingBy{it.id}.eachCount()
        val names=items.groupingBy{it.name}.eachCount()
        return items.filter{it.file&&it.id.isNotBlank()&&BackupNames.owned(it.name)&&ids[it.id]==1&&names[it.name]==1}
    }
    interface Backend{
        fun list():List<Item>
        fun create(name:String):String
        fun output(id:String):OutputStream
        fun input(id:String):InputStream
        fun rename(id:String,name:String):String
        fun delete(id:String):Boolean
    }
    private fun matches(backend:Backend,id:String,bytes:ByteArray,stopped:()->Boolean):Boolean{
        return backend.input(id).use{input->
            val buffer=ByteArray(8192)
            var offset=0
            while(true){
                if(stopped())return@use false
                val count=input.read(buffer)
                if(count<0)return@use offset==bytes.size
                if(count==0||count>bytes.size-offset)return@use false
                for(i in 0 until count)if(buffer[i]!=bytes[offset+i])return@use false
                offset+=count
            }
            @Suppress("UNREACHABLE_CODE")
            false
        }
    }
    fun write(backend:Backend,bytes:ByteArray,encrypted:Boolean,keep:Int,stopped:()->Boolean,
              now:Long=System.currentTimeMillis(),uuid:UUID=UUID.randomUUID()){
        require(bytes.size in 1..MAX_BYTES&&now in 1000000000000L..9999999999999L)
        check(!stopped())
        val name="dp-launcher-"+now+"-"+uuid+if(encrypted)".dpb" else ".json"
        val temporary="dp-launcher-incomplete-"+uuid+".tmp"
        val before=backend.list()
        require(before.none{it.name==name||it.name==temporary})
        val existingIds=before.mapTo(hashSetOf()){it.id}
        val temp=backend.create(temporary)
        // A broken provider can return an existing document ID from create().
        // Never open or delete such a document even if the returned name is plausible.
        check(temp.isNotBlank()&&temp !in existingIds){"Provider reused existing document ID"}
        var renamedId:String?=null
        var verified=false
        fun unique(items:List<Item>,id:String,expected:String)=
            items.filter{it.id==id||it.name==expected}.singleOrNull()==Item(id,expected)
        try{
            check(unique(backend.list(),temp,temporary)&&!stopped())
            backend.output(temp).use{output->
                var offset=0
                while(offset<bytes.size){
                    check(!stopped())
                    val count=minOf(8192,bytes.size-offset)
                    output.write(bytes,offset,count)
                    offset+=count
                }
                check(!stopped())
            }
            check(matches(backend,temp,bytes,stopped)&&!stopped())
            // The provider may have changed IDs or names during streaming.
            val beforeRename=backend.list()
            check(unique(beforeRename,temp,temporary)&&beforeRename.none{it.name==name}&&!stopped())
            val finalId=backend.rename(temp,name)
            renamedId=finalId
            check(finalId.isNotBlank()&&finalId !in existingIds){"Provider reused existing document ID on rename"}
            fun completed(items:List<Item>)=unique(items,finalId,name)&&
                items.none{it.name==temporary||(temp!=finalId&&it.id==temp)}
            check(completed(backend.list())&&!stopped())
            check(matches(backend,finalId,bytes,stopped)&&!stopped())
            // Even when retention will delete nothing, reject a rename/alias/
            // disappearance during final readback before acknowledging success.
            val saved=backend.list()
            check(completed(saved)&&!stopped())
            verified=true
            val expired=BackupNames.expiredKeeping(ownedFiles(saved).map{it.name},keep,name).toSet()
            // Never rotate a document which appeared concurrently after our initial snapshot.
            for(child in ownedFiles(saved).filter{it in before}){
                if(child.id!=finalId&&child.name in expired){
                    check(!stopped())
                    // Revalidate before deletion; never delete ambiguous names or changed IDs.
                    val current=backend.list()
                    // If the new copy disappeared or became ambiguous, do not rotate old copies.
                    check(completed(current)&&matches(backend,finalId,bytes,stopped)&&!stopped())
                    // Re-list after reading bytes: the provider may change its
                    // document identities during the verification stream.
                    val confirmed=backend.list()
                    check(completed(confirmed)&&!stopped())
                    if(unique(current,child.id,child.name)&&unique(confirmed,child.id,child.name)){
                        check(backend.delete(child.id))
                        // A provider can report success without removing the old ID,
                        // or change the new copy during deletion. Stop immediately.
                        val afterDelete=backend.list()
                        check(completed(afterDelete)&&afterDelete.none{it.id==child.id}&&!stopped())
                        check(matches(backend,finalId,bytes,stopped)&&!stopped())
                        check(completed(backend.list())&&!stopped())
                    }
                }
            }
            check(!stopped())
        }finally{
            // After a rename, delete only a uniquely identified unverified document;
            // otherwise preserve it for inspection. Never touch old copies here.
            if(!verified)runCatching{
                val id=renamedId
                if(id==null){
                    if(unique(backend.list(),temp,temporary))backend.delete(temp)
                }else if(id !in existingIds){
                    if(unique(backend.list(),id,name))backend.delete(id)
                }
            }
        }
    }
}
