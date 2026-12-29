package com.example.ui.zayon;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;
import android.view.animation.PathInterpolator;
import com.example.guarly.cloud.resources.R;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/fm0.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/fm0.smali
 *
 * Full recovery of f(...) and onDraw(Canvas) directly from fm0.smali,
 * with all resource IDs resolved to com.example.guarly.cloud.resources.R.string.* / com.example.guarly.cloud.resources.R.drawable.*.
 */
public final class TouchSensitivityPanelView extends View {
    public static final float[] j1 = {0.0f, 70.0f, 30.0f, 44.0f, 430.0f, 12.0f, 476.0f, 0.0f, 684.0f, 0.0f, 730.0f, 12.0f, 1130.0f, 44.0f, 1160.0f, 70.0f};
    public static final float[] k1 = {1160.0f, 1130.0f, 730.0f, 684.0f, 476.0f, 430.0f, 30.0f, 0.0f};
    public static final float[] l1 = {180.0f, 210.0f, 244.0f, 256.0f, 256.0f, 244.0f, 210.0f, 180.0f};
    public static final float[] m1 = {340.0f, 370.0f, 404.0f, 420.0f, 420.0f, 404.0f, 370.0f, 340.0f};
    public static final float[] n1 = {0.0f, 0.7f, 0.88f, 1.0f};
    public static final PathInterpolator o1 = new PathInterpolator(0.3f, 1.5f, 0.5f, 1.0f);
    public static final PathInterpolator p1 = new PathInterpolator(0.3f, 1.3f, 0.5f, 1.0f);
    public static final float[] q1 = {0.0f, 0.0f, 50.0f, 0.0f};
    public static final float[] r1 = {50.0f, 100.0f, 50.0f, 100.0f};

    public final FloatValueTween A;
    public final String A0;
    public final FloatValueTween B;
    public final String B0;
    public final FloatValueTween C;
    public final String C0;
    public final FloatValueTween D;
    public final String D0;
    public final FloatValueTween E;
    public final String E0;
    public final FloatValueTween F;
    public final String F0;
    public final FloatValueTween[] G;
    public final Paint H;
    public final String H0;
    public final Paint I;
    public final String I0;
    public final Paint J;
    public final String J0;
    public final Paint K;
    public final String K0;
    public final Path L;
    public final String L0;
    public Paint M;
    public final String M0;
    public Paint N;
    public final String N0;
    public Paint O;
    public final String[] O0;
    public Paint P;
    public final Paint[] P0;
    public Paint Q;
    public final float[] Q0;
    public Paint R;
    public String R0;
    public Paint S;
    public String S0;
    public Paint T;
    public int T0;
    public Paint U;
    public int U0;
    public Paint V;
    public float V0;
    public Paint W;
    public float W0;
    public final float[] X0;
    public final String[] Y0;
    public final Path Z0;
    public Paint a0;
    public final RectF a1;
    public Paint b0;
    public final RectF b1;
    public final RectF c1;
    public Paint d0;
    public final RectF d1;
    public Paint e0;
    public final ColorMatrix e1;
    public Paint f0;
    public final Paint f1;
    public TextPaint g0;
    public int g1;
    public final float h;
    public StaticLayout h0;
    public int h1;
    public final OverlayPanelView i;
    public float i0;
    public boolean i1;
    public final OverlayTheme j;
    public Bitmap j0;
    public final w20 k;
    public Paint k0;
    public boolean l;
    private boolean unsupported;
    private final String unsupportedTitle;
    private final String unsupportedDetail;
    private StaticLayout unsupportedDetailLayout;
    private float unsupportedDetailScale;
    private void drawUnsupportedDetail(Canvas canvas, float scale) {
        if (unsupportedDetailLayout == null || unsupportedDetailScale != scale) {
            unsupportedDetailLayout = SensitivityPanelWarningRenderer.detailLayout(
                    unsupportedDetail, e0, scale);
            unsupportedDetailScale = scale;
        }
        SensitivityPanelWarningRenderer.drawDetail(this, canvas, unsupportedDetailLayout);
    }

    boolean unsupportedDevice() { return accessRefresh.terminalNotice(unsupported); }
    boolean controlsAvailable() { return accessRefresh.controlsAvailable(unsupported); }
    private boolean permissionBlocked;
    boolean accessPendingOrFailed() {
        return permissionBlocked || accessRefresh.access() == SensitivityUiState.Access.UNKNOWN
                || accessRefresh.access() == SensitivityUiState.Access.QUERY_FAILED;
    }

    void updateManualTouchStatus() {
        syncUnsupportedStatus();
    }

    private void syncUnsupportedStatus() {
        String state = i.t.s.manualTouchState();
        permissionBlocked = "TOUCH_ACCESS_DENIED".equals(state);
        boolean blocked = permissionBlocked || "UNSUPPORTED_DEVICE".equals(state);
        if (unsupported != blocked) {
            unsupported = blocked;
            cancelGesture();
        }
    }
    // Never share the overlay's input/foreground workers: a delayed Binder
    // permission check must not queue or block game-state handling.
    private static final java.util.concurrent.ThreadPoolExecutor ACCESS_QUERY =
            new java.util.concurrent.ThreadPoolExecutor(0, 1, 10L, java.util.concurrent.TimeUnit.SECONDS,
                    new java.util.concurrent.ArrayBlockingQueue<>(1), runnable -> {
                        Thread thread = new Thread(runnable, "guarly-sens-ui-access");
                        thread.setDaemon(true);
                        return thread;
                    });
    private final SensitivityUiState.AccessRefresh accessRefresh = new SensitivityUiState.AccessRefresh();
    private final Runnable retryAccessQuery = this::retryAccessIfVisible;
    private void retryAccessIfVisible() {
        if (isAttachedToWindow() && (i.O == 1 || i.O == 2)) requestAccessRefresh(true, false);
    }
    private final Runnable refreshAccessTask = () -> {
        if (!isAttachedToWindow()) return;
        removeCallbacks(retryAccessQuery);
        accessRefresh.invalidateAccess();
        l = false;
        cancelGesture();
        requestAccessRefresh(true, true);
    };
    private final PrivilegeStateListener accessListener = () -> {
        if (isAttachedToWindow()) post(refreshAccessTask);
    };
    private boolean observingAccess;
    private boolean openedOnce;
    private final Runnable savedClose = this::finishSavedClose;
    public Paint l0;
    public TouchSensitivityState m;
    public Paint m0;
    public TouchSensitivityState n;
    public Paint n0;
    public boolean o;
    public Paint o0;
    public final float[] p;
    public Paint p0;
    public final long q;
    public Paint q0;
    public float r;
    public final String r0;
    public float s;
    public final String s0;
    public float t;
    public final String t0;
    public float u;
    public final String u0;
    public float v;
    public final String v0;
    public float w;
    public final String w0;
    public final FloatValueTween x;
    public final String x0;
    public final FloatValueTween y;
    public final String y0;
    public final FloatValueTween z;
    public final String z0;

    public TouchSensitivityPanelView(OverlayPanelView dm0Var, TouchSensitivityState jl0Var, float[] fArr, boolean z, w20 w20Var) {
        super(dm0Var.getContext());
        // The overlay is admitted by the Guarly KEY session; this is only the local slider range.
        this.h = 5.0f;
        this.q = SystemClock.uptimeMillis();
        this.s = 1.0f;
        this.t = 1.0f;
        this.u = 1.0f;
        this.v = 1.0f;
        this.G = new FloatValueTween[4];
        this.H = new Paint(1);
        Paint paint = new Paint(1);
        this.I = paint;
        this.J = new Paint(1);
        this.K = new Paint(1);
        this.L = new Path();
        new RectF();
        this.i0 = -1.0f;
        this.P0 = new Paint[]{new Paint(1), new Paint(1)};
        this.Q0 = new float[]{-1.0f, -1.0f};
        this.T0 = -1;
        this.U0 = -1;
        this.X0 = new float[2];
        this.Y0 = new String[2];
        this.Z0 = new Path();
        this.a1 = new RectF();
        this.b1 = new RectF();
        this.c1 = new RectF();
        this.d1 = new RectF();
        this.e1 = new ColorMatrix();
        this.f1 = new Paint(3);
        int i = 0;
        this.g1 = 0;
        this.h1 = -1;
        this.i = dm0Var;
        this.j = dm0Var.s;
        this.k = w20Var;
        // Never inherit another editor's proof; cold access is not a denial.
        this.l = false;
        this.unsupportedTitle = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_unsupported_title);
        this.unsupportedDetail = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_unsupported_sub);
        String terminalState = dm0Var.t.s.manualTouchState();
        permissionBlocked = "TOUCH_ACCESS_DENIED".equals(terminalState);
        this.unsupported = permissionBlocked || "UNSUPPORTED_DEVICE".equals(terminalState);
        this.m = jl0Var;
        this.p = fArr;
        this.n = jl0Var.a();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.MITER);
        this.x = t(this.n.a ? 1.0f : 0.0f);
        this.y = t(this.n.a ? 1.0f : 0.0f);
        this.z = t(this.n.b ? 1.0f : 0.0f);
        this.A = t(this.n.b ? 1.0f : 0.0f);
        this.B = t(q1[this.n.c]);
        this.C = t(r1[this.n.c]);
        this.D = t(this.n.c == 3 ? 1.0f : 0.0f);
        this.E = t(this.n.a ? 1.0f : 0.35f);
        this.F = t(0.0f);
        while (true) {
            FloatValueTween[] xkVarArr = this.G;
            if (i >= xkVarArr.length) {
                this.r0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_title);
                this.s0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_back);
                this.t0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_feature);
                this.u0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_heading);
                this.v0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_desc);
                this.w0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_row_enable_title);
                this.x0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_row_enable_sub);
                this.y0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_row_accel_title);
                this.z0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_row_accel_sub);
                this.A0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_game_default);
                this.B0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_cancel);
                this.C0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_save);
                this.D0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_saved);
                this.E0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_axis_y);
                this.F0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_axis_x);
                this.H0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_fire_title);
                this.I0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_fire_sub);
                this.J0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_access_title);
                this.K0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_access_sub);
                this.L0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_access_btn);
                this.M0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_summary);
                this.N0 = this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_area);
                this.O0 = new String[]{
                    this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_zone_left),
                    this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_zone_all),
                    this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_zone_right),
                    this.j.a.getString(com.example.guarly.cloud.resources.R.string.tp_sensi_zone_focus)
                };
                return;
            }
            xkVarArr[i] = t(this.n.c == i ? 1.0f : 0.0f);
            i++;
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!observingAccess) {
            i.t.s.c.b(accessListener);
            observingAccess = true;
        }
        syncUnsupportedStatus();
        requestAccessRefresh(false, false);
    }

    @Override protected void onDetachedFromWindow() {
        if (observingAccess) {
            i.t.s.c.i(accessListener);
            observingAccess = false;
        }
        removeCallbacks(refreshAccessTask);
        removeCallbacks(retryAccessQuery);
        accessRefresh.detach();
        openedOnce = false;
        l = false;
        cancelSavedClose();
        cancelGesture();
        super.onDetachedFromWindow();
    }

    // Drawing never queries Binder. Tap boundaries refresh only a stale
    // snapshot, while privilege events force a fresh background query.
    public void refreshAccess() {
        syncUnsupportedStatus();
        requestAccessRefresh(false, false);
    }

    public void refreshAccessOnOpen() {
        removeCallbacks(retryAccessQuery);
        // Explicit reopen must not display an old editor's access state.
        // First attach already started the same fresh query, so coalesce it.
        if (openedOnce || accessRefresh.access() != SensitivityUiState.Access.UNKNOWN) {
            accessRefresh.invalidateAccess();
            l = false;
            cancelGesture();
        }
        openedOnce = true;
        syncUnsupportedStatus();
        // An explicitly reopened editor observes permission once. The
        // initial onAttach and onOpen coalesce inside AccessRefresh.
        requestAccessRefresh(true, false);
    }

    private void requestAccessRefresh(boolean force, boolean changedSignal) {
        if (!isAttachedToWindow() || i.t.M || i.t.z != i || i.N != this) return;
        syncUnsupportedStatus();
        if (!SensitivityUiState.requestAccessSnapshot(unsupportedDevice(), force, changedSignal)) return;
        final android.os.Handler handler = getHandler();
        if (handler == null) return;
        final long token = accessRefresh.begin(SystemClock.uptimeMillis(), force, changedSignal);
        if (token == 0L) return;
        try {
            ACCESS_QUERY.execute(() -> {
                Boolean available;
                try {
                    // This is just an access snapshot, not input discovery.
                    // Invalidate stale same-Binder evidence after a real
                    // external permission change without repeatedly probing.
                    i.t.s.refreshManualTouchAuthorization();
                    available = i.t.s.c.d();
                }
                catch (RuntimeException | LinkageError failure) {
                    available = null;
                    com.example.data.logs.AppLogStore.error("overlay", "Falha ao consultar acesso da sensibilidade", failure);
                }
                final Boolean result = available;
                handler.post(() -> {
                    if (!accessRefresh.finish(token, SystemClock.uptimeMillis())) return;
                    if (!isAttachedToWindow() || i.t.M || i.t.z != i || i.N != this) return;
                    if (accessRefresh.consumeDirty()) {
                        requestAccessRefresh(true, false);
                        return;
                    }
                    syncUnsupportedStatus();
                    accessRefresh.publish(result);
                    l = Boolean.TRUE.equals(result);
                    if (!l) cancelGesture();
                    invalidate();
                    if (result == null) scheduleAccessRetry();
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException busy) {
            // One global pending query is enough; retry this visible editor
            // without requiring a new tap or another app launch.
            accessRefresh.rejected(token);
            accessRefresh.publish(null);
            l = false;
            cancelGesture();
            scheduleAccessRetry();
        }
    }

    private void scheduleAccessRetry() {
        removeCallbacks(retryAccessQuery);
        long delay = accessRefresh.retryDelay();
        if (delay >= 0L) postDelayed(retryAccessQuery, delay);
    }

    public void cancelGesture() {
        g1 = 0;
        h1 = -1;
        invalidate();
    }

    public void cancelSavedClose() {
        removeCallbacks(savedClose);
        i1 = false;
    }

    public void scheduleSavedClose() {
        cancelSavedClose();
        i1 = true;
        if (!postDelayed(savedClose, 650L)) finishSavedClose();
    }

    public void finishSavedClose() {
        if (!SensitivityUiState.ownsSaveClose(i.t.z, i, i.N, this, i.O, i1, i.t.M)) {
            i1 = false;
            return;
        }
        i1 = false;
        i.c();
    }

    // Recalculate only the existing preview geometry when display size or the
    // focus-control position changes; never rewrite the actual profile.
    public void refreshPreview() {
        OverlayTheme theme = i.t.j;
        OverlayControlConfig control = i.t.k.b(2);
        SensitivityPreviewMotion.updateGeometry(theme, control, p);
    }

    public final void a(float f) {
        SensitivityPanelChromeRenderer.panelOutline(this, f);
    }

    public final void b(Canvas canvas, float f, float f2, float f3, float f4, float f5, int i) {
        SensitivityPanelPaintSetup.filledPolygon(this, canvas, f, f2, f3, f4, f5, i);
    }

    public final void c(float f, float f2, float f3, float f4, float f5) {
        SensitivityPanelSliderRenderer.polygon(this, f, f2, f3, f4, f5);
    }

    public final void d(Canvas canvas, float f, float f2) {
        SensitivityPanelChromeRenderer.diamond(this, canvas, f, f2);
    }

    public final void e(float f, boolean z) {
        float previous = z ? this.n.e[this.n.c] : this.n.d[this.n.c];
        p(SensitivityUiState.slider(f - m(802.0f), this.j.c * 248.0f, previous), z);
    }

    public final void f(float f, float f2, Canvas canvas, String str, String str2, boolean z, boolean z2) {
        SensitivityPanelSliderRenderer.value(this, f, f2, canvas, str, str2, z, z2);
    }

    public final void g(Canvas canvas, float f, float f2, String str, boolean z) {
        SensitivityPanelSliderRenderer.stepButton(this, canvas, f, f2, str, z);
    }

    public final void h(Canvas canvas, float[] fArr) {
        SensitivityPanelPaintSetup.accentOutline(this, canvas, fArr);
    }

    public final int i(float f, float f2) {
        OverlayPanelView dm0Var = this.i;
        if (f >= dm0Var.a(1206.0f) && f <= dm0Var.a(1252.0f) && f2 >= dm0Var.b(14.0f) && f2 <= dm0Var.b(54.0f)) {
            return 14;
        }
        if (j(f, f2, 52.0f, 62.0f, (this.N.measureText(this.s0) / this.j.c) + 24.0f, 20.0f)) {
            return 1;
        }
        boolean z = controlsAvailable();
        if (!z && !permissionBlocked && accessRefresh.warningActionAvailable(unsupported) && j(f, f2, 390.0f, 160.0f, 380.0f, 104.0f)) {
            return 15;
        }
        if (!z) {
            return 0;
        }
        float lineCount = SensitivityPanelChromeRenderer.firstRowTop(this.h0);
        if (j(f, f2, 52.0f, lineCount, 366.0f, 61.1f)) {
            return 2;
        }
        if (j(f, f2, 52.0f, lineCount + 73.1f, 366.0f, 61.1f)) {
            return 3;
        }
        if (this.n.a && j(f, f2, 452.0f, 182.0f, 256.0f, 32.0f)) {
            return 4;
        }
        if (j(f, f2, 459.0f, 251.75f, 110.0f, 44.0f)) {
            return 5;
        }
        if (j(f, f2, 581.0f, 251.75f, 120.0f, 44.0f)) {
            return 6;
        }
        if (j(f, f2, 744.0f, 104.0f, 44.0f, 38.0f)) {
            return 7;
        }
        if (j(f, f2, 1064.0f, 104.0f, 44.0f, 38.0f)) {
            return 8;
        }
        if (j(f, f2, 802.0f, 108.0f, 248.0f, 30.0f)) {
            return 9;
        }
        if (j(f, f2, 744.0f, 194.0f, 44.0f, 38.0f)) {
            return 10;
        }
        if (j(f, f2, 1064.0f, 194.0f, 44.0f, 38.0f)) {
            return 11;
        }
        if (j(f, f2, 802.0f, 198.0f, 248.0f, 30.0f)) {
            return 12;
        }
        return j(f, f2, 744.0f, 246.0f, 364.0f, 61.1f) ? 13 : 0;
    }

    public final boolean j(float f, float f2, float f3, float f4, float f5, float f6) {
        float f7 = f2 - (this.w * this.j.c);
        return f >= m(f3) && f <= m(f3 + f5) && f7 >= n(f4) && f7 <= n(f4 + f6);
    }

    public final void k(float[] fArr) {
        SensitivityPanelChromeRenderer.polyline(this, fArr);
    }

    public final void l(Canvas canvas, float f, float f2, float f3, float f4, int i, Paint paint) {
        SensitivityPanelSliderRenderer.track(this, canvas, f, f2, f3, f4, i, paint);
    }

    public final float m(float f) {
        return this.i.a(f + 60.0f);
    }

    public final float n(float f) {
        return this.i.b(f + 10.0f);
    }

    public final void o() {
        OverlayTheme ck0Var = this.j;
        float f = ck0Var.c;
        if (!Float.isFinite(f) || f <= 0f) return;
        refreshPreview();
        cancelGesture();
        SensitivityPanelPaintSetup.primaryText(this, ck0Var, f);
        this.unsupportedDetailLayout = null;
        SensitivityPanelPaintSetup.remainingPaints(this, ck0Var, f);
    }

    @Override // android.view.View
    public final void onDraw(Canvas canvas) {
        if (this.M == null) {
            return;
        }
        long jUptimeMillis = SystemClock.uptimeMillis();
        Path path = this.L;
        OverlayTheme ck0Var = this.j;
        SensitivityPanelChromeRenderer.backdrop(this, canvas, path, ck0Var);

        Paint paintStroke = this.I;
        Paint paintFill = this.J;
        SensitivityPanelChromeRenderer.frame(this, canvas, path, ck0Var, paintStroke, paintFill);

        float f3 = this.v;
        if (f3 > 0.0f) {
            int iAlpha2 = Math.round(td1.e(f3) * 255.0f);
            boolean z = controlsAvailable();
            if (!z) {
                iAlpha2 = Math.round(iAlpha2 * 0.35f);
            }
            int iSave2 = iAlpha2 < 255 ? canvas.saveLayerAlpha(0.0f, 0.0f, getWidth(), getHeight(), iAlpha2) : canvas.save();
            canvas.translate(0.0f, this.w * ck0Var.c);

            SensitivityPanelChromeRenderer.header(this, canvas, ck0Var);
            float fScale2 = ck0Var.c;
            int iAccent2 = ck0Var.q;
            int iWarn = ck0Var.F;
            int iTextDark = ck0Var.y;
            Paint paintIcon = this.K;
            SensitivityPanelChromeRenderer.description(this, canvas, path, ck0Var, paintFill, fScale2, iAccent2, iTextDark, paintIcon);

            float fScale3 = ck0Var.c;
            int iWhite = ck0Var.r;
            SensitivityPanelPreviewRenderer.preview(this, canvas, path, ck0Var, paintFill, paintStroke, iAccent2, iTextDark, iWhite, jUptimeMillis);

            SensitivityPanelActionsRenderer.summary(this, canvas);

            SensitivityPanelActionsRenderer.actions(this, canvas, path, ck0Var, paintFill, paintIcon, iAccent2, iWarn, iTextDark, iWhite, fScale3);

            canvas.restoreToCount(iSave2);

            if (!z && this.v > 0.0f) {
                float fWarnScale = ck0Var.c;
                SensitivityPanelWarningRenderer.backdrop(this, canvas, ck0Var);
                boolean awaitingAccess = accessPendingOrFailed();
                int warningColor = awaitingAccess ? iAccent2 : iWarn;
                SensitivityPanelWarningRenderer.outline(this, canvas, path, paintStroke, paintIcon,
                        fWarnScale, warningColor, awaitingAccess);
                if (awaitingAccess) {
                    String status = this.j.a.getString(accessRefresh.access() == SensitivityUiState.Access.UNKNOWN
                            ? com.example.guarly.cloud.resources.R.string.sh_checking
                            : com.example.guarly.cloud.resources.R.string.gl_pa_unavailable);
                    SensitivityPanelWarningRenderer.status(this, canvas, status);
                } else if (unsupportedDevice()) {
                    // Preserve the existing card geometry and use fitted text
                    // for each locale; never overlap the dismiss button.
                    SensitivityPanelWarningRenderer.fittedTitle(this, canvas, unsupportedTitle, fWarnScale);
                    drawUnsupportedDetail(canvas, fWarnScale);
                } else {
                    SensitivityPanelWarningRenderer.accessText(this, canvas);
                }
                if (!awaitingAccess) {
                    String warningAction = unsupportedDevice() ? this.s0 : this.L0;
                    SensitivityPanelWarningRenderer.button(this, canvas, paintFill, warningAction, fWarnScale, iWarn);
                }
            }
        }
        postInvalidateDelayed(33L - (SystemClock.uptimeMillis() % 33L));
    }

    public final void p(float f, boolean z) {
        TouchSensitivityState jl0Var = this.n;
        float previous = z ? jl0Var.e[jl0Var.c] : jl0Var.d[jl0Var.c];
        float fMax = SensitivityUiState.clamp(f, previous);
        if (z) {
            jl0Var.e[jl0Var.c] = fMax;
        } else {
            jl0Var.d[jl0Var.c] = fMax;
        }
        invalidate();
    }

    public final void q(int i) {
        TouchSensitivityState jl0Var = this.n;
        if (i < 0 || i >= this.G.length || i == jl0Var.c) {
            return;
        }
        jl0Var.c = i;
        SensitivityPreviewMotion.animateZone(this, i);
    }

    public final void r(Canvas canvas, float f, float f2, float f3, String str, String str2, String str3, float f4, float f5) {
        SensitivityPanelActionsRenderer.row(this, canvas, f, f2, f3, str, str2, str3, f4, f5);
    }

    public final int s(float f) {
        if (!Float.isFinite(this.j.c) || this.j.c <= 0f) return -1;
        return SensitivityUiState.zoneAt((f - m(452.0f)) / this.j.c, this.G.length);
    }

    public final FloatValueTween t(float f) {
        return new FloatValueTween(f, new OverlayValueCallback(14, this));
    }
}
