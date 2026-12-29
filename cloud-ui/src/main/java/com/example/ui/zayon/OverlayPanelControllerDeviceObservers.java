package com.example.ui.zayon;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.provider.Settings;
import com.example.MainActivity;

/** Extracted controller operations: DeviceObservers. No independent state. */
final class OverlayPanelControllerDeviceObservers {
    private OverlayPanelControllerDeviceObservers() {}

    static void G(OverlayPanelController controller) {
        controller.Q(false);
        Context context = controller.a;
        Intent intent = new Intent(context, (Class<?>) MainActivity.class);
        intent.addFlags(872415232);
        intent.putExtra("com.zayon.optimize.OPEN_PAIR", true);
        try {
            context.startActivity(intent);
        } catch (RuntimeException unused) {
        }
    }

    static void Y(OverlayPanelController controller, boolean z) {
        OverlayDockPresentation.showGuide(controller, z);
    }

    static void c0(OverlayPanelController controller) {
        controller.D0 = false;
        controller.F0 = false;
        dk0 dk0Var = controller.H0;
        Handler handler = controller.l;
        handler.removeCallbacks(dk0Var);
        handler.removeCallbacks(controller.I0);
        controller.O();
    }

    static void g0(OverlayPanelController controller, boolean z) {
        if (z == controller.b1) {
            return;
        }
        controller.b1 = z;
        xk0 xk0Var = controller.d1;
        OverlayEventReceiver g7Var = controller.c1;
        Context context = controller.a;
        try {
            if (z) {
                qv3.g(context, g7Var, new IntentFilter("android.media.VOLUME_CHANGED_ACTION"), null, 4);
                context.getContentResolver().registerContentObserver(Settings.System.getUriFor("screen_brightness"), false, xk0Var);
            } else {
                context.unregisterReceiver(g7Var);
                context.getContentResolver().unregisterContentObserver(xk0Var);
            }
        } catch (RuntimeException | LinkageError failure) {
            com.example.data.logs.AppLogStore.error("overlay", "Falha ao atualizar observadores da janela", failure);
        }
    }

    static String h0(OverlayPanelController controller) {
        return OverlayDockPresentation.guideTarget(controller);
    }
}
