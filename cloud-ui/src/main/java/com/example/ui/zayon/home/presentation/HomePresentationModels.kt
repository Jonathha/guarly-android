package com.example.ui.zayon

import android.graphics.Bitmap

internal data class HomeAccount(val wallet: HomeWalletView?, val displayId: String)

internal data class HomeLibrary(val rows: List<LibraryRow>, val heroPackage: String?)

internal data class LibraryRow(
    val packageName: String,
    val label: String,
    val playtimeText: String,
    val icon: Bitmap?
)
