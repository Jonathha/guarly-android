package com.example.ui.zayon;

import android.graphics.Color;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.ViewPropertyAnimator;
import android.widget.OverScroller;

/** Release selection, fling, and close actions, preserving callback ordering. */
final class NkTouchRelease {
    private NkTouchRelease() {}

    static boolean release(nk view, MotionEvent motionEvent) {
        VelocityTracker velocityTracker;
        float interpolation;
        OverScroller overScroller = view.N0;
        OverScroller overScroller2 = view.M0;
        int i4 = view.S0;
        ok okVar = view.i;
        nk0 nk0Var = view.j;
        if (i4 == 2 || i4 == 3) {
            VelocityTracker velocityTracker2 = view.R0;
            if (velocityTracker2 != null) {
                velocityTracker2.addMovement(motionEvent);
            }
            if (!view.X0 || (velocityTracker = view.R0) == null) {
                float f2 = view.h;
                if (i4 == 2) {
                    float y = (((motionEvent.getY() - view.z()) + view.O0) / f2) - 14.0f;
                    int iFloor = (int) Math.floor(y / 80.0f);
                    float x2 = (motionEvent.getX() - view.y()) / f2;
                    if (y >= 0.0f && iFloor < qk.i && y - (iFloor * 80.0f) <= 72.0f && x2 >= 10.0f && x2 <= 102.0f && iFloor != okVar.c) {
                        okVar.c = iFloor;
                        view.invalidate();
                        nk0Var.a(true);
                    }
                } else {
                    float x3 = (((motionEvent.getX() - view.y()) + view.P0) / f2) - 131.0f;
                    int iFloor2 = (int) Math.floor(x3 / 50.0f);
                    if (x3 >= 0.0f && iFloor2 < view.h() && x3 - (iFloor2 * 50.0f) <= 38.0f) {
                        if (iFloor2 == view.h() - 1) {
                            int iB = (okVar.l ? okVar.k : okVar.b()) | (-16777216);
                            float[] fArr = view.I0;
                            Color.colorToHSV(iB, fArr);
                            view.J0 = fArr[0];
                            view.K0 = fArr[1];
                            view.L0 = fArr[2];
                            view.H0 = true;
                            okVar.n = iB;
                            okVar.m = true;
                            view.invalidate();
                            nk0Var.a(false);
                        } else if (view.H0 || iFloor2 != okVar.d) {
                            view.H0 = false;
                            okVar.m = false;
                            okVar.d = iFloor2;
                            view.invalidate();
                            nk0Var.a(true);
                        }
                    }
                }
            } else {
                velocityTracker.computeCurrentVelocity(1000);
                if (i4 == 2) {
                    overScroller2.fling(0, Math.round(view.O0), 0, -Math.round(view.R0.getYVelocity()), 0, 0, 0, Math.round(view.s()));
                } else {
                    overScroller.fling(Math.round(view.P0), 0, -Math.round(view.R0.getXVelocity()), 0, 0, Math.round(view.g()), 0, 0);
                }
                view.invalidate();
            }
        } else if (view.n(motionEvent.getX(), motionEvent.getY()) == i4) {
            if (i4 == 1) {
                if (!view.Y0) {
                    view.Y0 = true;
                    view.e(false);
                    view.m();
                    view.setPivotX(view.getWidth() / 2.0f);
                    view.setPivotY(view.getHeight() / 2.0f);
                    ViewPropertyAnimator interpolator = view.animate().alpha(0.0f).scaleX(0.97f).scaleY(0.97f).setDuration(160L).setInterpolator(AnimInterpolators.a);
                    interpolator.withEndAction(OverlayCloseAction.forOwner(
                            () -> nk0Var.a.m0 == view, nk0Var.a::h)).start();
                }
            } else if (i4 == 4) {
                if (view.H0) {
                    view.H0 = false;
                    okVar.m = false;
                }
                okVar.c = 2;
                okVar.d = 8;
                okVar.e = 10;
                okVar.f = 100;
                okVar.g = 0;
                okVar.h = 0;
                okVar.j = 0;
                okVar.i = 0;
                okVar.m = false;
                view.invalidate();
                nk0Var.a(true);
            } else if (i4 == 5) {
                boolean z = okVar.b;
                okVar.b = !z;
                if (view.G0 < 0) {
                    interpolation = view.F0;
                } else {
                    float fE = td1.e((SystemClock.uptimeMillis() - view.G0) / 300.0f);
                    float f3 = view.E0;
                    interpolation = (AnimInterpolators.b.getInterpolation(fE) * (view.F0 - f3)) + f3;
                }
                view.E0 = interpolation;
                view.F0 = !z ? 30.0f : 4.0f;
                view.G0 = SystemClock.uptimeMillis();
                view.invalidate();
                nk0Var.a(true);
            } else if (i4 == 11) {
                view.e(false);
            } else if (i4 == 12) {
                view.e(true);
            } else if (i4 == 8 && view.T0 == 2 && (okVar.i != 0 || okVar.j != 0)) {
                okVar.j = 0;
                okVar.i = 0;
                view.invalidate();
                nk0Var.a(true);
            }
        }
        if (nk.p(i4) || i4 == 8) {
            nk0Var.a(true);
        }
        view.m();
        return true;
    }
}
