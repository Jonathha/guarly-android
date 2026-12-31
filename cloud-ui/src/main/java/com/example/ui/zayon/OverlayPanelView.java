package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.view.MotionEvent;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

/* JADX INFO: loaded from: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/dm0.smali */
public final class OverlayPanelView extends FrameLayout {
    public static final PathInterpolator V = new PathInterpolator(0.2f, 1.5f, 0.4f, 1.0f);
    public static final PathInterpolator W = new PathInterpolator(0.2f, 1.6f, 0.4f, 1.0f);
    public static final PathInterpolator a0 = new PathInterpolator(0.2f, 1.3f, 0.4f, 1.0f);
    public static final PathInterpolator b0 = new PathInterpolator(0.2f, 1.4f, 0.4f, 1.0f);
    public static final PathInterpolator c0 = new PathInterpolator(0.42f, 0.0f, 1.0f, 1.0f);
    public static final PathInterpolator d0 = new PathInterpolator(0.0f, 0.0f, 0.58f, 1.0f);
    public static final PathInterpolator e0 = AnimInterpolators.i;
    public static final PathInterpolator f0 = new PathInterpolator(0.3f, 1.15f, 0.5f, 1.0f);
    public static final PathInterpolator g0 = new PathInterpolator(0.5f, 0.0f, 0.3f, 1.0f);
    public static final PathInterpolator h0 = new PathInterpolator(0.2f, 0.9f, 0.3f, 1.0f);
    public static final float[] i0 = {0.0f, 30.0f, 430.0f, 476.0f, 684.0f, 730.0f, 1130.0f, 1160.0f, 1160.0f, 1130.0f, 730.0f, 684.0f, 476.0f, 430.0f, 30.0f, 0.0f};
    public static final float[] j0 = {70.0f, 44.0f, 12.0f, 0.0f, 0.0f, 12.0f, 44.0f, 70.0f};
    public static final float[] k0 = {180.0f, 210.0f, 244.0f, 256.0f, 256.0f, 244.0f, 210.0f, 180.0f};
    public static final float[] l0 = {340.0f, 370.0f, 404.0f, 420.0f, 420.0f, 404.0f, 370.0f, 340.0f};
    public int A;
    public int B;
    public int C;
    public int D;
    public final OverlayHudFrameView E;
    public final OverlayFpsGaugeView F;
    public final OverlayFeatureSlotsView G;
    public final OverlayFeatureCatalogView H;
    public final OverlaySlidersView I;
    public final OverlayControlsView J;
    public final OverlayToastView K;
    public final FrameLayout L;
    public final TouchSensitivityState M;
    public TouchSensitivityPanelView N;
    public int O;
    public ValueAnimator P;
    public long Q;
    public final OverlayTickTask R;
    public int S;
    public int T;
    public boolean U;
    public boolean h;
    public boolean i;
    public boolean j;
    public boolean k;
    public final boolean[] l;
    public boolean m;
    public String n;
    public boolean o;
    public boolean p;
    public boolean q;
    public boolean r;
    public final OverlayTheme s;
    public final OverlayPanelController t;
    public final int[] u;
    public final int v;
    public boolean w;
    public float x;
    public long y;
    public int z;

    public OverlayPanelView(OverlayTheme ck0Var, int[] iArr, TouchSensitivityState jl0Var, OverlayPanelController dl0Var) {
        super(ck0Var.a);
        this.l = new boolean[2];
        this.y = -1L;
        this.z = -1;
        this.A = -1;
        this.B = -1;
        this.C = 64;
        this.D = 72;
        this.O = 0;
        this.R = new OverlayTickTask(15, this);
        this.S = 0;
        this.T = -1;
        this.s = ck0Var;
        this.t = dl0Var;
        this.u = iArr;
        this.M = jl0Var;
        this.k = jl0Var.a;
        this.v = 12;
        setClipChildren(false);
        setClipToPadding(false);
        this.E = new OverlayHudFrameView(s, new OverlayHudFrameView.FrameValues() {
            @Override public float expansion() { return x; }
            @Override public int ramPercent() { return A; }
            @Override public int cpuPercent() { return B; }
        });
        this.F = new OverlayFpsGaugeView(s, () -> z);
        this.G = new OverlayFeatureSlotsView(this);
        this.H = new OverlayFeatureCatalogView(this);
        this.I = new OverlaySlidersView(this);
        this.J = new OverlayControlsView(s, new OverlayControlsView.VisualValues() {
            @Override public float expansion() { return x; }
            @Override public boolean editing() { return w; }
        }, b0, d0);
        this.K = new OverlayToastView(getContext(), ck0Var);
        this.L = new FrameLayout(ck0Var.a);
        OverlayPanelGeometry.attach(this);
    }

    public final float a(float f) { return OverlayPanelGeometry.scaleX(this, f); }
    public final float b(float f) { return f * this.s.c; }

    public final void c() { OverlayPanelMotion.closeSensitivity(this); }
    public final boolean d(float f, float f2, float[] fArr, float f3) {
        return OverlayPanelGeometry.containsHud(this, f, f2, fArr, f3);
    }
    public final int e(int i) { return OverlayPanelSlots.indexOf(this, i); }
    public final void f() { OverlayPanelSensitivityGestures.invalidateChildren(this); }
    public final void g(float f, float f2) { OverlayPanelMotion.transformContent(this, f, f2); }
    public final boolean h(float f, float f2) { return OverlayPanelGeometry.containsMain(this, f, f2); }
    public final void i(TouchSensitivityState state) { OverlayPanelMotion.openSensitivity(this, state); }
    public final void j() { OverlayPanelPaint.refresh(this); }
    public final void k(long j, OverlayPanelAnimator animator, Runnable runnable) {
        OverlayPanelMotion.animate(this, j, animator, runnable);
    }
    public final void l(boolean z) { OverlayPanelSlots.setEditing(this, z); }
    public final void m(int i, int i2) { OverlayPanelSlots.assign(this, i, i2); }

    public final void n(int i, String str) {
        this.K.a(i, str);
    }
    public final void o() { OverlayPanelGeometry.resize(this); }

    @Override protected void onDetachedFromWindow() {
        OverlayPanelGestures.detach(this);
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    public final boolean onTouchEvent(MotionEvent event) {
        return t != null && OverlayPanelGestures.dispatch(this, event);
    }
}
