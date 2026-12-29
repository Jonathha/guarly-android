package com.example.ui.zayon

import android.content.Context
import android.content.SharedPreferences
import com.example.license.CreditsClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/** Account-local optimistic identity with a durable, field-level sync queue.
 * Only decoration and cosmetic touch completion are stored here. License,
 * balance and confirmed Game Space activity remain authoritative on the host/server.
 */
class GuarlyIdentityStore(context: Context) {
    private val app = context.applicationContext
    val revisions: StateFlow<Long> get() = localRevisions

    fun load(accountId: String?): GuarlyIdentityProgress = loadVersioned(accountId).second

    fun loadVersioned(accountId: String?): Pair<Long, GuarlyIdentityProgress> = synchronized(lock) {
        localRevisions.value to (currentPrefs(accountId)?.let { read(it, accountId!!) }?.progress
            ?: GuarlyIdentityProgress())
    }

    suspend fun saveIdentity(accountId: String?, baseline: GuarlyIdentityStyle, style: GuarlyIdentityStyle): Pair<Long, GuarlyIdentityProgress>? =
        change(accountId) { state ->
            val patch = state.patch.save(state.progress, style, baseline)
            state.copy(progress = patch.overlay(state.progress), patch = patch)
        }

    suspend fun selectMedal(accountId: String?, medal: IdentityMedal): Pair<Long, GuarlyIdentityProgress>? =
        change(accountId) { state ->
            if (medal !in state.progress.unlocked) return@change null
            state.copy(progress = state.progress.selectMedal(medal), patch = state.patch.copy(medal = medal))
        }

    private suspend fun markDone(accountId: String?, medal: IdentityMedal): Pair<Long, GuarlyIdentityProgress>? =
        change(accountId) { state ->
            if (medal != IdentityMedal.TOUCH_TEST || medal in state.progress.unlocked) return@change state
            state.copy(progress = state.progress.award(medal), patch = state.patch.copy(touchDone = true))
        }

    /** Name is not optimistic: expose it only after D1 confirms the value. */
    suspend fun saveDisplayName(accountId: String?, name: String): String? = withContext(Dispatchers.IO) {
        val clean = name.trim()
        if (!validDisplayName(clean) || accountId == null) return@withContext null
        val existing = synchronized(lock) {
            val prefs = currentPrefs(accountId) ?: return@synchronized null
            val state = read(prefs, accountId)
            if (state.progress.nameKnown && !state.progress.displayName.isNullOrBlank()) {
                return@synchronized state.progress.displayName
            }
            if (!write(prefs, state.copy(patch = state.patch.copy(displayName = clean)))) {
                com.example.data.logs.AppLogStore.error("profile", "Falha ao guardar alteração de identidade local")
                write(prefs, state)
                return@synchronized null
            }
            ""
        } ?: return@withContext null
        if (existing.isNotEmpty()) return@withContext existing
        safeSynchronize(accountId, refresh = false)
        synchronized(lock) {
            currentPrefs(accountId)?.let { read(it, accountId).progress.displayName }
        }
    }

    private data class Stored(val progress: GuarlyIdentityProgress, val patch: GuarlyIdentityPatch,
                              val revision: Long, val token: String?)
    private data class Remote(val progress: GuarlyIdentityProgress, val revision: Long,
                              val token: String, val accepted: Boolean)

    private suspend fun change(accountId: String?, update: (Stored) -> Stored?): Pair<Long, GuarlyIdentityProgress>? = withContext(Dispatchers.IO) {
        var pendingSync = false
        val progress = synchronized(lock) {
            val prefs = currentPrefs(accountId) ?: return@synchronized null
            val before = read(prefs, accountId!!)
            val after = update(before) ?: return@synchronized null
            if (after != before) {
                if (!write(prefs, after)) {
                    com.example.data.logs.AppLogStore.error("profile", "Falha ao guardar edição cosmética local")
                    write(prefs, before)
                    return@synchronized null
                }
                if (after.progress != before.progress) localRevisions.update { it + 1L }
            }
            pendingSync = !after.patch.empty
            localRevisions.value to after.progress
        }
        if (progress != null && pendingSync) requestSync(accountId, refresh = false)
        progress
    }

    /**
     * One background worker per account, re-run if an edit arrived during IO.
     * Network errors retain the durable patch for the next visit/action; no
     * dialogs, reloads or false claims of server success.
     */
    fun requestSync(accountId: String?, refresh: Boolean = true) {
        if (accountId == null || !ACCOUNT.matches(accountId)) return
        val start = synchronized(lock) {
            if (!running.add(accountId)) {
                requestedAgain.add(accountId)
                if (refresh) refreshAgain.add(accountId)
                false
            } else true
        }
        if (!start) return
        scope.launch {
            var completed = false
            var forceRead = refresh
            try {
                while (true) {
                    safeSynchronize(accountId, forceRead)
                    val again = synchronized(lock) {
                        if (requestedAgain.remove(accountId)) {
                            forceRead = refreshAgain.remove(accountId)
                            true
                        } else { running.remove(accountId); completed = true; false }
                    }
                    if (!again) break
                }
            } finally {
                synchronized(lock) {
                    // On exceptional coroutine termination, preserve pending
                    // disk edits and permit the next normal request to retry.
                    if (!completed && running.remove(accountId)) {
                        requestedAgain.remove(accountId)
                        refreshAgain.remove(accountId)
                    }
                }
            }
        }
    }

    private suspend fun safeSynchronize(accountId: String, refresh: Boolean) {
        try {
            synchronize(accountId, refresh)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            // Decoration sync cannot crash or block the main app; retain the
            // pending local edit for the next normal retry.
            com.example.data.logs.AppLogStore.warn("profile", "Sincronização de identidade adiada: ${failure.javaClass.simpleName}")
        }
    }

    private suspend fun synchronize(accountId: String, refresh: Boolean) {
        syncMutex.withLock {
            // Read, merge, then bounded CAS retries. If another device keeps writing
            // or transport fails, resume pending edits on the next request.
            repeat(5) {
                val snapshot = synchronized(lock) {
                    currentPrefs(accountId)?.let { read(it, accountId) }
                } ?: return@withLock
                // An already-acknowledged local edit should not cause another
                // signed read merely because the coalesced worker woke again.
                if (snapshot.patch.empty && !refresh) return@withLock
                val merge = !snapshot.patch.empty && snapshot.revision >= 0L
                val knownToken = snapshot.token?.takeIf { !merge && snapshot.patch.empty }
                val request = if (merge) JSONObject().put("action", "merge")
                    .put("expectedRevision", snapshot.revision).put("patch", encodePatch(snapshot.patch))
                else JSONObject().put("action", "read").apply {
                    knownToken?.let { put("knownToken", it) }
                }
                val envelope = CreditsClient.syncProfile(app, accountId, request) ?: run {
                    if (!snapshot.patch.empty) com.example.data.logs.AppLogStore.warn("profile", "Edição pendente: sincronização ainda indisponível")
                    return@withLock
                }
                if (envelope.opt("notModified") == true) {
                    if (knownToken == null || envelope.optString("profileToken") != knownToken) {
                        com.example.data.logs.AppLogStore.warn("profile", "Confirmação de perfil em cache não corresponde à consulta")
                        return@withLock
                    }
                    // No profile bytes, disk rewrite, visual emission or further
                    // fetch when the complete cached account is unchanged.
                    val pending = synchronized(lock) {
                        currentPrefs(accountId)?.let { read(it, accountId).patch }
                    } ?: return@withLock
                    if (pending.empty) return@withLock
                    return@repeat // a local edit arrived while the conditional read was in flight
                }
                val remote = parseRemote(envelope) ?: run {
                    com.example.data.logs.AppLogStore.warn("profile", "Resposta do perfil descartada por formato inválido")
                    return@withLock
                }
                val pending = synchronized(lock) {
                    val prefs = currentPrefs(accountId) ?: return@synchronized null
                    val newest = read(prefs, accountId)
                    // A stale accepted response cannot undo edits made during IO.
                    if (remote.revision < newest.revision) return@synchronized newest.patch
                    var patch = if (merge && remote.accepted) newest.patch.acknowledge(snapshot.patch)
                        else newest.patch
                    if (snapshot.revision < 0L && remote.revision == 0L && patch.color == null) {
                        // An explicit legacy palette should survive its first sync,
                        // but must not overwrite an already-customized D1 identity.
                        val old = app.getSharedPreferences("profile_plan_$accountId", Context.MODE_PRIVATE).all
                        if ((old["palette"] as? Int)?.let { it in 0..3 } == true) {
                            patch = patch.copy(color = GuarlyIdentityCodec.fromLegacy(old).style.color)
                        }
                    }
                    // Names supplied by an administrator or another device win.
                    if (!remote.progress.displayName.isNullOrBlank()) patch = patch.copy(displayName = null)
                    // Canonical server milestones may exclude a stale/corrupt
                    // local badge; do not wedge valid pending appearance edits.
                    if (patch.medal != null && patch.medal !in patch.overlay(remote.progress).unlocked) {
                        patch = patch.copy(medal = null)
                    }
                    val after = Stored(patch.overlay(remote.progress), patch, remote.revision, remote.token)
                    if (after != newest && !write(prefs, after)) {
                        com.example.data.logs.AppLogStore.error("profile", "Falha ao salvar perfil confirmado")
                        write(prefs, newest)
                        return@synchronized null
                    }
                    if (after.progress != newest.progress) localRevisions.update { it + 1L }
                    patch
                } ?: return@withLock
                if (pending.empty) {
                    if (merge && remote.accepted)
                        com.example.data.logs.AppLogStore.milestone("profile", "Edição de identidade sincronizada")
                    return@withLock
                }
            }
            com.example.data.logs.AppLogStore.warn("profile", "Edição de identidade permanece pendente após sincronização")
        }
    }

    private fun currentPrefs(accountId: String?): SharedPreferences? {
        if (accountId == null || !ACCOUNT.matches(accountId)) return null
        if (runCatching { CreditsClient.readCached(app)?.accountId }.getOrNull() != accountId) return null
        return app.getSharedPreferences("guarly_identity_$accountId", Context.MODE_PRIVATE)
    }

    private fun read(prefs: SharedPreferences, accountId: String): Stored {
        val values = prefs.all
        val progress = if (values.isNotEmpty()) GuarlyIdentityCodec.decode(values)
        else GuarlyIdentityCodec.fromLegacy(
            app.getSharedPreferences("profile_plan_$accountId", Context.MODE_PRIVATE).all)
        val patch = GuarlyIdentityPatch(
            color = GuarlyIdentityCodec.decodeEnum<IdentityColor>(values["pendingColor"]),
            avatar = GuarlyIdentityCodec.decodeEnum<IdentityAvatar>(values["pendingAvatar"]),
            frame = GuarlyIdentityCodec.decodeEnum<IdentityFrame>(values["pendingFrame"]),
            medal = GuarlyIdentityCodec.decodeEnum<IdentityMedal>(values["pendingMedal"]),
            touchDone = values["pendingTouch"] == true,
            displayName = (values["pendingName"] as? String)?.takeIf(::validDisplayName)
        )
        val revision = (values["revision"] as? Long)?.takeIf { it >= 0L } ?: -1L
        val token = GuarlyIdentityCodec.completeCacheToken(values, revision)
        return Stored(progress, patch, revision, token)
    }

    private fun write(prefs: SharedPreferences, state: Stored): Boolean {
        val style = state.progress.style
        return prefs.edit()
            .putString("color", style.color.name)
            .putString("avatar", style.avatar.name)
            .putString("frame", style.frame.name)
            .putString("medal", style.medal?.name)
            .putStringSet("unlocked", state.progress.unlocked.mapTo(linkedSetOf()) { it.name })
            .putString("displayName", state.progress.displayName)
            .putBoolean("nameKnown", state.progress.nameKnown)
            .putLong("revision", state.revision)
            .putString("profileToken", state.token)
            .putString("pendingColor", state.patch.color?.name)
            .putString("pendingAvatar", state.patch.avatar?.name)
            .putString("pendingFrame", state.patch.frame?.name)
            .putString("pendingMedal", state.patch.medal?.name)
            .putBoolean("pendingTouch", state.patch.touchDone)
            .putString("pendingName", state.patch.displayName)
            .commit()
    }

    private fun encodePatch(patch: GuarlyIdentityPatch): JSONObject = JSONObject().apply {
        patch.color?.let { put("color", it.name) }
        patch.avatar?.let { put("avatar", it.name) }
        patch.frame?.let { put("frame", it.name) }
        patch.medal?.let { put("medal", it.name) }
        if (patch.touchDone) put("unlocked", JSONArray().put(IdentityMedal.TOUCH_TEST.name))
        patch.displayName?.let { put("displayName", it) }
    }

    private fun parseRemote(envelope: JSONObject): Remote? {
        val json = envelope.optJSONObject("profile") ?: return null
        val token = (envelope.opt("profileToken") as? String)?.takeIf(PROFILE_TOKEN::matches) ?: return null
        val revision = (json.opt("revision") as? Number)?.toString()?.toLongOrNull()
            ?.takeIf { it in 0..9_007_199_254_740_991L } ?: return null
        val color = GuarlyIdentityCodec.decodeEnum<IdentityColor>(json.opt("color")) ?: return null
        val avatar = GuarlyIdentityCodec.decodeEnum<IdentityAvatar>(json.opt("avatar")) ?: return null
        val frame = GuarlyIdentityCodec.decodeEnum<IdentityFrame>(json.opt("frame")) ?: return null
        val unlocked = json.optJSONArray("unlocked") ?: return null
        if (unlocked.length() > IdentityMedal.entries.size) return null
        val medals = linkedSetOf<IdentityMedal>()
        for (i in 0 until unlocked.length()) {
            if (!medals.add(GuarlyIdentityCodec.decodeEnum<IdentityMedal>(unlocked.opt(i)) ?: return null)) return null
        }
        if (!json.has("medal")) return null
        val selected = if (json.isNull("medal")) null
            else GuarlyIdentityCodec.decodeEnum<IdentityMedal>(json.opt("medal"))
                ?.takeIf { it in medals } ?: return null
        if (!json.has("displayName")) return null
        val displayName = if (json.isNull("displayName")) null
            else (json.opt("displayName") as? String)?.takeIf { it.isNotBlank() } ?: return null
        return Remote(GuarlyIdentityProgress(GuarlyIdentityStyle(color, avatar, frame, selected), medals,
            displayName, true), revision, token, envelope.opt("success") == true)
    }

    companion object {
        private val ACCOUNT = Regex("[1-9][0-9]{0,15}")
        private val PROFILE_TOKEN = Regex("[0-9a-f]{64}")
        private val lock = Any()
        private val running = hashSetOf<String>()
        private val requestedAgain = hashSetOf<String>()
        private val refreshAgain = hashSetOf<String>()
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val syncMutex = Mutex()
        private val localRevisions = MutableStateFlow(0L)

        @JvmStatic
        fun validDisplayName(name: String): Boolean {
            val clean = name.trim()
            if (clean.codePointCount(0, clean.length) !in 2..32) return false
            return clean.codePoints().allMatch { codePoint ->
                Character.getType(codePoint) !in setOf(
                    Character.CONTROL.toInt(), Character.FORMAT.toInt(), Character.SURROGATE.toInt(),
                    Character.LINE_SEPARATOR.toInt(), Character.PARAGRAPH_SEPARATOR.toInt()
                )
            }
        }

        /** Completion hooks bind the event to the identity captured when it began. */
        @JvmStatic
        fun captureAccount(context: Context): String? =
            runCatching { CreditsClient.readCached(context.applicationContext)?.accountId }.getOrNull()

        @JvmStatic
        fun complete(context: Context, accountId: String?, medal: IdentityMedal) {
            val store = GuarlyIdentityStore(context)
            scope.launch {
                try {
                    store.markDone(accountId, medal)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    com.example.data.logs.AppLogStore.warn("gamelab", "Marco de diagnóstico local não registrado: ${failure.javaClass.simpleName}")
                }
            }
        }
    }
}
