package com.example.ui.zayon;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.view.ViewPropertyAnimator;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

/** Renders the texture-sheet dialog; flow and consent remain in TextureSheet. */
final class TextureSheetDialogPresentation {
    private TextureSheetDialogPresentation() {}

    static void show(TextureSheet sheet, Context ui, int i) {
        boolean z = i == 1;
        View view = sheet.f;
        ZyBox zyBox = (ZyBox) view.findViewById(com.example.guarly.cloud.resources.R.id.tx_dlg_icon_box);
        int i2 = z ? com.example.guarly.cloud.resources.R.color.zy_gold_12 : com.example.guarly.cloud.resources.R.color.zy_accent_14;
        Activity activity = sheet.a;
        zyBox.setBg(ui.getColor(i2));
        ImageView imageView = (ImageView) view.findViewById(com.example.guarly.cloud.resources.R.id.tx_dlg_icon);
        imageView.setImageResource(z ? com.example.guarly.cloud.resources.R.drawable.ic_workspace_premium : com.example.guarly.cloud.resources.R.drawable.ic_tekstur_ringan);
        imageView.setColorFilter(ui.getColor(z ? com.example.guarly.cloud.resources.R.color.zy_gold : com.example.guarly.cloud.resources.R.color.zy_accent));
        ((TextView) view.findViewById(com.example.guarly.cloud.resources.R.id.tx_dlg_title)).setText(z ? com.example.guarly.cloud.resources.R.string.gs_tex_pm_title : com.example.guarly.cloud.resources.R.string.gs_tex_title);
        ((TextView) view.findViewById(com.example.guarly.cloud.resources.R.id.tx_dlg_body)).setText(z ? com.example.guarly.cloud.resources.R.string.gs_tex_pm_body : com.example.guarly.cloud.resources.R.string.gs_tex_consent);
        ((TextView) view.findViewById(com.example.guarly.cloud.resources.R.id.tx_dlg_ok_text)).setText(z ? com.example.guarly.cloud.resources.R.string.gs_tex_pm_view : com.example.guarly.cloud.resources.R.string.gs_tex_enable);
        View view2 = sheet.u;
        view2.animate().cancel();
        view2.setAlpha(1.0f);
        view2.setVisibility(0);
        View view3 = sheet.v;
        view3.setAlpha(0.0f);
        View view4 = sheet.w;
        view4.setAlpha(0.0f);
        view4.setScaleX(0.94f);
        view4.setScaleY(0.94f);
        ViewPropertyAnimator duration = view3.animate().alpha(1.0f).setDuration(250L);
        PathInterpolator pathInterpolator = AnimInterpolators.h;
        duration.setInterpolator(pathInterpolator).start();
        view4.animate().alpha(1.0f).setDuration(200L).setInterpolator(pathInterpolator).start();
        view4.animate().scaleX(1.0f).scaleY(1.0f).setDuration(340L).setInterpolator(TextureSheet.e1).start();
    }

    static void hide(TextureSheet sheet) {
        ViewPropertyAnimator duration = sheet.v.animate().alpha(0.0f).setDuration(220L);
        PathInterpolator pathInterpolator = AnimInterpolators.h;
        duration.setInterpolator(pathInterpolator).start();
        sheet.w.animate().alpha(0.0f).scaleX(0.94f).scaleY(0.94f).setDuration(220L).setInterpolator(pathInterpolator).withEndAction(new TextureSheetRunnable(sheet, 0)).start();
    }

}
