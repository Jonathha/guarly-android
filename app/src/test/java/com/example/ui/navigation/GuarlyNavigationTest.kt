package com.example.ui.navigation

import android.app.Application
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.guarly.cloud.resources.R
import com.example.ui.zayon.CloudResourceFixture
import androidx.compose.runtime.CompositionLocalProvider
import com.example.cloud.features.LocalCloudResourceContext
import androidx.compose.ui.platform.LocalContext
import com.example.ui.gamelab.GameLabScreen
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, shadows = [CloudResourceFixture.ShadowRuntime::class])
class GuarlyNavigationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun labKeepsAllThreeTabsAvailable() {
        val current = mutableStateOf(AppScreen.HOME)
        lateinit var root: View
        compose.setContent {
            root = LocalView.current.rootView
            CompositionLocalProvider(LocalCloudResourceContext provides CloudResourceFixture.resourceContext(LocalContext.current)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                if (current.value == AppScreen.GAME_LAB) {
                    GameLabScreen(resources = { com.example.cloud.ui.CloudResources.wrap(it) }) { fail("Opening the tab must not launch a diagnostic") }
                }
                GuarlyNavigation(current.value, resources = { com.example.cloud.ui.CloudResources.wrap(it) }) { current.value = it }
            }
            }
        }
        fun tab(id: Int) = root.findViewById<View>(id)
        compose.runOnIdle {
            assertTrue(tab(R.id.nav_home).isSelected)
            assertTrue(tab(R.id.nav_game).performClick())
        }
        compose.runOnIdle {
            assertTrue(tab(R.id.nav_game).isSelected)
            assertTrue(tab(R.id.nav_profile).isShown)
            assertTrue(tab(R.id.nav_home).isShown)
            assertTrue(tab(R.id.nav_home).performClick())
        }
        compose.runOnIdle { assertTrue(tab(R.id.nav_home).isSelected) }
    }
}
