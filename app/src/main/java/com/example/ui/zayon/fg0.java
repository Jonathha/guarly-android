package com.example.ui.zayon;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.PowerManager;
import com.zayon.optimize.core.ZyCore;
import com.example.data.logs.AppLogStore;
import java.util.function.IntSupplier;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* JADX INFO: loaded from: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/fg0.smali */
public final class fg0 {
    public static final Pattern R = Pattern.compile("\\d+");
    public int B;
    public int C;
    public int E;
    public boolean F;
    public boolean J;
    public int K;
    public final zf0 L;
    public final cg0 M;
    public final dg0 N;
    public final dg0 P;
    public final Context a;
    public final PrivilegeManager b;
    public final java.util.function.BiConsumer<int[], String> c;
    private final boolean[] metricFailures = new boolean[7];
    public final mx e;
    public final String f;
    public final int[] h;
    public boolean j;
    public boolean k;
    public boolean l;
    public HandlerThread m;
    public Handler n;
    public boolean o;
    public boolean p;
    public ShellProcessHandle q;
    public volatile int s;
    public String t;
    public int u;
    public long y;
    public int z;
    public final Handler d = new Handler(Looper.getMainLooper());
    public final boolean[] g = new boolean[7];
    public String i = "";
    public int r = -1;
    public long v = -1;
    public long w = -1;
    public long x = -1;
    public final long[] A = new long[400];
    public final StringBuilder D = new StringBuilder(128);
    public int G = -1;
    public int H = -1;
    public int I = -1;
    public final eg0 O = new eg0(this, 0);
    public final eg0 Q = new eg0(this, 1);

    public fg0(Context context, String str, java.util.function.BiConsumer<int[], String> telemetry) {
        int[] iArr = new int[7];
        this.h = iArr;
        int i = 1;
        this.L = new zf0(this, i);
        int i2 = 0;
        this.M = new cg0(i2, this);
        this.N = new dg0(this, i2);
        this.P = new dg0(this, i);
        Context applicationContext = context.getApplicationContext();
        this.a = applicationContext;
        this.b = PrivilegeManager.e(applicationContext);
        this.c = java.util.Objects.requireNonNull(telemetry);
        this.f = str;
        this.e = new mx(applicationContext, str);
        Arrays.fill(iArr, -1);
    }

    public final void a() {
        if (this.j) {
            if (this.k) {
                j();
                return;
            }
            Handler handler = this.n;
            dg0 dg0Var = this.N;
            handler.removeCallbacks(dg0Var);
            boolean[] zArr = this.g;
            if (zArr[2]) {
                this.n.post(dg0Var);
            }
            e(zArr[3] || zArr[4]);
            Handler handler2 = this.d;
            dg0 dg0Var2 = this.P;
            handler2.removeCallbacks(dg0Var2);
            if (zArr[6]) {
                dg0Var2.run();
            }
            this.K = 0;
            b();
        }
    }

    public final void b() {
        ShellProcessHandle cc1Var;
        this.d.removeCallbacks(this.L);
        boolean[] zArr = this.g;
        int i = 1;
        int i2 = (zArr[5] ? 4 : 0) | (zArr[0] ? 1 : 0) | (zArr[1] ? 2 : 0);
        if (i2 == this.r && (cc1Var = this.q) != null && cc1Var.alive()) {
            return;
        }
        c();
        this.r = i2;
        if (i2 == 0) {
            return;
        }
        if (this.b.n() != null) {
            final int i3 = this.s + 1;
            this.s = i3;
            final int mask = i2;
            final boolean gameSpaceGpu = (mask & 2) != 0;
            if (gameSpaceGpu) {
                g(1, -1);
                this.n.post(() -> startGameSpaceGpu(i3));
            }
            final ik cpuSampler = new ik(this.a);
            final Runnable pollRunnable = new Runnable() {
                @Override
                public void run() {
                    if (!fg0.this.j || fg0.this.k || fg0.this.s != i3) {
                        return;
                    }
                    fg0.this.pollMetrics(i3, mask, gameSpaceGpu, cpuSampler);
                    Handler handler = fg0.this.n;
                    if (handler != null && fg0.this.j && !fg0.this.k && fg0.this.s == i3) {
                        handler.postDelayed(this, 1500L);
                    }
                }
            };
            this.n.post(pollRunnable);
        } else {
            g(0, -1);
            g(1, -1);
            g(5, -1);
            this.r = -1;
        }
    }

    /**
     * The FPS sampler is independent of the optional native CPU/GPU telemetry.
     * A denied/missing native command must not terminate the periodic worker.
     */
    void pollMetrics(int generation, int mask, boolean gameSpaceGpu, ik cpuSampler) {
        if ((mask & 1) != 0) {
            sampleMetric(generation, 0, "CPU", () -> {
                float cpu = cpuSampler.c();
                return Float.isNaN(cpu) ? -1 : Math.round(cpu * 100.0f);
            });
        }
        if ((mask & 2) != 0 && !gameSpaceGpu) {
            // No valid native GPU stream: do not relabel RAM usage as GPU.
            sampleMetric(generation, 1, "GPU", () -> -1);
        }
        if ((mask & 4) != 0) {
            sampleMetric(generation, 5, "FPS", this.e::e);
        }
    }

    private void sampleMetric(int generation, int index, String name, IntSupplier sample) {
        if (!this.j || this.k || generation != this.s) return;
        int result;
        try {
            result = sample.getAsInt();
            metricFailures[index] = false;
        } catch (RuntimeException | LinkageError unavailable) {
            result = -1;
            if (!metricFailures[index]) {
                metricFailures[index] = true;
                AppLogStore.warn("gamespace", "Falha isolada na leitura de " + name, unavailable);
            }
        }
        // A shell call can complete after the monitor stopped/restarted.
        if (this.j && !this.k && generation == this.s) g(index, result);
    }

    void startGameSpaceGpu(int generation) {
        if (generation != this.s) return;
        // Both monitors use this same GPU-only stream. CPU and FPS have their own pollers.
        try {
            CloudGameEffects effects = CloudGameEffects.orNull();
            if (effects == null || generation != this.s) return;
            ShellProcessHandle handle = effects.startGpuStream(this.b, new ShellLineCallback() {
                private int load = -1;

                @Override
                public void b(String line) {
                    if (generation != fg0.this.s) return;
                    if ("@S".equals(line)) {
                        load = -1;
                    } else if (line.startsWith("G ")) {
                        load = gpuPercent(line.substring(2));
                    } else if ("@E".equals(line)) {
                        publishGpu(generation, load);
                    }
                }
            }, () -> publishGpu(generation, -1));
            if (handle == null) return;
            this.d.post(() -> {
                if (generation == this.s) {
                    this.q = handle;
                } else {
                    new Thread(new ShellProcessCloseRunnable(handle, 1), "zayon-monitor-close").start();
                }
            });
        } catch (RuntimeException | LinkageError unavailable) {
            AppLogStore.warn("gamespace", "Telemetria GPU indisponível; CPU/FPS continuam", unavailable);
            publishGpu(generation, -1);
        }
    }

    private void publishGpu(int generation, int load) {
        this.d.post(() -> {
            if (generation == this.s) g(1, load);
        });
    }

    private static int gpuPercent(String sample) {
        // The monitor reports a percentage (optionally @ frequency) or busy/total counters.
        Matcher numbers = R.matcher(sample);
        if (!numbers.find() || sample.trim().startsWith("-")) return -1;
        try {
            long busy = Long.parseLong(numbers.group());
            if (sample.indexOf('@') < 0 && numbers.find()) {
                long total = Long.parseLong(numbers.group());
                if (total > 100) return (int) Math.min(100, busy * 100.0 / total);
            }
            return (int) Math.min(100, busy);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    public final void c() {
        this.s++;
        ShellProcessHandle cc1Var = this.q;
        this.q = null;
        if (cc1Var != null) {
            Handler handler = this.n;
            if (handler != null) {
                handler.post(new ShellProcessCloseRunnable(cc1Var, 0));
            } else {
                new Thread(new ShellProcessCloseRunnable(cc1Var, 0), "zayon-monitor-close").start();
            }
        }
    }

    public final void d() {
        this.r = -1;
        g(0, -1);
        g(1, -1);
        g(5, -1);
        if (!this.j || this.k) {
            return;
        }
        int i = this.K + 1;
        this.K = i;
        if (i >= 3) {
            return;
        }
        this.d.postDelayed(this.L, 3000L);
    }

    public final void e(boolean z) {
        Intent intentRegisterReceiver;
        boolean z2 = this.o;
        Context context = this.a;
        eg0 eg0Var = this.O;
        if (z == z2) {
            if (!z || (intentRegisterReceiver = context.registerReceiver(null, new IntentFilter("android.intent.action.BATTERY_CHANGED"))) == null) {
                return;
            }
            eg0Var.onReceive(context, intentRegisterReceiver);
            return;
        }
        this.o = z;
        if (!z) {
            try {
                context.unregisterReceiver(eg0Var);
            } catch (RuntimeException unused) {
            }
        } else {
            Intent intentG = qv3.g(context, eg0Var, new IntentFilter("android.intent.action.BATTERY_CHANGED"), null, 2);
            if (intentG != null) {
                eg0Var.onReceive(context, intentG);
            }
        }
    }

    public final void f(boolean z) {
        if (z == this.p) {
            return;
        }
        this.p = z;
        eg0 eg0Var = this.Q;
        Context context = this.a;
        if (!z) {
            try {
                context.unregisterReceiver(eg0Var);
            } catch (RuntimeException unused) {
            }
        } else {
            IntentFilter intentFilter = new IntentFilter("android.intent.action.SCREEN_OFF");
            intentFilter.addAction("android.intent.action.SCREEN_ON");
            qv3.g(context, eg0Var, intentFilter, null, 2);
        }
    }

    public final void g(int i, int i2) {
        int[] iArr = this.h;
        if (iArr[i] == i2) {
            return;
        }
        iArr[i] = i2;
        if (this.l) {
            return;
        }
        this.l = true;
        this.d.post(new zf0(this, 2));
    }

    public final void h(boolean[] zArr) {
        boolean[] zArr2 = this.g;
        boolean z = false;
        System.arraycopy(zArr, 0, zArr2, 0, zArr2.length);
        if (!this.j) {
            this.j = true;
            this.E = 0;
            this.F = false;
            HandlerThread handlerThread = new HandlerThread("zayon-monitor");
            this.m = handlerThread;
            handlerThread.start();
            this.n = new Handler(this.m.getLooper());
            this.b.b(this.M);
            PowerManager powerManager = (PowerManager) this.a.getSystemService("power");
            if (powerManager != null && !powerManager.isInteractive()) {
                z = true;
            }
            this.k = z;
            f(true);
        }
        a();
    }

    public final void i() {
        if (this.j) {
            this.j = false;
            this.b.i(this.M);
            f(false);
            j();
            HandlerThread handlerThread = this.m;
            this.m = null;
            this.n = null;
            if (handlerThread != null) {
                handlerThread.quitSafely();
            }
        }
    }

    public final void j() {
        Handler handler = this.n;
        if (handler != null) {
            handler.removeCallbacksAndMessages(null);
        }
        dg0 dg0Var = this.P;
        Handler handler2 = this.d;
        handler2.removeCallbacks(dg0Var);
        handler2.removeCallbacks(this.L);
        e(false);
        c();
        this.r = -1;
    }
}
