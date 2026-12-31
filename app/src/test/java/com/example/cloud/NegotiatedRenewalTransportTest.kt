package com.example.cloud

import android.app.Application
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=Application::class)
class NegotiatedRenewalTransportTest {
    private val revision="00000000-0000-4000-8000-000000000001"
    private val bearer="a".repeat(43)
    private val pair=KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private fun sign(bytes:ByteArray)=Signature.getInstance("SHA256withECDSA").run { initSign(pair.private);update(bytes);sign() }
    private fun response(token:String=bearer)=JSONObject().put("success",true).put("signedToken","signed-test-fixture")
        .put("cloud",JSONObject().put("status","current").put("revisionId",revision).put("downloadToken",token)
            .put("sessionProtocol",2).put("expiresAt","2030-01-01T00:00:00.000Z")).toString()
    private class Fake(private val status:Int,body:String):HttpURLConnection(URL("https://test.invalid/api/cloud-update/renew")) {
        private val input=body.toByteArray()
        val sent=ByteArrayOutputStream()
        override fun connect(){}
        override fun disconnect(){}
        override fun usingProxy()=false
        override fun getResponseCode()=status
        override fun getInputStream()=ByteArrayInputStream(input)
        override fun getErrorStream()=ByteArrayInputStream(input)
        override fun getOutputStream()=sent
    }
    @Test fun oneAuthenticatedRequestSameBearerNoFollowup() {
        var calls=0
        val fake=Fake(200,response())
        val prior=CloudOffer("current",revision,"manifest",bearer,sessionProtocol=2)
        val next=CloudTransport.renewSession(prior,{true},::sign) { path ->
            assertEquals("/api/cloud-update/renew",path); calls++;fake
        }
        assertEquals(1,calls);assertEquals("POST",fake.requestMethod);assertEquals("{}",fake.sent.toString("UTF-8"))
        assertEquals(bearer,next.grant);assertEquals("manifest",next.manifest);assertEquals("signed-test-fixture",next.sessionToken)
        assertNotNull(fake.getRequestProperty("X-Guarly-Proof-Signature"))
    }
    @Test fun refusesChangedBearerAndNoNetworkAfterCancellation() {
        val prior=CloudOffer("current",revision,"manifest",bearer,sessionProtocol=2)
        assertThrows(CloudIntegrityError::class.java) { CloudTransport.renewSession(prior,{true},::sign){Fake(200,response("b".repeat(43)))} }
        assertThrows(CloudStaleSession::class.java) { CloudTransport.renewSession(prior,{false},::sign){throw AssertionError("network reached") } }
        val error=assertThrows(CloudHttpError::class.java) { CloudTransport.renewSession(prior,{true},::sign){Fake(403,"""{"success":false,"code":"SESSION_DENIED"}""")} }
        assertEquals("SESSION_DENIED",error.code)
    }
}
