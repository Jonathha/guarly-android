"""Source-level guard for the Home presentation seam, not an Android runtime test."""
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[3]
HOME = ROOT / "cloud-ui/src/main/java/com/example/ui/zayon"
PRESENTATION = HOME / "home/presentation"


def kotlin_without_comments(path):
    text = path.read_text(encoding="utf-8")
    return re.sub(r"/\*.*?\*/|//[^\n]*", "", text, flags=re.DOTALL)


class HomePresentationBoundaryTest(unittest.TestCase):
    def test_visual_sources_do_not_reference_action_controller_types(self):
        files = sorted(PRESENTATION.glob("*.kt"))
        self.assertTrue(files, "Home presentation directory is missing")
        for path in files:
            with self.subTest(path=path.name):
                source = kotlin_without_comments(path)
                self.assertNotRegex(source, r"\b(?:PendingOpen|HomeOpenEffect|GameLaunchSheet|CreditsClient|CloudResources)\b")

    def test_original_click_destinations_remain_in_controller(self):
        screen = kotlin_without_comments(HOME / "ZayonHomeScreen.kt")
        for pattern in (
            r"onGameSpaceClick\s*=\s*\{\s*requestOpen\(PendingOpen\.Space\)\s*\}",
            r"onHeroClick\s*=\s*\{\s*requestOpen\(PendingOpen\.Game\(it\)\)\s*\}",
            r"onRowClick\s*=\s*\{\s*requestOpen\(PendingOpen\.Highlight\(it\)\)\s*\}",
        ):
            self.assertRegex(screen, pattern)
        renderer = kotlin_without_comments(PRESENTATION / "HomeNativeContent.kt")
        bindings = kotlin_without_comments(PRESENTATION / "HomeNativeBindings.kt")
        self.assertIn("currentGameSpace.value()", renderer)
        self.assertIn("onHeroClick(heroRow.packageName)", bindings)
        self.assertIn("onRowClick(row.packageName)", bindings)

    def test_attached_view_listeners_read_current_callbacks(self):
        renderer = kotlin_without_comments(PRESENTATION / "HomeNativeContent.kt")
        for state, callback in (
            ("currentGameSpace", "onGameSpaceClick"),
            ("currentPicker", "onOpenPicker"),
            ("currentHero", "onHeroClick"),
            ("currentRow", "onRowClick"),
            ("currentRefresh", "refreshCredits"),
        ):
            with self.subTest(callback=callback):
                self.assertIn(f"val {state} = rememberUpdatedState({callback})", renderer)
                self.assertRegex(renderer, rf"\b{state}\.value\((?:it)?\)")
        factory = renderer.split("factory = {", 1)[1].split("onReset = null", 1)[0]
        for callback in ("onGameSpaceClick", "onOpenPicker", "refreshCredits", "onHeroClick", "onRowClick"):
            self.assertNotRegex(factory, rf"\b{callback}\s*\(")

    def test_unknown_library_clears_old_rows_and_listeners(self):
        controller = kotlin_without_comments(PRESENTATION / "HomeAnimController.kt")
        bindings = kotlin_without_comments(PRESENTATION / "HomeNativeBindings.kt")
        self.assertIn("if (library !== lastLibrary)", controller)
        self.assertIn("clearUnknownLibrary(root)", controller)
        self.assertIn("lastLibrary = library", controller)
        clear = bindings.split("fun clearUnknownLibrary(", 1)[1].split("fun bindLibrary(", 1)[0]
        self.assertIn("setOnClickListener(null)", clear)
        self.assertIn("removeAllViews()", clear)
        self.assertIn('text = "—"', clear)


if __name__ == "__main__":
    unittest.main()
