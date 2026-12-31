package com.example.cloud.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.BuildConfig

/** Values carried when the same installed composition moves from the gate to
 * the loading host during the definitive handoff. */
internal data class ProvisionalHomePresentation(
    val route: ProvisionalHomeRoute,
    val navigate: (ProvisionalHomeRoute) -> Unit,
    val failure: Boolean,
    val busy: Boolean,
    val paused: Boolean,
    val definitive: Boolean,
    val retry: () -> Unit
)

private fun ProvisionalHomeRoute.label(): String = when (this) {
    ProvisionalHomeRoute.HOME -> "Home"
    ProvisionalHomeRoute.PROFILE -> "Perfil"
    ProvisionalHomeRoute.GAME_LAB -> "Game Lab"
    ProvisionalHomeRoute.SETTINGS -> "Ajustes"
}

/**
 * Navigable presentation installed in the OB. It deliberately never inflates
 * CloudResources, reads a wallet, the game library, profile, saved labels or
 * starts a product operation. Only an already confirmed KEY re-opening can
 * reach it from LicenseGate. No action selected here is replayed on promotion.
 */
@Composable
internal fun ProvisionalHome(
    route: ProvisionalHomeRoute,
    onNavigate: (ProvisionalHomeRoute) -> Unit,
    failure: Boolean,
    busy: Boolean,
    definitive: Boolean = false,
    paused: Boolean = false,
    onRetry: () -> Unit
) {
    val text = colorResource(R.color.zy_text_hi)
    val accent = colorResource(R.color.zy_accent)
    val muted = colorResource(R.color.zy_text_soft)
    val shape = RoundedCornerShape(22.dp)
    BackHandler(enabled = route != ProvisionalHomeRoute.HOME) {
        onNavigate(ProvisionalHomeNavigation.back(route))
    }

    Column(
        Modifier.fillMaxSize().testTag("provisional-home")
            .background(Brush.verticalGradient(listOf(colorResource(R.color.zy_bg_0), colorResource(R.color.zy_bg_root))))
            .safeDrawingPadding().padding(horizontal = 19.dp, vertical = 10.dp)
    ) {
        key(route) {
            Column(Modifier.weight(1f).fillMaxWidth().testTag("provisional-page-${route.name}").verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(route.label(), color = text, fontSize = 27.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
                    if (route == ProvisionalHomeRoute.HOME) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text("ID DO JOGADOR", color = muted, fontSize = 9.sp)
                            Text("––––––––", color = text, fontSize = 14.sp)
                        }
                    } else if (route == ProvisionalHomeRoute.SETTINGS) {
                        TextButton(onClick = { onNavigate(ProvisionalHomeRoute.PROFILE) }) {
                            Text("Voltar", color = accent)
                        }
                    }
                }
                if (route == ProvisionalHomeRoute.HOME) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Image(painterResource(R.drawable.ic_zayon_mark), contentDescription = null, modifier = Modifier.size(62.dp))
                        Column {
                            Text("GUARLY", color = text, fontSize = 29.sp, fontWeight = FontWeight.Bold)
                            Text("v${BuildConfig.VERSION_NAME}", color = muted, fontSize = 11.sp)
                        }
                    }
                }
                // Explicit state instead of exposing old account values or
                // presenting a false successful authorization to the user.
                Column(
                    Modifier.fillMaxWidth().background(Color.White.copy(alpha = .045f), shape)
                        .border(1.dp, accent.copy(alpha = .20f), shape).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("KEY confirmada", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (failure) "Não foi possível concluir a preparação agora. Os recursos continuam bloqueados."
                        else if (paused) "Preparação pausada. Os recursos continuam bloqueados."
                        else if (definitive) "Integridade confirmada. Preparando a interface verificada."
                        else "Validando a integridade. Os recursos serão liberados após a confirmação.",
                        color = text, fontSize = 13.sp
                    )
                    if (busy && !failure) LinearProgressIndicator(Modifier.fillMaxWidth(), color = accent)
                    if (failure || paused) TextButton(onClick = onRetry, enabled = !busy) {
                        Text(if (failure) "Tentar novamente" else "Continuar agora", color = accent)
                    }
                }
                for (card in ProvisionalHomeNavigation.pages.getValue(route)) {
                    val destination = ProvisionalHomeNavigation.targetForCard(route, card.id)
                    // Only route destinations have a click modifier. Locked
                    // cards cannot invoke even a delayed product callback.
                    val interaction = if (destination == null) Modifier else Modifier.clickable {
                        onNavigate(destination)
                    }
                    val base = if (card.id == "game-space") colorResource(R.color.zy_card_gs_0)
                        else Color.White.copy(alpha = .035f)
                    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).testTag("provisional-card-${card.id}").background(base, shape)
                        .border(1.dp, accent.copy(alpha = .16f), shape).then(interaction).padding(15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(card.title, color = text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            if (destination == null) Text(card.lockedDescription, color = muted, fontSize = 12.sp)
                        }
                        Text(if (destination == null) "—" else "›", color = if (destination == null) muted else accent,
                            fontSize = 20.sp)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp)
                .background(Color.White.copy(alpha = .06f), RoundedCornerShape(24.dp))
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val active = if (route == ProvisionalHomeRoute.SETTINGS) ProvisionalHomeRoute.PROFILE else route
            for (tab in ProvisionalHomeNavigation.tabs) {
                Box(Modifier.weight(1f).heightIn(min = 48.dp).testTag("provisional-tab-${tab.name}")
                    .background(if (tab == active) accent.copy(alpha = .16f) else Color.Transparent, RoundedCornerShape(18.dp))
                    .clickable { onNavigate(tab) },
                    contentAlignment = Alignment.Center) {
                    Text(tab.label(), color = if (tab == active) accent else text, fontSize = 13.sp,
                        fontWeight = if (tab == active) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}
