package com.example.ui.zayon;
import android.content.Context;
import android.content.res.Resources;
import android.os.Build;
import android.view.Display;
import android.app.Activity;

/** Capability presentation callbacks; the privileged queries themselves remain in host. */
public final class CloudPageMergedRunnable implements Runnable {
    public final int h;
    public final Object i,k;
    public final boolean j;
    public CloudPageMergedRunnable(int h,Object i,Object k,boolean j){this.h=h;this.i=i;this.k=k;this.j=j;}
    // Preserve the existing matching rules; the recovered unbounded loops
    // never exited after their final valid index and stalled the UI executor.
    static void markRefreshRate(s20 capabilities, float rate) {
        int[] rates = GfxProfileApplier.a;
        for (int index = 0; index < rates.length && index < capabilities.a.length; index++) {
            if (Math.abs(rate - rates[index]) < 1.5f) capabilities.a[index] = true;
        }
    }

    static void markColorMode(s20 capabilities, int mode) {
        int[] modes = GfxProfileApplier.c;
        for (int index = 0; index < modes.length && index < capabilities.b.length; index++) {
            if (mode == modes[index]) capabilities.b[index] = true;
        }
    }


    @Override public void run(){
        s20 s20Var=null;
        boolean z=false;
        switch(h){
            case 2:
                q20 q20Var = (q20) this.i;
                boolean z7 = this.j;
                Display display = (Display) this.k;
                if (z7) {
                    q20Var.getClass();
                    int[] iArr = GfxProfileApplier.a;
                    s20Var = new s20();
                    if (display != null) {
                        for (Display.Mode mode : display.getSupportedModes()) {
                            markRefreshRate(s20Var, mode.getRefreshRate());
                        }
                    }
                    try {
                        Resources system = Resources.getSystem();
                        int identifier = system.getIdentifier("config_availableColorModes", "array", "android");
                        if (identifier != 0) {
                            for (int i8 : system.getIntArray(identifier)) {
                                markColorMode(s20Var, i8);
                            }
                        }
                    } catch (RuntimeException unused) {
                    }
                    int i10 = Build.VERSION.SDK_INT;
                    s20Var.c = i10 >= 33;
                    s20Var.d = i10 >= 31;
                    s20Var.e = i10 >= 31;
                    s20Var.f = !GfxProfileApplier.j("ro.gfx.driver.0").isEmpty();
                    if (i10 >= 29 && "true".equals(GfxProfileApplier.j("ro.gfx.angle.supported"))) {
                        z = true;
                    }
                    s20Var.g = z;
                }
                q20Var.e.post(new CloudPageRunnable(9, q20Var, GfxProfileApplier.o(q20Var.a), s20Var));
                return;
            case 6:
                TextureSheet sheet = (TextureSheet)i;
                Context context = (Context)k;
                Activity activity = sheet.a;
                if(j){
                    GfxDeviceCapabilities capabilities = GfxProfileApplier.o(context);
                    activity.runOnUiThread(() -> sheet.i(capabilities));
                }
                GfxDeviceCapabilities capabilities = GameSpaceCapabilityQuery.texture(context);
                activity.runOnUiThread(() -> sheet.i(capabilities));
                return;
        }
    }
}
