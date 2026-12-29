package com.example.ui.zayon;

/** Host transport for cancellation of the retired legacy touch helper. */
public final class g10 implements Runnable {
    public final int h;
    public final Object i;
    public final boolean j;
    public final Object k;

    public g10(int i, Object obj, Object obj2, boolean z) {
        this.h = i;
        this.i = obj;
        this.j = z;
        this.k = obj2;
    }

    @Override public void run() {
        r41 owner = (r41) this.i;
        if (owner.p) return;
        if (!this.j) {
            owner.c();
            return;
        }
        // TouchRunner/TouchBridge and libtouch_engine.so have never been present
        // in this application (see docs/OVERLAY_GFX_ZYCORE_TOUCH.md §5).
        // Don't write an active configuration or launch a missing APK helper.
        // The supported, separately managed ManualTouch motor is unchanged.
        if (!owner.legacyBlocked) {
            owner.legacyBlocked = true;
            com.example.data.logs.AppLogStore.warn("touch", "Controle de toque legado indisponível neste aplicativo");
        }
        if (owner.g != null) owner.c();
    }
}
