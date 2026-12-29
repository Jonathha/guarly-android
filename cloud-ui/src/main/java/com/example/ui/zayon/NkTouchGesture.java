package com.example.ui.zayon;

import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.widget.OverScroller;

/** Pointer-down and movement handling with the same event-consumption contract. */
final class NkTouchGesture {

    private NkTouchGesture() {}

    static boolean down(nk view, MotionEvent motionEvent) {
        int i;
        OverScroller overScroller = view.N0;
        OverScroller overScroller2 = view.M0;
        view.S0 = view.n(motionEvent.getX(), motionEvent.getY());
        view.U0 = motionEvent.getX();
        view.V0 = motionEvent.getY();
        view.X0 = false;
        int i2 = view.S0;
        if (i2 == 2 || i2 == 3) {
            if (i2 == 2) {
                overScroller = overScroller2;
            }
            overScroller.forceFinished(true);
            view.W0 = view.S0 == 2 ? view.O0 : view.P0;
            VelocityTracker velocityTrackerObtain = VelocityTracker.obtain();
            view.R0 = velocityTrackerObtain;
            velocityTrackerObtain.addMovement(motionEvent);
            return true;
        }
        boolean zP = nk.p(i2);
        int i3 = view.S0;
        if (zP) {
            view.u(i3, motionEvent.getX());
            return true;
        }
        if (i3 == 13) {
            view.x(motionEvent.getX(), motionEvent.getY());
            return true;
        }
        if (i3 == 14) {
            view.c(motionEvent.getX());
            return true;
        }
        if (i3 == 8 && (i = view.T0) != 2) {
            view.q(i);
            view.postDelayed(view.Z0, 350L);
        }
        return true;
    }

    static boolean move(nk view, MotionEvent motionEvent) {
        float x;
        float f;
        int i5 = view.S0;
        if (i5 == 2 || i5 == 3) {
            VelocityTracker velocityTracker3 = view.R0;
            if (velocityTracker3 != null) {
                velocityTracker3.addMovement(motionEvent);
            }
            if (view.S0 == 2) {
                x = motionEvent.getY();
                f = view.V0;
            } else {
                x = motionEvent.getX();
                f = view.U0;
            }
            float f4 = x - f;
            if (!view.X0 && Math.abs(f4) > view.Q0) {
                view.X0 = true;
            }
            if (view.X0) {
                if (view.S0 == 2) {
                    view.O0 = Math.max(0.0f, Math.min(view.s(), view.W0 - f4));
                } else {
                    view.P0 = Math.max(0.0f, Math.min(view.g(), view.W0 - f4));
                }
                view.invalidate();
                return true;
            }
        } else {
            boolean zP2 = nk.p(i5);
            int i6 = view.S0;
            if (zP2) {
                view.u(i6, motionEvent.getX());
                return true;
            }
            if (i6 == 13) {
                view.x(motionEvent.getX(), motionEvent.getY());
                return true;
            }
            if (i6 == 14) {
                view.c(motionEvent.getX());
                return true;
            }
        }
        return true;
    }
    public static float[] j(int i) {
        int i2;
        int i3;
        if (i == 1) {
            i2 = 0;
        } else {
            i2 = i == 3 ? 2 : 1;
        }
        if (i == 0) {
            i3 = 0;
        } else {
            i3 = i == 4 ? 2 : 1;
        }
        return new float[]{(i2 * 58.666668f) + 372.0f, (i3 * 46.0f) + 259.2f};
    }

    public static boolean o(float f, float f2, float f3, float f4, float f5, float f6) {
        return f >= f3 && f <= f3 + f5 && f2 >= f4 && f2 <= f4 + f6;
    }

    public static boolean p(int i) {
        return i == 6 || i == 7 || i == 9 || i == 10;
    }
}
