package com.example.ui.zayon;

import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;

public abstract class ResolutionInputs extends ResolutionPalette {
    public final EditText widthEditText, heightEditText, dpiEditText;

    ResolutionInputs(OverlayTheme theme, gt0 baseInfo, int[] currentMetrics,
            boolean autoDpi, OverlayResolutionBridge bridge) {
        super(theme, baseInfo, currentMetrics, autoDpi, bridge);
        this.targetWidth = baseInfo.a;
        this.targetHeight = baseInfo.b;
        this.manualDpi = baseInfo.c;
        this.autoDpiEnabled = autoDpi;
        if (currentMetrics != null) {
            this.targetWidth = currentMetrics[0];
            this.targetHeight = currentMetrics[1];
            this.manualDpi = currentMetrics[2];
        }
        float switchInit = autoDpi ? 1.0f : 0.0f;
        this.dpiSwitchColorTween.e = switchInit;
        this.dpiSwitchColorTween.d = switchInit;
        this.dpiSwitchThumbTween.e = switchInit;
        this.dpiSwitchThumbTween.d = switchInit;

        this.widthEditText = createNumericEditText(5);
        this.heightEditText = createNumericEditText(5);
        this.dpiEditText = createNumericEditText(4);
        addView(this.widthEditText);
        addView(this.heightEditText);
        addView(this.dpiEditText);
        syncEditTextsFromState();

        float initRatioW = computeRatioPreviewWidth();
        this.ratioWidthTween.e = initRatioW;
        this.ratioWidthTween.d = initRatioW;
        float initRatioH = computeRatioPreviewHeight();
        this.ratioHeightTween.e = initRatioH;
        this.ratioHeightTween.d = initRatioH;

        updateValidationStatus();
        int severity = this.validationStatus.h;
        int initStatusColor;
        if (severity == 0) {
            initStatusColor = this.colorGreen;
        } else if (severity == 1) {
            initStatusColor = this.colorYellow;
        } else {
            initStatusColor = this.colorRed;
        }
        this.statusColorTarget = initStatusColor;
        this.statusColorFrom = initStatusColor;
        float saveDisableInit = severity == 2 ? 1.0f : 0.0f;
        this.saveDisabledTween.d = saveDisableInit;
        this.saveDisabledTween.e = saveDisableInit;

        float dpiAlphaInit = autoDpi ? 0.55f : 1.0f;
        this.dpiBoxAlphaTween.e = dpiAlphaInit;
        this.dpiBoxAlphaTween.d = dpiAlphaInit;
        this.dpiEditText.setAlpha(dpiAlphaInit);
        this.dpiEditText.setEnabled(!autoDpi);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        float scale = Math.max(width, height) / 1280.0f;
        if (scale <= 0.0f || Math.abs(scale - this.uiScale) <= 1.0E-4f) {
            return;
        }
        this.uiScale = scale;
        rebuildPaints();
        this.sideDimGradientWidth = -1;
        this.presetScrollX = Math.min(this.presetScrollX, Math.max(0.0f, 502.0f * this.uiScale));
        requestLayout();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return this.screenMode != 0 || this.isClosing;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() != 4 || event.getAction() != 1 || findFocus() == null || this.screenMode != 0) {
            return super.dispatchKeyEvent(event);
        }
        dismissKeyboardAndClearFocus();
        return true;
    }

    public final void updateValidationStatus() { ResolutionValidation.updateValidationStatus(panel()); }
    public final void onResolutionInputChanged() { ResolutionValidation.onResolutionInputChanged(panel()); }
    public final int getEffectiveDpi() { return ResolutionValidation.getEffectiveDpi(panel()); }
    public final float computeRatioPreviewHeight() {
        return ResolutionValidation.computeRatioPreviewHeight(panel());
    }
    public final float computeRatioPreviewWidth() { return ResolutionValidation.computeRatioPreviewWidth(panel()); }
    void selectOriginalResolution() { ResolutionValidation.selectOriginalResolution(panel()); }
    public final void dismissKeyboardAndClearFocus() { ResolutionEditors.dismissKeyboardAndClearFocus(panel()); }
    public final void styleEditText(EditText editText) { ResolutionEditors.styleEditText(panel(), editText); }
    public final void syncEditTextsFromState() { ResolutionEditors.syncEditTextsFromState(panel()); }
    public final EditText createNumericEditText(int maxLength) {
        return ResolutionEditors.createNumericEditText(panel(), maxLength);
    }
    public final float[] computeEditTextBounds(View child, int height) {
        return ResolutionEditors.computeEditTextBounds(panel(), child, height);
    }
    public final void setScreenMode(int mode) { ResolutionModes.setScreenMode(panel(), mode); }
    public final void setAutoDpi(boolean autoDpi) { ResolutionModes.setAutoDpi(panel(), autoDpi); }
    public final void startPresetSelectionTween(int presetIndex) {
        ResolutionModes.startPresetSelectionTween(panel(), presetIndex);
    }
    public final int hitTestDialog(float rawX, float rawY) {
        return ResolutionModes.hitTestDialog(panel(), rawX, rawY);
    }
    public final int hitTestMainPanel(float rawX, float rawY) {
        return ResolutionModes.hitTestMainPanel(panel(), rawX, rawY);
    }
}
