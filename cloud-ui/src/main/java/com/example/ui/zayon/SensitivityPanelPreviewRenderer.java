package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import java.util.Locale;

/** Draws the existing game preview and zone tabs. */
final class SensitivityPanelPreviewRenderer {
    private SensitivityPanelPreviewRenderer() {}

    static void preview(TouchSensitivityPanelView view, Canvas canvas, Path path, OverlayTheme ck0Var, Paint paintFill, Paint paintStroke, int iAccent2, int iTextDark, int iWhite, long jUptimeMillis) {
        float fCenterAlpha = td1.e(view.E.b);
        int iSave3 = fCenterAlpha < 1.0f
                ? canvas.saveLayerAlpha(view.m(400.0f), view.n(10.0f), view.m(760.0f), view.n(230.0f), Math.round(fCenterAlpha * 255.0f))
                : canvas.save();
        float fPreviewScale = ck0Var.c;
        int iZoneFill = ck0Var.T;
        RectF rectFOuter = view.a1;
        if (OverlayTheme.g()) {
            canvas.save();
            canvas.translate(0.0f, fPreviewScale * 10.0f);
            float fShadowRadius = fPreviewScale * 18.0f;
            canvas.drawRoundRect(rectFOuter, fShadowRadius, fShadowRadius, view.l0);
            canvas.restore();
        }
        paintFill.setColor(ck0Var.V);
        float fBorderRadius = 19.0f * fPreviewScale;
        canvas.drawRoundRect(view.b1, fBorderRadius, fBorderRadius, paintFill);
        float fOuterRadius = fPreviewScale * 18.0f;
        canvas.drawRoundRect(rectFOuter, fOuterRadius, fOuterRadius, view.p0);

        canvas.save();
        canvas.clipPath(view.Z0);
        paintFill.setColor(ck0Var.a0);
        RectF rectFInner = view.c1;
        canvas.drawRect(rectFInner, paintFill);
        if (view.j0 != null) {
            float fMax = Math.max(rectFInner.width() / view.j0.getWidth(), rectFInner.height() / view.j0.getHeight());
            float fHalfW = (view.j0.getWidth() * fMax) / 2.0f;
            float fHalfH = (view.j0.getHeight() * fMax) / 2.0f;
            RectF rectFBitmap = view.d1;
            rectFBitmap.set(rectFInner.centerX() - fHalfW, rectFInner.centerY() - fHalfH, rectFInner.centerX() + fHalfW, rectFInner.centerY() + fHalfH);
            canvas.drawBitmap(view.j0, (android.graphics.Rect) null, rectFBitmap, view.f1);
        }

        float fZoneLeft = ((rectFInner.width() * view.B.b) / 100.0f) + rectFInner.left;
        float fZoneWidth = (rectFInner.width() * view.C.b) / 100.0f;
        float fFocus = td1.e(view.D.b);
        float fBoxAlpha = 1.0f - fFocus;
        paintFill.setColor(OverlayTheme.a(iZoneFill, (Color.alpha(iZoneFill) / 255.0f) * fBoxAlpha));
        canvas.drawRect(fZoneLeft, rectFInner.top, fZoneLeft + fZoneWidth, rectFInner.bottom, paintFill);
        paintStroke.setColor(OverlayTheme.a(iAccent2, fBoxAlpha));
        paintStroke.setStrokeWidth(fPreviewScale * 1.5f);
        float fHalfStroke = fPreviewScale * 0.75f;
        canvas.drawRect(fZoneLeft + fHalfStroke, rectFInner.top + fHalfStroke, (fZoneLeft + fZoneWidth) - fHalfStroke, rectFInner.bottom - fHalfStroke, paintStroke);

        float fFireX = (rectFInner.width() * view.p[0]) + rectFInner.left;
        float fFireY = (rectFInner.height() * view.p[1]) + rectFInner.top;
        float fFireRadius = Math.max(fPreviewScale * 5.0f, rectFInner.height() * view.p[2]);
        if (fFocus > 0.0f) {
            paintFill.setColor(OverlayTheme.a(iZoneFill, (Color.alpha(iZoneFill) / 255.0f) * fFocus));
            canvas.drawCircle(fFireX, fFireY, fFireRadius, paintFill);
            paintStroke.setColor(OverlayTheme.a(iAccent2, fFocus));
            canvas.drawCircle(fFireX, fFireY, fFireRadius - fHalfStroke, paintStroke);
        }

        String[] strZones = view.O0;
        if (view.S0 == null || view.U0 != view.n.c) {
            view.U0 = view.n.c;
            Locale locale = Locale.US;
            view.S0 = String.format(locale, view.N0, strZones[view.n.c].toUpperCase(locale));
        }
        String strBadge = view.n.a ? view.S0 : view.A0;
        float fBadgeW = (fPreviewScale * 14.0f) + view.S.measureText(strBadge);
        float fBadgeH = 16.5f * fPreviewScale;
        paintFill.setColor(iAccent2);
        float fBadgeMargin = fPreviewScale * 8.0f;
        float fBadgeX = fZoneLeft + fBadgeMargin;
        float fBadgeY = rectFInner.top + fBadgeMargin;
        canvas.drawRect(fBadgeX, fBadgeY, fBadgeX + fBadgeW, fBadgeY + fBadgeH, paintFill);
        OverlayTheme.d(canvas, view.S, strBadge, (15.0f * fPreviewScale) + fZoneLeft, OverlayTheme.c(view.S, true, (fPreviewScale * 10.0f) + rectFInner.top));

        float fZoneHalfW = fZoneWidth / 2.0f;
        float fDotX = ((fFireX - (fZoneLeft + fZoneHalfW)) * fFocus) + fZoneLeft + fZoneHalfW;
        float fDotY = ((fFireY - rectFInner.centerY()) * fFocus) + rectFInner.centerY();
        float fPulseT = OverlayPanelView.d0.getInterpolation(((jUptimeMillis - view.q) % 1600L) / 1600.0f);
        float fPulseScale = (1.7f * fPulseT) + 0.5f;
        paintStroke.setColor(OverlayTheme.a(iWhite, 1.0f - fPulseT));
        paintStroke.setStrokeWidth(fPreviewScale * 2.0f * fPulseScale);
        canvas.drawCircle(fDotX, fDotY, 9.0f * fPreviewScale * fPulseScale, paintStroke);
        if (OverlayTheme.g()) {
            canvas.drawCircle(fDotX, fDotY, fPreviewScale * 4.0f, view.m0);
        }
        paintFill.setColor(iWhite);
        canvas.drawCircle(fDotX, fDotY, fPreviewScale * 4.0f, paintFill);

        float fCamX = (fPreviewScale * 13.0f) + rectFInner.left;
        float fCamY = rectFInner.centerY();
        paintFill.setColor(ck0Var.b0);
        canvas.drawCircle(fCamX, fCamY, 5.5f * fPreviewScale, paintFill);
        paintFill.setColor(Color.BLACK);
        canvas.drawCircle(fCamX, fCamY, fPreviewScale * 4.0f, paintFill);
        canvas.restore();

        FloatValueTween[] xkZones = view.G;
        float fTabW = (256.0f - ((xkZones.length - 1) * 6.0f)) / xkZones.length;
        for (int iTab = 0; iTab < xkZones.length; iTab++) {
            float fTabX = ((fTabW + 6.0f) * iTab) + 452.0f;
            float fTabAnim = td1.e(xkZones[iTab].b);
            path.reset();
            path.moveTo(view.m(fTabX + 10.0f), view.n(182.0f));
            path.lineTo(view.m(fTabX + fTabW), view.n(182.0f));
            path.lineTo(view.m((fTabX + fTabW) - 10.0f), view.n(214.0f));
            path.lineTo(view.m(fTabX), view.n(214.0f));
            path.close();
            paintFill.setColor(hd.n(fTabAnim, ck0Var.S, iAccent2));
            canvas.drawPath(path, paintFill);
            view.T.setColor(view.n.c == iTab ? iTextDark : ck0Var.w);
            String strZone = strZones[iTab];
            float fTabTextW = view.T.measureText(strZone);
            OverlayTheme.d(canvas, view.T, strZone, view.m((fTabW / 2.0f) + fTabX) - (fTabTextW / 2.0f), OverlayTheme.c(view.T, false, pj.d(view.T, false, 2.0f, view.n(198.0f))));
        }
        canvas.restoreToCount(iSave3);
    }

}
