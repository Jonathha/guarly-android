package com.example.ui.zayon.gamespace;

import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSnapHelper;
import androidx.recyclerview.widget.RecyclerView;
import com.example.ui.zayon.FloatValueTween;
import com.example.ui.zayon.ZyBox;
import com.example.ui.zayon.q10;
import com.example.ui.zayon.r10;
import java.util.Objects;

final class GameSpaceViewBindings {
    private GameSpaceViewBindings() {}

    static void bindCore(CloudGameSpaceScreen screen) {
        screen.H = screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_screen);
        screen.I = screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_rail);
        screen.J = screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_dock);
        screen.M = (RecyclerView) screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_cards);
        screen.N = (GsBackdropView) screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_backdrop);
        screen.O = (ZyBox) screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_main);
        screen.P = (TextView) screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_main_label);
        screen.K = screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_toast);
        screen.Q = (TextView) screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_toast_text);
        screen.R = (TextView) screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_clock);
        screen.L = screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_video);
        screen.K.setTranslationY(screen.G * 10.0f);
    }

    static void bindTexture(CloudGameSpaceScreen screen) {
        screen.A0 = (ZyBox) screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_tex);
        screen.B0 = (ImageView) screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_tex_icon);
        screen.C0 = (TextView) screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_tex_label);
        screen.D0 = screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_spot);
        GsBackdropView gsBackdropView = screen.N;
        Objects.requireNonNull(gsBackdropView);
        int i7 = 7;
        screen.b0 = new FloatValueTween(1.0f, gsBackdropView::setImageOpacity);
        TextView textView = screen.P;
        Objects.requireNonNull(textView);
        screen.c0 = new FloatValueTween(1.0f, new q10(textView, 0));
        TextView textView2 = screen.P;
        Objects.requireNonNull(textView2);
        screen.d0 = new FloatValueTween(0.0f, new q10(textView2, 1));
    }

    static void bindPages(CloudGameSpaceScreen screen) {
        screen.L0 = new View[]{screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_page_game), screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_page_perf), screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_page_batt), screen.findViewById(com.example.guarly.cloud.resources.R.id.gs_page_gfx)};
        screen.R0 = (TextView) screen.findViewById(com.example.guarly.cloud.resources.R.id.gf_clock);
    }

    static void bindStats(CloudGameSpaceScreen screen) {
        screen.n0 = screen.M(com.example.guarly.cloud.resources.R.id.gs_stat_temp, screen.getString(com.example.guarly.cloud.resources.R.string.gs_label_temp));
        screen.o0 = screen.M(com.example.guarly.cloud.resources.R.id.gs_stat_cpu, "CPU");
        screen.p0 = screen.M(com.example.guarly.cloud.resources.R.id.gs_stat_ping, "PING DNS");
        TextView textViewM = screen.M(com.example.guarly.cloud.resources.R.id.gs_stat_perf, screen.getString(com.example.guarly.cloud.resources.R.string.gs_label_performance));
        screen.r0 = textViewM;
        textViewM.setText("–");
        screen.r0.setTextColor(screen.getColor(com.example.guarly.cloud.resources.R.color.zy_accent));
        screen.q0 = screen.M(com.example.guarly.cloud.resources.R.id.gs_stat_battery, screen.getString(com.example.guarly.cloud.resources.R.string.gs_label_battery));
        screen.n0.setText("–");
        screen.o0.setText("–");
        screen.p0.setText("–");
        screen.q0.setText("–");
    }

    static int configureCards(CloudGameSpaceScreen screen) {
        screen.M.setLayoutManager(new LinearLayoutManager(screen.host, LinearLayoutManager.HORIZONTAL, false));
        screen.M.setClipChildren(false);
        screen.M.setItemAnimator(null);
        final int iRound = Math.round(screen.G * 12.0f);
        screen.M.addItemDecoration(new r10(iRound));
        new LinearSnapHelper().attachToRecyclerView(screen.M);
        return iRound;
    }
}
