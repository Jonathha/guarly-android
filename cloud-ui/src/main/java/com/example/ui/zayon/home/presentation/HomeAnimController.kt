package com.example.ui.zayon

import android.view.View
import com.example.guarly.cloud.resources.R
import com.example.ui.zayon.home.HeroCardView

internal class HomeAnimController {
    private var lastAccount: HomeAccount? = null
    private var lastPlanClock: Long? = null
    private var lastLibrary: HomeLibrary? = null
    private var lastHeroPkg: String? = null
    private val initialBinding = HomeInitialBinding<View>()

    fun bind(
        root: View,
        account: HomeAccount?,
        library: HomeLibrary?,
        onHeroClick: (String) -> Unit,
        onRowClick: (String) -> Unit,
        planClock: Long,
        refreshCredits: () -> Unit
    ) {
        val accountChanged = account != lastAccount
        if (accountChanged) {
            if (account != null) bindAccount(root, account)
            lastAccount = account
        }
        if (accountChanged || planClock != lastPlanClock) {
            // The clock triggers a rebind, but a new wallet can arrive before
            // the coroutine updates its value. Use current wall time.
            bindHomeTokens(root.context, root, account?.wallet,
                nowMillis = System.currentTimeMillis(), onRefreshCredits = refreshCredits)
            lastPlanClock = planClock
        }
        if (library !== lastLibrary) {
            if (library == null) {
                clearUnknownLibrary(root)
                onHeroCleared()
            } else bindLibrary(root, library, this, onHeroClick, onRowClick)
            lastLibrary = library
        }
    }

    fun contentBound(root: View, callback: ((View) -> Unit)?) {
        if (callback != null && initialBinding.claim(root)) callback(root)
    }

    fun release(root: View) {
        initialBinding.release(root)
        root.findViewById<HeroCardView>(R.id.home_hero)?.h()
        lastLibrary = null
        lastAccount = null
        lastPlanClock = null
        lastHeroPkg = null
    }

    fun attach(root: View, onOpenPicker: () -> Unit) {
        root.findViewById<View>(R.id.home_add_pill).setOnClickListener { onOpenPicker() }
        root.findViewById<View>(R.id.home_add_game).setOnClickListener { onOpenPicker() }
        HomeTouchTargets.install(root)
    }

    fun onHeroBound(heroCard: HeroCardView, pkg: String) {
        if (lastHeroPkg == pkg) return
        lastHeroPkg = pkg
        heroCard.h()
        heroCard.b0 = .9f
        heroCard.c0 = 2.6f
        heroCard.j0.alpha = 0f
        heroCard.k0.alpha = 0f
        heroCard.k0.translationY = heroCard.Q * 6f
        heroCard.j0.animate().alpha(1f).setDuration(180L).start()
        heroCard.k0.animate().alpha(1f).translationY(0f).setDuration(220L).start()
        heroCard.invalidate()
    }

    fun onHeroCleared() {
        lastHeroPkg = null
    }
}
