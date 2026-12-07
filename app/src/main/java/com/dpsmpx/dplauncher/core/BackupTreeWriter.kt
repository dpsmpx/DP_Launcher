// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/** Provider-neutral write protocol; Android adapter enforces persisted SAF permission. */
object BackupTreeWriter{
    const val MAX_BYTES=12*1024*1024
    data class Item(val id:String,val name:String)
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
        require(bytes.size<=MAX_BYTES&&now in 1000000000000L..9999999999999L)
        check(!stopped())
        val name="dp-launcher-"+now+"-"+uuid+if(encrypted)".dpb" else ".json"
        val temporary="dp-launcher-incomplete-"+uuid+".tmp"
        require(backend.list().none{it.name==name||it.name==temporary})
        val temp=backend.create(temporary)
        var renamedId:String?=null
        var verified=false
        try{
            backend.output(temp).use{it.write(bytes)}
            check(matches(backend,temp,bytes,stopped)&&!stopped())
            val finalId=backend.rename(temp,name)
            renamedId=finalId
            val saved=backend.list()
            check(saved.count{it.name==name}==1&&saved.count{it.id==finalId}==1&&saved.any{it.id==finalId&&it.name==name})
            check(matches(backend,finalId,bytes,stopped)&&!stopped())
            verified=true
            val expired=BackupNames.expiredKeeping(saved.map{it.name},keep,name).toSet()
            for(child in saved){
                if(child.id!=finalId&&child.name in expired){
                    check(!stopped())
                    // Revalidate before deletion; never delete ambiguous names or changed IDs.
                    val current=backend.list().filter{it.name==child.name||it.id==child.id}
                    if(current.singleOrNull()==child)check(backend.delete(child.id))
                }
            }
        }finally{
            // After a rename, delete only a uniquely identified unverified document;
            // otherwise preserve it for inspection. Never touch old copies here.
            if(!verified)runCatching{
                val id=renamedId
                if(id==null){
                    val match=backend.list().filter{it.id==temp&&it.name==temporary}
                    if(match.size==1)backend.delete(temp)
                }else{
                    val match=backend.list().filter{it.id==id||it.name==name}
                    if(match.singleOrNull()==Item(id,name))backend.delete(id)
                }
            }
        }
    }
}
