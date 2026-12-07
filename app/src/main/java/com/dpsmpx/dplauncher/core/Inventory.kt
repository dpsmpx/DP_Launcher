// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

data class InventoryItem(val packageName:String,val label:String="",val installerPackage:String="",val installerLabel:String="")
object Inventory {
    const val LIMIT=10000
    private val packagePattern=Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*")
    private val header=listOf("package","label","installerPackage","installerLabel")
    fun validate(items:List<InventoryItem>):List<InventoryItem>{
        require(items.size<=LIMIT)
        require(items.all{packagePattern.matches(it.packageName)&&it.packageName.length<=255&&it.label.length<=4096&&it.installerPackage.length<=255&&it.installerLabel.length<=4096})
        require(items.map{it.packageName}.toSet().size==items.size){"Duplicate package"}
        return items.sortedBy{it.packageName}
    }
    fun writeDelimited(items:List<InventoryItem>,separator:Char):String {
        require(separator==','||separator=='\t')
        fun quote(s:String)="\""+s.replace("\"","\"\"")+"\""
        return (listOf(header)+validate(items).map{listOf(it.packageName,it.label,it.installerPackage,it.installerLabel)})
            .joinToString("\r\n"){row->row.joinToString(separator.toString(),transform=::quote)}
    }
    fun readDelimited(input:String,separator:Char):List<InventoryItem>{
        require(separator==','||separator=='\t')
        val s=input.removePrefix("\uFEFF")
        val rows=mutableListOf<List<String>>();val row=mutableListOf<String>();val field=StringBuilder()
        var i=0;var quoted=false;var closed=false
        fun finishField(){row.add(field.toString());field.clear();closed=false;require(row.size<=4)}
        fun finishRow(){finishField();if(row.any{it.isNotEmpty()})rows.add(row.toList());row.clear();require(rows.size<=LIMIT+1)}
        while(i<s.length){
            val c=s[i++]
            if(quoted){
                if(c=='"'){
                    if(i<s.length&&s[i]=='"'){field.append('"');i++}else{quoted=false;closed=true}
                }else field.append(c)
            }else when{
                c==separator->finishField()
                c=='\r'||c=='\n'->{if(c=='\r'&&i<s.length&&s[i]=='\n')i++;finishRow()}
                c=='"'&&field.isEmpty()&&!closed->quoted=true
                closed||c=='"'->throw IllegalArgumentException("Invalid quoting")
                else->field.append(c)
            }
            require(field.length<=4096)
        }
        require(!quoted){"Unclosed quote"}
        if(field.isNotEmpty()||row.isNotEmpty()||closed)finishRow()
        val hasHeader=rows.firstOrNull()==header
        return validate((if(hasHeader)rows.drop(1)else rows).map{r->
            require(r.size==1||r.size==4)
            InventoryItem(r[0].trim(),r.getOrElse(1){""},r.getOrElse(2){""},r.getOrElse(3){""})
        })
    }
}
