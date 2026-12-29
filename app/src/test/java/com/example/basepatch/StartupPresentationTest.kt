package com.example.basepatch

import android.app.Application
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StartupPresentationTest {
    private fun baselineBytes() = RuntimeEnvironment.getApplication().assets.open(StartupPresentation.ASSET).use { it.readBytes() }
    private fun baselineText() = baselineBytes().toString(Charsets.US_ASCII)

    @Test fun packagedBaselineExactlyMatchesExistingVisualDefaults() {
        val p = StartupPresentation.parse(baselineBytes())
        assertEquals(listOf(420,16,140,90,90), listOf(p.updateWidthDp,p.updateButtonRadiusDp,p.updateFadeInMs,p.updateFadeOutMs,p.updateFadeDelayMs))
        assertEquals(listOf(420,26,220,220), listOf(p.cloudWidthDp,p.cloudCardRadiusDp,p.cloudProgressMs,p.cloudEntranceMs))
        assertEquals(listOf(14,52,2000,900), listOf(p.sessionButtonRadiusDp,p.sessionButtonHeightDp,p.offlinePulseMs,p.offlineWaitingMs))
        assertEquals(listOf(420,180,120), listOf(p.neutralWidthDp,p.neutralShowFadeMs,p.neutralHideFadeMs))
        assertEquals(listOf(560,13,108,72,14,52,240,150), listOf(p.accessMaxWidthDp,p.accessCardRadiusDp,p.accessNormalCardHeightDp,p.accessCompactCardHeightDp,p.accessButtonRadiusDp,p.accessButtonHeightDp,p.accessEntranceMs,p.accessSelectionMs))
        assertEquals(listOf(420,280,26,14,52,220,160), listOf(p.keyWidthDp,p.keyPhaseFadeMs,p.keyCardRadiusDp,p.keyButtonRadiusDp,
            p.keyButtonHeightDp,p.keyErrorEnterMs,p.keyErrorExitMs))
    }

    @Test fun typedPatchAcceptsBoundaryValuesWithoutChangingOtherFields() {
        val changed = baselineText()
            .replace("\"updateWidthDp\": 420", "\"updateWidthDp\": 560")
            .replace("\"updateFadeDelayMs\": 90", "\"updateFadeDelayMs\": 0")
            .replace("\"sessionButtonHeightDp\": 52", "\"sessionButtonHeightDp\": 48")
            .replace("\"cloudCardRadiusDp\": 26", "\"cloudCardRadiusDp\": 14")
            .replace("\"accessCardRadiusDp\": 13", "\"accessCardRadiusDp\": 20")
        val p = StartupPresentation.read(changed.byteInputStream())
        assertEquals(560,p.updateWidthDp)
        assertEquals(0,p.updateFadeDelayMs)
        assertEquals(48,p.sessionButtonHeightDp)
        assertEquals(14,p.cloudCardRadiusDp)
        assertEquals(220,p.cloudProgressMs)
        assertEquals(420,p.keyWidthDp)
        assertEquals(20,p.accessCardRadiusDp)
        assertEquals(108,p.accessNormalCardHeightDp)
    }

    @Test fun rejectsMalformedDuplicateUnknownAndOutOfRangeValues() {
        val text = baselineText()
        val originals = "\"updateWidthDp\": 420"
        val malformed = listOf(
            text.replace(originals, "\"updateWidthDp\": 359"),
            text.replace(originals, "\"updateWidthDp\": 561"),
            text.replace(originals, "\"updateWidthDp\": -420"),
            text.replace(originals, "\"updateWidthDp\": 0420"),
            text.replace(originals, "\"updateWidthDp\": 420.0"),
            text.replace(originals, "\"updateWidthDp\": 42e1"),
            text.replace(originals, "\"updateWidthDp\": +420"),
            text.replace(originals, "\"updateWidthDp\": \"420\""),
            text.replace(originals, "\"updateWidthDp\": true"),
            text.replace(originals, "\"updateWidthDp\": null"),
            text.replace(originals, "\"updateWidthDp\": 99999999999999999"),
            text.replace(originals, "\"updateWidthDp\": 420, \"updateWidthDp\": 420"),
            text.replace(originals, "\"unregisteredPermission\": 420"),
            text.replace(originals, "\"updateWidth\\u0044p\": 420"),
            text.replace(originals, "updateWidthDp: 420"),
            text.replace(originals, "/* style */ $originals"),
            text.replace(originals, "\"updateWídthDp\": 420"),
            text.replace("\"schema\": 2,", ""),
            text.replace("\"schema\": 2", "\"schema\": 1"),
            text.replace("\"schema\": 2", "\"schema\": 3"),
            text.replace("\"accessButtonHeightDp\": 52", "\"accessButtonHeightDp\": 47"),
            text.replace("\"accessSelectionMs\": 150", "\"accessSelectionMs\": 301"),
            text.replace("\"accessMaxWidthDp\": 560,", ""),
            text.trimEnd().dropLast(1) + ",}",
            text + "[]",
            "[$text]",
            "{}"
        )
        malformed.forEach { candidate ->
            assertThrows("Invalid presentation accepted: $candidate", IllegalArgumentException::class.java) {
                StartupPresentation.parse(candidate.toByteArray())
            }
        }
    }

    @Test fun previousSchemaRetainsApprovedAccessVisualDefaults() {
        val old = org.json.JSONObject(baselineText())
        old.put("schema",1)
        val keys = old.keys().asSequence().filter { it.startsWith("access") }.toList()
        keys.forEach { old.remove(it) }
        val parsed = StartupPresentation.parse(old.toString().toByteArray())
        assertEquals(560, parsed.accessMaxWidthDp)
        assertEquals(72, parsed.accessCompactCardHeightDp)
        assertEquals(150, parsed.accessSelectionMs)
        old.put("accessSelectionMs",150)
        assertThrows(IllegalArgumentException::class.java) { StartupPresentation.parse(old.toString().toByteArray()) }
    }

    @Test fun rejectsOversizedAndTruncatedInputBeforeUse() {
        assertThrows(IllegalArgumentException::class.java) {
            StartupPresentation.read((baselineText() + " ".repeat(8192)).byteInputStream())
        }
        assertThrows(IllegalArgumentException::class.java) {
            StartupPresentation.read(baselineText().dropLast(5).byteInputStream())
        }
    }
}
