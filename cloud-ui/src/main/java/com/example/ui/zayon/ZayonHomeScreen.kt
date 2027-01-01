package com.example.ui.zayon

import android.content.Context
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cloud.features.cloudContext
import com.example.data.games.GameLibrary
import com.example.license.CreditsClient

/** Home nativa hospedada em Compose; detalhes de apresentação em HomeNativeContent. */
@Composable
fun ZayonHomeScreen(
    gameLibrary: GameLibrary,
    gamesRefreshKey: Int,
    onGamesChanged: () -> Unit,
    gameFeaturesReady: Boolean,
    homeVisible: Boolean = true,
    onGamePickerVisibilityChanged: (Boolean) -> Unit = {},
    onRefreshCredits: () -> Unit,
    onContentViewReady: ((View) -> Unit)? = null,
    modifier: Modifier = Modifier,
    accessConfirmed: Boolean = false
) {
    val context = cloudContext()
    val neutralAccount = HomeAccount(null, "––––––––")
    val account = if (accessConfirmed) {
        val creditsRevision by CreditsClient.cacheUpdates.collectAsStateWithLifecycle()
        val accountRead by produceState(HomeAccountRead.pending<HomeAccount>(creditsRevision), context, creditsRevision) {
            loadHomeAccountState(context, creditsRevision, neutralAccount)
        }
        // A cache invalidation can precede the next gate/composition transition.
        // Do not draw a previous KEY's account while the new cache read is pending.
        accountRead.visibleValue(CreditsClient.cacheUpdates.value) ?: neutralAccount
    } else neutralAccount
    // Preserve state across a real process start using a host-readable scalar.
    val pickerState = androidx.compose.runtime.saveable.rememberSaveable(
        stateSaver = androidx.compose.runtime.saveable.Saver<IslanderMode?, String>(
            save = { it?.name.orEmpty() },
            restore = { name -> IslanderMode.entries.firstOrNull { it.name == name } }
        )
    ) { mutableStateOf<IslanderMode?>(null) }
    var picker by pickerState
    val launchSheetState = remember { mutableStateOf<GameLaunchSheet?>(null) }
    val launchSheet by launchSheetState
    val sheetOpenState = remember { mutableStateOf(false) }
    val sheetOpen by sheetOpenState

    val notifyPicker by rememberUpdatedState(onGamePickerVisibilityChanged)
    LaunchedEffect(picker != null || sheetOpen) {
        notifyPicker(picker != null || sheetOpen)
    }
    // Listeners stay attached while the session is revalidated in the background.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    val active = homeVisible && lifecycleState == Lifecycle.State.RESUMED
    val planClock = readHomePlanClock(account.wallet, active)
    val library = readHomeLibrary(context, gameLibrary, gamesRefreshKey, lifecycleState)
    val visible by rememberUpdatedState(active)
    val pendingState = remember { mutableStateOf<PendingOpen?>(null) }
    var pending by pendingState
    val requestOpen = remember {
        { target: PendingOpen ->
            if (visible && !sheetOpen && picker == null) pending = target
        }
    }
    val refreshCredits by rememberUpdatedState<() -> Unit>({ if (accessConfirmed) onRefreshCredits() })
    HomeOpenEffect(context, pendingState, pickerState, sheetOpenState, launchSheetState,
        gameFeaturesReady, active, library, gamesRefreshKey, gameLibrary, onGamesChanged)
    BackHandler(enabled = pending != null) { pending = null }

    BackHandler(enabled = sheetOpen) {
        launchSheet?.b()
    }

    Box(modifier = modifier.fillMaxSize()) {
        HomeNativeContent(Modifier, account, library,
            resourceContext = { com.example.cloud.ui.CloudResources.wrap(it) },
            onGameSpaceClick = { requestOpen(PendingOpen.Space) },
            onHeroClick = { requestOpen(PendingOpen.Game(it)) },
            onRowClick = { requestOpen(PendingOpen.Highlight(it)) },
            planClock = planClock, onContentViewReady = onContentViewReady,
            refreshCredits = { refreshCredits() }) {
            if (picker == null && !sheetOpen) picker = IslanderMode.Library
        }
        // The existing launch sheet stays with the controller that owns its
        // lifecycle. The Home renderer itself no longer depends on it.
        launchSheet?.let { sheet ->
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { sheet },
                onReset = null, onRelease = { it.setLaunchEnabled(false) },
                update = { it.setLaunchEnabled(gameFeaturesReady) })
        }
    }

    picker?.let { mode ->
        ZayonGamePickerSheet(
            mode = mode,
            gameLibrary = gameLibrary,
            onGamesChanged = onGamesChanged,
            verifying = pending is PendingOpen.Selected && !gameFeaturesReady,
            onDismiss = { pending = null; picker = null },
            onSelect = { packageName ->
                // Android can deliver another tap before Compose removes the sheet.
                if (picker == IslanderMode.GameSpace && pending == null) {
                    pending = PendingOpen.Selected(packageName)
                }
            },
            onManageLibrary = { picker = IslanderMode.Library }
        )
    }
}

/** Delay until the displayed day count changes or this confirmed benefit ends. */
fun homePlanNextRefresh(cached: CreditsClient.Result?, nowMillis: Long): Long? =
    nextHomePlanRefresh(cached.toHomeWalletView(), nowMillis)

fun bindTokenBar(
    context: Context,
    root: View,
    cached: CreditsClient.Result?,
    nowMillis: Long = System.currentTimeMillis(),
    onRefreshCredits: () -> Unit
) = bindHomeTokens(context, root, cached.toHomeWalletView(), nowMillis, onRefreshCredits)
