// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.core

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCrypto {
    const val PREFIX="DPBACKUP1"
    const val ITERATIONS=600000
    private const val MAX=8*1024*1024
    private val random=SecureRandom()
    data class Material(val salt:ByteArray,val key:ByteArray)
    fun randomBytes(n:Int)=ByteArray(n).also{random.nextBytes(it)}
    fun derive(password:CharArray,salt:ByteArray):Material{
        require(password.isNotEmpty()&&password.size<=1024&&salt.size==16)
        val spec=PBEKeySpec(password,salt,ITERATIONS,256)
        return try{Material(salt.copyOf(),SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded)}
        finally{spec.clearPassword()}
    }
    fun newMaterial(password:CharArray)=derive(password,randomBytes(16))
    fun encrypted(raw:String)=raw.startsWith(PREFIX+"\n")
    private fun b64(b:ByteArray)=Base64.getEncoder().encodeToString(b)
    private fun un64(s:String)=Base64.getDecoder().decode(s)
    private fun header(salt:ByteArray)=PREFIX+"\n"+ITERATIONS+"\n"+b64(salt)+"\n"
    fun encrypt(raw:String,material:Material):String{
        val bytes=raw.toByteArray(Charsets.UTF_8);require(bytes.size<=MAX&&material.salt.size==16&&material.key.size==32)
        val nonce=randomBytes(12);val head=header(material.salt)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,SecretKeySpec(material.key,"AES"),GCMParameterSpec(128,nonce))
        cipher.updateAAD(head.toByteArray(Charsets.UTF_8))
        return head+b64(nonce)+"\n"+b64(cipher.doFinal(bytes))
    }
    fun decrypt(envelope:String,password:CharArray):String{
        require(envelope.length<=12*1024*1024)
        val lines=envelope.split('\n',limit=5)
        require(lines.size==5&&lines[0]==PREFIX&&lines[1]==ITERATIONS.toString())
        val salt=un64(lines[2]);val nonce=un64(lines[3]);require(salt.size==16&&nonce.size==12)
        val data=un64(lines[4]);require(data.size in 16..MAX+16)
        val material=derive(password,salt)
        try{
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE,SecretKeySpec(material.key,"AES"),GCMParameterSpec(128,nonce))
            cipher.updateAAD(header(salt).toByteArray(Charsets.UTF_8))
            return String(cipher.doFinal(data),Charsets.UTF_8)
        }finally{material.key.fill(0)}
    }
}
