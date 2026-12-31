package com.example.cloud

import android.util.Base64
import com.example.BuildConfig
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

internal val SHA256 = Regex("[a-f0-9]{64}")
internal val REVISION_ID = Regex("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}")
private val MODULE_ID = Regex("[a-z][a-z0-9-]{0,63}")
internal const val CLOUD_DEX_KIND = "dex-jar"
internal const val CLOUD_NATIVE_KIND = "native-zip"
internal const val CLOUD_CATALOG_KIND = "apk-catalog"
internal const val DOWNLOAD_PROOF_VERSION = 1
internal const val CLOUD_ENCRYPTION_VERSION = 1
internal const val LIVE_PRESENTATION_VERSION = 1
internal const val CLOUD_PRESENTATION_KIND = "ui-presentation"
internal val CLOUD_NATIVE_ABIS = setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")

internal data class CloudBase(val host: String, val code: Int, val apk: String)
internal data class CloudModule(val id: String, val name: String, val kind: String, val hash: String,
                                val bytes: Long, val dependencies: List<String>, val abis: List<String> = emptyList(),
                                val encryptionVersion: Int? = null)
internal data class CloudApkCatalog(val hash: String, val bytes: Long) {
    fun objectModule() = CloudModule("apk-catalog", "Catálogo da OB", CLOUD_CATALOG_KIND, hash, bytes, emptyList())
}
internal data class CloudPresentationDescriptor(val hash: String, val bytes: Long) {
    fun objectModule() = CloudModule("ui-presentation","Apresentação",CLOUD_PRESENTATION_KIND,hash,bytes,emptyList())
}
internal data class CloudManifest(val revision: String, val generation: Long, val base: CloudBase,
                                  val modules: List<CloudModule>, val token: String, val apkCatalog: CloudApkCatalog? = null,
                                  val downloadProofVersion: Int? = null,
                                  val livePresentationVersion: Int? = null,
                                  val uiPresentation: CloudPresentationDescriptor? = null) {
    fun hasEncryptedModules(): Boolean = modules.isNotEmpty() && modules.all { it.encrypted() }
    fun hasLivePresentation(): Boolean = livePresentationVersion == LIVE_PRESENTATION_VERSION && uiPresentation != null
    fun hasSecurityStage(): Boolean = apkCatalog != null && modules.any {
        it.id == "security-engine" && it.kind == CLOUD_NATIVE_KIND && it.abis.toSet() == CLOUD_NATIVE_ABIS && it.dependencies.isEmpty()
    } && modules.any { it.id == "native-features" && "security-engine" in it.dependencies } &&
        modules.any { it.id == "ui-shell" && "security-engine" in it.dependencies }
    fun retainedObjects(): List<CloudModule> = modules + listOfNotNull(apkCatalog?.objectModule(),uiPresentation?.objectModule())
    /** Actual post-Stage8 transfer inventory, including required visual data. */
    fun transferObjects(): List<CloudModule> = modules + listOfNotNull(uiPresentation?.objectModule())

    /** New host contract requires its complete baseline engine inventory. Old
     * DEX-only parser fixtures remain usable without enabling a production host. */
    fun hasNativeFeatures(): Boolean = modules.any {
        it.id == "native-features" && it.kind == CLOUD_NATIVE_KIND && it.abis.toSet() == CLOUD_NATIVE_ABIS
    }
    fun hasRetiredTouchFreeFeatures(): Boolean = modules.any {
        it.id == "native-features" && it.kind == CLOUD_NATIVE_KIND && it.abis == listOf("arm64-v8a") &&
            it.dependencies == listOf("security-engine")
    } && modules.any {
        it.id == "ui-shell" && it.kind == CLOUD_DEX_KIND && it.abis.isEmpty() &&
            it.dependencies.toSet() == setOf("native-features", "security-engine")
    } && modules.map { it.id }.toSet() == setOf("ui-shell", "native-features", "security-engine")
    companion object {
        private const val MAX_OBJECT_BYTES = 250_000_000L
        private const val MAX_TOTAL_BYTES = 500_000_000L

        // Verify signature against the exact server payload bytes, never re-serialize JSON.
        fun verify(token: String, expected: CloudBase, verify: (ByteArray, ByteArray) -> Boolean = ::verifyCloudSignature): CloudManifest {
            require(token.length in 1..2_000_000)
            val parts = token.split('.')
            require(parts.size == 2)
            val bytes = Base64.decode(parts[0], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val signature = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            require(signature.size == 64 && verify(bytes, signature)) { "Manifesto da atualização sem assinatura válida." }
            val j = JSONObject(String(bytes, StandardCharsets.UTF_8))
            require(j.getInt("schema") == 1 && j.getString("purpose") == "guarly-cloud-manifest-v1" &&
                j.getString("appId") == "com.jonathha.ffgameoptimizer")
            require(j.getString("sourceCommit").matches(Regex("[a-f0-9]{40}")))
            val revision = j.getString("revisionId")
            val generation = j.getLong("generation")
            val rawBase = j.getJSONObject("base")
            val base = CloudBase(j.getString("hostContract"), rawBase.getInt("versionCode"), rawBase.getString("apkSha256"))
            require(REVISION_ID.matches(revision) && generation > 0 && base == expected && SHA256.matches(base.apk) && SHA256.matches(base.host))
            val downloadProofVersion = if (j.has("downloadProofVersion")) {
                val version = j.get("downloadProofVersion")
                require(version == DOWNLOAD_PROOF_VERSION) { "Versão de prova de atualização incompatível." }
                DOWNLOAD_PROOF_VERSION
            } else null
            val catalog = if (j.has("apkCatalog")) {
                val entry = j.getJSONObject("apkCatalog")
                require(entry.keys().asSequence().toSet() == setOf("sha256", "sizeBytes"))
                CloudApkCatalog(entry.getString("sha256"), entry.getLong("sizeBytes")).also {
                    require(SHA256.matches(it.hash) && it.bytes in 100..4_194_304L)
                }
            } else null
            val livePresentationVersion = if (j.has("livePresentationVersion")) {
                require(j.get("livePresentationVersion") == LIVE_PRESENTATION_VERSION)
                LIVE_PRESENTATION_VERSION
            } else null
            val presentation = if (j.has("uiPresentation")) {
                val entry = j.getJSONObject("uiPresentation")
                require(entry.keys().asSequence().toSet() == setOf("sha256","sizeBytes"))
                val length = entry.get("sizeBytes")
                require(length is Int || length is Long)
                CloudPresentationDescriptor(entry.getString("sha256"), (length as Number).toLong()).also {
                    require(SHA256.matches(it.hash) && it.bytes in 31..CloudPresentationParser.MAX_BYTES.toLong())
                }
            } else null
            require((livePresentationVersion != null) == (presentation != null))
            val entries = j.getJSONArray("modules")
            require(entries.length() in 1..256)
            val modules = (0 until entries.length()).map { i ->
                val m = entries.getJSONObject(i)
                val deps = m.getJSONArray("dependencies")
                require(m.getInt("minSdk") == 24 && android.os.Build.VERSION.SDK_INT >= 24)
                val rawAbis = m.getJSONArray("abis")
                require(rawAbis.length() <= CLOUD_NATIVE_ABIS.size)
                val abis = (0 until rawAbis.length()).map { rawAbis.getString(it) }
                val encryption = if (m.has("encrypted")) {
                    require(m.get("encrypted") == CLOUD_ENCRYPTION_VERSION)
                    CLOUD_ENCRYPTION_VERSION
                } else null
                CloudModule(m.getString("id"), m.getString("name"), m.getString("kind"),
                    m.getString("sha256"), m.getLong("sizeBytes"),
                    (0 until deps.length()).map { deps.getString(it) }, abis, encryption).also {
                    require(MODULE_ID.matches(it.id) && it.name.isNotBlank() && it.name.length <= 100 && it.name.none { c -> c.code < 32 || c.code == 127 })
                    require(SHA256.matches(it.hash) && it.bytes in 1..MAX_OBJECT_BYTES)
                    when (it.kind) {
                        CLOUD_DEX_KIND -> require(it.abis.isEmpty())
                        CLOUD_NATIVE_KIND -> require(it.abis.isNotEmpty() && it.abis.toSet().size == it.abis.size &&
                            it.abis.all(CLOUD_NATIVE_ABIS::contains) && it.abis == it.abis.sorted())
                        else -> throw IllegalArgumentException("Tipo de módulo Nuvem desconhecido.")
                    }
                    require(it.dependencies.toSet().size == it.dependencies.size)
                }
            }
            val byId = modules.associateBy(CloudModule::id)
            require(byId.size == modules.size && byId["ui-shell"]?.kind == CLOUD_DEX_KIND)
            require(modules.groupBy { it.hash }.all { (_, m) ->
                m.map { it.bytes }.distinct().size == 1 && m.map { it.kind }.distinct().size == 1 &&
                    m.map { it.abis.toSet() }.distinct().size == 1 && m.map { it.encryptionVersion }.distinct().size == 1 &&
                    (m.size == 1 || m.all { it.kind == CLOUD_DEX_KIND })
            })
            require(modules.all { it.encrypted() } || modules.none { it.encrypted() })
            require(catalog == null || modules.none { it.hash == catalog.hash })
            require(presentation == null || (presentation.hash != catalog?.hash &&
                modules.none { it.hash == presentation.hash || it.id == "ui-presentation" }))
            require(modules.distinctBy { it.hash }.sumOf { it.bytes } <= MAX_TOTAL_BYTES)
            val visited = mutableSetOf<String>()
            val visiting = mutableSetOf<String>()
            fun walk(id: String) {
                if (id in visited) return
                require(visiting.add(id)) { "Dependência circular no manifesto." }
                val module = requireNotNull(byId[id]) { "Dependência ausente no manifesto." }
                module.dependencies.forEach(::walk)
                visiting.remove(id)
                visited.add(id)
            }
            walk("ui-shell")
            require(visited.size == modules.size) { "Módulo sem vínculo com a interface." }
            return CloudManifest(revision, generation, base, modules, token, catalog, downloadProofVersion, livePresentationVersion, presentation).also {
                require(downloadProofVersion == null || it.hasSecurityStage())
                require(livePresentationVersion == null || (downloadProofVersion == DOWNLOAD_PROOF_VERSION && it.hasSecurityStage()))
            }
        }
    }
}

internal fun verifyCloudSignature(payload: ByteArray, signed: ByteArray): Boolean = runCatching {
    val pem = BuildConfig.LICENSE_SIGNING_PUBLIC_KEY.replace("\\n", "\n")
        .replace("-----BEGIN PUBLIC KEY-----", "").replace("-----END PUBLIC KEY-----", "")
        .replace(Regex("\\s"), "")
    val key = Base64.decode(pem, Base64.DEFAULT)
    val x509 = if (key.size == 32) byteArrayOf(0x30,0x2a,0x30,0x05,0x06,0x03,0x2b,0x65,0x70,0x03,0x21,0x00) + key else key
    require(x509.size == 44)
    val provider = BouncyCastleProvider()
    val pub = KeyFactory.getInstance("Ed25519", provider).generatePublic(X509EncodedKeySpec(x509))
    Signature.getInstance("Ed25519", provider).run {
        initVerify(pub); update(payload); verify(signed)
    }
}.getOrDefault(false)

