package com.example.ui.zayon

import com.example.license.CreditsClient
import com.example.guarly.cloud.resources.R
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class GuarlyProfileDataTest {
    private val now = 1_800_000_000_000L

    private fun wallet(plan: CreditsClient.Plan?, ends: Long? = null, cached: Boolean = false) =
        CreditsClient.Result(ok = !cached, balance = if (cached) null else 75,
            maxBalance = 300, displayBalance = if (cached) "—" else "75", message = "",
            fromCache = cached, accountId = "681", displayName = "  Nome real  ",
            accessPlan = if (cached) null else plan, planEndsAt = ends)

    private fun profile(wallet: CreditsClient.Result?, confirmed: Boolean = true) =
        GuarlyProfileDataFactory.fromValues(wallet, "device-real", confirmed,
            "SM-A055M", "samsung", "15", "718", now, strings = portugueseProfileStrings())

    @Test fun usesRealDeviceAndAccountInsteadOfPrototypePlaceholders() {
        val profile = profile(wallet(CreditsClient.Plan.PRO, now + 10_000))
        assertEquals("Nome real", profile.name)
        assertEquals("#681", profile.visibleId)
        assertEquals("681", profile.copyId)
        assertEquals("Samsung SM-A055M", profile.deviceTitle)
        assertEquals("Android 15 · SM-A055M", profile.deviceSubtitle)
        assertEquals("PRO", profile.planLabel)
        assertEquals("∞ Ilimitado", profile.balanceDisplay)
        assertTrue(profile.accessActive)
    }

    @Test fun planExpiryDoesNotPretendLicenseIsInvalidOrUnlimited() {
        val profile = profile(wallet(CreditsClient.Plan.PRO, now))
        assertEquals("CRÉDITOS", profile.planLabel)
        assertEquals("75 tokens", profile.balanceDisplay)
        assertEquals("20 tokens por início", profile.gameSpacePrice)
        assertTrue(profile.licenseSubtitle.contains("encerrado"))
        assertTrue(profile.accessActive)
    }

    @Test fun trueInfinitePlanStaysInfiniteWhileCachedIdentityHasNoConfirmedBalance() {
        val infinite = profile(wallet(CreditsClient.Plan.INFINITE))
        assertEquals("∞ Ilimitado", infinite.balanceDisplay)
        assertEquals("INFINITO", infinite.planLabel)
        val cached = profile(wallet(CreditsClient.Plan.INFINITE, cached = true))
        assertEquals("Nome real", cached.name)
        assertEquals("—", cached.balanceDisplay)
        assertEquals("KEY", cached.planLabel)
        assertTrue(cached.accessActive) // actual grant, not wallet ok
    }

    @Test fun pendingAccessIsNotIndicatedAsConfirmedAndAnonymousNeverFabricatesNameOrAccount() {
        val pending = profile(wallet(CreditsClient.Plan.PRO, now + 5_000), false)
        assertFalse(pending.accessActive)
        assertEquals("Verificando acesso", pending.accessStatus)
        val unknown = profile(null, false)
        assertNull(unknown.accountId)
        assertEquals("Meu perfil", unknown.name)
        assertEquals("device-real", unknown.copyId)
        assertEquals("ID do aparelho", unknown.idLabel)
    }

    @Test fun selectedLanguageChangesTextWithoutChangingAccountOrPlanFacts() {
        val fallback = portugueseProfileStrings()
        val localized = GuarlyProfileStrings(Locale.ENGLISH) { id ->
            when (id) {
                R.string.profile_plan_credits -> "Credits"
                R.string.profile_plan_ended -> "%1\$s plan ended"
                R.string.profile_active -> "Active access"
                R.string.profile_account_id -> "Account ID"
                R.string.profile_tokens -> "%1\$d tokens"
                R.string.profile_tokens_start -> "%1\$d tokens per start"
                else -> fallback.s(id)
            }
        }
        val result = GuarlyProfileDataFactory.fromValues(wallet(CreditsClient.Plan.PRO, now),
            "device-real", true, "SM-A055M", "samsung", "15", "718", now,
            strings = localized)
        assertEquals("Nome real", result.name)
        assertEquals("#681", result.visibleId)
        assertEquals("Account ID", result.idLabel)
        assertEquals("CREDITS", result.planLabel)
        assertEquals("Pro plan ended", result.licenseSubtitle)
        assertEquals("75 tokens", result.balanceDisplay)
        assertEquals("20 tokens per start", result.gameSpacePrice)
        assertTrue(result.accessActive)
    }

}
