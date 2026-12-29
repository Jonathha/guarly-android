package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;

public final class OverlayResolutionView extends ResolutionInputs {
    private int previewWidth, previewHeight, previewDpi;

    /**
     * TextWatcher dos três EditText (fieldIndex 0 = largura, 1 = altura, 2 = DPI). Atualiza
     * targetWidth/targetHeight/manualDpi, volta o preset para 0 (personalizado), limita o DPI
     * digitado a 800 e chama onResolutionInputChanged. Ignora mudanças feitas por código
     * (isUpdatingEditTexts).
     */
    private final class DimensionTextWatcher implements TextWatcher {
        private final int fieldIndex;

        private DimensionTextWatcher(int fieldIndex) {
            this.fieldIndex = fieldIndex;
        }

        @Override
        public void afterTextChanged(Editable editable) {
            ResolutionInputLayout.afterChange(OverlayResolutionView.this, fieldIndex, editable);
        }

        @Override
        public void beforeTextChanged(CharSequence text, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence text, int start, int before, int count) {
        }
    }

    public OverlayResolutionView(OverlayTheme theme, final gt0 baseInfo, int[] currentMetrics, final boolean autoDpi, OverlayResolutionBridge bridge) {
        super(theme, baseInfo, currentMetrics, autoDpi, bridge);
        widthEditText.addTextChangedListener(new DimensionTextWatcher(0));
        heightEditText.addTextChangedListener(new DimensionTextWatcher(1));
        dpiEditText.addTextChangedListener(new DimensionTextWatcher(2));
        dpiEditText.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View view, boolean hasFocus) {
                if (hasFocus || OverlayResolutionView.this.autoDpiEnabled) {
                    return;
                }
                OverlayResolutionView.this.manualDpi = Math.min(800, Math.max(Math.min(380, baseInfo.c), OverlayResolutionView.this.manualDpi));
                OverlayResolutionView.this.syncEditTextsFromState();
                OverlayResolutionView.this.onResolutionInputChanged();
            }
        });
        setAlpha(0.0f);
        animate().alpha(1.0f).setDuration(120L).setInterpolator(AnimInterpolators.h).start();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        long now = SystemClock.uptimeMillis();
        int mode = this.screenMode;
        Paint fillPaint = this.fillPaint;
        Paint strokePaint = this.strokePaint;
        RectF rectF = this.tempRect;
        Path path = this.shapePath;
        Paint iconPaint = this.iconPaint;
        int accent = this.colorAccent;
        int onAccent = this.colorOnAccent;

        if (mode == 1) {
            ResolutionConfirmation.draw(this, canvas, fillPaint, strokePaint, rectF, path, iconPaint, accent, onAccent);
            ResolutionConsent.draw(this, canvas, now, fillPaint, strokePaint, rectF, path, iconPaint, accent, onAccent);
        } else if (mode == 2) {
            ResolutionCountdown.draw(this, canvas, now, fillPaint, strokePaint, rectF, path, iconPaint, accent, onAccent);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        ResolutionPanelDraw.onDraw(this, canvas);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return ResolutionGestures.onTouchEvent(this, event);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int measuredWidth = View.MeasureSpec.getSize(widthMeasureSpec);
        int measuredHeight = View.MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(measuredWidth, measuredHeight);
        ResolutionInputLayout.measureChildren(this, measuredHeight);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        ResolutionInputLayout.onLayout(this, changed, left, top, right, bottom);
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        ResolutionInputLayout.focus(this, hasWindowFocus);
    }

    int previewWidth() { return previewWidth; }
    int previewHeight() { return previewHeight; }
    int previewDpi() { return previewDpi; }

    void rememberPreviewTarget(int width, int height, int dpi) {
        this.previewWidth = width;
        this.previewHeight = height;
        this.previewDpi = dpi;
    }

    public final String formatTargetResolution() {
        if (this.screenMode == 2 || (this.screenMode == 1 && this.bridge.a.resolutionUi.isApplying(this))) {
            return this.previewWidth + " × " + this.previewHeight + " · " + this.previewDpi + " dpi";
        }
        return this.targetWidth + " × " + this.targetHeight + " · " + getEffectiveDpi() + " dpi";
    }
}
