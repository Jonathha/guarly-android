package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import com.example.guarly.cloud.resources.R;

public final class IslandSheetBackgroundDrawable extends Drawable {
    public final int a;
    public final int b;
    public final int c;
    public final int d;
    public final float e;
    public final Paint f = new Paint();
    public final Paint g = new Paint();
    public final RectF h = new RectF();

    public IslandSheetBackgroundDrawable(Context context) {
        this.a = context.getColor(R.color.zy_rglow_16);
        this.b = context.getColor(R.color.zy_accent_0);
        this.c = context.getColor(R.color.zy_ice);
        this.d = context.getColor(R.color.zy_ice_0);
        this.e = context.getResources().getDisplayMetrics().density;
    }

    @Override // android.graphics.drawable.Drawable
    public final void draw(Canvas canvas) {
        Rect bounds = getBounds();
        canvas.drawRect(this.h, this.f);
        canvas.drawRect((bounds.width() * 0.25f) + bounds.left, bounds.top, (bounds.width() * 0.75f) + bounds.left, bounds.top + this.e, this.g);
    }

    @Override // android.graphics.drawable.Drawable
    public final int getOpacity() {
        return -3;
    }

    @Override // android.graphics.drawable.Drawable
    public final void onBoundsChange(Rect rect) {
        float fWidth = rect.width();
        float fHeight = rect.height();
        if (fWidth <= 0.0f || fHeight <= 0.0f) {
            return;
        }
        float f = (fWidth / 2.0f) + rect.left;
        float f2 = rect.top;
        float f3 = fWidth * 0.6f;
        float f4 = fHeight * 0.18f;
        Shader.TileMode tileMode = Shader.TileMode.CLAMP;
        RadialGradient radialGradient = new RadialGradient(f, f2, f3, new int[]{this.a, this.b}, new float[]{0.0f, 0.7f}, tileMode);
        Matrix matrix = new Matrix();
        matrix.setScale(1.0f, f4 / f3, f, f2);
        radialGradient.setLocalMatrix(matrix);
        this.f.setShader(radialGradient);
        float f5 = f3 * 0.7f;
        this.h.set((f - f5) - 1.0f, f2, f + f5 + 1.0f, (f4 * 0.7f) + f2 + 1.0f);
        int i = rect.left;
        float f6 = (0.25f * fWidth) + i;
        float f7 = (fWidth * 0.75f) + i;
        int i2 = this.d;
        this.g.setShader(new LinearGradient(f6, 0.0f, f7, 0.0f, new int[]{i2, this.c, i2}, new float[]{0.0f, 0.5f, 1.0f}, tileMode));
    }

    @Override // android.graphics.drawable.Drawable
    public final void setAlpha(int i) {
    }

    @Override // android.graphics.drawable.Drawable
    public final void setColorFilter(ColorFilter colorFilter) {
    }
}
