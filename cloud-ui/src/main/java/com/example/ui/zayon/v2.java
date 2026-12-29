package com.example.ui.zayon;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.view.KeyEvent;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/v2.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/v2.smali
 *
 * AnimatorListenerAdapter dispatcher (covers SplashOverlayView case 5, GameLaunchSheet case 4, etc.).
 * Numeric ID com.example.guarly.cloud.resources.R.id.home_logo replaced by com.example.guarly.cloud.resources.R.id.home_logo. Name preserved.
 */
public final class v2 extends AnimatorListenerAdapter {
    public final /* synthetic */ int a;
    public final /* synthetic */ KeyEvent.Callback b;

    public /* synthetic */ v2(KeyEvent.Callback callback, int i) {
        this.a = i;
        this.b = callback;
    }

    @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
    public final void onAnimationEnd(Animator animator) {
        int i = this.a;
        KeyEvent.Callback callback = this.b;
        switch (i) {
            case 2:
                ((OverlayLogoEffectView) callback).i.h.D();
                break;
        }
    }
}
