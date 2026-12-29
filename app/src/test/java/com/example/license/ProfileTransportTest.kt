package com.example.license

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.StandardCharsets
import java.util.Base64

/** The new host bridge must sign exactly the payload the Worker applies. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProfileTransportTest {
    @Test fun profileChallengeDoesNotUseExistingCreditsOrGameSpaceBudget() {
        assertEquals("/api/credits/profile/challenge", CreditsClient.challengeEndpoint(true))
        assertEquals("/api/credits/challenge", CreditsClient.challengeEndpoint(false))
    }

    @Test fun readBindsExpectedAccountToProofAndCopiesNoCredentials() {
        val (body, suffix) = CreditsClient.profilePayload(JSONObject().put("action", "read"), "681")!!
        assertEquals("681", body.getString("expectedAccountId"))
        assertEquals(2, body.length())
        assertEquals("read\n681\n~\n~\n~\n~\n~\n~\n~\n~", suffix)
        assertNull(CreditsClient.profilePayload(JSONObject().put("action", "read").put("key","other"), "681"))
        assertNull(CreditsClient.profilePayload(JSONObject().put("action", "read"), "9999999999999999"))
    }

    @Test fun mergeProofIsOrderedAndIncludesDisplayNameAndMedalNull() {
        val patch = JSONObject().put("frame", "ORBIT").put("avatar", "VERTEX")
            .put("medal", JSONObject.NULL).put("color", "LAVENDER")
            .put("unlocked", JSONArray().put("TOUCH_TEST"))
            .put("displayName", " João 🜁 ")
        val request = JSONObject().put("action", "merge").put("expectedRevision", 7).put("patch", patch)
        val (body, proof) = CreditsClient.profilePayload(request, "681")!!
        val clean = "João 🜁"
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(clean.toByteArray(StandardCharsets.UTF_8))
        assertEquals("merge\n681\n7\nLAVENDER\nVERTEX\nORBIT\n-\nTOUCH_TEST\n$encoded\n~", proof)
        assertEquals(clean, body.getJSONObject("patch").getString("displayName"))
        assertNotEquals(proof, CreditsClient.profilePayload(request, "682")!!.second)
    }

    @Test fun rejectsUnknownFieldsForgedServerMedalsAndInvalidNames() {
        fun request(patch: JSONObject) = JSONObject().put("action", "merge")
            .put("expectedRevision", 0).put("patch", patch)
        for (patch in listOf(
            JSONObject(), JSONObject().put("color", "fake"),
            JSONObject().put("unlocked", JSONArray().put("FIRST_BOOST")),
            JSONObject().put("unlocked", JSONArray().put("IDENTITY_CREATED")),
            JSONObject().put("key", "other"),
            JSONObject().put("displayName","A"),
            JSONObject().put("displayName","Ano\nmal"),
            JSONObject().put("displayName", "ab\u202Ecd"),
            JSONObject().put("displayName","A".repeat(33))
        )) assertNull(CreditsClient.profilePayload(request(patch), "1"))
    }

    @Test fun conditionalReadSignsTokenAndRejectsTokenOnMerge() {
        val token = "1a".repeat(32)
        val read = JSONObject().put("action", "read").put("knownToken", token)
        val (body, suffix) = CreditsClient.profilePayload(read, "681")!!
        assertEquals("read\n681\n~\n~\n~\n~\n~\n~\n~\n$token", suffix)
        assertEquals(token, body.getString("knownToken"))
        assertNotEquals(suffix, CreditsClient.profilePayload(JSONObject(read.toString()).put("knownToken", "0".repeat(64)), "681")!!.second)
        for (invalid in listOf("", "A".repeat(64), "0".repeat(63), "x".repeat(64))) {
            assertNull(CreditsClient.profilePayload(JSONObject(read.toString()).put("knownToken", invalid), "681"))
        }
        assertNull(CreditsClient.profilePayload(JSONObject().put("action", "merge").put("expectedRevision", 0)
            .put("patch", JSONObject().put("frame","MINIMAL")).put("knownToken", token), "681"))
    }

    @Test fun notModifiedRequiresMatchingRequestedTokenAndAccountWithNoProfileBody() {
        val token = "a".repeat(64)
        val valid = JSONObject().put("success", true).put("accountId", "681")
            .put("profileToken", token).put("notModified", true)
        assertNotNull(CreditsClient.profileResponse(200, valid, "681", token))
        assertNull(CreditsClient.profileResponse(200, valid, "681"))
        assertNull(CreditsClient.profileResponse(200, valid, "682", token))
        assertNull(CreditsClient.profileResponse(200, valid, "681", "b".repeat(64)))
        assertNull(CreditsClient.profileResponse(409, valid, "681", token))
        assertNull(CreditsClient.profileResponse(200, JSONObject(valid.toString()).put("profile",JSONObject()), "681", token))
        assertNull(CreditsClient.profileResponse(200, JSONObject(valid.toString()).put("notModified",false), "681", token))
        val full = JSONObject().put("success", true).put("accountId", "681")
            .put("profileToken", "b".repeat(64)).put("profile", JSONObject())
        assertNotNull(CreditsClient.profileResponse(200, full, "681", token))
        assertNull(CreditsClient.profileResponse(200, JSONObject(full.toString()).apply { remove("profileToken") }, "681"))
    }

    @Test fun canonicalConflictAcceptedButWrongAccountOrSessionDenialNeverExposed() {
        val conflict = JSONObject().put("success", false).put("code", "PROFILE_CONFLICT")
            .put("accountId", "681").put("profile", JSONObject()).put("profileToken", "a".repeat(64))
        assertNotNull(CreditsClient.profileResponse(409, conflict, "681"))
        assertNull(CreditsClient.profileResponse(409, conflict, "682"))
        assertNull(CreditsClient.profileResponse(403, conflict, "681"))
        assertNotNull(CreditsClient.profileResponse(400,
            JSONObject(conflict.toString()).put("code", "PROFILE_MEDAL_NOT_EARNED"), "681"))
        assertNull(CreditsClient.profileResponse(409, conflict.put("code", "PROFILE_ACCOUNT_CHANGED"), "681"))
        assertFalse(SessionPolicy.protectedDenied(409, false, "PROFILE_ACCOUNT_CHANGED"))
        assertTrue(SessionPolicy.protectedDenied(403, false, "SESSION_DENIED"))
    }
}
