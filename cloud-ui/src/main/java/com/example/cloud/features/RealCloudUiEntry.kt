package com.example.cloud.features

import android.app.Activity
import android.view.View
import android.view.ViewTreeObserver
import android.graphics.Rect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.cloud.ui.CloudUiNavigation
import com.example.cloud.ui.ProvisionalHomeRoute
import com.example.ui.navigation.AppScreen
import com.example.ui.viewmodel.MainViewModel
import com.example.MainApp
import com.example.guarly.cloud.resources.R
import com.example.cloud.ui.CloudResources
import com.example.cloud.ui.CloudUiEntry
import com.example.cloud.ui.CloudUiReadyCallback
import com.example.ui.theme.MyApplicationTheme
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map

/** Cloud entrypoint: real existing Guarly presentation, not a sample screen. */
class RealCloudUiEntry : CloudUiEntry, CloudUiNavigation {
    private var confirmed by mutableStateOf(false)
    private var root: ComposeView? = null
    private val reportedHome = AtomicBoolean(false)
    private val reportedPresentation = AtomicBoolean(false)
    private var initialRoute: ProvisionalHomeRoute? = null
    private var routeObserver: ((ProvisionalHomeRoute) -> Unit)? = null

    override fun observeRoute(observer: (ProvisionalHomeRoute) -> Unit) {
        check(root == null && confirmed)
        routeObserver = observer
    }

    override fun setInitialRoute(route: ProvisionalHomeRoute) {
        check(root == null && confirmed)
        initialRoute = route
    }

    override fun createView(host: Activity, onFirstHomeDraw: CloudUiReadyCallback): View {
        check(root == null)
        // Navigation is a scalar only. Instantiate no model before the host
        // confirms the session and loads this signed executable module.
        val startScreen = initialRoute?.toAppScreen()
        val preparedModel = if (confirmed && startScreen != null && host is ComponentActivity)
            ViewModelProvider(host)[MainViewModel::class.java].also { it.navigateTo(startScreen) }
        else null
        initialRoute = null
        HomeVisualSpec.validate()
        val visualContext = CloudResources.wrap(host)
        return ComposeView(host).apply {
            id = R.id.cloud_ui_view
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setContent {
                CompositionLocalProvider(LocalCloudResourceContext provides visualContext) {
                    MyApplicationTheme {
                    val model = preparedModel ?: viewModel<MainViewModel>()
                    LaunchedEffect(model, confirmed) {
                        if (confirmed) model.uiState.map { it.currentScreen.toProvisionalRouteOrNull() }
                            .distinctUntilChanged().filterNotNull().collect { routeObserver?.invoke(it) }
                    }
                    MainApp(
                        confirmed, viewModel = model,
                        onFirstHomeDraw = { home ->
                            observeActualDraw(home, ProvisionalHomeRoute.HOME, model, onFirstHomeDraw)
                        },
                        onFirstRouteDraw = { route, view ->
                            observeActualDraw(view, route, model, onFirstHomeDraw)
                        }
                    )
                    }
                }
            }
            root = this
        }
    }

    // A native view being constructed (or a sibling's tree drawing) is not
    // readiness. Wait for this selected, laid out, visible route during a real
    // draw and recheck when the frame has completed.
    private fun observeActualDraw(view: View, route: ProvisionalHomeRoute, model: MainViewModel,
                                  callback: CloudUiReadyCallback) {
        if (route == ProvisionalHomeRoute.HOME && reportedHome.get()) return
        if (route != ProvisionalHomeRoute.HOME && (reportedPresentation.get() || !confirmed)) return
        var observer: ViewTreeObserver? = null
        var posted = false
        val rect = Rect()
        fun visible() = actualRouteDrawEligible(
            route, model.uiState.value.currentScreen, confirmed, view.isAttachedToWindow,
            view.isShown, view.width, view.height, view.getGlobalVisibleRect(rect) && !rect.isEmpty
        )
        lateinit var listener: ViewTreeObserver.OnDrawListener
        lateinit var attachment: View.OnAttachStateChangeListener
        fun removeObserver() {
            observer?.takeIf { it.isAlive }?.removeOnDrawListener(listener)
            observer = null
        }
        fun finish() {
            removeObserver()
            view.removeOnAttachStateChangeListener(attachment)
        }
        listener = ViewTreeObserver.OnDrawListener {
            if (!posted && visible()) {
                posted = true
                view.post {
                    posted = false
                    if (visible()) {
                        finish()
                        // Existing debug draw fixture can observe Home without
                        // an entitlement; production host independently checks
                        // its current verified lease before accepting health.
                        if (route == ProvisionalHomeRoute.HOME && reportedHome.compareAndSet(false, true))
                            callback.onFirstHomeDraw()
                        if (confirmed && reportedPresentation.compareAndSet(false, true))
                            callback.onFirstVerifiedPresentationDraw(route)
                    }
                }
            }
        }
        attachment = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                if (observer == null) v.viewTreeObserver.also {
                    observer = it
                    it.addOnDrawListener(listener)
                }
            }
            override fun onViewDetachedFromWindow(v: View) { finish() }
        }
        view.addOnAttachStateChangeListener(attachment)
        if (view.isAttachedToWindow) attachment.onViewAttachedToWindow(view)
    }

    override fun update(remoteConfirmed: Boolean) { confirmed = remoteConfirmed }

    override fun dispose() {
        root?.disposeComposition()
        routeObserver = null
        root = null
    }
}

internal fun ProvisionalHomeRoute.toAppScreen() = when (this) {
    ProvisionalHomeRoute.HOME -> AppScreen.HOME
    ProvisionalHomeRoute.PROFILE -> AppScreen.PROFILE
    ProvisionalHomeRoute.GAME_LAB -> AppScreen.GAME_LAB
    ProvisionalHomeRoute.SETTINGS -> AppScreen.SETTINGS
}

internal fun actualRouteDrawEligible(route: ProvisionalHomeRoute, selected: AppScreen,
                                    confirmed: Boolean, attached: Boolean, shown: Boolean,
                                    width: Int, height: Int, visibleRect: Boolean) =
    selected == route.toAppScreen() && attached && shown && width > 0 && height > 0 &&
        visibleRect && (route == ProvisionalHomeRoute.HOME || confirmed)

internal fun AppScreen.toProvisionalRouteOrNull(): ProvisionalHomeRoute? = when (this) {
    AppScreen.HOME -> ProvisionalHomeRoute.HOME
    AppScreen.PROFILE -> ProvisionalHomeRoute.PROFILE
    AppScreen.GAME_LAB -> ProvisionalHomeRoute.GAME_LAB
    AppScreen.SETTINGS -> ProvisionalHomeRoute.SETTINGS
    else -> null // No protected/detail route enters the installed shell.
}
