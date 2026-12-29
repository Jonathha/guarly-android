package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.core.view.ViewCompat;
import com.example.MainActivity;
import com.example.license.GameSpaceSession;
import com.zayon.optimize.core.ZyCore;
import com.example.ui.zayon.FitFrame;
import com.example.ui.zayon.ZyBox;
import com.example.ui.zayon.gamespace.CloudGameSpaceScreen;
import java.util.function.IntConsumer;
import com.example.ui.zayon.gamespace.GameEntry;

/**
 * Guarly texture and graphics settings panel.
 *
 * Manages game-specific configuration, preview, graphics capabilities,
 * user controls and the current feature and Premium state.
 * Historical reconstruction details are preserved in the repository history.
 */
public final class TextureSheet {
    public static final int[] a1 = {com.example.guarly.cloud.resources.R.string.gs_tex_l0, com.example.guarly.cloud.resources.R.string.gs_tex_l1, com.example.guarly.cloud.resources.R.string.gs_tex_l2, com.example.guarly.cloud.resources.R.string.gs_tex_l3, com.example.guarly.cloud.resources.R.string.gs_tex_l4};
    public static final int[][] b1 = {
        new int[]{com.example.guarly.cloud.resources.R.drawable.ic_level_asli_aktif, com.example.guarly.cloud.resources.R.drawable.ic_level_asli_mati},
        new int[]{com.example.guarly.cloud.resources.R.drawable.ic_level_ringan_aktif, com.example.guarly.cloud.resources.R.drawable.ic_level_ringan_mati},
        new int[]{com.example.guarly.cloud.resources.R.drawable.ic_level_retro_aktif, com.example.guarly.cloud.resources.R.drawable.ic_level_retro_mati},
        new int[]{com.example.guarly.cloud.resources.R.drawable.ic_level_kotak_aktif, com.example.guarly.cloud.resources.R.drawable.ic_level_kotak_mati},
        new int[]{com.example.guarly.cloud.resources.R.drawable.ic_level_ekstrem_aktif, com.example.guarly.cloud.resources.R.drawable.ic_level_ekstrem_mati}
    };
    public static final int[][] c1 = {new int[]{1, 0, 0}, new int[]{2, 1, 0}, new int[]{3, 1, 1}};
    public static final PathInterpolator d1 = new PathInterpolator(0.34f, 1.3f, 0.64f, 1.0f);
    public static final PathInterpolator e1 = new PathInterpolator(0.34f, 1.4f, 0.64f, 1.0f);
    public final PillToggleSwitch A;
    public int A0;
    public final TextureLevelSliderView B;
    public int B0;
    public final TextView C;
    public int C0;
    public final TextView D;
    public int D0;
    public final TextView E;
    public int E0;
    public final boolean F0;
    public final boolean G0;
    public final boolean H0;
    public boolean I0;
    public final View J;
    public final int J0;
    public final View K;
    public boolean K0;
    public final View L;
    public boolean L0;
    public final int M;
    public boolean M0;
    public final int N;
    public int N0;
    public final int O;
    public int O0;
    public final int P;
    public boolean P0;
    public final int Q;
    public boolean Q0;
    public final int R;
    public int R0;
    public final String S;
    public final ResolutionPreviewView T;
    public ValueAnimator T0;
    public final SteppedSliderView U;
    public ValueAnimator U0;
    public final SteppedSliderView V;
    public ValueAnimator V0;
    public final TextureSegmentedTabHelper W;
    public final TextureSegmentedTabHelper X;
    public final TextureSegmentedTabHelper Y;
    public final ZyBox Z;
    public final Activity a;
    private final Context ui;
    public final TextView a0;
    public final ViewGroup b;
    public final TextView b0;
    public final ba3 c;
    public final TextView c0;
    public final String d;
    public final TextView d0;
    public final float e;
    public final TextView e0;
    public final View f;
    public final TextView f0;
    public final View g;
    public final TextView g0;
    public final View h;
    public final ImageView h0;
    public final View i;
    public final ImageView i0;
    public final View j;
    public final View j0;
    public final View k;
    public final View k0;
    public final View l;
    public final FrameLayout l0;
    public final View m;
    public final View m0;
    public final View n;
    public final View n0;
    public final View o;
    public final View o0;
    public final View p;
    public final View p0;
    public final ZyBox q;
    public final View q0;
    public final ZyBox r;
    public final View r0;
    public final ZyBox s;
    public final View s0;
    public final ZyBox t;
    public final View t0;
    public final View u;
    public final int u0;
    public final View v;
    public final int v0;
    public final View w;
    public GfxDeviceCapabilities w0;
    public final TexturePreviewView x;
    public boolean x0;
    public final PillToggleSwitch y;
    public boolean y0;
    public final PillToggleSwitch z;
    public int z0;
    public final TextView[] F = new TextView[4];
    public final ZyBox[] G = new ZyBox[5];
    public final ImageView[] H = new ImageView[5];
    public final TextView[] I = new TextView[5];
    public int S0 = -2;
    public final ValueAnimator[] W0 = new ValueAnimator[4];
    public final ValueAnimator[] X0 = new ValueAnimator[5];
    public final int[] Y0 = new int[4];
    public final int[] Z0 = {-1, -1, -1, -1, -1};

    public void configurationChanged(android.content.res.Configuration config) {
        if (!com.example.cloud.ui.CloudUiResourceContext.refresh(ui,config)) {
            throw new IllegalStateException("Contexto de recursos Nuvem das texturas indisponível");
        }
        ViewCompat.requestApplyInsets(f);
        f.requestLayout();
    }

    public TextureSheet(Activity activity, ViewGroup viewGroup, GameEntry f00Var, Bitmap bitmap, boolean z, GfxDeviceCapabilities u20Var, ba3 ba3Var) {
        this.a = activity;
        this.ui = com.example.cloud.ui.CloudResources.wrap(activity);
        this.b = viewGroup;
        this.c = ba3Var;
        String str = f00Var.a;
        this.d = str;
        String str2 = f00Var.b;
        this.S = str2;
        this.e = ui.getResources().getDisplayMetrics().density;
        this.M = ui.getColor(com.example.guarly.cloud.resources.R.color.zy_on_accent);
        this.N = ui.getColor(com.example.guarly.cloud.resources.R.color.zy_text_soft);
        this.O = ui.getColor(com.example.guarly.cloud.resources.R.color.zy_text_hi);
        this.P = ui.getColor(com.example.guarly.cloud.resources.R.color.zy_text_dim);
        this.u0 = ui.getColor(com.example.guarly.cloud.resources.R.color.zy_text_mute);
        this.Q = ui.getColor(com.example.guarly.cloud.resources.R.color.zy_tx_hold_bd);
        this.R = ui.getColor(com.example.guarly.cloud.resources.R.color.zy_tx_hold_bd_on);
        View viewInflate = LayoutInflater.from(ui).inflate(com.example.guarly.cloud.resources.R.layout.gs_tex_panel, viewGroup, false);
        this.f = viewInflate;
        this.g = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_scrim);
        this.h = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_controls);
        this.i = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_info);
        this.j = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_line);
        this.k = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_handle);
        this.C = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_tag_before);
        this.l = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_tag_after);
        ZyBox zyBox = (ZyBox) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_hold);
        this.q = zyBox;
        this.m = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_overlay);
        this.n = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_main_lock);
        this.D = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_level_name);
        this.o = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_cost_row);
        this.E = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_cost);
        this.r = (ZyBox) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_banner);
        this.t = (ZyBox) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_reset);
        this.s = (ZyBox) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_save);
        this.p = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_seg_ind);
        this.u = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_dlg);
        this.v = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_dlg_scrim);
        this.w = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_dlg_card);
        ((FitFrame) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_fit)).b(880.0f);
        this.j0 = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_col);
        this.k0 = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_sample);
        this.a0 = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_game_sub);
        this.Z = (ZyBox) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_card);
        this.h0 = (ImageView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_card_icon);
        this.b0 = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_card_title);
        this.c0 = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_card_text);
        this.m0 = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_card_ok);
        this.n0 = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_try);
        this.o0 = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.mr_controls);
        this.p0 = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.mr_res);
        this.q0 = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.mr_sat);
        this.r0 = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.mr_color);
        this.s0 = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.mr_fps);
        this.t0 = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.mr_info);
        this.f0 = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.mr_res_value);
        this.g0 = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.mr_sat_value);
        this.i0 = (ImageView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_reset_icon);
        this.d0 = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_reset_text);
        this.e0 = (TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_save_text);
        boolean zVxState = GfxProfileApplier.textureSupported(activity,str);
        this.F0 = zVxState;
        int iVxReason = 0;
        if(!GfxProfileApplier.scopedAngleTexture()) {
            try { iVxReason = ZyCore.vxReason(); } catch(RuntimeException|LinkageError ignored) {}
        }
        this.v0 = zVxState ? 0 : iVxReason;
        if (iVxReason == 5) {
            ((TextView) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_info_text)).setText(ui.getString(com.example.guarly.cloud.resources.R.string.gs_tex_info) + "\n" + ui.getString(com.example.guarly.cloud.resources.R.string.gs_tex_info_all));
        }
        this.G0 = z;
        boolean zY = GfxProfileApplier.y(activity, str);
        this.H0 = zY;
        this.x0 = u20Var != null;
        this.w0 = u20Var != null ? u20Var : new GfxDeviceCapabilities();
        this.I0 = GfxProfileApplier.scopedAngleTexture() || ZyCore.premiumVerified();
        int[] iArrFeatureInfo = GfxProfileApplier.scopedAngleTexture() ? null : ZyCore.featureInfo(2);
        this.J0 = (iArrFeatureInfo == null || iArrFeatureInfo.length <= 0) ? -1 : iArrFeatureInfo[0];
        GfxGameConfig t20VarN = GfxProfileApplier.n(activity, str);
        this.K0 = t20VarN.k;
        this.N0 = t20VarN.l;
        this.O0 = t20VarN.m;
        this.L0 = t20VarN.n;
        this.M0 = t20VarN.o;
        this.y0 = t20VarN.p;
        this.z0 = t20VarN.q;
        this.A0 = t20VarN.r;
        this.B0 = t20VarN.s;
        this.C0 = t20VarN.t;
        this.D0 = (!zVxState || zY) ? 1 : 0;
        this.W = TextureSheetControlFactory.buildMainTabs(this, viewInflate);
        TextureSheetControlFactory.bindGameHeader(viewInflate, str2, bitmap);
        TexturePreviewView b31Var = new TexturePreviewView(ui);
        this.x = b31Var;
        TextureSheetControlFactory.fillSlot(viewInflate, com.example.guarly.cloud.resources.R.id.tx_preview_slot, b31Var);
        ResolutionPreviewView hg0Var = new ResolutionPreviewView(ui, ui.getString(com.example.guarly.cloud.resources.R.string.gs_mr_hud_zone));
        this.T = hg0Var;
        TextureSheetControlFactory.fillSlot(viewInflate, com.example.guarly.cloud.resources.R.id.tx_preview_slot, hg0Var);
        View viewFindViewById = viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_preview_box);
        viewFindViewById.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> l());
        viewFindViewById.setOnTouchListener((view2, motionEvent) -> {
            if (!m()) {
                return false;
            }
            int actionMasked = motionEvent.getActionMasked();
            if (actionMasked != 0 && actionMasked != 2) {
                return true;
            }
            view2.getParent().requestDisallowInterceptTouchEvent(true);
            float x = motionEvent.getX() / Math.max(1, view2.getWidth());
            TextureSheetContentPresentation.moveDivider(this, x);
            return true;
        });
        zyBox.setOnTouchListener((view2, motionEvent) -> {
            if (!m()) {
                return false;
            }
            int actionMasked = motionEvent.getActionMasked();
            if (actionMasked == 0) {
                q(true);
                return true;
            }
            if (actionMasked == 1 || actionMasked == 3) {
                q(false);
                return true;
            }
            return true;
        });
        PillToggleSwitch d31Var = new PillToggleSwitch(ui, 20.0f);
        this.y = d31Var;
        FrameLayout frameLayout = (FrameLayout) viewInflate.findViewById(com.example.guarly.cloud.resources.R.id.tx_main_slot);
        frameLayout.addView(d31Var, new FrameLayout.LayoutParams(c(44.0f), c(26.0f), 17));
        frameLayout.setOnClickListener(view2 -> {
            if (this.D0 != 1) {
                if (!g() && !this.P0) {
                    if (this.K0) {
                        this.K0 = false;
                        n(true);
                    } else if (!this.a.getSharedPreferences("zayon_tex_ui", 0).getBoolean("tekstur_consent_seen", false)) {
                        j(0);
                    } else {
                        this.K0 = true;
                        n(true);
                    }
                }
            } else if (!this.P0 && s() == 3) {
                this.y0 = !this.y0;
                n(true);
            }
        });
        this.l0 = frameLayout;
        int[] iArr = {com.example.guarly.cloud.resources.R.id.tx_seg0, com.example.guarly.cloud.resources.R.id.tx_seg1, com.example.guarly.cloud.resources.R.id.tx_seg2, com.example.guarly.cloud.resources.R.id.tx_seg3};
        for (int i = 0; i < 4; i++) {
            View viewFindViewById2 = this.f.findViewById(iArr[i]);
            this.F[i] = TextureSheetControlFactory.presetLabel(viewFindViewById2);
            final int presetIdx = i;
            viewFindViewById2.setOnClickListener(view2 -> {
                if (d() && !this.Q0 && presetIdx != this.N0) {
                    this.N0 = presetIdx;
                    if (presetIdx < 3) {
                        int[] iArr3 = c1[presetIdx];
                        this.O0 = iArr3[0];
                        this.L0 = iArr3[1] == 1;
                        this.M0 = iArr3[2] == 1;
                    }
                    n(true);
                }
            });
        }
        this.J = this.f.findViewById(com.example.guarly.cloud.resources.R.id.tx_seg2_token);
        TextureSheetLayout.bindPresetIndicator(this);
        TextureLevelSliderView a31Var = new TextureLevelSliderView(ui);
        this.B = a31Var;
        TextureSheetControlFactory.fillSlot(this.f, com.example.guarly.cloud.resources.R.id.tx_bar_slot, a31Var);
        a31Var.r = new TextureScaleTweenCallback(this, 0);
        View[] viewArr = TextureSheetControlFactory.buildLevelRow(this, ui, this::k);
        this.K = viewArr[0];
        this.L = viewArr[1];
        this.z = t(com.example.guarly.cloud.resources.R.id.tx_sharp, com.example.guarly.cloud.resources.R.string.gs_tex_sharp, com.example.guarly.cloud.resources.R.string.gs_tex_sharp_sub, new TextureSheetRunnable(this, 1));
        this.A = t(com.example.guarly.cloud.resources.R.id.tx_hard, com.example.guarly.cloud.resources.R.string.gs_tex_hard, com.example.guarly.cloud.resources.R.string.gs_tex_hard_sub, new TextureSheetRunnable(this, 2));
        this.t.setOnClickListener(view2 -> {
            int iS = s();
            if (iS == 0) {
                if (d()) {
                    this.O0 = 0;
                    this.L0 = false;
                    this.M0 = false;
                    this.N0 = -1;
                    n(true);
                }
            } else if (iS == 3) {
                if (!this.P0 && !this.Q0 && s() == 3 && this.y0) {
                    GfxGameConfig preset = GfxGameConfig.defaultsForExplicitPreset();
                    this.z0 = preset.q;
                    this.A0 = preset.r;
                    this.B0 = preset.s;
                    this.C0 = preset.t;
                    n(true);
                }
            } else if ((iS == 1 || iS == 4) && !this.P0 && !this.Q0) {
                new android.app.AlertDialog.Builder(ui)
                        .setTitle(this.b0.getText())
                        .setMessage(this.c0.getText())
                        .setPositiveButton(android.R.string.ok, null)
                        .show();
            }
        });
        this.s.setOnClickListener(view2 -> {
            int iS2 = s();
            if (iS2 == 0 || iS2 == 3) {
                o();
            } else if (iS2 == 4) {
                GfxDeviceCapabilities u20Var2 = this.w0;
                if (u20Var2.b || u20Var2.c) {
                    o();
                }
            } else if (iS2 != 1) {
                if (!this.P0) {
                    this.P0 = true;
                    b();
                    CloudGameSpaceScreen gameSpaceActivity = (CloudGameSpaceScreen) this.c.i;
                    Intent intent = new Intent(gameSpaceActivity, (Class<?>) MainActivity.class);
                    intent.addFlags(603979776);
                    intent.putExtra("com.zayon.optimize.OPEN_PAIR", true);
                    try {
                        gameSpaceActivity.startActivity(intent);
                    } catch (RuntimeException unused) {
                    }
                }
            } else if (this.w0.a) {
                r(1);
            }
        });
        SteppedSliderView jg0Var = new SteppedSliderView(ui, 9, 6.0f);
        this.U = jg0Var;
        TextureSheetControlFactory.fillSlot(this.f, com.example.guarly.cloud.resources.R.id.mr_res_slot, jg0Var);
        jg0Var.t = new TextureScaleTweenCallback(this, 2);
        ViewGroup viewGroup4 = (ViewGroup) this.f.findViewById(com.example.guarly.cloud.resources.R.id.mr_res_scale);
        viewGroup4.addOnLayoutChangeListener(new z00(4, viewGroup4));
        SteppedSliderView jg0Var2 = new SteppedSliderView(ui, 13, 0.0f);
        this.V = jg0Var2;
        TextureSheetControlFactory.styleSaturationSlider(this, ui, jg0Var2);
        TextureSheetControlFactory.fillSlot(this.f, com.example.guarly.cloud.resources.R.id.mr_sat_slot, jg0Var2);
        jg0Var2.t = new TextureScaleTweenCallback(this, 3);
        this.X = p(com.example.guarly.cloud.resources.R.id.mr_color_seg, com.example.guarly.cloud.resources.R.id.mr_color_ind, new int[]{com.example.guarly.cloud.resources.R.id.mr_color0, com.example.guarly.cloud.resources.R.id.mr_color1, com.example.guarly.cloud.resources.R.id.mr_color2}, i15 -> {
            if (h() && i15 != this.B0) {
                this.B0 = i15;
                n(true);
            }
        });
        this.Y = p(com.example.guarly.cloud.resources.R.id.mr_fps_seg, com.example.guarly.cloud.resources.R.id.mr_fps_ind, new int[]{com.example.guarly.cloud.resources.R.id.mr_fps0, com.example.guarly.cloud.resources.R.id.mr_fps1, com.example.guarly.cloud.resources.R.id.mr_fps2, com.example.guarly.cloud.resources.R.id.mr_fps3}, i16 -> {
            if (h() && i16 != this.C0) {
                this.C0 = i16;
                n(true);
            }
        });
        this.f.findViewById(com.example.guarly.cloud.resources.R.id.tx_back).setOnClickListener(view2 -> {
            if (!this.P0) {
                this.P0 = true;
                b();
            }
        });
        this.g.setOnClickListener(view2 -> {
            if (this.Q0) {
                a(false);
            } else if (!this.P0) {
                this.P0 = true;
                b();
            }
        });
        this.v.setOnClickListener(view2 -> a(false));
        this.f.findViewById(com.example.guarly.cloud.resources.R.id.tx_dlg_cancel).setOnClickListener(view2 -> a(false));
        this.f.findViewById(com.example.guarly.cloud.resources.R.id.tx_dlg_ok).setOnClickListener(view2 -> a(true));
        n(false);
        TextureSheetLayout.bindInsets(this);
        viewGroup.addView(this.f, new ViewGroup.LayoutParams(-1, -1));
        ViewCompat.requestApplyInsets(this.f);
        TextureSheetTransitions.enter(this);
        new Thread(new CloudPageMergedRunnable(6, this, this.a.getApplicationContext(), !this.x0), "zayon-mr-caps").start();
    }

    public static void e(View view, boolean z, float f, long j) {
        TextureSheetTransitions.setVisible(view, z, f, j);
    }

    public final void a(boolean z) {
        if (this.Q0) {
            this.Q0 = false;
            Activity activity = this.a;
            if (z && this.R0 == 1) {
                new TextureSheetRunnable(this, 3).run();
            } else if (z) {
                activity.getSharedPreferences("zayon_tex_ui", 0).edit().putBoolean("tekstur_consent_seen", true).apply();
                this.K0 = true;
                n(true);
            }
            TextureSheetDialogPresentation.hide(this);
        }
    }

    public final void b() {
        this.P0 = true;
        View view = this.f;
        view.animate().cancel();
        ViewParent parent = view.getParent();
        ViewGroup viewGroup = this.b;
        if (parent == viewGroup) {
            viewGroup.removeView(view);
            ((CloudGameSpaceScreen) this.c.i).E0 = null;
        }
    }

    public final int c(float f) {
        return Math.round(f * this.e);
    }

    public final boolean d() {
        return this.K0 && !g();
    }

    public final void f(ViewGroup viewGroup, int i) {
        TextureSheetLayout.spaceVisibleRows(this, viewGroup, i);
    }

    public final boolean g() {
        return !this.F0 || this.G0 || this.H0;
    }

    public final boolean h() {
        int iS = s();
        return (iS == 3 && this.y0) || iS == 4;
    }

    public final void i(GfxDeviceCapabilities u20Var) {
        boolean z;
        if (this.P0) {
            return;
        }
        if (this.x0) {
            boolean z2 = u20Var.a;
            GfxDeviceCapabilities u20Var2 = this.w0;
            z = z2 == u20Var2.a && u20Var.b == u20Var2.b && u20Var.c == u20Var2.c && u20Var.d == u20Var2.d;
        } else {
            z = false;
        }
        this.w0 = u20Var;
        this.x0 = true;
        if (z || s() == 0) {
            return;
        }
        n(false);
    }

    public final void j(int i) {
        if (this.Q0 || this.P0) {
            return;
        }
        this.Q0 = true;
        this.R0 = i;
        TextureSheetDialogPresentation.show(this, ui, i);
    }

    public final void k(int i) {
        if (!d() || this.Q0) {
            return;
        }
        // A valid Guarly session can select the local profile. The native
        // graphics API still decides whether it can produce an executable command.
        if (i == 4 && !GameSpaceSession.confirmed()) return;
        if (i != this.O0) {
            this.O0 = i;
            this.N0 = 3;
            n(true);
        }
    }

    public final void l() {
        TextureSheetLayout.positionPreviewDivider(this);
    }

    public final boolean m() {
        int iS = s();
        if (iS == 0) {
            return d();
        }
        if (iS == 1) {
            return true;
        }
        if (iS == 3) {
            return this.y0;
        }
        if (iS != 4) {
            return false;
        }
        GfxDeviceCapabilities u20Var = this.w0;
        return (u20Var.c && this.B0 > 0) || (u20Var.b && this.A0 != 10);
    }

    public final void n(boolean z) {
        int iS = s();
        int i23 = this.D0;
        boolean z7 = i23 == 0;
        long j = z ? 250L : 0L;
        TextureSheetContentPresentation.selectTab(this, i23, z7, z);
        if (z7) {
            boolean zG = g();
            boolean zD = d();
            long j2 = z ? 250L : 0L;
            TextureSheetContentPresentation.showTexture(this, this.K0 && !zG, zG,
                    zD, iS == 1, z, j2);
        } else {
            boolean zH = h();
            long j3 = z ? 250L : 0L;
            boolean z8 = this.y0 && iS != 2;
            boolean z2 = iS == 2;
            this.y.a(z8, z2, z);
            boolean zM = m();
            int i2 = iS == 4 ? 100 : this.z0;
            GfxDeviceCapabilities u20Var = this.w0;
            int i3 = u20Var.c ? this.B0 : 0;
            int i4 = u20Var.b ? this.A0 : 10;
            TextureSheetResolutionPreview.update(this.T, zM, i3, i4, i2);
            this.h.setVisibility(8);
            this.p0.setVisibility(iS != 4 ? 0 : 8);
            this.q0.setVisibility(this.w0.b ? 0 : 8);
            this.r0.setVisibility(this.w0.c ? 0 : 8);
            this.s0.setVisibility((this.w0.d && iS != 4) ? 0 : 8);
            boolean z5 = iS != 4 || this.w0.b || this.w0.c;
            TextureSheetContentPresentation.showResolutionControls(this, z5, zH, j3);
        }
        boolean zM2 = m();
        TextureSheetStatusPresentation.update(this, ui, iS, z7, zM2, j);
        boolean z10 = iS == 1 || iS == 4;
        TextureSheetActionPresentation.resetAppearance(this, z10, z7);
        boolean z11 = z10 || (iS == 0 && d()) || (iS == 3 && this.y0);
        TextureSheetActionPresentation.updateActions(this, z11, j, iS);
        int i20;
        if (iS == 1) {
            i20 = this.w0.a ? 0 : 8;
        } else if (iS == 4) {
            GfxDeviceCapabilities u20Var3 = this.w0;
            i20 = (u20Var3.b || u20Var3.c) ? 0 : 8;
        } else {
            i20 = 0;
        }
        this.s.setVisibility(i20);
        boolean z12 = z && z7;
        boolean zG2 = g();
        TextureSheetPresetPresentation.update(this, z12);
        this.J.setVisibility(this.I0 ? 8 : 0);
        this.K.setVisibility(this.I0 ? 8 : 0);
        // Extremo is a selectable Guarly profile, not a separate UI purchase.
        this.L.setVisibility(View.GONE);
        int i44 = this.J0;
        boolean z14 = !zG2 && this.K0 && !this.I0 && this.O0 == 3 && i44 > 0 && !ZyCore.featureActive(2);
        if (z14) {
            this.E.setText(ui.getString(com.example.guarly.cloud.resources.R.string.gs_tex_cost, Integer.valueOf(i44)));
        }
        this.o.setVisibility(z14 ? 0 : 8);
        boolean z15 = z && !z7;
        TextureSheetContentPresentation.updateReadouts(this, z15);
    }

    public final void o() {
        boolean z;
        if (this.P0) {
            return;
        }
        Activity activity = this.a;
        String str = this.d;
        GfxGameConfig t20VarN = GfxProfileApplier.n(activity, str);
        if (!g()) {
            t20VarN.k = this.K0;
            t20VarN.l = this.N0;
            t20VarN.m = this.O0;
            t20VarN.n = this.L0;
            t20VarN.o = this.M0;
        }
        if (this.x0) {
            GfxDeviceCapabilities u20Var = this.w0;
            if (u20Var.a) {
                z = this.y0;
            } else {
                z = (u20Var.c && this.B0 > 0) || (u20Var.b && this.A0 != 10);
            }
            t20VarN.p = z;
            t20VarN.q = this.z0;
            t20VarN.r = this.A0;
            t20VarN.s = this.B0;
            t20VarN.t = this.C0;
        }
        GfxProfileApplier.v(activity, str, t20VarN);
        if (t20VarN.k && t20VarN.m >= 3) {
            String status = g() ? "Textura indisponível neste jogo ou aparelho."
                    : "Perfil de textura salvo. Aplicação ainda não confirmada.";
            android.widget.Toast.makeText(activity, status, android.widget.Toast.LENGTH_LONG).show();
        }
        CloudGameSpaceScreen gameSpaceActivity = (CloudGameSpaceScreen) this.c.i;
        gameSpaceActivity.w();
        if (this.P0) {
            return;
        }
        this.P0 = true;
        b();
    }

    public final TextureSegmentedTabHelper p(int i, int i2, int[] iArr, IntConsumer intConsumer) {
        return TextureSheetControlFactory.buildSegmentedTabs(this, i, i2, iArr, intConsumer);
    }

    public final void q(boolean z) {
        TextureSheetTransitions.showComparison(this, z);
    }

    public final void r(int i) {
        if (i == this.D0 || this.P0 || this.Q0) {
            return;
        }
        this.D0 = i;
        q(false);
        TextureSegmentedTabHelper p31Var = this.W;
        hd.d(p31Var.h);
        p31Var.h = hd.t(0.9f, 1.0f, 280L, 0L, AnimInterpolators.b, value -> { p31Var.a.setScaleX(value); p31Var.a.setScaleY(value); });
        n(true);
    }

    public final int s() {
        int i = this.D0;
        boolean z = this.G0;
        if (i != 0) {
            if (this.w0.a) {
                return z ? 2 : 3;
            }
            return 4;
        }
        if (!this.F0 || this.H0) {
            return 1;
        }
        return z ? 2 : 0;
    }

    public final PillToggleSwitch t(int i, int i2, int i3, Runnable runnable) {
        View viewFindViewById = this.f.findViewById(i);
        PillToggleSwitch d31Var = TextureSheetControlFactory.buildToggle(viewFindViewById, ui, i2, i3);
        viewFindViewById.setOnClickListener(v -> {
            if (d()) {
                runnable.run();
            }
        });
        return d31Var;
    }
}
