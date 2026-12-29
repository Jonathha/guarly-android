package com.example.ui.zayon

import android.content.Context
import com.example.data.shizuku.ShizukuStatus
import com.example.guarly.cloud.resources.R
import com.example.license.CreditsClient
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** The host still owns the Activity theme. Only profile text comes from the cloud resource context. */
internal class GuarlyProfileStrings(val locale: Locale, private val resolve: (Int) -> String) {
    fun s(id: Int, vararg args: Any): String =
        if (args.isEmpty()) resolve(id) else String.format(locale, resolve(id), *args)

    fun date(value: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(value))

    fun planLabel(plan: CreditsClient.Plan): String = when (plan) {
        CreditsClient.Plan.INFINITE -> s(R.string.profile_plan_infinite)
        CreditsClient.Plan.CREDITS -> s(R.string.profile_plan_credits)
        else -> plan.label
    }

    fun shizukuLabel(value: ShizukuStatus): String = s(when (value) {
        ShizukuStatus.CONNECTED -> R.string.profile_connected
        ShizukuStatus.NO_PERMISSION -> R.string.profile_no_permission
        ShizukuStatus.DISCONNECTED -> R.string.profile_disconnected
        ShizukuStatus.UNAVAILABLE -> R.string.profile_unavailable
    })

    fun colorLabel(value: IdentityColor): String = s(when (value) {
        IdentityColor.CYAN -> R.string.profile_cyan
        IdentityColor.LAVENDER -> R.string.profile_lavender
        IdentityColor.GREEN -> R.string.profile_green
        IdentityColor.AMBER -> R.string.profile_amber
        IdentityColor.SILVER -> R.string.profile_silver
    })

    fun avatarLabel(value: IdentityAvatar): String = when (value) {
        IdentityAvatar.GUARLY -> value.label
        IdentityAvatar.ORBIT -> s(R.string.profile_orbit)
        IdentityAvatar.VERTEX -> s(R.string.profile_vertex)
    }

    fun frameLabel(value: IdentityFrame): String = when (value) {
        IdentityFrame.GUARLY -> value.label
        IdentityFrame.ORBIT -> s(R.string.profile_orbit)
        IdentityFrame.MINIMAL -> s(R.string.profile_minimal)
    }

    fun medalTitle(value: IdentityMedal): String = s(when (value) {
        IdentityMedal.FIRST_BOOST -> R.string.profile_boost_title
        IdentityMedal.TOUCH_TEST -> R.string.profile_touch_title
        IdentityMedal.IDENTITY_CREATED -> R.string.profile_territory_title
    })

    fun medalSubtitle(value: IdentityMedal): String = s(when (value) {
        IdentityMedal.FIRST_BOOST -> R.string.profile_boost_subtitle
        IdentityMedal.TOUCH_TEST -> R.string.profile_touch_subtitle
        IdentityMedal.IDENTITY_CREATED -> R.string.profile_territory_subtitle
    })

    fun medalDescription(value: IdentityMedal): String = s(when (value) {
        IdentityMedal.FIRST_BOOST -> R.string.profile_boost_desc
        IdentityMedal.TOUCH_TEST -> R.string.profile_touch_desc
        IdentityMedal.IDENTITY_CREATED -> R.string.profile_territory_desc
    })

    companion object {
        fun from(context: Context): GuarlyProfileStrings = GuarlyProfileStrings(
            context.resources.configuration.locales[0] ?: Locale.getDefault(),
            { id -> context.resources.getString(id) }
        )
    }
}
