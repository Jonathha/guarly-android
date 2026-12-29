package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.ArrayMap;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import com.example.guarly.cloud.resources.R;
import com.example.data.games.CloudGameCatalog;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import com.example.ui.zayon.gamespace.GameEntry;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/l00.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/l00.smali
 *
 * Corrections, each proven against the Smali:
 * - JADX hoists the "k" (j00 LruCache) initializer above the constructor body;
 *   in the Smali it is assigned last, after a, d and e. Order restored.
 * - numeric colour id 2131034310 (0x7f0500c6) replaced by com.example.guarly.cloud.resources.R.color.zy_game_default.
 * Catalog presentation now lives in CloudGameCatalog; cache/task names preserved.
 */
public final class GameCatalogCache {
    public static GameCatalogCache p;
    private final Context applicationContext;
    public final int d;
    public final int e;
    public boolean h;
    public boolean o;
    public final ExecutorService b = Executors.newFixedThreadPool(2);
    public final Handler c = new Handler(Looper.getMainLooper());
    public List f = Collections.EMPTY_LIST;
    public final HashMap g = new HashMap();
    private final GameCatalogTask.LoadCycle catalogLoad = new GameCatalogTask.LoadCycle();
    public final HashMap l = new HashMap();
    public final HashMap m = new HashMap();
    public final ArrayList n = new ArrayList();
    public final BitmapKbLruCache k;

    public GameCatalogCache(Context context) {
        this.applicationContext = context.getApplicationContext();
        this.d = Math.round(context.getResources().getDisplayMetrics().density * 96.0f);
        this.e = context.getColor(com.example.guarly.cloud.resources.R.color.zy_game_default);
        this.k = new BitmapKbLruCache((int) Math.min(8192L, (Runtime.getRuntime().maxMemory() / 1024) / 8));
    }

    public static synchronized GameCatalogCache b(Context context) {
        GameCatalogCache l00Var;
        l00Var = p;
        if (l00Var == null) {
            l00Var = new GameCatalogCache(com.example.cloud.ui.CloudResources.wrap(context.getApplicationContext()));
            p = l00Var;
        }
        return l00Var;
    }

    /** Resolve the same app locale as the native catalog previously did. */
    ArrayList<GameEntry> loadCatalog() {
        Context localized = com.example.cloud.ui.CloudResources.wrap(ee2.n(applicationContext));
        return CloudGameCatalog.gameSpaceEntries(localized);
    }

    public final GameEntry a(String str) {
        return (GameEntry) this.g.get(str);
    }

    public final void c(Runnable runnable) {
        c(runnable, () -> {});
    }

    public final void c(Runnable onSuccess, Runnable onFailure) {
        if (this.h) {
            onSuccess.run();
            return;
        }
        if (!catalogLoad.join(onSuccess, onFailure)) return;
        try {
            this.b.execute(new GameCatalogTask(this, 1));
        } catch (RuntimeException | LinkageError failure) {
            catalogFailed(false, failure);
        }
    }

    private static void callbackFailed(Throwable error) {
        com.example.data.logs.AppLogStore.warn("gamespace", "Falha ao entregar catálogo de jogos", error);
    }

    void catalogFailed(boolean refresh, Throwable failure) {
        com.example.data.logs.AppLogStore.warn("gamespace", "Falha ao consultar catálogo de jogos", failure);
        if (refresh) {
            // Keep the last observed catalog and existing refresh observers.
            this.o = false;
        } else {
            // Do not mark an unobserved empty list as a successful first load.
            // A later explicit open/request can start a fresh worker.
            catalogLoad.finish(false, GameCatalogCache::callbackFailed);
        }
    }

    void catalogLoaded(boolean refresh, ArrayList<GameEntry> values) {
        // Build the replacement before publishing anything. Failure must leave
        // the previous observation intact, including its package index.
        HashMap<String, GameEntry> indexed = new HashMap<>();
        List<GameEntry> snapshot;
        try {
            snapshot = Collections.unmodifiableList(new ArrayList<>(values));
            for (GameEntry entry : snapshot) indexed.put(entry.a, entry);
        } catch (RuntimeException | LinkageError failure) {
            catalogFailed(refresh, failure);
            return;
        }
        this.f = snapshot;
        this.g.clear();
        this.g.putAll(indexed);
        if (refresh) {
            this.o = false;
            GameCatalogTask.notifyCallbacks(new ArrayList<Runnable>(this.n), GameCatalogCache::callbackFailed);
        } else {
            this.h = true;
            catalogLoad.finish(true, GameCatalogCache::callbackFailed);
        }
    }

    public final void d(GameEntry f00Var, GameIconCallback k00Var) {
        String str = f00Var.a;
        Bitmap bitmap = (Bitmap) this.k.get(str);
        Integer num = (Integer) this.l.get(str);
        if (bitmap != null && num != null) {
            k00Var.a(bitmap, num.intValue());
            return;
        }
        HashMap map = this.m;
        List list = (List) map.get(str);
        if (list != null) {
            list.add(k00Var);
            return;
        }
        ArrayList arrayList = new ArrayList();
        arrayList.add(k00Var);
        map.put(str, arrayList);
        this.b.execute(() -> loadIcon(f00Var));
    }

    public void submit(Callable callable, Consumer consumer) {
        b.execute(() -> {
            Object value;
            try { value=callable.call(); }
            catch(Exception ignored) { value=null; }
            final Object result=value;
            c.post(() -> consumer.accept(result));
        });
    }

    Bitmap renderIcon(GameEntry entry, int size) {
        return CloudGameCatalog.renderGameSpaceIcon(applicationContext, entry.a, size);
    }

    private void loadIcon(GameEntry entry) {
        Bitmap bitmap=renderIcon(entry,d);
        int tint=e;
        try {
            c90 palette=new ji2(bitmap).f();
            PaletteSwatch target=(PaletteSwatch)((ArrayMap)palette.j).get(PaletteTarget.e);
            int color=target!=null?target.d:0;
            if(color!=0)tint=color;
            else { PaletteSwatch fallback=(PaletteSwatch)palette.l; if(fallback!=null)tint=fallback.d; }
        } catch(RuntimeException ignored) {}
        c.post(new aw(this,entry,bitmap,tint|0xff000000));
    }
}
