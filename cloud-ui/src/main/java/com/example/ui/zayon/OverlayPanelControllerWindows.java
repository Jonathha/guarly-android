package com.example.ui.zayon;

import android.os.Build;
import android.view.View;
import android.view.WindowManager;

/** Extracted controller operations: Windows. No independent state. */
final class OverlayPanelControllerWindows {
    private OverlayPanelControllerWindows() {}

    static void C(OverlayPanelController controller) {
        OverlayPanelView panelView = controller.z;
        if (panelView == null) {
            return;
        }
        int i = controller.j.g;
        WindowManager.LayoutParams layoutParams = controller.A;
        if (layoutParams.height != i) {
            layoutParams.height = i;
            controller.f0(panelView, layoutParams);
        }
    }

    static WindowManager.LayoutParams H(OverlayPanelController controller, int i, int i2, boolean z) {
        WindowManager.LayoutParams layoutParams = visualParams(i, i2, z);
        float f = controller.L;
        if (f >= 0.0f) {
            layoutParams.screenBrightness = f;
        }
        return layoutParams;
    }

    static WindowManager.LayoutParams visualParams(int i, int i2, boolean z) {
        WindowManager.LayoutParams layoutParams = new WindowManager.LayoutParams(i, i2, 2038, !z ? 16778040 : 16778024, -3);
        layoutParams.gravity = 8388659;
        int i3 = Build.VERSION.SDK_INT;
        if (i3 >= 30) {
            layoutParams.layoutInDisplayCutoutMode = 3;
            layoutParams.setFitInsetsTypes(0);
        } else if (i3 >= 28) {
            layoutParams.layoutInDisplayCutoutMode = 1;
        }
        if (!z) {
            layoutParams.alpha = 0.8f;
        }
        return layoutParams;
    }

    static void M(OverlayPanelController controller, View view) {
        if (view == null) {
            return;
        }
        // A full-screen touchable window must be detached even when refreshing
        // the input engine fails. Otherwise an invisible window can swallow game taps.
        boolean tracked = controller.Q.remove(view);
        boolean modalAttached = !controller.Q.isEmpty();
        boolean refresh = tracked && controller.s.n != modalAttached;
        if (refresh) controller.s.n = modalAttached;
        try {
            detachWindow(controller, view, tracked);
        } finally {
            if (refresh) {
                try {
                    controller.s.d();
                } catch (RuntimeException | LinkageError error) {
                    com.example.data.logs.AppLogStore.error("overlay", "Falha ao atualizar controle após fechar janela", error);
                }
            }
        }
    }

    static void detachWindow(OverlayPanelController controller, View view, boolean knownAdded) {
        try {
            controller.i.removeViewImmediate(view);
        } catch (RuntimeException | LinkageError error) {
            // A successfully added window can still await its first traversal.
            // Try deferred removal even before isAttachedToWindow becomes true.
            boolean attached = view.isAttachedToWindow();
            if (!knownAdded && !attached) return;
            if (attached) com.example.data.logs.AppLogStore.error("overlay", "Falha ao remover janela do painel", error);
            // Disable touch before the deferred detach. A hidden child alone does
            // not guarantee that its owning WindowManager window stops taking taps.
            if (attached && view.getLayoutParams() instanceof WindowManager.LayoutParams) {
                WindowManager.LayoutParams params = (WindowManager.LayoutParams) view.getLayoutParams();
                params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                try {
                    controller.i.updateViewLayout(view, params);
                } catch (RuntimeException | LinkageError ignored) {
                    // Still attempt hiding and removing the window below.
                }
            }
            try {
                view.setVisibility(View.GONE);
                controller.i.removeView(view);
            } catch (RuntimeException | LinkageError deferredError) {
                if (attached || view.isAttachedToWindow()) {
                    com.example.data.logs.AppLogStore.error("overlay", "Falha ao remover janela do painel após ocultar", deferredError);
                }
            }
        }
    }

    static boolean a(OverlayPanelController controller, View view, WindowManager.LayoutParams layoutParams) {
        try {
            controller.b(view, layoutParams);
            return true;
        } catch (RuntimeException unused) {
            return false;
        }
    }

    static <T extends View> boolean openConfig(OverlayPanelController controller, OverlayPanelView source,
            java.util.function.Supplier<T> create,
            java.util.function.Function<T, WindowManager.LayoutParams> params,
            java.util.function.Consumer<T> owner) {
        if (controller.M || !controller.f || controller.z != source || controller.B) return false;
        return OverlayConfigTransition.open(create, view -> controller.b(view, params.apply(view)), view -> {
            owner.accept(view);
            if (source != null) {
                controller.l.removeCallbacks(controller.z1);
                controller.z = null;
                controller.A = null;
                controller.B = false;
                controller.g0(false);
                controller.M(source);
            }
        }, failure -> {
            com.example.data.logs.AppLogStore.error("overlay", "Falha ao abrir configuração; painel anterior preservado", failure);
            if (source != null) source.n(3, "Não foi possível abrir a configuração.");
            else controller.S();
        });
    }

    static void b(OverlayPanelController controller, View view, WindowManager.LayoutParams layoutParams) {
        controller.i.addView(view, layoutParams);
        boolean tracked = false;
        try {
            boolean touchable = (layoutParams.flags & 16) == 0;
            int width = layoutParams.width;
            boolean fullWidth = width == -1 || width >= controller.j.f;
            if (touchable && fullWidth && controller.Q.add(view)) {
                tracked = true;
                if (!controller.s.n) {
                    controller.s.n = true;
                    controller.s.d();
                }
            }
        } catch (RuntimeException | Error failure) {
            // addView already succeeded. Roll it back before the calling modal
            // treats the operation as a failure and discards its view reference.
            if (tracked) controller.Q.remove(view);
            controller.s.n = !controller.Q.isEmpty();
            // Restore the input gate to the actual attached windows after rollback.
            try { controller.s.d(); }
            catch (RuntimeException | LinkageError ignored) { }
            finally { detachWindow(controller, view, true); }
            com.example.data.logs.AppLogStore.error("overlay", "Falha ao configurar janela do painel; inclusão revertida", failure);
            throw failure;
        }
    }

    static void f0(OverlayPanelController controller, View view, WindowManager.LayoutParams layoutParams) {
        if (view == null) {
            return;
        }
        try {
            controller.i.updateViewLayout(view, layoutParams);
        } catch (RuntimeException unused) {
        }
    }
}
