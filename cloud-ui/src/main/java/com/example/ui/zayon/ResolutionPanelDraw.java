package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.widget.OverScroller;

final class ResolutionPanelDraw {
    static void onDraw(OverlayResolutionView panel, Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        OverScroller scroller = panel.presetScroller;
        if (scroller.computeScrollOffset()) {
            panel.presetScrollX = scroller.getCurrX();
        }
        if (panel.sideDimGradientWidth != panel.getWidth()) {
            panel.sideDimGradientWidth = panel.getWidth();
            panel.sideDimGradient = new LinearGradient(0.0f, 0.0f, panel.getWidth() * 0.4f,
                    0.0f, panel.colorDim25, panel.colorDim70, Shader.TileMode.CLAMP);
        }

        InterpolatedFloat bgDimTween = panel.sideDimTween;
        float bgDim = bgDimTween.a(now);
        Paint fillPaint = panel.fillPaint;
        if (bgDim > 0.0f) {
            fillPaint.setShader(panel.sideDimGradient);
            fillPaint.setAlpha(Math.round(bgDim * 255.0f));
            canvas.drawRect(0.0f, 0.0f, panel.getWidth(), panel.getHeight(), fillPaint);
            fillPaint.setAlpha(255);
            fillPaint.setShader(null);
        }

        InterpolatedFloat panelAlphaTween = panel.panelAlphaTween;
        float panelAlpha = panelAlphaTween.a(now);
        InterpolatedFloat panelSlideTween = panel.panelSlideTween;
        float panelSlide = panelSlideTween.a(now) * panel.uiScale;
        long now2 = SystemClock.uptimeMillis();
        InterpolatedFloat dpiAlphaTween = panel.dpiBoxAlphaTween;
        float dpiBoxAlpha = dpiAlphaTween.a(now2);
        OverlayResolutionView.applyEditTextAlphaAndOffset(panel.widthEditText,
                panelAlpha, panelSlide);
        OverlayResolutionView.applyEditTextAlphaAndOffset(panel.heightEditText,
                panelAlpha, panelSlide);
        OverlayResolutionView.applyEditTextAlphaAndOffset(panel.dpiEditText,
                dpiBoxAlpha * panelAlpha, panelSlide);

        if (panelAlpha <= 0.0f) {
            if (bgDimTween.b() || panelAlphaTween.b() || !scroller.isFinished()) {
                panel.postInvalidateOnAnimation();
            }
            return;
        }

        int layerSave = canvas.saveLayerAlpha(0.0f, 0.0f, panel.getWidth(),
                panel.getHeight(), Math.round(panelAlpha * 255.0f));
        canvas.translate(panelSlide, 0.0f);

        float panelLeft = panel.toPanelX(0.0f);
        float panelTop = panel.toPanelY(0.0f);
        float scale = panel.uiScale;
        Path path = panel.shapePath;
        OverlayResolutionView.buildChamferedRectPath(path, panelLeft,
                panelTop, scale * 836.0f, scale * 528.0f, scale * 24.0f);
        Shader.TileMode tileMode = Shader.TileMode.CLAMP;
        fillPaint.setShader(new LinearGradient(0.0f, panel.toPanelY(0.0f), 0.0f,
                panel.toPanelY(528.0f), panel.colorPanelTop,
                panel.colorPanelBottom, tileMode));
        canvas.drawPath(path, fillPaint);
        fillPaint.setShader(null);

        float inset = panel.uiScale * 0.75f;
        float doubleInset = inset * 2.0f;
        OverlayResolutionView.buildChamferedRectPath(path,
                panel.toPanelX(0.0f) + inset, panel.toPanelY(0.0f)
                + inset, (836.0f * scale) - doubleInset,
                        (528.0f * scale) - doubleInset,
                        (scale * 24.0f) - (inset * 0.6f));
        Paint strokePaint = panel.strokePaint;
        int accent = panel.colorAccent;
        strokePaint.setColor(accent);
        strokePaint.setStrokeWidth(panel.uiScale * 1.5f);
        canvas.drawPath(path, strokePaint);

        float lineStart = panel.toPanelX(300.0f);
        float lineEnd = panel.toPanelX(536.0f);
        int ice = panel.colorIce;
        int iceClear = ice & 16777215;
        fillPaint.setShader(new LinearGradient(lineStart, 0.0f, lineEnd,
                0.0f, new int[]{iceClear, ice, iceClear}, null, tileMode));
        canvas.drawRect(panel.toPanelX(300.0f), panel.toPanelY(0.0f),
                panel.toPanelX(536.0f), panel.toPanelY(1.0f), fillPaint);
        fillPaint.setShader(null);

        panel.drawHexIconBadge(canvas, 34.0f, 26.425f, 54.0f, 47.0f,
                accent, panel.colorResHexInner, "aspect_ratio", 24.0f);
        OverlayTheme.d(canvas, panel.titlePaint, panel.titleText,
                panel.toPanelX(102.0f), pj.c(panel.titlePaint,
                0.992f, panel.toPanelY(26.0f)));
        Paint iconPaint = panel.iconPaint;
        iconPaint.setColor(panel.colorWarnText);
        OverlayTheme.i(canvas, "warning", panel.toPanelX(110.0f),
                panel.toPanelY(65.725f), panel.uiScale * 16.0f, iconPaint);
        OverlayResolutionView.drawTextCenteredVertically(canvas, panel.warningTextPaint,
                false, panel.warningText, panel.toPanelX(124.0f), panel.toPanelY(65.725f));
        panel.drawHexIconBadge(canvas, 756.0f, 29.925f, 46.0f, 40.0f,
                panel.colorCoral, panel.colorCoralInk, "close", 20.0f);

        boolean animating = ResolutionPresetStrip.draw(panel,
                canvas, now, fillPaint, strokePaint, iconPaint, accent);
        animating = ResolutionDimensions.draw(panel, canvas, now,
                fillPaint, strokePaint, iconPaint, accent, animating);
        boolean anyAnimating = ResolutionFooter.draw(panel,
                canvas, now, fillPaint, strokePaint, iconPaint, accent,
                animating, dpiBoxAlpha, dpiAlphaTween);
        canvas.restoreToCount(layerSave);
        if (anyAnimating || bgDimTween.b() || panelAlphaTween.b()
                || panelSlideTween.b() || !scroller.isFinished()) {
            panel.postInvalidateOnAnimation();
        }
    }
}
