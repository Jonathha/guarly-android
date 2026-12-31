package com.example.license

import com.example.data.net.BoundedJsonResponse

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import com.example.BuildConfig
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object LicenseClient {
    private const val DEVICE_KEY_ALIAS = "ffoptimizer_license_device_v1"
    private const val API_TIMEOUT_MS = 12_000

    private const val OFFLINE_MARKER = "__offline__"
    private const val OFFLINE_MESSAGE = "Sem conexão com a internet."
    private const val LOOKUP_TIMEOUT_MESSAGE = "O servidor demorou para responder. Tente novamente."
    private const val LOOKUP_SERVER_ERROR_MESSAGE = "O servidor está com instabilidade no momento. Tente novamente em instantes."
    private const val LOOKUP_UNEXPECTED_MESSAGE = "Resposta inesperada do servidor. Tente novamente em instantes."

    data class ActivationResult(
        val success: Boolean,
        val message: String,
        val offline: Boolean = false,
        val rejected: Boolean = false,
        val temporary: Boolean = false,
        val grant: GrantDeadline? = null,
        val cloud: com.example.cloud.CloudOffer? = null,
        internal val cloudKeyFingerprint: String? = null,
        val commercialAccess: CommercialAccess = CommercialAccess.UNAVAILABLE,
        internal val commercialPlanEndsAt: Long? = null,
        internal val sessionRenewal: Boolean = false
    ) {
        override fun toString() = "ActivationResult(success=$success, offline=$offline, rejected=$rejected, temporary=$temporary)"
    }

    /** Never extend access when the wall clock moves backwards during this boot. */
    data class GrantDeadline(val wallMs: Long, val elapsedMs: Long) {
        internal var session: SessionLeaseContract? = null
            private set
        internal fun withSession(value: SessionLeaseContract?) = apply { session = value }
        internal val provisional get() = session?.phase == SessionLeaseContract.Phase.PROVISIONAL
        internal fun renewalDelayMs(): Long {
            val contract = session ?: return minOf(5 * 60_000L, (remainingMs() - 60_000L).coerceAtLeast(1L))
            return contract.renewalDelay(SystemClock.elapsedRealtime(),wallMs,elapsedMs,remainingMs())
        }
        fun remainingMs(): Long =
            minOf(wallMs - System.currentTimeMillis(), elapsedMs - SystemClock.elapsedRealtime())
    }

    private const val MAX_SIGNED_REFRESH_MS = 15 * 60_000L

    private fun negotiatedSession(payload: JSONObject): SessionLeaseContract? {
        if (!payload.has("sessionProtocol")) return null
        return SessionLeaseContract.create(payload.optInt("sessionProtocol"), payload.optString("sessionPhase"),
            payload.optString("sessionId"), payload.optString("sessionRevision"), payload.optLong("timestamp"),
            payload.optLong("renewAt"), payload.optLong("refreshAfter"))
            ?: throw IllegalArgumentException("Invalid signed session contract")
    }

    private fun signedWindow(payload: JSONObject): Long =
        if (negotiatedSession(payload) != null) SessionLeaseContract.TTL_MS else MAX_SIGNED_REFRESH_MS

    /**
     * Resultado da consulta de existência da KEY. Não autoriza nada: apenas decide se vale iniciar a
     * verificação completa, que continua sendo a única fonte de autorização. Só [Status.Exists] segue
     * para ela; [Status.Unavailable] (timeout, erro do servidor ou resposta inesperada) traz a própria
     * mensagem e interrompe o fluxo.
     */
    data class KeyLookup(val status: Status, val message: String = "") {
        enum class Status { Exists, NotFound, Offline, Failed, Unavailable }
    }

    private fun isNetworkError(error: Throwable): Boolean =
        error is java.net.UnknownHostException ||
            error is java.net.ConnectException ||
            error is java.net.SocketTimeoutException ||
            error is java.net.SocketException

    /** Valida só localmente (assinatura, dispositivo, validade e chave) o grant salvo, sem rede. */
    fun hasValidCachedGrant(context: Context): Boolean {
        val key = LicenseStorage.readLicenseKey(context) ?: return false
        val grant = LicenseStorage.readSignedGrant(context)?.takeIf { it.isNotBlank() } ?: return false
        if (verifyGrantError(context, grant) != null) return false
        return runCatching {
            val payload = decodePayload(grant)
            payload.optString("key") == key && negotiatedSession(payload)?.phase != SessionLeaseContract.Phase.PROVISIONAL &&
                CommercialDecision.fromVerifiedPayload(payload, System.currentTimeMillis()).access == CommercialAccess.ACTIVE
        }.getOrDefault(false)
    }

    /** Both signed expiry and the server's next mandatory refresh limit cached access. */
    internal fun cachedGrantDeadline(context: Context): GrantDeadline? {
        val saved = LicenseStorage.snapshot(context) ?: return null
        val grant = saved.grant ?: return null
        val receipt = LicenseStorage.grantReceipt(context, grant) ?: return null
        if (verifyGrantError(context, grant) != null) return null
        return runCatching {
            val payload = decodePayload(grant)
            val issuedAt = payload.optLong("timestamp", 0)
            val refreshAfter = payload.optLong("refreshAfter", 0)
            val contract = negotiatedSession(payload)
            if (contract?.phase == SessionLeaseContract.Phase.PROVISIONAL) return null
            val maxWindow = signedWindow(payload)
            if (payload.optString("key") != saved.key ||
                issuedAt <= 0 || issuedAt > receipt.wallMs || issuedAt > System.currentTimeMillis() ||
                refreshAfter <= issuedAt || refreshAfter - issuedAt > maxWindow ||
                LicenseStorage.snapshot(context) != saved
            ) return null
            val commercial = CommercialDecision.fromVerifiedPayload(payload, System.currentTimeMillis())
            if (commercial.access != CommercialAccess.ACTIVE) return null
            val wallDeadline = minOf(grantExpiryMs(payload), refreshAfter, commercial.planEndsAt ?: Long.MAX_VALUE)
            val originalRemaining = (wallDeadline - receipt.wallMs).coerceAtMost(maxWindow)
            GrantDeadline(wallDeadline, receipt.elapsedMs + originalRemaining).withSession(contract).takeIf { it.remainingMs() > 0 }
        }.getOrNull()
    }

    private fun freshGrantDeadline(payload: JSONObject, commercial: CommercialDecision): GrantDeadline? {
        val now = System.currentTimeMillis()
        val issuedAt = payload.optLong("timestamp", 0)
        val refreshAfter = payload.optLong("refreshAfter", 0)
        val wall = minOf(grantExpiryMs(payload), refreshAfter,
            commercial.planEndsAt?.takeIf { commercial.access == CommercialAccess.ACTIVE } ?: Long.MAX_VALUE)
        val contract = negotiatedSession(payload)
        val maximum = signedWindow(payload)
        val signedWindow = if (issuedAt > 0) (wall - issuedAt).coerceAtMost(maximum)
            else maximum // older, but just confirmed online
        val left = minOf(wall - now, signedWindow)
        return if (left > 0) GrantDeadline(wall, SystemClock.elapsedRealtime() + left).withSession(contract) else null
    }

    /** Consulta somente se a KEY existe no banco do Worker (POST /api/keys/exists). */
    fun keyExists(licenseKey: String): KeyLookup {
        val cleanKey = licenseKey.trim().uppercase()
        if (cleanKey.isBlank() || cleanKey.length > 100) {
            return KeyLookup(KeyLookup.Status.Failed, "Informe uma chave válida.")
        }
        var httpStatus = 0
        return try {
            val response = postJson("/api/keys/exists", JSONObject().put("key", cleanKey)) { httpStatus = it }
            when {
                httpStatus in 200..299 && response.optBoolean("success") && response.opt("exists") is Boolean ->
                    if (response.optBoolean("exists")) KeyLookup(KeyLookup.Status.Exists)
                    else KeyLookup(KeyLookup.Status.NotFound, "Chave não encontrada. Confira os caracteres e tente novamente.")
                response.has("success") && !response.optBoolean("success") ->
                    KeyLookup(
                        KeyLookup.Status.Failed,
                        response.optString("message").takeIf { it.isNotBlank() }
                            ?: "Não foi possível consultar a chave agora. Tente novamente."
                    )
                else -> KeyLookup(KeyLookup.Status.Unavailable, unavailableMessage(httpStatus))
            }
        } catch (error: Exception) {
            if (error !is java.util.concurrent.CancellationException)
                com.example.data.logs.AppLogStore.warn("license", "Consulta de licença indisponível: HTTP $httpStatus; ${error.javaClass.simpleName}")
            when {
                error is java.net.SocketTimeoutException ->
                    KeyLookup(KeyLookup.Status.Unavailable, LOOKUP_TIMEOUT_MESSAGE)
                isNetworkError(error) -> KeyLookup(KeyLookup.Status.Offline, OFFLINE_MESSAGE)
                else -> KeyLookup(KeyLookup.Status.Unavailable, unavailableMessage(httpStatus))
            }
        }
    }

    private fun unavailableMessage(httpStatus: Int): String =
        if (httpStatus >= 500) LOOKUP_SERVER_ERROR_MESSAGE else LOOKUP_UNEXPECTED_MESSAGE

    fun restoreResult(context: Context, onProgress: (Int, String) -> Unit = { _, _ -> }): ActivationResult =
        revalidateStored(context, onProgress = onProgress)

    fun restore(context: Context): Boolean = restoreResult(context).success

    fun refresh(context: Context): Boolean = refreshResult(context).success

    // A refresh is a server check. A previously signed local grant is never a
    // substitute for the current status of a removed, revoked or suspended KEY.
    fun refreshResult(context: Context): ActivationResult = revalidateStored(context)

    private fun invalidateCurrentSession(
        context: Context, expectedKey: String, expectedRevision: Long, message: String
    ): Boolean {
        val invalidated = LicenseStorage.invalidateGrantForKey(context, expectedKey, expectedRevision, message)
        if (invalidated) CreditsClient.clearConfirmation()
        return invalidated
    }

    // A local integrity denial also supersedes any in-flight server response.
    internal fun invalidateIntegritySession(context: Context) {
        LicenseStorage.invalidateSession(context, "A integridade da instalação não pôde ser confirmada. Faça a validação novamente.")
        CreditsClient.clearConfirmation()
    }

    /** Called only after the protected Worker endpoint issued SESSION_DENIED/KEY_DENIED. */
    internal fun invalidateProtectedSession(
        context: Context, expectedKey: String, expectedRevision: Long
    ): Boolean = invalidateCurrentSession(
        context, expectedKey, expectedRevision, "Sessão recusada pelo servidor. Valide a licença novamente."
    )

    /** Read-only signing proof can overlap the required-version request.
     * It is still fetched from the Worker, and the actual returned grant is
     * independently checked against the pinned public key. */
    internal data class SigningPreflight(val completedAt: Long, val durationMs: Long, val error: String?) {
        fun fresh(): Boolean = SessionPolicy.freshSigningProof(completedAt, SystemClock.elapsedRealtime())
    }

    internal fun prepareSigningPreflight(): SigningPreflight {
        val started = SystemClock.elapsedRealtime()
        val error = verifyWorkerSigningKey()
        val completed = SystemClock.elapsedRealtime()
        com.example.data.logs.AppLogStore.diagnostic("startup", "LicenseClient.signingPreflight",
            if (error == null) "Consulta antecipada concluída" else "Consulta antecipada sem confirmação",
            completed - started)
        return SigningPreflight(completed, completed - started, error)
    }

    internal fun revalidateStored(
        context: Context,
        stillCurrent: () -> Boolean = { true },
        onProgress: (Int, String) -> Unit = { _, _ -> },
        signingPreflight: SigningPreflight? = null
    ): ActivationResult {
        val revision = GameSpaceSession.revision()
        val snapshot = LicenseStorage.snapshot(context)
            ?: return ActivationResult(false, "Nenhuma chave de licença foi salva neste dispositivo.")
        return activateInternal(context, snapshot.key, onProgress, signingPreflight = signingPreflight,
            stillCurrent = stillCurrent,
            onDenied = { message -> invalidateCurrentSession(context, snapshot.key, revision, message) }
        ) { grant ->
            LicenseStorage.updateGrantIfCurrent(context, snapshot, grant) {
                stillCurrent() && GameSpaceSession.revision() == revision
            }
        }
    }

    fun activate(
        context: Context,
        licenseKey: String,
        onProgress: (Int, String) -> Unit = { _, _ -> }
    ): ActivationResult {
        val cleanKey = licenseKey.trim().uppercase()
        val revision = GameSpaceSession.revision()
        val snapshot = LicenseStorage.snapshot(context)
        return activateInternal(context, cleanKey, onProgress,
            onDenied = { message ->
                // A rejected different KEY never revokes the saved one.
                if (snapshot?.key == cleanKey) invalidateCurrentSession(context, cleanKey, revision, message)
            }
        ) { grant ->
            if (GameSpaceSession.revision() != revision) false
            else if (snapshot?.key == cleanKey)
                LicenseStorage.updateGrantIfCurrent(context, snapshot, grant) {
                    GameSpaceSession.revision() == revision
                }
            else LicenseStorage.saveActivationIfCurrent(context, snapshot, cleanKey, grant)
        }
    }

    private fun activateInternal(
        context: Context,
        licenseKey: String,
        onProgress: (Int, String) -> Unit,
        signingPreflight: SigningPreflight? = null,
        stillCurrent: () -> Boolean = { true },
        onDenied: (String) -> Unit,
        updateGrant: (String) -> Boolean
    ): ActivationResult {
        val cleanKey = licenseKey.trim().uppercase()
        if (cleanKey.isBlank() || cleanKey.length > 100) return ActivationResult(false, "Informe uma chave válida.")
        val walletRevision = CreditsClient.cacheUpdates.value
        var sessionIdentity: DeviceAttestation.Identity? = null
        val validationStarted = SystemClock.elapsedRealtime()
        var phaseStarted = validationStarted
        var phase = "assinatura"
        val timing = mutableListOf<String>()
        var challengeHttp = 0
        var verifyHttp = 0
        var validationConfirmed = false
        var validationCancelled = false
        fun nextPhase(next: String) {
            val now = SystemClock.elapsedRealtime()
            timing.add("$phase=${now - phaseStarted}ms")
            phaseStarted = now
            phase = next
        }
        fun requireCurrent() {
            if (!stillCurrent()) throw java.util.concurrent.CancellationException("Validation no longer current")
        }
        return try {
            requireCurrent()
            onProgress(5, "Conferindo a configuração criptográfica do servidor")
            val prepared = signingPreflight?.takeIf { it.error == null && it.fresh() }
            val signingError = if (prepared != null) prepared.error else verifyWorkerSigningKey()
            if (prepared != null) {
                timing.add("assinaturaAntecipada=${prepared.durationMs}ms")
                com.example.data.logs.AppLogStore.diagnostic("startup",
                    "LicenseClient.signingPreflight", "Conferência de assinatura antecipada", prepared.durationMs)
            }
            if (signingError == OFFLINE_MARKER) {
                com.example.data.logs.AppLogStore.warn("license", "Validação interrompida: servidor de assinatura indisponível")
                return ActivationResult(false, OFFLINE_MESSAGE, offline = true)
            }
            if (signingError != null) {
                com.example.data.logs.AppLogStore.warn("license", "Validação interrompida: conferência da configuração de assinatura falhou")
                return ActivationResult(false, signingError, temporary =
                    signingError == LOOKUP_SERVER_ERROR_MESSAGE || signingError == LOOKUP_TIMEOUT_MESSAGE ||
                        signingError == LOOKUP_UNEXPECTED_MESSAGE)
            }
            nextPhase("identidade")
            onProgress(8, "Preparando identidade segura do dispositivo")
            val identity = DeviceAttestation.identity()
            val pair = identity.keyPair
            val publicKey = Base64.encodeToString(pair.public.encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            nextPhase("desafio")
            onProgress(22, "Solicitando desafio de segurança")
            var challengeStatus = 0
            requireCurrent()
            val challenge = postJson("/api/keys/challenge", JSONObject().put("publicKey", publicKey)) { challengeStatus = it; challengeHttp = it }
            if (SessionPolicy.temporary(challengeStatus)) {
                com.example.data.logs.AppLogStore.warn("license", "Servidor indisponível na etapa de desafio: HTTP $challengeStatus")
                return ActivationResult(false, LOOKUP_SERVER_ERROR_MESSAGE, temporary = true)
            }
            if (challengeStatus !in 200..299 || challenge.opt("success") != true) {
                com.example.data.logs.AppLogStore.warn("license", "Resposta de desafio não confirmada: HTTP $challengeStatus")
                return ActivationResult(false, "Não foi possível iniciar a validação agora. Tente novamente.", temporary = true)
            }

            nextPhase("prova")
            onProgress(36, "Confirmando identidade criptográfica")
            val challengeId = challenge.getString("challengeId")
            val nonce = challenge.getString("nonce")
            val session = DeviceAttestation.sessionIdentity(nonce).also { sessionIdentity = it }
            val sessionPublicKey = Base64.encodeToString(
                session.keyPair.public.encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            val message = "LICENSE-PROOF-V1\n$challengeId\n$nonce\n$sessionPublicKey"
            val signer = Signature.getInstance("SHA256withECDSA")
            signer.initSign(session.keyPair.private)
            signer.update(message.toByteArray(StandardCharsets.UTF_8))
            val proofSignature = derToP1363(signer.sign())
            val identityMessage = "LICENSE-IDENTITY-BIND-V1\n$challengeId\n$nonce\n$sessionPublicKey"
            val identitySigner = Signature.getInstance("SHA256withECDSA")
            identitySigner.initSign(pair.private)
            identitySigner.update(identityMessage.toByteArray(StandardCharsets.UTF_8))
            val identityProof = derToP1363(identitySigner.sign())

            nextPhase("relatório")
            onProgress(45, "Atestando hardware e integridade do aplicativo")
            val report = ClientReport.build(
                context, ClientReport.PURPOSE_ACTIVATE, cleanKey, challengeId, nonce, sessionPublicKey
            )
            val requestBody = JSONObject()
                .put("key", cleanKey)
                .put("sessionProtocol", SessionLeaseContract.VERSION)
                .put("publicKey", sessionPublicKey)
                .put("identityPublicKey", publicKey)
                .put("identityProofSignature", Base64.encodeToString(identityProof, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
                .put("challengeId", challengeId)
                .put("proofSignature", Base64.encodeToString(proofSignature, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
                .put("attestationChain", session.chain)
                .put("identityAttestationChain", identity.chain)
                .put("report", report)

            nextPhase("catálogoLocal")
            com.example.cloud.CloudUpdateCoordinator.requestFields(context, requestBody)

            // Prova de continuidade da identidade antiga. O Worker só migra o HWID
            // se ele já estiver registrado nesta mesma KEY; ela não substitui a nova atestação.
            getExistingLegacyDeviceKeyPair()?.let { legacyPair ->
                val legacyPublicKey = Base64.encodeToString(
                    legacyPair.public.encoded,
                    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                )
                val legacyMessage = "LICENSE-LEGACY-MIGRATION-V1\n$challengeId\n$nonce\n$legacyPublicKey\n$sessionPublicKey"
                val legacySigner = Signature.getInstance("SHA256withECDSA")
                legacySigner.initSign(legacyPair.private)
                legacySigner.update(legacyMessage.toByteArray(StandardCharsets.UTF_8))
                requestBody
                    .put("legacyPublicKey", legacyPublicKey)
                    .put(
                        "legacyProofSignature",
                        Base64.encodeToString(derToP1363(legacySigner.sign()), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
                    )
            }

            nextPhase("servidor")
            onProgress(54, "Validando licença e registrando dispositivo")
            var verificationStatus = 0
            requireCurrent()
            val response = postJson("/api/keys/verify", requestBody) { verificationStatus = it; verifyHttp = it }
            nextPhase("confirmaçãoLocal")
            onProgress(72, "Conferindo autorização assinada pelo servidor")
            val signedToken = response.optString("signedToken")
            if (SessionPolicy.temporary(verificationStatus)) {
                com.example.data.logs.AppLogStore.warn("license", "Servidor indisponível na etapa de verificação: HTTP $verificationStatus")
                return ActivationResult(false, LOOKUP_SERVER_ERROR_MESSAGE, temporary = true)
            }
            if (verificationStatus !in 200..299 || response.opt("valid") != true || signedToken.isBlank()) {
                val valid = response.opt("valid")
                val code = response.optString("code")
                val rejected = SessionPolicy.sessionDenied(verificationStatus, valid, code)
                val refused = SessionPolicy.verifySessionRefused(verificationStatus, valid)
                val denial = if (SessionPolicy.keyDenied(verificationStatus, valid, code))
                    "A KEY foi recusada pelo servidor. Confira a validade e a liberação."
                else if (rejected) "Sessão recusada pelo servidor. Valide a licença novamente."
                else "Não foi possível confirmar esta sessão agora. Tente novamente."
                // Generic formal /verify security refusals also close this
                // session; preserve the stored KEY and avoid a false KEY verdict.
                com.example.data.logs.AppLogStore.warn("license",
                    "Autorização não confirmada: HTTP $verificationStatus; recusa=$refused; rejeitada=$rejected")
                if (refused) onDenied(denial)
                return ActivationResult(false, denial, rejected = rejected, temporary = !refused)
            }
            val verificationError = verifyGrantError(context, signedToken)
            if (verificationError != null) {
                com.example.data.logs.AppLogStore.error("license", "A autorização recebida não passou na verificação local")
                return ActivationResult(false, verificationError)
            }
            onProgress(91, "Salvando autorização neste dispositivo")
            val payload = decodePayload(signedToken)
            val signedCommercial = CommercialDecision.fromVerifiedPayload(payload, System.currentTimeMillis())
            // Commercial state may change between signing the KEY response and
            // issuing a cloud download grant. An unsigned cloud denial can only
            // stop access and request a fresh signature, never choose an offer.
            val cloudCode = response.optJSONObject("cloud")?.optString("code")
            val commercial = if (signedCommercial.access == CommercialAccess.ACTIVE &&
                cloudCode in setOf("COMMERCIAL_ACCESS_REQUIRED", "COMMERCIAL_ACCESS_UNAVAILABLE"))
                CommercialDecision(CommercialAccess.UNAVAILABLE) else signedCommercial
            val deadline = freshGrantDeadline(payload, commercial)
                ?: run {
                    com.example.data.logs.AppLogStore.warn("license", "A autorização recebida não contém um prazo válido")
                    return ActivationResult(false, "A autorização expirou ou não contém um prazo válido.")
                }
            val offer = if (commercial.access == CommercialAccess.ACTIVE) com.example.cloud.CloudOffer.read(response.optJSONObject("cloud")) else null
            val contract = deadline.session
            if (commercial.access == CommercialAccess.ACTIVE && contract == null) {
                offer?.cacheKey?.clear()
                return ActivationResult(false,"O servidor ainda não confirmou o protocolo seguro de sessão.",temporary=true)
            }
            if (contract != null && (contract.phase != SessionLeaseContract.Phase.PROVISIONAL ||
                    offer == null || !offer.matchesSession(contract))) {
                offer?.cacheKey?.clear()
                return ActivationResult(false, "Autorização provisória incompatível com a Nuvem.")
            }
            if (payload.optString("key") != cleanKey || !updateGrant(signedToken)) {
                com.example.data.logs.AppLogStore.warn("license", "Autorização descartada: sessão mudou durante a validação")
                return ActivationResult(false, "A sessão de licença mudou durante a validação.", temporary = true)
            }
            // Do not make wallet data from a provisional response available,
            // even if a stale server response unexpectedly contains it. The
            // definitive confirmation can carry the account without another request.
            if (contract?.phase == SessionLeaseContract.Phase.PROVISIONAL) CreditsClient.clearConfirmation()
            else CreditsClient.receiveAccount(context, cleanKey, response.optJSONObject("account"), walletRevision)
            ActivationResult(true, response.optString("message", "Licença ativada com sucesso."), grant = deadline,
                cloud = offer,
                cloudKeyFingerprint = com.example.cloud.CloudUpdateCoordinator.keyFingerprint(cleanKey),
                commercialAccess = commercial.access, commercialPlanEndsAt = commercial.planEndsAt)
                .also { validationConfirmed = true }
        } catch (error: Exception) {
            validationCancelled = error is java.util.concurrent.CancellationException
            if (validationCancelled) throw error
            com.example.data.logs.AppLogStore.error("license", "stage=LicenseClient.activateInternal; Falha na etapa $phase", error)
            if (error is java.net.SocketTimeoutException) ActivationResult(false, LOOKUP_TIMEOUT_MESSAGE, temporary = true)
            else if (isNetworkError(error)) ActivationResult(false, OFFLINE_MESSAGE, offline = true)
            else if (error is java.io.IOException || error is org.json.JSONException)
                ActivationResult(false, LOOKUP_UNEXPECTED_MESSAGE, temporary = true)
            else ActivationResult(false, error.message ?: "Falha de comunicação com o servidor.")
        } finally {
            nextPhase("limpeza")
            sessionIdentity?.let(DeviceAttestation::deleteSession)
            nextPhase("fim")
            val summary = "Tempos da validação: total=${SystemClock.elapsedRealtime() - validationStarted}ms " +
                timing.joinToString(" ") + " desafioHttp=$challengeHttp verifyHttp=$verifyHttp"
            if (validationConfirmed) com.example.data.logs.AppLogStore.milestone("license", summary)
            else if (!validationCancelled) com.example.data.logs.AppLogStore.warn("license", summary)
        }
    }

    /** Decode only after Ed25519, identity, commercial entitlement and scope checks. */
    private fun verifiedNegotiatedDeadline(context: Context, key: String, offer: com.example.cloud.CloudOffer,
                                            token: String): GrantDeadline? = runCatching {
        if (verifyGrantError(context, token) != null) return null
        val payload = decodePayload(token)
        if (payload.optString("key") != key) return null
        val access = CommercialDecision.fromVerifiedPayload(payload, System.currentTimeMillis())
        if (access.access != CommercialAccess.ACTIVE) return null
        val deadline = freshGrantDeadline(payload, access) ?: return null
        val contract = deadline.session ?: return null
        if (!offer.matchesSession(contract)) return null
        deadline
    }.getOrNull()

    internal fun confirmedNegotiatedSession(context: Context, key: String, offer: com.example.cloud.CloudOffer,
                                             prior: GrantDeadline, provisionalToken: String, signedToken: String): GrantDeadline? {
        val previous = verifiedNegotiatedDeadline(context,key,offer,provisionalToken) ?: return null
        val confirmation = verifiedNegotiatedDeadline(context,key,offer,signedToken) ?: return null
        val old = prior.session ?: return null
        val candidate = previous.session ?: return null
        val final = confirmation.session ?: return null
        val sameSession = candidate.matches(old.sessionId,old.revision)
        val authenticatedRotation = old.phase == SessionLeaseContract.Phase.DEFINITIVE && offer.parentSessionId == old.sessionId
        if ((!sameSession && !authenticatedRotation) ||
            !(final.confirms(candidate) || (candidate.phase == SessionLeaseContract.Phase.DEFINITIVE && final == candidate)) || candidate.issuedAt != old.issuedAt ||
            candidate.expiresAt > old.expiresAt || prior.remainingMs() <= 0L ||
            confirmation.wallMs > prior.wallMs) return null
        // The confirmation changes phase, never the original signed interval.
        return GrantDeadline(minOf(prior.wallMs,confirmation.wallMs),minOf(prior.elapsedMs,confirmation.elapsedMs)).withSession(final)
    }

    internal fun verifiedNegotiatedRenewal(context: Context, key: String, offer: com.example.cloud.CloudOffer,
                                           prior: GrantDeadline): ActivationResult? {
        val signed = offer.sessionToken ?: return null
        val next = verifiedNegotiatedDeadline(context,key,offer,signed) ?: return null
        val previous = prior.session ?: return null
        if (next.session?.renews(previous) != true || prior.remainingMs() <= 0L) return null
        val commercial = CommercialDecision.fromVerifiedPayload(decodePayload(signed),System.currentTimeMillis())
        return ActivationResult(true,"Sessão renovada",grant=next,cloud=offer,
            cloudKeyFingerprint=com.example.cloud.CloudUpdateCoordinator.keyFingerprint(key),
            commercialAccess=commercial.access,commercialPlanEndsAt=commercial.planEndsAt,sessionRenewal=true)
    }

    internal fun createIntegrityReport(context: Context, offer: com.example.cloud.CloudOffer, token: String,
                                       kind: String, expected: String, actual: String): Pair<String,String>? = runCatching {
        if (kind !in setOf("apk_sha_mismatch","module_sha_mismatch") || expected == actual || !com.example.cloud.SHA256.matches(expected) || !com.example.cloud.SHA256.matches(actual) ||
            verifyGrantError(context,token) != null) return null
        val payload = decodePayload(token)
        val session = negotiatedSession(payload) ?: return null
        if (!offer.matchesSession(session)) return null
        val id = java.util.UUID.randomUUID().toString()
        val at = System.currentTimeMillis()
        if (at < session.issuedAt) return null
        val data = JSONObject().put("id",id).put("sessionId",session.sessionId).put("revisionId",session.revision)
            .put("occurredAt",at).put("kind",kind).put("expectedSha256",expected).put("actualSha256",actual)
        fun encode(bytes: ByteArray) = Base64.encodeToString(bytes,Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val encoded = encode(data.toString().toByteArray(Charsets.UTF_8))
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        val message = "guarly-integrity-report-v1\n$digest\n$encoded".toByteArray(Charsets.UTF_8)
        val identity = DeviceAttestation.identity().keyPair.public.encoded
        val signature = encode(com.example.cloud.CloudRequestProof.p1363(DeviceAttestation.signExistingCloudProof(message)))
        id to JSONObject().put("leaseToken",token).put("identityPublicKey",encode(identity)).put("reportPayload",encoded)
            .put("signature",signature).toString()
    }.getOrNull()

    /** An authenticated protected endpoint only requests a new signed decision. It cannot
     * declare this KEY invalid or manufacture a commercial screen from unsigned JSON. */
    internal fun requireCommercialRevalidation(context: Context, key: String, revision: Long,
                                                generation: Long,
                                                continueOpenedGame: GrantDeadline? = null): Boolean =
        LicenseStorage.invalidateCommercialGrant(context, key, revision, generation, continueOpenedGame)

    internal fun invalidateCloudSession(context: Context, key: String, revision: Long, generation: Long): Boolean {
        val invalidated = LicenseStorage.invalidateGrantForGeneration(context, key, revision, generation,
            "Sessão recusada pelo servidor. Valide a licença novamente.")
        if (invalidated) CreditsClient.clearConfirmation()
        return invalidated
    }

    internal fun renewCloudManifest(context: Context, key: String, revision: Long, generation: Long,
                                    mayRequest: () -> Boolean = { true },
                                    stillCurrent: () -> Boolean): com.example.cloud.CloudOffer {
        if (!stillCurrent() || GameSpaceSession.revision() != revision || LicenseStorage.readLicenseKey(context) != key)
            throw com.example.cloud.CloudStaleSession()
        if (!com.example.security.IntegrityGuard.isTrusted(context)) {
            invalidateIntegritySession(context)
            throw com.example.cloud.CloudStaleSession()
        }
        val identity = DeviceAttestation.identity()
        fun encoded(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val publicKey = encoded(identity.keyPair.public.encoded)
        var status = 0
        if (!mayRequest()) throw com.example.cloud.CloudStaleSession()
        val challenge = postJson("/api/credits/challenge", JSONObject().put("publicKey", publicKey)) { status = it }
        if (status !in 200..299 || challenge.opt("success") != true)
            throw com.example.cloud.CloudHttpError(status, challenge.optString("code"))
        val id = challenge.getString("challengeId")
        val nonce = challenge.getString("nonce")
        val session = DeviceAttestation.sessionIdentity(nonce)
        try {
            val sessionPublicKey = encoded(session.keyPair.public.encoded)
            fun sign(privateKey: PrivateKey, message: String): String =
                encoded(derToP1363(Signature.getInstance("SHA256withECDSA").run {
                    initSign(privateKey); update(message.toByteArray(StandardCharsets.UTF_8)); sign()
                }))
            val body = JSONObject()
                .put("key", key).put("publicKey", sessionPublicKey).put("identityPublicKey", publicKey)
                .put("identityProofSignature", sign(identity.keyPair.private, "LICENSE-IDENTITY-BIND-V1\n$id\n$nonce\n$sessionPublicKey"))
                .put("challengeId", id)
                .put("proofSignature", sign(session.keyPair.private, "LICENSE-PROOF-V1\n$id\n$nonce\n$sessionPublicKey"))
                .put("attestationChain", session.chain).put("identityAttestationChain", identity.chain)
                .put("report", ClientReport.build(context, ClientReport.PURPOSE_UPDATE, key, id, nonce, sessionPublicKey))
            com.example.cloud.CloudUpdateCoordinator.requestFields(context, body)
            if (!mayRequest()) throw com.example.cloud.CloudStaleSession()
            val response = postJson("/api/cloud-update/manifest", body) { status = it }
            if (SessionPolicy.protectedDenied(status, response.opt("success"), response.optString("code"))) {
                if (stillCurrent()) invalidateCloudSession(context, key, revision, generation)
                throw com.example.cloud.CloudStaleSession()
            }
            if (!stillCurrent() || GameSpaceSession.revision() != revision || LicenseStorage.readLicenseKey(context) != key)
                throw com.example.cloud.CloudStaleSession()
            if (status !in 200..299 || response.opt("success") != true)
                throw com.example.cloud.CloudHttpError(status, response.optString("code"))
            val cloudJson = response.optJSONObject("cloud")
            val cloudCode = cloudJson?.optString("code")
            if (cloudCode == "COMMERCIAL_ACCESS_REQUIRED" || cloudCode == "COMMERCIAL_ACCESS_UNAVAILABLE")
                throw com.example.cloud.CloudHttpError(if (cloudCode == "COMMERCIAL_ACCESS_REQUIRED") 402 else 503, cloudCode)
            return com.example.cloud.CloudOffer.read(cloudJson)
        } finally { DeviceAttestation.deleteSession(session) }
    }

    private fun verifyWorkerSigningKey(): String? {
        val base = BuildConfig.LICENSE_API_BASE_URL.trimEnd('/')
        if (base.isBlank()) return "URL do serviço de licenças não configurada."
        val connection = (URL("$base/api/system/signing-check").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = API_TIMEOUT_MS
            readTimeout = API_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val status = connection.responseCode
            if (SessionPolicy.temporary(status)) return LOOKUP_SERVER_ERROR_MESSAGE
            if (status == 404) return "Worker desatualizado: falta o endpoint de conferência da assinatura Ed25519. Atualize o Worker antes de ativar a licença."
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = BoundedJsonResponse.read(stream, BoundedJsonResponse.SMALL_BYTES)
            if (status !in 200..299) {
                return LOOKUP_UNEXPECTED_MESSAGE
            }
            val token = JSONObject(responseText).optString("signedToken")
            val parts = token.split(".")
            if (parts.size != 2) return "O Worker retornou uma prova de assinatura inválida."
            val payloadBytes = Base64.decode(parts[0], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val signatureBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val pem = BuildConfig.LICENSE_SIGNING_PUBLIC_KEY
                .replace("\\n", "\n")
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replace(Regex("\\s"), "")
            if (pem.isBlank()) return "A chave pública Ed25519 não está configurada neste APK."
            val decoded = Base64.decode(pem, Base64.DEFAULT)
            val x509 = if (decoded.size == 32) {
                byteArrayOf(
                    0x30, 0x2a, 0x30, 0x05, 0x06, 0x03,
                    0x2b, 0x65, 0x70, 0x03, 0x21, 0x00
                ) + decoded
            } else {
                if (decoded.size != 44) return "A chave pública Ed25519 deste APK tem tamanho inválido."
                decoded
            }
            val key = KeyFactory.getInstance("Ed25519", BouncyCastleProvider())
                .generatePublic(X509EncodedKeySpec(x509))
            val verifier = Signature.getInstance("Ed25519", BouncyCastleProvider())
            verifier.initVerify(key)
            verifier.update(payloadBytes)
            if (!verifier.verify(signatureBytes)) {
                return "A chave pública deste APK NÃO corresponde à chave privada do Worker. A ativação foi interrompida antes de cadastrar o dispositivo. O administrador precisa alinhar LICENSE_SIGNING_PUBLIC_KEY com KEY_SIGNING_SECRET."
            }
            val payload = JSONObject(String(payloadBytes, StandardCharsets.UTF_8))
            if (payload.optString("purpose") != "license-signing-self-check-v1") {
                return "A prova de assinatura do Worker não corresponde ao protocolo esperado."
            }
            null
        } catch (error: Exception) {
            if (error is java.net.SocketTimeoutException) LOOKUP_TIMEOUT_MESSAGE
            else if (isNetworkError(error)) OFFLINE_MARKER
            else if (error is java.io.IOException || error is org.json.JSONException) LOOKUP_UNEXPECTED_MESSAGE
            else "Falha ao conferir a assinatura do Worker: ${error.message ?: "erro criptográfico"}."
        } finally {
            connection.disconnect()
        }
    }

    internal fun apkSha256(context: Context): String {
        val apk = java.io.File(context.applicationInfo.sourceDir)
        val digest = MessageDigest.getInstance("SHA-256")
        apk.inputStream().buffered().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun getOrCreateDeviceKeyPair(): KeyPair = DeviceAttestation.identity().keyPair

    private fun getExistingLegacyDeviceKeyPair(): KeyPair? {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!store.containsAlias(DEVICE_KEY_ALIAS)) return null
        val certificate = store.getCertificate(DEVICE_KEY_ALIAS) ?: return null
        val privateKey = store.getKey(DEVICE_KEY_ALIAS, null) as? PrivateKey ?: return null
        return KeyPair(certificate.publicKey, privateKey)
    }

    private fun deviceId(context: Context): String {
        val publicKey = getOrCreateDeviceKeyPair().public.encoded
        val digest = MessageDigest.getInstance("SHA-256").digest(publicKey)
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun verifyGrantError(context: Context, token: String): String? {
        return try {
            val parts = token.split(".")
            if (parts.size != 2) return "O servidor retornou um token de autorização malformado."
            val payloadBytes = Base64.decode(parts[0], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val signatureBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            val pem = BuildConfig.LICENSE_SIGNING_PUBLIC_KEY
                .replace("\\n", "\n")
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replace(Regex("\\s"), "")
            if (pem.isBlank()) return "A chave pública de assinatura não foi configurada neste APK."
            val decodedPublicKey = Base64.decode(pem, Base64.DEFAULT)
            val x509PublicKey = if (decodedPublicKey.size == 32) {
                byteArrayOf(
                    0x30, 0x2a, 0x30, 0x05, 0x06, 0x03,
                    0x2b, 0x65, 0x70, 0x03, 0x21, 0x00
                ) + decodedPublicKey
            } else {
                if (decodedPublicKey.size != 44) {
                    return "A chave pública Ed25519 deste APK possui tamanho inválido."
                }
                decodedPublicKey
            }
            val provider = BouncyCastleProvider()
            val verificationKey = KeyFactory.getInstance("Ed25519", provider)
                .generatePublic(X509EncodedKeySpec(x509PublicKey))
            val verifier = Signature.getInstance("Ed25519", provider)
            verifier.initVerify(verificationKey)
            verifier.update(payloadBytes)
            if (!verifier.verify(signatureBytes)) {
                return "O servidor aceitou a chave e registrou o dispositivo, mas a assinatura de autorização não corresponde à chave pública deste APK. O administrador precisa conferir a configuração Ed25519 do Worker."
            }

            val payload = JSONObject(String(payloadBytes, StandardCharsets.UTF_8))
            if (payload.optInt("version") != 2 || !payload.optBoolean("authorized")) {
                return "O servidor assinou uma autorização em formato incompatível com este APK."
            }
            negotiatedSession(payload) // Reject unknown or malformed negotiated signed fields.
            if (payload.optString("deviceId") != deviceId(context)) {
                return "A autorização recebida pertence a outro dispositivo. Nenhum acesso foi liberado."
            }
            if (!grantNotExpired(token)) {
                return "A autorização recebida já expirou ou contém uma data de validade inválida."
            }
            null
        } catch (error: Exception) {
            "Não foi possível verificar a autorização assinada pelo servidor: ${error.message ?: "erro criptográfico"}."
        }
    }

    private fun grantNotExpired(token: String): Boolean = runCatching {
        grantExpiryMs(decodePayload(token)) > System.currentTimeMillis()
    }.getOrDefault(false)

    private fun grantExpiryMs(payload: JSONObject): Long {
        val expiry = payload.optString("expiresAt")
        if (expiry.isBlank()) return 0L
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return parser.parse(expiry)?.time ?: 0L
    }

    private fun decodePayload(token: String): JSONObject {
        val bytes = Base64.decode(token.substringBefore("."), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return JSONObject(String(bytes, StandardCharsets.UTF_8))
    }

    private fun postJson(path: String, body: JSONObject, onStatus: ((Int) -> Unit)? = null): JSONObject {
        val base = BuildConfig.LICENSE_API_BASE_URL.trimEnd('/')
        if (base.isBlank()) throw IllegalStateException("URL do serviço de licenças não configurada.")
        val endpoint = URL("$base$path")
        require(endpoint.protocol == "https") { "A API de licenças exige HTTPS." }
        val connection = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = API_TIMEOUT_MS
            readTimeout = API_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
            val status = connection.responseCode
            onStatus?.invoke(status)
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = BoundedJsonResponse.read(stream, if (status in 200..299) BoundedJsonResponse.NORMAL_BYTES else BoundedJsonResponse.SMALL_BYTES)
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private fun derToP1363(der: ByteArray): ByteArray {
        if (der.size == 64) return der
        var offset = 0
        require(der[offset++].toInt() == 0x30) { "Assinatura ECDSA inválida." }
        val sequenceLength = der[offset++].toInt() and 0xff
        require(sequenceLength == der.size - offset) { "Assinatura ECDSA inválida." }
        fun readInteger(): ByteArray {
            require(der[offset++].toInt() == 0x02) { "Assinatura ECDSA inválida." }
            val length = der[offset++].toInt() and 0xff
            val value = der.copyOfRange(offset, offset + length)
            offset += length
            return value.dropWhile { it == 0.toByte() }.toByteArray()
        }
        val r = readInteger()
        val s = readInteger()
        require(r.size <= 32 && s.size <= 32) { "Assinatura ECDSA inválida." }
        return ByteArray(64).also {
            System.arraycopy(r, 0, it, 32 - r.size, r.size)
            System.arraycopy(s, 0, it, 64 - s.size, s.size)
        }
    }
}

