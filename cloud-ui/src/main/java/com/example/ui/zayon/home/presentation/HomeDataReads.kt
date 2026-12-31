package com.example.ui.zayon

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.ProduceStateScope
import androidx.lifecycle.Lifecycle
import com.example.data.games.GameLibrary
import com.example.data.games.CloudGameCatalog
import com.example.data.logs.AppLogStore
import com.example.license.CreditsClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal suspend fun ProduceStateScope<HomeAccountRead<HomeAccount>>.loadHomeAccountState(
    context: Context, creditsRevision: Long, neutralAccount: HomeAccount
) {
    val reading = HomeAccountRead.pending<HomeAccount>(creditsRevision)
    val started = SystemClock.elapsedRealtime()
    try {
        val result = withContext(Dispatchers.IO) {
            val cached = CreditsClient.readCached(context)
            val id = cached?.accountId?.let { "#$it" }
                ?: ZayonPlayerId.deviceFingerprint(context).take(12).ifEmpty { "––––––––" }
            HomeAccount(cached, id)
        }
        if (CreditsClient.cacheUpdates.value == reading.revision) {
            value = reading.resolved(result)
            AppLogStore.diagnostic("startup", "HomeDataReads.account", "Leitura local da conta concluída",
                SystemClock.elapsedRealtime() - started)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        AppLogStore.warn("cloud", "Não foi possível ler os dados locais da Home", failure)
        AppLogStore.diagnostic("startup", "HomeDataReads.account", "Leitura local da conta falhou",
            SystemClock.elapsedRealtime() - started)
        if (CreditsClient.cacheUpdates.value == reading.revision) {
            value = reading.unavailable(neutralAccount)
        }
    }
}

@Composable
internal fun readHomePlanClock(credits: CreditsClient.Result?, active: Boolean): Long {
    // The wallet plan can expire without a new server response. Refresh only
    // the displayed validity while Home is visible.
    val planClock by produceState(System.currentTimeMillis(), credits, active) {
        var now = System.currentTimeMillis()
        value = now
        if (active) {
            while (true) {
                delay(nextHomePlanRefresh(credits, now) ?: break)
                now = System.currentTimeMillis()
                value = now
            }
        }
    }
    return planClock
}

@Composable
internal fun readHomeLibrary(context: Context, gameLibrary: GameLibrary, gamesRefreshKey: Int, lifecycleState: Lifecycle.State): HomeLibrary? {
    val libraryRead by produceState(HomeLocalRead.pending<HomeLibrary>(), gameLibrary, gamesRefreshKey, lifecycleState) {
        if (value.shouldReadLibrary(lifecycleState == Lifecycle.State.RESUMED)) {
            val started = SystemClock.elapsedRealtime()
            try {
                val result = withContext(Dispatchers.IO) { loadLibrary(context, gameLibrary) }
                value = value.resolved(result)
                AppLogStore.diagnostic("startup", "HomeDataReads.library", "Leitura local da biblioteca concluída",
                    SystemClock.elapsedRealtime() - started)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AppLogStore.warn("cloud", "Não foi possível ler a biblioteca local da Home", failure)
                AppLogStore.diagnostic("startup", "HomeDataReads.library", "Leitura local da biblioteca falhou",
                    SystemClock.elapsedRealtime() - started)
                value = value.unavailable()
            }
        }
    }
    return libraryRead.value
}

internal data class HomeAccount(val credits: CreditsClient.Result?, val displayId: String)

internal data class HomeLibrary(val rows: List<LibraryRow>, val heroPackage: String?)

internal data class LibraryRow(
    val packageName: String,
    val label: String,
    val playtimeText: String,
    val icon: Bitmap?
)

private fun loadLibrary(context: Context, gameLibrary: GameLibrary): HomeLibrary {
    val packages = gameLibrary.libraryPackages()
    if (packages.isEmpty()) return HomeLibrary(emptyList(), null)
    val hero = gameLibrary.heroPackage()?.takeIf { it in packages } ?: packages.last()
    val density = context.resources.displayMetrics.density
    val playtime = CloudGameCatalog.listLaunchableWithPlaytime(context, packages)
        .associateBy { it.packageName }
    val rows = packages.map { pkg ->
        // Mantém o pacote na lista mesmo se o jogo foi desinstalado.
        val entry = playtime[pkg] ?: return@map LibraryRow(pkg, pkg, "Indisponível", null)
        val iconPx = ((if (pkg == hero) 92 else 40) * density).toInt().coerceAtLeast(1)
        val timeText = CloudGameCatalog.displayPlaytime(context, entry.playtimeMinutes)
        LibraryRow(
            packageName = pkg,
            label = entry.label,
            playtimeText = timeText,
            icon = CloudGameCatalog.renderIcon(context, pkg, iconPx)
        )
    }
    return HomeLibrary(rows, hero)
}
