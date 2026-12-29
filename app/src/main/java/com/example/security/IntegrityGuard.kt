package com.example.security

import android.content.Context
import android.os.Process
import com.example.BuildConfig
import com.example.data.logs.AppLogStore
import com.example.license.LicenseClient
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Validação em camadas executada antes de inicializar a interface e reavaliada durante a sessão.
 * Debug builds continuam disponíveis para desenvolvimento.
 *
 * O resultado local nunca autoriza nada sozinho: o Worker confere atestação de hardware, certificado e
 * SHA-256 do APK. Esta classe impede o uso local quando algo está errado e entrega evidências ao Worker.
 */
object IntegrityGuard {
    /** Resumo que segue (cifrado) no relatório ao Worker. */
    class Evidence internal constructor(
        val trusted: Boolean,
        val nativeFlags: Int,
        val hooked: Boolean,
        internal val decision: IntegrityDecision
    )

    @Volatile
    private var compromised = false
    private val closing = AtomicBoolean(false)

    fun isTrusted(context: Context): Boolean = recheckAndEnforce(context)

    fun recheckAndEnforce(context: Context): Boolean = evaluate(context).trusted

    /**
     * Ponto único usado pelo gate de entrada, revalidação da sessão e relatório.
     * Não altera os indicadores enviados ao Worker, nem concede acesso local.
     */
    fun evaluate(context: Context): Evidence {
        if (BuildConfig.DEBUG) return Evidence(true, 0, false, IntegrityPolicy.allowed)
        if (closing.get()) return closingEvidence()

        val evidence = runCatching { inspect(context) }.getOrElse {
            AppLogStore.error("integrity", "Avaliação de integridade não concluída: ${it.javaClass.simpleName}")
            Evidence(false, VirtualizationDetector.FLAG_CHECK_UNAVAILABLE, compromised, IntegrityPolicy.unavailable)
        }
        if (!evidence.trusted) {
            // A platform feature query may have been unavailable at attach.
            // Recheck the public compatibility policy before diagnostic/report
            // handling. A native rejection itself supplies no platform proof.
            DeviceCompatibility.closeUnsupportedRelease(context)
            when (evidence.decision.disposition) {
                IntegrityDisposition.CLOSE -> closeConfirmed(context, evidence.decision.reason)
                IntegrityDisposition.BLOCK_DIAGNOSTIC -> AppLogStore.error(
                    "integrity", "Acesso bloqueado: ${evidence.decision.reason.diagnostic}"
                )
                IntegrityDisposition.ALLOW -> Unit
            }
        }
        return if (closing.get() && evidence.trusted) closingEvidence() else evidence
    }

    private fun closingEvidence() = Evidence(
        false, VirtualizationDetector.FLAG_CHECK_UNAVAILABLE, compromised, IntegrityPolicy.unavailable
    )

    private fun inspect(context: Context): Evidence {
        val signature = runCatching { SignatureVerifier.assess(context) }.getOrDefault(SignatureStatus.UNAVAILABLE)
        val debugging = runCatching { DebugDetector.isDebugging(context) }.getOrNull()
        val hookStatus = DebugDetector.hookStatus()
        val hooked = hookStatus == true
        val hookUnavailable = hookStatus == null
        val environmentFlags = VirtualizationDetector.flags(context)
        val environmentUnavailable =
            environmentFlags and VirtualizationDetector.FLAG_CHECK_UNAVAILABLE != 0
        // Artefato de root não trava o app localmente: o bit segue no relatório e o Worker decide por KEY
        // (permissão do admin). Os demais indícios de ambiente continuam bloqueando.
        val environmentViolation = environmentFlags and
            (VirtualizationDetector.FLAG_CHECK_UNAVAILABLE or VirtualizationDetector.ROOT_ARTIFACT).inv() != 0

        // Uma falha de leitura do certificado não é um certificado divergente.
        // Não registrar essa indisponibilidade como assinatura alterada no JNI.
        // A autorização local continua fechada nesse caso.
        val native = if (signature == SignatureStatus.UNAVAILABLE) {
            NativeGuard.Result(false, NativeGuard.FLAG_UNAVAILABLE, false)
        } else {
            runCatching { NativeGuard.evaluate(signature == SignatureStatus.VALID) }
                .getOrDefault(NativeGuard.Result(false, NativeGuard.FLAG_UNAVAILABLE, false))
        }

        // Native compatibility is an independent typed refusal, not a guess
        // based on a generic integrity failure. Do not log or contact the server
        // on a confirmed unsupported platform; close the app process itself.
        if (native.available && !native.forged)
            DeviceCompatibility.closeNativeUnsupportedRelease(NativeGuard.platformCompatibility())

        // Só evidências conclusivas ficam travadas durante o processo.
        // Falhas de inspeção continuam bloqueando a autorização, mas permitem nova tentativa.
        if (hooked || native.forged) compromised = true

        val decision = IntegrityPolicy.decide(
            IntegrityPolicy.Checks(
                signature = signature,
                debugging = debugging,
                hooked = hookStatus,
                compromised = compromised,
                environmentUnavailable = environmentUnavailable,
                environmentViolation = environmentViolation,
                confirmedInstallationMismatch = VirtualizationDetector.confirmedInstallationMismatch(environmentFlags),
                nativeTrusted = native.trusted,
                nativeAvailable = native.available,
                confirmedAppCodeMismatch = native.confirmedAppCodeMismatch
            )
        )

        val nativeFlags = if (native.flags == NativeGuard.FLAG_UNAVAILABLE) 1 shl 15 else native.flags
        val unavailableFlag = if (hookUnavailable || debugging == null) VirtualizationDetector.FLAG_CHECK_UNAVAILABLE else 0
        return Evidence(
            decision.trusted,
            nativeFlags or environmentFlags or unavailableFlag,
            hooked || compromised,
            decision
        )
    }

    /**
     * Restaura a saída do próprio app (sem executar comandos externos). A sessão
     * é invalidada antes de encerrar. A gravação do log tem orçamento curto;
     * não se espera rede ou trabalho em andamento para fechar.
     */
    private fun closeConfirmed(context: Context, reason: IntegrityReason) {
        if (!closing.compareAndSet(false, true)) return
        AppLogStore.critical("integrity", "Encerrando o aplicativo: ${reason.diagnostic}")
        try {
            LicenseClient.invalidateIntegritySession(context.applicationContext)
        } catch (failure: Exception) {
            AppLogStore.error("integrity", "Falha ao invalidar sessão no encerramento", failure)
        } finally {
            try {
                AppLogStore.flush(250L)
            } finally {
                Process.killProcess(Process.myPid())
            }
        }
    }
}
