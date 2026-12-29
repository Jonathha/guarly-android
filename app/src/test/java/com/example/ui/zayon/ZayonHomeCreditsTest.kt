package com.example.ui.zayon

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.guarly.cloud.resources.R
import com.example.license.CreditsClient
import com.example.license.CreditsClient.Plan
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ZayonHomeCreditsTest {
    private val now = 1_800_000_000_000L
    private val day = 24 * 60 * 60 * 1000L
    private val timed = listOf(Plan.START, Plan.PLUS, Plan.PRO, Plan.ULTRA)
    private fun context(locale: Locale = Locale.forLanguageTag("pt-BR")): Context {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val c = Configuration(base.resources.configuration)
        c.setLocale(locale)
        return CloudResourceFixture.resourceContext(ContextThemeWrapper(base.createConfigurationContext(c),com.example.R.style.Theme_MyApplication))
    }
    private fun root(c: Context): View = LayoutInflater.from(c).inflate(R.layout.fragment_home, null, false)
    private fun result(balance: Int? = 0, max: Int? = 300, plan: Plan? = Plan.CREDITS, end: Long? = null,
                       ok: Boolean = true, account: String? = "2", fromCache: Boolean = false,
                       insufficient: Boolean = false) = CreditsClient.Result(
        ok = ok, balance = balance, maxBalance = max, displayBalance = balance?.toString() ?: "—",
        message = "", accessPlan = plan, planEndsAt = end, accountId = account,
        fromCache = fromCache, insufficientCredits = insufficient
    )
    private fun View.value() = findViewById<TextView>(R.id.home_token_value).text.toString()
    private fun View.label() = findViewById<TextView>(R.id.home_token_label).text.toString()
    private fun View.maximum() = findViewById<TextView>(R.id.home_token_max)
    private fun View.bar() = findViewById<BarView>(R.id.home_token_bar)
    private fun View.bind(c: Context, result: CreditsClient.Result?, at: Long = now) =
        bindTokenBar(c, this, result, at) {}
    private fun View.assertUnlimited(c: Context, expectedLabel: String) {
        assertEquals(c.getString(R.string.hm_token_unlimited), value())
        assertEquals(expectedLabel, label())
        assertEquals(View.GONE, maximum().visibility)
        assertEquals(View.GONE, bar().visibility)
    }

    @Test fun initialAndIdentityOnlyOfflineAreUnknownNotZero() {
        val c = context(); val v = root(c)
        for (state in listOf(null, result(balance = null, max = null, plan = null, ok = false, fromCache = true))) {
            v.bind(c, state)
            assertEquals("—", v.value())
            assertEquals(c.getString(R.string.hm_token_checking), v.label())
            assertEquals(0f, v.bar().h, 0f)
            assertNull(homePlanNextRefresh(state, now))
        }
    }

    @Test fun confirmedFinitePositiveAndZeroRemainLiteralBalances() {
        val c = context(); val v = root(c)
        for (balance in listOf(0, 27, 123, 402)) {
            v.bind(c, result(balance = balance))
            assertEquals(balance.toString(), v.value())
            assertEquals(c.getString(R.string.hm_token_label), v.label())
            assertEquals(View.GONE, v.maximum().visibility)
            assertEquals(View.GONE, v.bar().visibility)
        }
    }

    @Test fun preservedFallbackMeterHasExactFractionAndClampsOverflow() {
        val c = context(); val v = root(c)
        for ((balance, fraction) in listOf(0 to 0f, 150 to 0.5f, 300 to 1f, 400 to 1f)) {
            v.bind(c, result(balance = balance, account = null))
            assertEquals(View.VISIBLE, v.maximum().visibility)
            assertEquals(View.VISIBLE, v.bar().visibility)
            assertEquals("/ 300", v.maximum().text.toString())
            assertEquals(fraction, v.bar().h, 0.0001f)
        }
        v.bind(c, result(balance = 30, max = null, account = null))
        assertEquals(0f, v.bar().h, 0f)
        assertEquals("—", v.maximum().text.toString())
    }

    @Test fun allTimedPlansShowUnlimitedWithZeroBalanceAndActualDays() {
        val c = context(); val v = root(c)
        for (plan in timed) for (days in listOf(20, 30)) {
            val model = result(plan = plan, end = now + days * day)
            v.bind(c, model)
            v.assertUnlimited(c, c.getString(R.string.hm_plan_days_fmt, days))
            assertEquals(day, homePlanNextRefresh(model, now))
        }
    }

    @Test fun dayCountdownCeilsAndUsesLastDayAtExact24hOrLess() {
        val c = context(); val v = root(c)
        for (remaining in listOf(day + 1, 2 * day, 20 * day + 2)) {
            v.bind(c, result(plan = Plan.PLUS, end = now + remaining))
            val days = ((remaining - 1) / day + 1).toInt()
            v.assertUnlimited(c, c.getString(R.string.hm_plan_days_fmt, days))
        }
        for (remaining in listOf(1L, day - 1, day)) {
            val model = result(plan = Plan.PRO, end = now + remaining)
            v.bind(c, model)
            v.assertUnlimited(c, c.getString(R.string.hm_plan_last_day))
            assertEquals(remaining, homePlanNextRefresh(model, now))
        }
    }

    @Test fun expiryAtExactInstantAndPastOrMissingDeadlineNeverPromisesUnlimited() {
        val c = context(); val v = root(c)
        for (plan in timed) for (end in listOf(null, now - 1, now)) {
            val model = result(plan = plan, end = end)
            v.bind(c, model)
            assertEquals("0", v.value())
            assertEquals(c.getString(R.string.hm_token_label), v.label())
            assertNull(homePlanNextRefresh(model, now))
        }
    }

    @Test fun expiryWithRemainingCreditsDisplaysActualBalance() {
        val c = context(); val v = root(c)
        v.bind(c, result(balance = 47, plan = Plan.ULTRA, end = now - day))
        assertEquals("47", v.value())
        assertEquals(c.getString(R.string.hm_token_label), v.label())
    }

    @Test fun lifetimePlanHasNoArtificialDeadlineOrTicker() {
        val c = context(); val v = root(c)
        for (end in listOf(null, now - day, now + day)) {
            val model = result(plan = Plan.INFINITE, end = end)
            v.bind(c, model)
            v.assertUnlimited(c, c.getString(R.string.hm_plan_lifetime))
            assertNull(homePlanNextRefresh(model, now))
        }
    }

    @Test fun finitePlansIgnoreAccidentalFutureDeadline() {
        val c = context(); val v = root(c)
        for (plan in listOf(null, Plan.FREE, Plan.CREDITS)) {
            val model = result(balance = 12, plan = plan, end = now + 30 * day)
            v.bind(c, model)
            assertEquals("12", v.value())
            assertEquals(c.getString(R.string.hm_token_label), v.label())
            assertNull(homePlanNextRefresh(model, now))
        }
    }

    @Test fun unconfirmedResultNeverClaimsUnlimitedAndRealInsufficientShowsZero() {
        val c = context(); val v = root(c)
        v.bind(c, result(plan = Plan.PRO, end = now + 20 * day, ok = false))
        assertEquals("0", v.value())
        assertEquals(c.getString(R.string.hm_token_label), v.label())
        v.bind(c, result(plan = Plan.CREDITS, ok = false, insufficient = true))
        assertEquals("0", v.value())
        v.bind(c, result(balance = null, max = null, plan = Plan.INFINITE, ok = false, fromCache = true))
        assertEquals("—", v.value())
        assertEquals(c.getString(R.string.hm_token_checking), v.label())
    }

    @Test fun sameViewRebindsAcrossPlanExpiryThenNewPlanThenLogout() {
        val c = context(); val v = root(c)
        val model = result(balance = 7, plan = Plan.START, end = now + 1)
        v.bind(c, model)
        v.assertUnlimited(c, c.getString(R.string.hm_plan_last_day))
        assertEquals(1L, homePlanNextRefresh(model, now))
        v.bind(c, model, now + 1)
        assertEquals("7", v.value())
        assertEquals(c.getString(R.string.hm_token_label), v.label())
        v.bind(c, result(plan = Plan.INFINITE), now + 1)
        v.assertUnlimited(c, c.getString(R.string.hm_plan_lifetime))
        v.bind(c, null, now + 1)
        assertEquals("—", v.value())
        assertEquals(c.getString(R.string.hm_token_checking), v.label())
    }

    @Test fun nextRefreshHitsEachVisibleBoundaryAndExpiryExactly() {
        val model = result(plan = Plan.PLUS, end = now + 20 * day + 42)
        assertEquals(42L, homePlanNextRefresh(model, now))
        assertEquals(day, homePlanNextRefresh(model, now + 42))
        assertEquals(day, homePlanNextRefresh(model, now + 19 * day + 42))
        assertNull(homePlanNextRefresh(model, now + 20 * day + 42))
    }

    @Test fun localeUsesPortugueseAndEnglishResourcesNotHardcodedDates() {
        for (locale in listOf(Locale.forLanguageTag("pt-BR"), Locale.US)) {
            val c = context(locale); val v = root(c)
            v.bind(c, result(plan = Plan.PRO, end = now + 30 * day))
            v.assertUnlimited(c, c.getString(R.string.hm_plan_days_fmt, 30))
            assertTrue(v.label().contains("30"))
        }
        assertEquals("Ilimitado", context().getString(R.string.hm_token_unlimited))
        assertEquals("Unlimited", context(Locale.US).getString(R.string.hm_token_unlimited))
    }

    @Test fun bothExistingRefreshEntrypointsRemainClickable() {
        val c = context(); val v = root(c)
        var calls = 0
        for (model in listOf(result(balance = 4), result(plan = Plan.INFINITE), null)) {
            bindTokenBar(c, v, model, now) { calls++ }
            assertTrue(v.findViewById<View>(R.id.home_token_add).performClick())
            assertTrue((v.findViewById<TextView>(R.id.home_token_label).parent as View).performClick())
        }
        assertEquals(6, calls)
    }
    @Test fun actualServerParserFeedsTimedHome() {
        val c=context(); val v=root(c)
        val json=org.json.JSONObject().put("success",true).put("accountId","2")
            .put("balance",0).put("maxBalance",1).put("displayBalance","0")
            .put("accessPlan","pro").put("planEndsAt",now+20*day)
        val model=CreditsClient.parseServerResponse(200,json,false)
        assertTrue(model.ok)
        assertEquals(Plan.PRO,model.accessPlan)
        assertEquals(now+20*day,model.planEndsAt)
        v.bind(c,model); v.assertUnlimited(c,c.getString(R.string.hm_plan_days_fmt,20))
        v.bind(c,model,now+20*day); assertEquals("0",v.value())
    }
}
