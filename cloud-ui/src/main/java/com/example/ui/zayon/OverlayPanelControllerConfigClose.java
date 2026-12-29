package com.example.ui.zayon;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.HandlerThread;
import com.example.guarly.cloud.resources.R;

/** Extracted controller operations: ConfigClose. No independent state. */
final class OverlayPanelControllerConfigClose {
    private OverlayPanelControllerConfigClose() {}

    static void h(OverlayPanelController controller) {
        nk nkVar = controller.m0;
        if (nkVar == null) {
            return;
        }
        // Clear ownership before detach: cancelling a closing animator can
        // deliver its end callback while the old view is being removed.
        controller.m0 = null;
        controller.M(nkVar);
        ok okVar = controller.k0;
        if (okVar != null) {
            okVar.d();
        }
        Bitmap bitmap = controller.n0;
        if (bitmap != null) {
            bitmap.recycle();
            controller.n0 = null;
        }
        if (!controller.M && controller.f && controller.z == null) {
            controller.w.setVisibility(0);
            OverlayPanelController.R(controller.x, true);
            controller.f0(controller.w, controller.x);
        }
    }

    static void i(OverlayPanelController controller) {
        gr grVar = controller.s0;
        if (grVar == null) {
            return;
        }
        controller.M(grVar);
        controller.s0 = null;
        for (fr frVar : controller.r0) {
            if (frVar != null && frVar.f) {
                frVar.f = false;
                frVar.e();
            }
        }
        controller.S();
    }

    static void j(OverlayPanelController controller) {
        e40 e40Var = controller.x0;
        if (e40Var == null) {
            return;
        }
        controller.M(e40Var);
        controller.x0 = null;
        HeatMonitor d40Var = controller.w0;
        if (d40Var != null) {
            d40Var.g = false;
            d40Var.c();
            d40Var.a(d40Var.j);
        }
        controller.S();
    }

    static void k(OverlayPanelController controller) {
        ic0 ic0Var = controller.p0;
        if (ic0Var == null) {
            return;
        }
        try {
            controller.M(ic0Var);
        } finally {
            controller.p0 = null;
        }
        kc0 kc0Var = controller.q0;
        if (kc0Var != null && kc0Var.b) {
            kc0Var.b = false;
            try {
                kc0Var.b();
            } catch (RuntimeException | LinkageError failure) {
                com.example.data.logs.AppLogStore.error("overlay", "Falha ao atualizar marcadores após fechar editor", failure);
            }
        }
        try {
            controller.S();
        } catch (RuntimeException | LinkageError failure) {
            com.example.data.logs.AppLogStore.error("overlay", "Falha ao restaurar painel após fechar editor", failure);
        }
    }

    static void l(OverlayPanelController controller) {
        yf0 yf0Var = controller.j0;
        if (yf0Var == null) {
            return;
        }
        controller.M(yf0Var);
        controller.j0 = null;
        if (!controller.M && controller.f && controller.z == null) {
            controller.w.setVisibility(0);
            OverlayPanelController.R(controller.x, true);
            controller.f0(controller.w, controller.x);
        }
    }

    static void m(OverlayPanelController controller) {
        NetworkPingMonitor pingMonitor = controller.O0;
        if (pingMonitor != null) {
            controller.O0 = null;
            pingMonitor.running = false;
            Handler handler = pingMonitor.workerHandler;
            HandlerThread worker = pingMonitor.workerThread;
            pingMonitor.workerHandler = null;
            pingMonitor.workerThread = null;
            Runnable close = () -> {
                ShellProcessHandle handle = pingMonitor.pingProcess;
                pingMonitor.pingProcess = null;
                try { if (handle != null) handle.close(); }
                catch (RuntimeException | LinkageError ignored) {}
                finally { if (worker != null) worker.quitSafely(); }
            };
            if (handler != null) {
                handler.removeCallbacksAndMessages(null);
                if (!handler.post(close)) new Thread(close, "zayon-net-close").start();
            } else {
                new Thread(close, "zayon-net-close").start();
            }
        }
        ai0 ai0Var = controller.N0;
        if (ai0Var == null) {
            return;
        }
        controller.M(ai0Var);
        controller.N0 = null;
        if (!controller.M && controller.f && controller.z == null) {
            controller.w.setVisibility(0);
            OverlayPanelController.R(controller.x, true);
            controller.f0(controller.w, controller.x);
        }
    }

    static void s(OverlayPanelController controller, boolean z) {
        controller.P0 = false;
        RamCleanEffectView ramCleanView = controller.S0;
        if (ramCleanView == null) {
            return;
        }
        controller.S0 = null;
        ramCleanView.isFinished = true;
        ramCleanView.animator.cancel();
        if (!z) {
            controller.M(ramCleanView);
            return;
        }
        controller.S();
        controller.l.post(new OverlayPairTask(controller, 29, ramCleanView));
    }

    static void t(OverlayPanelController controller, boolean z) {
        controller.J0 = false;
        vc vcVar = controller.M0;
        if (vcVar == null) {
            return;
        }
        controller.M0 = null;
        vcVar.A = true;
        vcVar.w.cancel();
        Bitmap bitmap = vcVar.u;
        if (bitmap != null) {
            bitmap.recycle();
            vcVar.u = null;
        }
        controller.M(vcVar);
        if (z) {
            controller.S();
        }
    }
}
