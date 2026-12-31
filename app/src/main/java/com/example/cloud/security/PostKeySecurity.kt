package com.example.cloud.security

import android.content.Context
import com.example.cloud.CloudHttpError
import com.example.cloud.VerifiedArtifactMismatch
import com.example.cloud.CloudIntegrityError
import com.example.cloud.CloudManifest
import com.example.cloud.CloudNativeBundle
import com.example.cloud.CloudOffer
import com.example.cloud.CloudStaleSession
import com.example.cloud.CloudStore
import com.example.cloud.CloudTransport
import com.example.cloud.CLOUD_NATIVE_KIND
import com.example.cloud.DOWNLOAD_PROOF_VERSION
import com.example.cloud.SHA256
import com.example.cloud.ui.CloudNativeLibraries
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Verify the exact signed OB catalog before mounting any product module.
 * Downloads stay in the existing authorized content store; no unrelated data
 * are read or deleted. A damaged artifact or unavailable verifier is retryable,
 * never evidence by itself of fraud or a reason to issue an account ban.
 */
internal object PostKeySecurity {
    private var loaded: CloudNativeBundle.Library? = null

    fun prepare(context: Context, offer: CloudOffer, manifest: CloudManifest,
                store: CloudStore, confirmSession: (CloudTransport.Confirmation) -> Unit = {}, validSession: () -> Boolean) {
        require(manifest.hasSecurityStage() && manifest.downloadProofVersion == DOWNLOAD_PROOF_VERSION)
        val catalog = requireNotNull(manifest.apkCatalog).objectModule()
        val engine = manifest.modules.single { it.id == "security-engine" }
        if (!validSession()) throw CloudStaleSession()
        val resourceStarted = android.os.SystemClock.elapsedRealtime()
        CloudTransport.fetch(offer, manifest, catalog, store, validSession, {})
        if (!validSession()) throw CloudStaleSession()
        CloudTransport.fetch(offer, manifest, engine, store, validSession, {})
        com.example.data.logs.AppLogStore.diagnostic("startup", "PostKeySecurity.securityResources",
            "Recursos de verificação preparados", android.os.SystemClock.elapsedRealtime() - resourceStarted)
        val verifyStarted = android.os.SystemClock.elapsedRealtime()
        val measured = verify(context, manifest, store, validSession)
        com.example.data.logs.AppLogStore.diagnostic("startup", "PostKeySecurity.verifyLocal",
            "Conferência local concluída", android.os.SystemClock.elapsedRealtime() - verifyStarted)
        val confirmStarted = android.os.SystemClock.elapsedRealtime()
        val signed = CloudTransport.confirm(offer, manifest, measured, validSession)
        com.example.data.logs.AppLogStore.diagnostic("startup", "PostKeySecurity.confirmRemote",
            "Resposta de confirmação recebida", android.os.SystemClock.elapsedRealtime() - confirmStarted)
        val publishStarted = android.os.SystemClock.elapsedRealtime()
        confirmSession(signed)
        store.confirmProduct(validSession)
        com.example.data.logs.AppLogStore.diagnostic("startup", "PostKeySecurity.confirmLocal",
            "Confirmação local concluída", android.os.SystemClock.elapsedRealtime() - publishStarted)
    }

    @Synchronized
    fun verify(context: Context, manifest: CloudManifest, store: CloudStore,
               validSession: () -> Boolean, allModules: Boolean = false): String {
        if (!validSession()) throw CloudStaleSession()
        require(manifest.hasSecurityStage() && manifest.downloadProofVersion == DOWNLOAD_PROOF_VERSION)
        val catalog = requireNotNull(manifest.apkCatalog).objectModule()
        val engine = manifest.modules.single { it.id == "security-engine" }
        store.confirmedRuntimeMismatch(engine)?.let { throw VerifiedArtifactMismatch("module_sha_mismatch",manifest.revision,engine.hash,it) }
        if (!store.valid(catalog) || !store.valid(engine)) throw CloudIntegrityError()
        val catalogJson = JSONObject(store.objectFile(catalog.hash,catalog.kind).readText(Charsets.UTF_8))
        require(catalogJson.getString("apkSha256") == manifest.base.apk &&
            catalogJson.getInt("versionCode") == manifest.base.code &&
            catalogJson.getInt("schemaVersion") == 1 &&
            SHA256.matches(catalogJson.getString("certSha256")))
        // The root has already authenticated the signature and SHA of the OB.
        // Bind this catalogue again to the current installed base, not a URL or a
        // caller-selected file. Native code never receives arbitrary device paths.
        val base = File(context.applicationInfo.sourceDir)
        if (!base.isFile) throw CloudIntegrityError()
        if (base.length() != catalogJson.getLong("apkSizeBytes")) {
            verifyStableApkMismatch(context,manifest.base.apk,manifest.revision)
            throw CloudIntegrityError()
        }
        val archive = CloudNativeBundle.Archive(engine.id, store.objectFile(engine.hash,CLOUD_NATIVE_KIND),
            engine.hash, engine.bytes, engine.abis)
        if (loaded == null) {
            val extracted = requireNotNull(CloudNativeBundle.extract(listOf(archive),
                CloudNativeLibraries.processAbi(context,false),
                File(context.codeCacheDir,"cloud-security"), "guarly_security"))
            val library = requireNotNull(extracted.libraries["guarly_security"])
            val file = library.verifiedFile() ?: throw CloudIntegrityError()
            if (!validSession()) throw CloudStaleSession()
            try { System.load(file.absolutePath) }
            catch (_: LinkageError) { throw CloudHttpError(503, "VERIFIER_UNAVAILABLE") }
            loaded = library
        }
        // JNI cannot be replaced in a live process. Existing loaded verifier is
        // still from a signed archive; next process uses the latest approved one.
        val existing = requireNotNull(loaded)
        if (existing.verifiedFile() == null) throw CloudIntegrityError()
        val objects = if (allModules) manifest.retainedObjects() else listOf(catalog,engine)
        for(item in objects) {
            store.confirmedRuntimeMismatch(item)?.let { throw VerifiedArtifactMismatch("module_sha_mismatch",manifest.revision,item.hash,it) }
            if(!store.valid(item)) throw CloudIntegrityError()
        }
        val files = JSONArray(objects.distinctBy { it.hash }.map { item ->
            val path = store.objectFile(item.hash,item.kind).canonicalPath
            JSONObject().put("id",item.id).put("path",path).put("sizeBytes",item.bytes).put("sha256",item.hash)
        })
        val request = JSONObject().put("schema",1).put("apkPath",base.canonicalPath)
            .put("catalog",catalogJson).put("files",files)
        val response = try {
            JSONObject(String(PostKeyNative.inspect(request.toString().toByteArray(Charsets.UTF_8)), Charsets.UTF_8))
        } catch (_: LinkageError) { throw CloudHttpError(503,"VERIFIER_UNAVAILABLE") }
        if (!validSession()) throw CloudStaleSession()
        if (response.optInt("schema") != 1) throw CloudIntegrityError()
        when (response.optString("status")) {
            "verified" -> {
                val measured = response.optString("measurementSha256")
                if (measured != catalog.hash) throw CloudIntegrityError()
                return measured
            }
            "unavailable" -> throw CloudHttpError(503, "VERIFIER_UNAVAILABLE")
            else -> {
                val reasons = response.optJSONArray("reasons")
                if (response.optString("status") == "corrupt" && reasons != null &&
                    (0 until reasons.length()).any { reasons.optJSONObject(it)?.optString("code") == "apk_hash_mismatch" })
                    verifyStableApkMismatch(context,manifest.base.apk,manifest.revision)
                // Repairable cache damage and unavailable reads are not APK mismatch evidence.
                throw CloudIntegrityError()
            }
        }
    }

    private fun verifyStableApkMismatch(context: Context, expected: String,revision: String) {
        val first = runCatching { com.example.license.LicenseClient.apkSha256(context) }.getOrNull() ?: return
        if (first == expected || !SHA256.matches(first)) return
        val second = runCatching { com.example.license.LicenseClient.apkSha256(context) }.getOrNull()
        if (first == second) throw VerifiedArtifactMismatch("apk_sha_mismatch",revision,expected,first)
    }
}

