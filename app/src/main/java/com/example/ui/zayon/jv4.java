package com.example.ui.zayon;

import android.content.Context;
import android.content.Intent;
import com.zayon.optimize.overlay.OverlayService;

/* JADX INFO: loaded from: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/jv4.smali */
public abstract class jv4 {
    /* JADX WARN: Code duplicated, block: B:11:0x002d  */
    public static int g(Context context, String str, java.util.function.BooleanSupplier valid) {
        return g(context, str, valid, () -> {});
    }

    /** Tell the durable receipt owner immediately before the only call which
     * can deliver the game Intent. An exception after that point is uncertain. */
    public static int g(Context context, String str, java.util.function.BooleanSupplier valid,
                        Runnable beforeStart) {
        boolean z = false;
        boolean attempted = false;
        try {
            Intent launchIntentForPackage = context.getPackageManager().getLaunchIntentForPackage(str);
            // A missing panel does not block an otherwise authorized start.
            // A refused start authorization, on the other hand, must not open the game.
            if (launchIntentForPackage == null || !valid.getAsBoolean()) return 0;
            launchIntentForPackage.addFlags(268435456);
            attempted = true;
            z = com.zayon.optimize.overlay.PanelAttempt.begin(context, str, valid);
            if (valid.getAsBoolean()) {
                beforeStart.run();
                context.startActivity(launchIntentForPackage);
                return z ? 2 : 1;
            }
        } catch (RuntimeException error) {
            com.example.data.logs.AppLogStore.error("gamespace", "Falha ao despachar jogo " + str, error);
        }
        if (attempted) com.zayon.optimize.overlay.PanelAttempt.current = null;
        if (z) {
            try {
                context.startService(new Intent(context, (Class<?>) OverlayService.class).setAction("com.zayon.optimize.overlay.STOP"));
            } catch (RuntimeException error) {
                com.example.data.logs.AppLogStore.warn("overlay", "Falha ao encerrar tentativa interrompida", error);
            }
        }
        return 0;
    }
}
