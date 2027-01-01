package com.example.ui.zayon.gamespace;

import android.content.Context;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.function.IntFunction;
import com.example.ui.zayon.AnimInterpolators;
import com.example.ui.zayon.BoxShadow;
import com.example.ui.zayon.ZyBox;

final class GameSpaceScreenPresentation {
    private GameSpaceScreenPresentation() {}

    static void textureBadge(Context colors, ZyBox badge, ImageView icon, TextView label,
                             float density, boolean highlighted, boolean z) {
        int i;
        int color = colors.getColor(z ? com.example.guarly.cloud.resources.R.color.zy_accent : com.example.guarly.cloud.resources.R.color.zy_text_soft);
        badge.setBg(colors.getColor(z ? com.example.guarly.cloud.resources.R.color.zy_accent_14 : com.example.guarly.cloud.resources.R.color.zy_white_06));
        ZyBox zyBox = badge;
        if (highlighted) {
            i = com.example.guarly.cloud.resources.R.color.zy_tx_ring;
        } else {
            i = z ? com.example.guarly.cloud.resources.R.color.zy_accent_60 : com.example.guarly.cloud.resources.R.color.zy_white_14;
        }
        zyBox.setBorderColor(colors.getColor(i));
        icon.setColorFilter(color);
        label.setTextColor(color);
        if (highlighted) {
            badge.setShadowsB(new BoxShadow(0.0f, 0.0f, density * 4.0f, colors.getColor(com.example.guarly.cloud.resources.R.color.zy_accent_18)), new BoxShadow(0.0f, density * 18.0f, 0.0f, colors.getColor(com.example.guarly.cloud.resources.R.color.zy_glow_35)));
        } else if (z) {
            badge.setShadowsB(new BoxShadow(0.0f, density * 16.0f, 0.0f, colors.getColor(com.example.guarly.cloud.resources.R.color.zy_glow_25)));
        }
        badge.setShadowMix((highlighted || z) ? 1.0f : 0.0f);
    }

    static void title(TextView label, String title, int width) {
        label.setText(title);
        if (width >= 0) {
            int iMax = Math.max(label.getPaddingRight() + label.getPaddingLeft() + Math.round(label.getPaint().measureText("MMM…")), width);
            if (label.getMaxWidth() != iMax) {
                label.setMaxWidth(iMax);
            }
        }
        int i = title.isEmpty() ? 8 : 0;
        if (label.getVisibility() != i) {
            label.setVisibility(i);
        }
    }

    static void selectTab(Context colors, IntFunction<View> findView, int[] buttons,
                          int[] icons, int[] indicators, View[] pages, int selectedTab) {
        int accent=colors.getColor(com.example.guarly.cloud.resources.R.color.zy_accent);
        int dim=colors.getColor(com.example.guarly.cloud.resources.R.color.zy_text_dim);
        int surface=colors.getColor(com.example.guarly.cloud.resources.R.color.zy_accent_16);
        for(int tab=0;tab<buttons.length;tab++){
            boolean selected=tab==selectedTab;
            ((ZyBox)findView.apply(buttons[tab])).setBg(selected?surface:0);
            ((ImageView)findView.apply(icons[tab])).setColorFilter(selected?accent:dim);
            findView.apply(indicators[tab]).setVisibility(selected?View.VISIBLE:View.GONE);
            View page=pages[tab];
            page.animate().cancel();
            if(selected){
                if(page.getVisibility()!=View.VISIBLE)page.setAlpha(0f);
                page.setVisibility(View.VISIBLE);
                page.animate().alpha(1f).setDuration(200L).setInterpolator(AnimInterpolators.h).withEndAction(null).start();
            }else if(page.getVisibility()==View.VISIBLE){
                page.animate().alpha(0f).setDuration(200L).setInterpolator(AnimInterpolators.h).withEndAction(()->page.setVisibility(View.GONE)).start();
            }
        }
    }

    static void thermal(TextView temperature, TextView battery, float[] values) {
        temperature.setText(Float.isNaN(values[0])?"–":String.format(java.util.Locale.US,"%.1f°C",values[0]));
        battery.setText(Float.isNaN(values[1])?"–":Math.round(values[1])+"%");
    }

    static void cpu(TextView frequency, TextView performance, float[] values, int score) {
        frequency.setText(values!=null?String.format(java.util.Locale.US,"%.2f GHz",values[0]):"–");
        performance.setText(score+"%");
    }
}
