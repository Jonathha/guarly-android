package com.example.ui.zayon.perm;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.widget.LinearLayout;
import com.example.guarly.cloud.resources.R;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/com/zayon/optimize/ui/perm/PermSheetPanel.java
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/com/zayon/optimize/ui/perm/PermSheetPanel.smali
 */
public class PermSheetPanel extends LinearLayout {
    public final float h;
    public final Paint i;
    public final Paint j;
    public final Paint k;
    public final Paint l;
    public final Path m;
    public final Path n;
    public final Path o;
    public final int p;
    public final int q;
    public final int r;
    public final int s;

    public PermSheetPanel(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        Paint paint = new Paint(1);
        this.i = paint;
        this.j = new Paint();
        this.k = new Paint();
        Paint paint2 = new Paint(1);
        this.l = paint2;
        this.m = new Path();
        this.n = new Path();
        this.o = new Path();
        float f = getResources().getDisplayMetrics().density;
        this.h = f;
        setWillNotDraw(false);
        paint.setColor(context.getColor(R.color.zy_panel_bg));
        paint2.setStyle(Paint.Style.STROKE);
        paint2.setStrokeWidth(f);
        paint2.setColor(context.getColor(R.color.zy_accent_18));
        this.p = context.getColor(R.color.zy_rglow_16);
        this.q = context.getColor(R.color.zy_accent_0);
        this.r = context.getColor(R.color.zy_ice);
        this.s = context.getColor(R.color.zy_ice_0);
    }

    @Override // android.view.ViewGroup, android.view.View
    public final void dispatchDraw(Canvas canvas) {
        float width = getWidth() - (this.h * 2.0f);
        if (width <= 0 || getHeight() <= this.h) { super.dispatchDraw(canvas); return; }
        canvas.save();
        canvas.clipPath(this.n);
        canvas.drawRect(0.0f, 0.0f, getWidth(), getHeight(), this.j);
        float f = this.h;
        canvas.drawRect((0.25f * width) + f, f, (width * 0.75f) + f, f * 2.0f, this.k);
        super.dispatchDraw(canvas);
        canvas.restore();
        canvas.drawPath(this.o, this.l);
    }

    @Override // android.widget.LinearLayout, android.view.View
    public final void onDraw(Canvas canvas) {
        canvas.drawPath(this.m, this.i);
    }

    @Override // android.view.View
    public final void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        float f = this.h;
        if (i <= 2.0f * f || i2 <= f) { this.m.reset(); this.n.reset(); this.o.reset(); return; }
        float f2 = Math.min(36.0f * f, Math.min(i / 2.0f, i2));
        Path path = this.m;
        path.reset();
        float f3 = i;
        float f4 = i2;
        Path.Direction direction = Path.Direction.CW;
        path.addRoundRect(new RectF(0.0f, 0.0f, f3, f4), new float[]{f2, f2, f2, f2, 0.0f, 0.0f, 0.0f, 0.0f}, direction);
        float f5 = f2 - f;
        Path path2 = this.n;
        path2.reset();
        path2.addRoundRect(new RectF(f, f, f3 - f, f4), new float[]{f5, f5, f5, f5, 0.0f, 0.0f, 0.0f, 0.0f}, direction);
        float f6 = f / 2.0f;
        Path path3 = this.o;
        path3.reset();
        path3.moveTo(f6, f4);
        path3.lineTo(f6, f2);
        float f7 = (f2 - f6) * 2.0f;
        float f8 = f6 + f7;
        path3.arcTo(new RectF(f6, f6, f8, f8), 180.0f, 90.0f);
        path3.lineTo(f3 - f2, f6);
        float f9 = f3 - f6;
        path3.arcTo(new RectF(f9 - f7, f6, f9, f8), 270.0f, 90.0f);
        path3.lineTo(f9, f4);
        float f10 = this.h;
        float f11 = f3 - (f10 * 2.0f);
        float f12 = (f11 / 2.0f) + f10;
        float f13 = f11 * 0.6f;
        Shader.TileMode tileMode = Shader.TileMode.CLAMP;
        RadialGradient radialGradient = new RadialGradient(f12, f10, f13, new int[]{this.p, this.q}, new float[]{0.0f, 0.7f}, tileMode);
        Matrix matrix = new Matrix();
        matrix.setScale(1.0f, ((f4 - f10) * 0.26f) / f13, f12, f10);
        radialGradient.setLocalMatrix(matrix);
        this.j.setShader(radialGradient);
        float f14 = (0.25f * f11) + f;
        float f15 = (f11 * 0.75f) + f;
        int i5 = this.s;
        this.k.setShader(new LinearGradient(f14, 0.0f, f15, 0.0f, new int[]{i5, this.r, i5}, new float[]{0.0f, 0.5f, 1.0f}, tileMode));
    }
}
