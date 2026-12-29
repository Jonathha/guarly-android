package com.example.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class IntegrityPolicyTest {
    private val clean = IntegrityPolicy.Checks(
        signature = SignatureStatus.VALID,
        debugging = false,
        hooked = false,
        compromised = false,
        environmentUnavailable = false,
        environmentViolation = false,
        confirmedInstallationMismatch = false,
        nativeTrusted = true,
        nativeAvailable = true,
        confirmedAppCodeMismatch = false
    )

    @Test fun cleanReleaseIsAllowed() {
        assertEquals(IntegrityDisposition.ALLOW, IntegrityPolicy.decide(clean).disposition)
    }

    @Test fun verifiedCertificateMismatchCloses() {
        val result = IntegrityPolicy.decide(clean.copy(signature = SignatureStatus.MISMATCH))
        assertEquals(IntegrityDisposition.CLOSE, result.disposition)
        assertEquals(IntegrityReason.SIGNATURE_MISMATCH, result.reason)
        assertFalse(result.trusted)
    }

    @Test fun unavailableCertificateStaysBlockedWithDiagnostic() {
        val result = IntegrityPolicy.decide(clean.copy(signature = SignatureStatus.UNAVAILABLE, nativeTrusted = false))
        assertEquals(IntegrityDisposition.BLOCK_DIAGNOSTIC, result.disposition)
        assertEquals(IntegrityReason.SIGNATURE_UNAVAILABLE, result.reason)
    }

    @Test fun identityContradictionClosesButAmbiguousEnvironmentDoesNot() {
        val confirmed = clean.copy(environmentViolation = true, confirmedInstallationMismatch = true)
        assertEquals(IntegrityDisposition.CLOSE, IntegrityPolicy.decide(confirmed).disposition)
        assertEquals(IntegrityDisposition.BLOCK_DIAGNOSTIC, IntegrityPolicy.decide(
            confirmed.copy(confirmedInstallationMismatch = false)).disposition)
        assertEquals(IntegrityDisposition.BLOCK_DIAGNOSTIC, IntegrityPolicy.decide(
            confirmed.copy(environmentUnavailable = true)).disposition)
    }

    @Test fun existingAppCodeMismatchClosesButUnreadableNativeStateDoesNot() {
        val mismatch = clean.copy(nativeTrusted = false, confirmedAppCodeMismatch = true)
        assertEquals(IntegrityDisposition.CLOSE, IntegrityPolicy.decide(mismatch).disposition)
        assertEquals(IntegrityDisposition.BLOCK_DIAGNOSTIC, IntegrityPolicy.decide(
            mismatch.copy(nativeAvailable = false)).disposition)
        assertEquals(IntegrityDisposition.BLOCK_DIAGNOSTIC, IntegrityPolicy.decide(
            mismatch.copy(confirmedAppCodeMismatch = false)).disposition)
    }

    @Test fun allOtherExistingDenialsRemainFailClosed() {
        listOf(
            clean.copy(debugging = true),
            clean.copy(debugging = null),
            clean.copy(hooked = true),
            clean.copy(hooked = null),
            clean.copy(compromised = true),
            clean.copy(environmentUnavailable = true),
            clean.copy(environmentViolation = true),
            clean.copy(nativeTrusted = false),
            clean.copy(nativeAvailable = false)
        ).forEach { checks ->
            val result = IntegrityPolicy.decide(checks)
            assertEquals(IntegrityDisposition.BLOCK_DIAGNOSTIC, result.disposition)
            assertFalse(result.trusted)
        }
    }

    @Test fun onlyExistingIdentitySignalsAreClassifiedAsConfirmedMismatch() {
        assertTrue(VirtualizationDetector.confirmedInstallationMismatch(1 shl 16))
        assertTrue(VirtualizationDetector.confirmedInstallationMismatch(1 shl 17))
        assertFalse(VirtualizationDetector.confirmedInstallationMismatch(1 shl 20))
        assertFalse(VirtualizationDetector.confirmedInstallationMismatch(VirtualizationDetector.ROOT_ARTIFACT))
        assertFalse(VirtualizationDetector.confirmedInstallationMismatch(
            (1 shl 16) or VirtualizationDetector.FLAG_CHECK_UNAVAILABLE))
    }

    @Test fun nativeUnavailableNeverClaimsCodeMismatch() {
        val native = NativeGuard.Result(false, NativeGuard.FLAG_UNAVAILABLE, false)
        assertFalse(native.available)
        assertFalse(native.confirmedAppCodeMismatch)
        assertTrue(NativeGuard.Result(false, 1 shl 8, false).confirmedAppCodeMismatch)
        assertFalse(NativeGuard.Result(false, 1 shl 12, false).confirmedAppCodeMismatch)
    }

    @Test fun signatureReadAndComparisonHaveDistinctResults() {
        val certificate = "fixture-de-certificate".toByteArray()
        val expected = MessageDigest.getInstance("SHA-256").digest(certificate)
            .joinToString(":") { "%02X".format(it) }
        val otherCertificate = "outro-certificado-fixture".toByteArray()
        assertEquals(SignatureStatus.VALID, SignatureVerifier.assessInstalled(expected, listOf(certificate)))
        assertEquals(SignatureStatus.MISMATCH, SignatureVerifier.assessInstalled(expected, listOf(otherCertificate)))
        assertEquals(SignatureStatus.UNAVAILABLE, SignatureVerifier.assessInstalled(expected, emptyList()))
        assertEquals(SignatureStatus.UNAVAILABLE, SignatureVerifier.assessInstalled(expected, listOf(ByteArray(0))))
        assertEquals(SignatureStatus.VALID, SignatureVerifier.assessInstalled(expected, listOf(ByteArray(0), certificate)))
        assertEquals(SignatureStatus.UNAVAILABLE, SignatureVerifier.assessInstalled("", listOf(certificate)))
    }

    /** A distinção visual nunca transforma uma recusa antiga em aceitação. */
    @Test fun compareCompleteKnownDecisionMatrix() {
        for (signature in SignatureStatus.values()) {
            for (debug in listOf(false, true, null)) for (hook in listOf(false, true, null)) {
                for (latched in listOf(false, true)) for (unavailable in listOf(false, true)) {
                    for (violation in listOf(false, true)) for (native in listOf(false, true)) {
                        val result = IntegrityPolicy.decide(clean.copy(
                            signature = signature, debugging = debug, hooked = hook,
                            compromised = latched, environmentUnavailable = unavailable,
                            environmentViolation = violation, nativeTrusted = native
                        ))
                        val expected = signature == SignatureStatus.VALID && debug == false &&
                            hook == false && !latched && !unavailable && !violation && native
                        assertEquals(expected, result.trusted)
                    }
                }
            }
        }
    }
}
