"""The existing route container receives composable content and events only."""
from pathlib import Path
import unittest

ROOT=Path(__file__).resolve().parents[3]
SOURCE=ROOT/"cloud-ui/src/main/java/com/example"


class MainVisualRouteBoundaryTest(unittest.TestCase):
    def test_layout_keeps_existing_ui_and_no_action_controller(self):
        source=(SOURCE/"main/presentation/MainVisualRoutes.kt").read_text()
        for forbidden in ("ZyCore","OverlayService","GameSpaceBilling","Shizuku","MainViewModel","LogsViewModel",
                          "WalletSheet","startActivity","canOpenProtectedFeature","License"):
            self.assertNotIn(forbidden,source)
        for required in (
            "if (tab != AppScreen.HOME && tab != current) continue",
            "key(tab)", "if (currentState.value == tab) placeable.place(0, 0)",
            "alpha = .65f + .35f * entrance.value",
            "translationY = 8.dp.toPx() * (1f - entrance.value)",
            "entrance.animateTo(1f, tween(190))",
            "visible = current != AppScreen.HOME || !homePickerOpen",
            "com.example.ui.navigation.GuarlyNavigation(current, resources, onNavigate)",
            "renderRoute(tab)",
        ):
            self.assertIn(required,source)

    def test_settings_renderer_receives_existing_resource_context(self):
        source=(SOURCE/"ui/zayon/ZayonSettingsScreen.kt").read_text()
        self.assertNotIn("CloudResources", source)
        self.assertNotIn("cloudColorResource", source)
        self.assertIn("background(scrim)", source)
        self.assertIn("val context = wrapResources(hostContext)", source)

    def test_protected_actions_and_same_existing_screens_stay_in_controller(self):
        source=(SOURCE/"CloudMainApp.kt").read_text()
        for required in (
            "MainVisualRoutes(",
            "if (target == AppScreen.GAME_LAB && !canOpenProtectedFeature) showPendingLicense()",
            "if (canOpenProtectedFeature) context.startActivity(intent) else showPendingLicense()",
            "gameFeaturesReady = canOpenProtectedFeature",
            "accessConfirmed = remoteConfirmed",
            "onContentViewReady = onFirstHomeDraw.takeIf { currentScreen == AppScreen.HOME }",
            "if (current == AppScreen.LOGS_APPS)",
            "com.example.ui.zayon.ZayonHomeScreen(",
            "com.example.ui.gamelab.GameLabScreen(",
            "com.example.ui.zayon.ZayonProfileScreen(",
        ):
            self.assertIn(required,source)


    def test_gamelab_local_fields_not_skipped_without_display(self):
        text = (ROOT / "cloud-ui/src/main/java/com/example/ui/gamelab/GameLabScreen.kt").read_text()
        self.assertIn("val mode = display?.mode", text)
        self.assertNotIn("display?.mode ?: return@with", text)
        self.assertIn('native.getString("samp_v", null)', text)
        self.assertIn('native.getInt("multi_n", 0)', text)

    def test_settings_marks_clipboard_logs_sensitive(self):
        text = (ROOT / "cloud-ui/src/main/java/com/example/ui/zayon/ZayonSettingsScreen.kt").read_text()
        self.assertIn("ClipDescription.EXTRA_IS_SENSITIVE, true", text)
        self.assertIn("clipboard.setPrimaryClip(clip)", text)

if __name__=="__main__":
    unittest.main()
