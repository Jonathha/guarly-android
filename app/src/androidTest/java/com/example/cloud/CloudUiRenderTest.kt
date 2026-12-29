package com.example.cloud

import android.graphics.Bitmap
import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityNodeInfo
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.MainActivity
import com.example.cloud.ui.CloudUiReadyCallback
import com.example.cloud.ui.CloudUiRuntime
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumentation only: exercise the installed bootstrap against the actual
 * compiled cloud dex from a hash-pinned test APK asset. No production KEY or
 * signed grant is synthesized, and all protected actions stay unconfirmed.
 * Run A and B in distinct app processes, using the same installed host APK.
 */
@RunWith(AndroidJUnit4::class)
class CloudUiRenderTest {
    @Test
    fun loadsActualCloudHome() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        if (args.getString("overlayConfig") == "true") require(args.getString("gamespace") == "true")
        if (args.getString("touchUnsupported") == "true") require(args.getString("overlayConfig") == "true")
        // Optional on-device walkthrough recording. Default test timing remains unchanged.
        val dwellMs = args.getString("dwellMs")?.toLongOrNull()?.coerceIn(2_000L, 4_000L) ?: 0L
        fun dwellForVideo() { if (dwellMs > 0) SystemClock.sleep(dwellMs) }
        // Ordinary connected tests need not carry generated local proof assets.
        assumeTrue("Run with a generated cloudJar and cloudSha256 proof fixture",
            args.getString("cloudJar") != null || args.getString("cloudSha256") != null)
        Log.i("GuarlyCloudProof", "fixture test started")
        val fixture = requireNotNull(args.getString("cloudJar"))
        require(fixture.matches(Regex("ui-shell-[A-Za-z0-9_-]+[.]jar")))
        val expectedSha = requireNotNull(args.getString("cloudSha256"))
        require(expectedSha.matches(Regex("[0-9a-f]{64}")))
        val app = instrumentation.targetContext.applicationContext
        val dir = File(app.noBackupFilesDir, "cloud-render-instrumentation").apply { mkdirs() }
        val file = File(dir, "$expectedSha.jar")
        if (file.exists()) assertTrue(file.delete())
        FileOutputStream(file).use { output ->
            assertTrue(file.setReadOnly())
            instrumentation.context.assets.open("cloud-proof/$fixture").use { it.copyTo(output) }
            output.fd.sync()
        }
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        assertEquals(expectedSha, digest.digest().joinToString("") { "%02x".format(it) })
        assertFalse(file.canWrite())
        Log.i("GuarlyCloudProof", "fixture copied, read-only and SHA-256 verified")

        val module = CloudUiRuntime.load(app, CloudActiveRevision("instrumentation-$expectedSha",
            mapOf("ui-shell" to file)))
        assertNotSame(MainActivity::class.java.classLoader, module.entry.classLoader)
        // The product policy is mandatory and pinned to this exact DEX loader,
        // even when the protected Game Space trajectory is unavailable in tests.
        val launchPolicy = requireNotNull(CloudUiRuntime.gameSpaceLaunchPolicyOrNull())
        assertSame(module.entry.classLoader, launchPolicy.javaClass.classLoader)
        args.getString("expectedLaunchPolicy")?.let { name ->
            val expected = com.example.cloud.ui.CloudGameSpaceLaunchPolicy.Decision.valueOf(name)
            val probe = com.example.cloud.ui.CloudGameSpaceLaunchPolicy.Probe.RUNNING
            val proposal = launchPolicy.afterProbe(true, probe, false)
            assertEquals(expected, proposal)
            assertEquals(expected, com.example.ui.zayon.GameSpaceLaunchPolicyBoundary.restart(
                proposal, true, probe, false))
            val unknown = com.example.cloud.ui.CloudGameSpaceLaunchPolicy.Probe.UNKNOWN
            val pending = com.example.cloud.ui.CloudGameSpaceLaunchPolicy.Probe.PENDING_RESTART
            assertEquals(com.example.cloud.ui.CloudGameSpaceLaunchPolicy.Decision.PLAY_ONLY,
                launchPolicy.afterProbe(true, unknown, false))
            assertEquals(com.example.cloud.ui.CloudGameSpaceLaunchPolicy.Decision.WAIT,
                launchPolicy.afterProbe(true, pending, true))
            Log.i("GuarlyCloudProof", "Actual module launch policy consumed by installed boundary: $expected")
        }
        val metricsPolicy = requireNotNull(CloudUiRuntime.deviceMetricsPolicyOrNull())
        assertSame(module.entry.classLoader, metricsPolicy.javaClass.classLoader)
        args.getString("expectedMetricsPercent")?.toFloat()?.let { expected ->
            assertEquals(expected, com.example.cloud.ui.DeviceMetricMath.percent(1L, 3L), 0.001f)
            assertTrue(com.example.cloud.ui.DeviceMetricMath.percent(-1L, 3L).isNaN())
            Log.i("GuarlyCloudProof", "Actual module device metrics policy consumed by installed boundary: $expected")
        }
        val fpsPolicy = requireNotNull(CloudUiRuntime.frameRatePolicyOrNull())
        assertSame(module.entry.classLoader, fpsPolicy.javaClass.classLoader)
        args.getString("expectedFramePolicyFps")?.toInt()?.let { expected ->
            assertEquals(expected, com.example.ui.zayon.CloudFrameRateInstrumentationProof.evaluate(fpsPolicy))
            Log.i("GuarlyCloudProof", "Actual module FPS policy consumed by installed collector boundary: $expected")
        }
        val gfxPolicy = requireNotNull(CloudUiRuntime.gfxPresetPolicyOrNull())
        assertSame(module.entry.classLoader, gfxPolicy.javaClass.classLoader)
        args.getString("expectedGfxPresetResolution")?.toInt()?.let { expected ->
            val profile = com.example.ui.zayon.GfxGameConfig.defaultsForExplicitPreset()
            profile.q = 80
            profile.p = true
            val supported = com.example.ui.zayon.GfxDeviceCapabilities().apply { a = true }
            assertEquals(expected, profile.d(supported).d) // Real installed mapping entry point
            assertEquals(100, profile.d(com.example.ui.zayon.GfxDeviceCapabilities()).d)
            assertEquals(80, profile.q) // No saved selection changed
            profile.p = false
            assertEquals(100, profile.d(supported).d)
            Log.i("GuarlyCloudProof", "Actual module preset policy consumed by installed GfxGameConfig: $expected")
        }
        args.getString("expectedCatalogOrder")?.let { expected ->
            // Both revisions receive the same observed catalog facts. Never
            // manufacture usage, launch authorization or a milestone grant.
            val clazz = requireNotNull(module.entry.classLoader).loadClass(
                "com.example.data.games.CloudGameCatalog")
            assertSame(module.entry.classLoader, clazz.classLoader)
            val facts = listOf(
                com.example.data.games.PlaytimeCollector.ObservedApp("zeta.app", "Zeta", null, 1, false),
                com.example.data.games.PlaytimeCollector.ObservedApp("alpha.game", "Alpha", 0L, 0, true)
            )
            val project = clazz.getMethod("project", List::class.java, Boolean::class.javaPrimitiveType,
                java.util.Locale::class.java)
            val rows = project.invoke(null, facts, false, java.util.Locale.US) as List<*>
            assertEquals(2, rows.size)
            val actual = rows.map { requireNotNull(it) }.map { row ->
                val pkg = row.javaClass.getMethod("getPackageName").invoke(row) as String
                val original = facts.single { it.packageName == pkg }
                assertEquals(original.playtimeMinutes, row.javaClass.getMethod("getPlaytimeMinutes").invoke(row))
                assertEquals(original.legacyGameFlag, row.javaClass.getMethod("isGameCandidate").invoke(row))
                pkg
            }
            assertEquals(expected.split(","), actual)
            Log.i("GuarlyCloudProof", "Actual cloud catalog projection consumed by picker: $expected")
        }
        // A/B proof: run this test in a fresh host process with the actual
        // baseline/changed artifacts, supplying their expected functional
        // values. Reads the installed engine's configuration objects AFTER
        // loading the verified JAR, not just the JSON bytes in the artifact.
        // No game, physical input, graphics permission or KEY is simulated.
        args.getString("expectedGameSpaceDefaults")?.let { expected ->
            val values = expected.split(",")
            require(values.size == 5) {
                "expectedGameSpaceDefaults=resolution,saturation,color,fps,sensitivity"
            }
            val resolution = values[0].toInt()
            val saturation = values[1].toInt()
            val color = values[2].toInt()
            val fps = values[3].toInt()
            val sensitivity = values[4].toFloat()
            val original = com.example.ui.zayon.GfxGameConfig.c(null)
            assertEquals(resolution, original.q)
            assertEquals(fps, original.t)
            assertEquals("Do not enable non-neutral graphics merely by loading the module", 10, original.r)
            assertEquals(0, original.s)
            assertFalse(original.p)
            assertTrue(original.a())
            val preset = com.example.ui.zayon.GfxGameConfig.defaultsForExplicitPreset()
            assertEquals(resolution, preset.q)
            assertEquals(saturation, preset.r)
            assertEquals(color, preset.s)
            assertEquals(fps, preset.t)
            val touch = com.example.ui.zayon.TouchSensitivityState()
            assertArrayEquals(FloatArray(4) { sensitivity }, touch.d, 0.0001f)
            assertArrayEquals(FloatArray(4) { sensitivity }, touch.e, 0.0001f)
            assertFalse(touch.a)
            assertFalse(touch.b)

            // Pure capability-resolution logic, no game or privileged command.
            val supported = com.example.ui.zayon.GfxDeviceCapabilities().apply {
                a = true; b = true; c = true; d = true
            }
            val inactive = original.d(supported)
            assertEquals(100, inactive.d)
            assertEquals(10, inactive.b)
            assertEquals(-1, inactive.c)
            assertEquals(4, inactive.e)
            preset.p = true
            val effective = preset.d(supported)
            assertEquals(resolution, effective.d)
            assertEquals(saturation, effective.b)
            assertEquals(if (color == 0) -1 else com.example.ui.zayon.GfxProfileApplier.c[color], effective.c)
            assertEquals(if (fps == 3) 4 else fps, effective.e)
            val unsupported = preset.d(com.example.ui.zayon.GfxDeviceCapabilities())
            assertEquals(100, unsupported.d)
            assertEquals(10, unsupported.b)
            assertEquals(-1, unsupported.c)
            assertEquals(4, unsupported.e)
            // Existing saved choices must win over a new downloaded default.
            val savedResolution = if (resolution == 70) 75 else 70
            val savedFps = if (fps == 3) 2 else 3
            original.q = savedResolution
            original.t = savedFps
            val restored = com.example.ui.zayon.GfxGameConfig.c(original.e())
            assertEquals(savedResolution, restored.q)
            assertEquals(savedFps, restored.t)
            // Use the actual preference entry points, isolated to a random
            // test-only key/file and cleaned even if an assertion fails.
            val probe = "cloud.test." + java.util.UUID.randomUUID().toString()
            val prefs = app.getSharedPreferences("zayon_gfx", 0)
            try {
                assertFalse(prefs.contains(probe))
                val first = com.example.ui.zayon.GfxProfileApplier.n(app, probe)
                assertEquals(resolution, first.q)
                assertEquals(fps, first.t)
                com.example.ui.zayon.GfxProfileApplier.v(app, probe, original)
                val saved = com.example.ui.zayon.GfxProfileApplier.n(app, probe)
                assertEquals(savedResolution, saved.q)
                assertEquals(savedFps, saved.t)
            } finally {
                prefs.edit().remove(probe).commit()
            }
            val touchPrefsName = "cloud-proof-touch-" + java.util.UUID.randomUUID()
            val touchPrefs = app.getSharedPreferences(touchPrefsName, 0)
            try {
                val touchStore = com.example.ui.zayon.gp3(9, touchPrefs)
                val initialTouch = touchStore.n0()
                assertArrayEquals(FloatArray(4) { sensitivity }, initialTouch.d, 0.0001f)
                assertArrayEquals(FloatArray(4) { sensitivity }, initialTouch.e, 0.0001f)
                val savedSensitivity = if (sensitivity == 1.4f) 1.8f else 1.4f
                initialTouch.d[0] = savedSensitivity
                initialTouch.e[0] = savedSensitivity
                touchStore.l0(initialTouch)
                val savedTouch = touchStore.n0()
                assertEquals(savedSensitivity, savedTouch.d[0], 0.0001f)
                assertEquals(savedSensitivity, savedTouch.e[0], 0.0001f)
                assertEquals(sensitivity, savedTouch.d[1], 0.0001f)
            } finally {
                touchPrefs.edit().clear().commit()
                app.deleteSharedPreferences(touchPrefsName)
            }
            Log.i("GuarlyCloudProof", "Actual verified Game Space defaults consumed by installed models: $expected")
        }
        val moduleContext = CloudUiRuntime.resourceContext(app)
        // Only an explicit disposable AOSP-emulator fixture may acknowledge an
        // unrelated System UI ANR. Never dismiss an app-under-test ANR/crash.
        fun recoverAospSystemUiAnr(): Boolean {
            if (args.getString("allowAospAnrRecovery") != "true") return false
            val root = instrumentation.uiAutomation.rootInActiveWindow ?: return false
            if (root.packageName?.toString() != "android") return false
            val title = root.findAccessibilityNodeInfosByText("System UI isn't responding")
                .firstOrNull { it.text?.toString() == "System UI isn't responding" } ?: return false
            if (!title.isVisibleToUser) return false
            val wait = root.findAccessibilityNodeInfosByText("Wait")
                .firstOrNull { it.text?.toString() == "Wait" && it.isVisibleToUser }
                ?: return false
            var node: AccessibilityNodeInfo? = wait
            var clicked = false
            while (node != null && !clicked) {
                clicked = node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                node = if (clicked) null else node.parent
            }
            assertTrue("Could not acknowledge unrelated AOSP System UI ANR", clicked)
            Log.w("GuarlyCloudProof", "Acknowledged exact AOSP System UI ANR; no Guarly error dismissed")
            SystemClock.sleep(1_000L)
            return true
        }
        fun ensureUnobstructedScreenshot() {
            recoverAospSystemUiAnr()
            if (args.getString("overlayConfig") != "true" && args.getString("launchNotice") != "true") return
            val automation = instrumentation.uiAutomation
            val serviceInfo = automation.serviceInfo
            serviceInfo.flags = serviceInfo.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            automation.serviceInfo = serviceInfo
            fun roots(): List<AccessibilityNodeInfo> =
                (listOfNotNull(automation.rootInActiveWindow) +
                    automation.windows.mapNotNull { it.root })
            fun exact(root: AccessibilityNodeInfo, label: String) =
                root.findAccessibilityNodeInfosByText(label).firstOrNull { it.text?.toString() == label }
            repeat(3) {
                val launcherDialog = roots().firstOrNull { exact(it, "Quickstep isn't responding") != null }
                if (launcherDialog == null) return
                val close = requireNotNull(exact(launcherDialog, "Close app")) {
                    "AOSP Quickstep ANR obscures this rendering proof"
                }
                var action: AccessibilityNodeInfo? = close
                var clicked = false
                while (action != null && !clicked) {
                    clicked = action.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    action = if (clicked) null else action.parent
                }
                assertTrue("Could not dismiss only the unrelated AOSP launcher dialog", clicked)
                Log.w("GuarlyCloudProof", "Dismissed Quickstep launcher ANR; no Guarly errors dismissed")
                SystemClock.sleep(1000)
                instrumentation.waitForIdleSync()
            }
            assertFalse("Quickstep ANR still obscures screenshot",
                roots().any { exact(it, "Quickstep isn't responding") != null })
        }
        fun moduleId(type: String, name: String): Int =
            moduleContext.resources.getIdentifier(name, type, "com.example.guarly.cloud.resources").also {
                assertTrue("Missing module resource: $type/$name", it != 0)
            }
        fun id(name: String) = moduleId("id",name)
        Log.i("GuarlyCloudProof", "actual module dex entry loaded by separate classloader")
        val drawn = CountDownLatch(1)
        var cloudView: View? = null
        var instance: com.example.cloud.ui.CloudUiEntry? = null
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            Log.i("GuarlyCloudProof", "host Activity launched")
            scenario.onActivity { activity ->
                val entry = module.entry.getDeclaredConstructor().newInstance()
                instance = entry
                // Test-only rendering: no protected feature may be used.
                entry.update(false)
                val view = entry.createView(activity, CloudUiReadyCallback { drawn.countDown() })
                cloudView = view
                activity.setContentView(view)
                Log.i("GuarlyCloudProof", "actual cloud View attached")
            }
            assertTrue("Actual cloud Home did not reach its pre-draw marker", drawn.await(180, TimeUnit.SECONDS))
            Log.i("GuarlyCloudProof", "actual cloud Home pre-draw callback reached")
            instrumentation.waitForIdleSync()
            scenario.onActivity {
                val root = requireNotNull(cloudView)
                assertNotNull(root.findViewById<View>(id("home_gs_card")))
                assertNotNull(root.findViewById<View>(id("home_add_pill")))
                assertNotNull(root.findViewById<View>(id("home_token_value")))
                val title = requireNotNull(root.findViewById<TextView>(id("home_title")))
                val add = requireNotNull(root.findViewById<TextView>(id("home_add_label")))
                assertEquals(args.getString("expectedTitle") ?: title.context.getString(moduleId("string","hm_home_title")),
                    title.text.toString())
                assertEquals(args.getString("expectedAddLabel") ?: add.context.getString(moduleId("string","hm_add")),
                    add.text.toString())
            }
            fun screenshot(slot: String) {
                ensureUnobstructedScreenshot()
                Log.i("GuarlyCloudProof", "Video screen: home$slot")
                val screen = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                CloudRenderScreenshots.write(screen, app.filesDir, fixture, slot)
                screen.recycle()
                dwellForVideo()
            }
            fun awaitView(id: Int) {
                val end = SystemClock.elapsedRealtime() + 90_000L
                while (SystemClock.elapsedRealtime() < end) {
                    var visible = false
                    scenario.onActivity {
                        visible = cloudView?.findViewById<View>(id)?.isShown == true
                    }
                    if (visible) return
                    SystemClock.sleep(300)
                }
                fail("Cloud view not shown: ${moduleContext.resources.getResourceName(id)}")
            }
            fun click(id: Int) {
                awaitView(id)
                scenario.onActivity {
                    assertTrue(requireNotNull(cloudView?.findViewById<View>(id)).performClick())
                }
            }
            screenshot("")
            Log.i("GuarlyCloudProof", "Home labels asserted; screenshot saved")
            if (args.getString("navigate") == "true") {
                // Actual unprotected navigation controls. Settings is the real Dialog window.
                click(id("nav_profile"))
                val automation = instrumentation.uiAutomation
                val info = automation.serviceInfo
                info.flags = info.flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                automation.serviceInfo = info
                val navigation = CloudNavigationProbe(automation, ::recoverAospSystemUiAnr)
                fun byText(value: String) = navigation.byText(value)
                fun byDescription(value: String) = navigation.byDescription(value)
                fun tap(node: AccessibilityNodeInfo) = navigation.tap(node)
                fun nativeWithDescription(root: View, value: String) =
                    CloudRenderNodes.nativeWithDescription(root, value)
                fun profileControl(description: String, click: Boolean = false) {
                    val deadline = SystemClock.elapsedRealtime() + 90_000L
                    while (SystemClock.elapsedRealtime() < deadline) {
                        var clicked = false
                        scenario.onActivity {
                            val view = cloudView?.let { nativeWithDescription(it, description) }
                            val bounds = android.graphics.Rect()
                            if (view != null && view.isShown && view.getGlobalVisibleRect(bounds) && !bounds.isEmpty) {
                                clicked = !click || view.performClick()
                            }
                        }
                        if (clicked) return
                        SystemClock.sleep(250)
                    }
                    fail("Native profile control not reachable: $description")
                }
                fun currentNavigation(): String {
                    var result = ""
                    scenario.onActivity { activity ->
                        val type = module.entry.classLoader!!.loadClass("com.example.ui.viewmodel.MainViewModel")
                            .asSubclass(androidx.lifecycle.ViewModel::class.java)
                        val vm = ViewModelProvider(activity)[type]
                        val state = type.getMethod("getUiState").invoke(vm) as kotlinx.coroutines.flow.StateFlow<*>
                        val value = requireNotNull(state.value)
                        result = value.javaClass.getMethod("getCurrentScreen").invoke(value).toString()
                        val context = CloudUiRuntime.resourceContext(activity)
                        Log.i("GuarlyCloudProof", "Navigation=$result hostContextMatches=" +
                            (com.example.cloud.ui.CloudResources.activity(context) === activity))
                    }
                    return result
                }
                if (CloudSettingsScenario.verify(
                        args, app, moduleContext, instrumentation, scenario, automation, navigation,
                        ::moduleId, ::profileControl, ::currentNavigation, ::screenshot
                    )) return@use
                profileControl("Ver coleção", click = true)
                byText("Coleção de marcos")
                screenshot("-profile-collection")
                tap(byText("Concluir"))
                SystemClock.sleep(350)

                // Scroll to the real profile activation row and use touchscreen input.
                scenario.onActivity {
                    val row = requireNotNull(cloudView?.let { nativeWithDescription(it, "Central de ativação") })
                    row.requestRectangleOnScreen(android.graphics.Rect(0,0,row.width,row.height),true)
                }
                SystemClock.sleep(500)
                tap(byDescription("Central de ativação"))
                byText("Central de ativação")
                byText("Shizuku")
                byText("ADB")
                byText("Root")
                screenshot("-profile-activation")
                tap(byText("Concluir"))
                SystemClock.sleep(350)

                // GameLab is intentionally not enabled for a user without a confirmed KEY.
                // Test its actual compiled UI using the host ViewModel directly, with
                // remoteConfirmed still false and every protected launch still blocked.
                SystemClock.sleep(500)
                scenario.onActivity { activity ->
                    val vmClass = module.entry.classLoader!!.loadClass(
                        "com.example.ui.viewmodel.MainViewModel").asSubclass(androidx.lifecycle.ViewModel::class.java)
                    val screenClass = module.entry.classLoader!!.loadClass("com.example.ui.navigation.AppScreen")
                    val gameLab = screenClass.enumConstants.single { (it as Enum<*>).name == "GAME_LAB" }
                    val vm = ViewModelProvider(activity)[vmClass]
                    vmClass.getMethod("navigateTo", screenClass).invoke(vm, gameLab)
                }
                awaitView(id("ff_lab_count"))
                SystemClock.sleep(400)
                screenshot("-gamelab")
                click(id("nav_home"))
                awaitView(id("home_title"))
            }
            if (args.getString("wallet") == "true") {
                // No KEY or protected start is fabricated. Exercise only the actual
                // presentation via the installed host facade and pinned DEX.
                val walletType = Class.forName("com.example.ui.zayon.TokenBalanceSheet", false,
                    module.entry.classLoader)
                assertSame(module.entry.classLoader, walletType.classLoader)
                assertNull(runCatching { MainActivity::class.java.classLoader
                    ?.loadClass(walletType.name) }.getOrNull())
                scenario.onActivity { activity ->
                    com.example.license.WalletSheet.show(activity)
                    val ref = walletType.getField("c0").get(null) as? java.lang.ref.WeakReference<*>
                    val wallet = requireNotNull(ref?.get())
                    val dialog = walletType.getField("l").get(wallet) as android.app.Dialog
                    assertTrue("Actual cloud wallet dialog not shown", dialog.isShowing)
                }
                instrumentation.waitForIdleSync()
                screenshot("-wallet")
                scenario.onActivity { activity ->
                    val sheet = requireNotNull(
                        (walletType.getField("c0").get(null) as? java.lang.ref.WeakReference<*>)?.get()
                    )
                    val dialog = walletType.getField("l").get(sheet) as android.app.Dialog
                    com.example.license.WalletSheet.dismiss(activity)
                    assertFalse("Actual cloud wallet dialog remains visible", dialog.isShowing)
                }
                // Android Dialog posts OnDismissListener onto the main looper.
                // Let that callback run, then require the reference to be cleared.
                instrumentation.waitForIdleSync()
                scenario.onActivity {
                    assertNull(walletType.getField("c0").get(null))
                }
            }
            scenario.onActivity { instance?.dispose() }
        }
        if (args.getString("gamespace") == "true") {
            // Isolated UI proof only: a process-local test deadline opens the real
            // manifest Activity. No KEY, signed grant, permission or game admission
            // is fabricated. Refuse any device that already has a stored KEY.
            assertNull("Game Space render proof requires clean test app storage",
                com.example.license.LicenseStorage.readLicenseKey(app))
            assertFalse(android.provider.Settings.canDrawOverlays(app))
            val session = com.example.license.GameSpaceSession
            assertFalse(session.confirmed())
            val deadline = com.example.license.LicenseClient.GrantDeadline(
                System.currentTimeMillis() + 300_000, SystemClock.elapsedRealtime() + 300_000)
            val hostType = com.example.ui.zayon.gamespace.GameSpaceActivity::class.java
            val screenType = module.entry.classLoader!!.loadClass(
                "com.example.ui.zayon.gamespace.CloudGameSpaceScreen")
            assertSame(module.entry.classLoader, screenType.classLoader)
            assertNull(runCatching { hostType.classLoader!!.loadClass(screenType.name) }.getOrNull())
            val drawn = CountDownLatch(1)
            val receiver = object : android.os.ResultReceiver(android.os.Handler(android.os.Looper.getMainLooper())) {
                override fun onReceiveResult(resultCode: Int, resultData: android.os.Bundle?) {
                    if (resultCode == android.app.Activity.RESULT_OK) drawn.countDown()
                }
            }
            val intent = android.content.Intent(app, hostType)
                .putExtra("com.zayon.optimize.GAME_ID", "test.game")
                .putExtra("com.example.guarly.GAME_SPACE_ENTRY", receiver)
            session.set(deadline)
            try {
                ActivityScenario.launch<com.example.ui.zayon.gamespace.GameSpaceActivity>(intent).use { scenario ->
                    assertTrue("Actual cloud Game Space did not reach attached pre-draw", drawn.await(120, TimeUnit.SECONDS))
                    Log.i("GuarlyCloudProof", "Video stage: gamespace ready")
                    dwellForVideo()
                    val presentationField = hostType.getDeclaredField("presentation").apply { isAccessible = true }
                    fun captureTab(tab: Int, name: String) {
                        scenario.onActivity { activity ->
                            val presentation = requireNotNull(presentationField.get(activity))
                            assertTrue(screenType.isInstance(presentation))
                            assertSame(module.entry.classLoader, presentation.javaClass.classLoader)
                            val tabs = screenType.getField("W0").get(null) as IntArray
                            assertTrue(requireNotNull(activity.findViewById<View>(tabs[tab])).performClick())
                        }
                        SystemClock.sleep(600)
                        instrumentation.waitForIdleSync()
                        scenario.onActivity { activity ->
                            val presentation = requireNotNull(presentationField.get(activity))
                            assertEquals(tab, screenType.getField("K0").getInt(presentation))
                            val pages = screenType.getField("L0").get(presentation) as Array<*>
                            val page = pages[tab] as View
                            assertTrue(page.isAttachedToWindow && page.isShown && page.width > 0 && page.height > 0)
                            assertFalse(activity.isFinishing)
                        }
                        ensureUnobstructedScreenshot()
                        Log.i("GuarlyCloudProof", "Video screen: gamespace-$name")
                        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                        CloudRenderScreenshots.write(bitmap, app.filesDir, fixture, "-gs-$name")
                        bitmap.recycle()
                        dwellForVideo()
                    }
                    captureTab(0, "games")
                    if (args.getString("launchNotice") == "true") {
                        CloudGameSpaceNoticeScenario.verify(
                            scenario, instrumentation, app, fixture, ::id, ::ensureUnobstructedScreenshot
                        )
                    }
                    captureTab(1, "performance")
                    captureTab(2, "battery")
                    captureTab(3, "graphics")
                    if (args.getString("overlayConfig") == "true") {
                        // Exercise the real cloud controller and configuration view
                        // inside a landscape Game Space Activity-owned window, not
                        // the protected overlay service. Existing test-local Game Space
                        // deadline is only for rendering; no game, KEY or overlay permission.
                        assertNull(com.example.license.LicenseStorage.readLicenseKey(app))
                        assertTrue(com.example.license.GameSpaceSession.confirmed())
                        assertFalse(android.provider.Settings.canDrawOverlays(app))
                        val controllerType = module.entry.classLoader!!.loadClass(
                            "com.example.ui.zayon.OverlayPanelController")
                        val panelType = module.entry.classLoader!!.loadClass(
                            "com.example.ui.zayon.OverlayPanelView")
                        assertSame(module.entry.classLoader, controllerType.classLoader)
                        // Same real constructor/callback as OverlayPanelView's ball
                        // appearance settings branch. It does not require a license
                        // session or native engine (the ARM-only control dialog does).
                        val dialogType = module.entry.classLoader!!.loadClass("com.example.ui.zayon.ml0")
                        val callbackType = module.entry.classLoader!!.loadClass("com.example.ui.zayon.qk0")
                        fun openBallConfig(c: Any, old: View): Boolean {
                            val theme = controllerType.getField("j").get(c)
                            val settings = controllerType.getField("k").get(c) as com.example.ui.zayon.gp3
                            val create = java.util.function.Supplier<View> {
                                val callback = callbackType.getConstructor(controllerType).newInstance(c)
                                dialogType.getConstructor(theme.javaClass, com.example.ui.zayon.dy2::class.java,
                                    callbackType).newInstance(theme, settings.F(), callback) as View
                            }
                            val params = java.util.function.Function<View, android.view.WindowManager.LayoutParams> {
                                controllerType.getMethod("H", Integer.TYPE, Integer.TYPE, java.lang.Boolean.TYPE)
                                    .invoke(c, -1, -1, true) as android.view.WindowManager.LayoutParams
                            }
                            val owner = java.util.function.Consumer<View> {
                                controllerType.getField("u0").set(c, it)
                            }
                            return controllerType.getMethod("openConfig", panelType,
                                java.util.function.Supplier::class.java, java.util.function.Function::class.java,
                                java.util.function.Consumer::class.java).invoke(c, old, create, params, owner) as Boolean
                        }
                        val failNext = java.util.concurrent.atomic.AtomicBoolean(false)
                        val injectedFailures = java.util.concurrent.atomic.AtomicInteger(0)
                        val stopRequests = java.util.concurrent.atomic.AtomicInteger(0)
                        var controller: Any? = null
                        var source: View? = null
                        var modal: View? = null
                        var windows: android.view.WindowManager? = null
                        fun overlayScreenshot(slot: String) {
                            ensureUnobstructedScreenshot()
                            val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
                            CloudRenderScreenshots.write(bitmap, app.filesDir, fixture, slot)
                            bitmap.recycle()
                        }
                        try {
                            scenario.onActivity { activity ->
                                assertTrue("Landscape overlay proof requires wide device window",
                                    activity.window.decorView.width > activity.window.decorView.height)
                                val service = com.zayon.optimize.overlay.OverlayService()
                                service.attachBaseContext(activity.applicationContext)
                                val actual = activity.windowManager
                                windows = actual
                                val token = requireNotNull(activity.window.decorView.windowToken)
                                val adapter = java.lang.reflect.Proxy.newProxyInstance(
                                    activity.classLoader, arrayOf(android.view.WindowManager::class.java)
                                ) { _, method, parameters ->
                                    val call = parameters ?: emptyArray()
                                    if (method.name == "addView") {
                                        if (failNext.getAndSet(false)) {
                                            injectedFailures.incrementAndGet()
                                            throw android.view.WindowManager.BadTokenException("proof: injected attachment failure")
                                        }
                                        // The production controller still builds every
                                        // view/parameter; only the local test window type
                                        // substitutes for the unavailable overlay permission.
                                        val params = call[1] as android.view.WindowManager.LayoutParams
                                        params.type = android.view.WindowManager.LayoutParams.TYPE_APPLICATION_PANEL
                                        params.token = token
                                    }
                                    try {
                                        method.invoke(actual, *call)
                                    } catch (wrapped: java.lang.reflect.InvocationTargetException) {
                                        throw wrapped.targetException
                                    }
                                } as android.view.WindowManager
                                val c = controllerType.getConstructor(
                                    com.zayon.optimize.overlay.OverlayService::class.java,
                                    android.view.WindowManager::class.java, String::class.java,
                                    java.util.function.Consumer::class.java, Long::class.javaPrimitiveType
                                ).newInstance(service, adapter, "test.window.only",
                                    java.util.function.Consumer<String> { stopRequests.incrementAndGet() }, 0L)
                                controller = c
                                // Source Activity is genuinely foreground; this fixture did not start the service.
                                controllerType.getField("f").setBoolean(c, true)
                                controllerType.getMethod("z").invoke(c) // display geometry only
                                val theme = controllerType.getField("j").get(c)
                                val touch = com.example.ui.zayon.TouchSensitivityState()
                                val old = panelType.getConstructor(
                                    theme.javaClass, IntArray::class.java,
                                    com.example.ui.zayon.TouchSensitivityState::class.java, controllerType
                                ).newInstance(theme, IntArray(12) { it }, touch, c) as View
                                source = old
                                controllerType.getField("z").set(c, old)
                                val params = controllerType.getMethod("H", Integer.TYPE, Integer.TYPE,
                                    java.lang.Boolean.TYPE).invoke(c, -1, -1, true) as android.view.WindowManager.LayoutParams
                                controllerType.getField("A").set(c, params)
                                controllerType.getMethod("b", View::class.java,
                                    android.view.WindowManager.LayoutParams::class.java).invoke(c, old, params)
                            }
                            instrumentation.waitForIdleSync()
                            if (args.getString("touchUnsupported") == "true") {
                                // Presentation-only fixture. No Shizuku authority,
                                // device access, motor result or input is fabricated.
                                // Render the real Canvas with a represented negative
                                // state and exercise the actual view's hit geometry.
                                scenario.onActivity {
                                    val c = requireNotNull(controller)
                                    val old = requireNotNull(source)
                                    val scoped = controllerType.getField("a").get(c) as android.content.Context
                                    val original = android.content.res.Configuration(scoped.resources.configuration)
                                    val portuguese = android.content.res.Configuration(original).apply {
                                        setLocale(java.util.Locale.forLanguageTag("pt-BR"))
                                    }
                                    try {
                                        assertTrue(com.example.cloud.ui.CloudUiResourceContext.refresh(scoped, portuguese))
                                        val state = com.example.ui.zayon.TouchSensitivityState()
                                        panelType.getMethod("i", com.example.ui.zayon.TouchSensitivityState::class.java)
                                            .invoke(old, state)
                                    } finally {
                                        assertTrue(com.example.cloud.ui.CloudUiResourceContext.refresh(scoped, original))
                                    }
                                }
                                instrumentation.waitForIdleSync()
                                scenario.onActivity {
                                    val old = requireNotNull(source)
                                    val editor = panelType.getField("N").get(old) as View
                                    assertTrue(editor.width > 0 && editor.height > 0)
                                    val cls = editor.javaClass
                                    val available = cls.getField("l")
                                    val unsupported = cls.getDeclaredField("unsupported").apply { isAccessible = true }
                                    val refresh = cls.getDeclaredField("accessRefresh").apply { isAccessible = true }.get(editor)
                                    val publishAccess = refresh.javaClass.getDeclaredMethod("publish", Boolean::class.javaObjectType)
                                        .apply { isAccessible = true }
                                    val invalidateAccess = refresh.javaClass.getDeclaredMethod("invalidateAccess").apply { isAccessible = true }
                                    val access = refresh.javaClass.getDeclaredMethod("access").apply { isAccessible = true }
                                    val originalAccess = (access.invoke(refresh) as Enum<*>).name
                                    val originalAvailable = available.getBoolean(editor)
                                    val originalUnsupported = unsupported.getBoolean(editor)
                                    fun representedAccess(value: Boolean?) {
                                        publishAccess.invoke(refresh, value)
                                        available.setBoolean(editor, value == true)
                                    }
                                    try {
                                        // Only view-local state is represented; no controller,
                                        // Shizuku permission, motor, or client/KEY fields are touched.
                                        unsupported.setBoolean(editor, true)
                                        fun bool(name: String) = cls.getDeclaredMethod(name)
                                            .apply { isAccessible = true }.invoke(editor) as Boolean
                                        fun number(name: String, value: Float) =
                                            cls.getMethod(name, Float::class.javaPrimitiveType).invoke(editor, value) as Float
                                        fun hit(x: Float, y: Float) =
                                            cls.getMethod("i", Float::class.javaPrimitiveType, Float::class.javaPrimitiveType)
                                                .invoke(editor, number("m", x), number("n", y)) as Int
                                        val detailLayout = cls.getDeclaredField("unsupportedDetailLayout").apply { isAccessible = true }
                                        val priorDetailLayout = detailLayout.get(editor)
                                        val checkBitmap = Bitmap.createBitmap(editor.width, editor.height, Bitmap.Config.ARGB_8888)
                                        try {
                                            fun checkPendingOrFailed() {
                                                assertFalse(bool("unsupportedDevice"))
                                                assertFalse(bool("controlsAvailable"))
                                                assertTrue(bool("accessPendingOrFailed"))
                                                assertEquals(0, hit(580f, 238f)) // no activation/unsupported action
                                                assertEquals(0, hit(641f, 275f)) // Save is inactive
                                                assertEquals(1, hit(62f, 72f)) // Back still works
                                                editor.draw(android.graphics.Canvas(checkBitmap))
                                                assertSame(priorDetailLayout, detailLayout.get(editor))
                                            }
                                            invalidateAccess.invoke(refresh)
                                            available.setBoolean(editor, false)
                                            checkPendingOrFailed()
                                            representedAccess(null)
                                            checkPendingOrFailed()
                                            representedAccess(false)
                                            assertFalse(bool("unsupportedDevice"))
                                            assertFalse(bool("controlsAvailable"))
                                            assertFalse(bool("accessPendingOrFailed"))
                                            assertEquals(15, hit(580f, 238f)) // actual shell-denied activation card
                                            assertEquals(0, hit(641f, 275f))
                                            assertEquals(1, hit(62f, 72f))
                                            editor.draw(android.graphics.Canvas(checkBitmap))
                                            assertSame(priorDetailLayout, detailLayout.get(editor))
                                        } finally { checkBitmap.recycle() }

                                        representedAccess(true)
                                        assertTrue(bool("unsupportedDevice"))
                                        assertFalse(bool("controlsAvailable"))
                                        assertFalse(bool("accessPendingOrFailed"))
                                        assertEquals(15, hit(580f, 238f)) // warning / back card
                                        assertEquals(0, hit(641f, 275f)) // Save is inactive
                                        assertEquals(1, hit(62f, 72f)) // Back still works
                                        val title = cls.getDeclaredField("unsupportedTitle").apply { isAccessible = true }
                                            .get(editor) as String
                                        assertEquals("NÃO SUPORTADO NESTE DISPOSITIVO", title)
                                        val detail = cls.getDeclaredField("unsupportedDetail").apply { isAccessible = true }
                                            .get(editor) as String
                                        assertEquals("O acesso ao toque foi negado neste modo.", detail)
                                        val bitmap = Bitmap.createBitmap(editor.width, editor.height, Bitmap.Config.ARGB_8888)
                                        try {
                                            val canvas = android.graphics.Canvas(bitmap)
                                            canvas.drawColor(0xff091522.toInt()) // transparent game backdrop surrogate
                                            editor.draw(canvas)
                                            val description = cls.getDeclaredField("unsupportedDetailLayout")
                                                .apply { isAccessible = true }.get(editor) as android.text.StaticLayout
                                            assertTrue(description.lineCount in 1..2)
                                            assertEquals(0, description.getEllipsisCount(description.lineCount - 1))
                                            val theme = controllerType.getField("j").get(requireNotNull(controller))
                                            val scale = theme.javaClass.getField("c").getFloat(theme)
                                            assertTrue("Description must finish above the existing button",
                                                description.height <= kotlin.math.ceil(32.75f * scale).toInt() + 1)
                                            CloudRenderScreenshots.write(bitmap, app.filesDir, fixture,
                                                "-sensitivity-unsupported-pt-BR")
                                        } finally { bitmap.recycle() }
                                    } finally {
                                        unsupported.setBoolean(editor, originalUnsupported)
                                        when (originalAccess) {
                                            "AVAILABLE" -> representedAccess(true)
                                            "DENIED" -> representedAccess(false)
                                            "QUERY_FAILED" -> representedAccess(null)
                                            else -> invalidateAccess.invoke(refresh)
                                        }
                                        available.setBoolean(editor, originalAvailable)
                                        panelType.getMethod("c").invoke(old)
                                    }
                                }
                                SystemClock.sleep(1200L) // existing modal exit animation (900ms)
                                instrumentation.waitForIdleSync()
                                scenario.onActivity {
                                    assertEquals(0, panelType.getField("O").getInt(requireNotNull(source)))
                                }
                                Log.i("GuarlyCloudProof", "Actual sensitivity renderer: represented pending, query failure, shell denial and unsupported notice; localized text, layout and hit regions verified; no motor/permission test")
                            }
                            scenario.onActivity {
                                val c = requireNotNull(controller)
                                val old = requireNotNull(source)
                                assertTrue(old.isAttachedToWindow && old.isShown)
                                val tracked = controllerType.getField("Q").get(c) as Set<*>
                                val gate = controllerType.getField("s").get(c) as com.example.ui.zayon.r41
                                failNext.set(true)
                                assertFalse(openBallConfig(c, old))
                                assertEquals(1, injectedFailures.get())
                                assertSame(old, controllerType.getField("z").get(c))
                                assertNull(controllerType.getField("u0").get(c))
                                assertEquals(setOf(old), tracked)
                                assertTrue(gate.n)
                                assertTrue(old.isAttachedToWindow && old.isShown)
                            }
                            instrumentation.waitForIdleSync()
                            overlayScreenshot("-overlay-config-failure")
                            scenario.onActivity {
                                val c = requireNotNull(controller)
                                assertTrue(openBallConfig(c, requireNotNull(source)))
                                modal = controllerType.getField("u0").get(c) as View
                                assertNull(controllerType.getField("z").get(c))
                                val tracked = controllerType.getField("Q").get(c) as Set<*>
                                assertEquals(setOf(modal), tracked)
                                assertTrue((controllerType.getField("s").get(c) as com.example.ui.zayon.r41).n)
                                assertEquals(0, stopRequests.get())
                            }
                            instrumentation.waitForIdleSync()
                            scenario.onActivity {
                                assertFalse(requireNotNull(source).isAttachedToWindow)
                                assertTrue(requireNotNull(modal).isAttachedToWindow &&
                                    requireNotNull(modal).isShown && requireNotNull(modal).width > 0)
                            }
                            overlayScreenshot("-overlay-config-success")
                            Log.i("GuarlyCloudProof", "Real cloud controller: injected failed attachment preserved source; real Activity-window retry attached config")
                        } finally {
                            scenario.onActivity {
                                // The service was intentionally never started, so only
                                // dispose resources constructed by this local fixture.
                                controller?.let { c ->
                                    controllerType.getField("M").setBoolean(c, true)
                                    val tracked = controllerType.getField("Q").get(c) as MutableSet<*>
                                    for (view in listOfNotNull(source, modal)) {
                                        if (view.isAttachedToWindow) windows?.removeViewImmediate(view)
                                    }
                                    tracked.clear()
                                    val gate = controllerType.getField("s").get(c) as com.example.ui.zayon.r41
                                    gate.n = false
                                    gate.closeManualTouch()
                                    gate.c.i(gate.m)
                                    gate.l.removeCallbacksAndMessages(null)
                                    (controllerType.getField("l").get(c) as android.os.Handler).removeCallbacksAndMessages(null)
                                    for (name in listOf("m","l1","q1")) {
                                        (controllerType.getField(name).get(c) as java.util.concurrent.ExecutorService).shutdownNow()
                                    }
                                    val network = controllerType.getField("network").get(c) as com.example.ui.zayon.NetworkOptimizer
                                    network.workerExecutor.shutdownNow()
                                }
                            }
                        }
                    }
                }
            } finally {
                session.clear(deadline)
            }
            assertFalse(session.confirmed())
            Log.i("GuarlyCloudProof", "Real cloud Game Space rendered four tabs; test-local session only, no protected launch")
        }
    }
}
