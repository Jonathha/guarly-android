package com.example.license

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.cloud.CloudUpdateState
import com.example.ui.theme.MyApplicationTheme
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Render the actual native download presentation only. No KEY, network,
 * cloud artifact or production entitlement is substituted by this test. */
@RunWith(AndroidJUnit4::class)
class CloudPreparationRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun preparationStaysOneScreenDuringPauseAndRecovery() {
        val state = mutableStateOf(CloudUpdateState(busy = true))
        val night = mutableStateOf(true)
        val retries = AtomicInteger()
        val ready = mutableStateOf(false)
        val reopens = AtomicInteger()
        compose.setContent {
            val context = LocalContext.current
            val config = remember(context, night.value) {
                Configuration(context.resources.configuration).apply {
                    setLocale(Locale.forLanguageTag("pt-BR"))
                    uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                        (if (night.value) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
                }
            }
            val themed = remember(context, config) { context.createConfigurationContext(config) }
            assertEquals("Copiar logs", themed.getString(com.example.R.string.startup_copy_logs))
            CompositionLocalProvider(LocalContext provides themed, LocalConfiguration provides config) {
                MyApplicationTheme(darkTheme = night.value) {
                    CloudOpeningNotice(state.value, onReopen = if (ready.value) ({ reopens.incrementAndGet(); Unit }) else null) {
                        retries.incrementAndGet()
                    }
                }
            }
        }
        fun verifyCommon() {
            compose.onNodeWithText("Preparando o aplicativo").assertIsDisplayed()
            compose.onNodeWithText("Atualização indisponível").assertDoesNotExist()
            compose.onNodeWithText("Pode fechar o aplicativo. O progresso salvo será aproveitado na próxima entrada.")
                .assertIsDisplayed()
        }
        fun capture(name: String) {
            val image = compose.onRoot().captureToImage().asAndroidBitmap()
            assertTrue(image.width > 0 && image.height > 0)
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            val output = File(ctx.cacheDir, "cloud-preparation-proof").apply { mkdirs() }
            File(output, "$name.png").outputStream().use {
                assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,it))
            }
        }
        verifyCommon()
        compose.onNodeWithText("Preparação").assertIsDisplayed()
        compose.onNodeWithText("Download").assertDoesNotExist()
        compose.onNodeWithText("Aguardando os componentes disponíveis").assertIsDisplayed()
        compose.onNodeWithText("Continuar agora").assertDoesNotExist()
        compose.onNodeWithText("Copiar logs").assertDoesNotExist()
        compose.onNodeWithText("REABRIR O APP").assertDoesNotExist()
        capture("dark-initial")

        // A saved revision may still require confirmation, without downloading bytes.
        compose.runOnIdle {
            state.value = CloudUpdateState(busy = false, cachedValidation = true,
                completed = 9, total = 9, bytes = 100, totalBytes = 100,
                message = "Preparação aguardando confirmação.")
        }
        verifyCommon()
        compose.onNodeWithText("Preparação pausada").assertIsDisplayed()
        compose.onNodeWithText("Download pausado").assertDoesNotExist()
        compose.onNodeWithText("100%").assertDoesNotExist()
        compose.onNodeWithText("Copiar logs").assertDoesNotExist()
        compose.onNodeWithText("Continuar agora").assertIsDisplayed()

        compose.runOnIdle {
            state.value = CloudUpdateState(busy=false, completed=3, total=9, bytes=37,
                totalBytes=100, message="A preparação continua automaticamente quando possível.", hasFailure=true)
        }
        verifyCommon()
        compose.onNodeWithText("Download pausado").assertIsDisplayed()
        compose.onNodeWithText("Copiar logs").assertIsDisplayed()
        compose.onNodeWithText("37%").assertIsDisplayed()
        compose.onNodeWithText("3 de 9 arquivos verificados").assertIsDisplayed()
        compose.onNodeWithText("Continuar agora").assertIsDisplayed()
        capture("dark-paused")

        // Automatic recovery does not require a tap.
        compose.runOnIdle {
            night.value=false
            state.value = CloudUpdateState(busy=true, completed=4, total=9, bytes=58,totalBytes=100)
        }
        verifyCommon()
        compose.onNodeWithText("Download").assertIsDisplayed()
        compose.onNodeWithText("58%").assertIsDisplayed()
        compose.onNodeWithText("4 de 9 arquivos verificados").assertIsDisplayed()
        compose.onNodeWithText("Continuar agora").assertDoesNotExist()
        assertEquals(0,retries.get())
        capture("light-resuming")

        // Receiving the final byte is not equivalent to a verified revision.
        compose.runOnIdle {
            state.value = CloudUpdateState(busy=true,completed=8,total=9,bytes=100,totalBytes=100)
        }
        compose.onNodeWithText("Download").assertIsDisplayed()
        compose.onNodeWithText("100%").assertIsDisplayed()
        compose.onNodeWithText("Conferindo a integridade dos arquivos baixados.").assertIsDisplayed()
        compose.onNodeWithText("8 de 9 arquivos verificados").assertIsDisplayed()
        capture("light-verifying")

        compose.runOnIdle {
            state.value=CloudUpdateState(busy=false,completed=8,total=9,bytes=100,totalBytes=100,
                message="Você pode continuar agora ou na próxima abertura.")
        }
        compose.onNodeWithText("Download pausado").assertIsDisplayed()
        compose.onNodeWithText("100%").assertIsDisplayed()
        compose.onNodeWithText("8 de 9 arquivos verificados").assertIsDisplayed()
        compose.onNodeWithText("Copiar logs").assertDoesNotExist()
        compose.onNodeWithText("REABRIR O APP").assertDoesNotExist()
        compose.onNodeWithText("Continuar agora").performClick()
        assertEquals(1,retries.get())
        verifyCommon()
        capture("light-paused")

        // The renderer fallback uses this same Guarly card for the real final
        // stage, never a fabricated download/byte percentage. Even if retained
        // counters exist, they are not a measure of final validation progress.
        compose.runOnIdle {
            night.value = true
            state.value=CloudUpdateState(busy=true, completed=8, total=9, bytes=100,
                totalBytes=100, finalValidation=true)
        }
        compose.onNodeWithText("Validação final").assertIsDisplayed()
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val stageContext = app.createConfigurationContext(Configuration(app.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("pt-BR"))
        })
        compose.onNodeWithText(stageContext.getString(com.example.R.string.integrity_verification_stage,
            RustKeyUi.STEP_COUNT, RustKeyUi.STEP_COUNT)).assertIsDisplayed()
        compose.onNodeWithText("Mantenha o aplicativo aberto.").assertIsDisplayed()
        compose.onNodeWithText("Download").assertDoesNotExist()
        compose.onNodeWithText("Download pausado").assertDoesNotExist()
        compose.onNodeWithText("100%").assertDoesNotExist()
        compose.onNodeWithText("8 de 9 arquivos verificados").assertDoesNotExist()
        compose.onNodeWithText("Continuar agora").assertDoesNotExist()
        compose.onNodeWithText("Pode fechar o aplicativo. O progresso salvo será aproveitado na próxima entrada.")
            .assertDoesNotExist()
        compose.onNode(SemanticsMatcher.expectValue(
            SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
            .assertIsDisplayed()
        assertEquals(1,retries.get())
        capture("dark-final-validation")
        compose.runOnIdle { night.value = false }
        compose.onNodeWithText("Validação final").assertIsDisplayed()
        capture("light-final-validation")
        compose.onNodeWithText("REABRIR O APP").assertDoesNotExist()
        compose.onNodeWithText("Copiar logs").assertDoesNotExist()

        compose.runOnIdle {
            state.value = CloudUpdateState(busy=false, completed=9, total=9, bytes=100, totalBytes=100)
            ready.value = true
        }
        compose.onNodeWithText("Instalação concluída").assertIsDisplayed()
        compose.onNodeWithText("REABRIR O APP").assertIsDisplayed()
        compose.onNodeWithText("Copiar logs").assertDoesNotExist()
        compose.onNodeWithText("Continuar agora").assertDoesNotExist()
        compose.onNodeWithText("REABRIR O APP").performClick()
        assertEquals(1, reopens.get())
        assertEquals(1, retries.get())
        capture("ready-to-reopen")
    }
}
