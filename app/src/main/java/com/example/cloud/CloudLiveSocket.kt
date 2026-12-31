package com.example.cloud

import android.os.SystemClock
import com.example.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Authenticated foreground-only invalidation stream. No content, actions or tokens accepted from messages. */
internal class CloudLiveSocket(private val wake: () -> Unit) {
    private val client by lazy {
        OkHttpClient.Builder().connectTimeout(12,TimeUnit.SECONDS)
            .readTimeout(0,TimeUnit.SECONDS).pingInterval(30,TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false).build()
    }
    private var grant: String? = null
    private var generation = 0L
    private var socket: WebSocket? = null
    private var healthy = false
    private var pending = false
    private var denial: Pair<String,String>? = null
    private var protocol = 0
    private var failures = 0
    private var retryAt = 0L

    @Synchronized fun stop() {
        generation++
        socket?.cancel()
        socket = null; grant = null; healthy = false; pending = false; denial = null; protocol = 0
        failures = 0; retryAt = 0
    }

    @Synchronized fun isHealthy(): Boolean = healthy
    @Synchronized fun hasRefresh(): Boolean = pending
    @Synchronized fun consumeRefresh(): Boolean = pending.also { pending = false }
    @Synchronized fun takeDenial(offer: CloudOffer): String? = denial.also { denial = null }?.takeIf { it.first == offer.grant }?.second

    @Synchronized fun nextRetryDelay(now: Long): Long =
        if (socket != null) 60_000L else (retryAt - now).coerceIn(1_000L,60_000L)

    @Synchronized fun ensure(offer: CloudOffer): Boolean {
        val token = offer.grant ?: run { stop(); return false }
        if (offer.downloadRemainingMs() == 0L) { stop(); return false }
        if (grant != token) {
            stop()
            grant = token
            protocol = offer.sessionProtocol
        }
        if (denial != null || socket != null || SystemClock.elapsedRealtime() < retryAt) return false
        val marker = ++generation
        val path = "/api/cloud-update/live"
        try {
            val endpoint = BuildConfig.LICENSE_API_BASE_URL.trimEnd('/')
            require(endpoint.startsWith("https://"))
            val request = Request.Builder().url(endpoint + path).get()
                .header("Authorization","Bearer $token")
            CloudRequestProof.headers("GET",path,token,timeSeconds=offer.proofTime()).forEach { (k,v) -> request.header(k,v) }
            socket = client.newWebSocket(request.build(),object: WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) = connected(marker)
                override fun onMessage(webSocket: WebSocket, text: String) {
                    // An untrusted event is only a hint; the authenticated signal
                    // and actual signed candidate decide whether anything changes.
                    if (text.length > 128) return
                    val event = runCatching { JSONObject(text) }.getOrNull() ?: return
                    if (offer.sessionProtocol == com.example.license.SessionLeaseContract.VERSION) {
                        when (event.optString("type")) {
                            "revoked", "blocked" -> {
                                val code = event.optString("code")
                                if (event.keys().asSequence().toSet() == setOf("type","code") && code in
                                    setOf("KEY_DENIED","SESSION_DENIED","COMMERCIAL_ACCESS_REQUIRED","SESSION_CHANGED","OB_REQUIRED","DOWNLOAD_GRANT_EXPIRED"))
                                    deny(marker,code)
                            }
                            "update" -> if (event.keys().asSequence().toSet() == setOf("type","code","revisionId") &&
                                event.optString("code") == "CLOUD_REVISION_CHANGED" && REVISION_ID.matches(event.optString("revisionId")) &&
                                event.optString("revisionId") != offer.revision) refresh(marker)
                        }
                    } else if (event.keys().asSequence().toSet() == setOf("type") && event.opt("type") == "refresh") refresh(marker)
                }
                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000,null)
                    lost(marker)
                }
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = lost(marker)
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    // A handshake denial is only an invalidation hint. Only the
                    // existing authenticated signal can resolve session status.
                    if (offer.sessionProtocol == com.example.license.SessionLeaseContract.VERSION && response?.code in setOf(401,403,409)) {
                        val code = runCatching { JSONObject(response!!.peekBody(1024).string()).optString("code") }.getOrNull()
                        if (code in setOf("KEY_DENIED","SESSION_DENIED","COMMERCIAL_ACCESS_REQUIRED","OB_REQUIRED","DOWNLOAD_GRANT_EXPIRED")) deny(marker,requireNotNull(code))
                    }
                    lost(marker,response?.code in setOf(401,403,409))
                }
            })
        } catch (_: Exception) { lost(marker) }
        return true
    }

    @Synchronized private fun connected(marker: Long) {
        if (marker != generation) return
        healthy = true
        failures = 0
        if (protocol != com.example.license.SessionLeaseContract.VERSION) pending = true // legacy catch-up
        wake()
    }

    @Synchronized private fun refresh(marker: Long) {
        if (marker != generation || !healthy) return
        pending = true
        wake()
    }

    @Synchronized private fun deny(marker: Long, code: String) {
        if (marker != generation) return
        denial = grant?.let { it to code }
        wake()
    }

    @Synchronized private fun lost(marker: Long, catchup: Boolean = false) {
        if (marker != generation) return
        generation++
        socket = null; healthy = false
        if (catchup && protocol != com.example.license.SessionLeaseContract.VERSION) pending = true
        failures++
        val wait = when (failures) { 1 -> 3_000L; 2 -> 10_000L; 3 -> 30_000L; else -> 60_000L }
        retryAt = SystemClock.elapsedRealtime() + wait
        wake()
    }
}
