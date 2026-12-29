package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.OverScroller;

public abstract class ResolutionMotion extends FrameLayout {
    public final Paint fadeMaskPaint, fillPaint, strokePaint, iconPaint;
    public final Path shapePath;
    public final RectF tempRect;
    public final InterpolatedFloat presetSelectionTween, swapRotationTween, ratioWidthTween;
    public final InterpolatedFloat ratioHeightTween, statusColorTween, dpiBoxAlphaTween;
    public final InterpolatedFloat dpiSwitchColorTween, dpiSwitchThumbTween, saveDisabledTween;
    public final InterpolatedFloat panelAlphaTween, panelSlideTween, sideDimTween, riskAckTween;
    public final InterpolatedFloat trialButtonTween, countdownArcTween, countdownWarnTween;
    public int previousPresetIndex, statusColorFrom, statusColorTarget, sideDimGradientWidth;
    public int mainTouchTarget, dialogTouchTarget, targetWidth, targetHeight, manualDpi;
    public int selectedPresetIndex, screenMode, countdownSecondsLeft;
    public LinearGradient sideDimGradient;
    public final OverScroller presetScroller;
    public final int touchSlopPx;
    public VelocityTracker flingVelocityTracker;
    public float presetScrollX, touchDownX, presetScrollXAtTouchDown, uiScale;
    public float swapRotationAngle;
    public boolean isDraggingPresets, autoDpiEnabled, isClosing, isUpdatingEditTexts;
    public boolean riskAcknowledged;
    public final OverlayTheme theme;
    public EditText pendingFocusEditText;
    public final gt0 baseDisplayInfo;
    public final OverlayResolutionBridge bridge;
    long resolutionDraftRevision;
    public tt1 validationStatus;

    ResolutionMotion(OverlayTheme theme, gt0 baseInfo, int[] currentMetrics, boolean autoDpi, OverlayResolutionBridge bridge) {
        super(theme.a);
        Context context = theme.a;
        this.autoDpiEnabled = true;
        this.selectedPresetIndex = 0;
        this.screenMode = 0;
        this.countdownSecondsLeft = 8;
        this.fillPaint = new Paint(1);
        this.strokePaint = new Paint(1);
        this.iconPaint = new Paint(1);
        this.fadeMaskPaint = new Paint(1);
        this.shapePath = new Path();
        this.tempRect = new RectF();
        this.sideDimGradientWidth = -1;
        PathInterpolator pathInterpolator = AnimInterpolators.h;
        this.presetSelectionTween = new InterpolatedFloat(200, pathInterpolator, 1.0f);
        this.previousPresetIndex = -1;
        PathInterpolator pathInterpolator2 = AnimInterpolators.a;
        this.swapRotationTween = new InterpolatedFloat(350, pathInterpolator2, 0.0f);
        this.ratioWidthTween = new InterpolatedFloat(300, pathInterpolator2, 0.0f);
        this.ratioHeightTween = new InterpolatedFloat(300, pathInterpolator2, 0.0f);
        this.statusColorTween = new InterpolatedFloat(200, pathInterpolator, 1.0f);
        this.dpiBoxAlphaTween = new InterpolatedFloat(250, pathInterpolator, 0.55f);
        this.dpiSwitchColorTween = new InterpolatedFloat(250, pathInterpolator, 1.0f);
        this.dpiSwitchThumbTween = new InterpolatedFloat(300, AnimInterpolators.b, 1.0f);
        this.saveDisabledTween = new InterpolatedFloat(200, pathInterpolator, 0.0f);
        this.panelAlphaTween = new InterpolatedFloat(250, pathInterpolator, 1.0f);
        this.panelSlideTween = new InterpolatedFloat(300, pathInterpolator2, 0.0f);
        this.sideDimTween = new InterpolatedFloat(300, pathInterpolator, 1.0f);
        this.riskAckTween = new InterpolatedFloat(200, pathInterpolator, 0.0f);
        this.trialButtonTween = new InterpolatedFloat(200, pathInterpolator, 0.0f);
        this.countdownArcTween = new InterpolatedFloat(1000, new LinearInterpolator(), 0.0f);
        this.countdownWarnTween = new InterpolatedFloat(300, pathInterpolator, 0.0f);
        this.mainTouchTarget = 0;
        this.dialogTouchTarget = 0;
        this.theme = theme;
        float scale = theme.e;
        this.uiScale = scale <= 0.0f ? 1.0f : scale;
        this.baseDisplayInfo = baseInfo;
        this.bridge = bridge;
        setWillNotDraw(false);
        setClipChildren(false);
        strokePaint.setStyle(Paint.Style.STROKE);
        fadeMaskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        this.presetScroller = new OverScroller(context);
        this.touchSlopPx = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    final OverlayResolutionView panel() {
        return (OverlayResolutionView) this;
    }

    public static void buildChamferedRectPath(Path path, float left, float top, float width, float height, float chamfer) {
        ResolutionGeometry.buildChamferedRectPath(path, left, top, width, height, chamfer);
    }
    public final void buildFooterButtonPath(Path path, float left, float width, float skew, float inset) {
        ResolutionGeometry.buildFooterButtonPath(panel(), path, left, width, skew, inset);
    }
    public final void buildPreviewBarButtonPath(float left, float width, float skew, float inset) {
        ResolutionGeometry.buildPreviewBarButtonPath(panel(), left, width, skew, inset);
    }
    public final void buildConfirmButtonPath(float left, float width, float skew, float inset) {
        ResolutionGeometry.buildConfirmButtonPath(panel(), left, width, skew, inset);
    }
    public static boolean isPointInRect(float x, float y, float left, float top, float width, float height) {
        return ResolutionGeometry.isPointInRect(x, y, left, top, width, height);
    }
    public final float toPanelX(float x) { return ResolutionGeometry.toPanelX(panel(), x); }
    public final float toPanelY(float y) { return ResolutionGeometry.toPanelY(panel(), y); }
    public final float toConfirmCardX(float x) { return ResolutionGeometry.toConfirmCardX(panel(), x); }
    public final float toConfirmCardY(float y) { return ResolutionGeometry.toConfirmCardY(panel(), y); }
    public final float toPreviewBarX(float x) { return ResolutionGeometry.toPreviewBarX(panel(), x); }
    public final float toPreviewBarY(float y) { return ResolutionGeometry.toPreviewBarY(panel(), y); }
    public static void applyEditTextAlphaAndOffset(EditText editText, float alpha, float translationX) {
        ResolutionInputLayout.applyEditTextAlphaAndOffset(editText, alpha, translationX);
    }
    public static void setEditTextNumber(EditText editText, int value) { ResolutionInputLayout.setEditTextNumber(editText, value); }
    public static void drawTextCenteredVertically(Canvas canvas, Paint paint, boolean isNumericText, String text, float x, float centerY) {
        ResolutionText.drawTextCenteredVertically(canvas, paint, isNumericText, text, x, centerY);
    }
    public static String ellipsizeToWidth(Paint paint, String text, float maxWidth) { return ResolutionText.ellipsizeToWidth(paint, text, maxWidth); }
    public static float computeTextBaselineY(Paint paint, boolean isNumericText, float top, float lineHeight) {
        return ResolutionText.computeTextBaselineY(paint, isNumericText, top, lineHeight);
    }
    public final void rebuildPaints() { ResolutionText.rebuildPaints(panel()); }
}
