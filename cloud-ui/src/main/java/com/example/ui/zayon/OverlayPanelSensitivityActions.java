package com.example.ui.zayon;

import android.view.animation.PathInterpolator;

final class OverlayPanelSensitivityActions {

    // Invoked only for the same control selected on press and validated on release.
    // All cases consume the release; persistence and refresh failures retain their original handling.
    static boolean release(OverlayPanelView panel, TouchSensitivityPanelView fm0Var, int i5, float x2) {
        switch (i5) {
            case 1:
            case 14:
                ((OverlayPanelView) fm0Var.k.i).c();
                return true;
            case 2:
                TouchSensitivityState jl0Var = fm0Var.n;
                boolean z = jl0Var.a;
                jl0Var.a = !z;
                fm0Var.x.c(!z ? 1.0f : 0.0f, 300L, TouchSensitivityPanelView.o1);
                FloatValueTween xkVar = fm0Var.y;
                float f = z ? 0.0f : 1.0f;
                PathInterpolator pathInterpolator = AnimInterpolators.h;
                xkVar.c(f, 250L, pathInterpolator);
                fm0Var.E.c(z ? 0.35f : 1.0f, 300L, pathInterpolator);
                return true;
            case 3:
                TouchSensitivityState jl0Var2 = fm0Var.n;
                boolean z2 = jl0Var2.b;
                jl0Var2.b = !z2;
                fm0Var.z.c(!z2 ? 1.0f : 0.0f, 300L, TouchSensitivityPanelView.o1);
                fm0Var.A.c(z2 ? 0.0f : 1.0f, 250L, AnimInterpolators.h);
                return true;
            case 4:
                if (fm0Var.h1 >= 0) {
                    int iS = fm0Var.s(x2);
                    int i6 = fm0Var.h1;
                    if (iS == i6) {
                        fm0Var.q(i6);
                        return true;
                    }
                }
                break;
            case 5:
                fm0Var.n = fm0Var.m.a();
                ((OverlayPanelView) fm0Var.k.i).c();
                return true;
            case 6:
                if (!fm0Var.o) {
                    TouchSensitivityState saved = fm0Var.n.a();
                    OverlayPanelView dm0Var = (OverlayPanelView) fm0Var.k.i;
                    OverlayPanelController dl0Var = dm0Var.t;
                    gp3 gp3Var = dl0Var.k;
                    if (!SensitivityUiState.persist(() -> gp3Var.l0(saved), failure -> {
                        com.example.data.logs.AppLogStore.error("overlay", "Falha ao salvar configuração de sensibilidade", failure);
                        android.widget.Toast.makeText(panel.getContext(),
                                com.example.guarly.cloud.resources.R.string.tp_mc_save_failed,
                                android.widget.Toast.LENGTH_LONG).show();
                    })) {
                        return true;
                    }
                    // "Saved" confirms preferences only. Actual motor state
                    // is separately reported by OverlayPanelController.
                    fm0Var.m = saved;
                    fm0Var.o = true;
                    fm0Var.F.c(1.0f, 250L, AnimInterpolators.h);
                    dm0Var.k = saved.a;
                    dm0Var.G.invalidate();
                    try {
                        r41 r41Var = dl0Var.s;
                        r41Var.e = saved;
                        r41Var.d();
                        OverlayControlConfig fl0VarB = gp3Var.b(2);
                        fr frVar = dl0Var.r0[fl0VarB.a];
                        if (frVar != null) {
                            frVar.g(dl0Var.Z(fl0VarB));
                        }
                    } catch (RuntimeException | LinkageError failure) {
                        com.example.data.logs.AppLogStore.error("overlay", "Sensibilidade salva; falha ao atualizar controle", failure);
                        android.widget.Toast.makeText(panel.getContext(),
                                com.example.guarly.cloud.resources.R.string.tp_mc_refresh_failed,
                                android.widget.Toast.LENGTH_LONG).show();
                    }
                    fm0Var.scheduleSavedClose();
                    return true;
                }
                break;
            case 7:
                TouchSensitivityState jl0Var3 = fm0Var.n;
                fm0Var.p(jl0Var3.e[jl0Var3.c] - 0.05f, true);
                return true;
            case 8:
                TouchSensitivityState jl0Var4 = fm0Var.n;
                fm0Var.p(jl0Var4.e[jl0Var4.c] + 0.05f, true);
                return true;
            case 10:
                TouchSensitivityState jl0Var5 = fm0Var.n;
                fm0Var.p(jl0Var5.d[jl0Var5.c] - 0.05f, false);
                return true;
            case 11:
                TouchSensitivityState jl0Var6 = fm0Var.n;
                fm0Var.p(jl0Var6.d[jl0Var6.c] + 0.05f, false);
                return true;
            case 13:
                fm0Var.q(3);
                OverlayPanelView dm0Var2 = (OverlayPanelView) fm0Var.k.i;
                OverlayPanelController dl0Var2 = dm0Var2.t;
                TouchSensitivityState jl0VarA2 = dm0Var2.N.n.a();
                if (dl0Var2.s0 == null && !dl0Var2.M && dl0Var2.f) {
                    dl0Var2.F(dl0Var2.k.b(2), fm0Var.controlsAvailable(), jl0VarA2);
                    return true;
                }
                break;
            case 15:
                OverlayPanelView dm0Var3 = (OverlayPanelView) fm0Var.k.i;
                dm0Var3.c();
                if (!SensitivityUiState.warningOpensActivation(fm0Var.unsupportedDevice())) return true;
                OverlayPanelController dl0Var3 = dm0Var3.t;
                dl0Var3.getClass();
                dl0Var3.w(new dk0(dl0Var3, 14), false);
                return true;
        }
        return true;
    }
}
