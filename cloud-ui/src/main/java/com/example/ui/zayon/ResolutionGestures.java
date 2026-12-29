package com.example.ui.zayon;

import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.widget.OverScroller;

final class ResolutionGestures {
    static boolean onTouchEvent(OverlayResolutionView panel, MotionEvent event) {
        if (panel.isClosing) {
            return true;
        }
        int mode = panel.screenMode;
        InterpolatedFloat tryTween = panel.trialButtonTween;
        InterpolatedFloat ackTween = panel.riskAckTween;
        final OverlayResolutionBridge bridge = panel.bridge;

        if (mode != 0) {
            return ResolutionActions.handle(panel,
                    event, mode, tryTween, ackTween, bridge);
        }

        int action = event.getActionMasked();
        OverScroller scroller = panel.presetScroller;
        if (action == 0) {
            if (panel.findFocus() != null) {
                panel.dismissKeyboardAndClearFocus();
            }
            panel.mainTouchTarget =
                    panel.hitTestMainPanel(event.getX(), event.getY());
            panel.touchDownX = event.getX();
            event.getY();
            panel.isDraggingPresets = false;
            if (panel.mainTouchTarget == 2) {
                scroller.forceFinished(true);
                panel.presetScrollXAtTouchDown = panel.presetScrollX;
                VelocityTracker tracker = VelocityTracker.obtain();
                panel.flingVelocityTracker = tracker;
                tracker.addMovement(event);
            }
            return true;
        }

        if (action == 1) {
            int downTarget = panel.mainTouchTarget;
            gt0 baseInfo = panel.baseDisplayInfo;
            if (downTarget == 2) {
                panel.flingVelocityTracker.addMovement(event);
                if (panel.isDraggingPresets) {
                    panel.flingVelocityTracker.computeCurrentVelocity(1000);
                    scroller.fling(Math.round(panel.presetScrollX), 0,
                            -Math.round(panel.flingVelocityTracker.getXVelocity()),
                            0, 0, Math.round(Math.max(0.0f,
                            panel.uiScale * 502.0f)), 0, 0);
                    panel.invalidate();
                } else {
                    float scale = panel.uiScale;
                    float localX = (((event.getX() - (420.0f * scale))
                            + panel.presetScrollX) / scale) - 34.0f;
                    int idx = (int) Math.floor(localX / 160.0f);
                    if (localX >= 0.0f && idx < 8
                            && localX - (idx * 160.0f) <= 150.0f) {
                        ft0 preset = gt0.d[idx];
                        if (preset.b == 0) {
                            panel.startPresetSelectionTween(idx);
                            panel.selectedPresetIndex = idx;
                            panel.invalidate();
                        } else {
                            panel.startPresetSelectionTween(idx);
                            panel.selectedPresetIndex = idx;
                            panel.targetWidth = preset.b;
                            panel.targetHeight = preset.c;
                            panel.manualDpi = Math.min(800,
                                    Math.max(Math.min(380,
                                    baseInfo.c), preset.d));
                            if (panel.autoDpiEnabled) {
                                panel.setAutoDpi(false);
                            }
                            panel.syncEditTextsFromState();
                            panel.onResolutionInputChanged();
                        }
                    }
                }
                panel.flingVelocityTracker.recycle();
                panel.flingVelocityTracker = null;
            } else {
                ResolutionActions.release(panel, event, downTarget,
                        baseInfo, tryTween, ackTween, bridge);
            }
            panel.mainTouchTarget = 0;
            panel.isDraggingPresets = false;
            return true;
        }

        if (action == 2) {
            if (panel.mainTouchTarget == 2) {
                panel.flingVelocityTracker.addMovement(event);
                float dx = event.getX() - panel.touchDownX;
                if (!panel.isDraggingPresets
                        && Math.abs(dx) > panel.touchSlopPx) {
                    panel.isDraggingPresets = true;
                }
                if (panel.isDraggingPresets) {
                    panel.presetScrollX = Math.max(0.0f,
                            Math.min(Math.max(0.0f,
                            502.0f * panel.uiScale),
                            panel.presetScrollXAtTouchDown - dx));
                    panel.invalidate();
                    return true;
                }
            }
        } else if (action == 3) {
            VelocityTracker tracker = panel.flingVelocityTracker;
            if (tracker != null) {
                tracker.recycle();
                panel.flingVelocityTracker = null;
            }
            panel.mainTouchTarget = 0;
            panel.isDraggingPresets = false;
            return true;
        }
        return true;
    }
}
