package com.example.basepatch

import android.content.Context
import android.os.Build
import android.util.AtomicFile
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import com.example.cloud.CloudIntegrityError
import com.example.cloud.CloudStorageUnavailable
import com.example.cloud.REVISION_ID
import com.example.cloud.SHA256
import com.example.cloud.writeCloudStorage
import com.example.data.logs.AppLogStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files

/** Paths are never supplied by the manifest. Only the registered, compatible,
 * authenticated entries of a complete revision can reach a consumer. */
internal data class BasePatchSnapshot(val manifest: BasePatchManifest)

internal class BasePatchStore(
    rootDirectory: File,
    private val installation: BasePatchInstallation,
    private val decode: (String, BasePatchInstallation) -> BasePatchManifest =
        { token, base -> BasePatchManifest.verify(token, base) }
) {
    private val root = rootDirectory.absoluteFile.also { require(it.canonicalFile == it) }
    private val objects = File(root, "objects").apply { mkdirs(); require(canonicalFile == absoluteFile) }
    private val manifests = File(root, "manifests").apply { mkdirs(); require(canonicalFile == absoluteFile) }
    private val pointer = AtomicFile(File(root, "state.json"))

    private data class State(
        val active: String? = null, val previous: String? = null, val pending: String? = null,
        val inFlight: String? = null, val highGeneration: Long = 0L, val highRevision: String? = null,
        val rejected: Set<String> = emptySet(), val attempts: Map<String, Int> = emptyMap(),
        val heldRevision: String? = null
    )

    private fun read(): State = runCatching {
        val bytes = pointer.readFully()
        require(bytes.size <= 256_000)
        val j = JSONObject(String(bytes, Charsets.UTF_8))
        fun id(name: String) = j.optString(name).takeIf(REVISION_ID::matches)
        val bad = j.optJSONArray("rejected") ?: JSONArray()
        val attempts = j.optJSONObject("attempts") ?: JSONObject()
        State(id("active"), id("previous"), id("pending"), id("inFlight"),
            j.optLong("highGeneration").coerceAtLeast(0L), id("highRevision"),
            (0 until bad.length()).map { bad.getString(it) }.filter(SHA256::matches).toSet(),
            attempts.keys().asSequence().filter(SHA256::matches)
                .associateWith { attempts.optInt(it).coerceIn(0, 2) }, id("heldRevision"))
    }.onFailure {
        if (pointer.baseFile.exists() || it !is java.io.FileNotFoundException)
            AppLogStore.warn("basepatch", "Estado local da correção não pôde ser lido: ${it.javaClass.simpleName}")
    }.getOrDefault(State())

    private fun atomic(file: AtomicFile, bytes: ByteArray) = writeCloudStorage {
        if (!safePath(file.baseFile) || !safePath(File(file.baseFile.path + ".new")) ||
            !safePath(File(file.baseFile.path + ".bak"))) throw CloudStorageUnavailable()
        val out = file.startWrite()
        try { out.write(bytes); file.finishWrite(out) }
        catch (failure: Throwable) { file.failWrite(out); throw failure }
    }

    private fun write(s: State) {
        val j = JSONObject().put("active", s.active.orEmpty()).put("previous", s.previous.orEmpty())
            .put("pending", s.pending.orEmpty()).put("inFlight", s.inFlight.orEmpty())
            .put("highGeneration", s.highGeneration).put("highRevision", s.highRevision.orEmpty())
            .put("rejected", JSONArray(s.rejected.toList())).put("attempts", JSONObject(s.attempts))
            .put("heldRevision", s.heldRevision.orEmpty())
        atomic(pointer, j.toString().toByteArray(Charsets.UTF_8))
    }

    private fun manifest(id: String?): BasePatchManifest? = id?.let {
        runCatching {
            decode(String(AtomicFile(File(manifests, it)).readFully(), Charsets.UTF_8), installation)
                .takeIf { m -> m.revisionId == id }
        }.onFailure {
            AppLogStore.warn("basepatch", "Revisão local da correção recusada: ${it.javaClass.simpleName}")
        }.getOrNull()
    }

    private fun authenticate(manifest: BasePatchManifest) {
        require(decode(manifest.token, installation) == manifest)
    }

    private fun eligible(s: State, m: BasePatchManifest): Boolean =
        (m.generation > s.highGeneration ||
            (m.generation == s.highGeneration && m.revisionId == s.highRevision)) &&
            m.revisionId != s.heldRevision && m.applicable.none { it.changed && it.sha256 in s.rejected }

    @Synchronized fun canStage(manifest: BasePatchManifest): Boolean =
        eligible(read(), manifest)

    fun objectFile(entry: BasePatchEntry): File {
        require(SHA256.matches(entry.sha256))
        val suffix = when (entry.id) {
            BasePatchSlots.KEY_UI -> ".so"
            BasePatchSlots.HEADING, BasePatchSlots.BODY -> ".ttf"
            BasePatchSlots.STARTUP_PRESENTATION, BasePatchSlots.INTEGRITY_SIGNALS -> ".json"
            else -> error("Componente local não registrado.")
        }
        return File(objects, entry.sha256 + suffix)
    }
    fun partialFile(entry: BasePatchEntry): File {
        require(entry.changed && SHA256.matches(entry.sha256))
        return File(objects, "${entry.sha256}.part")
    }

    private fun digestMatches(file: File, entry: BasePatchEntry): Boolean =
        file.isFile && file.length() == entry.sizeBytes &&
            file.inputStream().buffered().use { BasePatchInstallation.digest(it, entry.sizeBytes) } ==
            BasePatchDigest(entry.sha256, entry.sizeBytes)

    private fun fileMatches(file: File, entry: BasePatchEntry): Boolean =
        digestMatches(file, entry) && BasePatchArtifactFormat.matches(file, entry)

    /** Check file ownership/layout as well as digest; no generic path escapes the object directory. */
    fun valid(entry: BasePatchEntry): Boolean {
        if (!entry.changed) return installation.originals[entry.id] ==
            BasePatchDigest(entry.sha256, entry.sizeBytes)
        val file = objectFile(entry)
        return runCatching {
            file.canonicalFile == file.absoluteFile && file.canonicalFile.parentFile == objects.canonicalFile &&
                !file.canWrite() && fileMatches(file, entry)
        }.getOrDefault(false)
    }

    @Synchronized fun commitObject(entry: BasePatchEntry): Unit = writeCloudStorage {
        require(entry.changed && entry.id in BasePatchSlots.ids)
        val part = partialFile(entry)
        if (!safePath(part) || !digestMatches(part, entry)) throw CloudIntegrityError()
        if (!BasePatchArtifactFormat.matches(part, entry)) throw BasePatchIncompatibleArtifact(entry.sha256)
        if (valid(entry)) { part.delete(); return@writeCloudStorage }
        val target = objectFile(entry)
        val temporary = File.createTempFile("${entry.sha256}-", ".new", objects)
        try {
            // Android 14+ executable files must be immutable before they can be
            // selected. Use a writable descriptor on a read-only path.
            FileOutputStream(temporary).use { output ->
                if (!temporary.setReadOnly()) throw CloudStorageUnavailable()
                part.inputStream().use { it.copyTo(output) }
                output.fd.sync()
            }
            if (!fileMatches(temporary, entry)) throw CloudIntegrityError()
            if (!safePath(target) || !temporary.renameTo(target) || !valid(entry)) throw CloudStorageUnavailable()
            part.delete()
        } finally { temporary.delete() }
    }

    private fun complete(m: BasePatchManifest?, s: State): BasePatchManifest? =
        m?.takeIf { manifest -> manifest.applicable.all { valid(it) &&
            (!it.changed || it.sha256 !in s.rejected) } }

    @Synchronized fun advertisedRevision(): String? {
        val s = read()
        val pending = complete(manifest(s.pending), s)?.takeIf { eligible(s,it) }
        return pending?.revisionId ?: complete(manifest(s.active),s)?.revisionId
    }

    @Synchronized fun beginTransfer(m: BasePatchManifest) {
        authenticate(m)
        val s = read()
        require(eligible(s,m))
        atomic(AtomicFile(File(manifests,m.revisionId)), m.token.toByteArray(Charsets.UTF_8))
        // This is the signed head just observed from the server. Remember its
        // generation even if downloading fails; retain the previous usable
        // revision and allow this same head to resume.
        write(s.copy(inFlight = m.revisionId, highGeneration = m.generation, highRevision = m.revisionId))
    }

    /** Caller has just confirmed this exact revision is the official head.
     * Saving pending does not change which native code the live process uses. */
    @Synchronized fun stageVerified(m: BasePatchManifest) {
        authenticate(m)
        val s = read()
        require(eligible(s,m) && complete(m,s) != null)
        atomic(AtomicFile(File(manifests,m.revisionId)), m.token.toByteArray(Charsets.UTF_8))
        write(s.copy(
            pending = m.revisionId.takeUnless { it == s.active },
            inFlight = s.inFlight.takeUnless { it == m.revisionId },
            highGeneration = m.generation, highRevision = m.revisionId
        ))
    }

    private fun rollback(s: State, bad: Set<String> = emptySet()): State {
        val rejected = s.rejected + bad
        val withoutBad = s.copy(rejected = rejected, attempts = emptyMap())
        val previous = complete(manifest(s.previous),withoutBad)
        return withoutBad.copy(active = previous?.revisionId, previous = null,
            pending = s.pending.takeUnless { it == s.active })
    }

    /** Called once before any consumer load. Only a previous full, signed,
     * head-confirmed stage is eligible to be promoted from disk. Offline can
     * retain that generation; the network never repins a live process. */
    @Synchronized fun selectForProcess(): BasePatchSnapshot? {
        var s = read()
        val repeatedFailure = s.attempts.filterValues { it >= 2 }.keys
        if (repeatedFailure.isNotEmpty()) {
            AppLogStore.warn("basepatch", "Recuperando a correção após duas aberturas interrompidas")
            // A process death is inconclusive (the user or Android may have
            // closed the app). Hold this revision to avoid an endless retry;
            // unlike a confirmed loader failure it does not reject the digest
            // for all future signed revisions.
            val interrupted = s.active
            s = rollback(s).copy(heldRevision = interrupted)
        }
        if (s.active != null && complete(manifest(s.active),s) == null) {
            // A missing/corrupt object can be downloaded again; don't quarantine
            // a hash merely because storage is temporarily unavailable.
            s = rollback(s)
        }
        val candidate = complete(manifest(s.pending),s)?.takeIf { eligible(s,it) }
        if (candidate != null && candidate.revisionId != s.active) {
            s = s.copy(active = candidate.revisionId, previous = s.active,
                pending = null, attempts = emptyMap())
        }
        val actual = complete(manifest(s.active),s)
        // A live process must not try an unrecorded candidate if writing the
        // recovery state is impossible. Baseline is always installed.
        write(s)
        return actual?.let(::BasePatchSnapshot)
    }

    /** Recheck the chosen file at its first consumer and durably record an
     * attempt before returning it. A crash before successful probe can then
     * recover without an endless native startup loop. */
    @Synchronized fun openForAttempt(snapshot: BasePatchSnapshot, entry: BasePatchEntry): File? {
        if (!entry.changed) return null
        val s = read()
        val signed = manifest(s.active) ?: return null
        if (s.active != snapshot.manifest.revisionId || signed != snapshot.manifest ||
            entry !in signed.applicable || entry.sha256 in s.rejected || !valid(entry)) return null
        val attempts = s.attempts.toMutableMap()
        val previous = attempts[entry.sha256] ?: 0
        if (previous >= 2) return null
        attempts[entry.sha256] = previous + 1
        write(s.copy(attempts = attempts))
        return objectFile(entry)
    }

    @Synchronized fun loaded(snapshot: BasePatchSnapshot, entry: BasePatchEntry) {
        val s = read()
        if (s.active == snapshot.manifest.revisionId && entry in snapshot.manifest.applicable &&
            entry.sha256 in s.attempts)
            write(s.copy(attempts = s.attempts - entry.sha256))
    }

    @Synchronized fun rejected(snapshot: BasePatchSnapshot, entry: BasePatchEntry) {
        val s = read()
        if (s.active == snapshot.manifest.revisionId && entry in snapshot.manifest.applicable && entry.changed)
            write(rollback(s,setOf(entry.sha256)))
    }

    @Synchronized fun rejectCandidate(m: BasePatchManifest, hash: String) {
        authenticate(m)
        require(m.applicable.any { it.changed && it.sha256 == hash })
        val s = read()
        write(s.copy(rejected = s.rejected + hash,
            pending = s.pending.takeUnless { it == m.revisionId },
            inFlight = s.inFlight.takeUnless { it == m.revisionId }))
        val invalid = File(objects,"$hash.part")
        if (safePath(invalid)) invalid.delete()
    }

    @Synchronized fun collectGarbage(pinned: String?) {
        val s = read()
        val keep = listOfNotNull(s.active,s.previous,s.pending,s.inFlight,pinned).toSet()
        if (keep.isEmpty()) return
        val referenced = keep.map { manifest(it) ?: return }
        val hashes = referenced.flatMap { it.applicable.filter(BasePatchEntry::changed).map(BasePatchEntry::sha256) }.toSet()
        objects.listFiles()?.forEach { file ->
            val hash = file.name.substringBefore('.')
            if ((SHA256.matches(hash) && file.name.substringAfterLast('.') in setOf("so","ttf","json","part") && hash !in hashes) ||
                file.name.matches(Regex("[a-f0-9]{64}-[0-9]+[.]new"))) file.delete()
        }
        manifests.listFiles()?.forEach { file ->
            if (REVISION_ID.matches(file.name) && file.name !in keep) AtomicFile(file).delete()
        }
    }

    companion object {
        /** No-follow checks also catch dangling links, which File.exists() misses. */
        fun safePath(file: File): Boolean = runCatching {
            if (file.canonicalFile != file.absoluteFile) return@runCatching false
            if (Build.VERSION.SDK_INT >= 26 && Files.isSymbolicLink(file.toPath())) return@runCatching false
            try {
                !OsConstants.S_ISLNK(Os.lstat(file.path).st_mode)
            } catch (failure: ErrnoException) {
                failure.errno == OsConstants.ENOENT
            }
        }.getOrDefault(false)

        private fun root(context: Context): File {
            val parent = context.applicationContext.noBackupFilesDir.canonicalFile
            return File(parent, "base-patches").also {
                require(it.canonicalFile == it.absoluteFile && it.parentFile == parent)
            }
        }
        /** Clean installs don't hash the full APK or fonts merely to display
         * the embedded KEY. Any cached state is reverified before selection. */
        fun hasCachedState(context: Context): Boolean = root(context).listFiles()?.any { base ->
            base.isDirectory && SHA256.matches(base.name) &&
                base.listFiles()?.any { abi ->
                    abi.name in BasePatchSlots.nativeAbis &&
                        listOf("state.json","state.json.bak").any { File(abi,it).isFile }
                } == true
        } == true

        fun forInstallation(context: Context, installation: BasePatchInstallation) =
            BasePatchStore(File(root(context), "${installation.apkSha256}/${installation.abi}"), installation)
    }
}
