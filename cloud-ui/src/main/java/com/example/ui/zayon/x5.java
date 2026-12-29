package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.PathInterpolator;
import com.example.R;
import java.util.Locale;

public final /* synthetic */ class x5 implements ValueAnimator.AnimatorUpdateListener {
    public final /* synthetic */ int a;
    public final /* synthetic */ Object b;

    public /* synthetic */ x5(int i, Object obj) {
        this.a = i;
        this.b = obj;
    }

    @Override // android.animation.ValueAnimator.AnimatorUpdateListener
    public final void onAnimationUpdate(ValueAnimator valueAnimator) {
        int i = this.a;
        Object obj = this.b;
        switch (i) {
            case 0:
                ((FloatTweenCallback) obj).h(((Float) valueAnimator.getAnimatedValue()).floatValue());
                break;
            case 6: {
                FloatValueTween tween = (FloatValueTween) obj;
                float val = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                tween.b = val;
                tween.a.h(val);
                break;
            }
            case 13:
                View ring = (View) obj;
                float fFloatValue4 = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                ring.setScaleX((0.3f * fFloatValue4) + 1.0f);
                ring.setScaleY((fFloatValue4 * 0.8f) + 1.0f);
                break;
        }
    }
}
