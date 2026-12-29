package com.example.ui.zayon;

import android.view.MotionEvent;
import android.widget.FrameLayout;

final class OverlayPanelSensitivityGestures {

    // Modal gesture routing is kept separate from main-panel slot events.
    static boolean dispatch(OverlayPanelView panel, MotionEvent motionEvent) {
        float x = motionEvent.getX();
        float y = motionEvent.getY();
        int actionMasked = motionEvent.getActionMasked();
        if (actionMasked == MotionEvent.ACTION_POINTER_DOWN || actionMasked == MotionEvent.ACTION_POINTER_UP) {
            panel.U = false;
            panel.N.cancelGesture();
            return true;
        }
        if (actionMasked == MotionEvent.ACTION_DOWN) {
            panel.U = (panel.d(x, y, OverlayPanelView.l0, 0.0f) || panel.J.a(x, y)) ? false : true;
        }
        if (!panel.U) {
            TouchSensitivityPanelView fm0Var = panel.N;
            if (actionMasked == MotionEvent.ACTION_DOWN || actionMasked == MotionEvent.ACTION_UP) {
                fm0Var.refreshAccess();
            }
            if (!fm0Var.i1) {
                if (actionMasked == MotionEvent.ACTION_DOWN) {
                    fm0Var.cancelGesture();
                    if (!SensitivityUiState.allowed(fm0Var.controlsAvailable(), fm0Var.i(x, y))) {
                        // The terminal unsupported state already has its own
                        // in-panel explanation. Do not pop the activation toast.
                        if (!fm0Var.unsupportedDevice() && !fm0Var.accessPendingOrFailed()) {
                            android.widget.Toast.makeText(panel.getContext(),
                                    fm0Var.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_need_shell_toast),
                                    android.widget.Toast.LENGTH_SHORT).show();
                        }
                        return true;
                    }
                }
                float x2 = motionEvent.getX();
                float y2 = motionEvent.getY();
                int actionMasked2 = motionEvent.getActionMasked();
                if (actionMasked2 == MotionEvent.ACTION_DOWN) {
                    return press(fm0Var, x2, y2);
                }
                if (actionMasked2 == MotionEvent.ACTION_UP) {
                    int i5 = fm0Var.g1;
                    fm0Var.g1 = 0;
                    fm0Var.invalidate();
                    if (i5 != 9 && i5 != 12 && i5 != 0
                            && SensitivityUiState.allowed(fm0Var.controlsAvailable(), i5)
                            && fm0Var.i(x2, y2) == i5) {
                        return OverlayPanelSensitivityActions.release(panel, fm0Var, i5, x2);
                    }
                } else if (actionMasked2 == MotionEvent.ACTION_MOVE) {
                    return move(fm0Var, x2);
                } else if (actionMasked2 == MotionEvent.ACTION_CANCEL) {
                    fm0Var.cancelGesture();
                    return true;
                }
            }
        } else if (actionMasked == MotionEvent.ACTION_UP) {
            panel.U = false;
            if (!panel.d(x, y, OverlayPanelView.l0, 0.0f)) {
                panel.c();
                return true;
            }
        } else if (actionMasked == MotionEvent.ACTION_CANCEL) {
            panel.U = false;
            return true;
        }
        return true;
    }

    // Record both control and sub-selection from the same ACTION_DOWN.
    static boolean press(TouchSensitivityPanelView fm0Var, float x2, float y2) {
        int i3 = fm0Var.i(x2, y2);
        fm0Var.g1 = i3;
        fm0Var.h1 = i3 == 4 ? fm0Var.s(x2) : -1;
        int i4 = fm0Var.g1;
        if (i4 == 9) {
            fm0Var.e(x2, true);
        } else if (i4 == 12) {
            fm0Var.e(x2, false);
        }
        fm0Var.invalidate();
        return true;
    }

    // A drag is applied only while control access remains available.
    static boolean move(TouchSensitivityPanelView fm0Var, float x2) {
        int i7 = fm0Var.g1;
        if (!fm0Var.controlsAvailable()) {
            fm0Var.cancelGesture();
            return true;
        }
        if (i7 == 9) {
            fm0Var.e(x2, true);
            return true;
        }
        if (i7 == 12) {
            fm0Var.e(x2, false);
            return true;
        }
        return true;
    }

    static void invalidateChildren(OverlayPanelView panel) {
        int i = 0;
        while (true) {
            FrameLayout frameLayout = panel.L;
            if (i >= frameLayout.getChildCount()) {
                break;
            }
            frameLayout.getChildAt(i).invalidate();
            i++;
        }
        TouchSensitivityPanelView fm0Var = panel.N;
        if (fm0Var != null) {
            fm0Var.invalidate();
        }
    }
}
