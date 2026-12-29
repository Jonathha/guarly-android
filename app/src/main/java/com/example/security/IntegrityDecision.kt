package com.example.security

/**
 * Classifica exclusivamente o resultado das verificações que já existem.
 * Uma recusa é sempre fail-closed; a diferença é a apresentação do erro.
 * Falha técnica ou um indicador estrutural ambíguo não prova adulteração.
 */
internal enum class SignatureStatus { VALID, MISMATCH, UNAVAILABLE }

internal enum class IntegrityDisposition {
    ALLOW, BLOCK_DIAGNOSTIC, CLOSE
}

internal enum class IntegrityReason(val diagnostic: String) {
    CONFIRMED("Integridade confirmada"),
    SIGNATURE_MISMATCH("Certificado da instalação incompatível com a versão oficial"),
    SIGNATURE_UNAVAILABLE("Não foi possível conferir o certificado da instalação"),
    INSTALLATION_IDENTITY_MISMATCH("Identidade do aplicativo incompatível com a instalação"),
    ENVIRONMENT_REJECTED("Ambiente da instalação não confirmado"),
    ENVIRONMENT_UNAVAILABLE("Não foi possível conferir o ambiente da instalação"),
    APP_CODE_MISMATCH("Integridade do código da instalação não confirmada"),
    DEBUGGING_REJECTED("Verificação local de depuração recusada"),
    HOOK_REJECTED("Verificação local de integridade recusada"),
    NATIVE_REJECTED("Verificação nativa de integridade recusada"),
    INSPECTION_UNAVAILABLE("Uma verificação local de integridade está indisponível")
}

internal data class IntegrityDecision(
    val disposition: IntegrityDisposition,
    val reason: IntegrityReason
) {
    val trusted: Boolean get() = disposition == IntegrityDisposition.ALLOW
}

internal object IntegrityPolicy {
    data class Checks(
        val signature: SignatureStatus,
        val debugging: Boolean?,
        val hooked: Boolean?,
        val compromised: Boolean,
        val environmentUnavailable: Boolean,
        val environmentViolation: Boolean,
        val confirmedInstallationMismatch: Boolean,
        val nativeTrusted: Boolean,
        val nativeAvailable: Boolean,
        val confirmedAppCodeMismatch: Boolean
    )

    val allowed = IntegrityDecision(IntegrityDisposition.ALLOW, IntegrityReason.CONFIRMED)
    val unavailable = block(IntegrityReason.INSPECTION_UNAVAILABLE)

    private fun block(reason: IntegrityReason) =
        IntegrityDecision(IntegrityDisposition.BLOCK_DIAGNOSTIC, reason)

    private fun close(reason: IntegrityReason) =
        IntegrityDecision(IntegrityDisposition.CLOSE, reason)

    fun decide(c: Checks): IntegrityDecision {
        // Apenas contradições verificadas do código ou identidade da instalação
        // justificam encerrar o processo. A indisponibilidade não é adulteração.
        if (c.signature == SignatureStatus.MISMATCH) return close(IntegrityReason.SIGNATURE_MISMATCH)
        if (!c.environmentUnavailable && c.environmentViolation && c.confirmedInstallationMismatch) {
            return close(IntegrityReason.INSTALLATION_IDENTITY_MISMATCH)
        }
        if (c.nativeAvailable && !c.nativeTrusted && c.confirmedAppCodeMismatch) {
            return close(IntegrityReason.APP_CODE_MISMATCH)
        }

        if (c.signature != SignatureStatus.VALID) return block(IntegrityReason.SIGNATURE_UNAVAILABLE)
        if (c.debugging == true) return block(IntegrityReason.DEBUGGING_REJECTED)
        if (c.hooked == true || c.compromised) return block(IntegrityReason.HOOK_REJECTED)
        if (c.environmentUnavailable) return block(IntegrityReason.ENVIRONMENT_UNAVAILABLE)
        if (c.environmentViolation) return block(IntegrityReason.ENVIRONMENT_REJECTED)
        if (c.debugging == null || c.hooked == null || !c.nativeAvailable) return unavailable
        if (!c.nativeTrusted) return block(IntegrityReason.NATIVE_REJECTED)
        return allowed
    }
}
