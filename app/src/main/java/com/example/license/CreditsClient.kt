package com.example.license

import com.example.data.net.BoundedJsonResponse

import android.content.Context
import android.util.Base64
import com.example.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.Signature

/**
 * Cliente autenticado de créditos do servidor (/api/credits).
 * O saldo real fica armazenado e validado exclusivamente no D1 pelo Worker;
 * o aplicativo nunca calcula ou altera créditos localmente.
 */
object CreditsClient {
    const val ACTION_OPTIMIZE = "optimize"
    const val ACTION_TWEAK_APPLY = "tweak_apply"
    private const val ACTION_GAME_SPACE_START = "game_space_start"
    const val GAME_SPACE_COST = 20
    private val PACKAGE = Regex("(?=.{3,223}$)[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)+")
    private val REQUEST_ID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")
    private val ACCOUNT = Regex("[1-9][0-9]{0,15}")

    private const val PREFS = "credits_server_cache"
    private const val KEY_BALANCE = "balance"
    private const val KEY_SCOPE = "verified_key_scope"
    private const val KEY_ACCOUNT = "account_id"
    private const val KEY_NAME = "account_name"
    private var confirmedWallet: Pair<String, Result>? = null
    private val cacheRevision = MutableStateFlow(0L)
    val cacheUpdates = cacheRevision.asStateFlow()
    private const val KEY_MAX_BALANCE = "max_balance"
    private const val KEY_DISPLAY = "display_balance"
    private const val KEY_UPDATED_AT = "updated_at"

    enum class Plan(val label: String, val customizable: Boolean = false) {
        FREE("Free"), START("Start"), PLUS("Plus", true), PRO("Pro", true),
        ULTRA("Ultra", true), INFINITE("Infinito", true), CREDITS("Créditos")
    }

    data class Result(
        val ok: Boolean,
        val balance: Int?,
        val maxBalance: Int?,
        val displayBalance: String,
        val message: String,
        val insufficientCredits: Boolean = false,
        val fromCache: Boolean = false,
        val accountId: String? = null,
        val displayName: String? = null,
        val chargedCost: Int? = null,
        val replayed: Boolean = false,
        val retryable: Boolean = false,
        val accessPlan: Plan? = null,
        val planEndsAt: Long? = null
    ) {
        val timed get() = when (accessPlan) {
            Plan.START, Plan.PLUS, Plan.PRO, Plan.ULTRA -> true
            else -> false
        }
        val unlimited get() = accessPlan == Plan.INFINITE || (timed && (planEndsAt ?: 0) > System.currentTimeMillis())
        val activePlan get() = if (timed && !unlimited) Plan.CREDITS else accessPlan
        val startCost get() = if (unlimited) 0 else GAME_SPACE_COST
        internal val exhaustedTrial get() = ok && accessPlan == Plan.FREE && balance == 0
    }

    @JvmStatic fun hasUnlimited(context: Context) = readCached(context)?.unlimited == true

    internal fun formatDisplayBalance(balance: Int): String =
        if (balance >= 99) "99+" else balance.coerceAtLeast(0).toString()

    internal fun parseServerResponse(
        status: Int,
        json: JSONObject,
        isConsume: Boolean
    ): Result {
        val balance = (json.opt("balance") as? Number)?.toString()?.toIntOrNull()?.takeIf { it >= 0 }
        val maxBalance = json.optInt("maxBalance", 300).takeIf { it > 0 }
        val display = json.optString("displayBalance").ifBlank {
            balance?.let(::formatDisplayBalance).orEmpty()
        }
        val code = json.optString("code")
        val msg = json.optString("message")
        val accountId = json.optString("accountId").takeIf(ACCOUNT::matches)

        val plan = Plan.entries.firstOrNull { it.name.equals(json.optString("accessPlan"), true) }
        val deadline = (json.opt("planEndsAt") as? Number)?.toString()?.toLongOrNull()?.takeIf { it > 0 }
        if (status in 200..299 && json.optBoolean("success", false) && balance != null && display.isNotBlank()) {
            return Result(
                ok = true,
                balance = balance,
                maxBalance = maxBalance,
                displayBalance = display,
                accountId = accountId,
                accessPlan = plan,
                planEndsAt = deadline,
                displayName = (json.opt("displayName") as? String)?.trim()?.take(40)?.ifBlank { null },
                message = msg.ifBlank {
                    if (isConsume) "Crédito consumido no servidor." else "Saldo sincronizado com o servidor."
                }
            )
        }

        val insufficient = isConsume && status == 402 && code == "INSUFFICIENT_CREDITS" && balance != null
        return Result(
            ok = false,
            balance = balance,
            maxBalance = maxBalance,
            displayBalance = display.ifBlank { "Indisponível" },
            message = msg.ifBlank {
                if (insufficient) "Créditos insuficientes para executar esta operação."
                else "Não foi possível validar o saldo no servidor (HTTP $status)."
            },
            insufficientCredits = insufficient,
            accessPlan = plan,
            planEndsAt = deadline,
            accountId = if (insufficient) accountId else null
        )
    }

    internal fun scope(key: String): String = Base64.encodeToString(
        MessageDigest.getInstance("SHA-256").digest(("FF-CREDITS-CACHE-V1\n" + key)
            .toByteArray(StandardCharsets.UTF_8)), Base64.NO_WRAP
    )

    // Only identity survives a process restart. An old disk balance cannot authorize a start.
    @Synchronized
    fun readCached(context: Context): Result? {
        val keyScope = scope(LicenseStorage.readLicenseKey(context) ?: return null)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_SCOPE, null) != keyScope) return null
        val account = prefs.getString(KEY_ACCOUNT, null)?.takeIf(ACCOUNT::matches) ?: return null
        val wallet = confirmedWallet
        if (wallet?.first == keyScope && wallet.second.accountId == account) return wallet.second
        return Result(
            ok = false, balance = null, maxBalance = null, displayBalance = "—",
            message = "", fromCache = true, accountId = account,
            displayName = prefs.getString(KEY_NAME, null)
        )
    }

    internal fun confirmedBalance(context: Context): Int? = readCached(context)?.balance

    @Synchronized
    internal fun clearConfirmation() {
        confirmedWallet = null
        cacheRevision.update { it + 1 }
    }

    internal fun receiveAccount(context: Context, key: String, account: JSONObject?, revision: Long) {
        val parsed = account?.let { parseServerResponse(200, it.put("success", true), false) }
        if (parsed?.ok == true && parsed.accountId != null) saveCache(context, key, parsed, revision)
        else unavailable(context, key, revision)
    }

    @Synchronized
    private fun unavailable(context: Context, key: String, revision: Long) {
        if (cacheRevision.value != revision || LicenseStorage.readLicenseKey(context) != key) return
        clearConfirmation()
    }

    @Synchronized
    private fun saveCache(context: Context, expectedKey: String, result: Result, revision: Long? = null, sessionRevision: Long? = null) {
        if (sessionRevision != null && GameSpaceSession.revision() != sessionRevision) return
        if (revision != null && cacheRevision.value != revision) return
        if (LicenseStorage.readLicenseKey(context) != expectedKey) return
        if (result.balance == null) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val cacheScope = scope(expectedKey)
        val account = result.accountId
        val sameAccount = account != null && prefs.getString(KEY_SCOPE, null) == cacheScope &&
            prefs.getString(KEY_ACCOUNT, null) == account
        val name = result.displayName ?: if (sameAccount) prefs.getString(KEY_NAME, null) else null
        confirmedWallet = if (account != null) cacheScope to result.copy(displayName = name) else null
        if (account == null) {
            cacheRevision.update { it + 1 }
            return
        }
        prefs.edit()
            .putString(KEY_SCOPE, cacheScope)
            .putString(KEY_ACCOUNT, account)
            .putString(KEY_NAME, name)
            .remove(KEY_BALANCE)
            .remove(KEY_MAX_BALANCE)
            .remove(KEY_DISPLAY)
            .remove(KEY_UPDATED_AT)
            .apply()
        cacheRevision.update { it + 1 }
    }

    fun fetchBalance(context: Context): Result {
        val key = LicenseStorage.readLicenseKey(context)
        val revision = cacheRevision.value
        val result = executeSignedRequest(context, "/api/credits/balance", JSONObject().put("walletOnly", true), isConsume = false)
        if (key != null && (!result.ok || result.fromCache || result.accountId == null)) {
            unavailable(context, key, revision)
        }
        return result
    }

    fun consume(context: Context, action: String, target: String? = null): Result {
        val extra = JSONObject().put("action", action)
        if (!target.isNullOrBlank()) extra.put("target", target.take(120))
        return executeSignedRequest(context, "/api/credits/consume", extra, isConsume = true)
    }

    /**
     * Read or merge account decoration with the existing authenticated transport.
     * The cloud module gets only the account-bound response, never KEY/attestation
     * credentials. This endpoint cannot consume credits or update the wallet.
     */
    fun syncProfile(context: Context, expectedAccountId: String, request: JSONObject): JSONObject? {
        if (!ACCOUNT.matches(expectedAccountId) || !GameSpaceSession.activityAccess(GameSpaceSession.activityRevision())) return null
        val key = LicenseStorage.readLicenseKey(context) ?: return null
        if (readCached(context)?.accountId != expectedAccountId) return null
        val validated = profilePayload(request, expectedAccountId) ?: return null
        val profile = ProfileRequest(key, expectedAccountId, validated.second,
            validated.first.optString("knownToken").takeIf(PROFILE_TOKEN::matches))
        executeSignedRequest(context, "/api/credits/profile", validated.first, isConsume = false, profile = profile)
        return profile.response
    }

    private class ProfileRequest(
        val expectedKey: String, val expectedAccountId: String, val proofSuffix: String,
        val knownToken: String?
    ) {
        var response: JSONObject? = null
    }

    private val PROFILE_TOKEN = Regex("[0-9a-f]{64}")

    /** Canonical ASCII fields shared with Worker PROFILE-IDENTITY-V1. Copy
     * only known fields so a module cannot overwrite transport credentials. */
    internal fun profilePayload(request: JSONObject, expectedAccountId: String): Pair<JSONObject, String>? {
        if (!ACCOUNT.matches(expectedAccountId) ||
            (expectedAccountId.toLongOrNull() ?: Long.MAX_VALUE) > 9_007_199_254_740_991L) return null
        val action = request.opt("action") as? String ?: return null
        val payload = JSONObject().put("action", action).put("expectedAccountId", expectedAccountId)
        val absent = "~"
        if (action == "read") {
            val knownToken = if (request.has("knownToken")) {
                (request.opt("knownToken") as? String)?.takeIf(PROFILE_TOKEN::matches) ?: return null
            } else null
            if (request.length() != if (knownToken == null) 1 else 2) return null
            knownToken?.let { payload.put("knownToken", it) }
            return payload to listOf(action, expectedAccountId, absent, absent, absent, absent, absent,
                absent, absent, knownToken ?: absent).joinToString("\n")
        }
        if (action != "merge" || request.length() != 3) return null
        val revision = (request.opt("expectedRevision") as? Number)?.toString()?.toLongOrNull()
            ?.takeIf { it in 0 until 9_007_199_254_740_991L } ?: return null
        val input = request.optJSONObject("patch") ?: return null
        val patch = JSONObject()
        val allowed = mapOf(
            "color" to setOf("CYAN", "LAVENDER", "GREEN", "AMBER", "SILVER"),
            "avatar" to setOf("GUARLY", "ORBIT", "VERTEX"),
            "frame" to setOf("GUARLY", "ORBIT", "MINIMAL"),
            "medal" to setOf("FIRST_BOOST", "TOUCH_TEST", "IDENTITY_CREATED")
        )
        val fields = mutableListOf(action, expectedAccountId, revision.toString())
        for ((name, values) in allowed) {
            if (!input.has(name)) fields += absent
            else if (name == "medal" && input.isNull(name)) {
                patch.put(name, JSONObject.NULL)
                fields += "-"
            } else {
                val value = (input.opt(name) as? String)?.takeIf { it in values } ?: return null
                patch.put(name, value)
                fields += value
            }
        }
        if (input.has("unlocked")) {
            val unlocked = input.optJSONArray("unlocked") ?: return null
            if (unlocked.length() > 1) return null
            val values = mutableListOf<String>()
            for (index in 0 until unlocked.length()) {
                val value = unlocked.opt(index) as? String ?: return null
                // Game starts and identity creation are credited by the server.
                if (value != "TOUCH_TEST") return null
                values += value
            }
            values.sort()
            patch.put("unlocked", org.json.JSONArray(values))
            fields += values.joinToString(",")
        } else fields += absent
        if (input.has("displayName")) {
            val name = (input.opt("displayName") as? String)?.trim() ?: return null
            if (!validProfileDisplayName(name)) return null
            patch.put("displayName", name)
            fields += Base64.encodeToString(name.toByteArray(StandardCharsets.UTF_8),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        } else fields += absent
        if (patch.length() == 0 || patch.length() != input.length()) return null
        payload.put("expectedRevision", revision).put("patch", patch)
        fields += absent // conditional token is read-only
        return payload to fields.joinToString("\n")
    }

    private fun validProfileDisplayName(name: String): Boolean {
        val count = name.codePointCount(0, name.length)
        if (count !in 2..32) return false
        return name.codePoints().allMatch { codePoint ->
            Character.getType(codePoint) !in setOf(
                Character.CONTROL.toInt(), Character.FORMAT.toInt(), Character.SURROGATE.toInt(),
                Character.LINE_SEPARATOR.toInt(), Character.PARAGRAPH_SEPARATOR.toInt()
            )
        }
    }

    internal fun profileResponse(
        status: Int, json: JSONObject, expectedAccountId: String, knownToken: String? = null
    ): JSONObject? {
        if (json.optString("accountId") != expectedAccountId) return null
        val token = (json.opt("profileToken") as? String)?.takeIf(PROFILE_TOKEN::matches) ?: return null
        val success = json.opt("success")
        if (json.has("notModified")) {
            return json.takeIf {
                status == 200 && success == true && json.opt("notModified") == true &&
                    knownToken == token && !json.has("profile")
            }
        }
        if (json.optJSONObject("profile") == null) return null
        if (status == 200 && success == true ||
            status == 409 && success == false && json.optString("code") == "PROFILE_CONFLICT" ||
            status == 400 && success == false && json.optString("code") == "PROFILE_MEDAL_NOT_EARNED") {
            return json
        }
        return null
    }

    internal data class GameSpaceAdmissionResult(
        val result: Result,
        val admission: GameSpaceStartPermit.Admission?,
        val expired: Boolean = false
    ) {
        // Called only after reconciliation durably cleared the previous attempt.
        fun canPrepareAfterReconcile() = result.ok || expired
    }

    // A caller must persist and reuse the requestId across transport retries.
    internal fun consumeGameSpace(context: Context, target: String, requestId: String, expectedKey: String, receipt: String = "", expectedSettlementCost: Int? = null): GameSpaceAdmissionResult {
        if (!PACKAGE.matches(target) || !REQUEST_ID.matches(requestId)) {
            com.example.data.logs.AppLogStore.warn("billing", "Game Space: pedido local inválido.")
            return GameSpaceAdmissionResult(
                Result(false, null, null, "Indisponível", "Pedido do Game Space inválido."), null
            )
        }
        var admission: GameSpaceStartPermit.Admission? = null
        val start = GameSpaceStart(target, requestId, expectedKey, if (receipt.isNotEmpty()) "dispatch" else "prepare", receipt, expectedSettlementCost)
        val result = executeSignedRequest(
            context, "/api/credits/game-space/start",
            JSONObject().put("target", target).put("requestId", requestId).put("phase", start.phase).put("receipt", start.receipt), isConsume = true,
            gameSpace = start,
            onAdmission = { admission = it }
        )
        return GameSpaceAdmissionResult(result, admission.takeIf { result.ok }, start.expired)
    }

    private class GameSpaceStart(val target: String, val requestId: String, val expectedKey: String, val phase: String, val receipt: String, val settlementCost: Int?) {
        var expired = false
    }

    internal fun parseGameSpaceResponse(status: Int, json: JSONObject, expectedSettlementCost: Int? = null): Result {
        val parsed = parseServerResponse(status, json, isConsume = true)
        val retryable = status == 408 || status == 425 || status == 429 ||
            (status >= 500 && json.optString("code") != "GAME_SPACE_TOKEN_DISABLED")
        if (parsed.insufficientCredits && (parsed.accountId == null || parsed.balance == null || parsed.balance >= GAME_SPACE_COST)) {
            return Result(false, null, null, "Indisponível", "Saldo não confirmado.", retryable = true)
        }
        if (!parsed.ok) return parsed.copy(
            retryable = retryable || status in 200..299,
            balance = parsed.balance.takeIf { parsed.insufficientCredits }
        )
        val replayed = json.opt("replayed") as? Boolean
        val charged = (json.opt("chargedCost") as? Number)?.toDouble()
        val cost = (json.opt("cost") as? Number)?.toDouble()
        // New attempts have the exact signed cost persisted alongside their
        // receipt. Legacy pending attempts retain the previous checks.
        val covered = cost == 0.0 && (parsed.unlimited || (parsed.timed && parsed.planEndsAt != null))
        val allowedCost = if (expectedSettlementCost != null) {
            (expectedSettlementCost == 0 || expectedSettlementCost == GAME_SPACE_COST) &&
                cost == expectedSettlementCost.toDouble()
        } else covered || (!parsed.unlimited && cost == GAME_SPACE_COST.toDouble())
        if (json.optString("phase") != "dispatch" || parsed.accountId == null ||
            !allowedCost || replayed == null || charged != (if (replayed) 0.0 else cost)) {
            return Result(false, null, null, "Indisponível",
                "O servidor não confirmou o débito do Game Space. Tente o mesmo pedido novamente.",
                retryable = true)
        }
        return parsed.copy(chargedCost = charged?.toInt(), replayed = replayed)
    }

    internal data class GameSpacePreparation(
        val result: Result,
        val authorizedCost: Int? = null,
        val issue: String? = null
    )

    // Capture the agreed cost exactly once. A plan's local time can change
    // between response parsing and signature verification.
    internal fun parseGameSpacePreparation(json: JSONObject): GameSpacePreparation {
        val prepared = parseServerResponse(200, json, true)
        // A timed benefit can end between the first Worker prepare and this
        // response (or the device and server clocks can differ). Validate the
        // permitted costs here; the signed permit must match this exact cost.
        // The Worker is the authority for which cost applies to this attempt.
        val cost = when (val value = json.opt("cost")) {
            is Int -> value
            is Long -> value.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.toInt()
            else -> null
        }
        val allowedCost = when {
            prepared.accessPlan == Plan.INFINITE -> cost == 0
            prepared.timed && prepared.planEndsAt != null -> cost == 0 || cost == GAME_SPACE_COST
            else -> cost == GAME_SPACE_COST
        }
        val issue = when {
            !prepared.ok -> "resposta ou saldo inválido"
            json.opt("phase") != "prepare" -> "fase diferente de prepare"
            (json.opt("chargedCost") as? Number)?.toDouble() != 0.0 -> "débito inesperado no prepare"
            !allowedCost || cost == null -> "custo não corresponde ao plano"
            (prepared.balance ?: -1) < cost -> "saldo insuficiente no prepare"
            prepared.accountId == null -> "conta não confirmada"
            else -> null
        }
        if (issue != null) return GameSpacePreparation(
            Result(false, null, null, "Indisponível",
                "O servidor não confirmou a autorização deste início. Tente novamente."),
            issue = issue
        )
        return GameSpacePreparation(prepared.copy(chargedCost = 0, message = "Início autorizado."), cost)
    }

    internal fun isExpiredGameSpaceResponse(phase: String, status: Int, json: JSONObject): Boolean {
        if (status != 409) return false
        val code = json.optString("code")
        return code == "ATTEMPT_CLOSED" || (phase == "prepare" && code == "START_AUTH_EXPIRED")
    }

    // Diagnostic stages only. Never include the license, identities, report,
    // challenge, receipt, permit, request ID, target or server response body.
    private fun traceGameSpace(start: GameSpaceStart?, stage: String, warning: Boolean = false) {
        if (start == null) return
        val message = "Game Space ${start.phase}: $stage"
        if (warning) com.example.data.logs.AppLogStore.warn("billing", message)
        else com.example.data.logs.AppLogStore.info("billing", message)
    }

    private fun gameSpaceLogCode(response: JSONObject): String = when (val code = response.optString("code")) {
        "GAME_SPACE_TOKEN_DISABLED", "INVALID_GAME_SPACE_START", "GAME_SPACE_UPDATE_REQUIRED",
        "TOKEN_ACCOUNT_REQUIRED", "REQUEST_CONFLICT", "ATTEMPT_CLOSED", "INSUFFICIENT_CREDITS",
        "START_AUTH_EXPIRED", "GAME_SPACE_START_UNAVAILABLE", "KEY_DENIED", "SESSION_DENIED",
        "CREDITS_RESERVED" -> code
        else -> "sem código reconhecido"
    }

    // Cosmetic profile sync has a separate challenge bucket so it cannot
    // consume the existing credits/Game Space challenge budget.
    internal fun challengeEndpoint(profile: Boolean): String =
        if (profile) "/api/credits/profile/challenge" else "/api/credits/challenge"

    private fun executeSignedRequest(
        context: Context,
        path: String,
        extra: JSONObject,
        isConsume: Boolean,
        gameSpace: GameSpaceStart? = null,
        onAdmission: (GameSpaceStartPermit.Admission) -> Unit = {},
        profile: ProfileRequest? = null
    ): Result {
        traceGameSpace(gameSpace, "solicitação iniciada")
        val operation = when {
            profile != null -> "perfil"
            gameSpace != null -> "Game Space"
            isConsume -> "créditos"
            else -> "carteira"
        }
        val revision = cacheRevision.value
        val sessionRevision = GameSpaceSession.revision()
        val savedGrant = LicenseStorage.snapshot(context)
            ?: run {
                traceGameSpace(gameSpace, "licença local ausente", warning = true)
                return Result(false, null, null, "Sem licença", "Ative uma chave válida primeiro.")
            }
        val licenseKey = savedGrant.key
        if (profile != null && (licenseKey != profile.expectedKey || !GameSpaceSession.activityAccess(GameSpaceSession.activityRevision()))) {
            return errorResult("A sessão mudou durante a solicitação.")
        }
        if (gameSpace != null && licenseKey != gameSpace.expectedKey) {
            traceGameSpace(gameSpace, "licença alterada antes do pedido", warning = true)
            return Result(false, null, null, "Indisponível", "A licença mudou.", retryable = true)
        }
        if (!com.example.security.IntegrityGuard.isTrusted(context)) {
            traceGameSpace(gameSpace, "integridade local não confirmada", warning = true)
            return Result(false, null, null, "Bloqueado", "Integridade da instalação não confirmada.")
        }
        return try {
            val identity = DeviceAttestation.identity()
            val pair = identity.keyPair
            val publicKey = Base64.encodeToString(
                pair.public.encoded,
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            traceGameSpace(gameSpace, "solicitando desafio ao servidor")
            val challenge = postJson(
                challengeEndpoint(profile != null),
                JSONObject().put("publicKey", publicKey)
            )
            traceGameSpace(gameSpace, "desafio: HTTP ${challenge.first}", warning = challenge.first !in 200..299)
            if (challenge.first !in 200..299) {
                if (gameSpace == null) com.example.data.logs.AppLogStore.warn("billing", "Desafio de $operation recusado: HTTP ${challenge.first}")
                val msg = challenge.second.optString("message", "Falha ao obter desafio de créditos.")
                if (gameSpace != null && (challenge.first in listOf(408, 425, 429) || challenge.first >= 500)) {
                    return Result(false, null, null, "Indisponível", msg, retryable = true)
                }
                return errorResult(msg)
            }
            val nonce = challenge.second.getString("nonce")
            val challengeId = challenge.second.getString("challengeId")
            val session = DeviceAttestation.sessionIdentity(nonce)
            try {
                val sessionPublicKey = Base64.encodeToString(
                    session.keyPair.public.encoded,
                    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                )
                val body = JSONObject()
                    .put("key", licenseKey)
                    .put("publicKey", sessionPublicKey)
                    .put("identityPublicKey", publicKey)
                    .put("identityProofSignature", createIdentityProof(pair, challengeId, nonce, sessionPublicKey))
                    .put("challengeId", challengeId)
                    .put("proofSignature", createProof(session.keyPair, challengeId, nonce, sessionPublicKey, gameSpace, profile?.proofSuffix))
                    .put("attestationChain", session.chain)
                    .put("identityAttestationChain", identity.chain)
                    .put(
                        "report",
                        ClientReport.build(
                            context,
                            ClientReport.PURPOSE_UPDATE,
                            licenseKey,
                            challengeId,
                            nonce,
                            sessionPublicKey
                        )
                    )
                val keys = extra.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    body.put(key, extra.get(key))
                }
                traceGameSpace(gameSpace, "enviando pedido autenticado")
                val response = postJson(path, body)
                if (gameSpace != null) {
                    val status = response.first
                    val code = gameSpaceLogCode(response.second)
                    traceGameSpace(gameSpace, if (status in 200..299) "resposta HTTP $status" else "resposta HTTP $status ($code)",
                        warning = status !in 200..299)
                }
                if (gameSpace?.phase != "dispatch" &&
                    CommercialDecision.needsFreshVerification(response.first, response.second.optString("code"))) {
                    // No commercial verdict is taken from this unsigned response.
                    LicenseClient.requireCommercialRevalidation(context, licenseKey, sessionRevision, savedGrant.generation)
                    return errorResult("Confirme novamente seu acesso.")
                }
                if (SessionPolicy.protectedDenied(response.first, response.second.opt("success"), response.second.optString("code"))) {
                    traceGameSpace(gameSpace, "sessão recusada pelo servidor", warning = true)
                    if (gameSpace == null) com.example.data.logs.AppLogStore.warn("billing", "Sessão recusada durante $operation: HTTP ${response.first}")
                    LicenseClient.invalidateProtectedSession(context, licenseKey, sessionRevision)
                    return errorResult(response.second.optString("message", "Sessão não confirmada."))
                }
                if (GameSpaceSession.revision() != sessionRevision) {
                    traceGameSpace(gameSpace, "sessão mudou antes de processar a resposta", warning = true)
                    return errorResult("A sessão mudou durante a solicitação.")
                }
                if (profile != null) {
                    if (LicenseStorage.readLicenseKey(context) != profile.expectedKey ||
                        readCached(context)?.accountId != profile.expectedAccountId ||
                        !GameSpaceSession.activityAccess(GameSpaceSession.activityRevision()) || GameSpaceSession.revision() != sessionRevision) {
                        return errorResult("A sessão mudou durante a solicitação.")
                    }
                    profile.response = profileResponse(response.first, response.second, profile.expectedAccountId, profile.knownToken)
                    if (profile.response == null)
                        com.example.data.logs.AppLogStore.warn("profile", "Sincronização de perfil não confirmada: HTTP ${response.first}")
                    return Result(profile.response != null, null, null, "", "")
                }
                if (gameSpace != null) {
                    val code = gameSpaceLogCode(response.second)
                    if (isExpiredGameSpaceResponse(gameSpace.phase, response.first, response.second)) {
                        gameSpace.expired = true
                        com.example.data.logs.AppLogStore.warn("billing", "Game Space ${gameSpace.phase} expirado: HTTP ${response.first} $code")
                    } else if (response.first !in 200..299) {
                        com.example.data.logs.AppLogStore.warn("billing", "Game Space ${gameSpace.phase} recusado: HTTP ${response.first} $code")
                    }
                } else if (response.first !in 200..299) {
                    com.example.data.logs.AppLogStore.warn("billing", "Requisição de $operation não confirmada: HTTP ${response.first}")
                }
                val preparation = if (gameSpace?.phase == "prepare" && response.first == 200)
                    parseGameSpacePreparation(response.second) else null
                val parsed = when {
                    gameSpace == null -> parseServerResponse(response.first, response.second, isConsume)
                    preparation != null -> preparation.result
                    else -> parseGameSpaceResponse(response.first, response.second, gameSpace.settlementCost)
                }
                if (preparation?.issue != null) {
                    com.example.data.logs.AppLogStore.warn("billing",
                        "Game Space prepare não confirmado: HTTP ${response.first}; ${preparation.issue}")
                } else if (response.first in 200..299 && !parsed.ok) {
                    val message = if (gameSpace != null)
                        "Game Space ${gameSpace.phase} não confirmado: resposta do servidor incompatível"
                    else "Resposta de $operation não confirmada pelo aplicativo"
                    com.example.data.logs.AppLogStore.warn("billing", message)
                }
                if (LicenseStorage.readLicenseKey(context) != licenseKey) {
                    if (gameSpace != null) com.example.data.logs.AppLogStore.warn("billing",
                        "Game Space ${gameSpace.phase} interrompido: licença mudou durante a solicitação")
                    return Result(false, null, null, "Indisponível", "A licença mudou durante a solicitação.")
                }
                if (gameSpace?.phase == "prepare" && parsed.ok) {
                    val deviceId = Base64.encodeToString(
                        java.security.MessageDigest.getInstance("SHA-256").digest(pair.public.encoded),
                        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                    )
                    val confirmedAccount = parsed.accountId?.toLongOrNull()
                    val ticket = response.second.opt("permit") as? String
                    val cost = preparation?.authorizedCost
                    val verification = if (confirmedAccount != null && ticket != null && cost != null)
                        GameSpaceStartPermit.Admission.verify(
                            ticket, licenseKey, confirmedAccount, deviceId, gameSpace.target, gameSpace.requestId, cost,
                            parsed.planEndsAt.takeIf { parsed.timed && cost == 0 }
                        ) else null
                    val admission = verification?.admission
                    if (admission == null) {
                        val issue = when {
                            confirmedAccount == null -> "conta não confirmada"
                            ticket == null -> "autorização assinada ausente"
                            cost == null -> "custo da autorização não confirmado"
                            verification?.rejection == GameSpaceStartPermit.Rejection.CLOCK -> "horário do aparelho anterior à emissão"
                            verification?.rejection == GameSpaceStartPermit.Rejection.EXPIRED -> "autorização assinada expirada"
                            else -> "autorização assinada recusada"
                        }
                        com.example.data.logs.AppLogStore.warn("billing", "Game Space prepare: $issue")
                        val message = when (verification?.rejection) {
                            GameSpaceStartPermit.Rejection.CLOCK -> "Confira a data e a hora automáticas do aparelho e tente novamente."
                            GameSpaceStartPermit.Rejection.EXPIRED -> "A autorização de início expirou. Tente novamente."
                            else -> "A autorização assinada do Game Space não pôde ser confirmada."
                        }
                        // The caller may repeat this exact attempt once (no
                        // dispatch or debit). Only a formal Worker expiry permits
                        // it to discard that attempt and obtain a fresh ID.
                        return Result(false, null, null, "Indisponível", message,
                            retryable = verification?.rejection == GameSpaceStartPermit.Rejection.EXPIRED)
                    }
                    if (GameSpaceSession.revision() != sessionRevision) {
                        traceGameSpace(gameSpace, "sessão mudou antes de confirmar a autorização", warning = true)
                        return errorResult("A sessão mudou durante a solicitação.")
                    }
                    onAdmission(admission)
                }
                if (!isConsume && parsed.accountId == null) {
                    com.example.data.logs.AppLogStore.warn("billing", "Carteira não confirmada na resposta do servidor")
                    return Result(false, null, null, "Indisponível", "Carteira indisponível.")
                }
                if (gameSpace != null && parsed.ok) {
                    com.example.data.logs.AppLogStore.milestone("billing",
                        "Game Space ${gameSpace.phase} confirmado: HTTP ${response.first}")
                }
                if (parsed.ok || parsed.insufficientCredits) {
                    saveCache(context, licenseKey, parsed, revision.takeUnless { isConsume }, sessionRevision)
                }
                if (gameSpace?.phase == "dispatch" && parsed.exhaustedTrial &&
                    LicenseStorage.readLicenseKey(context) == licenseKey) {
                    // A paid/confirmed launch is never closed by its own settlement.
                    GameSpaceSession.deferCommercialCheck(sessionRevision)
                }
                if (GameSpaceSession.revision() != sessionRevision) {
                    traceGameSpace(gameSpace, "sessão mudou no encerramento do pedido", warning = true)
                    errorResult("A sessão mudou durante a solicitação.")
                } else parsed
            } finally {
                DeviceAttestation.deleteSession(session)
            }
        } catch (error: Exception) {
            if (error !is java.util.concurrent.CancellationException)
                com.example.data.logs.AppLogStore.error("billing", "Falha na requisição de $operation: ${error.javaClass.simpleName}")
            if (gameSpace != null) {
                Result(false, null, null, "Indisponível",
                    "Não foi possível confirmar o pedido do Game Space. Tente o mesmo pedido novamente.",
                    retryable = true)
            } else errorResult(
                error.message ?: "Sem conexão com o servidor de créditos."
            )
        }
    }

    private fun errorResult(errorMessage: String): Result {
        return Result(
            ok = false,
            balance = null,
            maxBalance = null,
            displayBalance = "Indisponível",
            message = errorMessage
        )
    }

    private fun createProof(
        pair: KeyPair, id: String, nonce: String, publicKey: String, gameSpace: GameSpaceStart?,
        profileProofSuffix: String? = null
    ): String {
        val message = if (profileProofSuffix != null) "PROFILE-IDENTITY-V1\n$id\n$nonce\n$publicKey\n$profileProofSuffix"
        else if (gameSpace == null) "LICENSE-PROOF-V1\n$id\n$nonce\n$publicKey"
        else "CREDIT-CONSUME-V1\n$id\n$nonce\n$publicKey\n$ACTION_GAME_SPACE_START\n${gameSpace.target}\n${gameSpace.requestId}\n${gameSpace.phase}\n${gameSpace.receipt}"
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(pair.private)
        signer.update(message.toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(derToP1363(signer.sign()), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun createIdentityProof(pair: KeyPair, id: String, nonce: String, sessionPublicKey: String): String {
        val message = "LICENSE-IDENTITY-BIND-V1\n$id\n$nonce\n$sessionPublicKey"
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(pair.private)
        signer.update(message.toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(derToP1363(signer.sign()), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun postJson(path: String, body: JSONObject): Pair<Int, JSONObject> {
        val base = BuildConfig.LICENSE_API_BASE_URL.trimEnd('/')
        if (base.isBlank()) throw IllegalStateException("URL do Worker não configurada.")
        val connection = (URL(base + path).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 30_000
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            connection.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = BoundedJsonResponse.read(stream, if (status in 200..299) BoundedJsonResponse.NORMAL_BYTES else BoundedJsonResponse.SMALL_BYTES)
            status to runCatching { JSONObject(text) }.getOrDefault(JSONObject())
        } finally {
            connection.disconnect()
        }
    }

    private fun derToP1363(der: ByteArray): ByteArray {
        if (der.size == 64) return der
        var offset = 0
        require(der[offset++].toInt() == 0x30)
        val sequenceLength = der[offset++].toInt() and 0xff
        require(sequenceLength == der.size - offset)
        fun readInteger(): ByteArray {
            require(der[offset++].toInt() == 0x02)
            val length = der[offset++].toInt() and 0xff
            val value = der.copyOfRange(offset, offset + length)
            offset += length
            return value.dropWhile { it == 0.toByte() }.toByteArray()
        }
        val r = readInteger()
        val s = readInteger()
        require(r.size <= 32 && s.size <= 32)
        return ByteArray(64).also {
            System.arraycopy(r, 0, it, 32 - r.size, r.size)
            System.arraycopy(s, 0, it, 64 - s.size, s.size)
        }
    }
}
