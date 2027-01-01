package com.example

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import com.example.ui.navigation.AppScreen

/** Existing route layout only. The controller supplies screen content and actions. */
@Composable
internal fun MainVisualRoutes(
    current: AppScreen,
    homePickerOpen: Boolean,
    resources: (Context) -> Context,
    onNavigate: (AppScreen) -> Unit,
    renderRoute: @Composable (AppScreen) -> Unit
) {
    val showNavigation = current == AppScreen.HOME || current == AppScreen.PROFILE || current == AppScreen.GAME_LAB
    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            val currentState = rememberUpdatedState(current)
            // Preserva a rolagem da Home sem montar abas vazias na abertura.
            for (tab in AppScreen.entries) {
                if (tab != AppScreen.HOME && tab != current) continue
                key(tab) {
                    // Mantém a rolagem da tela inicial sem interceptar os toques nas demais abas.
                    val visibilityModifier = remember(tab) {
                        Modifier.layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                if (currentState.value == tab) placeable.place(0, 0)
                            }
                        }
                    }
                    val entrance = remember { androidx.compose.animation.core.Animatable(0f) }
                    LaunchedEffect(current) {
                        entrance.snapTo(0f)
                        if (current == tab) entrance.animateTo(1f, tween(190))
                    }
                    Box(modifier = Modifier.fillMaxSize().then(visibilityModifier).graphicsLayer {
                        alpha = .65f + .35f * entrance.value
                        translationY = 8.dp.toPx() * (1f - entrance.value)
                    }) {
                        renderRoute(tab)
                    }
                }
            }
        }
        if (showNavigation) {
            AnimatedVisibility(
                visible = current != AppScreen.HOME || !homePickerOpen,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp),
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(200))
            ) {
                com.example.ui.navigation.GuarlyNavigation(current, resources, onNavigate)
            }
        }
    }
}
