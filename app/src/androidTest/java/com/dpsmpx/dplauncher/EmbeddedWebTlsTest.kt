// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dpsmpx.dplauncher.core.EmbeddedSearchPolicy
import com.dpsmpx.dplauncher.core.EmbeddedSearchSession.State
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.Proxy
import java.security.KeyFactory
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real Android TLS transport against a loopback fixture. The public test
 * key/certificate are deliberately not secrets; never package them in main.
 * Certificate SAN localhost/127.0.0.1, validity 2020–2047. */
@RunWith(AndroidJUnit4::class)
class EmbeddedWebTlsTest{
    private val certificate="MIIBXDCCAQGgAwIBAgIITq2tPFuHnI0wCgYIKoZIzj0EAwIwFDESMBAGA1UEAxMJbG9jYWxob3N0MB4XDTIwMDEwMTAwMDAwMFoXDTQ3MDUxOTAwMDAwMFowFDESMBAGA1UEAxMJbG9jYWxob3N0MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEH18aYnSugDrES24HkNZZMnBXp8aTAk+5frDTD6IKiMmsZX2BoNKVK9jtBMxBmJf4enWEFHC2UQzUM+vv6kn0/qM9MDswHQYDVR0OBBYEFH0PRMvXDTGYDmIL9ik4brUaE9pfMBoGA1UdEQQTMBGCCWxvY2FsaG9zdIcEfwAAATAKBggqhkjOPQQDAgNJADBGAiEA/h+rGKmr4Cxl7j8s2RR/a8LaEEwtOFTxeOAf3sou/TwCIQDqkqBUOxtybBJ6OkOuRCw8Xui/xnc0CMKbTmWBu/iMDQ=="
    private val privateKey="MEECAQAwEwYHKoZIzj0CAQYIKoZIzj0DAQcEJzAlAgEBBCCT9DJ+rUXFg6hHC/DIJucElkVwuLKLr89c5Tw4zddM0w=="
    private fun decode(raw:String)=android.util.Base64.decode(raw,android.util.Base64.DEFAULT)
    private fun cert()=CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(decode(certificate))) as X509Certificate
    private fun store()=KeyStore.getInstance(KeyStore.getDefaultType()).apply{load(null,null)}
    private fun serverContext():SSLContext{
        val password="onlyfortest".toCharArray()
        val key=KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(decode(privateKey)))
        val keys=store().apply{setKeyEntry("fixture",key,password,arrayOf(cert()))}
        val managers=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply{init(keys,password)}
        return SSLContext.getInstance("TLS").apply{init(managers.keyManagers,null,null)}
    }
    private fun clientContext():SSLContext{
        val trust=store().apply{setCertificateEntry("fixture",cert())}
        val managers=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply{init(trust)}
        return SSLContext.getInstance("TLS").apply{init(null,managers.trustManagers,null)}
    }
    private fun fixture(expectRequest:Boolean,code:Int=200,
        run:(String)->Unit){
        val executor=Executors.newSingleThreadExecutor()
        val server=serverContext().serverSocketFactory.createServerSocket(0,1,InetAddress.getByName("127.0.0.1")) as SSLServerSocket
        server.soTimeout=10000
        try{
            val completed=executor.submit<Boolean>{
                (server.accept() as SSLSocket).use{socket->
                    socket.soTimeout=8000
                    try{
                        socket.startHandshake()
                        val reader=socket.inputStream.bufferedReader(Charsets.US_ASCII)
                        val request=reader.readLine()?:return@submit false
                        assertTrue("POST /search expected",request.startsWith("POST /search HTTP/1."))
                        var length=-1
                        while(true){
                            val header=reader.readLine()?:error("Missing header terminator")
                            if(header.isEmpty())break
                            if(header.startsWith("Content-Length:",true))length=header.substringAfter(':').trim().toInt()
                        }
                        assertTrue(length in 1..8192)
                        val body=CharArray(length)
                        var offset=0
                        while(offset<body.size){
                            val n=reader.read(body,offset,body.size-offset)
                            check(n>0);offset+=n
                        }
                        assertEquals(EmbeddedSearchPolicy.body("русский & Kotlin","ru"),String(body))
                        val response="""{"results":[{"title":"Local TLS result","url":"https://example.test/article","content":"Test fixture"}]}""".toByteArray(Charsets.UTF_8)
                        val status=if(code==200)"200 OK"else "302 Found"
                        val location=if(code==302)"Location: https://127.0.0.1:${server.localPort}/redirected\r\n"else ""
                        val header="HTTP/1.1 $status\r\nContent-Type: application/json\r\nContent-Length: ${response.size}\r\n${location}Connection: close\r\n\r\n"
                        socket.outputStream.apply{write(header.toByteArray(Charsets.US_ASCII));write(response);flush()}
                        true
                    }catch(error:SSLException){
                        if(expectRequest)throw error
                        false
                    }
                }
            }
            run("https://127.0.0.1:${server.localPort}/search")
            assertEquals(expectRequest,completed.get(12,TimeUnit.SECONDS))
        }finally{
            server.close()
            executor.shutdownNow()
        }
    }
    @Test fun realTlsPostWithExplicitTestTrust(){
        val factory=clientContext().socketFactory
        fixture(true){endpoint->
            val result=EmbeddedWebSearch.search(endpoint,"русский & Kotlin","ru"){
                (it.openConnection(Proxy.NO_PROXY) as HttpsURLConnection).apply{sslSocketFactory=factory}
            }
            assertEquals(1,result.hits.size)
            assertFalse(result.partial)
            assertEquals("Local TLS result",result.hits.single().title)
            assertEquals("https://example.test/article",result.hits.single().url)
        }
    }
    @Test fun defaultTrustRejectsUntrustedFixture(){
        fixture(false){endpoint->
            val failure=runCatching{EmbeddedWebSearch.search(endpoint,"русский & Kotlin","ru"){
                it.openConnection(Proxy.NO_PROXY) as HttpsURLConnection
            }}.exceptionOrNull()
            assertTrue("Default TLS must reject the fixture certificate: $failure",failure is SSLException)
            assertEquals(State.TLS_ERROR,EmbeddedWebSearch.failureState(requireNotNull(failure)))
        }
    }
    @Test fun realTlsRedirectRemainsAnError(){
        val factory=clientContext().socketFactory
        fixture(true,302){endpoint->
            val failure=runCatching{EmbeddedWebSearch.search(endpoint,"русский & Kotlin","ru"){
                (it.openConnection(Proxy.NO_PROXY) as HttpsURLConnection).apply{sslSocketFactory=factory}
            }}.exceptionOrNull()
            assertTrue(failure is EmbeddedWebSearch.Redirect)
            assertEquals(State.REDIRECT,EmbeddedWebSearch.failureState(requireNotNull(failure)))
        }
    }
}
