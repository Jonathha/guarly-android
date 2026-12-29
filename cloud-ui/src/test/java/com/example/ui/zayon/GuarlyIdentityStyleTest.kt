package com.example.ui.zayon

import org.junit.Assert.*
import org.junit.Test

class GuarlyIdentityStyleTest {
    @Test fun brandDefaultsHaveNoUnverifiedAchievements() {
        val initial = GuarlyIdentityProgress()
        assertEquals(0xFF80DAEF.toInt(), initial.style.accent)
        assertNull(initial.style.medal)
        assertTrue(initial.unlocked.isEmpty())
    }

    @Test fun achievementsAndSelectionAreIndependentFromDecoration() {
        val initial = GuarlyIdentityProgress()
        assertEquals(initial, initial.selectMedal(IdentityMedal.FIRST_BOOST))
        val first = initial.award(IdentityMedal.FIRST_BOOST)
        assertEquals(first, first.award(IdentityMedal.FIRST_BOOST))
        val draft = GuarlyIdentityStyle(IdentityColor.LAVENDER, IdentityAvatar.ORBIT,
            IdentityFrame.ORBIT, IdentityMedal.TOUCH_TEST)
        val saved = first.saveIdentity(draft)
        assertEquals(IdentityMedal.FIRST_BOOST, saved.style.medal)
        assertEquals(setOf(IdentityMedal.FIRST_BOOST, IdentityMedal.IDENTITY_CREATED), saved.unlocked)
        assertEquals(IdentityColor.LAVENDER, saved.style.color)
        assertEquals(IdentityAvatar.ORBIT, saved.style.avatar)
        assertEquals(IdentityFrame.ORBIT, saved.style.frame)
        val test = saved.award(IdentityMedal.TOUCH_TEST)
        assertEquals(IdentityMedal.FIRST_BOOST, test.style.medal)
        assertEquals(IdentityMedal.TOUCH_TEST, test.selectMedal(IdentityMedal.TOUCH_TEST).style.medal)
    }

    @Test fun savingDefaultIdentityIsALegitimateMilestone() {
        val saved = GuarlyIdentityProgress().saveIdentity(GuarlyIdentityStyle())
        assertEquals(setOf(IdentityMedal.IDENTITY_CREATED), saved.unlocked)
        assertEquals(IdentityMedal.IDENTITY_CREATED, saved.style.medal)
    }

    @Test fun malformedLegacyOrNewPreferencesNeverCrashOrGrantMedals() {
        val decoded = GuarlyIdentityCodec.decode(mapOf(
            "color" to -1, "avatar" to "COOL", "frame" to "CIRCLE",
            "medal" to "FIRST_BOOST", "unlocked" to setOf("NOT_REAL", 1)))
        assertEquals(GuarlyIdentityProgress(), decoded)
        val withOne = GuarlyIdentityCodec.decode(mapOf(
            "medal" to "FIRST_BOOST", "unlocked" to setOf("TOUCH_TEST")))
        assertEquals(IdentityMedal.TOUCH_TEST, withOne.style.medal)
        assertEquals(setOf(IdentityMedal.TOUCH_TEST), withOne.unlocked)
        assertEquals(IdentityColor.AMBER, GuarlyIdentityCodec.fromLegacy(mapOf("palette" to 2)).style.color)
        assertEquals(IdentityColor.CYAN, GuarlyIdentityCodec.fromLegacy(mapOf("palette" to 999)).style.color)
    }

    @Test fun codecRoundTripsAllSupportedOptionsAndMedals() {
        for (color in IdentityColor.entries) for (avatar in IdentityAvatar.entries)
            for (frame in IdentityFrame.entries) for (medal in IdentityMedal.entries) {
                val original = GuarlyIdentityProgress(
                    GuarlyIdentityStyle(color, avatar, frame, medal), IdentityMedal.entries.toSet()
                )
                val decoded = GuarlyIdentityCodec.decode(mapOf("color" to color.name,
                    "avatar" to avatar.name, "frame" to frame.name, "medal" to medal.name,
                    "unlocked" to original.unlocked.map { it.name }.toSet()))
                assertEquals(original, decoded)
            }
    }
    @Test fun fieldLevelMergeKeepsOtherDeviceEditsAndAwards() {
        val first = GuarlyIdentityProgress().saveIdentity(GuarlyIdentityStyle())
        val local = GuarlyIdentityPatch().save(first, first.style.copy(color = IdentityColor.GREEN))
        assertEquals(IdentityColor.GREEN, local.color)
        assertNull(local.avatar)
        assertNull(local.frame)
        val remote = first.copy(style = first.style.copy(frame = IdentityFrame.ORBIT))
            .award(IdentityMedal.FIRST_BOOST)
        val merged = local.overlay(remote)
        assertEquals(IdentityColor.GREEN, merged.style.color)
        assertEquals(IdentityFrame.ORBIT, merged.style.frame)
        assertTrue(IdentityMedal.FIRST_BOOST in merged.unlocked)
    }

    @Test fun draftUsesModalOpeningBaselineNotNewRemoteValues() {
        val opening = GuarlyIdentityProgress().saveIdentity(GuarlyIdentityStyle())
        val remote = opening.copy(style = opening.style.copy(avatar = IdentityAvatar.ORBIT))
        val draft = opening.style.copy(color = IdentityColor.AMBER)
        val patch = GuarlyIdentityPatch().save(remote, draft, opening.style)
        assertNull(patch.avatar)
        assertEquals(IdentityAvatar.ORBIT, patch.overlay(remote).style.avatar)
        assertEquals(IdentityColor.AMBER, patch.overlay(remote).style.color)
    }

    @Test fun acknowledgmentNeverLosesNewerEditsAndNeverOptimisticallySetsName() {
        val sent = GuarlyIdentityPatch(color = IdentityColor.GREEN, displayName = "Nome um")
        val latest = sent.copy(color = IdentityColor.LAVENDER, avatar = IdentityAvatar.ORBIT, displayName = "Nome dois")
        val pending = latest.acknowledge(sent)
        assertEquals(IdentityColor.LAVENDER, pending.color)
        assertEquals(IdentityAvatar.ORBIT, pending.avatar)
        assertEquals("Nome dois", pending.displayName)
        assertNull(pending.overlay(GuarlyIdentityProgress()).displayName)
        assertTrue(sent.acknowledge(sent).empty)
    }
    @Test fun conditionalCacheRequiresCompleteCanonicalLocalFields() {
        val token = "a0".repeat(32)
        val complete = mapOf<String, Any?>("profileToken" to token,
            "nameKnown" to true, "color" to "CYAN", "avatar" to "GUARLY",
            "frame" to "GUARLY", "unlocked" to emptySet<String>())
        assertEquals(token, GuarlyIdentityCodec.completeCacheToken(complete, 0L))
        assertNull(GuarlyIdentityCodec.completeCacheToken(complete, -1L))
        for (key in listOf("profileToken", "nameKnown", "color", "avatar", "frame", "unlocked")) {
            assertNull(GuarlyIdentityCodec.completeCacheToken(complete - key, 0L))
        }
        assertNull(GuarlyIdentityCodec.completeCacheToken(complete + ("profileToken" to "A".repeat(64)), 0L))
        assertNull(GuarlyIdentityCodec.completeCacheToken(complete + ("unlocked" to setOf("UNKNOWN")), 0L))
        assertNull(GuarlyIdentityCodec.completeCacheToken(complete + ("unlocked" to setOf("FIRST_BOOST")), 1L))
        assertEquals(token, GuarlyIdentityCodec.completeCacheToken(
            complete + mapOf("unlocked" to setOf("FIRST_BOOST"), "medal" to "FIRST_BOOST", "displayName" to "Jonatha"), 1L))
    }
}
