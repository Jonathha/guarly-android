package com.example.license

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal object LicenseStorage {
    private const val PREFS = "license_vault"
    private const val ALIAS = "ffoptimizer_license_vault_aes_v1"

    private var generation = 0L
    private val dispatchIdentity = DispatchKeyIdentity()

    internal data class SavedGrant(val key: String, val grant: String?, val generation: Long)

    @Synchronized
    internal fun snapshot(context: Context): SavedGrant? =
        readLicenseKey(context)?.let { SavedGrant(it, readSignedGrant(context), generation) }

    // Wait for the preceding apply() on this same vault before a planned
    // process exit. Do not copy the KEY or grant into the installation marker.
    @Synchronized
    internal fun flushBeforeRestart(context: Context): Boolean =
        snapshot(context)?.grant?.isNotBlank() == true &&
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().commit()

    internal data class GrantReceipt(val wallMs: Long, val elapsedMs: Long)

    // Elapsed time is comparable only within the recorded Android boot. Old grants
    // and devices which do not expose boot count must revalidate with the Worker.
    @Synchronized
    internal fun grantReceipt(context: Context, grant: String): GrantReceipt? {
        val boot = bootCount(context) ?: return null
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong("grant_boot", -1L) != boot || readSignedGrant(context) != grant) return null
        val wall = prefs.getLong("grant_wall", 0L)
        val elapsed = prefs.getLong("grant_elapsed", -1L)
        if (wall <= 0 || elapsed < 0 || elapsed > SystemClock.elapsedRealtime()) return null
        return GrantReceipt(wall, elapsed)
    }

    private fun bootCount(context: Context): Long? = runCatching {
        Settings.Global.getInt(context.contentResolver, "boot_count", -1)
            .takeIf { it >= 0 }?.toLong()
    }.getOrNull()

    fun readLicenseKey(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val iv = prefs.getString("key_iv", null) ?: return null
        val ciphertext = prefs.getString("key_data", null) ?: return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            String(cipher.doFinal(Base64.decode(ciphertext, Base64.NO_WRAP)), StandardCharsets.UTF_8)
        }.onFailure {
            com.example.data.logs.AppLogStore.error("storage", "Não foi possível recuperar a licença local: ${it.javaClass.simpleName}")
        }.getOrNull()
    }

    internal class DispatchKey(val key: String, val proof: DispatchKeyIdentity.Proof)

    // Only a real vault read, serialized with KEY writes, produces a proof.
    // No main-thread call performs another AndroidKeyStore decryption.
    @Synchronized
    internal fun confirmDispatchKey(context: Context): DispatchKey? {
        // Unrelated concurrent vault reads must not erase a witness from a
        // later KEY write. Only this serialized proof read may revoke it on
        // failure (in addition to save/clear below).
        val key = readLicenseKey(context) ?: run {
            dispatchIdentity.invalidate()
            return null
        }
        return DispatchKey(key, dispatchIdentity.confirmVerifiedKey(key))
    }

    internal fun isDispatchKeyCurrent(proof: DispatchKeyIdentity.Proof): Boolean =
        dispatchIdentity.holds(proof)

    fun readSignedGrant(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("signed_grant", null)

    private fun presentationFingerprint(key: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(key.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    /** Only selects whether to overlap a read-only request, never grants access. */
    @Synchronized
    internal fun hasFinalPresentationMarker(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = snapshot(context)?.key ?: return false
        return prefs.getString("final_presentation_key", null) ==
            presentationFingerprint(key) &&
            !prefs.getString("final_presentation_apk", null).isNullOrBlank()
    }

    /** Marker for a local presentation only. Never a cloud or Game Space grant. */
    @Synchronized
    internal fun recordFinalPresentation(context: Context, expectedKey: String, apk: String): Boolean {
        val current = snapshot(context) ?: return false
        if (current.key != expectedKey || current.grant.isNullOrBlank()) return false
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("final_presentation_key", presentationFingerprint(expectedKey))
            .putString("final_presentation_apk", apk).commit()
    }

    @Synchronized
    fun clearGrant(context: Context) {
        dispatchIdentity.invalidate()
        generation++
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("signed_grant").remove("grant_wall").remove("grant_elapsed")
            .remove("grant_boot").remove("final_presentation_key").remove("final_presentation_apk").apply()
    }

    // A definitive denial applies to this KEY and session revision only.
    // Clear before publishing the invalidation, so an in-flight save cannot resurrect it.
    @Synchronized
    internal fun invalidateGrantForKey(
        context: Context, expectedKey: String, expectedRevision: Long, message: String
    ): Boolean {
        if (GameSpaceSession.revision() != expectedRevision) return false
        val savedKey = try {
            readLicenseKey(context)
        } catch (failure: Exception) {
            com.example.data.logs.AppLogStore.error("license", "Falha ao ler licença durante revogação", failure)
            null
        }
        if (savedKey != null && savedKey != expectedKey) return false
        // A missing/corrupt KEY cannot keep the previous process session alive.
        return invalidateGrantAndProcess(context, expectedRevision, message)
    }

    @Synchronized
    internal fun invalidateGrantForGeneration(
        context: Context, expectedKey: String, expectedRevision: Long, expectedGeneration: Long, message: String
    ): Boolean {
        if (generation != expectedGeneration) return false
        return invalidateGrantForKey(context, expectedKey, expectedRevision, message)
    }

    /** Close the exact process authorization, preserving the saved KEY and identity.
     * Neither a stale response nor an unsigned response can publish a replacement. */
    @Synchronized
    internal fun invalidateCommercialGrant(context: Context, expectedKey: String,
                                           expectedRevision: Long, expectedGeneration: Long,
                                           continueOpenedGame: LicenseClient.GrantDeadline? = null): Boolean {
        if (generation != expectedGeneration || GameSpaceSession.revision() != expectedRevision ||
            readLicenseKey(context) != expectedKey) return false
        try {
            clearGrant(context)
        } catch (failure: Exception) {
            com.example.data.logs.AppLogStore.error("license", "Falha ao limpar autorização comercial local", failure)
        } finally {
            if (continueOpenedGame == null ||
                !GameSpaceSession.retainForCommercialRecheck(continueOpenedGame, expectedRevision))
                GameSpaceSession.invalidate(expectedRevision, "Confirme novamente seu acesso.", commercialCheck = true)
        }
        return true
    }

    @Synchronized
    internal fun invalidateSession(context: Context, message: String) {
        invalidateGrantAndProcess(context, GameSpaceSession.revision(), message)
    }

    private fun invalidateGrantAndProcess(
        context: Context, expectedRevision: Long, message: String
    ): Boolean {
        var invalidated = false
        try {
            clearGrant(context)
        } catch (failure: Exception) {
            // The local generation already advanced; even a persistence error
            // must not leave a live grant or overlay authorized.
            com.example.data.logs.AppLogStore.error("license", "Falha ao limpar autorização local", failure)
        } finally {
            invalidated = GameSpaceSession.invalidate(expectedRevision, message)
        }
        return invalidated
    }

    // A late response must not overwrite a different KEY or recreate a cleared grant.
    @Synchronized
    internal fun updateGrantIfCurrent(
        context: Context,
        expected: SavedGrant,
        grant: String?,
        stillCurrent: () -> Boolean
    ): Boolean {
        if (!stillCurrent() || snapshot(context) != expected) return false
        if (grant == null) clearGrant(context) else save(context, expected.key, grant)
        return true
    }

    // Phase promotion has already been verified against the exact signed session.
    // Preserve its original boot/wall/elapsed receipt and generation: confirmation
    // is not renewal, and never establishes a new deadline.
    @Synchronized
    internal fun promoteGrantIfCurrent(context: Context, expected: SavedGrant, grant: String,
                                        stillCurrent: () -> Boolean): Boolean {
        if (!stillCurrent() || snapshot(context) != expected || expected.grant.isNullOrBlank()) return false
        return context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString("signed_grant",grant).commit()
    }

    @Synchronized
    internal fun saveActivationIfCurrent(
        context: Context, expected: SavedGrant?, key: String, grant: String
    ): Boolean {
        if (snapshot(context) != expected) return false
        save(context, key, grant)
        return true
    }

    @Synchronized
    fun save(context: Context, licenseKey: String, signedGrant: String) {
        // Before any new KEY can become visible, the old dispatch witness ends.
        // Re-encrypting the same KEY for a renewed grant keeps its witness.
        dispatchIdentity.invalidateUnlessSame(licenseKey)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(licenseKey.toByteArray(StandardCharsets.UTF_8))
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (prefs.getString("final_presentation_key", null) !=
            presentationFingerprint(licenseKey)) {
            editor.remove("final_presentation_key").remove("final_presentation_apk")
        }
        editor.putString("key_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("key_data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString("signed_grant", signedGrant)
            .putLong("grant_wall", System.currentTimeMillis())
            .putLong("grant_elapsed", SystemClock.elapsedRealtime())
            .putLong("grant_boot", bootCount(context) ?: -1L)
            .apply()
        generation++
    }

    // Reports contain a historical signed authorization, so keep the queue in
    // the existing non-backed-up encrypted vault, not in logs or public files.
    @Synchronized internal fun hasDeliverableIntegrityReports(context: Context): Boolean {
        val prefs=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
        return prefs.all.keys.any { it.startsWith("integrity_report_") && deliverable(prefs,it) }
    }

    private fun rejectionKey(entry: String) = entry.replaceFirst("integrity_report_","integrity_rejected_")
    private fun unavailableKey(entry: String) = entry.replaceFirst("integrity_report_","integrity_unavailable_")
    private fun deliverable(prefs: android.content.SharedPreferences, entry: String) =
        !prefs.getBoolean(rejectionKey(entry),false) && !prefs.getBoolean(unavailableKey(entry),false)

    // A user reopening the app can retry inaccessible encrypted records once.
    // Background jobs must not spin forever on records that cannot be decrypted.
    @Synchronized internal fun reconsiderUnavailableIntegrityReports(context: Context) {
        val prefs=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
        val keys=prefs.all.keys.filter { it.startsWith("integrity_unavailable_") }
        if(keys.isNotEmpty()) prefs.edit().also { editor -> keys.forEach { editor.remove(it) } }.commit()
    }

    @Synchronized internal fun enqueueIntegrityReport(context: Context, id: String, body: String): Boolean {
        require(body.toByteArray(Charsets.UTF_8).size <= 8192)
        val prefs = context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
        val keys=prefs.all.keys
        val entry = "integrity_report_$id"
        if (prefs.contains(entry)) return readIntegrityReport(prefs.getString(entry,null)) == body
        // A permanent rejection retains the evidence but must not consume the
        // active queue quota. Bound total retained storage; never silently evict.
        val pending=keys.count { it.startsWith("integrity_report_") && deliverable(prefs,it) }
        val retained=keys.count { it.startsWith("integrity_report_") || it.startsWith("integrity_failed_") }
        if (pending >= 16 || retained >= 128) return false
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,getOrCreateKey())
        val encrypted = cipher.doFinal(body.toByteArray(Charsets.UTF_8))
        val sealed = Base64.encodeToString(cipher.iv,Base64.NO_WRAP)+":"+Base64.encodeToString(encrypted,Base64.NO_WRAP)
        return prefs.edit().putString(entry,sealed).commit()
    }

    private fun readIntegrityReport(sealed: String?): String? = runCatching {
        val parts = checkNotNull(sealed).split(":",limit=2)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,getOrCreateKey(),GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)))
        String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),Charsets.UTF_8)
    }.onFailure {
        // Keep inaccessible evidence. Do not expose the payload or exception message.
        com.example.data.logs.AppLogStore.error("integrity", "Registro pendente inacessível; evidência preservada: ${it.javaClass.simpleName}")
    }.getOrNull()

    @Synchronized internal fun pendingIntegrityReports(context: Context): List<Pair<String,String>> {
        val prefs = context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
        return prefs.all.entries.filter { it.key.startsWith("integrity_report_") && deliverable(prefs,it.key) }.sortedBy { it.key }.mapNotNull { entry ->
            val body=readIntegrityReport(entry.value as? String)
            if(body==null) prefs.edit().putBoolean(unavailableKey(entry.key),true).commit()
            body?.let { entry.key to it }
        }
    }

    @Synchronized internal fun acknowledgeIntegrityReport(context: Context, entry: String): Boolean {
        require(entry.startsWith("integrity_report_"))
        return context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().remove(entry).remove(rejectionKey(entry)).remove(unavailableKey(entry)).commit()
    }

    @Synchronized internal fun markIntegrityReportRejected(context: Context, entry: String): Boolean {
        require(entry.startsWith("integrity_report_"))
        val prefs=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
        if (!prefs.contains(entry)) return false
        // No removal without positive ACK. A definitive rejection is retained
        // but paused to avoid unbounded requests for an irrecoverable record.
        val marked=prefs.edit().putBoolean(rejectionKey(entry),true).commit()
        if(marked) com.example.data.logs.AppLogStore.warn("integrity","Relatório recusado pelo servidor; evidência preservada localmente")
        return marked
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
