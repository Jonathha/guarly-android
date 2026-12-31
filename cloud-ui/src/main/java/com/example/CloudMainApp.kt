package com.example

import com.example.guarly.cloud.resources.R
import com.example.cloud.ui.CloudResources
import com.example.cloud.ui.ProvisionalHomeRoute
import com.example.cloud.features.cloudContext

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle
import androidx.compose.ui.graphics.graphicsLayer
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.example.data.logs.AppLogStore
import com.zayon.optimize.overlay.PanelAttempt
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.layout
import androidx.core.view.WindowCompat
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.shizuku.ShizukuStatus
import com.example.ui.components.OverlayDialogState
import com.example.ui.components.OverlayPermissionDialog
import com.example.ui.navigation.AppScreen
import com.example.ui.navigation.backTarget
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.LogsViewModel
import com.example.ui.viewmodel.MainViewModel

import android.view.View

@Composable
fun MainApp(
    remoteConfirmed: Boolean,
    onFirstHomeDraw: (View) -> Unit,
    onFirstRouteDraw: (ProvisionalHomeRoute, View) -> Unit = { _, _ -> },
    viewModel: MainViewModel = viewModel(),
    logsViewModel: LogsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentScreen by remember(viewModel) { derivedStateOf { uiState.currentScreen } }
    val context = cloudContext()
    var zyCoreReady by remember(context.applicationContext, remoteConfirmed) { mutableStateOf(false) }
    var zyCoreFailed by remember(context.applicationContext, remoteConfirmed) { mutableStateOf(false) }
    LaunchedEffect(remoteConfirmed) {
        if (remoteConfirmed) {
            try {
                zyCoreReady = withContext(Dispatchers.IO) {
                    com.zayon.optimize.core.ZyCore.start(context.applicationContext)
                    true
                }
                // Retry older opaque journals only after this authorized motor is ready.
                // Recovery is best effort and never changes the motor's readiness.
                try {
                    withContext(Dispatchers.IO) {
                        com.zayon.optimize.overlay.OverlayService.recoverPending(context.applicationContext)
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (failure: RuntimeException) {
                    AppLogStore.warn("overlay", "Não foi possível concluir a recuperação pendente", failure)
                } catch (failure: LinkageError) {
                    AppLogStore.warn("overlay", "Recuperação pendente indisponível", failure)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AppLogStore.error("app", "Falha ao iniciar motor do app", failure)
                zyCoreFailed = true
            } catch (failure: LinkageError) {
                AppLogStore.error("app", "Biblioteca do motor indisponível", failure)
                zyCoreFailed = true
            }
        }
    }
    val canOpenProtectedFeature by rememberUpdatedState(remoteConfirmed && zyCoreReady)
    val showPendingLicense: () -> Unit = {
        android.widget.Toast.makeText(
            context,
            if (zyCoreFailed) context.getString(R.string.startup_core_failed)
            else "Validando a sessão. Tente novamente em instantes.",
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }
    val gameLibrary = remember(context) { com.example.data.games.GameLibrary(context) }
    var gamesRefreshKey by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var retryPanel by remember { mutableStateOf<PanelAttempt?>(null) }
    DisposableEffect(lifecycleOwner, remoteConfirmed, zyCoreReady) {
        val lifecycle = lifecycleOwner.lifecycle
        val refresh = Runnable {
            retryPanel = PanelAttempt.current?.takeIf {
                canOpenProtectedFeature && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && it.canRetry()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME || event == Lifecycle.Event.ON_PAUSE) refresh.run()
        }
        PanelAttempt.onChange = refresh
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (PanelAttempt.onChange === refresh) PanelAttempt.onChange = null
        }
    }
    retryPanel?.let { attempt ->
        fun dismiss() {
            if (PanelAttempt.current === attempt) PanelAttempt.current = null
            retryPanel = null
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { dismiss() },
            text = { androidx.compose.material3.Text("O jogo abriu sem o painel. Tentar só o painel, sem nova cobrança?") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    retryPanel = null
                    if (canOpenProtectedFeature && attempt.canRetry()) attempt.retry(context)
                    else android.widget.Toast.makeText(context, "Sessão indisponível.", android.widget.Toast.LENGTH_LONG).show()
                }) { androidx.compose.material3.Text("Tentar painel") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { dismiss() }) {
                androidx.compose.material3.Text("Depois")
            } }
        )
    }
    val openActivation by rememberUpdatedState<() -> Unit> {
        val status = uiState.shizukuStatus
        if (!canOpenProtectedFeature) showPendingLicense()
        else if (status == ShizukuStatus.NO_PERMISSION) viewModel.requestShizukuPermission()
        else {
            val manager = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            if (status == ShizukuStatus.DISCONNECTED && manager != null) {
                context.startActivity(manager)
            } else android.widget.Toast.makeText(context, "Shizuku · ${status.label}", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    var gamePermissionOnly by rememberSaveable { mutableStateOf(false) }
    var pendingOverlay by rememberSaveable { mutableStateOf(false) }
    var pendingBrightness by rememberSaveable { mutableStateOf(false) }
    // Activity saved state must never contain a class from a downloaded dex.
    var overlayDialog by rememberSaveable(stateSaver = Saver<OverlayDialogState, String>(
        save = { it.name },
        restore = { name -> OverlayDialogState.entries.firstOrNull { it.name == name } ?: OverlayDialogState.NONE }
    )) { mutableStateOf(OverlayDialogState.NONE) }

    // Etapas opcionais depois de ativar o painel: brilho (configurações do Android) e, por fim, FPS (Shizuku).
    fun requestOptionalAccess() {
        if (!canOpenProtectedFeature) return
        if (!Settings.System.canWrite(context)) {
            pendingBrightness = true
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } else {
            viewModel.requestShizukuPermission()
        }
    }

    // Ao voltar da tela de permissão, conclui a ativação; também reconcilia o estado salvo.
    DisposableEffect(lifecycleOwner, remoteConfirmed, zyCoreReady) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && canOpenProtectedFeature) {
                if (pendingOverlay) {
                    // Só ativa se a permissão foi realmente concedida; a espera termina em qualquer caso.
                    pendingOverlay = false
                    if (!gamePermissionOnly && Settings.canDrawOverlays(context)) {
                        viewModel.setOverlayEnabled(true)
                        requestOptionalAccess()
                    } else {
                        viewModel.syncOverlayState()
                    }
                    gamePermissionOnly = false
                } else if (pendingBrightness) {
                    // Voltou da tela de brilho (concedido ou não): segue para o pedido do FPS.
                    pendingBrightness = false
                    viewModel.syncOverlayState()
                    viewModel.requestShizukuPermission()
                } else {
                    viewModel.syncOverlayState()
                }
            }
        }
        if (remoteConfirmed && zyCoreReady) lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Coleta de ping só com o app em primeiro plano; cancela ao sair de STARTED.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { logsViewModel.runPingSampler() }
        }
    }

    fun needsNotifications() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED

    // Última etapa: sobreposição. Só ativa o painel quando a permissão já está concedida.
    val requestOverlayAccess: () -> Unit = {
        if (!canOpenProtectedFeature) {
            showPendingLicense()
        } else if (Settings.canDrawOverlays(context)) {
            if (gamePermissionOnly) {
                gamePermissionOnly = false
                viewModel.syncOverlayState()
            } else {
                viewModel.setOverlayEnabled(true)
                requestOptionalAccess()
            }
        } else {
            pendingOverlay = true
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) requestOverlayAccess() else overlayDialog = OverlayDialogState.NOTIFICATIONS_DENIED
    }

    val hostActivity = CloudResources.activity(context) as? MainActivity
    val activationRequested = hostActivity?.hasPendingActivationRequest() == true
    LaunchedEffect(hostActivity, activationRequested, canOpenProtectedFeature) {
        if (activationRequested && canOpenProtectedFeature &&
            hostActivity?.consumeActivationRequest() == true) {
            openActivation()
        }
    }
    val currentOnRequestOverlayPermission by rememberUpdatedState {
        if (!canOpenProtectedFeature) {
            showPendingLicense()
        } else if (needsNotifications() || !Settings.canDrawOverlays(context) ||
            !Settings.System.canWrite(context) || uiState.shizukuStatus == ShizukuStatus.NO_PERMISSION) {
            overlayDialog = OverlayDialogState.ASK
        } else {
            requestOverlayAccess()
        }
    }
    DisposableEffect(hostActivity) {
        hostActivity?.setOverlayPermissionHandler { gamePermissionOnly = true; currentOnRequestOverlayPermission() }
        onDispose {
            hostActivity?.let {
                com.example.license.WalletSheet.dismiss(it)
                it.setOverlayPermissionHandler(null)
            }
        }
    }

    if (overlayDialog != OverlayDialogState.NONE) OverlayPermissionDialog(
        state = overlayDialog,
        needsNotifications = needsNotifications(),
        needsOverlay = !Settings.canDrawOverlays(context),
        needsBrightness = !Settings.System.canWrite(context),
        fpsStatus = uiState.shizukuStatus,
        onContinue = {
            overlayDialog = OverlayDialogState.NONE
            if (needsNotifications()) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                requestOverlayAccess()
            }
        },
        onOpenNotificationSettings = {
            overlayDialog = OverlayDialogState.NONE
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        },
        onDismiss = { gamePermissionOnly = false; overlayDialog = OverlayDialogState.NONE }
    )

    // Trata o botão Voltar do sistema para retornar à tela inicial se estiver em outra tela
    BackHandler(enabled = currentScreen != AppScreen.HOME && currentScreen != AppScreen.SETTINGS) {
        viewModel.navigateTo(currentScreen.backTarget())
    }

    val current = if (currentScreen == AppScreen.SETTINGS) AppScreen.PROFILE else currentScreen
    val showNavigation = current == AppScreen.HOME || current == AppScreen.PROFILE || current == AppScreen.GAME_LAB
    val hostView = LocalView.current
    val darkTheme = isSystemInDarkTheme()
    SideEffect {
        if (!hostView.isInEditMode) {
            CloudResources.activity(hostView.context)?.window?.let { window ->
                val controller = WindowCompat.getInsetsController(window, hostView)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    var homePickerOpen by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Consulta o estado do jogo via Shizuku apenas enquanto a tela de monitoramento está aberta.
            LaunchedEffect(lifecycleOwner, current) {
                if (current == AppScreen.LOGS_APPS) {
                    lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        logsViewModel.pollActiveApps()
                    }
                }
            }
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
                        // Telas nativas entregues pelo módulo Nuvem.
                        if (tab == AppScreen.HOME) {
                            com.example.ui.zayon.ZayonHomeScreen(
                                gameLibrary = gameLibrary,
                                gamesRefreshKey = gamesRefreshKey,
                                onGamesChanged = { gamesRefreshKey++ },
                                gameFeaturesReady = canOpenProtectedFeature,
                                accessConfirmed = remoteConfirmed,
                                homeVisible = current == AppScreen.HOME,
                                onGamePickerVisibilityChanged = { homePickerOpen = it },
                                onRefreshCredits = { hostActivity?.let { com.example.license.WalletSheet.show(it) } },
                                // An initially hidden Home cannot claim the
                                // health witness for another selected route.
                                onContentViewReady = onFirstHomeDraw.takeIf { currentScreen == AppScreen.HOME }
                            )
                        } else if (tab == AppScreen.GAME_LAB) {
                            com.example.ui.gamelab.GameLabScreen(
                                onContentViewReady = { onFirstRouteDraw(ProvisionalHomeRoute.GAME_LAB, it) }
                            ) { intent ->
                                if (canOpenProtectedFeature) context.startActivity(intent) else showPendingLicense()
                            }
                        } else if (tab == AppScreen.PROFILE) {
                            com.example.ui.zayon.ZayonProfileScreen(
                                accessConfirmed = remoteConfirmed,
                                onNavigate = { viewModel.navigateTo(it) },
                                onOpenActivation = { openActivation() },
                                shizukuStatus = uiState.shizukuStatus,
                                onContentViewReady = { onFirstRouteDraw(ProvisionalHomeRoute.PROFILE, it) }
                            )
                        }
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
                com.example.ui.navigation.GuarlyNavigation(current) { target ->
                    if (target == AppScreen.GAME_LAB && !canOpenProtectedFeature) showPendingLicense()
                    else viewModel.navigateTo(target)
                }
            }
        }
    }
    if (currentScreen == AppScreen.SETTINGS && hostActivity != null) {
        com.example.ui.zayon.ZayonSettingsScreen(hostActivity,
            onContentViewReady = { onFirstRouteDraw(ProvisionalHomeRoute.SETTINGS, it) }) {
            viewModel.navigateTo(AppScreen.PROFILE)
        }
    }
}
