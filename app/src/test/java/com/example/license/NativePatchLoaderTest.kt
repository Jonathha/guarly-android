package com.example.license

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class NativePatchLoaderTest {
    private val verified = File("verified-key-ui.so")

    private class Calls {
        val trace = mutableListOf<String>()
    }

    private fun load(
        calls: Calls,
        candidate: () -> File? = { null },
        patchLoad: () -> Unit = {},
        embeddedLoad: () -> Unit = {},
        probeResult: (Boolean) -> Boolean = { true },
        report: () -> Unit = {},
        reject: () -> Unit = {}
    ): NativePatchLoader.Result = NativePatchLoader.loadOnce(
        select = { calls.trace += "select"; candidate() },
        loadPatch = { calls.trace += "patch"; patchLoad() },
        loadInstalled = { calls.trace += "embedded"; embeddedLoad() },
        probe = { patched -> calls.trace += "probe:$patched"; probeResult(patched) },
        reportLoaded = { calls.trace += "reported"; report() },
        reject = { calls.trace += "rejected"; reject() },
        warn = { calls.trace += "warn" }
    )

    @Test fun freshInstallWithNoPatchUsesExistingLibrary() {
        val c = Calls()
        assertEquals(NativePatchLoader.Result(true, null), load(c))
        assertEquals(listOf("select", "embedded", "probe:false"), c.trace)
    }

    @Test fun unavailableVerifiedSelectionDoesNotLoadUntrustedFile() {
        val c = Calls()
        assertEquals(NativePatchLoader.Result(true, null), load(c, candidate = { error("unavailable") }))
        assertEquals(listOf("select", "warn", "embedded", "probe:false"), c.trace)
    }

    @Test fun correctedLibraryLoadsAndProbesOnceWithoutMappingInstalledCopy() {
        val c = Calls()
        val result = load(c, candidate = { verified }, probeResult = { assertTrue(it); true })
        assertEquals(NativePatchLoader.Result(true, verified), result)
        assertEquals(listOf("select", "patch", "probe:true", "reported"), c.trace)
    }

    @Test fun noSecondNativeLoadAfterDynamicLinkerFailure() {
        val c = Calls()
        val result = load(c, candidate = { verified }, patchLoad = { throw UnsatisfiedLinkError() })
        assertEquals(NativePatchLoader.Result(false, null), result)
        assertEquals(listOf("select", "patch", "warn", "rejected"), c.trace)
    }

    @Test fun failedJniSmokeRejectsWholeTrialGeneration() {
        val c = Calls()
        val result = load(c, candidate = { verified }, probeResult = { false })
        assertEquals(NativePatchLoader.Result(false, null), result)
        assertEquals(listOf("select", "patch", "probe:true", "rejected"), c.trace)
    }

    @Test fun thrownJniMethodAlsoRejectsWithoutDoubleMapping() {
        val c = Calls()
        val result = load(c, candidate = { verified }, probeResult = { throw UnsatisfiedLinkError() })
        assertEquals(NativePatchLoader.Result(false, null), result)
        assertEquals(listOf("select", "patch", "probe:true", "warn", "rejected"), c.trace)
    }

    @Test fun installedLoadFailureRetainsExistingComposeFallback() {
        val c = Calls()
        val result = load(c, embeddedLoad = { throw UnsatisfiedLinkError() })
        assertEquals(NativePatchLoader.Result(false, null), result)
        assertEquals(listOf("select", "embedded", "warn"), c.trace)
    }

    @Test fun reportingErrorCannotDisableVerifiedRenderer() {
        val c = Calls()
        assertEquals(NativePatchLoader.Result(true, verified), load(c, candidate = { verified },
            report = { error("storage") }))
        assertEquals(listOf("select", "patch", "probe:true", "reported", "warn"), c.trace)
    }
}
