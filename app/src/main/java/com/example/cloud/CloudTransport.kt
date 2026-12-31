package com.example.cloud

import com.example.data.net.BoundedJsonResponse
import com.example.data.net.JsonResponseTooLarge

import android.os.SystemClock
import com.example.BuildConfig
import org.json.JSONObject
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

data class CloudOffer(val status: String, val revision: String?, val manifest: String?, val grant: String?,
                      val proofServerTime: Long? = null, val proofReceivedElapsedMs: Long? = null,
                      val downloadExpiresAtSeconds: Long? = null,
                      internal val cacheKey: CloudCacheKey? = null,
                      internal val malformedCacheKey: Boolean = false,
                      internal val sessionProtocol: Int = 0,
                      internal val sessionToken: String? = null,
                      internal val parentSessionId: String? = null) {
    internal fun matchesSession(contract: com.example.license.SessionLeaseContract): Boolean {
        val id = sessionId() ?: return false
        return sessionProtocol == contract.protocol && contract.matches(id, revision)
    }
    internal fun sessionId(): String? = grant?.let { bearer ->
        java.security.MessageDigest.getInstance("SHA-256").digest(bearer.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
    /** An HTTPS server time is only a clock hint, never authorization. */
    internal fun proofTime(): Long {
        val server = proofServerTime
        val received = proofReceivedElapsedMs
        val elapsed = SystemClock.elapsedRealtime()
        return if (server != null && received != null && elapsed >= received)
            server + (elapsed - received) / 1000L else System.currentTimeMillis() / 1000L
    }
    /** TLS-provided expiry is a scheduling hint, not authorization. */
    internal fun downloadRemainingMs(): Long =
        downloadExpiresAtSeconds?.let { ((it-proofTime()).coerceAtLeast(0L))*1000L } ?: Long.MAX_VALUE

    override fun toString() = "CloudOffer(status=$status, revision=$revision)"
    /** `current` is the authorized head acknowledgment, not a new manifest. */
    internal fun acknowledgedRevision(): String? = revision?.takeIf {
        status == "current" && REVISION_ID.matches(it) && !grant.isNullOrBlank()
    }
    companion object {
        fun read(json: JSONObject?): CloudOffer {
            val status = json?.optString("status") ?: "unavailable"
            if (status != "available" && status != "current") return CloudOffer("unavailable", null, null, null)
            val revision = json?.optString("revisionId")?.takeIf(REVISION_ID::matches)
            val manifest = json?.optString("manifestToken")?.takeIf { it.isNotBlank() }
            val grant = json?.optString("downloadToken")?.takeIf { it.isNotBlank() }
            if (status == "available" && (revision == null || manifest == null || grant == null))
                return CloudOffer("unavailable", null, null, null)
            val serverTime = (json?.opt("proofServerTime") as? Number)?.toLong()?.takeIf {
                it in 1_500_000_000L..4_102_444_800L // reasonable epoch seconds, through 2099
            }
            val expiresAt = (json?.opt("expiresAt") as? String)?.takeIf {
                it.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}[.][0-9]{3}Z"))
            }?.let { stamp ->
                runCatching {
                    java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",java.util.Locale.US).apply {
                        timeZone = java.util.TimeZone.getTimeZone("UTC")
                        isLenient = false
                    }.parse(stamp)?.time?.div(1000L)
                }.getOrNull()?.takeIf { it in 1_500_000_000L..4_102_444_800L }
            }
            val cacheKey = CloudCacheKey.decode(json?.opt("cacheKey") as? String)
            return CloudOffer(status, revision, manifest, grant, serverTime,
                serverTime?.let { SystemClock.elapsedRealtime() },expiresAt,cacheKey,
                malformedCacheKey = json?.has("cacheKey") == true && cacheKey == null,
                sessionProtocol = json?.optInt("sessionProtocol",0) ?: 0)
        }
    }
}

internal object CloudSignalPolicy {
    /** Only explicit server session/KEY denial revokes a live authorization;
     * request proof or candidate confirmation failures are not session denial. */
    fun definitiveSessionDenied(status: Int, code: String): Boolean =
        status == 403 && code in setOf("KEY_DENIED","SESSION_DENIED")

    /** UI retention is separate from confirmation of a newly issued download grant. */
    fun retainPinnedStage(ready: Boolean, pinned: Boolean, priorValid: Boolean, sameAuthorization: Boolean): Boolean =
        ready && pinned && priorValid && sameAuthorization

    // LicenseStorage.save increments generation even on an ordinary renewal.
    // A skipped write, session change or different key breaks continuity.
    fun continuousRenewal(previous: Long, saved: Long, sameKey: Boolean, sameRevision: Boolean): Boolean =
        sameKey && sameRevision && (saved == previous || (previous < Long.MAX_VALUE && saved == previous + 1L))

    fun renew(status: Int, code: String): Boolean =
        status == 401 || (status == 409 && code in setOf("CLOUD_REVISION_CHANGED", "CLOUD_PROOF_REPLAYED")) ||
            (status == 403 && code in setOf("CLOUD_CONFIRM_REQUIRED", "CLOUD_PROOF_INVALID")) ||
            (status == 429 && code == "CLOUD_PROOF_BUSY")

    fun next(previous: CloudOffer, received: CloudOffer, renewed: Boolean): CloudOffer? =
        received.takeIf { it.grant != null } ?: previous.takeIf { !renewed && received.status == "unavailable" }

    fun confirms(offer: CloudOffer, manifest: CloudManifest): Boolean =
        offer.acknowledgedRevision() == manifest.revision ||
            (offer.status == "available" && offer.revision == manifest.revision &&
                !offer.grant.isNullOrBlank() && offer.manifest == manifest.token)

    fun confirmHead(offer: CloudOffer, signalRequest: (CloudOffer) -> CloudOffer,
                    renewalRequest: () -> CloudOffer): CloudOffer =
        try { signalRequest(offer) } catch (failure: CloudHttpError) {
            if (renew(failure.status, failure.code)) renewalRequest() else throw failure
        }
}

internal class CloudHttpError(val status: Int, val code: String) : Exception("HTTP $status ${code.take(60)}")
internal class CloudStaleSession : Exception("A sessão mudou durante a atualização.")
internal class VerifiedArtifactMismatch(val kind: String,val revision: String,val expected: String,val actual: String) : Exception("SHA de artefato verificado divergente")
internal class CloudIntegrityError : Exception("A integridade do arquivo da atualização não foi confirmada.")

internal object CloudTransport {
    private fun url(path: String): URL {
        val base = BuildConfig.LICENSE_API_BASE_URL.trimEnd('/')
        return URL(base + path).also { require(it.protocol == "https") }
    }

    fun signal(offer: CloudOffer,
               signer: (ByteArray) -> ByteArray = com.example.license.DeviceAttestation::signExistingCloudProof,
               open: (String) -> HttpURLConnection = { path -> url(path).openConnection() as HttpURLConnection }): CloudOffer {
        val grant = offer.grant ?: throw CloudHttpError(401,"TOKEN_REQUIRED")
        val path = "/api/cloud-update/signal"
        val connection = open(path).apply {
            requestMethod = "GET"; instanceFollowRedirects = false; useCaches = false
            connectTimeout = 12_000; readTimeout = 12_000
            setRequestProperty("Authorization", "Bearer $grant")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            CloudRequestProof.apply(connection, "GET", path, grant, timeSeconds = offer.proofTime(), signer = signer)
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = try {
                BoundedJsonResponse.read(stream, if (status in 200..299) BoundedJsonResponse.NORMAL_BYTES else BoundedJsonResponse.SMALL_BYTES)
            } catch (_: JsonResponseTooLarge) {
                if (status !in 200..299) throw CloudHttpError(status, "")
                throw CloudIntegrityError()
            }
            // Temporary proxy/server errors may contain HTML or no body. Keep
            // their HTTP status so the transfer can resume without a manual tap.
            val json = runCatching { JSONObject(body) }.getOrNull()
            if (status !in 200..299) throw CloudHttpError(status,json?.optString("code").orEmpty())
            if (json == null) throw CloudIntegrityError()
            if (json.opt("success") != true) throw CloudHttpError(status,json.optString("code"))
            val next = CloudOffer.read(json.optJSONObject("cloud")).copy(
                sessionToken = json.optString("signedToken").takeIf { it.isNotBlank() })
            if (next.malformedCacheKey) throw CloudIntegrityError()
            if (next.status == "current" && (next.grant == null || next.grant == grant)) next.copy(grant = grant,
                proofServerTime = next.proofServerTime ?: offer.proofServerTime,
                proofReceivedElapsedMs = next.proofReceivedElapsedMs ?: offer.proofReceivedElapsedMs,
                downloadExpiresAtSeconds = next.downloadExpiresAtSeconds ?: offer.downloadExpiresAtSeconds,
                cacheKey = next.cacheKey ?: offer.cacheKey,
                sessionProtocol = if (next.sessionProtocol == 0) offer.sessionProtocol else next.sessionProtocol,
                sessionToken = next.sessionToken ?: offer.sessionToken, parentSessionId = offer.parentSessionId)
            else if (offer.sessionProtocol == com.example.license.SessionLeaseContract.VERSION && next.sessionProtocol == offer.sessionProtocol && next.grant != grant)
                next.copy(parentSessionId=offer.sessionId()) else next
        } finally { connection.disconnect() }
    }

    internal data class Confirmation(val signedToken: String?,val account: JSONObject?)

    fun confirm(offer: CloudOffer, manifest: CloudManifest, measurement: String,
                validSession: () -> Boolean,
                signer: (ByteArray) -> ByteArray = com.example.license.DeviceAttestation::signExistingCloudProof,
                open: (String) -> HttpURLConnection = { path -> url(path).openConnection() as HttpURLConnection }): Confirmation {
        require(manifest.hasSecurityStage() && manifest.downloadProofVersion == DOWNLOAD_PROOF_VERSION &&
            offer.revision == manifest.revision)
        val catalog = requireNotNull(manifest.apkCatalog)
        val engine = manifest.modules.single { it.id == "security-engine" }
        require(measurement == catalog.hash)
        val grant = offer.grant ?: throw CloudHttpError(401, "TOKEN_REQUIRED")
        val body = JSONObject().put("revisionId", manifest.revision)
            .put("catalogSha256", catalog.hash).put("engineSha256", engine.hash)
            .put("measurementSha256", measurement).toString().toByteArray(Charsets.UTF_8)
        val path = "/api/cloud-update/confirm"
        if (!validSession()) throw CloudStaleSession()
        val connection = open(path).apply {
            requestMethod = "POST"; instanceFollowRedirects = false; useCaches = false; doOutput = true
            connectTimeout = 12_000; readTimeout = 12_000
            setRequestProperty("Authorization", "Bearer $grant")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setFixedLengthStreamingMode(body.size)
        }
        try {
            CloudRequestProof.apply(connection, "POST", path, grant, body = body, timeSeconds = offer.proofTime(), signer = signer)
            if (!validSession()) throw CloudStaleSession()
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            // Preserve transport failures on success and HTTP status on denial.
            val response = try {
                BoundedJsonResponse.read(stream, BoundedJsonResponse.SMALL_BYTES)
            } catch (_: JsonResponseTooLarge) {
                if (status !in 200..299) throw CloudHttpError(status, "")
                throw CloudIntegrityError()
            } catch (failure: java.io.IOException) {
                if (status !in 200..299) throw CloudHttpError(status, "")
                throw failure
            }
            val json = runCatching { JSONObject(response) }.getOrNull()
            if (status !in 200..299) throw CloudHttpError(status, json?.optString("code").orEmpty())
            if (json == null || json.opt("success") != true || json.opt("confirmed") != true) throw CloudIntegrityError()
            if (!validSession()) throw CloudStaleSession()
            return Confirmation(json.optString("signedToken").takeIf { it.isNotBlank() },json.optJSONObject("account"))
        } finally { connection.disconnect() }
    }

    fun renewSession(offer: CloudOffer, validSession: () -> Boolean,
                     signer: (ByteArray) -> ByteArray = com.example.license.DeviceAttestation::signExistingCloudProof,
                     open: (String) -> HttpURLConnection = { path -> url(path).openConnection() as HttpURLConnection }): CloudOffer {
        require(offer.sessionProtocol == com.example.license.SessionLeaseContract.VERSION)
        val grant = offer.grant ?: throw CloudHttpError(401,"TOKEN_REQUIRED")
        val path = "/api/cloud-update/renew"
        val body = "{}".toByteArray(Charsets.UTF_8)
        if (!validSession()) throw CloudStaleSession()
        val connection = open(path).apply {
            requestMethod = "POST"; instanceFollowRedirects = false; useCaches = false; doOutput = true
            connectTimeout = 12_000; readTimeout = 12_000
            setRequestProperty("Authorization", "Bearer $grant")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setFixedLengthStreamingMode(body.size)
        }
        return try {
            CloudRequestProof.apply(connection,"POST",path,grant,body=body,timeSeconds=offer.proofTime(),signer=signer)
            if (!validSession()) throw CloudStaleSession()
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = try { BoundedJsonResponse.read(stream,BoundedJsonResponse.NORMAL_BYTES) }
                catch (e: java.io.IOException) { if (status !in 200..299) throw CloudHttpError(status,""); throw e }
            val json = runCatching { JSONObject(text) }.getOrNull()
            if (status !in 200..299) throw CloudHttpError(status,json?.optString("code").orEmpty())
            if (json?.opt("success") != true) throw CloudIntegrityError()
            val next = CloudOffer.read(json.optJSONObject("cloud"))
            val token = json.optString("signedToken").takeIf { it.isNotBlank() } ?: throw CloudIntegrityError()
            if (next.status != "current" || next.revision != offer.revision || next.grant != grant ||
                next.sessionProtocol != offer.sessionProtocol || next.downloadExpiresAtSeconds == null ||
                next.cacheKey != null || next.malformedCacheKey) throw CloudIntegrityError()
            if (!validSession()) throw CloudStaleSession()
            next.copy(manifest=offer.manifest,cacheKey=offer.cacheKey,sessionToken=token)
        } finally { connection.disconnect() }
    }

    fun fetch(offer: CloudOffer, manifest: CloudManifest, module: CloudModule,
              store: CloudStore, validSession: () -> Boolean, progress: (Long) -> Unit,
              signer: (ByteArray) -> ByteArray = com.example.license.DeviceAttestation::signExistingCloudProof,
              open: (String) -> HttpURLConnection = { path -> url(path).openConnection() as HttpURLConnection }) {
        if (!validSession()) throw CloudStaleSession()
        store.confirmedRuntimeMismatch(module)?.let { throw VerifiedArtifactMismatch("module_sha_mismatch",manifest.revision,module.hash,it) }
        if (store.valid(module)) { progress(module.bytes); return }
        val partial = store.partial(module.hash)
        val transferSize = module.transferSize()
        if (partial.exists() && !partial.isFile) throw CloudStorageUnavailable()
        if (partial.length() > transferSize && !partial.delete()) throw CloudStorageUnavailable()
        if (module.encrypted() && partial.length() == transferSize) {
            // The server never persists module keys on the client. If a
            // download finished just before process exit, obtain a fresh
            // authorized response/key and resume from its final ciphertext byte.
            writeCloudStorage { java.io.RandomAccessFile(partial, "rw").use { it.setLength(transferSize - 1) } }
        } else if (partial.length() == module.bytes && !module.encrypted()) {
            if (writeCloudStorage { CloudStore.sha256(partial) } == module.hash) {
                if (!validSession()) throw CloudStaleSession()
                store.commitObject(module); progress(module.bytes); return
            }
            if (!partial.delete()) throw CloudStorageUnavailable()
        }
        val offset = partial.length()
        val expectedTag = "\"${module.hash}\""
        val grant = offer.grant ?: throw CloudHttpError(401, "TOKEN_REQUIRED")
        val path = "/api/cloud-update/object/${manifest.revision}/${module.hash}"
        val range = if (offset > 0) "bytes=$offset-" else ""
        val ifRange = if (offset > 0) expectedTag else ""
        val connection = open(path).apply {
            requestMethod = "GET"; instanceFollowRedirects = false; useCaches = false
            connectTimeout = 12_000; readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $grant")
            setRequestProperty("Accept-Encoding", "identity")
            if (offset > 0) {
                setRequestProperty("Range", range)
                setRequestProperty("If-Range", ifRange)
            }
        }
        try {
            CloudRequestProof.apply(connection, "GET", path, grant, range, ifRange, timeSeconds = offer.proofTime(), signer = signer)
            if (!validSession()) throw CloudStaleSession()
            val status = connection.responseCode
            if (status != 200 && status != 206) {
                val code = runCatching { JSONObject(BoundedJsonResponse.read(connection.errorStream, BoundedJsonResponse.SMALL_BYTES)).optString("code") }.getOrNull().orEmpty()
                if (status == 416 && partial.exists() && !partial.delete()) throw CloudStorageUnavailable()
                throw CloudHttpError(status, code)
            }
            // Full response is safe if the server could not honor a Range;
            // 206 must name precisely the remaining bytes of the immutable object.
            if (!validSession()) throw CloudStaleSession()
            val append = status == 206
            val start = if (append) offset else 0L
            if (connection.getHeaderField("ETag") != expectedTag ||
                connection.getHeaderField("Content-Length")?.toLongOrNull() != transferSize - start ||
                (append && (offset <= 0 || connection.getHeaderField("Content-Range") != "bytes $offset-${transferSize - 1}/$transferSize"))) {
                throw CloudIntegrityError()
            }
            // Only successful authenticated object replies carry this content
            // key; absent/malformed keys can never trigger a plaintext fallback.
            val moduleKey = if (module.encrypted())
                decodeCloudKey(connection.getHeaderField("X-Guarly-Module-Key")) ?: throw CloudIntegrityError()
            else null
            try {
                var received = start
                writeCloudStorage { RandomAccessFile(partial, "rw") }.use { output ->
                    writeCloudStorage { output.seek(start) }
                    // A full response to Range can break before reaching the
                    // saved prefix. Keep matching bytes, never mix different tails.
                    var retained = offset
                    val previous = if (!append && offset > 0) ByteArray(65536) else null
                    var primaryFailure: Throwable? = null
                    try {
                        progress(module.plainProgress(retained))
                        connection.inputStream.use { input ->
                            val buffer = ByteArray(65536)
                            while (true) {
                                if (!validSession()) throw CloudStaleSession()
                                val n = input.read(buffer)
                                if (n < 0) break
                                if (!validSession()) throw CloudStaleSession()
                                if (received + n > transferSize) throw CloudIntegrityError()
                                writeCloudStorage {
                                    var skip = 0
                                    if (previous != null && received < retained) {
                                        val overlap = minOf(retained - received, n.toLong()).toInt()
                                        output.readFully(previous, 0, overlap)
                                        if ((0 until overlap).all { previous[it] == buffer[it] }) {
                                            skip = overlap
                                        } else {
                                            output.setLength(received)
                                            retained = received
                                        }
                                    }
                                    if (skip < n) output.write(buffer, skip, n - skip)
                                }
                                received += n
                                progress(module.plainProgress(maxOf(received, retained)))
                            }
                        }
                    } catch (failure: Throwable) {
                        primaryFailure = failure
                        throw failure
                    } finally {
                        // Sync the retained candidate even on interruption; do not
                        // replace its original network or authorization failure.
                        try { writeCloudStorage { output.fd.sync() } }
                        catch (failure: CloudStorageUnavailable) {
                            if (primaryFailure != null) primaryFailure.addSuppressed(failure) else throw failure
                        }
                    }
                }
                if (received != transferSize) throw java.io.EOFException("Atualização interrompida.")
                if (!validSession()) throw CloudStaleSession()
                if (moduleKey != null) {
                    try {
                        store.commitEncryptedObject(module, moduleKey, validSession)
                    } catch (_: java.security.GeneralSecurityException) {
                        if (!partial.delete()) throw CloudStorageUnavailable()
                        throw CloudIntegrityError()
                    } catch (failure: java.io.InterruptedIOException) {
                        if (!validSession()) throw CloudStaleSession()
                        throw failure
                    }
                } else {
                    if (writeCloudStorage { CloudStore.sha256(partial) } != module.hash) {
                        if (!partial.delete()) throw CloudStorageUnavailable()
                        throw CloudIntegrityError()
                    }
                    if (!validSession()) throw CloudStaleSession()
                    store.commitObject(module)
                }
                progress(module.bytes)
            } finally { moduleKey?.fill(0) }
        } finally { connection.disconnect() }
    }
}

