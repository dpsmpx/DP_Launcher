// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

/** Plain-text notes are optional and cannot affect APK identity or installation. */
data class ReleaseNote(val code:Long,val version:String,val en:List<String>,val ru:List<String>){
    fun lines(language:String)=if(language=="ru")ru else en
}
internal object ReleaseHistory{
    const val MAX_ENTRIES=64
    const val MAX_LINES=6
    const val MAX_LINE=350
    fun valid(note:ReleaseNote)=note.code in 1..Int.MAX_VALUE.toLong()&&
        UpdatePolicy.validTag("v"+note.version)&&listOf(note.en,note.ru).all{lines->
            lines.size in 1..MAX_LINES&&lines.all{it.isNotBlank()&&it.length<=MAX_LINE&&it.none(Char::isISOControl)}
        }
    fun since(notes:List<ReleaseNote>,installed:Long,target:Long)=notes
        .filter{it.code>installed&&it.code<=target}.sortedBy{it.code}
    fun coverageFloor(notes:List<ReleaseNote>,declared:Long?):Long?{
        val first=notes.minOfOrNull{it.code} ?: return null
        return declared?.takeIf{it in 0 until first} ?: (first-1)
    }
    fun changelog(language:String,tag:String):String{
        require(UpdatePolicy.validTag(tag))
        val name=if(language=="ru")"CHANGELOG.md" else "CHANGELOG.en.md"
        return "https://github.com/"+UpdatePolicy.REPO+"/blob/"+tag+"/docs/"+name
    }
}
