package com.example.ui.zayon;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import com.example.ui.zayon.gamespace.CloudGameSpaceScreen;
import com.example.ui.zayon.gamespace.GsBackdropView;
import java.util.concurrent.Callable;

/*
 * Reconstructed from APP-Guarly defpackage/m10.java.
 * Case 0: CloudGameSpaceScreen blurred GsBackdropView bitmap generation.
 */
public final /* synthetic */ class m10 implements Callable {
    public final /* synthetic */ int a;
    public final /* synthetic */ Bitmap b;
    public final /* synthetic */ int c;
    public final /* synthetic */ int d;
    public final /* synthetic */ Object e;

    public /* synthetic */ m10(Object obj, Bitmap bitmap, int i, int i2, int i3) {
        this.a = i3;
        this.e = obj;
        this.b = bitmap;
        this.c = i;
        this.d = i2;
    }

    @Override // java.util.concurrent.Callable
    public final Object call() {
        int i = this.a;
        int i2 = this.d;
        int i3 = this.c;
        Bitmap bitmap = this.b;
        Object obj = this.e;
        switch (i) {
            case 0: {
                float f = ((CloudGameSpaceScreen) obj).G;
                int unused = GsBackdropView.s;
                if (bitmap == null || i3 <= 0 || i2 <= 0) {
                    return null;
                }
                int iMax = Math.max(1, Math.round(((i3 / f) + 80.0f) * 0.25f));
                int iMax2 = Math.max(1, Math.round(((i2 / f) + 80.0f) * 0.25f));
                Bitmap bitmapCreateBitmap = Bitmap.createBitmap(iMax, iMax2, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bitmapCreateBitmap);
                float f2 = iMax;
                float f3 = iMax2;
                float fMax = Math.max(f2 / bitmap.getWidth(), f3 / bitmap.getHeight());
                float width = bitmap.getWidth() * fMax;
                float height = bitmap.getHeight() * fMax;
                canvas.drawBitmap(bitmap, (Rect) null, new RectF((f2 - width) / 2.0f, (f3 - height) / 2.0f, (f2 + width) / 2.0f, (f3 + height) / 2.0f), new Paint(2));
                kg1.b(bitmapCreateBitmap, 10.0f);
                return bitmapCreateBitmap;
            }
            default:
                return null;
        }
    }
}
