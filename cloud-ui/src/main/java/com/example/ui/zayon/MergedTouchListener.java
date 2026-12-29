package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.content.SharedPreferences;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/s40.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/s40.smali
 *
 * PARTIAL, on purpose. R8-merged OnTouchListener; rebuilt active cases:
 *   case 0 (:pswitch_3) -> HomeFragment press feedback on com.example.guarly.cloud.resources.R.id.home_add_game
 *   case 2 (:pswitch_1) -> OverlayPanelController floating ball drag/dock touch handler (OverlayService)
 *   case 3 (:pswitch_0) -> OverlayResolutionView EditText focus/IME activation handler
 *   default              -> zy0 EditText focus/IME activation handler (sound slot editor)
 * Renamed from s40 (R8-obfuscated name); behavior unchanged.
 */
public final /* synthetic */ class MergedTouchListener implements View.OnTouchListener {
    private float originalX, originalY;
    private String originalDock;
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;

    public /* synthetic */ MergedTouchListener(int i, Object obj) {
        this.h = i;
        this.i = obj;
    }

    @Override // android.view.View.OnTouchListener
    public final boolean onTouch(View view, MotionEvent motionEvent) {
        ValueAnimator valueAnimator;
        int i = this.h;
        Object obj = this.i;
        switch (i) {
            case 2:
                OverlayPanelController dl0Var = (OverlayPanelController) obj;
                OverlayTheme ck0Var = dl0Var.j;
                if (dl0Var.z != null) {
                    return false;
                }
                float f = ck0Var.e;
                int actionMasked3 = motionEvent.getActionMasked();
                if (actionMasked3 == 0) {
                    originalX = dl0Var.C;
                    originalY = dl0Var.D;
                    originalDock = dl0Var.E;
                    dl0Var.R = motionEvent.getRawX();
                    dl0Var.S = motionEvent.getRawY();
                    dl0Var.T = false;
                    dl0Var.U = true;
                    dl0Var.Y(true);
                    return true;
                }
                if (actionMasked3 != 1) {
                    if (actionMasked3 == 2) {
                        if (!dl0Var.U) {
                            return true;
                        }
                        if (!dl0Var.T && Math.hypot(motionEvent.getRawX() - dl0Var.R, motionEvent.getRawY() - dl0Var.S) < ck0Var.b * 6.0f) {
                            return true;
                        }
                        if (!dl0Var.T && (valueAnimator = dl0Var.I) != null) {
                            valueAnimator.cancel();
                        }
                        if (!dl0Var.T) {
                            dl0Var.v();
                        }
                        dl0Var.T = true;
                        dl0Var.C = (motionEvent.getRawX() / f) - (dl0Var.F / 2.0f);
                        dl0Var.D = (motionEvent.getRawY() / f) - (dl0Var.F / 2.0f);
                        dl0Var.E = "";
                        dl0Var.g();
                        dl0Var.d(dl0Var.d0());
                        final EdgeDockGuideView g51Var = dl0Var.u;
                        String strH0 = dl0Var.h0();
                        String str = g51Var.B;
                        if (strH0 == null) {
                            if (str == null) {
                                return true;
                            }
                        } else if (strH0.equals(str)) {
                            return true;
                        }
                        g51Var.B = strH0;
                        final float f2 = "top".equals(strH0) ? 1.0f : 0.4f;
                        final float f3 = "left".equals(strH0) ? 1.0f : 0.4f;
                        final float f4 = "right".equals(strH0) ? 1.0f : 0.4f;
                        final float f5 = g51Var.y;
                        final float f6 = g51Var.z;
                        final float f7 = g51Var.A;
                        hd.d(g51Var.C);
                        g51Var.C = hd.t(0.0f, 1.0f, 200L, 0L, AnimInterpolators.h, new FloatTweenCallback() {
                            @Override // defpackage.FloatTweenCallback
                            public final void h(float f8) {
                                g51Var.y = pj.w(f2, f5, f8, f5);
                                g51Var.z = pj.w(f3, f6, f8, f6);
                                g51Var.A = pj.w(f4, f7, f8, f7);
                                g51Var.invalidate();
                            }
                        });
                        return true;
                    }
                    if (actionMasked3 != 3) {
                        return true;
                    }
                }
                if (!dl0Var.U) {
                    return true;
                }
                dl0Var.U = false;
                dl0Var.Y(false);
                if (!dl0Var.T) {
                    if (motionEvent.getActionMasked() != 1) {
                        return true;
                    }
                    dl0Var.U();
                    return true;
                }
                if (actionMasked3 == MotionEvent.ACTION_CANCEL) {
                    dl0Var.T = false;
                    dl0Var.C = originalX;
                    dl0Var.D = originalY;
                    dl0Var.E = originalDock;
                    dl0Var.d(dl0Var.d0());
                    return true;
                }
                String strH1 = dl0Var.h0();
                String str2 = strH1 != null ? strH1 : "";
                dl0Var.E = str2;
                ((SharedPreferences) dl0Var.k.i).edit().putFloat("ball_x", dl0Var.C).putFloat("ball_y", dl0Var.D).putString("ball_dock", str2).apply();
                if (strH1 == null) {
                    return true;
                }
                dl0Var.c(dl0Var.d0());
                return true;
            case 3:
                OverlayResolutionView resolutionView = (OverlayResolutionView) obj;
                if (motionEvent.getActionMasked() == 0 && view.isEnabled()) {
                    EditText editText = (EditText) view;
                    if (resolutionView.hasWindowFocus()) {
                        editText.requestFocus();
                        InputMethodManager inputMethodManager = (InputMethodManager) resolutionView.getContext().getSystemService("input_method");
                        if (inputMethodManager != null) {
                            inputMethodManager.showSoftInput(editText, 0);
                        }
                    } else {
                        resolutionView.pendingFocusEditText = editText;
                        resolutionView.bridge.b(true);
                    }
                }
                return false;
            default:
                return false;
        }
    }
}
