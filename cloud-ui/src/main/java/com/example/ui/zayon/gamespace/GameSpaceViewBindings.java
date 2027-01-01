package com.example.ui.zayon.gamespace;

import android.content.Context;
import android.view.View;
import android.view.LayoutInflater;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSnapHelper;
import androidx.recyclerview.widget.RecyclerView;
import com.example.guarly.cloud.resources.R;
import com.example.ui.intro.GuarlyIntro;
import com.example.ui.zayon.FloatValueTween;
import com.example.ui.zayon.ZyBox;
import com.example.ui.zayon.q10;
import com.example.ui.zayon.r10;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;

/** Pure binding of the original views; the action controller owns their lifecycle. */
final class GameSpaceViewBindings {
    private GameSpaceViewBindings() {}

    static View createRoot(LayoutInflater inflater) {
        return inflater.inflate(R.layout.activity_game_space, null, false);
    }

    static final class CoreViews {
        final View screen, rail, dock, toast;
        final RecyclerView cards;
        final GsBackdropView backdrop;
        final ZyBox main;
        final TextView title, toastText, clock;
        final GuarlyIntro intro;
        CoreViews(IntFunction<View> find, float density) {
            screen = find.apply(R.id.gs_screen);
            rail = find.apply(R.id.gs_rail);
            dock = find.apply(R.id.gs_dock);
            cards = (RecyclerView) find.apply(R.id.gs_cards);
            backdrop = (GsBackdropView) find.apply(R.id.gs_backdrop);
            main = (ZyBox) find.apply(R.id.gs_main);
            title = (TextView) find.apply(R.id.gs_main_label);
            toast = find.apply(R.id.gs_toast);
            toastText = (TextView) find.apply(R.id.gs_toast_text);
            clock = (TextView) find.apply(R.id.gs_clock);
            intro = (GuarlyIntro) find.apply(R.id.gs_video);
            toast.setTranslationY(density * 10.0f);
        }
    }

    static final class TextureViews {
        final ZyBox badge;
        final ImageView icon;
        final TextView label;
        final View spot;
        final FloatValueTween imageOpacity, titleOpacity, titleOffset;
        TextureViews(IntFunction<View> find, GsBackdropView backdrop, TextView title) {
            badge = (ZyBox) find.apply(R.id.gs_tex);
            icon = (ImageView) find.apply(R.id.gs_tex_icon);
            label = (TextView) find.apply(R.id.gs_tex_label);
            spot = find.apply(R.id.gs_spot);
            Objects.requireNonNull(backdrop);
            imageOpacity = new FloatValueTween(1.0f, backdrop::setImageOpacity);
            Objects.requireNonNull(title);
            titleOpacity = new FloatValueTween(1.0f, new q10(title, 0));
            titleOffset = new FloatValueTween(0.0f, new q10(title, 1));
        }
    }

    static final class PageViews {
        final View[] pages;
        final TextView graphicsClock;
        PageViews(IntFunction<View> find) {
            pages = new View[]{find.apply(R.id.gs_page_game), find.apply(R.id.gs_page_perf),
                find.apply(R.id.gs_page_batt), find.apply(R.id.gs_page_gfx)};
            graphicsClock = (TextView) find.apply(R.id.gf_clock);
        }
    }

    static final class StatViews {
        final TextView temperature, cpu, ping, battery, performance;
        StatViews(BiFunction<Integer, String, TextView> stat, IntFunction<String> strings, IntUnaryOperator colors) {
            temperature = stat.apply(R.id.gs_stat_temp, strings.apply(R.string.gs_label_temp));
            cpu = stat.apply(R.id.gs_stat_cpu, "CPU");
            ping = stat.apply(R.id.gs_stat_ping, "PING DNS");
            performance = stat.apply(R.id.gs_stat_perf, strings.apply(R.string.gs_label_performance));
            performance.setText("–");
            performance.setTextColor(colors.applyAsInt(R.color.zy_accent));
            battery = stat.apply(R.id.gs_stat_battery, strings.apply(R.string.gs_label_battery));
            temperature.setText("–");
            cpu.setText("–");
            ping.setText("–");
            battery.setText("–");
        }
    }

    static int configureCards(Context host, RecyclerView cards, float density) {
        cards.setLayoutManager(new LinearLayoutManager(host, LinearLayoutManager.HORIZONTAL, false));
        cards.setClipChildren(false);
        cards.setItemAnimator(null);
        final int spacing = Math.round(density * 12.0f);
        cards.addItemDecoration(new r10(spacing));
        new LinearSnapHelper().attachToRecyclerView(cards);
        return spacing;
    }
}
