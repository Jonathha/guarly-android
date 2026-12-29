package com.example.cloud.features

import android.app.Activity
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.doOnPreDraw
import com.example.MainApp
import com.example.guarly.cloud.resources.R
import com.example.cloud.ui.CloudResources
import com.example.cloud.ui.CloudUiEntry
import com.example.cloud.ui.CloudUiReadyCallback
import com.example.ui.theme.MyApplicationTheme
import java.util.concurrent.atomic.AtomicBoolean

/** Cloud entrypoint: real existing Guarly presentation, not a sample screen. */
class RealCloudUiEntry : CloudUiEntry {
    private var confirmed by mutableStateOf(false)
    private var root: ComposeView? = null
    private val reported = AtomicBoolean(false)

    override fun createView(host: Activity, onFirstHomeDraw: CloudUiReadyCallback): View {
        check(root == null)
        HomeVisualSpec.validate()
        val visualContext = CloudResources.wrap(host)
        return ComposeView(host).apply {
            id = R.id.cloud_ui_view
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setContent {
                CompositionLocalProvider(LocalCloudResourceContext provides visualContext) {
                    MyApplicationTheme {
                    MainApp(confirmed, onFirstHomeDraw = { home ->
                        home.doOnPreDraw {
                            // The actual Home view has been laid out for drawing; construction
                            // of the module entry or an arbitrary placeholder is not health.
                            home.post {
                                if (home.isAttachedToWindow && home.isShown && home.width > 0 &&
                                    home.height > 0 && reported.compareAndSet(false, true)) {
                                    onFirstHomeDraw.onFirstHomeDraw()
                                }
                            }
                        }
                    })
                    }
                }
            }
            root = this
        }
    }

    override fun update(remoteConfirmed: Boolean) { confirmed = remoteConfirmed }

    override fun dispose() {
        root?.disposeComposition()
        root = null
    }
}
