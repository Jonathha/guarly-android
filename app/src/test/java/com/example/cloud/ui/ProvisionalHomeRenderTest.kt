package com.example.cloud.ui

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Exercises the installed presentation and its actual click semantics, without
 * inventing a KEY, loading a Cloud DEX or faking a definitive session. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProvisionalHomeRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun navigatesAllPagesAndNoProtectedCardsHaveClickActionsDuringFailure() {
        val route = mutableStateOf(ProvisionalHomeRoute.HOME)
        val failure = mutableStateOf(false)
        val paused = mutableStateOf(false)
        var retries = 0
        compose.setContent {
            com.example.ui.theme.MyApplicationTheme(darkTheme = true) {
                ProvisionalHome(route.value, { route.value = it }, failure.value, false,
                    paused = paused.value) { retries++ }
            }
        }
        fun verify(page: ProvisionalHomeRoute) {
            compose.onNodeWithTag("provisional-page-${page.name}").assertExists()
            for (card in ProvisionalHomeNavigation.pages.getValue(page)) {
                val node = compose.onNodeWithTag("provisional-card-${card.id}")
                if (card.destination == null) node.assertHasNoClickAction() else node.assertHasClickAction()
            }
        }
        fun tab(page: ProvisionalHomeRoute) {
            compose.onNodeWithTag("provisional-tab-${page.name}").performClick()
            compose.runOnIdle { assertEquals(page, route.value) }
            verify(page)
        }
        verify(ProvisionalHomeRoute.HOME)
        tab(ProvisionalHomeRoute.PROFILE)
        compose.onNodeWithTag("provisional-card-settings").performScrollTo().performClick()
        verify(ProvisionalHomeRoute.SETTINGS)
        tab(ProvisionalHomeRoute.GAME_LAB)
        compose.runOnIdle { failure.value = true }
        // Failure keeps the selected safe page, not a second screen.
        verify(ProvisionalHomeRoute.GAME_LAB)
        compose.onNodeWithText("Tentar novamente").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, retries)
            failure.value = false
            paused.value = true
        }
        verify(ProvisionalHomeRoute.GAME_LAB)
        compose.onNodeWithText("Continuar agora").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(2, retries) }
        tab(ProvisionalHomeRoute.HOME)
        tab(ProvisionalHomeRoute.PROFILE)
    }
}
