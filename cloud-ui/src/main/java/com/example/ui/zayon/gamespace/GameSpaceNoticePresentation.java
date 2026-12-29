package com.example.ui.zayon.gamespace;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.example.ui.zayon.AnimInterpolators;

final class GameSpaceNoticePresentation {
    private GameSpaceNoticePresentation() {}

    static void install(FrameLayout slot, TextView launchNotice, float density) {
        // Same native message appearance as GuarlyProfileView's "Emblema exibido".
        launchNotice.setTextColor(0xff14232d);
        launchNotice.setTextSize(12f);
        launchNotice.setIncludeFontPadding(false);
        launchNotice.setGravity(Gravity.CENTER);
        launchNotice.setTypeface(Build.VERSION.SDK_INT >= 28
                ? Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), 600, false)
                : Typeface.create("sans-serif", Typeface.BOLD));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xffe0edf2);
        background.setCornerRadius(10f * density);
        launchNotice.setBackground(background);
        launchNotice.setPadding(Math.round(15f * density), Math.round(11f * density),
                Math.round(15f * density), Math.round(11f * density));
        launchNotice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        launchNotice.setVisibility(View.GONE);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        params.setMarginStart(Math.round(16f * density));
        params.setMarginEnd(Math.round(16f * density));
        slot.addView(launchNotice, params);
    }

    static void show(View container, View genericNotice, TextView launchNotice,
                     boolean launch, String text, float density, PathInterpolator launchNoticeEase) {
        genericNotice.setVisibility(launch ? View.GONE : View.VISIBLE);
        launchNotice.setVisibility(launch ? View.VISIBLE : View.GONE);
        if (launch) launchNotice.setText(text);
        if (container.getVisibility() != View.VISIBLE) {
            container.setAlpha(0f);
            container.setTranslationY(density * (launch ? 15f : 10f));
            container.setVisibility(View.VISIBLE);
        }
        container.animate().alpha(1f).translationY(0f)
                .setDuration(launch ? 200L : 350L)
                .setInterpolator(launch ? launchNoticeEase : AnimInterpolators.a).start();
    }
}
