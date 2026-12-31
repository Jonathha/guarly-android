package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import com.example.guarly.cloud.resources.R;

/** Extracted controller operations: PanelMotion. No independent state. */
final class OverlayPanelControllerPanelMotion {
    private OverlayPanelControllerPanelMotion() {}

    static void I(OverlayPanelController controller) {
        float f = controller.C;
        float f2 = controller.F / 2.0f;
        float f3 = f + f2;
        float f4 = f2 + controller.D;
        OverlayDnsFailureCallback failureCallback = new OverlayDnsFailureCallback(controller);
        OverlayTheme theme = controller.j;
        controller.y = new OverlayLogoEffectView(theme, f3, f4, failureCallback);
        if (!controller.a(controller.y, controller.H(theme.f, theme.g, false))) {
            controller.y = null;
            controller.D();
            return;
        }
        OverlayLogoEffectView logoEffectView = controller.y;
        logoEffectView.getClass();
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(0.0f, 3200.0f);
        logoEffectView.t = valueAnimatorOfFloat;
        valueAnimatorOfFloat.setDuration(3200L);
        logoEffectView.t.setInterpolator(new LinearInterpolator());
        logoEffectView.t.addUpdateListener(new OverlayAnimationUpdate(14, logoEffectView));
        logoEffectView.t.addListener(new v2(logoEffectView, 2));
        logoEffectView.t.start();
    }

    static void S(OverlayPanelController controller) {
        if (!controller.M && controller.f && controller.z == null) {
            controller.w.setAlpha(controller.H[8]);
            controller.w.setVisibility(0);
            OverlayPanelController.R(controller.x, true);
            controller.f0(controller.w, controller.x);
        }
    }

    static void U(OverlayPanelController controller) {
        if (controller.z != null || controller.M || !controller.f) return;
        try {
            expand(controller);
        } catch (RuntimeException failure) {
            controller.l.removeCallbacks(controller.z1);
            controller.g0(false);
            controller.M(controller.z);
            controller.z = null;
            controller.A = null;
            controller.B = false;
            controller.S();
            android.widget.Toast.makeText(controller.a, "Não foi possível expandir o painel.", android.widget.Toast.LENGTH_LONG).show();
        }
    }

    static void expand(OverlayPanelController controller) {
        OverlayPanelView controlsPanelView;
        if (controller.z == null && !controller.M && controller.f) {
            controller.v();
            OverlayTheme theme = controller.j;
            int[] iArr = OverlayPanelContentPresentation.slots(controller.k);
            OverlayPanelView newPanelView = new OverlayPanelView(theme, iArr, controller.k.n0(), controller);
            controller.z = newPanelView;
            newPanelView.C = controller.q();
            OverlayPanelView volumePanelView = controller.z;
            volumePanelView.D = OverlayPanelContentPresentation.volumePercent(controller.r);
            controller.z.h = controller.notificationBlocker.prefs.getBoolean("on", false);
            controller.z.i = controller.batterySaver.prefs.getBoolean("on", false);
            OverlayPanelView switchesPanelView = controller.z;
            v10 v10Var = controller.i0;
            switchesPanelView.j = v10Var != null && v10Var.h;
            int i5 = 0;
            while (true) {
                controlsPanelView = controller.z;
                boolean[] zArr = controlsPanelView.l;
                if (i5 >= zArr.length) {
                    break;
                }
                zArr[i5] = controller.k.b(i5).b;
                i5++;
            }
            int iRound2 = GfxProfileApplier.confirmedRefreshRate(controller.a, controller.b);
            controlsPanelView.m = iRound2 > 0;
            OverlayPanelView fpsPanelView = controller.z;
            if (iRound2 <= 0) {
                iRound2 = Math.round(controller.i.getDefaultDisplay().getRefreshRate());
            }
            fpsPanelView.n = String.valueOf(iRound2);
            controller.z.o = controller.k.r().c;
            controller.z.p = controller.showTouches.prefs.getBoolean("on", false);
            OverlayPanelView soundPanelView = controller.z;
            soundPanelView.q = controller.D0;
            soundPanelView.r = false;
            controller.z.j();
            OverlayFpsGaugeView fpsGauge = controller.z.F;
            fpsGauge.v = 0.0f;
            fpsGauge.w = 0L;
            fpsGauge.invalidate();
            OverlayTheme activeTheme = controller.j;
            WindowManager.LayoutParams layoutParamsH = controller.H(activeTheme.f, activeTheme.g, true);
            controller.A = layoutParamsH;
            controller.b(controller.z, layoutParamsH);
            controller.z.setPivotX(controller.j.f / 2.0f);
            controller.z.setPivotY(0.0f);
            controller.w.setVisibility(4);
            OverlayPanelController.R(controller.x, false);
            controller.f0(controller.w, controller.x);
            controller.B = false;
            controller.l.removeCallbacks(controller.z1);
            controller.l.post(controller.z1);
            controller.g0(true);
            controller.saveVisualState();
        }
    }

    static void c(OverlayPanelController controller, final float[] fArr) {
        ValueAnimator valueAnimator = controller.I;
        if (valueAnimator != null) {
            valueAnimator.cancel();
        }
        final float[] fArr2 = (float[]) controller.H.clone();
        final float[] fArr3 = new float[10];
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(0.0f, 350.0f);
        controller.I = valueAnimatorOfFloat;
        valueAnimatorOfFloat.setDuration(350L);
        controller.I.setInterpolator(OverlayPanelController.A1);
        controller.I.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: jk0
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator2) {
                float fFloatValue = ((Float) valueAnimator2.getAnimatedValue()).floatValue();
                OverlayDockMotion.interpolate(fArr2, fArr, fArr3, fFloatValue);
                controller.d(fArr3);
            }
        });
        controller.I.start();
    }

    static void d(OverlayPanelController controller, float[] fArr) {
        System.arraycopy(fArr, 0, controller.H, 0, 10);
        float scale = OverlayDockGeometry.updateBounds(controller, fArr);
        ec ecVar = controller.w;
        if (ecVar != null) {
            ecVar.setAlpha(fArr[8]);
            OverlayDockGeometry.updateShape(controller.w, fArr, scale, controller.x.x);
            controller.f0(controller.w, controller.x);
        }
    }

    static float[] d0(OverlayPanelController controller) {
        return OverlayDockGeometry.dockedFrame(controller);
    }

    static void g(OverlayPanelController controller) {
        OverlayDockPresentation.clampLauncher(controller);
    }

    static void w(OverlayPanelController controller, Runnable runnable, boolean z) {
        if (controller.z == null || controller.B) {
            return;
        }
        if (z) controller.host.dismissPanel(controller);
        controller.B = true;
        controller.l.removeCallbacks(controller.z1);
        OverlayPanelView panelView = controller.z;
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(0.0f, 1.0f);
        valueAnimatorOfFloat.setDuration(400L);
        valueAnimatorOfFloat.setInterpolator(OverlayPanelController.A1);
        valueAnimatorOfFloat.addUpdateListener(new OverlayAnimationUpdate(17, panelView));
        valueAnimatorOfFloat.addListener(new uk0(controller, panelView, z, runnable));
        valueAnimatorOfFloat.start();
    }
}
