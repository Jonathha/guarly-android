package com.example.ui.zayon

import com.example.guarly.cloud.resources.R
import android.content.Context
import android.os.Build
import com.example.license.CreditsClient
import java.util.Locale

/** The profile is a projection of the real wallet, device and live authorization.
 * Plan expiration is not interchangeable with KEY/license expiration. */
data class GuarlyProfileData(
    val accountId: String?,
    val name: String,
    val hasDisplayName: Boolean,
    val canSetName: Boolean,
    val visibleId: String,
    val copyId: String,
    val idLabel: String,
    val deviceTitle: String,
    val deviceSubtitle: String,
    val deviceModel: String,
    val deviceManufacturer: String,
    val androidVersion: String,
    val appVersion: String,
    val planLabel: String,
    val licenseSubtitle: String,
    val accessStatus: String,
    val accessActive: Boolean,
    val balanceDisplay: String,
    val gameSpacePrice: String
) {
    companion object {
        fun from(
            context: Context,
            cachedCredits: CreditsClient.Result?,
            deviceId: String,
            accessConfirmed: Boolean = false,
            nowMillis: Long = System.currentTimeMillis(),
            identity: GuarlyIdentityProgress = GuarlyIdentityProgress()
        ): GuarlyProfileData {
            val version = runCatching {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                info.versionName ?: "—"
            }.getOrDefault("—")
            return fromValues(cachedCredits, deviceId, accessConfirmed, Build.MODEL,
                Build.MANUFACTURER, Build.VERSION.RELEASE, version, nowMillis, identity,
                GuarlyProfileStrings.from(context))
        }

        internal fun fromValues(
            wallet: CreditsClient.Result?, deviceId: String, accessConfirmed: Boolean,
            model: String?, maker: String?, release: String?, version: String,
            nowMillis: Long,
            identity: GuarlyIdentityProgress = GuarlyIdentityProgress(),
            strings: GuarlyProfileStrings
        ): GuarlyProfileData {
            val account = wallet?.accountId
            val realName = (if (account != null && identity.nameKnown) identity.displayName else wallet?.displayName)
                ?.trim()?.takeIf { it.isNotEmpty() }
            val name = realName ?: if (account != null) strings.s(R.string.profile_my_account) else strings.s(R.string.profile_title)
            val knownModel = model?.trim()?.takeIf { it.isNotEmpty() && !it.equals("unknown", true) }
            val modelText = knownModel ?: strings.s(R.string.profile_model_unknown)
            val makerText = maker?.trim()?.takeIf { it.isNotEmpty() && !it.equals("unknown", true) }
                ?.replaceFirstChar { it.titlecase(Locale.ROOT) }.orEmpty()
            val android = release?.trim()?.takeIf { it.isNotEmpty() }?.let { "Android $it" } ?: "Android"
            val deviceTitle = if (makerText.isNotEmpty() && knownModel != null &&
                !modelText.startsWith(makerText, ignoreCase = true)) "$makerText $modelText" else modelText

            // The disk identity snapshot intentionally contains no balance/plan.
            // An explicit insufficient-credits reply may still contain a known wallet.
            val confirmedWallet = wallet?.takeIf { !it.fromCache && it.balance != null }
            val originalPlan = confirmedWallet?.accessPlan
            val deadline = confirmedWallet?.planEndsAt
            val timed = confirmedWallet?.timed == true
            val timedActive = timed && deadline != null && deadline > nowMillis
            val plan = if (timed && !timedActive) CreditsClient.Plan.CREDITS else originalPlan
            val unlimited = plan == CreditsClient.Plan.INFINITE || timedActive
            val planLabel = plan?.let(strings::planLabel)?.uppercase(strings.locale) ?: "KEY"
            val subtitle = when {
                originalPlan == CreditsClient.Plan.INFINITE -> strings.s(R.string.profile_plan_no_expiry)
                timedActive -> strings.s(R.string.profile_plan_until, strings.date(deadline!!))
                timed -> strings.s(R.string.profile_plan_ended, originalPlan?.let(strings::planLabel).orEmpty())
                plan == CreditsClient.Plan.FREE -> strings.s(R.string.profile_trial)
                plan == CreditsClient.Plan.CREDITS -> strings.s(R.string.profile_usage)
                else -> strings.s(R.string.profile_license_unavailable)
            }
            return GuarlyProfileData(
                accountId = account, name = name, hasDisplayName = realName != null,
                canSetName = account != null && realName == null,
                visibleId = account?.let { "#$it" } ?: deviceId.ifBlank { "—" },
                copyId = account ?: deviceId,
                idLabel = if (account != null) strings.s(R.string.profile_account_id) else strings.s(R.string.profile_device_id),
                deviceTitle = deviceTitle, deviceSubtitle = "$android · $modelText",
                deviceModel = modelText,
                deviceManufacturer = makerText.ifBlank { "—" },
                androidVersion = android, appVersion = version,
                planLabel = planLabel, licenseSubtitle = subtitle,
                accessStatus = if (accessConfirmed) strings.s(R.string.profile_active) else strings.s(R.string.profile_checking),
                accessActive = accessConfirmed,
                balanceDisplay = when {
                    unlimited -> strings.s(R.string.profile_unlimited_balance)
                    confirmedWallet?.balance != null -> strings.s(R.string.profile_tokens, checkNotNull(confirmedWallet.balance))
                    else -> "—"
                },
                gameSpacePrice = when {
                    unlimited -> strings.s(R.string.profile_unlimited_balance)
                    confirmedWallet != null -> strings.s(R.string.profile_tokens_start, CreditsClient.GAME_SPACE_COST)
                    else -> "—"
                }
            )
        }
    }
}
