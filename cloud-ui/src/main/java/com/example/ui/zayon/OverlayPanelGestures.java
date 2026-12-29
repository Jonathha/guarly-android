package com.example.ui.zayon;

import android.view.MotionEvent;

final class OverlayPanelGestures {
    private static final int MAIN_PANEL = 0;
    private static final int SENSITIVITY_PANEL = 2;
    static final int IDLE = 0;
    static final int SLOT = 1;
    static final int CATALOG = 2;
    static final int LEFT_SLIDER = 3;
    static final int RIGHT_SLIDER = 4;
    static final int CLOSE_BUTTON = 5;
    static final int EDIT_BUTTON = 6;
    static final int OUTSIDE = 7;

    // Preserve the press/drag/release state machine and detach callback order.
    static boolean dispatch(OverlayPanelView panel, MotionEvent motionEvent) {
        int mode = panel.O;
        if (mode == SENSITIVITY_PANEL && panel.N != null) {
            return OverlayPanelSensitivityGestures.dispatch(panel, motionEvent);
        }
        if (mode == MAIN_PANEL) {
            return main(panel, motionEvent);
        }
        return true;
    }

    static boolean main(OverlayPanelView panel, MotionEvent motionEvent) {
        float x3 = motionEvent.getX();
        float y3 = motionEvent.getY();
        int actionMasked3 = motionEvent.getActionMasked();
        if (actionMasked3 == MotionEvent.ACTION_DOWN) {
            OverlayPanelGeometry.beginMainGesture(panel, x3, y3);
        } else if (actionMasked3 == MotionEvent.ACTION_UP) {
            release(panel, x3, y3);
        } else if (actionMasked3 == MotionEvent.ACTION_MOVE) {
            move(panel, x3);
        } else if (actionMasked3 == MotionEvent.ACTION_CANCEL) {
            cancel(panel);
        }
        return true;
    }

    private static void release(OverlayPanelView panel, float x3, float y3) {
        int i8 = panel.S;
        if (i8 == CLOSE_BUTTON) {
            panel.J.c(false);
            if (panel.J.a(x3, y3)) {
                panel.t.w(null, false);
            }
        } else if (i8 == EDIT_BUTTON) {
            if (panel.J.b(x3, y3)) {
                panel.l(!panel.w);
            }
        } else if (i8 == SLOT) {
            releaseSlot(panel, x3, y3);
        } else if (i8 == CATALOG) {
            OverlayPanelSlots.releaseCatalog(panel, x3, y3);
        } else if (i8 == OUTSIDE && !panel.h(x3, y3)) {
            panel.t.w(null, false);
        }
        panel.S = IDLE;
    }

    private static void move(OverlayPanelView panel, float x3) {
        int i12 = panel.S;
        if (i12 == LEFT_SLIDER) {
            panel.I.a(x3);
            return;
        }
        if (i12 == RIGHT_SLIDER) {
            panel.I.b(x3);
            return;
        }
    }

    private static void cancel(OverlayPanelView panel) {
        if (panel.S == CLOSE_BUTTON) {
            panel.J.c(false);
        }
        panel.S = IDLE;
    }

    static void releaseSlot(OverlayPanelView panel, float x3, float y3) {
        int iB2 = panel.G.b(x3, y3);
        int i9 = panel.T;
        if (iB2 == i9) {
            int i10 = panel.u[i9];
            xm.i(panel.getContext(), new long[]{0, 8});
            dispatchSlotFeature(panel, i9, i10);
        }
    }

    // Dispatch only after the pressed and released slot indexes agree.
    private static void dispatchSlotFeature(OverlayPanelView panel, int i9, int i10) {
        if (panel.w) {
            if (i10 < 0) {
                panel.K.a(0, panel.s.a.getString(com.example.guarly.cloud.resources.R.string.tp_pl_pick_feature));
            } else {
                panel.m(i9, -1);
            }
        } else if (i10 < 0) {
            panel.l(true);
        } else if (i10 == 2) {
            panel.i(null);
        } else {
            OverlayPanelFeatureActions.activate(panel, i10);
        }
    }

    static void detach(OverlayPanelView panel) {
        // These callbacks can otherwise finish on an old panel after a modal
        // has replaced it, changing the new panel's touch window.
        panel.removeCallbacks(panel.R);
        if (panel.P != null) {
            panel.P.removeAllListeners();
            panel.P.removeAllUpdateListeners();
            panel.P.cancel();
            panel.P = null;
        }
    }
}
