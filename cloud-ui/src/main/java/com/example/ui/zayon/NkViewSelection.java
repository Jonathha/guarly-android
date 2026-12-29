package com.example.ui.zayon;

import android.graphics.Color;
import android.view.VelocityTracker;

/** Color selection, touch target resolution and gesture cleanup. */
public abstract class NkViewSelection extends NkViewControls {
    NkViewSelection(OverlayTheme ck0Var, ok okVar, nk0 nk0Var) {
        super(ck0Var, okVar, nk0Var);
    }

    public final void c(float f) {
        this.L0 = td1.e(((((f - y()) / this.h) - 146.0f) - 11.0f) / 359.0f);
        w();
    }

    public final void e(boolean z) {
        if (this.H0) {
            this.H0 = false;
            ok okVar = this.i;
            if (z) {
                okVar.k = okVar.n | (-16777216);
                okVar.l = true;
                okVar.d = ok.o;
                this.N0.forceFinished(true);
                this.P0 = g();
            }
            okVar.m = false;
            invalidate();
            this.j.a(z);
        }
    }

    public final void m() {
        removeCallbacks(this.Z0);
        VelocityTracker velocityTracker = this.R0;
        if (velocityTracker != null) {
            velocityTracker.recycle();
            this.R0 = null;
        }
        this.S0 = 0;
        this.X0 = false;
    }

    public final int n(float f, float f2) {
        float fY = f - y();
        float f3 = this.h;
        float f4 = fY / f3;
        float fZ = (f2 - z()) / f3;
        if (f4 < 0.0f || fZ < 0.0f || f4 > 560.0f || fZ > 520.0f) {
            return 1;
        }
        if (f4 < 113.0f) {
            return 2;
        }
        if (Math.abs(f4 - 463.0f) <= 20.0f && Math.abs(fZ - 32.0f) <= 20.0f) {
            return 4;
        }
        if (f4 >= 484.0f && f4 <= 542.0f && Math.abs(fZ - 32.0f) <= 20.0f) {
            return 5;
        }
        if (this.H0 && f4 >= 131.0f && f4 <= 542.0f && fZ >= 58.0f && fZ <= 446.0f) {
            if (NkTouchGesture.o(f4, fZ, 140.0f, 67.0f, this.V + 12.0f, 52.0f)) {
                return 11;
            }
            float f5 = this.W;
            if (NkTouchGesture.o(f4, fZ, (527.0f - f5) - 6.0f, 67.0f, f5 + 12.0f, 52.0f)) {
                return 12;
            }
            float f6 = f4 - 250.0f;
            float f7 = fZ - 229.0f;
            if ((f7 * f7) + (f6 * f6) <= 13456.0f) {
                return 13;
            }
            return NkTouchGesture.o(f4, fZ, 138.0f, 341.0f, 397.0f, 56.299988f) ? 14 : 15;
        }
        if (f4 >= 364.0f && f4 <= 550.0f) {
            if (fZ >= 52.0f && fZ < 102.3f) {
                return 6;
            }
            if (fZ >= 102.3f && fZ < 152.6f) {
                return 7;
            }
            if (fZ >= 152.6f && fZ < 202.90001f) {
                return 9;
            }
            if (fZ >= 202.90001f && fZ < 253.20001f) {
                return 10;
            }
            for (int i = 0; i < 5; i++) {
                float[] fArrJ = NkTouchGesture.j(i);
                if (NkTouchGesture.o(f4, fZ, fArrJ[0] - 3.0f, fArrJ[1] - 3.0f, 58.666668f, 46.0f)) {
                    this.T0 = i;
                    return 8;
                }
            }
        }
        return (fZ < 456.0f || fZ > 512.0f || f4 < 123.0f || f4 > 550.0f) ? 0 : 3;
    }

    public final void w() {
        float f = this.J0;
        float[] fArr = this.I0;
        fArr[0] = f;
        fArr[1] = this.K0;
        fArr[2] = this.L0;
        int iHSVToColor = Color.HSVToColor(fArr);
        ok okVar = this.i;
        if (iHSVToColor == okVar.n) {
            invalidate();
            return;
        }
        okVar.n = iHSVToColor;
        invalidate();
        this.j.a(false);
    }

    public final void x(float f, float f2) {
        float fY = f - y();
        float f3 = this.h;
        float fZ = (((f2 - z()) / f3) - 229.0f) / 104.0f;
        double d = ((fY / f3) - 250.0f) / 104.0f;
        float fHypot = (float) Math.hypot(d, fZ);
        this.K0 = Math.min(1.0f, fHypot);
        if (fHypot > 0.0f) {
            this.J0 = (float) ((Math.toDegrees(Math.atan2(d, -fZ)) + 360.0d) % 360.0d);
        }
        w();
    }
}
