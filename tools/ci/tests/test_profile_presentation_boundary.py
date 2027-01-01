from pathlib import Path
import unittest

ROOT=Path(__file__).resolve().parents[3]/"cloud-ui/src/main/java/com/example/ui/zayon"

class ProfilePresentationBoundaryTest(unittest.TestCase):
    def test_view_model_strings_do_not_reference_storage_or_authority(self):
        for name in ("GuarlyProfileView.kt","GuarlyProfileData.kt","GuarlyProfileStrings.kt","GuarlyDisplayNamePolicy.kt"):
            text=(ROOT/name).read_text()
            for forbidden in ("CreditsClient","GuarlyIdentityStore","PrivilegeManager"):
                with self.subTest(file=name,dependency=forbidden):
                    self.assertNotIn(forbidden,text)
        controller=(ROOT/"ZayonProfileScreen.kt").read_text()
        self.assertIn("GuarlyProfileDataFactory.from(",controller)
        self.assertIn("if (!currentAccess) GuarlyActivationState(",controller)

    def test_profile_details_invalidated_on_access_or_snapshot_change(self):
        view = (ROOT/"GuarlyProfileView.kt").read_text()
        bind = view.split("    fun bind(", 1)[1].split("    private fun openIdentity()", 1)[0]
        self.assertIn("val changedAccess = this.data?.accessActive != data.accessActive", bind)
        self.assertIn("if (changedAccount || changedAccess)", bind)
        self.assertIn("else if (changedData)", bind)
        self.assertIn("activeDetailsDialog?.let { stale ->", bind)
        self.assertIn("stale.dismiss()", bind)
        self.assertIn("activeDetailsDialog=dialog", view)
        self.assertIn("if(activeDetailsDialog===dialog) activeDetailsDialog=null", view)

    def test_medal_ui_ignores_results_from_old_account_view_generation(self):
        view = (ROOT/"GuarlyProfileView.kt").read_text()
        self.assertIn("if (changedAccount || changedAccess) {\n            accountUiGeneration++", view)
        self.assertIn("val generation = accountUiGeneration", view)
        self.assertIn("generation != accountUiGeneration || data?.accountId != account", view)
        self.assertIn("override fun onDetachedFromWindow() {\n        accountUiGeneration++", view)

    def test_profile_local_read_handles_errors_without_exposing_old_data(self):
        controller = (ROOT/"ZayonProfileScreen.kt").read_text()
        self.assertIn("value = profileOperation {", controller)
        self.assertIn("} ?: ProfileRead()", controller)
        self.assertIn("val loaded = profileOperation {", controller)
        self.assertIn("catch (cancelled: CancellationException)", controller)

if __name__=="__main__": unittest.main()
