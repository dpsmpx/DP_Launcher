// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.dpsmpx.dplauncher.core.BackupCrypto
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class BackupKey internal constructor(context:Context,private val alias:String,prefsName:String){
    constructor(context:Context):this(context,"dp_launcher_backup_wrap_v1","backup_key")
    private val prefs=context.getSharedPreferences(prefsName,Context.MODE_PRIVATE)
    companion object{private val LOCK=Any()}
    private fun keyStore()=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
    private fun key(create:Boolean):SecretKey{
        val store=keyStore()
        val existing=store.getKey(alias,null) as? SecretKey
        if(existing!=null)return existing
        require(create){"Backup key unavailable"}
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }
    private fun enc(b:ByteArray)=Base64.getEncoder().encodeToString(b)
    private fun dec(s:String)=Base64.getDecoder().decode(s)
    fun configure(password:CharArray)=synchronized(LOCK){
        val m=BackupCrypto.newMaterial(password)
        try{
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE,key(true));cipher.updateAAD(m.salt)
            val wrapped=cipher.doFinal(m.key)
            check(prefs.edit().putString("salt",enc(m.salt)).putString("iv",enc(cipher.iv)).putString("wrapped",enc(wrapped)).commit())
        }finally{m.key.fill(0)}
    }
    fun material():BackupCrypto.Material=synchronized(LOCK){
        val values=prefs.all
        val salt=dec(values["salt"] as? String ?: error("No backup key"))
        val iv=dec(values["iv"] as? String ?: error("No backup key"))
        val wrapped=dec(values["wrapped"] as? String ?: error("No backup key"))
        require(salt.size==16&&iv.size==12&&wrapped.size==48)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,iv));cipher.updateAAD(salt)
        BackupCrypto.Material(salt,cipher.doFinal(wrapped))
    }
    fun encrypt(raw:String):String{
        val m=material()
        return try{BackupCrypto.encrypt(raw,m)}finally{m.key.fill(0)}
    }
}
