package com.example.ui.zayon;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import com.example.guarly.cloud.resources.R;
import java.util.ArrayList;
import java.util.Locale;

/** Existing Game Space UI-only branches, extracted from the shared host dispatcher. */
public final class CloudPageRunnable implements Runnable {
    private final int h;
    private final Object i,j,k;
    public CloudPageRunnable(int h,Object i,Object j,Object k){this.h=h;this.i=i;this.j=j;this.k=k;}
    @Override public void run(){
        Drawable applicationIcon;
        switch(h){
            case 8: {
                final q20 q20Var = (q20) this.i;
                final String str7 = (String) this.j;
                final ImageView imageView = (ImageView) this.k;
                try {
                    applicationIcon = q20Var.a.getPackageManager().getApplicationIcon(str7);
                } catch (PackageManager.NameNotFoundException unused) {
                    applicationIcon = null;
                }
                final Drawable loadedIcon = applicationIcon;
                q20Var.e.post(() -> {
                    if (loadedIcon != null) {
                        q20Var.C0.put(str7, loadedIcon);
                    }
                    if (str7.equals(imageView.getTag())) {
                        imageView.setImageDrawable(loadedIcon);
                    }
                });
                return;
            }
            case 9: {
                q20 q20Var2 = (q20) this.i;
                GfxDeviceCapabilities u20Var = (GfxDeviceCapabilities) this.j;
                s20 s20Var = (s20) this.k;
                if (q20Var2.A0) {
                    return;
                }
                boolean changed = u20Var.a != q20Var2.u0.a
                        || u20Var.b != q20Var2.u0.b
                        || u20Var.c != q20Var2.u0.c
                        || u20Var.d != q20Var2.u0.d;
                q20Var2.u0 = u20Var;
                if (q20Var2.t0 != null) {
                    if (changed) {
                        q20Var2.a();
                    }
                    return;
                }
                q20Var2.t0 = s20Var;
                Context context3 = q20Var2.b;
                boolean[] zArr = new boolean[4];
                String[] strArr = new String[4];
                for (int i10 = 0; i10 < 4; i10++) {
                    strArr[i10] = String.valueOf(GfxProfileApplier.a[i10]);
                    zArr[i10] = !s20Var.a[i10];
                }
                q20Var2.U = new CloudGfxTabs(q20Var2, R.id.gf_seg_hz, strArr, null, true, 28, 12.5f, zArr, new j20(q20Var2, 1));
                boolean[] zArr2 = s20Var.b;
                boolean[] zArr3 = {!zArr2[0], !zArr2[1], !zArr2[2]};
                String[] strArr2 = {
                        context3.getString(R.string.gs_cmode_natural),
                        context3.getString(R.string.gs_cmode_vivid),
                        context3.getString(R.string.gs_cmode_high_contrast)
                };
                q20Var2.V = new CloudGfxTabs(q20Var2, R.id.gf_seg_cm, strArr2, null, false, 28, 12.5f, zArr3, new j20(q20Var2, 2));
                boolean[] zArr4 = new boolean[5];
                for (int i11 = 0; i11 < 4; i11++) {
                    zArr4[i11] = !s20Var.c;
                }
                q20Var2.W = new CloudGfxTabs(q20Var2, R.id.gf_seg_fps, new String[]{"30", "60", "90", "120", context3.getString(R.string.gs_fps_max)}, null, true, 28, 12.5f, zArr4, new j20(q20Var2, 3));
                String[] strArr3 = {context3.getString(R.string.gs_drv_default), "Game Driver", "Vulkan"};
                String[] strArr4 = {
                        context3.getString(R.string.gs_drv_sub_system),
                        context3.getString(R.string.gs_drv_sub_updatable),
                        context3.getString(R.string.gs_drv_sub_experimental)
                };
                boolean[] zArr5 = {false, !s20Var.f, !s20Var.g};
                q20Var2.X = new CloudGfxTabs(q20Var2, R.id.gf_seg_drv, strArr3, strArr4, false, 34, 12.0f, zArr5, new j20(q20Var2, 4));
                String[] strArr5 = {
                        context3.getString(R.string.gs_gm_standard),
                        context3.getString(R.string.gs_gm_performance),
                        context3.getString(R.string.gs_gm_saver)
                };
                boolean z13 = !s20Var.d;
                boolean[] zArr6 = {false, z13, z13};
                q20Var2.Y = new CloudGfxTabs(q20Var2, R.id.gf_seg_gm, strArr5, null, false, 28, 12.0f, zArr6, new j20(q20Var2, 5));
                q20Var2.Z = new CloudGfxTabs(q20Var2, R.id.gf_seg_anim, new String[]{
                        context3.getString(R.string.gs_anim_normal),
                        context3.getString(R.string.gs_anim_fast),
                        context3.getString(R.string.gs_anim_off)
                }, null, false, 28, 12.0f, null, new j20(q20Var2, 6));
                q20.i(q20Var2.t, q20Var2.n(strArr, zArr, " Hz"));
                q20.i(q20Var2.u, q20Var2.n(strArr2, zArr3, ""));
                q20.i(q20Var2.v, s20Var.c ? null : context3.getString(R.string.gs_unsupported_device));
                StringBuilder sb = new StringBuilder(s20Var.g ? context3.getString(R.string.gs_drv_vulkan_angle) : "");
                if (!s20Var.f) {
                    sb.append(sb.length() > 0 ? " " : "");
                    sb.append(context3.getString(R.string.gs_unsupported_items, "Game Driver"));
                }
                if (!s20Var.g) {
                    sb.append(sb.length() > 0 ? ". " : "");
                    sb.append(context3.getString(R.string.gs_unsupported_items, "Vulkan"));
                }
                q20.i(q20Var2.w, sb.toString());
                q20Var2.C.setEnabled(s20Var.c);
                q20Var2.E.setAlpha(s20Var.c ? 1.0f : 0.4f);
                q20Var2.K.setAlpha(s20Var.e ? 1.0f : 0.4f);
                q20Var2.a();
                return;
            }
            case 16: {
                qm0 qm0Var = (qm0) this.i;
                View view3 = (View) this.j;
                pm0 pm0Var = (pm0) this.k;
                LinearLayout linearLayout = qm0Var.A;
                linearLayout.removeView(view3);
                ArrayList<pm0> arrayList3 = new ArrayList<>(qm0Var.j0);
                arrayList3.remove(pm0Var);
                qm0Var.j0 = arrayList3;
                qm0Var.h0--;
                qm0Var.i0 += pm0Var.d;
                qm0Var.x.setText("+" + String.format(Locale.US, "%.1f", Float.valueOf(qm0Var.i0 / 1024.0f)).replace('.', ',') + " GB");
                if (linearLayout.getChildCount() == 0) {
                    qm0Var.f(true);
                }
                return;
            }
        }
    }
}
