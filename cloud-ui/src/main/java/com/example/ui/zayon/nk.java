package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;

/** Original panel view entry point; rendering and gestures are delegated to same-package helpers. */
public final class nk extends NkViewSelection {
    public static final /* synthetic */ int a1 = 0;

    public nk(OverlayTheme ck0Var, ok okVar, nk0 nk0Var) {
        super(ck0Var, okVar, nk0Var);
    }

    public static float[] j(int i) {
        return NkTouchGesture.j(i);
    }

    public static boolean o(float f, float f2, float f3, float f4,
            float f5, float f6) {
        return NkTouchGesture.o(f, f2, f3, f4, f5, f6);
    }

    public static boolean p(int i) {
        return NkTouchGesture.p(i);
    }

    @Override // android.view.View
    public final void onDetachedFromWindow() {
        animate().withEndAction(null);
        animate().cancel();
        removeCallbacks(this.Z0);
        super.onDetachedFromWindow();
        ok okVar = this.i;
        if (okVar.m) {
            this.H0 = false;
            okVar.m = false;
            this.j.a(false);
        }
    }


    @Override
    public final void onDraw(Canvas canvas) {
        boolean animating = NkDrawChrome.draw(this, canvas);
        NkDrawPreview.draw(this, canvas);
        if (H0) {
            NkDrawColorPicker.draw(this, canvas);
            NkDrawFinish.drawReadout(this, canvas);
        }
        NkDrawFinish.drawColorStrip(this, canvas);
        drawBorder(canvas);
        if (animating) {
            postInvalidateOnAnimation();
        }
    }

    @Override
    public final boolean onTouchEvent(MotionEvent motionEvent) {
        if (Y0) {
            return true;
        }
        int actionMasked = motionEvent.getActionMasked();
        if (actionMasked == 0) {
            return NkTouchGesture.down(this, motionEvent);
        }
        if (actionMasked == 1) {
            return NkTouchRelease.release(this, motionEvent);
        }
        if (actionMasked == 2) {
            return NkTouchGesture.move(this, motionEvent);
        }
        if (actionMasked == 3) {
            m();
        }
        return true;
    }

    /** Completes the frame inside the clip opened by NkDrawChrome.
     * The two accent paths and the top fill are drawn after the outline. */
    private void drawBorder(Canvas canvas) {
        Paint stroke = this.n;
        Paint fill = this.m;
        Path path = this.w;
        float scale = this.h;
        stroke.setStrokeWidth(scale * 1.5f);
        stroke.setColor(this.h0);
        this.r(path,
                22.0f, 0.75f,
                538.0f, 0.75f,
                559.25f, 22.0f,
                559.25f, 498.0f,
                538.0f, 519.25f,
                22.0f, 519.25f,
                0.75f, 498.0f,
                0.75f, 22.0f);
        path.close();
        canvas.drawPath(path, stroke);
        stroke.setStrokeWidth(scale * 3.0f);
        stroke.setColor(this.b0);
        this.r(path,
                1.5f, 72.0f,
                1.5f, 22.6f,
                22.6f, 1.5f,
                132.0f, 1.5f);
        canvas.drawPath(path, stroke);
        this.r(path,
                558.5f, 448.0f,
                558.5f, 497.4f,
                537.4f, 518.5f,
                428.0f, 518.5f);
        canvas.drawPath(path, stroke);
        fill.setColor(this.b0);
        this.r(path,
                430.0f, 0.0f,
                520.0f, 0.0f,
                512.0f, 6.0f,
                438.0f, 6.0f);
        path.close();
        canvas.drawPath(path, fill);
        canvas.restore();
    }
}
