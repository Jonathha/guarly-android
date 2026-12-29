package com.example.ui.zayon;

import com.example.cloud.ui.GameSpaceDefaults;
import java.util.Arrays;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/jl0.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/jl0.smali
 *
 * Sensitivity / Touch optimization state model (used by OverlayPanelView, TouchSensitivityPanelView, OverlayPanelController).
 * Names preserved.
 */
public final class TouchSensitivityState {
    public boolean a;
    public boolean b;
    public int c = 1;
    public final float[] d = new float[4];
    public final float[] e = new float[4];

    public TouchSensitivityState() {
        float sensitivity = GameSpaceDefaults.current().touchSensitivityDefault;
        Arrays.fill(d, sensitivity);
        Arrays.fill(e, sensitivity);
    }

    /** Neutral gains do not start the manual input service and must not
     * suppress independently enabled controls. Invalid values still go
     * through the manual gate, which rejects them rather than falling back. */
    public boolean requestsManualEffect() {
        return a && (c < 0 || c >= d.length || d[c] != 1f || e[c] != 1f);
    }

    public final TouchSensitivityState a() {
        TouchSensitivityState jl0Var = new TouchSensitivityState();
        jl0Var.a = this.a;
        jl0Var.b = this.b;
        jl0Var.c = this.c;
        System.arraycopy(this.d, 0, jl0Var.d, 0, 4);
        System.arraycopy(this.e, 0, jl0Var.e, 0, 4);
        return jl0Var;
    }
}
