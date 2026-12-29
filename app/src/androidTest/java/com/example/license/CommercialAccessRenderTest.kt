package com.example.license

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale

/** Renders the actual installed native view. The reason fixtures are presentation
 * inputs only: no KEY, network, account authorization or external Discord is used. */
@RunWith(AndroidJUnit4::class)
class CommercialAccessRenderTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun ptContext(activity: ComponentActivity): Context {
        val config = Configuration(activity.resources.configuration)
        config.setLocale(Locale("pt", "BR"))
        return activity.createConfigurationContext(config)
    }

    private fun descendants(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) yieldAll(descendants(view.getChildAt(index)))
        }
    }

    private fun CommercialAccessView.allText(): List<String> =
        descendants(this).filterIsInstance<TextView>().map { it.text.toString() }.toList()

    private fun CommercialAccessView.action(): View =
        descendants(this).single { it.isClickable && it.contentDescription?.toString() == "Continuar no Discord" }

    private fun CommercialAccessView.card(name: String): View =
        descendants(this).single { it.isClickable && it.contentDescription?.toString()?.startsWith("$name, ") == true }

    private fun configureWindow(activity: ComponentActivity, light: Boolean) {
        val w = activity.window
        w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        val background = if (light) 0xfff2f5f7.toInt() else 0xff0b1016.toInt()
        w.statusBarColor = background
        w.navigationBarColor = background
        var flags = 0
        if (light) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        if (light && Build.VERSION.SDK_INT >= 26) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        w.decorView.systemUiVisibility = flags
    }

    private fun waitForFrame() {
        instrumentation.waitForIdleSync()
        SystemClock.sleep(450) // settle the native entrance and selection transitions
        instrumentation.waitForIdleSync()
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("diagnosticCapture") != "true") return
        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val directory = File(instrumentation.targetContext.cacheDir, "commercial-access-proof").apply { mkdirs() }
        File(directory, name).outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
    }

    @Test fun actualViewRendersApprovedPlansAndDispatchesOnlyOnTap() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            lateinit var access: CommercialAccessView
            var dispatched: Intent? = null
            var opened = 0
            val names = arrayOf("Start", "Plus", "Pro", "Ultra")
            val durations = arrayOf("1 dia", "10 dias", "20 dias", "30 dias")
            val prices = arrayOf("R$ 3,99", "R$ 19,90", "R$ 34,90", "R$ 44,90")
            scenario.onActivity { activity ->
                configureWindow(activity, false)
                access = CommercialAccessView(
                    ptContext(activity), CommercialAccessView.Reason.TRIAL_EXHAUSTED, false,
                    CommercialAccessView.Presentation.baseline(),
                    { intent -> dispatched = intent }, { opened++ },
                )
                activity.setContentView(access)
            }
            waitForFrame()
            scenario.onActivity {
                assertTrue(access.width > 0 && access.height > 0)
                assertTrue("TESTE CONCLUÍDO" in access.allText())
                assertTrue("Seus 20 créditos de teste foram usados. Sua conta continua salva." in access.allText())
                assertEquals(0, access.getSelectedPlanIndex())
                assertEquals(null, dispatched)
                assertEquals(0, opened)
            }
            capture("trial-dark.png")

            for (index in names.indices) {
                scenario.onActivity {
                    assertTrue(access.card(names[index]).performClick())
                    assertEquals(index, access.getSelectedPlanIndex())
                    val text = access.allText()
                    assertEquals(listOf(prices[index]), text.filter { it.startsWith("R$ ") })
                    assertTrue("Plano ${names[index]} · ${durations[index]}" in text)
                    for (option in names.indices) {
                        val node = access.card(names[option]).createAccessibilityNodeInfo()
                        assertTrue(node.isCheckable)
                        assertEquals(option == index, node.isChecked)
                        node.recycle()
                    }
                    assertEquals(null, dispatched) // selection never leaves Guarly.
                    assertEquals(0, opened)
                }
            }
            waitForFrame()
            capture("selected-ultra-dark.png")
            scenario.onActivity {
                assertTrue(access.action().performClick())
                assertNotNull(dispatched)
                assertEquals(Intent.ACTION_VIEW, dispatched?.action)
                assertEquals("https://discord.gg/eMS5ugKJH", dispatched?.dataString)
                assertEquals(1, opened)
            }

            scenario.onActivity { activity ->
                configureWindow(activity, true)
                access.bind(CommercialAccessView.Reason.PLAN_EXPIRED, true)
                assertEquals(3, access.getSelectedPlanIndex()) // theme and reason do not reset the choice
                assertEquals(1, opened) // rebinding never opens the Discord URI
                val text = access.allText()
                assertTrue("PLANO ENCERRADO" in text)
                assertTrue("Seu plano terminou. Sua conta e seus créditos continuam salvos." in text)
                assertFalse("TESTE CONCLUÍDO" in text)
            }
            waitForFrame()
            capture("expired-light.png")
        }
    }

    @Test fun failedExternalHandoffRetainsLocalPageAndDoesNotSignalResume() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                var opened = 0
                val view = CommercialAccessView(
                    ptContext(activity), CommercialAccessView.Reason.PLAN_EXPIRED, false,
                    CommercialAccessView.Presentation.baseline(),
                    { throw ActivityNotFoundException("Fixture: no handler") }, { opened++ },
                )
                activity.setContentView(view)
                assertTrue(view.action().performClick())
                assertEquals(0, opened)
                assertTrue("Não foi possível abrir o Discord." in view.allText())
                assertTrue("Renove seu acesso" in view.allText())
                assertTrue(view.card("Plus").performClick())
                assertTrue("A compra é concluída no Discord." in view.allText())
            }
        }
    }
}
