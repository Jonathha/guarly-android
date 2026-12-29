package com.example.ui.zayon;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/** Status labels, availability card and preview legend of the texture sheet. */
final class TextureSheetStatusPresentation {
    private TextureSheetStatusPresentation() {}

    static void update(TextureSheet sheet, Context ui, int iS,
                       boolean z7, boolean zM2, long j) {
        updateLegend(sheet, iS, zM2, j);
        updateSubtitle(sheet, ui, iS, z7);
        updateAvailabilityCard(sheet, ui, iS);
        updateAdjacentRows(sheet, iS);
    }

    private static void updateLegend(TextureSheet sheet, int iS, boolean zM2, long j) {
        sheet.C.setText(zM2 ? com.example.guarly.cloud.resources.R.string.gs_tex_before : com.example.guarly.cloud.resources.R.string.gs_tex_orig);
        if (!zM2) {
            sheet.q(false);
        }
        ZyBox zyBox = sheet.q;
        zyBox.setVisibility(iS == 1 ? 8 : 0);
        sheet.k0.setVisibility(iS == 1 ? 0 : 8);
        sheet.m.setVisibility(iS == 2 ? 0 : 8);
        View[] viewArr = {sheet.j, sheet.k, sheet.l, zyBox};
        for (int i28 = 0; i28 < 4; i28++) {
            View view3 = viewArr[i28];
            view3.animate().cancel();
            view3.animate().alpha(zM2 ? 1.0f : 0.0f).setDuration(j).setInterpolator(AnimInterpolators.h).start();
        }
    }

    private static void updateSubtitle(TextureSheet sheet, Context ui, int iS, boolean z7) {
        boolean z9 = sheet.F0;
        String string;
        if (iS == 0) {
            string = ui.getString(com.example.guarly.cloud.resources.R.string.gs_tex_enable_for, sheet.S);
        } else {
            int i11;
            if (iS == 3) {
                i11 = com.example.guarly.cloud.resources.R.string.gs_mr_enable;
            } else if (iS == 2) {
                i11 = com.example.guarly.cloud.resources.R.string.gs_tex_ov_access;
            } else if (iS == 4) {
                i11 = com.example.guarly.cloud.resources.R.string.gs_mr_na_row;
            } else {
                i11 = z9 ? com.example.guarly.cloud.resources.R.string.gs_tx_na_game : com.example.guarly.cloud.resources.R.string.gs_tx_na_phone;
            }
            string = ui.getString(i11);
        }
        TextView textView = sheet.a0;
        textView.setText(string);
        int i30 = sheet.N;
        textView.setTextColor((iS == 0 || iS == 3) ? i30 : sheet.u0);
        FrameLayout frameLayout = sheet.l0;
        frameLayout.setVisibility((iS == 0 || iS == 3 || iS == 2) ? 0 : 8);
        frameLayout.setContentDescription(ui.getString(z7 ? com.example.guarly.cloud.resources.R.string.gs_tex_title : com.example.guarly.cloud.resources.R.string.gs_mr_title));
        sheet.n.setVisibility(iS == 2 ? 0 : 8);
    }

    private static void updateAvailabilityCard(TextureSheet sheet, Context ui, int iS) {
        boolean z9 = sheet.F0;
        ZyBox zyBox2 = sheet.Z;
        zyBox2.setVisibility((iS == 1 || iS == 4) ? 0 : 8);
        if (iS == 1 || iS == 4) {
            int i33 = com.example.guarly.cloud.resources.R.color.zy_text_mute;
            int i13;
            int i12;
            int i14;
            boolean z6;
            if (iS == 4) {
                i13 = com.example.guarly.cloud.resources.R.drawable.ic_bolt;
                i12 = com.example.guarly.cloud.resources.R.string.gs_mr_na_title;
                i14 = com.example.guarly.cloud.resources.R.string.gs_mr_na_text;
                z6 = false;
            } else if (z9) {
                i13 = com.example.guarly.cloud.resources.R.drawable.ic_block;
                i33 = com.example.guarly.cloud.resources.R.color.zy_tx_amber;
                i12 = com.example.guarly.cloud.resources.R.string.gs_tx_rc_title_game;
                i14 = com.example.guarly.cloud.resources.R.string.gs_tx_rc_game;
                z6 = true;
            } else {
                i12 = com.example.guarly.cloud.resources.R.string.gs_tx_rc_title;
                int i34 = sheet.v0;
                if (i34 == 2) {
                    i13 = com.example.guarly.cloud.resources.R.drawable.ic_memory;
                    i14 = com.example.guarly.cloud.resources.R.string.gs_tx_rc_part;
                } else if (i34 == 3) {
                    i13 = com.example.guarly.cloud.resources.R.drawable.ic_hourglass_top;
                    i33 = com.example.guarly.cloud.resources.R.color.zy_accent;
                    i14 = com.example.guarly.cloud.resources.R.string.gs_tx_rc_soon;
                } else {
                    i13 = com.example.guarly.cloud.resources.R.drawable.ic_smartphone;
                    i14 = com.example.guarly.cloud.resources.R.string.gs_tx_rc_old;
                }
                z6 = false;
            }
            zyBox2.setBg(ui.getColor(z6 ? com.example.guarly.cloud.resources.R.color.zy_tx_amber_06 : com.example.guarly.cloud.resources.R.color.zy_white_04));
            zyBox2.setBorderColor(ui.getColor(z6 ? com.example.guarly.cloud.resources.R.color.zy_tx_amber_30 : com.example.guarly.cloud.resources.R.color.zy_white_08));
            ImageView imageView = sheet.h0;
            imageView.setImageResource(i13);
            imageView.setColorFilter(ui.getColor(i33));
            sheet.b0.setText(i12);
            sheet.c0.setText(i14);
            sheet.m0.setVisibility(sheet.G0 ? 8 : 0);
        }
    }

    private static void updateAdjacentRows(TextureSheet sheet, int iS) {
        sheet.n0.setVisibility((iS == 1 && sheet.w0.a) ? 0 : 8);
        sheet.i.setVisibility(iS == 0 ? 0 : 8);
        sheet.t0.setVisibility(iS == 3 ? 0 : 8);
        sheet.r.setVisibility(iS == 2 ? 0 : 8);
        sheet.f((ViewGroup) sheet.o0, 12);
        sheet.f((ViewGroup) sheet.j0, 10);
    }
}
