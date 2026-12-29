package com.example.ui.zayon;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import com.example.guarly.cloud.resources.R;

import com.example.ui.zayon.rg;
import com.example.ui.zayon.td1;
import com.example.ui.zayon.CustomViewStyleables;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/com/zayon/optimize/ui/LogoMarkView.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/com/zayon/optimize/ui/LogoMarkView.smali
 *
 * Cache the Guarly silhouette and its glow only when the view changes size.
 * The surrounding orb retains the original palette and animation.
 */
public class LogoMarkView extends View {
    private final Path mark = GuarlyMark.whole();
    public final float h;
    public final float i;
    public final int j;
    public final int k;
    public final Paint l;
    public Bitmap m;
    public Bitmap n;
    public final int[] o;
    public float p;

    public LogoMarkView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.l = new Paint(2);
        this.o = new int[2];
        float f = getResources().getDisplayMetrics().density;
        TypedArray typedArrayObtainStyledAttributes = context.obtainStyledAttributes(attributeSet, CustomViewStyleables.c);
        this.h = typedArrayObtainStyledAttributes.getDimension(1, f * 6.0f);
        this.i = typedArrayObtainStyledAttributes.getFloat(0, 0.6f);
        typedArrayObtainStyledAttributes.recycle();
        this.j = context.getColor(com.example.guarly.cloud.resources.R.color.zy_ice);
        this.k = context.getColor(com.example.guarly.cloud.resources.R.color.zy_accent);
    }


    @Override // android.view.View
    public final void onDraw(Canvas canvas) {
        if (this.m == null) {
            return;
        }
        Bitmap bitmap = this.n;
        if (bitmap != null) {
            float f = this.p;
            int[] iArr = this.o;
            canvas.drawBitmap(bitmap, (-f) + iArr[0], (-f) + iArr[1], this.l);
        }
        Bitmap bitmap2 = this.m;
        float f2 = this.p;
        canvas.drawBitmap(bitmap2, -f2, -f2, (Paint) null);
    }

    @Override // android.view.View
    public final void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        if (i <= 0 || i2 <= 0) {
            return;
        }
        float f = this.h / 2.0f;
        float fCeil = ((float) Math.ceil(3.0f * f)) + 2.0f;
        this.p = fCeil;
        float f2 = i;
        float f3 = i2;
        this.m = Bitmap.createBitmap((int) ((fCeil * 2.0f) + f2), (int) ((fCeil * 2.0f) + f3), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(this.m);
        float f4 = this.p;
        canvas.translate(f4, f4);
        float side = Math.min(f2, f3);
        canvas.translate((f2 - side) / 2f, (f3 - side) / 2f);
        canvas.scale(side / 100f, side / 100f);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new android.graphics.LinearGradient(0, 10, 0, 90, j, k, android.graphics.Shader.TileMode.CLAMP));
        canvas.drawPath(mark, paint);
        this.n = null;
        float f5 = this.i;
        if (f5 <= 0.0f || f <= 0.0f) {
            return;
        }
        Paint paint2 = new Paint();
        paint2.setMaskFilter(td1.c(f));
        this.n = this.m.extractAlpha(paint2, this.o);
        int color = getContext().getColor(com.example.guarly.cloud.resources.R.color.zy_orb_glow);
        this.l.setColor(rg.h(color, Math.round(f5 * Color.alpha(color))));
    }

    public LogoMarkView(Context context) {
        this(context, null);
    }
}
