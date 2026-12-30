package com.example.ui.zayon;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import com.example.guarly.cloud.resources.R;
import com.example.ui.zayon.gamespace.GameEntry;

/** Actual GameLaunchSheet launch continuation, moved out of the host's mixed runnable. */
public final class GameLaunchAction implements Runnable {
    public final GameLaunchSheet sheet;
    public final GameEntry entry;
    public final boolean viaGameSpace;

    public GameLaunchAction(GameLaunchSheet sheet, GameEntry entry, boolean viaGameSpace) {
        this.sheet = sheet;
        this.entry = entry;
        this.viaGameSpace = viaGameSpace;
    }

    @Override public void run() {
        if (viaGameSpace) {
            sheet.enterGameSpace(entry);
            return;
        }
        sheet.d();
        String message = sheet.getContext().getString(R.string.gl_mm_opening_fmt, entry == null ? "" : entry.b);
        sheet.n.setImageResource(R.drawable.ic_sports_esports);
        sheet.m.setText(message);
        View toast = sheet.l;
        toast.animate().cancel();
        toast.setTranslationY(sheet.h * -12.0f);
        toast.animate().alpha(1.0f).translationY(0.0f).setDuration(350L)
                .setInterpolator(AnimInterpolators.a).start();
        Activity activity = sheet.launchActivity();
        if (entry == null || activity == null) return;
        PackageManager packages = activity.getPackageManager();
        Intent launch = packages.getLaunchIntentForPackage(entry.a);
        if (launch == null) return;
        ResolveInfo resolved = packages.resolveActivity(launch, 0);
        ActivityInfo info = resolved == null ? null : resolved.activityInfo;
        int orientation = 0;
        if (info != null) {
            switch (info.screenOrientation) {
                case 0: case 6: case 8: case 11: orientation = 1; break;
                case 1: case 7: case 9: case 12: orientation = 2; break;
                default: break;
            }
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        long launchedAt = System.currentTimeMillis();
        try {
            activity.startActivity(launch);
        } catch (ActivityNotFoundException | SecurityException denied) {
            return;
        }
        com.example.data.games.ScopedPlaytime.afterLaunch(activity, entry.a, launchedAt);
        if (!Settings.canDrawOverlays(activity)) return;
        Context localized = ee2.n(activity.getApplicationContext());
        Configuration configuration = new Configuration();
        configuration.uiMode = 32;
        int sdk = Build.VERSION.SDK_INT;
        if (sdk < 33) configuration.setLocales(localized.getResources().getConfiguration().getLocales());
        Context overlayContext = localized.createConfigurationContext(configuration);
        WindowManager windows = (WindowManager) overlayContext.getSystemService(Context.WINDOW_SERVICE);
        if (windows == null) return;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(-1, -1, 2038, 16778008, -3);
        params.gravity = 8388659;
        if (sdk >= 28) params.layoutInDisplayCutoutMode = sdk < 30 ? 1 : 3;
        if (sdk >= 30) params.setFitInsetsTypes(0);
        final s80[] banner = new s80[1];
        s80 view = new s80(overlayContext, entry.b, orientation, () -> {
            try { windows.removeView(banner[0]); }
            catch (IllegalArgumentException ignored) { }
        });
        banner[0] = view;
        try { windows.addView(view, params); }
        catch (RuntimeException ignored) { return; }
        view.postDelayed(view.O, 2500L);
        view.e();
    }
}
