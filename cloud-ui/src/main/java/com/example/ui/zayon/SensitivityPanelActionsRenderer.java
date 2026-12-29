package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.Locale;

/** Renders the sensitivity value summary and existing action buttons. */
final class SensitivityPanelActionsRenderer {
    private SensitivityPanelActionsRenderer() {}
    static void summary(TouchSensitivityPanelView view, Canvas canvas) {
        String[] strZones = view.O0;
        int iZoneIdx = view.n.c;
        float fCurY = view.n.e[iZoneIdx];
        float fCurX = view.n.d[iZoneIdx];
        if (view.R0 == null || view.T0 != iZoneIdx || view.V0 != fCurY || view.W0 != fCurX) {
            view.T0 = iZoneIdx;
            view.V0 = fCurY;
            view.W0 = fCurX;
            Locale locale = Locale.US;
            view.R0 = String.format(locale, view.M0, strZones[iZoneIdx].toUpperCase(locale), String.format(locale, "%.2f", Float.valueOf(fCurY)), String.format(locale, "%.2f", Float.valueOf(fCurX)));
        }
        OverlayTheme.d(canvas, view.U, view.R0, view.m(580.0f) - (view.U.measureText(view.R0) / 2.0f), OverlayTheme.c(view.U, true, view.n(226.0f)));
    }

    static void actions(TouchSensitivityPanelView view, Canvas canvas, Path path, OverlayTheme ck0Var, Paint paintFill, Paint paintIcon, int iAccent2, int iWarn, int iTextDark, int iWhite, float fScale3) {
        int iPressed = view.g1;
        float fCancelScale = iPressed == 5 ? 0.96f : 1.0f;
        float fSaveScale = iPressed == 6 ? 0.96f : 1.0f;

        canvas.save();
        canvas.scale(fCancelScale, fCancelScale, view.m(514.0f), view.n(273.75f));
        view.b(canvas, 459.0f, 251.75f, 110.0f, 44.0f, 12.0f, iAccent2);
        view.c(460.5f, 253.25f, 107.0f, 41.0f, 11.0f);
        paintFill.setColor(ck0Var.z);
        canvas.drawPath(path, paintFill);
        view.V.setColor(iWhite);
        float fCancelW = view.V.measureText(view.B0);
        OverlayTheme.d(canvas, view.V, view.B0, view.m(514.0f) - (fCancelW / 2.0f), OverlayTheme.c(view.V, false, pj.d(view.V, false, 2.0f, view.n(273.75f))));
        canvas.restore();

        canvas.save();
        canvas.scale(fSaveScale, fSaveScale, view.m(641.0f), view.n(273.75f));
        view.b(canvas, 581.0f, 251.75f, 120.0f, 44.0f, 12.0f, hd.n(td1.e(view.F.b), iAccent2, iWhite));
        String strSave = view.o ? view.D0 : view.C0;
        float fSaveTotalW = view.q0.measureText(strSave);
        if (!view.o) {
            fSaveTotalW += (fScale3 * 20.0f) + (fScale3 * 8.0f);
        }
        float fSaveX = view.m(641.0f) - (fSaveTotalW / 2.0f);
        if (!view.o) {
            paintIcon.setColor(iTextDark);
            OverlayTheme.i(canvas, "save", (fScale3 * 10.0f) + fSaveX, view.n(273.75f), fScale3 * 20.0f, paintIcon);
            fSaveX += 28.0f * fScale3;
        }
        OverlayTheme.d(canvas, view.q0, strSave, fSaveX, OverlayTheme.c(view.q0, false, pj.d(view.q0, false, 2.0f, view.n(273.75f))));
        canvas.restore();

        view.f(70.0f, view.n.e[view.n.c], canvas, "Y", view.E0, view.g1 == 7, view.g1 == 8);
        view.f(160.0f, view.n.d[view.n.c], canvas, "X", view.F0, view.g1 == 10, view.g1 == 11);

        float fFireBtnScale = view.g1 == 13 ? 0.98f : 1.0f;
        canvas.save();
        canvas.scale(fFireBtnScale, fFireBtnScale, view.m(926.0f), view.n(276.5f));
        view.r(canvas, 744.0f, 364.0f, 246.0f, "ads_click", view.H0, view.I0, -1.0f, 0.0f);
        canvas.restore();

        float fCloseScale = ck0Var.c;
        float fCloseX = view.i.a(1229.0f);
        float fCloseY = view.i.b(34.0f);
        float fHexW = 46.0f * fCloseScale;
        float fHexH = 40.0f * fCloseScale;
        float fHexInset = fCloseScale * 1.5f;
        canvas.save();
        canvas.rotate(view.g1 == 14 ? 90.0f : 0.0f, fCloseX, fCloseY);
        paintFill.setColor(iWarn);
        float fHexL = fCloseX - (fHexW / 2.0f);
        float fHexT = fCloseY - (fHexH / 2.0f);
        OverlayTheme.h(path, fHexL, fHexT, fHexW, fHexH);
        canvas.drawPath(path, paintFill);
        paintFill.setColor(ck0Var.H);
        float fHexInset2 = fHexInset * 2.0f;
        OverlayTheme.h(path, fHexL + fHexInset, fHexT + fHexInset, fHexW - fHexInset2, fHexH - fHexInset2);
        canvas.drawPath(path, paintFill);
        paintIcon.setColor(iWarn);
        OverlayTheme.j(canvas, "close", fCloseX, fCloseY, fCloseScale * 20.0f, paintIcon, 20.0f);
        canvas.restore();
    }

    static void row(TouchSensitivityPanelView view, Canvas canvas, float f, float f2, float f3, String str, String str2, String str3, float f4, float f5) {
        OverlayTheme ck0Var = view.j;
        float f6 = ck0Var.c;
        view.b(canvas, f, f3, f2, 61.1f, 12.0f, ck0Var.R);
        int i = ck0Var.q;
        Paint paint = view.K;
        paint.setColor(i);
        float f7 = f3 + 30.55f;
        float f8 = f6 * 22.0f;
        OverlayTheme.i(canvas, str, view.m(f + 29.0f), view.n(f7), f8, paint);
        float f9 = f + 54.0f;
        float f10 = f3 + 12.0f;
        OverlayTheme.d(canvas, view.Q, str2, view.m(f9), OverlayTheme.c(view.Q, false, view.n(f10)));
        OverlayTheme.d(canvas, view.R, str3, view.m(f9), OverlayTheme.c(view.R, false, view.n(f10 + 19.5f + 2.0f)));
        if (f4 < 0.0f) {
            paint.setColor(i);
            OverlayTheme.i(canvas, "chevron_right", view.m(((f + f2) - 18.0f) - 11.0f), view.n(f7), f8, paint);
            return;
        }
        float f11 = ((f + f2) - 18.0f) - 58.0f;
        float f12 = f3 + 17.55f;
        Path path = view.L;
        path.reset();
        float f13 = 9.0f + f11;
        path.moveTo(view.m(f13), view.n(f12));
        path.lineTo(view.m(58.0f + f11), view.n(f12));
        float f14 = 26.0f + f12;
        path.lineTo(view.m(49.0f + f11), view.n(f14));
        path.lineTo(view.m(f11), view.n(f14));
        path.close();
        int iN = hd.n(td1.e(f5), ck0Var.U, i);
        Paint paint2 = view.J;
        paint2.setColor(iN);
        canvas.drawPath(path, paint2);
        float f15 = (25.0f * f4) + f13 + 8.0f;
        float f16 = f12 + 5.0f + 8.0f;
        canvas.save();
        canvas.rotate(45.0f, view.m(f15), view.n(f16));
        paint2.setColor(hd.n(td1.e(f5), ck0Var.v, ck0Var.y));
        canvas.drawRect(view.m(f15 - 8.0f), view.n(f16 - 8.0f), view.m(f15 + 8.0f), view.n(f16 + 8.0f), paint2);
        canvas.restore();
    }
}
