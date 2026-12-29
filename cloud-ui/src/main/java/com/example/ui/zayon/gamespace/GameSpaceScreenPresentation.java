package com.example.ui.zayon.gamespace;

import android.view.View;
import android.widget.ImageView;
import com.example.ui.zayon.AnimInterpolators;
import com.example.ui.zayon.BoxShadow;
import com.example.ui.zayon.ZyBox;

final class GameSpaceScreenPresentation {
    private GameSpaceScreenPresentation() {}

    static void textureBadge(CloudGameSpaceScreen screen, boolean z) {
        int i;
        int color = screen.getColor(z ? com.example.guarly.cloud.resources.R.color.zy_accent : com.example.guarly.cloud.resources.R.color.zy_text_soft);
        screen.A0.setBg(screen.getColor(z ? com.example.guarly.cloud.resources.R.color.zy_accent_14 : com.example.guarly.cloud.resources.R.color.zy_white_06));
        ZyBox zyBox = screen.A0;
        if (screen.G0) {
            i = com.example.guarly.cloud.resources.R.color.zy_tx_ring;
        } else {
            i = z ? com.example.guarly.cloud.resources.R.color.zy_accent_60 : com.example.guarly.cloud.resources.R.color.zy_white_14;
        }
        zyBox.setBorderColor(screen.getColor(i));
        screen.B0.setColorFilter(color);
        screen.C0.setTextColor(color);
        if (screen.G0) {
            screen.A0.setShadowsB(new BoxShadow(0.0f, 0.0f, screen.G * 4.0f, screen.getColor(com.example.guarly.cloud.resources.R.color.zy_accent_18)), new BoxShadow(0.0f, screen.G * 18.0f, 0.0f, screen.getColor(com.example.guarly.cloud.resources.R.color.zy_glow_35)));
        } else if (z) {
            screen.A0.setShadowsB(new BoxShadow(0.0f, screen.G * 16.0f, 0.0f, screen.getColor(com.example.guarly.cloud.resources.R.color.zy_glow_25)));
        }
        screen.A0.setShadowMix((screen.G0 || z) ? 1.0f : 0.0f);
    }

    static void title(CloudGameSpaceScreen screen) {
        screen.P.setText(screen.S);
        if (screen.T >= 0) {
            int iMax = Math.max(screen.P.getPaddingRight() + screen.P.getPaddingLeft() + Math.round(screen.P.getPaint().measureText("MMM…")), screen.T);
            if (screen.P.getMaxWidth() != iMax) {
                screen.P.setMaxWidth(iMax);
            }
        }
        int i = screen.S.isEmpty() ? 8 : 0;
        if (screen.P.getVisibility() != i) {
            screen.P.setVisibility(i);
        }
    }

    static void selectTab(CloudGameSpaceScreen screen, int selectedTab) {
        int accent=screen.getColor(com.example.guarly.cloud.resources.R.color.zy_accent);
        int dim=screen.getColor(com.example.guarly.cloud.resources.R.color.zy_text_dim);
        int surface=screen.getColor(com.example.guarly.cloud.resources.R.color.zy_accent_16);
        for(int tab=0;tab<CloudGameSpaceScreen.W0.length;tab++){
            boolean selected=tab==selectedTab;
            ((ZyBox)screen.findViewById(CloudGameSpaceScreen.W0[tab])).setBg(selected?surface:0);
            ((ImageView)screen.findViewById(CloudGameSpaceScreen.X0[tab])).setColorFilter(selected?accent:dim);
            screen.findViewById(CloudGameSpaceScreen.Y0[tab]).setVisibility(selected?View.VISIBLE:View.GONE);
            View page=screen.L0[tab];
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

    static void thermal(CloudGameSpaceScreen screen, float[] values) {
        screen.n0.setText(Float.isNaN(values[0])?"–":String.format(java.util.Locale.US,"%.1f°C",values[0]));
        screen.q0.setText(Float.isNaN(values[1])?"–":Math.round(values[1])+"%");
    }

    static void cpu(CloudGameSpaceScreen screen, float[] values, int score) {
        screen.o0.setText(values!=null?String.format(java.util.Locale.US,"%.2f GHz",values[0]):"–");
        screen.r0.setText(score+"%");
    }
}
