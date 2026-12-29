package com.example.ui.zayon;

import com.example.guarly.cloud.resources.R;
import java.util.ArrayList;

/** Extracted controller operations: Controls. No independent state. */
final class OverlayPanelControllerControls {
    private OverlayPanelControllerControls() {}

    static void manualTouchChanged(OverlayPanelController controller, String state) {
        if (controller.M) return;
        // Re-read from the live controller; a queued callback must not display stale ACTIVE.
        String actual = controller.s.manualTouchState();
        if (!state.equals(actual)) return;
        OverlayPanelView panel = controller.z;
        if (panel != null) {
            panel.G.invalidate();
            if (panel.N != null) panel.N.updateManualTouchStatus();
        }
        if ("ACTIVE".equals(actual)) {
            com.example.data.logs.AppLogStore.info("overlay", "Sensibilidade manual: motor ativo");
            // The panel itself pauses the engine; no successful status will be shown while modal.
            if (controller.f && !controller.s.n) controller.X(1, "Motor de sensibilidade ativo");
        } else if ("UNAVAILABLE".equals(actual)) {
            com.example.data.logs.AppLogStore.warn("overlay", "Sensibilidade manual: motor indisponível");
            if (controller.f && !controller.s.n) controller.X(2, "Sensibilidade não aplicada neste dispositivo");
        }
        // UNSUPPORTED_DEVICE is shown in the actual sensitivity editor, not
        // as a repeated pop-up over the game. Its evidence was logged once.
    }

    static void B(OverlayPanelController controller, int i) {
        if (controller.s0 == null && !controller.M && controller.f) {
            OverlayControlConfig controlConfig = controller.k.b(i);
            boolean zD = controller.s.c.d();
            boolean z = controlConfig.b;
            if (z || zD) {
                controlConfig.b = !z;
                controller.k.V(controlConfig);
                fr frVar = controller.r0[controlConfig.a];
                if (frVar != null) {
                    frVar.g(controller.Z(controlConfig));
                }
                controller.J(controlConfig);
            }
            if (!z) {
                controller.F(controlConfig, zD, null);
                return;
            }
            OverlayPanelView panelView = controller.z;
            if (panelView != null) {
                panelView.l[i] = false;
                panelView.G.invalidate();
                controller.z.n(2, controller.a.getString(i == 0 ? com.example.guarly.cloud.resources.R.string.hd_drag_off : com.example.guarly.cloud.resources.R.string.hd_stable_aim_off));
            }
        }
    }

    static void F(OverlayPanelController controller, OverlayControlConfig controlConfig, boolean z, TouchSensitivityState touchState) {
        OverlayTheme theme = controller.j;
        if (!controller.openConfig(controller.z,
                () -> new gr(theme, controlConfig, z, new hu3(controller, touchState, false)),
                view -> controller.H(theme.f, theme.g, true), view -> controller.s0 = view)) {
            return;
        }
        for (fr frVar : controller.r0) {
            if (frVar != null && !frVar.f) {
                frVar.f = true;
                frVar.e();
            }
        }
    }

    static void J(OverlayPanelController controller, OverlayControlConfig controlConfig) {
        OverlayTheme theme = controller.j;
        float fB = fr.b(theme, controlConfig);
        float fC = fr.c(theme, controlConfig);
        r41 r41Var = controller.s;
        r41Var.getClass();
        int i = controlConfig.a;
        if (i == 2) {
            r41Var.C = controlConfig.a();
            r41Var.D = fB;
            r41Var.E = fC;
        } else {
            r41Var.z[i] = controlConfig.a();
            r41Var.A[i] = fB;
            r41Var.B[i] = fC;
        }
        r41Var.d();
    }

    static void L(OverlayPanelController controller) {
        String str = fd0.a;
        int i = 0;
        int i2 = controller.a.getApplicationContext().getSharedPreferences("zayon_overlay", 0).getInt("map_rev", 0);
        int i3 = controller.v0;
        if (i2 == i3) {
            return;
        }
        boolean z = i3 < 0;
        controller.v0 = i2;
        if (z) {
            return;
        }
        gp3 gp3Var = controller.k;
        TouchSensitivityState touchState = gp3Var.n0();
        r41 r41Var = controller.s;
        r41Var.e = touchState;
        r41Var.d();
        ArrayList arrayListJ = gp3Var.J();
        kc0 kc0Var = controller.q0;
        if (kc0Var != null) {
            int I = gp3Var.I();
            ArrayList arrayList = (ArrayList) kc0Var.g;
            arrayList.clear();
            arrayList.addAll(arrayListJ);
            kc0Var.d = I;
            kc0Var.c();
            kc0Var.b();
        }
        ArrayList arrayList2 = r41Var.f;
        arrayList2.clear();
        arrayList2.addAll(arrayListJ);
        r41Var.d();
        while (true) {
            fr[] frVarArr = controller.r0;
            if (i >= frVarArr.length) {
                break;
            }
            OverlayControlConfig controlConfig = gp3Var.b(i);
            fr frVar = frVarArr[i];
            if (frVar != null) {
                frVar.g(controller.Z(controlConfig));
            }
            controller.J(controlConfig);
            i++;
        }
        ok okVar = controller.k0;
        if (okVar != null) {
            okVar.c();
            mk mkVar = controller.l0;
            if (mkVar != null) {
                mkVar.b();
            }
        }
    }

    static OverlayControlConfig Z(OverlayPanelController controller, OverlayControlConfig controlConfig) {
        if (controlConfig.a != 2) {
            return controlConfig;
        }
        TouchSensitivityState touchState = controller.k.n0();
        OverlayControlConfig updatedConfig = controlConfig.a();
        updatedConfig.b = touchState.a && touchState.c == 3;
        return updatedConfig;
    }
}
