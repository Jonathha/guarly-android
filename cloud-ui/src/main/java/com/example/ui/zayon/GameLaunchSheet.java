package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.view.ViewCompat;
import com.example.guarly.cloud.resources.R;
import com.example.ui.zayon.ZyBox;
import com.example.ui.zayon.ZyTextView;
import com.example.ui.zayon.modemain.ChevronsView;
import com.example.ui.zayon.modemain.HoldButtonView;
import com.example.ui.zayon.modemain.PosterView;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import com.example.ui.zayon.gamespace.GameEntry;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/vf0.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/vf0.smali
 *
 * Corrections verified against vf0.smali:
 * - Replaced JADX inline listener copies of uf0 (invalid "this.i = this")
 *   with clean anonymous View.OnClickListener instances capturing GameLaunchSheet.this.
 * - Numeric resource IDs replaced by named R constants.
 * Renamed from vf0 (R8-obfuscated name).
 */
public final class GameLaunchSheet extends FrameLayout {
    private final android.app.Activity launchActivity;
    private static final long HOLD_DURATION_MS = 900L;
    private static final float[] CHEVRON_THRESHOLDS = {0.2f, 0.55f, 0.9f};
    private final Runnable holdFrame = this::advanceHold;
    private long holdStartedAt;
    private boolean holding;
    private GameLaunchAction pendingLaunch;
    private boolean ready = true;
    private boolean waitingForSession;
    private final Runnable resetAfterLaunch = new GameLaunchSheetRunnable(this, 0);

    public final ImageView A;
    public final TextView B;
    public final TextView C;
    public final HoldButtonView D;
    public final ChevronsView E;
    public final int F;
    public final int G;
    public final int H;
    public final int I;
    public final int J;
    public final int K;
    public final int L;
    public boolean M;
    public boolean N;
    public boolean P;
    public float Q;
    public GameEntry R;
    private long posterGeneration;
    private ValueAnimator modeSlide;
    private ValueAnimator modeTint;
    public ValueAnimator V;
    public ValueAnimator W;
    public boolean c0;
    public boolean d0;
    public float e0;
    public final boolean[] f0;
    public final HashMap g0;
    public final float h;
    public final GameCatalogCache i;
    public final View j;
    public final View k;
    public final View l;
    public final TextView m;
    public final ImageView n;
    public final PosterView o;
    public final TextView p;
    public final TextView q;
    public final TextView r;
    public final TextView s;
    public final TextView t;
    public final TextView u;
    public final View v;
    public final ZyBox w;
    public final ZyBox x;
    public final LinearLayout y;
    public final ImageView z;

    public OnSheetVisibilityListener visibilityListener;

    public interface OnSheetVisibilityListener {
        void onVisibilityChanged(boolean open);
    }

    public GameLaunchSheet(Context context) {
        super(com.example.cloud.ui.CloudResources.wrap(context), null);
        this.launchActivity = findActivity(context);
        context = getContext();
        this.P = true;
        this.e0 = 1.0f;
        this.f0 = new boolean[3];
        // Each poster retains a full-size ARGB image and its blurred copy.
        // Keep the current and last used pair without recycling a displayed bitmap.
        this.g0 = new LinkedHashMap<String, Bitmap[]>(4, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, Bitmap[]> eldest) {
                return size() > 2;
            }
        };
        this.h = getResources().getDisplayMetrics().density;
        this.i = GameCatalogCache.b(context);

        setClipChildren(false);
        this.F = c(com.example.guarly.cloud.resources.R.color.zy_accent);
        this.G = c(com.example.guarly.cloud.resources.R.color.zy_on_accent);
        this.H = c(com.example.guarly.cloud.resources.R.color.zy_text_off);
        this.I = c(com.example.guarly.cloud.resources.R.color.zy_text_hi);
        this.J = c(com.example.guarly.cloud.resources.R.color.zy_text_mute);
        this.K = c(com.example.guarly.cloud.resources.R.color.zy_on_accent_70);
        this.L = c(com.example.guarly.cloud.resources.R.color.zy_accent_12);
        View view = new View(context);
        this.j = view;
        view.setBackgroundColor(c(com.example.guarly.cloud.resources.R.color.zy_scrim));
        view.setAlpha(0.0f);
        view.setOnClickListener(new View.OnClickListener() {
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                GameLaunchSheet.this.b();
            }
        });
        addView(view, new FrameLayout.LayoutParams(-1, -1));
        LayoutInflater layoutInflaterFrom = LayoutInflater.from(getContext());
        View viewInflate = layoutInflaterFrom.inflate(com.example.guarly.cloud.resources.R.layout.mode_main_sheet, (ViewGroup) this, false);
        this.k = viewInflate;
        addView(viewInflate);
        viewInflate.setVisibility(4);
        View viewInflate2 = layoutInflaterFrom.inflate(com.example.guarly.cloud.resources.R.layout.mode_main_toast, (ViewGroup) this, false);
        this.l = viewInflate2;
        addView(viewInflate2);
        this.m = (TextView) viewInflate2.findViewById(com.example.guarly.cloud.resources.R.id.lm_toast_text);
        this.n = (ImageView) viewInflate2.findViewById(com.example.guarly.cloud.resources.R.id.lm_toast_icon);
        this.o = (PosterView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_poster);
        this.p = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_name);
        this.q = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_time);
        this.r = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_cost);
        this.v = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_cost_coin);
        this.y = (LinearLayout) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_feats);
        this.w = (ZyBox) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_seg_ind);
        this.z = (ImageView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_seg_gs_icon);
        this.A = (ImageView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_seg_d_icon);
        this.B = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_seg_gs_text);
        this.C = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_seg_d_text);
        HoldButtonView holdButtonView = (HoldButtonView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_hold);
        this.D = holdButtonView;
        this.x = (ZyBox) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_hold_box);
        this.s = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_hold_label);
        this.t = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_hold_sub);
        this.u = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_hold_pct);
        this.E = (ChevronsView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_chevrons);
        viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_handle).setOnClickListener(new View.OnClickListener() {
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                GameLaunchSheet.this.b();
            }
        });
        viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_seg_gs).setOnClickListener(new View.OnClickListener() {
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                GameLaunchSheet.this.f(true, true);
            }
        });
        viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_seg_d).setOnClickListener(new View.OnClickListener() {
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                GameLaunchSheet.this.f(false, true);
            }
        });
        w.addOnLayoutChangeListener((indicator, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft) {
                hd.d(modeSlide);
                indicator.setTranslationX(modeOffset());
            }
        });
        View viewFindViewById = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.lm_content);
        MergedBottomInsetsListener m00Var = new MergedBottomInsetsListener(viewFindViewById.getPaddingBottom(), 3);
        ViewCompat.setOnApplyWindowInsetsListener(viewFindViewById, m00Var);
        holdButtonView.setOnTouchListener(this::onHoldTouch);
        f(true, false);
        a(false);
    }

    private static android.app.Activity findActivity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof android.app.Activity) return (android.app.Activity) context;
            Context next = ((ContextWrapper) context).getBaseContext();
            if (next == context) break;
            context = next;
        }
        return context instanceof android.app.Activity ? (android.app.Activity) context : null;
    }

    android.app.Activity launchActivity() { return launchActivity; }

    public void setLaunchEnabled(boolean enabled) {
        ready = enabled;
        if (!ready && !P) cancelHold();
        D.setEnabled(P || ready);
        D.setAlpha(D.isEnabled() ? 1f : .55f);
        if (ready && waitingForSession) {
            waitingForSession = false;
            post(pendingLaunch);
        }
    }

    void enterGameSpace(GameEntry entry) {
        if (!M || !N || !isAttachedToWindow()) return;
        if (!ready) {
            waitingForSession = true;
            s.setText(com.example.guarly.cloud.resources.R.string.gs_checking_token);
            u.setText("");
            return;
        }
        cancelHold();
        if (launchActivity != null) {
            com.example.ui.zayon.gamespace.GameSpaceActivity.open(
                    launchActivity, entry.a, this::d);
        }
    }

    private boolean onHoldTouch(View button, MotionEvent event) {
        if (!this.M || this.N) {
            return true;
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN && !holding) {
            hd.d(this.V);
            hd.d(this.W);
            holdStartedAt = event.getEventTime();
            holding = true;
            this.Q = 0f;
            a(false);
            postOnAnimation(holdFrame);
        } else if (holding) {
            boolean inside = event.getX() >= 0 && event.getX() < button.getWidth()
                    && event.getY() >= 0 && event.getY() < button.getHeight();
            // The finger may lift after the deadline but before the next frame.
            if (action == MotionEvent.ACTION_UP && inside
                    && event.getEventTime() - holdStartedAt >= HOLD_DURATION_MS) {
                finishHold();
            } else if (action != MotionEvent.ACTION_MOVE || !inside) {
                cancelHold();
            }
        }
        return true;
    }

    private void advanceHold() {
        if (!holding) {
            return;
        }
        // The system animator scale must not shorten the required press.
        long elapsed = SystemClock.uptimeMillis() - holdStartedAt;
        if (elapsed >= HOLD_DURATION_MS) {
            finishHold();
            return;
        }
        this.Q = elapsed / (float) HOLD_DURATION_MS;
        a(false);
        postOnAnimation(holdFrame);
    }

    private void finishHold() {
        removeCallbacks(holdFrame);
        holding = false;
        this.N = true;
        this.Q = 1f;
        a(false);
        pendingLaunch = new GameLaunchAction(this, this.R, this.P);
        if (P) {
            if (ready) postOnAnimation(pendingLaunch);
            else enterGameSpace(R);
        } else {
            postDelayed(pendingLaunch, 800L);
            postDelayed(resetAfterLaunch, 2600L);
        }
    }

    private void cancelHold() {
        if (!holding && pendingLaunch == null) {
            return;
        }
        removeCallbacks(holdFrame);
        if (pendingLaunch != null) {
            removeCallbacks(pendingLaunch);
            removeCallbacks(resetAfterLaunch);
            pendingLaunch = null;
        }
        holding = false;
        waitingForSession = false;
        this.N = false;
        this.Q = 0f;
        a(true);
    }

    public final void a(boolean z) {
        float f = this.N ? 1.0f : this.Q;
        int i = 1;
        boolean z2 = f > 0.0f;
        HoldButtonView holdButtonView = this.D;
        if (z) {
            hd.d(this.V);
            this.V = hd.t(holdButtonView.getFill(), 0.0f, 350L, 0L, AnimInterpolators.a, progress -> {
                holdButtonView.fillProgress = progress;
                holdButtonView.stripeOffset = 0.0f;
                holdButtonView.invalidate();
            });
            hd.d(this.W);
            this.W = hd.t(1.0f, 0.0f, 200L, 0L, AnimInterpolators.h, new id0(this, holdButtonView.getGlowBlur(), holdButtonView.getGlowAlpha(), 1));
        } else {
            float fRound = Math.round(160.0f * f);
            float f2 = this.h;
            holdButtonView.fillProgress = f;
            holdButtonView.stripeOffset = fRound * f2;
            holdButtonView.glowBlur = z2 ? Math.round((30.0f * f) + 10.0f) * f2 : 0f;
            holdButtonView.glowAlpha = z2 ? (0.4f * f) + 0.15f : 0f;
            holdButtonView.invalidate();
        }
        CharSequence label = getContext().getText(this.N ? com.example.guarly.cloud.resources.R.string.gl_mm_launching
                : holding ? com.example.guarly.cloud.resources.R.string.gl_mm_keep_holding : com.example.guarly.cloud.resources.R.string.gl_mm_hold_to_play);
        TextView textView = this.s;
        if (!TextUtils.equals(label, textView.getText())) {
            textView.setText(label);
        }
        String percent = this.N ? "100%" : holding ? (int) (100f * f) + "%" : "";
        TextView textView2 = this.u;
        if (!TextUtils.equals(percent, textView2.getText())) {
            textView2.setText(percent);
        }
        boolean z4 = this.c0;
        int i2 = this.G;
        if (z2 != z4) {
            this.c0 = z2;
            ZyBox zyBox = this.x;
            hd.g(zyBox.getBg(), z2 ? i2 : this.L, 250L, AnimInterpolators.h, new ZyBoxAnimationCallback(zyBox, 2));
        }
        boolean overHalf = f > 0.55f;
        boolean z6 = this.d0;
        int i3 = this.I;
        if (overHalf != z6) {
            this.d0 = overHalf;
            hd.t(0.0f, 1.0f, 200L, 0L, AnimInterpolators.h, new rf0(this, textView.getCurrentTextColor(), overHalf ? i2 : i3, this.t.getCurrentTextColor(), overHalf ? this.K : this.J, 0));
        }
        if (!overHalf) {
            i2 = i3;
        }
        textView2.setTextColor(i2);
        for (int i4 = 0; i4 < CHEVRON_THRESHOLDS.length; i4++) {
            boolean z7 = f >= CHEVRON_THRESHOLDS[i4];
            boolean[] zArr = this.f0;
            if (z7 != zArr[i4]) {
                zArr[i4] = z7;
                final int index = i4;
                hd.t(this.E.j[index], z7 ? 1.0f : 0.3f, 200L, 0L, AnimInterpolators.h, alpha -> {
                    E.j[index] = alpha;
                    E.invalidate();
                });
            }
        }
        float f3 = holding ? 0.985f : 1.0f;
        if (f3 != this.e0) {
            this.e0 = f3;
            holdButtonView.animate().scaleX(f3).scaleY(f3).setDuration(200L).setInterpolator(AnimInterpolators.h).start();
        }
    }

    public final void b() {
        if (!this.M) {
            return;
        }
        cancelHold();
        d();
    }

    public final int c(int i) {
        return getContext().getColor(i);
    }

    public final void setOnSheetVisibilityListener(OnSheetVisibilityListener listener) {
        this.visibilityListener = listener;
    }

    public final void show(GameEntry entry) {
        if (entry == null || this.M) {
            return;
        }
        removeCallbacks(resetAfterLaunch);
        this.l.animate().cancel();
        this.l.setAlpha(0f);
        this.R = entry;
        final long generation = ++posterGeneration;
        this.p.setText(entry.b);
        this.q.setText(entry.d);
        Bitmap[] bitmapArr = (Bitmap[]) this.g0.get(entry.a);
        Bitmap bitmap = bitmapArr == null ? null : bitmapArr[0];
        Bitmap bitmap2 = bitmapArr != null ? bitmapArr[1] : null;
        PosterView posterView = this.o;
        posterView.h = bitmap;
        posterView.i = bitmap2;
        posterView.invalidate();
        PosterView.a(posterView);
        if (bitmapArr == null) {
            posterView.post(() -> loadPoster(entry, generation));
        }
        f(true, false);
        this.Q = 0.0f;
        holding = false;
        this.N = false;
        hd.d(this.V);
        hd.d(this.W);
        HoldButtonView holdButtonView = this.D;
        holdButtonView.fillProgress = 0.0f;
        holdButtonView.stripeOffset = 0.0f;
        holdButtonView.invalidate();
        holdButtonView.glowBlur = 0.0f;
        holdButtonView.glowAlpha = 0.0f;
        holdButtonView.invalidate();
        holdButtonView.animate().cancel();
        holdButtonView.setScaleX(1.0f);
        holdButtonView.setScaleY(1.0f);
        this.e0 = 1.0f;
        this.c0 = false;
        this.d0 = false;
        this.x.setBg(this.L);
        int textHi = this.I;
        this.s.setTextColor(textHi);
        this.t.setTextColor(this.J);
        this.u.setTextColor(textHi);
        this.u.setText("");
        this.s.setText(com.example.guarly.cloud.resources.R.string.gl_mm_hold_to_play);
        for (int i = 0; i < 3; i++) {
            this.f0[i] = false;
            this.E.j[i] = 0.3f;
            this.E.invalidate();
        }
        this.M = true;
        if (this.visibilityListener != null) {
            this.visibilityListener.onVisibilityChanged(true);
        }
        j.animate().cancel();
        j.animate().alpha(1f).setDuration(180L).start();
        g();
    }

    long posterGeneration() { return posterGeneration; }

    boolean acceptsPoster(GameEntry entry, long generation) {
        return M && R == entry && posterGeneration == generation && isAttachedToWindow();
    }

    private void loadPoster(GameEntry entry, long generation) {
        if (!acceptsPoster(entry, generation)) return;
        final int width = o.getWidth() > 0 ? o.getWidth() : getWidth();
        final int height = Math.round(h * 250.0f);
        if (width <= 0) return;
        // Reuse the catalog's existing worker/UI dispatch without leaving a
        // reference to this screen in the host's mixed callback classes.
        Consumer<Object> onIcon = raw -> {
            if (!acceptsPoster(entry, generation)) return;
            Bitmap bitmap = (Bitmap) raw;
            Callable<Bitmap[]> render = () -> renderPoster(bitmap, width, height);
            i.submit(render, new q40(this, entry, 1));
        };
        i.submit(new GameIconLoadCallable(i, entry, width), onIcon);
    }

    private Bitmap[] renderPoster(Bitmap bitmap, int width, int height) {
        if (bitmap == null || width <= 0 || height <= 0) return null;
        Bitmap primary = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(primary);
        canvas.drawColor(getContext().getColor(com.example.guarly.cloud.resources.R.color.zy_sheet));
        float expandedHeight = 60.0f * h + height;
        float side = Math.max(width, expandedHeight);
        float x = (width - side) * 0.5f;
        float y = pj.w(expandedHeight, side, 0.3f, -30.0f * h);
        ColorMatrix saturation = new ColorMatrix();
        saturation.setSaturation(1.15f);
        ColorMatrix brightness = new ColorMatrix();
        brightness.setScale(0.8f, 0.8f, 0.8f, 1.0f);
        saturation.postConcat(brightness);
        Paint imagePaint = new Paint(2);
        imagePaint.setColorFilter(new ColorMatrixColorFilter(saturation));
        canvas.drawBitmap(bitmap, (Rect) null, new RectF(x, y, x + side, side + y), imagePaint);
        Paint shade = new Paint();
        shade.setShader(PosterView.b(getContext(), height));
        canvas.drawRect(0.0f, 0.0f, width, height, shade);
        Bitmap blurred = Bitmap.createScaledBitmap(primary, Math.max(1, Math.round(width * 0.5f)),
                Math.max(1, Math.round(height * 0.5f)), true);
        kg1.b(blurred, h * 10.0f * 0.5f);
        return new Bitmap[]{primary, blurred};
    }

    public final void d() {
        pendingLaunch = null;
        this.M = false;
        if (this.visibilityListener != null) {
            this.visibilityListener.onVisibilityChanged(false);
        }
        j.animate().cancel();
        j.animate().alpha(0f).setDuration(150L).start();
        k.animate().cancel();
        final long closingGeneration = posterGeneration;
        k.animate().translationY(24f * h).alpha(0f).setDuration(160L)
                .withEndAction(() -> {
                    if (!M && posterGeneration == closingGeneration) {
                        k.setVisibility(INVISIBLE);
                        releaseHiddenPosters();
                    }
                }).start();
    }

    /** Drop disposable artwork only after the sheet is hidden. */
    private void releaseHiddenPosters() {
        if (M) return;
        g0.clear();
        o.h = null;
        o.i = null;
        o.invalidate();
    }

    @Override // android.view.ViewGroup, android.view.View
    public final boolean dispatchTouchEvent(MotionEvent motionEvent) {
        if (this.M) {
            return super.dispatchTouchEvent(motionEvent);
        }
        return false;
    }

    private float modeOffset() {
        if (P) return 0f;
        int distance = ((View) w.getParent()).getWidth() - w.getWidth();
        return w.getLayoutDirection() == LAYOUT_DIRECTION_RTL ? -distance : distance;
    }

    public final void f(boolean z, boolean z2) {
        int i;
        String string;
        int i2;
        GameLaunchSheet gameLaunchSheet = this;
        if (z2 && (holding || this.N || gameLaunchSheet.P == z)) {
            return;
        }
        gameLaunchSheet.P = z;
        setLaunchEnabled(ready);
        float f = 0.0f;
        ZyBox zyBox = gameLaunchSheet.w;
        hd.d(modeSlide);
        hd.d(modeTint);
        float width = modeOffset();
        boolean z3 = gameLaunchSheet.P;
        int i3 = gameLaunchSheet.G;
        int i4 = gameLaunchSheet.H;
        int i5 = i3;
        if (!z3) {
            i3 = i4;
        }
        if (z3) {
            i5 = i4;
        }
        TextView textView = gameLaunchSheet.C;
        TextView textView2 = gameLaunchSheet.B;
        if (z2) {
            modeSlide = hd.t(zyBox.getTranslationX(), width, 400L, 0L, AnimInterpolators.a, new ZyBoxAnimationCallback(zyBox, 3));
            i = i4;
            modeTint = hd.t(0.0f, 1.0f, 300L, 0L, AnimInterpolators.h, new rf0(gameLaunchSheet, textView2.getCurrentTextColor(), i3, textView.getCurrentTextColor(), i5, 1));
        } else {
            i = i4;
            zyBox.setTranslationX(width);
            textView2.setTextColor(i3);
            gameLaunchSheet.z.setColorFilter(i3);
            textView.setTextColor(i5);
            gameLaunchSheet.A.setColorFilter(i5);
        }
        boolean unlimited = gameLaunchSheet.P && com.example.license.CreditsClient.hasUnlimited(gameLaunchSheet.getContext());
        if (gameLaunchSheet.P) {
            string = unlimited ? "∞" : String.valueOf(com.example.license.CreditsClient.GAME_SPACE_COST);
        } else {
            string = gameLaunchSheet.getContext().getString(com.example.guarly.cloud.resources.R.string.gl_mm_free);
        }
        gameLaunchSheet.r.setText(string);
        gameLaunchSheet.v.setVisibility(gameLaunchSheet.P && !unlimited ? 0 : 8);
        gameLaunchSheet.t.setText(gameLaunchSheet.getContext().getString(gameLaunchSheet.P ? com.example.guarly.cloud.resources.R.string.gl_mm_via_gamespace : com.example.guarly.cloud.resources.R.string.gl_mm_open_direct));
        LinearLayout linearLayout = gameLaunchSheet.y;
        linearLayout.removeAllViews();
        boolean z4 = gameLaunchSheet.P;
        boolean roundBorder = true;
        String[] strArr = z4 ? new String[]{"touch_app", "layers"} : new String[]{"block"};
        int[] iArr = z4 ? new int[]{com.example.guarly.cloud.resources.R.string.gl_mm_feat_touch, com.example.guarly.cloud.resources.R.string.gl_mm_feat_overlay} : new int[]{com.example.guarly.cloud.resources.R.string.gl_mm_feat_none};
        int iC = gameLaunchSheet.c(z4 ? com.example.guarly.cloud.resources.R.color.zy_accent_10 : com.example.guarly.cloud.resources.R.color.zy_white_05);
        int iC2 = gameLaunchSheet.c(gameLaunchSheet.P ? com.example.guarly.cloud.resources.R.color.zy_accent_25 : com.example.guarly.cloud.resources.R.color.zy_white_08);
        boolean z6 = gameLaunchSheet.P;
        int i7 = z6 ? gameLaunchSheet.F : i;
        int iC3 = gameLaunchSheet.c(z6 ? com.example.guarly.cloud.resources.R.color.zy_text_hi : com.example.guarly.cloud.resources.R.color.zy_text_soft);
        int i8 = 0;
        while (i8 < strArr.length) {
            ZyBox zyBoxC = ZyBox.c(gameLaunchSheet.getContext(), f, roundBorder, 1.0f);
            zyBoxC.setBg(iC);
            zyBoxC.setBorderColor(iC2);
            float f2 = gameLaunchSheet.h;
            float f3 = 5.0f * f2;
            zyBoxC.setPadding(Math.round(8.0f * f2), Math.round(f3), Math.round(10.0f * f2), Math.round(f3));
            LinearLayout linearLayout2 = new LinearLayout(getContext());
            linearLayout2.setOrientation(0);
            linearLayout2.setGravity(16);
            ImageView imageView = new ImageView(getContext());
            String str = strArr[i8];
            str.getClass();
            if (str.equals("layers")) {
                i2 = com.example.guarly.cloud.resources.R.drawable.ic_layers;
            } else {
                i2 = !str.equals("touch_app") ? com.example.guarly.cloud.resources.R.drawable.ic_block : com.example.guarly.cloud.resources.R.drawable.ic_touch_app;
            }
            imageView.setImageResource(i2);
            imageView.setColorFilter(i7);
            float f4 = 14.0f * f2;
            int i9 = iC;
            linearLayout2.addView(imageView, new LinearLayout.LayoutParams(Math.round(f4), Math.round(f4)));
            ZyTextView zyTextView = new ZyTextView(getContext());
            zyTextView.setText(iArr[i8]);
            zyTextView.setTextSize(2, 12.0f);
            zyTextView.setTypeface(FontResourcesCompat.a(getContext(), com.example.guarly.cloud.resources.R.font.chakra_petch_semibold));
            zyTextView.setTextColor(iC3);
            zyTextView.setMaxLines(1);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
            layoutParams.setMarginStart(Math.round(4.0f * f2));
            linearLayout2.addView(zyTextView, layoutParams);
            zyBoxC.addView(linearLayout2, new FrameLayout.LayoutParams(-2, -2));
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
            if (i8 > 0) {
                layoutParams2.setMarginStart(Math.round(f2 * 6.0f));
            }
            linearLayout.addView(zyBoxC, layoutParams2);
            i8++;
            f = 0.0f;
            gameLaunchSheet = this;
            iC = i9;
            roundBorder = true;
        }
    }

    public final void g() {
        k.animate().cancel();
        k.setTranslationY(32f * h);
        k.setAlpha(0f);
        k.setVisibility(VISIBLE);
        k.animate().translationY(0f).alpha(1f).setDuration(230L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) {
            cancelHold();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelHold();
        removeCallbacks(resetAfterLaunch);
        releaseHiddenPosters();
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    public final void onWindowVisibilityChanged(int i) {
        super.onWindowVisibilityChanged(i);
        if (i == View.VISIBLE) {
            return;
        }
        cancelHold();
        if (this.M) {
            return;
        }
        k.animate().cancel();
        j.animate().cancel();
        this.j.setAlpha(0.0f);
        this.k.setVisibility(4);
        releaseHiddenPosters();
    }
}
