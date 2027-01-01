package com.example.ui.zayon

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
)
