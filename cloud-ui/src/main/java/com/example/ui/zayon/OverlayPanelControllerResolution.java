package com.example.ui.zayon;

import android.os.SystemClock;
import com.example.guarly.cloud.resources.R;

/** Extracted controller operations: Resolution. No independent state. */
final class OverlayPanelControllerResolution {
    private OverlayPanelControllerResolution() {}

    static void n(OverlayPanelController controller) {
        cancelResolutionPreviewOnClose(controller);
        OverlayResolutionView resolutionView = controller.T0;
        if (resolutionView == null) {
            return;
        }
        controller.M(resolutionView);
        controller.T0 = null;
        controller.U0 = null;
        if (!controller.M && controller.f && controller.z == null) {
            controller.w.setVisibility(0);
            OverlayPanelController.R(controller.x, true);
            controller.f0(controller.w, controller.x);
        }
    }

    static boolean ownsResolutionView(OverlayPanelController controller, OverlayResolutionView view) {
        return !controller.M && controller.T0 == view && view != null && !view.isClosing;
    }

    static boolean beginResolutionPreview(OverlayPanelController controller, OverlayResolutionView view, int width, int height, int dpi) {
        if (!ownsResolutionView(controller, view)) return false;
        long token = controller.resolutionUi.beginPreview(view);
        if (token == 0L) return false;
        view.rememberPreviewTarget(width, height, dpi);
        dt0 result = (success, missingAccess) -> {
            if (!controller.resolutionUi.isCurrent(token, ResolutionUiState.Phase.APPLYING)) return;
            if (!success || !ownsResolutionView(controller, view)) {
                String failure = !success ? resolutionFailure(controller, missingAccess, false) : null;
                requestResolutionRevert(controller, view, null, failure);
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (!controller.resolutionUi.activatePreview(token, now)) return;
            controller.l.removeCallbacks(controller.Y0);
            controller.l.postDelayed(controller.Y0, controller.resolutionUi.nextTickDelay(now));
            view.countdownSecondsLeft = 8;
            view.setScreenMode(2);
            OverlayPanelControllerDisplayGeometry.refreshResolutionTouchMapping(controller);
        };
        if (controller.b == null) DisplayResolutionApplier.preview(width, height, dpi, controller.resolutionUi.previewOwner(token), result, controller.a);
        else DisplayResolutionApplier.previewGame(width, height, dpi, controller.resolutionUi.previewOwner(token), controller.resolutionSessionOwner, result, controller.a);
        return true;
    }

    static String resolutionFailure(OverlayPanelController controller, boolean missingAccess, boolean restoring) {
        return controller.a.getString(missingAccess
                ? com.example.guarly.cloud.resources.R.string.hd_need_access
                : restoring ? com.example.guarly.cloud.resources.R.string.hd_res_restore_fail
                : com.example.guarly.cloud.resources.R.string.hd_res_change_fail);
    }

    static void resetResolution(OverlayPanelController controller, OverlayResolutionView view) {
        if (!ownsResolutionView(controller, view)) return;
        long token = controller.resolutionUi.beginReset(view);
        if (token == 0L) return;
        final long draftRevision = view.resolutionDraftRevision;
        dt0 result = (success, missingAccess) -> {
            if (!controller.resolutionUi.finish(token, ResolutionUiState.Phase.RESETTING)) return;
            OverlayPanelControllerDisplayGeometry.refreshResolutionTouchMapping(controller);
            if (!ownsResolutionView(controller, view)) return;
            if (success && view.resolutionDraftRevision == draftRevision) view.selectOriginalResolution();
            controller.X(success ? 1 : 3, success
                    ? controller.a.getString(com.example.guarly.cloud.resources.R.string.hd_res_back_original)
                    : resolutionFailure(controller, missingAccess, true));
        };
        if (controller.b == null) DisplayResolutionApplier.j(controller.a, result);
        else DisplayResolutionApplier.resetGameResolution(controller.a, controller.resolutionSessionOwner, result);
    }

    static void closeResolutionView(OverlayPanelController controller, OverlayResolutionView view) {
        if (controller.T0 == view) controller.n();
    }

    static void cancelResolutionPreview(OverlayPanelController controller, OverlayResolutionView view) {
        requestResolutionRevert(controller, view, null, null);
    }

    static void expireResolutionPreview(OverlayPanelController controller) {
        Object owner = controller.resolutionUi.owner();
        if (owner instanceof OverlayResolutionView && controller.resolutionUi.isActive()) {
            requestResolutionRevert(controller, (OverlayResolutionView) owner,
                    controller.a.getString(com.example.guarly.cloud.resources.R.string.hd_res_timeout), null);
        }
    }

    static void cancelResolutionPreviewOnClose(OverlayPanelController controller) {
        Object owner = controller.resolutionUi.owner();
        if (owner instanceof OverlayResolutionView) {
            requestResolutionRevert(controller, (OverlayResolutionView) owner, null, null);
        }
    }

    static void requestResolutionRevert(OverlayPanelController controller, OverlayResolutionView view, String message, String priorFailure) {
        long token = controller.resolutionUi.beginRevert(view);
        if (token == 0L) return;
        submitResolutionRevert(controller, token, view, message, priorFailure);
    }

    static void submitResolutionRevert(OverlayPanelController controller, long token, OverlayResolutionView view, String message, String priorFailure) {
        controller.l.removeCallbacks(controller.Y0);
        DisplayResolutionApplier.revertPreview(controller.a, controller.resolutionUi.previewOwner(token), (success, missingAccess) -> {
            if (!controller.resolutionUi.finish(token, ResolutionUiState.Phase.REVERTING)) return;
            OverlayPanelControllerDisplayGeometry.refreshResolutionTouchMapping(controller);
            if (!ownsResolutionView(controller, view)) return;
            view.setScreenMode(0);
            if (!success) controller.X(3, resolutionFailure(controller, missingAccess, true));
            else if (priorFailure != null) controller.X(3, priorFailure);
            else if (message != null) controller.X(1, message);
        });
    }

    static void u(OverlayPanelController controller, String str, boolean keep) {
        OverlayResolutionView view = controller.T0;
        if (view == null || !ownsResolutionView(controller, view)) return;
        if (!keep) {
            requestResolutionRevert(controller, view, str, null);
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (controller.resolutionUi.isActive() && controller.resolutionUi.secondsLeft(now) == 0) {
            controller.expireResolutionPreview();
            return;
        }
        long token = controller.resolutionUi.beginKeep(view, now);
        if (token == 0L) return;
        controller.l.removeCallbacks(controller.Y0);
        dt0 result = (success, missingAccess) -> {
            if (!controller.resolutionUi.isCurrent(token, ResolutionUiState.Phase.KEEPING)) return;
            if (!success) {
                if (controller.resolutionUi.revertAfterKeepFailure(token)) {
                    submitResolutionRevert(controller, token, view, null, resolutionFailure(controller, missingAccess, false));
                }
                return;
            }
            if (!controller.resolutionUi.finish(token, ResolutionUiState.Phase.KEEPING)) return;
            OverlayPanelControllerDisplayGeometry.refreshResolutionTouchMapping(controller);
            if (!ownsResolutionView(controller, view)) return;
            view.setScreenMode(0);
            controller.X(1, str);
        };
        if (controller.b == null) DisplayResolutionApplier.confirmPreview(controller.a, controller.resolutionUi.previewOwner(token), result);
        else DisplayResolutionApplier.confirmGamePreview(controller.a, controller.resolutionUi.previewOwner(token), controller.resolutionSessionOwner, result);
    }
}
