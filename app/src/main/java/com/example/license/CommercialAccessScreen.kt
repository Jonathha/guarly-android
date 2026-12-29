package com.example.license

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import com.example.basepatch.StartupPresentation

/**
 * Local commercial-access page, independent of the protected Cloud UI.
 *
 * Only the verified license gate can select [reason]. This view has no
 * authority to grant access, mutate account/KEY/credits or apply a purchase.
 * The Discord handoff is initiated solely by a user tap.
 */
@Composable
fun CommercialAccessScreen(
    reason: CommercialAccessView.Reason,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
    onPurchaseOpening: () -> Unit = {},
) {
    var selectedPlan by rememberSaveable { mutableIntStateOf(0) }
    val currentPurchaseOpening by rememberUpdatedState(onPurchaseOpening)
    AndroidView(
        factory = { context ->
            val startup = StartupPresentation.current(context)
            val presentation = CommercialAccessView.Presentation(
                startup.accessMaxWidthDp,
                startup.accessCardRadiusDp,
                startup.accessNormalCardHeightDp,
                startup.accessCompactCardHeightDp,
                startup.accessButtonRadiusDp,
                startup.accessButtonHeightDp,
                startup.accessEntranceMs,
                startup.accessSelectionMs,
            )
            CommercialAccessView(context, reason, !darkTheme, presentation) {
                currentPurchaseOpening()
            }.also { view ->
                view.restoreSelection(selectedPlan) { index -> selectedPlan = index }
            }
        },
        update = { view ->
            view.bind(reason, !darkTheme)
            if (view.getSelectedPlanIndex() != selectedPlan) {
                view.restoreSelection(selectedPlan) { index -> selectedPlan = index }
            }
        },
        modifier = modifier.fillMaxSize()
            .background(if (darkTheme) Color(0xff0b1016) else Color(0xfff2f5f7))
            .systemBarsPadding()
            .displayCutoutPadding(),
    )
}
