package com.example.basepatch

import android.util.Base64
import com.example.cloud.REVISION_ID
import com.example.cloud.SHA256
import com.example.cloud.verifyCloudSignature
import org.json.JSONObject

/** The installed host explicitly knows these slots; a server manifest cannot add a loader or destination. */
internal object BasePatchSlots {
    const val KEY_UI = "key-ui"
    const val HEADING = "update-heading-font"
    const val BODY = "update-body-font"
    const val STARTUP_PRESENTATION = "startup-presentation"
    const val INTEGRITY_SIGNALS = "integrity-signals"
    const val NATIVE = "native-so"
    const val DATA = "data"
    const val ANY = "any"
    val nativeAbis = setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
    val ids = setOf(KEY_UI, HEADING, BODY, STARTUP_PRESENTATION, INTEGRITY_SIGNALS)
    val fullInventory = nativeAbis.map { KEY_UI to it }.toSet() + setOf(HEADING to ANY, BODY to ANY, STARTUP_PRESENTATION to ANY, INTEGRITY_SIGNALS to ANY)

    fun kind(id: String): String = when (id) {
        KEY_UI -> NATIVE
        HEADING, BODY, STARTUP_PRESENTATION, INTEGRITY_SIGNALS -> DATA
        else -> error("Componente local não registrado.")
    }
    fun minBytes(id: String): Long = when (id) {
        STARTUP_PRESENTATION -> StartupPresentation.MIN_BYTES.toLong()
        INTEGRITY_SIGNALS -> IntegritySignals.MIN_BYTES.toLong()
        else -> if (kind(id) == NATIVE) 64L else 20L
    }
    fun maxBytes(id: String): Long = when (id) {
        STARTUP_PRESENTATION -> StartupPresentation.MAX_BYTES.toLong()
        INTEGRITY_SIGNALS -> IntegritySignals.MAX_BYTES.toLong()
        else -> if (kind(id) == NATIVE) 250_000_000L else 4_000_000L
    }
}

internal data class BasePatchDigest(val sha256: String, val bytes: Long)

internal data class BasePatchEntry(
    val id: String, val kind: String, val abi: String, val baseSha256: String,
    val sha256: String, val sizeBytes: Long
) {
    val changed: Boolean get() = sha256 != baseSha256
}

internal data class BasePatchManifest(
    val revisionId: String, val generation: Long, val sourceCommit: String,
    val applicable: List<BasePatchEntry>, val token: String
) {
    companion object {
        fun verify(token: String, installation: BasePatchInstallation,
                   verify: (ByteArray, ByteArray) -> Boolean = ::verifyCloudSignature): BasePatchManifest {
            require(token.length in 1..2_000_000)
            val parts = token.split('.')
            require(parts.size == 2 && parts.all { it.matches(Regex("[A-Za-z0-9_-]+")) })
            val flags = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            val payload = Base64.decode(parts[0], flags)
            val signature = Base64.decode(parts[1], flags)
            require(signature.size == 64 && verify(payload, signature)) { "Manifesto local sem assinatura válida." }

            // Verify the exact bytes before decoding and use a distinct purpose
            // and inventory. A UI manifest cannot authorize pre-KEY content.
            val j = JSONObject(String(payload, Charsets.UTF_8))
            fun integer(obj: JSONObject, key: String): Long {
                val value = obj.get(key)
                require(value is Number && value.toString().matches(Regex("[0-9]+")))
                return value.toString().toLong()
            }
            require(integer(j, "schema") == 1L && j.getString("purpose") == "guarly-local-patches-v1" &&
                j.getString("appId") == "com.jonathha.ffgameoptimizer")
            val revision = j.getString("revisionId")
            val generation = integer(j, "generation")
            val commit = j.getString("sourceCommit")
            require(REVISION_ID.matches(revision) && generation > 0 && commit.matches(Regex("[a-f0-9]{40}")))
            require(j.getString("createdAt").matches(Regex(
                "[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{1,9})?Z")))
            val base = j.getJSONObject("base")
            require(j.getString("hostContract") == installation.hostContract &&
                integer(base, "versionCode") == installation.versionCode.toLong() &&
                base.getString("apkSha256") == installation.apkSha256)

            val entries = j.getJSONArray("patches")
            require(entries.length() == BasePatchSlots.fullInventory.size)
            val parsed = (0 until entries.length()).map { index ->
                val e = entries.getJSONObject(index)
                val id = e.getString("id")
                val kind = e.getString("kind")
                val abi = e.getString("abi")
                val source = e.getString("baseSha256")
                val target = e.getString("sha256")
                val bytes = integer(e, "sizeBytes")
                require((id to abi) in BasePatchSlots.fullInventory && kind == BasePatchSlots.kind(id) &&
                    SHA256.matches(source) && SHA256.matches(target) && bytes in BasePatchSlots.minBytes(id)..BasePatchSlots.maxBytes(id))
                BasePatchEntry(id, kind, abi, source, target, bytes)
            }
            require(parsed.map { it.id to it.abi }.toSet() == BasePatchSlots.fullInventory)
            // Shared font bytes may be reused by two registered slots. A native
            // object cannot ambiguously represent different ABIs or a font.
            require(parsed.groupBy { it.sha256 }.values.all { group ->
                group.map { it.sizeBytes }.distinct().size == 1 &&
                    (group.size == 1 || group.all { it.id == BasePatchSlots.HEADING || it.id == BasePatchSlots.BODY })
            })
            require(parsed.distinctBy { it.sha256 }.sumOf { it.sizeBytes } <= 500_000_000L)
            val applicable = parsed.filter { it.abi == installation.abi || it.abi == BasePatchSlots.ANY }
            require(applicable.map { it.id }.toSet() == BasePatchSlots.ids)
            applicable.forEach { entry ->
                val actual = requireNotNull(installation.originals[entry.id])
                require(entry.baseSha256 == actual.sha256) { "Componente local não corresponde à OB instalada." }
                if (!entry.changed) require(entry.sizeBytes == actual.bytes)
            }
            return BasePatchManifest(revision, generation, commit, applicable, token)
        }
    }
}
