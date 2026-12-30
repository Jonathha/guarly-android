package com.example.ui.zayon

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.example.guarly.cloud.resources.R
import com.example.data.games.GameLibrary
import com.example.ui.zayon.gamespace.GameSpaceActivity
import com.example.ui.zayon.gamespace.GameEntry

@Composable
internal fun HomeOpenEffect(
    context: Context,
    pendingState: MutableState<PendingOpen?>,
    pickerState: MutableState<IslanderMode?>,
    sheetOpenState: MutableState<Boolean>,
    launchSheetState: MutableState<GameLaunchSheet?>,
    gameFeaturesReady: Boolean,
    active: Boolean,
    library: HomeLibrary?,
    gamesRefreshKey: Int,
    gameLibrary: GameLibrary,
    onGamesChanged: () -> Unit
) {
    var pending by pendingState
    var picker by pickerState
    var sheetOpen by sheetOpenState
    var launchSheet by launchSheetState
    LaunchedEffect(pending, gameFeaturesReady, active, picker, sheetOpen, library, gamesRefreshKey) {
        val target = pending ?: return@LaunchedEffect
        if (!active || sheetOpen || (picker != null && target !is PendingOpen.Selected)) {
            pending = null
            return@LaunchedEffect
        }
        if (target is PendingOpen.Selected && !gameFeaturesReady) return@LaunchedEffect
        pending = null
        when (target) {
            PendingOpen.Space -> picker = IslanderMode.GameSpace
            is PendingOpen.Selected -> if (picker == IslanderMode.GameSpace) {
                val host = context.findActivity()
                if (host != null) GameSpaceActivity.open(host, target.pkg) { picker = null }
                else Toast.makeText(context, R.string.gs_open_failed, Toast.LENGTH_SHORT).show()
            }
            is PendingOpen.Highlight -> {
                if (gameLibrary.setHeroPackage(target.pkg)) onGamesChanged()
            }
            is PendingOpen.Game -> {
                val row = library?.rows?.firstOrNull { it.packageName == target.pkg }
                    ?: return@LaunchedEffect
                val activity = context.findActivity()
                if (activity == null) {
                    if (gameFeaturesReady) launchGame(context, row.packageName)
                } else {
                    val sheet = launchSheet ?: GameLaunchSheet(activity).also {
                        it.setOnSheetVisibilityListener { visible -> sheetOpen = visible }
                        launchSheet = it
                    }
                    sheet.setLaunchEnabled(gameFeaturesReady)
                    sheet.show(GameEntry(row.packageName, row.label, row.playtimeText, true))
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal sealed interface PendingOpen {
    data object Space : PendingOpen
    data class Selected(val pkg: String) : PendingOpen
    data class Highlight(val pkg: String) : PendingOpen
    data class Game(val pkg: String) : PendingOpen
}

private fun launchGame(context: Context, packageName: String) {
    val intent = context.packageManager.getLaunchIntentForPackage(packageName)
    if (intent != null) {
        val launchedAt = System.currentTimeMillis()
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        com.example.data.games.ScopedPlaytime.afterLaunch(context, packageName, launchedAt)
    } else {
        Toast.makeText(context, "Não foi possível abrir este app", Toast.LENGTH_SHORT).show()
    }
}
