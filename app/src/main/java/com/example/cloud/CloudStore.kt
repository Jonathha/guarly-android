package com.example.cloud

import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/** The host sees only a complete immutable revision, never partial bytes or an
 * individual changed file. Paths derive exclusively from authenticated SHA. */
data class CloudActiveRevision(val revisionId: String, val modules: Map<String, File>,
                               val nativeModules: Map<String, List<String>> = emptyMap(),
                               internal val manifestToken: String? = null) {
    override fun toString() = "CloudActiveRevision(revisionId=$revisionId, modules=${modules.keys})"
}

internal class CloudStore(private val root: File, private val base: CloudBase,
                          private val decoder: (String, CloudBase) -> CloudManifest = { t, b -> CloudManifest.verify(t, b) },
                          private val requireNativeFeatures: Boolean = false,
                          private val requireTouchFreeFeatures: Boolean = false,
                          private val requireSecurityStage: Boolean = false,
                          private val requireDownloadProof: Boolean = false,
                          private val requireLivePresentation: Boolean = false,
                          private val requireEncryption: Boolean = false,
                          private val runtimeRoot: File = File(root, "runtime")) {
    // Only this private host owns these process-runtime paths. Old plaintext
    // materializations are never a cache hit across process startup.
    init {
        if (requireEncryption) writeCloudStorage {
            check(deleteRuntimeTree(runtimeRoot)) { "Runtime cloud indisponível" }
            check(runtimeRoot.mkdirs() || runtimeRoot.isDirectory) { "Runtime cloud indisponível" }
        }
    }
    private var cacheKey: ByteArray? = null
    private var currentAuthorization: (() -> Boolean)? = null
    private var productConfirmed = false
    private var retainedProductAccess: ((CloudModule) -> Boolean)? = null
    // Digest of the exact checked encrypted local file, in RAM only. Valid
    // runtime copies still undergo plaintext SHA checks; ciphertext is also
    // checked on each reuse, so a changed cache does not silently pass.
    private val cipherDigests = mutableMapOf<String, String>()

    @Synchronized fun authorize(key: CloudCacheKey?, validSession: () -> Boolean, retainProduct: Boolean = false,
                                retainOnly: ((CloudModule) -> Boolean)? = null): Boolean {
        val newKey = key?.copyBytes()
        val sameKey = newKey != null && cacheKey?.contentEquals(newKey) == true
        productConfirmed = retainProduct && productConfirmed && sameKey
        if (!productConfirmed) retainedProductAccess = null
        else if (retainOnly != null) {
            val previous = retainedProductAccess
            // The prior bound cannot be widened by repeated renewal.
            retainedProductAccess = if (previous == null) retainOnly else { module -> previous(module) && retainOnly(module) }
        }
        if (!sameKey) cipherDigests.clear()
        cacheKey?.fill(0)
        cacheKey = newKey
        currentAuthorization = validSession
        return productConfirmed
    }

    @Synchronized fun clearAuthorization() {
        cacheKey?.fill(0)
        cacheKey = null
        currentAuthorization = null
        productConfirmed = false
        retainedProductAccess = null
        cipherDigests.clear()
    }

    @Synchronized fun confirmProduct(validSession: () -> Boolean) {
        if (!requireEncryption) return
        if (!validSession() || !authorized()) throw CloudStaleSession()
        productConfirmed = true
        retainedProductAccess = null
    }

    private fun authorized() = cacheKey != null && currentAuthorization?.invoke() == true
    private fun permitted(module: CloudModule) = authorized() && (module.id == "security-engine" ||
        (productConfirmed && retainedProductAccess?.invoke(module) != false))
    private fun encryptedFile(hash: String): File {
        require(SHA256.matches(hash))
        return ownedFile(objects, "$hash.cache1")
    }
    private fun protectedKind(kind: String) = kind == CLOUD_DEX_KIND || kind == CLOUD_NATIVE_KIND

    private fun ownedDir(directory: File): File {
        require(directory.canonicalFile == directory.absoluteFile)
        require(directory.isDirectory || directory.mkdirs())
        require(directory.canonicalFile == directory.absoluteFile)
        return directory
    }
    private fun ownedFile(directory: File, name: String): File {
        if (directory.canonicalFile != directory.absoluteFile) throw CloudStorageUnavailable()
        return File(directory, name).also {
            if (it.canonicalFile != it.absoluteFile || it.parentFile != directory) throw CloudStorageUnavailable()
        }
    }
    private fun ownedAtomic(directory: File, name: String): AtomicFile {
        // Android AtomicFile may read/write its sibling .new/.bak markers.
        ownedFile(directory, "$name.new"); ownedFile(directory, "$name.bak")
        return AtomicFile(ownedFile(directory,name))
    }
    private val ownedRoot = ownedDir(root)
    private val objects = ownedDir(File(ownedRoot, "objects"))
    private val manifests = ownedDir(File(ownedRoot, "manifests"))
    private fun pointer() = ownedAtomic(ownedRoot,"state.json")
    // Coordinator is a singleton per process. Both readers and writers share its one store.
    private data class State(val active: String? = null, val pending: String? = null,
                             val previous: String? = null, val trial: Boolean = false,
                             val attempts: Int = 0, val rejected: String? = null,
                             val highGeneration: Long = 0, val held: String? = null, val inFlight: String? = null)
    private fun read(): State = runCatching {
        val j = JSONObject(String(pointer().readFully(), Charsets.UTF_8))
        fun id(key: String) = j.optString(key).takeIf(REVISION_ID::matches)
        State(id("active"), id("pending"), id("previous"), j.optBoolean("trial"),
            j.optInt("attempts"), id("rejected"), j.optLong("highGeneration"), id("held"), id("inFlight"))
    }.onFailure {
        // An absent state file is normal on a clean installation.
        if (File(ownedRoot,"state.json").exists() || it !is java.io.FileNotFoundException)
            com.example.data.logs.AppLogStore.warn("storage", "Não foi possível ler o estado local da atualização: ${it.javaClass.simpleName}")
    }.getOrDefault(State())

    private fun write(state: State) {
        val j = JSONObject().put("active", state.active ?: "").put("pending", state.pending ?: "")
            .put("previous", state.previous ?: "").put("trial", state.trial).put("attempts", state.attempts)
            .put("rejected", state.rejected ?: "").put("highGeneration", state.highGeneration).put("held", state.held ?: "").put("inFlight", state.inFlight ?: "")
        atomic(pointer(), j.toString().toByteArray(Charsets.UTF_8))
    }

    private fun atomic(file: AtomicFile, bytes: ByteArray) = writeCloudStorage {
        val output = file.startWrite()
        try { output.write(bytes); file.finishWrite(output) }
        catch (t: Throwable) { file.failWrite(output); throw t }
    }

    fun objectFile(hash: String, kind: String = CLOUD_DEX_KIND): File {
        require(SHA256.matches(hash))
        val extension = when (kind) {
            CLOUD_DEX_KIND -> "jar"
            CLOUD_NATIVE_KIND -> "zip"
            CLOUD_CATALOG_KIND, CLOUD_PRESENTATION_KIND -> "json"
            else -> throw IllegalArgumentException("Tipo de módulo Nuvem desconhecido.")
        }
        return ownedFile(if (requireEncryption && protectedKind(kind)) runtimeRoot else objects, "$hash.$extension")
    }
    fun partial(hash: String): File {
        require(SHA256.matches(hash)); return ownedFile(objects, "$hash.part")
    }
    fun partialLength(hash: String): Long = partial(hash).takeIf(File::isFile)?.length() ?: 0L

    fun partialLength(module: CloudModule): Long = module.plainProgress(partialLength(module.hash))

    // A readiness hint affects only the loading screen: no file is executed
    // until full authenticated materialization and the Stage8 gate succeed.
    private fun present(module: CloudModule): Boolean =
        if (!module.encrypted()) valid(module)
        else encryptedFile(module.hash).let { it.isFile && !it.canWrite() && it.length() == CloudCipher.cacheSize(module.bytes) }

    /** Only a runtime artifact already verified in this process can be
     * classified as a measured change. Download/cache corruption is separately
     * repairable and is not treated as a security incident. */
    @Synchronized internal fun confirmedRuntimeMismatch(module: CloudModule): String? = runCatching {
        if (!module.encrypted() || !protectedKind(module.kind) || cipherDigests[module.hash] == null || !permitted(module)) return null
        val runtime=objectFile(module.hash,module.kind)
        if(!runtime.isFile)return null
        val size=runtime.length();val modified=runtime.lastModified()
        val first=sha256(runtime)
        if(first==module.hash)return null
        val second=sha256(runtime)
        first.takeIf{it==second && runtime.isFile && runtime.length()==size && runtime.lastModified()==modified}
    }.getOrNull()

    @Synchronized fun valid(module: CloudModule): Boolean {
        if (requireEncryption && protectedKind(module.kind) && !module.encrypted()) return false
        if (module.encrypted()) {
            if (!requireEncryption || !permitted(module) || !present(module)) return false
            return runCatching {
                val cached = encryptedFile(module.hash)
                val runtime = objectFile(module.hash, module.kind)
                val known = cipherDigests[module.hash]
                // If runtime bytes changed after materialization, do not
                // silently repair the executable while a loader may use it.
                if (runtime.exists() && (!runtime.isFile || runtime.length() != module.bytes ||
                        runtime.canWrite() || sha256(runtime) != module.hash)) return false
                if (known != null && known != sha256(cached)) return false
                if (!runtime.exists() || known == null) {
                    cipherDigests[module.hash] = materialize(module, cached, runtime)
                }
                permitted(module)
            }.getOrDefault(false)
        }
        val file = objectFile(module.hash, module.kind)
        if (!file.isFile || file.length() != module.bytes || file.canWrite()) return false
        return runCatching { sha256(file) == module.hash }.getOrDefault(false)
    }

    private fun materialize(module: CloudModule, cached: File, runtime: File): String = writeCloudStorage {
        if (!permitted(module)) throw CloudStaleSession()
        val key = requireNotNull(cacheKey).copyOf()
        val digest = MessageDigest.getInstance("SHA-256")
        // An intact pre-existing mapped runtime file is never rewritten. On
        // a new cache-key authorization, verify its cache bytes to a sink.
        val temp = if (runtime.exists()) null else File.createTempFile("${module.hash}-", ".new", runtimeRoot)
        try {
            val target = if (temp != null) FileOutputStream(temp) else null
            val output: java.io.OutputStream = target ?: object: java.io.OutputStream() {
                override fun write(b: Int) {}
                override fun write(b: ByteArray, off: Int, len: Int) {}
            }
            output.use {
                if (temp != null && !temp.setReadOnly()) throw CloudStorageUnavailable()
                java.security.DigestInputStream(cached.inputStream(), digest).use { input ->
                    CloudCipher.cacheToRuntime(input, output, module.bytes, module.hash, key) { permitted(module) }
                }
                target?.fd?.sync()
            }
            if (!permitted(module)) throw CloudStaleSession()
            if (temp != null && (temp.length() != module.bytes || !temp.renameTo(runtime))) throw CloudStorageUnavailable()
            digest.digest().joinToString("") { "%02x".format(it) }
        } finally { key.fill(0); temp?.delete() }
    }

    // The partial is wire ciphertext; no plaintext download .part exists.
    // The committed cache has an independent per-device encrypted framing.
    @Synchronized fun commitEncryptedObject(module: CloudModule, moduleKey: ByteArray,
                                           validSession: () -> Boolean): Unit = writeCloudStorage {
        require(requireEncryption && module.encrypted())
        if (!permitted(module) || !validSession()) throw CloudStaleSession()
        val part = partial(module.hash)
        require(part.isFile && part.length() == module.transferSize())
        if (valid(module)) { part.delete(); return@writeCloudStorage }
        val dst = encryptedFile(module.hash)
        val key = requireNotNull(cacheKey).copyOf()
        val temp = File.createTempFile("${module.hash}-", ".new", objects)
        try {
            FileOutputStream(temp).use { output ->
                if (!temp.setReadOnly()) throw CloudStorageUnavailable()
                part.inputStream().use { input ->
                    CloudCipher.transportToCache(input, output, module.bytes, module.hash, moduleKey, key) {
                        permitted(module) && validSession()
                    }
                }
                output.fd.sync()
            }
            if (!permitted(module) || !validSession()) throw CloudStaleSession()
            if (temp.length() != CloudCipher.cacheSize(module.bytes) || !temp.renameTo(dst)) throw CloudStorageUnavailable()
            cipherDigests.remove(module.hash)
            // Do not overwrite a changed runtime copy: mapped resources or
            // JNI may still reference it. Recovery can reopen a fresh process.
            if (!valid(module)) throw CloudIntegrityError()
            part.delete()
        } finally { key.fill(0); temp.delete() }
    }

    // Verify all bytes before committing; Android target 34+ requires DCL files
    // read-only. Copy to a unique temp file whose open descriptor is writable
    // but path is read-only before writing executable content. No code is run here.
    @Synchronized fun commitObject(module: CloudModule): Unit = writeCloudStorage {
        require(!module.encrypted() && !(requireEncryption && protectedKind(module.kind)))
        val part = partial(module.hash)
        require(part.isFile && part.length() == module.bytes && sha256(part) == module.hash) {
            "Integridade do arquivo da atualização inválida."
        }
        if (valid(module)) { part.delete(); return@writeCloudStorage }
        val dst = objectFile(module.hash, module.kind)
        val temp = File.createTempFile("${module.hash}-", ".new", objects)
        try {
            FileOutputStream(temp).use { output ->
                if (!temp.setReadOnly()) throw CloudStorageUnavailable()
                part.inputStream().use { it.copyTo(output) }
                output.fd.sync()
            }
            check(sha256(temp) == module.hash && temp.length() == module.bytes)
            if (!temp.renameTo(dst)) throw CloudStorageUnavailable()
            part.delete()
        } finally { temp.delete() }
    }

    private fun required(m: CloudManifest) = (!requireNativeFeatures || m.hasNativeFeatures()) &&
        (!requireTouchFreeFeatures || m.hasRetiredTouchFreeFeatures()) &&
        (!requireSecurityStage || m.hasSecurityStage()) &&
        (!requireDownloadProof || m.downloadProofVersion == DOWNLOAD_PROOF_VERSION) &&
        (!requireLivePresentation || m.hasLivePresentation()) &&
        (!requireEncryption || m.hasEncryptedModules())

    private fun manifest(id: String?): CloudManifest? = id?.let {
        runCatching { decoder(String(ownedAtomic(manifests,it).readFully(), Charsets.UTF_8), base)
            .takeIf { m -> m.revision == id && required(m) } }.onFailure {
                com.example.data.logs.AppLogStore.warn("storage", "Revisão local da atualização não pôde ser lida: ${it.javaClass.simpleName}")
            }.getOrNull()
    }

    private fun complete(manifest: CloudManifest?) = manifest?.takeIf { m ->
        if (!required(m) || !m.retainedObjects().all(::valid)) false
        else runCatching {
            m.uiPresentation?.let { presentation ->
                CloudPresentationParser.parseFile(objectFile(presentation.hash,CLOUD_PRESENTATION_KIND),presentation)
            }
            val native = m.modules.filter { it.kind == CLOUD_NATIVE_KIND }.map { module ->
                CloudNativeBundle.Archive(module.id, objectFile(module.hash,module.kind),
                    module.hash,module.bytes,module.abis)
            }
            CloudNativeBundle.validate(native)
            true
        }.onFailure { com.example.data.logs.AppLogStore.warn("cloud", "Geração Nuvem nativa inválida") }.getOrDefault(false)
    }
    private fun asActive(manifest: CloudManifest) = CloudActiveRevision(manifest.revision,
        manifest.modules.associate { it.id to objectFile(it.hash, it.kind) },
        manifest.modules.filter { it.kind == CLOUD_NATIVE_KIND }.associate { it.id to it.abis }, manifest.token)

    @Synchronized fun authorizedManifest(id: String): CloudManifest? =
        if (REVISION_ID.matches(id)) manifest(id) else null

    @Synchronized fun active(): CloudActiveRevision? = complete(manifest(read().active))?.let(::asActive)
    @Synchronized fun activeId(): String {
        val s = read()
        // A trial that never reached a healthy marker cannot suppress the
        // authorized manifest on the recovery screen.
        if (s.trial && s.attempts >= 2 && complete(manifest(s.previous)) == null) return ""
        return active()?.revisionId.orEmpty()
    }

    /** Tell the Worker which complete signed generation we actually have,
     * including a verified download waiting for the next process. A held or
     * trial candidate is not advertised as a normal pending generation. */
    @Synchronized fun advertisedId(pinnedRevision: String? = null): String {
        val s = read()
        if (requireEncryption && !authorized()) {
            // Before KEY, advertise only a signed structurally complete cache
            // hint; never decrypt or regard it as verified execution. The
            // server supplies a fresh manifest/grant and cache key, and
            // post-KEY repair re-advertises without a damaged revision.
            val candidates = listOfNotNull(s.pending.takeIf { !s.trial && it != s.held && it != s.rejected },
                pinnedRevision, s.active.takeIf { !s.trial || s.attempts < 2 })
            return candidates.firstOrNull { id -> manifest(id)?.let { m -> m.retainedObjects().all(::present) } == true }.orEmpty()
        }
        eligiblePending(s)?.let { return it.revision }
        return pinnedRevision?.takeIf { complete(manifest(it)) != null } ?: activeId()
    }

    @Synchronized fun hasStagedRevision(id: String): Boolean {
        val s = read()
        return s.pending == id && eligiblePending(s)?.revision == id
    }

    @Synchronized fun isHeld(id: String): Boolean = read().held == id

    private fun offerAllowed(s: State, manifest: CloudManifest): Boolean {
        if (manifest.generation < s.highGeneration || manifest.revision == s.rejected) return false
        if (manifest.generation == s.highGeneration && s.highGeneration > 0L &&
            manifest.revision !in listOf(s.active, s.pending, s.previous)) return false
        return true
    }

    @Synchronized fun verifyOffer(manifest: CloudManifest): Boolean =
        required(manifest) && offerAllowed(read(), manifest)

    /** Reporting retained bytes is not authorization to execute the revision.
     * Only a complete signed offer, head confirmation and stage/select may do so. */
    @Synchronized fun transferProgress(manifest: CloudManifest): CloudTransferProgress {
        val modules = manifest.transferObjects().distinctBy { it.hash }
        val verified = modules.filter { module ->
            valid(module) && (module.kind != CLOUD_PRESENTATION_KIND || runCatching {
                CloudPresentationParser.parseFile(objectFile(module.hash,module.kind),requireNotNull(manifest.uiPresentation))
            }.isSuccess)
        }.map(CloudModule::hash).toSet()
        val partial = modules.filterNot { it.hash in verified }
            .associate { it.hash to partialLength(it) }
        return CloudTransferProgress(manifest, verified, partial)
    }

    @Synchronized fun retainedTransferProgress(): CloudTransferProgress? {
        val s = read()
        val manifest = manifest(s.inFlight)?.takeIf { offerAllowed(s, it) } ?: return null
        return transferProgress(manifest)
    }

    private fun eligiblePending(s: State, allowHeld: Boolean = false): CloudManifest? {
        val pending = s.pending
        if (s.trial || pending == null || pending == s.active || pending == s.rejected ||
            (pending == s.held && !allowHeld)) return null
        return complete(manifest(pending))?.takeIf { offerAllowed(s, it) }
    }

    @Synchronized fun isStaged(manifest: CloudManifest): Boolean =
        read().pending == manifest.revision && complete(this.manifest(manifest.revision)) != null

    @Synchronized fun beginTransfer(manifest: CloudManifest) {
        require(verifyOffer(manifest))
        val s = read()
        atomic(ownedAtomic(manifests,manifest.revision), manifest.token.toByteArray(Charsets.UTF_8))
        write(s.copy(inFlight = manifest.revision))
    }

    // This process alone can propose a restart, and only after staging
    // the very first complete generation. Cached selections never request it.
    @Volatile private var firstStaged: String? = null
    fun stagedFirst(id: String) = firstStaged == id

    private fun firstRestartEligible(s: State, id: String): Boolean =
        s.active == id && s.trial && s.attempts == 1 && s.previous == null &&
            s.pending == null && s.inFlight == null

    /** Read-only UI hint; the explicit action still claims and rechecks the restart. */
    @Synchronized fun canOfferFirstRestart(id: String): Boolean =
        id == firstStaged && firstRestartEligible(read(), id)

    @Synchronized fun reserveFirstRestart(id: String, claim: () -> Boolean): Boolean {
        if (id != firstStaged) return false
        firstStaged = null
        val s = read()
        if (!firstRestartEligible(s, id) || !claim()) return false
        // This planned exit happens before load(), not a failed UI trial.
        write(s.copy(attempts = 0))
        return true
    }

    @Synchronized fun stage(manifest: CloudManifest) {
        require(verifyOffer(manifest) && complete(manifest) != null)
        val s = read()
        atomic(ownedAtomic(manifests,manifest.revision), manifest.token.toByteArray(Charsets.UTF_8))
        write(s.copy(pending = manifest.revision, highGeneration = maxOf(s.highGeneration, manifest.generation),
            inFlight = s.inFlight.takeUnless { it == manifest.revision }))
        firstStaged = manifest.revision.takeIf { s.highGeneration == 0L && s.active == null &&
            s.previous == null && s.pending == null && s.held == null && s.rejected == null }
    }

    /** Read-only presentation hint: is there a complete signed local revision
     * that select() could use for this authorized head? Do not promote a pointer,
     * spend a trial attempt, or treat cache completeness as authorization. */
    @Synchronized fun hasReadyStartupRevision(authorizedRevision: String?, allowHeld: Boolean = false): Boolean {
        if (requireEncryption) {
            if (!authorized()) return false
            val state = read()
            val candidates = if (state.trial && state.attempts >= 2)
                listOfNotNull(state.previous, state.active.takeIf { allowHeld })
            else listOfNotNull(state.pending.takeIf { it == authorizedRevision && (it != state.held || allowHeld) },
                state.active, state.previous)
            return candidates.any { id -> manifest(id)?.let { signed ->
                signed.retainedObjects().all(::present)
            } == true }
        }
        var s = read()
        if (s.trial && s.attempts >= 2) {
            val uncertain = s.active
            // Mirror the existing recovery selection in memory only.
            s = rollback(s, reject = false).copy(pending = s.pending ?: uncertain)
            if (s.active == null) s = s.copy(held = uncertain)
            if (!allowHeld || s.active != null) return complete(manifest(s.active)) != null
        }
        if (s.pending == authorizedRevision && eligiblePending(s, allowHeld) != null) return true
        if (complete(manifest(s.active)) != null) return true
        return s.active != null && complete(manifest(s.previous)) != null
    }

    /** Only call before any runtime loaded in this process (including initial
     * bootstrap). A pending revision must still be the latest signed offer. */
    @Synchronized fun select(authorizedRevision: String?, allowHeld: Boolean = false): CloudActiveRevision? {
        var s = read()
        if (s.trial && s.attempts >= 2) {
            // Incomplete startup may be an OS kill, not a crash. Fall back for
            // this launch but retain candidate for a later authorized retry.
            val uncertain = s.active
            s = rollback(s, reject = false).copy(pending = s.pending ?: uncertain)
            if (s.active == null) s = s.copy(held = uncertain)
            write(s)
            if (!allowHeld || s.active != null) return complete(manifest(s.active))?.let(::asActive)
        }
        val candidate = if (s.pending == authorizedRevision) eligiblePending(s, allowHeld) else null
        if (candidate != null) {
            s = s.copy(active = candidate.revision, pending = null, previous = s.active,
                trial = true, attempts = 0, held = null)
        }
        // Reuse the verified candidate inside this single locked selection;
        // the runtime still authenticates every executable before loading it.
        // There is no cross-request or cross-process hash cache.
        var actual = candidate ?: complete(manifest(s.active))
        if (actual == null && s.active != null) {
            // A deleted/corrupt local object is repairable, not a confirmed
            // incompatible executable. Recover LKG and allow this revision's
            // complete signed bytes to be fetched again.
            val damaged = s.active
            s = rollback(s, reject = false).copy(pending = s.pending ?: damaged)
            actual = complete(manifest(s.active))
        } else if (s.trial) {
            s = s.copy(attempts = s.attempts + 1)
        }
        write(s)
        return actual?.let(::asActive)
    }

    @Synchronized fun healthy(id: String) {
        val s = read()
        if (s.active == id && s.trial) write(s.copy(trial = false, attempts = 0))
    }

    /** Called after a fully verified stage or healthy marker. Never clear the
     * last good generation or partials referenced by a signed in-flight plan.
     * If any reference cannot be authenticated, skip this opportunistic cleanup. */
    @Synchronized fun collectGarbage(pinnedRevision: String?, presentationRevision: String? = null) {
        val s = read()
        val keep = listOfNotNull(s.active, s.previous, s.pending, s.inFlight, s.held, pinnedRevision, presentationRevision).toSet()
        if (keep.isEmpty()) return
        val referenced = keep.map { manifest(it) ?: return }
        val hashes = referenced.flatMap { it.retainedObjects().map(CloudModule::hash) }.toSet()
        if (listOf(objects,manifests).any { it.canonicalFile != it.absoluteFile } ||
            (requireEncryption && runtimeRoot.canonicalFile != runtimeRoot.absoluteFile)) return
        objects.listFiles()?.forEach { file ->
            val name = file.name
            val hash = name.substringBefore('.')
            if (SHA256.matches(hash) && (name.endsWith(".jar") || name.endsWith(".zip") || name.endsWith(".json") || name.endsWith(".part") || name.endsWith(".cache1")) && hash !in hashes)
                file.delete()
            else if (name.matches(Regex("[a-f0-9]{64}-[0-9]+[.]new"))) file.delete()
        }
        if (requireEncryption) runtimeRoot.listFiles()?.forEach { file ->
            val hash = file.name.substringBefore('.')
            if ((SHA256.matches(hash) && hash !in hashes) || file.name.endsWith(".new")) {
                file.delete()
                cipherDigests.remove(hash)
            }
        }
        manifests.listFiles()?.forEach { file ->
            if (REVISION_ID.matches(file.name) && file.name !in keep) runCatching { ownedAtomic(manifests,file.name).delete() }
        }
    }

    private fun rollback(s: State, reject: Boolean = true): State {
        val previous = complete(manifest(s.previous))
        return s.copy(active = previous?.revision, previous = null, trial = false, attempts = 0,
            pending = s.pending.takeUnless { it == s.active }, rejected = if (reject) s.active else s.rejected)
    }

    @Synchronized fun failed(id: String) {
        val s = read()
        if (s.active == id) {
            val intact = complete(manifest(id)) != null
            val hasLkg = complete(manifest(s.previous)) != null
            val recovered = rollback(s, reject = intact && hasLkg)
            write(when {
                intact && hasLkg -> recovered
                intact -> recovered.copy(held = id, pending = recovered.pending ?: id)
                else -> recovered.copy(pending = recovered.pending ?: id)
            })
        }
    }

    companion object {
        /** Delete only a caller's canonical, app-owned runtime tree. A
         * redirected/symlink child is refused, never traversed or followed.
         * Call this solely on fixed paths inside the app's private code cache. */
        fun deleteRuntimeTree(root: File): Boolean = runCatching {
            fun remove(node: File): Boolean {
                if (node.canonicalFile != node.absoluteFile) return false
                if (!node.exists()) return true
                if (node.isDirectory) {
                    val children = node.listFiles() ?: return false
                    // Never erase the parent through a redirected child path.
                    if (!children.all { child -> child.parentFile == node && remove(child) }) return false
                }
                return node.canonicalFile == node.absoluteFile && node.delete()
            }
            remove(root.absoluteFile)
        }.getOrDefault(false)

        /** Older OBs cannot be selected by this host (the manifest is bound to
         * the installed APK). Remove only obsolete app-owned plaintext module
         * caches; leave manifests, journals, preferences, and encrypted bytes. */
        fun pruneLegacyPlaintextCaches(cloudRoot: File, currentHash: String): Boolean {
            require(SHA256.matches(currentHash))
            if (!cloudRoot.exists()) return true
            if (!cloudRoot.isDirectory || cloudRoot.canonicalFile != cloudRoot.absoluteFile) return false
            var clean = true
            val roots = cloudRoot.listFiles() ?: return false
            for (old in roots) {
                if (!SHA256.matches(old.name) || old.name == currentHash) continue
                if (!old.isDirectory || old.canonicalFile != old.absoluteFile) { clean = false; continue }
                val objects = File(old,"objects")
                if (!objects.exists()) continue
                if (!objects.isDirectory || objects.canonicalFile != objects.absoluteFile) { clean = false; continue }
                val files = objects.listFiles()
                if (files == null) { clean = false; continue }
                for (file in files) {
                    if (!file.name.matches(Regex("[a-f0-9]{64}([.](jar|zip|part)|-[0-9]+[.]new)"))) continue
                    if (file.canonicalFile != file.absoluteFile || !file.isFile || !file.delete()) clean = false
                }
            }
            return clean
        }
        fun sha256(file: File): String {
            val hash = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(65536)
                while (true) { val n = input.read(buffer); if (n < 0) break; hash.update(buffer,0,n) }
            }
            return hash.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

