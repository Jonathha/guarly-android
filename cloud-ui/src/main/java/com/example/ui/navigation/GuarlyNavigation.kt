package com.example.ui.navigation

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.viewinterop.AndroidView
import com.example.guarly.cloud.resources.R
import com.example.ui.zayon.nav.NavBarView

private val tabs = listOf(
    AppScreen.PROFILE to R.id.nav_profile,
    AppScreen.HOME to R.id.nav_home,
    AppScreen.GAME_LAB to R.id.nav_game
)

@Composable
fun GuarlyNavigation(current: AppScreen, resources: (Context) -> Context, select: (AppScreen) -> Unit) {
    val onSelect by rememberUpdatedState(select)
    AndroidView(
        factory = { hostContext ->
                val context = resources(hostContext)
            val bar = LayoutInflater.from(context)
                .inflate(R.layout.zayon_nav_bar, FrameLayout(context), false) as NavBarView
            for ((screen, id) in tabs) {
                bar.findViewById<View>(id).setOnClickListener { onSelect(screen) }
            }
            com.example.cloud.features.CloudLiveLabels.bindNavigation(bar)
            bar
        },
        update = { bar ->
            val selectedId = tabs.firstOrNull { it.first == current }?.second ?: R.id.nav_home
            val selected = bar.findViewById<View>(selectedId)
            if (!selected.isSelected) {
                val animate = tabs.any { bar.findViewById<View>(it.second).isSelected }
                for ((_, id) in tabs) {
                    bar.findViewById<View>(id).isSelected = id == selectedId
                }
                bar.a(selected.tag as String, animate)
            }
        }
    )
}
