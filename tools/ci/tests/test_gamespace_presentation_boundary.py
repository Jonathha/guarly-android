"""Source boundary regression: visual helpers receive views and values, not action controllers."""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[3]
PKG = ROOT / "cloud-ui/src/main/java/com/example/ui/zayon/gamespace"


class GameSpacePresentationBoundaryTest(unittest.TestCase):
    def test_visual_helpers_do_not_depend_on_action_controller(self):
        for name in ("GameSpaceScreenPresentation.java", "GameSpaceScreenMotion.java", "GameSpaceViewBindings.java"):
            body = (PKG / name).read_text()
            body = re.sub(r"/\*.*?\*/|//[^\n]*", "", body, flags=re.S)
            for forbidden in ("CloudGameSpaceScreen", "GameSpaceBilling", "GameSpaceSession",
                              "PrivilegeManager", "GfxProfileApplier", "ZyCore"):
                with self.subTest(file=name, dependency=forbidden):
                    self.assertNotIn(forbidden, body)

    def test_original_screen_passes_only_visual_inputs(self):
        source = (PKG / "CloudGameSpaceScreen.java").read_text()
        for call in (
            "GameSpaceScreenPresentation.textureBadge(this, A0, B0, C0, G, G0, z)",
            "GameSpaceScreenPresentation.title(P, S, T)",
            "GameSpaceScreenPresentation.selectTab(this, this::findViewById, W0, X0, Y0, L0, selectedTab)",
            "GameSpaceScreenPresentation.thermal(n0, q0, values)",
            "GameSpaceScreenPresentation.cpu(o0, r0, values, score)",
            "GameSpaceScreenMotion.revealBars(I, J, G)",
            "GameSpaceScreenMotion.revealCards(M, G)",
            "GameSpaceViewBindings.createRoot(getLayoutInflater())",
            "new GameSpaceViewBindings.CoreViews(this::findViewById,G)",
            "new GameSpaceViewBindings.TextureViews(this::findViewById,N,P)",
            "new GameSpaceViewBindings.PageViews(this::findViewById)",
            "new GameSpaceViewBindings.StatViews(this::M,this::getString,this::getColor)",
            "GameSpaceViewBindings.configureCards(host,M,G)",
        ):
            with self.subTest(call=call):
                self.assertEqual(source.count(call), 1)

    def test_layout_failure_uses_existing_sanitized_logger(self):
        source=(PKG/"CloudGameSpaceScreen.java").read_text()
        self.assertNotIn('android.util.Log.e("Guarly", "Game Space layout", failure)', source)
        self.assertIn('AppLogStore.error("gamespace", "Falha ao inflar layout do Game Space", failure)', source)


if __name__ == "__main__":
    unittest.main()
