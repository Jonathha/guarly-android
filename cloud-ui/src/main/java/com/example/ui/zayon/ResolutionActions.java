package com.example.ui.zayon;

import android.content.Context;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.ViewPropertyAnimator;
import com.example.guarly.cloud.resources.R;

final class ResolutionActions {
    static boolean handle(OverlayResolutionView panel, MotionEvent event, int mode,
            InterpolatedFloat tryTween, InterpolatedFloat ackTween, OverlayResolutionBridge bridge) {
        int action = event.getActionMasked();
        if (action == 0) {
            panel.dialogTouchTarget = panel.hitTestDialog(event.getX(), event.getY());
            return true;
        }
        if (action == 1) {
            int hit = panel.hitTestDialog(event.getX(), event.getY());
            if (hit == panel.dialogTouchTarget) {
                long now = SystemClock.uptimeMillis();
                final OverlayPanelController controller = bridge.a;
                if (mode == 1 && controller.resolutionUi.isBusy()) {
                    if (hit == 2 && controller.resolutionUi.isApplying(panel)) {
                        controller.cancelResolutionPreview(panel);
                    }
                } else if (hit == 1) {
                    boolean prevAck = panel.riskAcknowledged;
                    panel.riskAcknowledged = !prevAck;
                    ackTween.c(!prevAck ? 1.0f : 0.0f, now);
                    tryTween.c(panel.riskAcknowledged ? 1.0f : 0.0f, now);
                    panel.invalidate();
                } else if (hit == 2) {
                    panel.setScreenMode(0);
                } else if (hit == 3) {
                    if (panel.riskAcknowledged) {
                        if (controller.beginResolutionPreview(panel, panel.targetWidth, panel.targetHeight, panel.getEffectiveDpi())) {
                            tryTween.c(0.0f, now);
                            panel.invalidate();
                        }
                    }
                } else if (hit == 4) {
                    controller.u(controller.a.getString(R.string.hd_res_reverted), false);
                } else if (hit == 5 && controller.resolutionUi.isActive()) {
                    int width = panel.previewWidth();
                    int height = panel.previewHeight();
                    int dpi = panel.previewDpi();
                    String desc = panel.formatTargetResolution();
                    Context ctx = controller.a;
                    gt0 base = gt0.a(ctx);
                    boolean isDefault = Math.min(width, height) == base.a && Math.max(width, height) == base.b && dpi == base.c;
                    controller.u(isDefault ? ctx.getString(R.string.hd_res_back_original) : ctx.getString(R.string.hd_res_saved, desc), true);
                }
            }
            panel.dialogTouchTarget = 0;
            return true;
        }
        if (action == 3) {
            panel.dialogTouchTarget = 0;
            return true;
        }
        return true;
    }

    static void release(OverlayResolutionView panel, MotionEvent event, int downTarget, gt0 baseInfo,
            InterpolatedFloat tryTween, InterpolatedFloat ackTween, OverlayResolutionBridge bridge) {
        int upTarget = panel.hitTestMainPanel(event.getX(), event.getY());
        if (upTarget == downTarget) {
            if (downTarget == 1 || downTarget == 7) {
                if (!panel.isClosing) {
                    panel.isClosing = true;
                    panel.dismissKeyboardAndClearFocus();
                    panel.setPivotX(panel.getWidth() / 2.0f);
                    panel.setPivotY(panel.getHeight() / 2.0f);
                    ViewPropertyAnimator anim = panel.animate().alpha(0.0f).scaleX(0.97f).scaleY(0.97f).setDuration(160L).setInterpolator(AnimInterpolators.a);
                    anim.withEndAction(() -> bridge.a.closeResolutionView(panel)).start();
                }
            } else if (downTarget == 3) {
                int tmp = panel.targetWidth;
                panel.targetWidth = panel.targetHeight;
                panel.targetHeight = tmp;
                float nextAngle = panel.swapRotationAngle + 180.0f;
                panel.swapRotationAngle = nextAngle;
                panel.swapRotationTween.c(nextAngle, SystemClock.uptimeMillis());
                panel.syncEditTextsFromState();
                panel.onResolutionInputChanged();
            } else if (downTarget == 4) {
                panel.setAutoDpi(!panel.autoDpiEnabled);
                panel.isUpdatingEditTexts = true;
                OverlayResolutionView.setEditTextNumber(panel.dpiEditText, panel.getEffectiveDpi());
                panel.isUpdatingEditTexts = false;
                panel.onResolutionInputChanged();
                DisplayResolutionApplier.i(bridge.a.a).edit().putBoolean("set_rec", panel.autoDpiEnabled).apply();
            } else if (downTarget == 6 && !bridge.a.resolutionUi.isBusy()) {
                final OverlayPanelController controller = bridge.a;
                if (!DisplayResolutionApplier.f(controller.a)) {
                    controller.X(3, panel.getContext().getString(R.string.hd_need_access));
                } else {
                    controller.resetResolution(panel);
                }
            } else if (downTarget == 8 && panel.validationStatus.h != 2 && !bridge.a.resolutionUi.isBusy()) {
                String target = panel.formatTargetResolution();
                String active = bridge.a();
                OverlayPanelController controller = bridge.a;
                if (target.equals(active)
                        && bridge.actualMetricsMatch(panel.targetWidth, panel.targetHeight, panel.getEffectiveDpi())) {
                    controller.X(1, panel.getContext().getString(R.string.hd_res_in_use));
                } else if (DisplayResolutionApplier.f(controller.a)) {
                    panel.dismissKeyboardAndClearFocus();
                    panel.riskAcknowledged = false;
                    ackTween.e = 0.0f;
                    ackTween.d = 0.0f;
                    ackTween.f = -1L;
                    tryTween.e = 0.0f;
                    tryTween.d = 0.0f;
                    tryTween.f = -1L;
                    panel.setScreenMode(1);
                } else {
                    controller.X(3, panel.getContext().getString(R.string.hd_need_access));
                }
            }
        }
    }
}
