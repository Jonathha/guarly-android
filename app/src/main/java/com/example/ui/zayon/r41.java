package com.example.ui.zayon;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import com.zayon.optimize.core.ZyCore;
import com.example.ui.zayon.touch.ManualTouchGate;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;

/* JADX INFO: loaded from: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/r41.smali */
public final class r41 {
    public static final String H = d60.f("75271e37e6150235f11adb54cb1fd6bdb0d296dc99f5aaa577884fc54c8471");
    public static final long[] I = {1000, 3000, 10000};
    public final float[] A;
    public final float[] B;
    public OverlayControlConfig C;
    public float D;
    public float E;
    public volatile String F;
    public volatile String G;
    public final Context a;
    public final ExecutorService b;
    public final PrivilegeManager c;
    public final float d;
    public TouchSensitivityState e;
    public final ArrayList f;
    public volatile ShellProcessHandle g;
    public volatile int h;
    public int i;
    public long j;
    public volatile boolean k;
    public final Handler l;
    public final cg0 m;
    public boolean n;
    public boolean o;
    public volatile boolean p;
    public volatile boolean manualMode;
    public volatile boolean legacyBlocked;
    public long legacyRetrySince;
    public final AtomicBoolean legacyRetryScheduled = new AtomicBoolean();
    public final ManualTouchGate.StateListener stateListener;
    public final AtomicLong touchGeneration = new AtomicLong();
    public final ManualTouchGate manualTouch;
    public int q;
    public int r;
    public int s;
    public int t;
    public int u;
    public float v;
    public float w;
    public float x;
    public float y;
    public final OverlayControlConfig[] z;

    public r41(Context context, ExecutorService executorService, TouchSensitivityState jl0Var, ArrayList arrayList, String targetPackage,
               ManualTouchGate.StateListener stateListener) {
        ArrayList arrayList2 = new ArrayList();
        this.f = arrayList2;
        this.l = new Handler(Looper.getMainLooper());
        cg0 cg0Var = new cg0(5, this);
        this.m = cg0Var;
        this.r = 1;
        this.s = 1;
        this.t = 1;
        this.u = 1;
        this.x = 1.0f;
        this.y = 1.0f;
        this.z = new OverlayControlConfig[2];
        this.A = new float[2];
        this.B = new float[2];
        this.a = context;
        this.b = executorService;
        this.e = jl0Var;
        arrayList2.addAll(arrayList);
        this.d = context.getResources().getDisplayMetrics().density;
        PrivilegeManager v1VarE = PrivilegeManager.e(context);
        this.c = v1VarE;
        this.stateListener = stateListener;
        this.manualTouch = new ManualTouchGate(context, v1VarE, targetPackage, stateListener);
        // Publish the privilege listener only after the gate is fully initialized.
        try {
            v1VarE.b(cg0Var);
        } catch (RuntimeException | LinkageError failure) {
            try { this.manualTouch.close(); }
            catch (RuntimeException | LinkageError cleanupFailure) { failure.addSuppressed(cleanupFailure); }
            throw failure;
        }
    }

    public static String a(PrivilegeManager v1Var, String str) {
        iu iuVarL = v1Var.l("pm path " + str);
        String str2 = iuVarL.a;
        if (!iuVarL.a()) {
            return null;
        }
        for (String str3 : str2.split("\n")) {
            String strTrim = str3.trim();
            if (strTrim.startsWith("package:") && strTrim.endsWith("base.apk")) {
                return strTrim.substring(8);
            }
        }
        String strTrim2 = str2.trim();
        if (strTrim2.startsWith("package:")) {
            return strTrim2.substring(8).split("\n")[0].trim();
        }
        return null;
    }

    public final void b(int i, int i2, int i3, int i4, int i5) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        if (effects != null) effects.mapTouchGeometry(this, i, i2, i3, i4, i5);
    }

    public final synchronized void c() {
        this.h++;
        ShellProcessHandle old = this.g;
        // Keep the handle until death is observed, including when shell/close throws.
        try {
            e(new String[]{"1 1 1 0 1 0"});
            if (old == null) return;
            try {
                Thread.sleep(100L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            if (old.alive()) old.close();
        } finally {
            if (old != null) {
                try {
                    if (!old.alive() && this.g == old) this.g = null;
                } catch (RuntimeException uncertain) {
                    // Not being able to query a process is not proof it has stopped.
                    this.g = old;
                    throw uncertain;
                }
            }
        }
    }

    // Presentation reads only cached evidence; the explicit refresh is
    // invoked by the editor's existing background access-query executor.
    public boolean manualTouchUnsupported() { return this.manualTouch.unsupportedDevice(); }
    public void refreshManualTouchAuthorization() { this.manualTouch.refreshTerminalAuthorization(); }

    public boolean manualTouchActive() {
        return this.manualTouch.isActive();
    }

    public String manualTouchState() {
        String state = this.manualTouch.state();
        return ("UNSUPPORTED_DEVICE".equals(state) || "TOUCH_ACCESS_DENIED".equals(state)) ? state
                : this.manualMode && this.legacyBlocked ? "UNAVAILABLE" : state;
    }

    public void closeManualTouch() {
        synchronized (this.touchGeneration) {
            this.touchGeneration.incrementAndGet();
            this.manualTouch.close();
        }
    }

    public void disableManualTouch() {
        this.manualTouch.update(false, 1f, 1f, 0, 1, .5f, .5f, .5f, .5f, false);
    }

    public void updateManualTouch(TouchSensitivityState state, long generation, boolean stopLegacy) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        if (effects != null) effects.updateManualTouch(this, state, generation, stopLegacy);
        else disableManualTouch();
    }

    public boolean publishManualTouch(long generation, Runnable update) {
        return ManualTouchPublication.ifCurrent(this.touchGeneration, generation,
                () -> !this.p && this.manualMode, update);
    }

    public final void d() {
        CloudGameEffects effects = CloudGameEffects.orNull();
        if (effects != null) effects.updateTouch(this);
        else stopEffectsWithoutModule();
    }

    public void dispatchUpdate(String[] lines, boolean active, long generation) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        if (effects != null) effects.dispatchTouchUpdate(this, lines, active, generation);
        else stopEffectsWithoutModule();
    }

    public final boolean e(String[] strArr) {
        StringBuilder sb = new StringBuilder("printf '%s\\n'");
        for (String str : strArr) {
            sb.append(" '");
            sb.append(str);
            sb.append('\'');
        }
        sb.append(" > ");
        sb.append(H);
        String string = sb.toString();
        if (string.equals(this.F)) {
            return true;
        }
        if (!this.c.l(string).a()) {
            string = null;
        }
        this.F = string;
        return this.F != null;
    }
    /** Transport and cancellation remain on the host even if the signed feature vanishes. */
    public void dispatchLegacyTransport(String[] lines, boolean active) {
        new g10(7, this, lines, active).run();
    }

    public void stopEffectsWithoutModule() {
        synchronized (this.touchGeneration) {
            this.touchGeneration.incrementAndGet();
            this.manualMode = false;
            this.legacyBlocked = false;
            disableManualTouch();
        }
        this.b.execute(() -> {
            try { c(); }
            catch (RuntimeException | LinkageError failure) {
                com.example.data.logs.AppLogStore.warn("overlay", "Restauração do controle de toque pendente", failure);
            }
        });
    }
}
