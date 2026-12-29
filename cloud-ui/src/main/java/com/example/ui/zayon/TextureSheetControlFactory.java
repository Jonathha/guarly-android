package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.IntConsumer;

/** Constructs visual controls without changing selection or configuration decisions. */
final class TextureSheetControlFactory {
    private TextureSheetControlFactory() {}

    static TextureSegmentedTabHelper buildMainTabs(TextureSheet sheet, View root) {
        ViewGroup first = (ViewGroup) root.findViewById(com.example.guarly.cloud.resources.R.id.tx_tab0);
        ViewGroup second = (ViewGroup) root.findViewById(com.example.guarly.cloud.resources.R.id.tx_tab1);
        return new TextureSegmentedTabHelper(
                sheet,
                root.findViewById(com.example.guarly.cloud.resources.R.id.tx_tab_box),
                root.findViewById(com.example.guarly.cloud.resources.R.id.tx_tab_ind),
                new View[]{first, second},
                new TextView[]{(TextView) first.getChildAt(1), (TextView) second.getChildAt(1)},
                new ImageView[]{(ImageView) first.getChildAt(0), (ImageView) second.getChildAt(0)},
                2.0f,
                sheet::r);
    }

    static void bindGameHeader(View root, String name, Bitmap artwork) {
        ((TextView) root.findViewById(com.example.guarly.cloud.resources.R.id.tx_game_name)).setText(name);
        if (artwork != null) {
            ((ImageView) root.findViewById(com.example.guarly.cloud.resources.R.id.tx_game_art))
                    .setImageBitmap(artwork);
        }
    }

    static void fillSlot(View root, int slotId, View child) {
        ((FrameLayout) root.findViewById(slotId)).addView(child, new FrameLayout.LayoutParams(-1, -1));
    }

    static View[] buildLevelRow(TextureSheet sheet, Context ui, IntConsumer onSelect) {
        LinearLayout levelRow = (LinearLayout) sheet.f.findViewById(com.example.guarly.cloud.resources.R.id.tx_levels);
        float f = sheet.e;
        Context activity2 = ui;
        LayoutInflater layoutInflaterFrom = LayoutInflater.from(activity2);
        View[] viewArr = new View[2];
        for (int i9 = 0; i9 < 5; i9++) {
            FrameLayout frameLayout2 = new FrameLayout(activity2);
            frameLayout2.setClipChildren(false);
            final int levelIdx = i9;
            frameLayout2.setOnClickListener(view2 -> onSelect.accept(levelIdx));
            LinearLayout linearLayout = new LinearLayout(activity2);
            linearLayout.setOrientation(0);
            linearLayout.setGravity(16);
            linearLayout.setClipChildren(false);
            ZyBox zyBoxC = ZyBox.c(activity2, 3.0f, false, 0.0f);
            zyBoxC.setShadowsA(new BoxShadow(0.0f, 0.0f, f, activity2.getColor(com.example.guarly.cloud.resources.R.color.zy_white_08)));
            zyBoxC.setShadowsB(
                    new BoxShadow(0.0f, 0.0f, f, activity2.getColor(com.example.guarly.cloud.resources.R.color.zy_accent_60)),
                    new BoxShadow(0.0f, f * 8.0f, 0.0f, activity2.getColor(com.example.guarly.cloud.resources.R.color.zy_glow_45)));
            ImageView imageView = new ImageView(activity2);
            imageView.setImportantForAccessibility(2);
            zyBoxC.addView(imageView, new FrameLayout.LayoutParams(sheet.c(16.0f), sheet.c(16.0f)));
            linearLayout.addView(zyBoxC, new LinearLayout.LayoutParams(sheet.c(16.0f), sheet.c(16.0f)));
            TextView textView = new TextView(activity2);
            textView.setIncludeFontPadding(false);
            textView.setSingleLine(true);
            textView.setTextSize(10.0f);
            textView.setTypeface(FontResourcesCompat.a(activity2, com.example.guarly.cloud.resources.R.font.chakra_petch_semibold));
            textView.setText(TextureSheet.a1[i9]);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
            layoutParams.setMarginStart(sheet.c(5.0f));
            linearLayout.addView(textView, layoutParams);
            if (i9 == 3) {
                ImageView imageView2 = new ImageView(activity2);
                imageView2.setImageResource(com.example.guarly.cloud.resources.R.drawable.ic_token_flat);
                imageView2.setImportantForAccessibility(2);
                LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(sheet.c(12.0f), sheet.c(12.0f));
                layoutParams2.setMarginStart(sheet.c(4.0f));
                linearLayout.addView(imageView2, layoutParams2);
                viewArr[0] = imageView2;
            }
            frameLayout2.addView(linearLayout, new FrameLayout.LayoutParams(-2, -1, 17));
            if (i9 == 4) {
                View viewInflate2 = layoutInflaterFrom.inflate(com.example.guarly.cloud.resources.R.layout.gs_tex_premium_tag, frameLayout2, false);
                FrameLayout.LayoutParams layoutParams3 = new FrameLayout.LayoutParams(-2, -2, 8388661);
                layoutParams3.topMargin = -sheet.c(13.0f);
                frameLayout2.addView(viewInflate2, layoutParams3);
                viewArr[1] = viewInflate2;
            }
            levelRow.addView(frameLayout2, new LinearLayout.LayoutParams(0, -1, 1.0f));
            sheet.G[i9] = zyBoxC;
            sheet.H[i9] = imageView;
            sheet.I[i9] = textView;
        }
        return viewArr;
    }

    static void styleSaturationSlider(TextureSheet sheet, Context ui, SteppedSliderView jg0Var2) {
        int[] iArr2 = {
            ui.getColor(com.example.guarly.cloud.resources.R.color.zy_tx_sat_0),
            ui.getColor(com.example.guarly.cloud.resources.R.color.zy_tx_sat_1),
            ui.getColor(com.example.guarly.cloud.resources.R.color.zy_tx_sat_2),
            ui.getColor(com.example.guarly.cloud.resources.R.color.zy_tx_sat_3),
            ui.getColor(com.example.guarly.cloud.resources.R.color.zy_tx_sat_4)
        };
        Typeface typefaceA = FontResourcesCompat.a(ui, com.example.guarly.cloud.resources.R.font.oxanium_semibold);
        int i13 = sheet.P;
        jg0Var2.B = iArr2;
        jg0Var2.C = 0.8f;
        jg0Var2.D = 0.1f;
        jg0Var2.E = (jg0Var2.u * 0.1f) + 0.8f;
        jg0Var2.F = "0.8x";
        jg0Var2.G = "2.0x";
        Paint paint = jg0Var2.I;
        paint.setTypeface(typefaceA);
        paint.setTextSize(TypedValue.applyDimension(2, 10.0f, jg0Var2.getResources().getDisplayMetrics()));
        paint.setColor(i13);
        jg0Var2.a();
        jg0Var2.d(jg0Var2.getWidth());
        jg0Var2.invalidate();
    }

    static TextView presetLabel(View preset) {
        View label = ((ViewGroup) preset).getChildAt(0);
        if (!(label instanceof TextView)) {
            label = ((ViewGroup) label).getChildAt(0);
        }
        return (TextView) label;
    }

    static TextureSegmentedTabHelper buildSegmentedTabs(
            TextureSheet sheet, int groupId, int indicatorId, int[] tabIds, IntConsumer onSelect) {
        View[] tabs = new View[tabIds.length];
        TextView[] labels = new TextView[tabIds.length];
        for (int index = 0; index < tabIds.length; index++) {
            View tab = sheet.f.findViewById(tabIds[index]);
            tabs[index] = tab;
            labels[index] = (TextView) ((ViewGroup) tab).getChildAt(0);
        }
        return new TextureSegmentedTabHelper(
                sheet,
                sheet.f.findViewById(groupId),
                sheet.f.findViewById(indicatorId),
                tabs,
                labels,
                null,
                0.0f,
                onSelect);
    }

    static PillToggleSwitch buildToggle(View row, Context ui, int titleId, int subtitleId) {
        ((TextView) row.findViewById(com.example.guarly.cloud.resources.R.id.tx_toggle_title)).setText(titleId);
        ((TextView) row.findViewById(com.example.guarly.cloud.resources.R.id.tx_toggle_sub)).setText(subtitleId);
        PillToggleSwitch toggle = new PillToggleSwitch(ui, 18.0f);
        ((FrameLayout) row.findViewById(com.example.guarly.cloud.resources.R.id.tx_toggle_slot))
                .addView(toggle, new FrameLayout.LayoutParams(-1, -1));
        return toggle;
    }
}
