package com.example.ui.zayon.gamespace;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.content.ContextWrapper;
import android.view.LayoutInflater;
import com.example.cloud.ui.CloudGameSpaceEntry;
import com.example.license.GameSpaceBilling;
import androidx.core.view.ViewCompat;
import com.example.ui.zayon.c10;
import com.example.ui.zayon.GameIconLoadCallable;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.example.MainActivity;
import com.example.guarly.cloud.resources.R;
import com.example.ui.zayon.ZyBox;
import com.example.ui.zayon.gamespace.GameSpaceActivity;
import com.example.ui.zayon.gamespace.GsCardView;
import com.example.ui.zayon.a10;
import com.example.ui.zayon.a5;
import com.example.ui.zayon.GameSpaceUiSelection;
import com.example.ui.zayon.b;
import com.example.ui.zayon.b10;
import com.example.ui.zayon.b4;
import com.example.ui.zayon.b60;
import com.example.license.GameSpaceSession;
import com.example.ui.zayon.d5;
import com.example.ui.zayon.GameSpaceActionRunnable;
import com.example.ui.zayon.gamespace.GameEntry;
import com.example.ui.zayon.fc1;
import com.example.ui.zayon.fg0;
import com.example.ui.zayon.fh3;
import com.example.ui.zayon.CloudPageMergedRunnable;
import com.example.ui.zayon.hd;
import com.example.ui.zayon.i1;
import com.example.ui.zayon.jz1;
import com.example.ui.zayon.k1;
import com.example.ui.zayon.p00;
import com.example.ui.zayon.GameCatalogCache;
import com.example.ui.zayon.l10;
import com.example.ui.zayon.l60;
import com.example.ui.zayon.BatterySaver;
import com.example.ui.zayon.mm0;
import com.example.ui.zayon.n30;
import com.example.ui.zayon.om0;
import com.example.ui.zayon.gamespace.GsCardModel;
import com.example.ui.zayon.q20;
import com.example.ui.zayon.TextureSheet;
import com.example.ui.zayon.qm0;
import com.example.ui.zayon.rc;
import com.example.ui.zayon.s1;
import com.example.ui.zayon.t10;
import com.example.ui.zayon.GfxGameConfig;
import com.example.ui.zayon.td1;
import com.example.ui.zayon.AnimInterpolators;
import com.example.ui.zayon.GfxDeviceCapabilities;
import com.example.ui.zayon.u6;
import com.example.ui.zayon.GameSpaceClickListener;
import com.example.ui.zayon.GameSpaceRestartProbe;
import com.example.data.games.GameLibrary;
import com.example.data.logs.AppLogStore;
import com.example.ui.zayon.GfxProfileApplier;
import com.example.ui.zayon.GameSpaceActivityBridge;
import com.example.ui.zayon.FloatValueTween;
import com.example.ui.zayon.y00;
import com.example.ui.zayon.z00;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public class CloudGameSpaceScreen extends ContextWrapper implements CloudGameSpaceEntry {
    public static boolean V0;
    public GameSpaceActivity host;
    public Handler F;
    public GameSpaceBilling billing;
    private boolean incomplete=true;
    private Runnable requestGameCatalog;
    private boolean gameCatalogLoadFailed;
    public CloudGameSpaceScreen(){super(null);}
    public static final int[] W0 = {com.example.guarly.cloud.resources.R.id.gs_tab_game, com.example.guarly.cloud.resources.R.id.gs_tab_perf, com.example.guarly.cloud.resources.R.id.gs_tab_battery, com.example.guarly.cloud.resources.R.id.gs_tab_settings};
    public static final int[] X0 = {com.example.guarly.cloud.resources.R.id.gs_tab_game_icon, com.example.guarly.cloud.resources.R.id.gs_tab_perf_icon, com.example.guarly.cloud.resources.R.id.gs_tab_battery_icon, com.example.guarly.cloud.resources.R.id.gs_tab_settings_icon};
    public static final int[] Y0 = {com.example.guarly.cloud.resources.R.id.gs_tab_game_ind, com.example.guarly.cloud.resources.R.id.gs_tab_perf_ind, com.example.guarly.cloud.resources.R.id.gs_tab_battery_ind, com.example.guarly.cloud.resources.R.id.gs_tab_settings_ind};
    public ZyBox A0;
    public ImageView B0;
    public TextView C0;
    public View D0;
    public TextureSheet E0;
    public boolean F0;
    public float G;
    public boolean G0;
    public View H;
    public volatile boolean H0;
    private boolean textureBadgeSupported;
    public View I;
    public GfxDeviceCapabilities I0;
    public View J;
    public View J0;
    public View K;
    public com.example.ui.intro.GuarlyIntro L;
    public View[] L0;
    public RecyclerView M;
    public qm0 M0;
    public GsBackdropView N;
    public rc N0;
    public ZyBox O;
    public q20 O0;
    public TextView P;
    public TextView P0;
    public TextView Q;
    public TextView Q0;
    public TextView R;
    public TextView R0;

    public n30 W;
    public FloatValueTween b0;
    public FloatValueTween c0;
    public FloatValueTween d0;
    public l10 e0;
    public boolean h0;
    public boolean i0;
    public boolean j0;
    public TextView n0;
    public TextView o0;
    public TextView p0;
    public TextView q0;
    public TextView r0;
    public fh3 s0;
    public boolean u0;
    public long y0;
    public String S = "";
    public int T = -1;
    public final ArrayList V = new ArrayList();
    public int X = -1;
    public int Y = -1;
    public int Z = -1;
    public final HashMap a0 = new HashMap();
    public final ExecutorService k0 = Executors.newSingleThreadExecutor();
    public final ExecutorService l0 = Executors.newSingleThreadExecutor();
    public final ExecutorService m0 = Executors.newSingleThreadExecutor();
    private final GameSpaceNoticeState noticeState = new GameSpaceNoticeState();
    private final PathInterpolator launchNoticeEase = new PathInterpolator(.22f, .8f, .2f, 1f);
    private View genericNotice;
    private TextView launchNotice;
    private Runnable noticeHide;
    private boolean noticePaused;
    public int K0 = 0;
    public final t10 T0 = new t10(this, 0);
    public final t10 U0 = new t10(this, 1);

    public final void A() {
        if (this.G0) {
            this.G0 = false;
            this.D0.animate().cancel();
            this.D0.animate().alpha(0.0f).setDuration(200L).setInterpolator(AnimInterpolators.h).withEndAction(new a10(this, 7)).start();
            N(this.F0);
        }
    }

    public final void C() {
        if (host.v0 || this.G0 || this.K0 != 0 || this.E0 != null || this.V.isEmpty() || getSharedPreferences("zayon_tex_ui", 0).getBoolean("tekstur_spotlight_seen", false)) {
            return;
        }
        if (this.A0.getWidth() == 0) {
            this.F.postDelayed(new a10(this, 1), 300L);
            return;
        }
        this.G0 = true;
        getSharedPreferences("zayon_tex_ui", 0).edit().putBoolean("tekstur_spotlight_seen", true).apply();
        N(this.F0);
        this.D0.setAlpha(0.0f);
        this.D0.setVisibility(4);
        this.D0.post(new a10(this, 2));
    }

    private void installLaunchNotice() {
        FrameLayout slot = (FrameLayout) this.K;
        genericNotice = slot.getChildAt(0);
        launchNotice = new TextView(getBaseContext());
        GameSpaceNoticePresentation.install(slot, launchNotice, G);
    }

    private void cancelNoticeAnimation() {
        if (K == null) return;
        if (noticeHide != null) {
            K.removeCallbacks(noticeHide);
            noticeHide = null;
        }
        K.animate().cancel();
    }

    private void renderNotice(long token, boolean launch, String text, long duration) {
        if (token == 0L || K == null || noticePaused || incomplete) return;
        cancelNoticeAnimation();
        GameSpaceNoticePresentation.show(K, genericNotice, launchNotice, launch, text, G, launchNoticeEase);
        if (duration > 0L) {
            noticeHide = () -> {
                long hidden = noticeState.expire(token);
                if (hidden != 0L) hideNotice(hidden);
            };
            K.postDelayed(noticeHide, duration);
        }
    }

    private void hideNotice(long token) {
        if (token == 0L || K == null) return;
        cancelNoticeAnimation();
        boolean launch = launchNotice != null && launchNotice.getVisibility() == View.VISIBLE;
        K.animate().alpha(0f).translationY(G * (launch ? 15f : 10f))
                .setDuration(launch ? 200L : 350L).setInterpolator(AnimInterpolators.h)
                .withEndAction(() -> {
                    if (noticeState.current(token)) K.setVisibility(View.GONE);
                }).start();
    }

    private void hideNoticeImmediately() {
        cancelNoticeAnimation();
        if (K != null) {
            K.setAlpha(0f);
            K.setVisibility(View.GONE);
        }
    }

    public final void I(int i, int i2, String str) {
        if (K == null || noticePaused || incomplete) return;
        long token = noticeState.general();
        if (token == 0L) return;
        ImageView icon = findViewById(com.example.guarly.cloud.resources.R.id.gs_toast_icon);
        icon.setImageResource(i);
        icon.setColorFilter(i2);
        this.Q.setText(str);
        renderNotice(token, false, str, 1800L);
    }

    public final void J() {
        TextView balance = findViewById(com.example.guarly.cloud.resources.R.id.gs_token);
        billing.showBalance(balance);
    }

    public final void K() {
        if (this.i0) {
            return;
        }
        this.i0 = true;
        GameSpaceScreenMotion.revealBars(I, J, G);
        if (!this.V.isEmpty()) {
            z();
        }
        this.F.postDelayed(new a10(this, 12), 700L);
    }

    public final void L() {
        int i;
        String str;
        int i2 = 2;
        if (host.t0 && this.K0 == 1) {
            qm0 qm0Var = this.M0;
            // FPS belongs to the selected game's surface, never the display refresh rate.
            String fpsTarget = null;
            if (this.X >= 0 && this.X < this.V.size()) {
                GsCardModel selected = (GsCardModel) this.V.get(this.X);
                if (selected != null && selected.a != null) fpsTarget = selected.a.a;
            }
            fg0 fpsMonitor = (fg0) qm0Var.i.i;
            boolean fpsTargetChanged = fpsMonitor.e.setTarget(fpsTarget);
            if (fpsTargetChanged || !qm0Var.e0) {
                fpsMonitor.h[5] = -1;
                qm0Var.b0[3] = -1;
                qm0Var.c();
            }
            om0 om0Var = qm0Var.n0;
            om0 om0Var2 = qm0Var.m0;
            Handler handler = qm0Var.e;
            if (!qm0Var.e0 && !qm0Var.f0) {
                qm0Var.e0 = true;
                qm0Var.c0 = 0;
                mm0 mm0Var = qm0Var.i;
                if (!mm0Var.h) {
                    mm0Var.h = true;
                    ((fg0) mm0Var.i).h(new boolean[]{true, true, true, false, false, true, false});
                }
                handler.removeCallbacks(om0Var2);
                handler.post(om0Var2);
                handler.removeCallbacks(om0Var);
                handler.post(om0Var);
            }
        } else {
            this.M0.g();
        }
        if (host.t0 && this.K0 == 2) {
            rc rcVar = this.N0;
            Runnable s1Var = rcVar.w0;
            Handler handler2 = rcVar.e;
            if (!rcVar.f0 && !rcVar.g0) {
                rcVar.f0 = true;
                rcVar.h0 = BatterySaver.isBatterySaverOn(rcVar.a);
                rcVar.d(false);
                handler2.removeCallbacks(s1Var);
                handler2.post(s1Var);
            }
        } else {
            rc rcVar2 = this.N0;
            rcVar2.f0 = false;
            rcVar2.e.removeCallbacks(rcVar2.w0);
        }
        if (!host.t0 || this.K0 != 3) {
            q20 q20Var = this.O0;
            q20Var.z0 = false;
            q20Var.g(false);
            return;
        }
        q20 q20Var2 = this.O0;
        GameSpaceUiSelection a91Var = q20Var2.c;
        if (q20Var2.z0 || q20Var2.A0) {
            return;
        }
        q20Var2.z0 = true;
        String str2 = q20Var2.r0;
        if (str2 != null) {
            ArrayList arrayListC = a91Var.c();
            int size = arrayListC.size();
            boolean found = false;
            for (int i3 = 0; i3 < size; i3++) {
                if (((GameEntry) arrayListC.get(i3)).a.equals(str2)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                CloudGameSpaceScreen gameSpaceActivity = (CloudGameSpaceScreen) a91Var.i;
                i = gameSpaceActivity.X;
                ArrayList arrayList = gameSpaceActivity.V;
                if (i < 0 || i >= arrayList.size()) {
                    str = null;
                } else {
                    str = ((GsCardModel) arrayList.get(i)).a.a;
                }
                q20Var2.r0 = str;
            }
        } else {
            CloudGameSpaceScreen gameSpaceActivity2 = (CloudGameSpaceScreen) a91Var.i;
            i = gameSpaceActivity2.X;
            ArrayList arrayList2 = gameSpaceActivity2.V;
            if (i >= 0 && i < arrayList2.size()) {
                str = ((GsCardModel) arrayList2.get(i)).a.a;
            } else {
                str = null;
            }
            q20Var2.r0 = str;
        }
        if (q20Var2.r0 == null && !a91Var.c().isEmpty()) {
            q20Var2.r0 = ((GameEntry) a91Var.c().get(0)).a;
        }
        View view = q20Var2.n;
        boolean z = q20Var2.g.n() != null;
        q20Var2.l.setVisibility(z ? 8 : 0);
        view.animate().alpha(z ? 1.0f : 0.45f).setDuration(300L).setInterpolator(AnimInterpolators.h).start();
        q20.h(view, z);
        if (q20Var2.t0 != null) {
            q20Var2.a();
        }
        q20Var2.f.execute(new CloudPageMergedRunnable(i2, q20Var2, q20Var2.h.getDisplay(), q20Var2.t0 == null));
    }

    public final TextView M(int i, String str) {
        View viewFindViewById = findViewById(i);
        ((TextView) viewFindViewById.findViewById(com.example.guarly.cloud.resources.R.id.gs_stat_label)).setText(str);
        return (TextView) viewFindViewById.findViewById(com.example.guarly.cloud.resources.R.id.gs_stat_value);
    }

    public final void N(boolean z) {
        this.F0 = z;
        GameSpaceScreenPresentation.textureBadge(this, A0, B0, C0, G, G0, z);
    }

    public final void v() {
        GameSpaceScreenPresentation.title(P, S, T);
    }

    public final void w() {
        String upperCase;
        GfxDeviceCapabilities deviceCaps;
        // JNI/device probes are delivered by the existing background capability worker.
        boolean z = textureBadgeSupported && this.H0;
        boolean z2 = this.H0 && (deviceCaps = this.I0) != null && deviceCaps.a;
        String string = getString(com.example.guarly.cloud.resources.R.string.gs_mr_badge);
        ArrayList arrayList = this.V;
        int size = arrayList.size();
        int i = 0;
        while (i < size) {
            Object obj = arrayList.get(i);
            i++;
            GsCardModel p30Var = (GsCardModel) obj;
            String str = p30Var.a.a;
            String str2 = null;
            if (!z || GfxProfileApplier.y(this, str)) {
                upperCase = null;
            } else {
                GfxGameConfig gfxConfig = GfxProfileApplier.n(this, str);
                if (gfxConfig.k) {
                    int[] iArr = {com.example.guarly.cloud.resources.R.string.gs_tex_p0, com.example.guarly.cloud.resources.R.string.gs_tex_p1, com.example.guarly.cloud.resources.R.string.gs_tex_p2, com.example.guarly.cloud.resources.R.string.gs_tex_p3};
                    int i2 = gfxConfig.l;
                    if (i2 < 0 || i2 >= 4) {
                        i2 = 3;
                    }
                    upperCase = getString(iArr[i2]).toUpperCase(getResources().getConfiguration().getLocales().get(0));
                } else {
                    upperCase = null;
                }
            }
            GfxGameConfig mrConfig = (upperCase == null && z2) ? GfxProfileApplier.n(this, p30Var.a.a) : null;
            boolean z3 = mrConfig != null && mrConfig.p;
            p30Var.n = z3 ? b60.m(mrConfig.q, "%", new StringBuilder()) : null;
            if (upperCase != null) {
                str2 = upperCase;
            } else if (z3) {
                str2 = string;
            }
            p30Var.m = str2;
            p30Var.a();
        }
        int i3 = this.X;
        N(i3 >= 0 && i3 < this.V.size() && ((GsCardModel) this.V.get(this.X)).m != null);
    }

    public final void x() {
        View view = this.J0;
        if (view == null) {
            return;
        }
        GameSpaceRestartPresentation.remove(this, view);
        this.J0 = null;
    }

    public final void y(boolean animate) {
        if (h0 || host.v0) return;
        h0 = true;
        l60.c(getWindow());
        L.stop();
        L.setOnClickListener(null);
        L.setClickable(false);
        if (animate) {
            L.animate().alpha(0f).setDuration(180L).withEndAction(() -> L.setVisibility(View.GONE)).start();
        } else {
            L.setVisibility(View.GONE);
        }
        K();
    }

    public final void z() {
        if (j0) return;
        j0 = true;
        GameSpaceScreenMotion.revealCards(M, G);
    }

    public final void F() {
        if (!canContinueLaunch()) {
            AppLogStore.warn("gamespace", "Início ignorado: Game Space fora do primeiro plano");
            return;
        }
        if (host.w0) {
            AppLogStore.info("gamespace", "Início anterior ainda em preparação");
            return;
        }
        if (this.J0 != null) {
            if (this.J0.getParent() != null) {
                this.J0.bringToFront();
                AppLogStore.info("gamespace", "Aguardando escolha de reinício do jogo");
                return;
            }
            x();
        }
        if (gameCatalogLoadFailed && requestGameCatalog != null) {
            // Existing Start action retries the missing observation, never
            // launches or charges without a selected game.
            requestGameCatalog.run();
            return;
        }
        int selected = this.X;
        if (selected < 0 || selected >= this.V.size()) {
            AppLogStore.warn("gamespace", "Início ignorado: nenhum jogo selecionado");
            return;
        }
        String str = ((GsCardModel) this.V.get(selected)).a.a;
        host.requestLaunch(str);
    }

    private boolean canContinueLaunch() { return host.t0 && !host.v0 && !host.isFinishing() && !host.isDestroyed(); }
    public void B(String pkg,boolean restart) { host.B(pkg,restart); }
    public void G(String pkg,boolean profile) { host.G(pkg,profile); }

    public boolean back() {
        if (this.J0 != null) {
            x();
            return true;
        }
        TextureSheet textureSheet = this.E0;
        if (textureSheet == null) {
            if (this.K0 == 3) {
                q20 q20Var = this.O0;
                if (q20Var.B0) {
                    q20Var.g(false);
                    return true;
                }
            }
            return false;
        }
        if (textureSheet.Q0) {
            textureSheet.a(false);
        } else {
            if (textureSheet.P0) {
                return true;
            }
            textureSheet.P0 = true;
            textureSheet.b();
        }
        return true;
    }

    public void create(GameSpaceActivity activity,Bundle bundle) {
        int i;
        host=activity;
        attachBaseContext(com.example.cloud.ui.CloudResources.wrap(activity));
        F=activity.F;
        billing=activity.billing;
        int i2 = 0;
        int i3 = 1;
        this.G = getResources().getDisplayMetrics().density;
        fc1.c(getWindow());
        l60.c(getWindow());
        int i4 = Build.VERSION.SDK_INT;
        int i5 = 3;
        if (i4 >= 28) {
            WindowManager.LayoutParams attributes = getWindow().getAttributes();
            attributes.layoutInDisplayCutoutMode = i4 >= 30 ? 3 : 1;
            getWindow().setAttributes(attributes);
        }
        Window window = getWindow();
        WindowInsetsControllerCompat insetsController = WindowCompat.getInsetsController(window, window.getDecorView());
        insetsController.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        insetsController.hide(WindowInsetsCompat.Type.systemBars());
        try {
            host.setContentView(GameSpaceViewBindings.createRoot(getLayoutInflater()));
        } catch (android.view.InflateException failure) {
            com.example.data.logs.AppLogStore.error("gamespace", "Falha ao inflar layout do Game Space", failure);
            throw failure;
        }
        GameSpaceViewBindings.CoreViews core = new GameSpaceViewBindings.CoreViews(this::findViewById,G);
        H=core.screen; I=core.rail; J=core.dock; M=core.cards; N=core.backdrop;
        O=core.main; P=core.title; K=core.toast; Q=core.toastText; R=core.clock; L=core.intro;
        installLaunchNotice();
        GameSpaceViewBindings.TextureViews texture = new GameSpaceViewBindings.TextureViews(this::findViewById,N,P);
        A0=texture.badge; B0=texture.icon; C0=texture.label; D0=texture.spot;
        b0=texture.imageOpacity; c0=texture.titleOpacity; d0=texture.titleOffset;
        View viewFindViewById = findViewById(com.example.guarly.cloud.resources.R.id.gs_content);
        ((ViewGroup) viewFindViewById).setClipToPadding(false);
        View viewFindViewById2 = findViewById(com.example.guarly.cloud.resources.R.id.gs_root);
        ViewCompat.setOnApplyWindowInsetsListener(viewFindViewById2,
                (view, insets) -> applyRailInsets(view,viewFindViewById,insets));
        GameSpaceViewBindings.PageViews pages = new GameSpaceViewBindings.PageViews(this::findViewById);
        L0=pages.pages; R0=pages.graphicsClock;
        this.O0 = new q20(this.L0[3], new GameSpaceUiSelection(this));
        this.P0 = (TextView) findViewById(com.example.guarly.cloud.resources.R.id.pf_clock);
        this.Q0 = (TextView) findViewById(com.example.guarly.cloud.resources.R.id.bt_clock);
        int i8 = 2;
        this.N0 = new rc(this.L0[2], new GameSpaceActivityBridge(this));
        int i9 = 6;
        this.M0 = new qm0(this.L0[1], new jz1(i9, this));
        com.example.cloud.features.CloudLiveLabels.bindGameSpace(viewFindViewById2);
        int i10 = 0;
        while (true) {
            i = 4;
            if (i10 >= 4) {
                break;
            }
            final int tab=i10;
            findViewById(W0[i10]).setOnClickListener(view -> selectTab(tab));
            i10++;
        }
        findViewById(com.example.guarly.cloud.resources.R.id.gs_exit).setOnClickListener(new GameSpaceClickListener(this, i3));
        GameSpaceViewBindings.StatViews stats = new GameSpaceViewBindings.StatViews(this::M,this::getString,this::getColor);
        n0=stats.temperature; o0=stats.cpu; p0=stats.ping; r0=stats.performance; q0=stats.battery;
        this.O.setOnTouchListener(new k1(2));
        this.O.setOnClickListener(new GameSpaceClickListener(this, i8));
        this.A0.setVisibility(0);
        this.A0.setOnTouchListener(new k1(3));
        this.A0.setOnClickListener(new GameSpaceClickListener(this, i5));
        findViewById(com.example.guarly.cloud.resources.R.id.gs_spot_ok).setOnClickListener(new GameSpaceClickListener(this, i));
        N(false);
        findViewById(com.example.guarly.cloud.resources.R.id.gs_dock_row).addOnLayoutChangeListener(new z00(i2, this));
        final int iRound = GameSpaceViewBindings.configureCards(host,M,G);
        this.M.addOnLayoutChangeListener(new View.OnLayoutChangeListener() { // from class: w00
            @Override // android.view.View.OnLayoutChangeListener
            public final void onLayoutChange(View view, int i11, int i12, int i13, int i14, int i15, int i16, int i17, int i18) {
                boolean z = CloudGameSpaceScreen.V0;
                int i19 = i13 - i11;
                view.setClipBounds(new Rect(0, 0, i19, i14 - i12));
                int iRound2 = Math.round((((i19 - view.getPaddingLeft()) - view.getPaddingRight()) - (iRound * 2)) / 3.0f);
                CloudGameSpaceScreen gameSpaceActivity = CloudGameSpaceScreen.this;
                if (gameSpaceActivity.W != null) {
                    view.post(() -> gameSpaceActivity.resizeCards(iRound2));
                }
            }
        });
        this.W = new n30(this.V, new GameSpaceActivityBridge(this));
        String stringExtra = getIntent().getStringExtra("com.zayon.optimize.GAME_ID");
        if (bundle != null) stringExtra = bundle.getString("selectedGame", stringExtra);
        GameCatalogCache gameCatalog = GameCatalogCache.b(host);
        final String selectedGame=stringExtra;
        requestGameCatalog = () -> {
            if (host.v0 || !host.hasSessionAccess()) return;
            gameCatalogLoadFailed = false;
            gameCatalog.c(() -> populateGames(selectedGame,gameCatalog), () -> {
                if (host.v0 || !host.hasSessionAccess()) return;
                gameCatalogLoadFailed = true;
                host.showLaunchIssue(host.getString(com.example.R.string.gs_open_failed));
            });
        };
        requestGameCatalog.run();
        incomplete=false;
        Handler handler = this.F;
        if (bundle != null) {
            this.h0 = true;
            this.i0 = true;
            this.j0 = true;
            handler.postDelayed(new a10(this, 12), 700L);
            return;
        }
        this.L.setVisibility(0);
        l60.d(getWindow(), false);
        this.L.setOnClickListener(new GameSpaceClickListener(this, i2));
        this.L.play(() -> y(true));
    }

    private void safelyDispose(Runnable task) {
        try { task.run(); }
        catch (RuntimeException | LinkageError error) {
            AppLogStore.error("gamespace","Falha ao liberar componente visual",error);
        }
    }

    public void destroyed() {
        requestGameCatalog = null;
        noticePaused = true;
        noticeState.clearAll();
        hideNoticeImmediately();
        if(F!=null)F.removeCallbacksAndMessages(null);
        if(E0!=null)safelyDispose(()->E0.b());
        if(L!=null)safelyDispose(()->{ L.stop(); L.animate().cancel(); });
        for(Object item:V){
            GsCardModel p30Var=(GsCardModel)item;
            safelyDispose(()->{
                p30Var.b();
                p30Var.d.a(); p30Var.e.a(); p30Var.f.a(); p30Var.g.a();
                p30Var.h.a(); p30Var.i.a(); p30Var.j.a(); p30Var.k.a();
            });
        }
        if(b0!=null)safelyDispose(()->b0.a());
        if(c0!=null)safelyDispose(()->c0.a());
        if(d0!=null)safelyDispose(()->d0.a());
        k0.shutdownNow(); l0.shutdownNow(); m0.shutdownNow();
        if(M0!=null)safelyDispose(()->{
            M0.g(); M0.f0=true; M0.e.removeCallbacksAndMessages(null);
            M0.f.shutdownNow(); M0.g.shutdownNow();
        });
        if(N0!=null)safelyDispose(()->{
            N0.f0=false; N0.e.removeCallbacks(N0.w0);
            N0.g0=true; N0.e.removeCallbacksAndMessages(null); N0.f.shutdownNow();
        });
        if(O0!=null)safelyDispose(()->{
            O0.z0=false; O0.g(false); O0.A0=true;
            O0.e.removeCallbacksAndMessages(null); O0.f.shutdownNow();
        });
        incomplete=true;
    }

    @Override public void configurationChanged(android.content.res.Configuration config) {
        if (incomplete) return;
        if (!com.example.cloud.ui.CloudUiResourceContext.refresh(getBaseContext(),config)) {
            throw new IllegalStateException("Contexto de recursos Nuvem do Game Space indisponível");
        }
        G=getResources().getDisplayMetrics().density;
        if (E0!=null) E0.configurationChanged(config);
        View root=findViewById(com.example.guarly.cloud.resources.R.id.gs_root);
        if (root!=null) {
            ViewCompat.requestApplyInsets(root);
            root.requestLayout();
        }
    }

    public void paused() {
        if (incomplete) return;
        noticePaused = true;
        if (!noticeState.isProgress()) noticeState.clearAll();
        hideNoticeImmediately();
        t10 t10Var = this.T0;
        Handler handler = this.F;
        handler.removeCallbacks(t10Var);
        handler.removeCallbacks(this.U0);
        this.M0.g();
        rc rcVar = this.N0;
        rcVar.f0 = false;
        rcVar.e.removeCallbacks(rcVar.w0);
        q20 q20Var = this.O0;
        q20Var.z0 = false;
        q20Var.g(false);
    }

    public void save(Bundle state) {
        if (X >= 0 && X < V.size()) state.putString("selectedGame", ((GsCardModel) V.get(X)).a.a);
    }

    public void resumed() {
        noticePaused = false;
        if (noticeState.isProgress() && host.w0) {
            renderNotice(noticeState.token(), true, GameSpaceNoticeState.PROGRESS_TEXT, 0L);
        } else if (noticeState.isProgress()) {
            noticeState.clearProgress();
        }
        Handler handler = this.F;
        t10 t10Var = this.T0;
        handler.removeCallbacks(t10Var);
        handler.post(t10Var);
        t10 t10Var2 = this.U0;
        handler.removeCallbacks(t10Var2);
        handler.post(t10Var2);
        L();
        try {
            this.k0.execute(new b10(this, getApplicationContext(), 0));
        } catch (RejectedExecutionException unused) {
        }
        J();

    }

    public void stopped() {
        if (!incomplete && !this.h0) {
            y(false);
        }
    }
    public void showRestartChoice(String pkg) {
        if (!canContinueLaunch()) return;
        // A genuine restart choice replaces the progress message; never cover it with a fading notice.
        noticeState.clearAll();
        hideNoticeImmediately();
        if (J0 != null && J0.getParent() != null) { J0.bringToFront(); return; }
        if (J0 != null) x();
        String label=pkg;
        for(Object entry : V) {
            GsCardModel item=(GsCardModel)entry;
            if(item.a.a.equals(pkg)) label=item.a.b;
        }
        ViewGroup root=findViewById(com.example.guarly.cloud.resources.R.id.gs_root);
        View dialog=GameSpaceRestartPresentation.inflate(this, root, label);
        dialog.findViewById(com.example.guarly.cloud.resources.R.id.rs_scrim).setOnClickListener(v->x());
        dialog.findViewById(com.example.guarly.cloud.resources.R.id.rs_skip).setOnClickListener(v->{
            AppLogStore.milestone("gamespace","Escolha: continuar sem reiniciar");
            x(); host.B(pkg,false);
        });
        dialog.findViewById(com.example.guarly.cloud.resources.R.id.rs_ok).setOnClickListener(v->{
            AppLogStore.milestone("gamespace","Escolha: reiniciar jogo");
            x(); host.B(pkg,true);
        });
        GameSpaceRestartPresentation.show(root, dialog);
        J0=dialog;
    }
    public void refreshBalance(){ J(); }
    public void setStartEnabled(boolean enabled){ if(O!=null)O.setEnabled(enabled); }
    public void showNotice(String kind,int color,String text){
        if (K == null || incomplete) return;
        if ("launch_progress".equals(kind)) {
            long token = noticeState.progress();
            if (token != 0L) AppLogStore.milestone("ui", "stage=CloudGameSpaceScreen.notice; Progresso exibido");
            renderNotice(token, true, GameSpaceNoticeState.PROGRESS_TEXT, 0L);
            return;
        }
        if ("launch_clear".equals(kind)) {
            long hidden = noticeState.clearProgress();
            if (hidden != 0L) {
                AppLogStore.milestone("ui", "stage=CloudGameSpaceScreen.notice; Progresso encerrado");
                if (noticePaused) hideNoticeImmediately();
                else hideNotice(hidden);
            }
            return;
        }
        if ("launch_issue".equals(kind)) {
            AppLogStore.milestone("ui", "stage=CloudGameSpaceScreen.notice; Aviso de falha recebido");
            if (!noticePaused) renderNotice(noticeState.issue(), true, text, 3500L);
            else {
                noticeState.clearAll();
                hideNoticeImmediately();
            }
            return;
        }
        int icon;
        switch(kind){
            case "blocked": icon=com.example.guarly.cloud.resources.R.drawable.ic_block; break;
            case "premium": icon=com.example.guarly.cloud.resources.R.drawable.ic_workspace_premium; break;
            case "network": icon=com.example.guarly.cloud.resources.R.drawable.ic_wifi; break;
            default: icon=com.example.guarly.cloud.resources.R.drawable.ic_info; break;
        }
        if(K!=null)I(icon,color,text);
    }
    @Override public void capabilities(boolean available,GfxDeviceCapabilities capabilities) {
        capabilities(available,capabilities,textureBadgeSupported);
    }
    public void capabilities(boolean available,GfxDeviceCapabilities capabilities,boolean textureSupported) {
        if(host.v0 || !host.hasSessionAccess())return;
        H0=available; I0=capabilities; textureBadgeSupported=textureSupported;
        if(!V.isEmpty())w();
    }
    public <T extends View> T findViewById(int id){ return host.findViewById(id); }
    public Window getWindow(){return host.getWindow();}
    public Intent getIntent(){return host.getIntent();}
    public LayoutInflater getLayoutInflater(){return LayoutInflater.from(getBaseContext());}
    public boolean isFinishing(){return host.isFinishing();}
    public boolean isDestroyed(){return host.isDestroyed();}
    public void finish(){host.finish();}
    public void runOnUiThread(Runnable action){host.runOnUiThread(action);}


    private void populateGames(String str4, GameCatalogCache l00Var2) {
                ArrayList arrayList = this.V;
                if (this.host.v0 || !this.host.hasSessionAccess()) {
                    return;
                }
                GameLibrary gameLibrary = new com.example.data.games.GameLibrary(host);
                ArrayList<String> arrayList2 = new ArrayList<>(gameLibrary.libraryPackages());
                if (str4 == null || !arrayList2.contains(str4)) {
                    str4 = gameLibrary.heroPackage();
                    if (str4 == null && !arrayList2.isEmpty()) {
                        str4 = arrayList2.get(arrayList2.size() - 1);
                    }
                }
                GameEntry f00VarA = str4 == null ? null : l00Var2.a(str4);
                if (f00VarA != null) {
                    arrayList.add(new GsCardModel(f00VarA));
                }
                for (int size = arrayList2.size() - 1; size >= 0; size--) {
                    GameEntry f00VarA2 = l00Var2.a(arrayList2.get(size));
                    if (f00VarA2 != null && f00VarA2 != f00VarA) {
                        arrayList.add(new GsCardModel(f00VarA2));
                    }
                }
                this.M.setAdapter(this.W);
                int width = (this.M.getWidth() - this.M.getPaddingLeft()) - this.M.getPaddingRight();
                if (width > 0) {
                    n30 n30Var = this.W;
                    int iRound = Math.round((width - (this.G * 24.0f)) / 3.0f);
                    if (iRound != n30Var.e && iRound > 0) {
                        n30Var.e = iRound;
                        n30Var.notifyDataSetChanged();
                    }
                }
                if (arrayList.isEmpty()) {
                    this.S = "";
                    this.v();
                    return;
                }
                this.X = 0;
                this.Z = 0;
                for (int i7 = 0; i7 < arrayList.size(); i7++) {
                    ((GsCardModel) arrayList.get(i7)).c(i7 == this.X, false);
                }
                String str5 = ((GsCardModel) arrayList.get(this.X)).a.b;
                this.S = str5 != null ? str5 : "";
                this.v();
                this.w();
                this.M.scrollToPosition(0);
                int iRound2 = Math.round(Math.min(720.0f, this.G * 260.0f));
                for (int i8 = 0; i8 < arrayList.size(); i8++) {
                    GsCardModel p30Var = (GsCardModel) arrayList.get(i8);
                    GameEntry f00Var = p30Var.a;
                    c10 c10Var = new c10(this, p30Var, 0);
                    l00Var2.getClass();
                    l00Var2.submit(new GameIconLoadCallable(l00Var2, f00Var, iRound2), c10Var);
                }
                if (!this.i0 || this.j0) {
                    return;
                }
                this.M.post(new a10(this, 3));
                return;
    }

    private WindowInsetsCompat applyRailInsets(View view,View view2,WindowInsetsCompat ka1Var) {
        return GameSpaceRailLayout.applyInsets(this, view, view2, ka1Var);
    }

    private void resizeCards(int width) {
        if (W != null && width > 0 && W.e != width) { W.e=width; W.notifyDataSetChanged(); }
    }

    private void selectTab(int selectedTab) {
        if(selectedTab==K0)return;
        K0=selectedTab;
        A();
        GameSpaceScreenPresentation.selectTab(this, this::findViewById, W0, X0, Y0, L0, selectedTab);
        if(selectedTab==0&&!V.isEmpty())w();
        L();
    }
    public void updateThermal(float[] values) {
        if(host.v0)return;
        GameSpaceScreenPresentation.thermal(n0, q0, values);
    }
    public void updateCpuPerf(float[] values,int score) {
        if(host.v0)return;
        GameSpaceScreenPresentation.cpu(o0, r0, values, score);
    }
    public void requestSelectedLaunch(){F();}
}
