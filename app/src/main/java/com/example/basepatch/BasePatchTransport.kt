package com.example.basepatch

import com.example.BuildConfig
import com.example.cloud.CloudHttpError
import com.example.cloud.CloudIntegrityError
import com.example.cloud.CloudStorageUnavailable
import com.example.cloud.REVISION_ID
import com.example.cloud.writeCloudStorage
import org.json.JSONObject
import java.io.EOFException
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

internal class BasePatchIncompatibleArtifact(val sha256: String) :
    Exception("Formato ou ABI do componente local não confirmado.")
internal class BasePatchStale : Exception("Consulta da correção local substituída.")

internal data class BasePatchOffer(val status: String, val revisionId: String? = null, val manifestToken: String? = null) {
    override fun toString() = "BasePatchOffer(status=$status, revision=$revisionId)"
    fun confirms(m: BasePatchManifest): Boolean = status == "current" && revisionId == m.revisionId

    companion object {
        fun read(json: JSONObject): BasePatchOffer {
            val status = json.getString("status")
            if (status == "unavailable") return BasePatchOffer(status)
            require(status == "available" || status == "current")
            val revision = json.getString("revisionId")
            require(REVISION_ID.matches(revision))
            val token = json.optString("manifestToken").takeIf { it.isNotBlank() }
            if (status == "available") require(token != null)
            return BasePatchOffer(status,revision,token)
        }
    }
}

/** This lane distributes only deliberately public bootstrap slots, not KEY,
 * entitlement, UI DEX, or protected Nuvem capabilities. */
internal class BasePatchTransport(
    private val installation: BasePatchInstallation,
    private val open: (String) -> HttpURLConnection = { path ->
        URL(BuildConfig.LICENSE_API_BASE_URL.trimEnd('/') + path)
            .also { require(it.protocol == "https") }.openConnection() as HttpURLConnection
    }
) {
    private fun query(): String =
        "versionCode=${installation.versionCode}&apkSha256=${installation.apkSha256}" +
            "&hostContract=${installation.hostContract}&abi=${installation.abi}"

    fun manifest(advertised: String?): BasePatchOffer {
        require(advertised == null || REVISION_ID.matches(advertised))
        val suffix = advertised?.let { "&revisionId=$it" }.orEmpty()
        val connection = open("/api/ff-local-patches/manifest?" + query() + suffix).apply {
            requestMethod = "GET"; instanceFollowRedirects = false
            connectTimeout = 12_000; readTimeout = 12_000
            setRequestProperty("Accept","application/json")
        }
        try {
            val status = connection.responseCode
            val input = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = input?.bufferedReader()?.use { reader ->
                val result = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (result.length + count > 2_050_000) throw CloudIntegrityError()
                    result.append(buffer,0,count)
                }
                result.toString()
            }.orEmpty()
            val json = runCatching { JSONObject(body) }.getOrNull()
            if (status !in 200..299) throw CloudHttpError(status,json?.optString("code").orEmpty())
            if (json == null) throw CloudIntegrityError()
            return BasePatchOffer.read(json)
        } finally { connection.disconnect() }
    }

    fun fetch(
        manifest: BasePatchManifest, entry: BasePatchEntry, store: BasePatchStore,
        stillCurrent: () -> Boolean
    ) {
        require(entry in manifest.applicable)
        if (!stillCurrent()) throw BasePatchStale()
        if (!entry.changed || store.valid(entry)) return
        val partial = store.partialFile(entry)
        if (!BasePatchStore.safePath(partial) || (partial.exists() && !partial.isFile))
            throw CloudStorageUnavailable()
        if (partial.length() > entry.sizeBytes && !partial.delete()) throw CloudStorageUnavailable()
        if (partial.length() == entry.sizeBytes) {
            if (!stillCurrent()) throw BasePatchStale()
            try {
                store.commitObject(entry)
                return
            } catch (_: CloudIntegrityError) {
                if (!partial.delete()) throw CloudStorageUnavailable()
            }
        }
        val offset = partial.length()
        val tag = "\"${entry.sha256}\""
        val connection = open("/api/ff-local-patches/object/${manifest.revisionId}/${entry.sha256}?" + query()).apply {
            requestMethod = "GET"; instanceFollowRedirects = false
            connectTimeout = 12_000; readTimeout = 30_000
            setRequestProperty("Accept-Encoding", "identity")
            if (offset > 0) {
                setRequestProperty("Range","bytes=$offset-")
                setRequestProperty("If-Range",tag)
            }
        }
        try {
            val status = connection.responseCode
            if (status != 200 && status != 206) {
                val code = runCatching { connection.errorStream?.bufferedReader()?.use { reader ->
                    val text = StringBuilder()
                    val buffer = CharArray(512)
                    while (text.length < 8192) {
                        val n = reader.read(buffer,0,minOf(buffer.size,8192 - text.length))
                        if (n <= 0) break
                        text.append(buffer,0,n)
                    }
                    JSONObject(text.toString()).optString("code")
                } }.getOrNull().orEmpty()
                if (status == 416 && partial.exists() && !partial.delete()) throw CloudStorageUnavailable()
                throw CloudHttpError(status,code)
            }
            if (!stillCurrent()) throw BasePatchStale()
            val append = status == 206
            val start = if (append) offset else 0L
            if (connection.getHeaderField("ETag") != tag ||
                connection.getHeaderField("Content-Length")?.toLongOrNull() != entry.sizeBytes - start ||
                (append && (offset <= 0 ||
                    connection.getHeaderField("Content-Range") != "bytes $offset-${entry.sizeBytes - 1}/${entry.sizeBytes}")))
                throw CloudIntegrityError()
            var received = start
            if (!BasePatchStore.safePath(partial)) throw CloudStorageUnavailable()
            writeCloudStorage { FileOutputStream(partial, append) }.use { output ->
                var failed: Throwable? = null
                try {
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(65536)
                        while (true) {
                            if (!stillCurrent()) throw BasePatchStale()
                            val n = input.read(buffer)
                            if (n < 0) break
                            if (!stillCurrent()) throw BasePatchStale()
                            if (received + n > entry.sizeBytes) throw CloudIntegrityError()
                            writeCloudStorage { output.write(buffer,0,n) }
                            received += n
                        }
                    }
                } catch (failure: Throwable) {
                    failed = failure
                    throw failure
                } finally {
                    try { writeCloudStorage { output.fd.sync() } }
                    catch (failure: CloudStorageUnavailable) {
                        if (failed != null) failed.addSuppressed(failure) else throw failure
                    }
                }
            }
            if (received != entry.sizeBytes) throw EOFException("Correção local interrompida.")
            if (!stillCurrent()) throw BasePatchStale()
            try {
                store.commitObject(entry)
            } catch (failure: CloudIntegrityError) {
                if (!partial.delete()) throw CloudStorageUnavailable()
                throw failure
            }
        } finally { connection.disconnect() }
    }
}
