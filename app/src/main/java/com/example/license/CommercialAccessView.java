package com.example.license;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.content.ActivityNotFoundException;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

import com.example.R;
import java.util.Objects;
import java.util.function.IntConsumer;

/**
 * Local, native presentation for a server-confirmed commercial restriction.
 * Never validates a KEY, downloads a module, changes a wallet or grants access.
 * The LicenseGate owns all authorization and recovery decisions.
 */
public final class CommercialAccessView extends FrameLayout {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    public enum Reason { TRIAL_EXHAUSTED, PLAN_EXPIRED }

    private static final class Plan {
        final String name, price;
        final int days;
        Plan(String name, int days, String price) {
            this.name = name;
            this.days = days;
            this.price = price;
        }
    }

    // Current official catalog from let-keys-panel/src/guarlyPlans.ts.
    private static final String DISCORD_URL = "https://discord.gg/eMS5ugKJH";
    private static final Plan[] PLANS = {
        new Plan("Start", 1, "R$ 3,99"),
        new Plan("Plus", 10, "R$ 19,90"),
        new Plan("Pro", 20, "R$ 34,90"),
        new Plan("Ultra", 30, "R$ 44,90")
    };

    /** Bounded geometry/animation snapshot supplied by the process-pinned
     * StartupPresentation. No business state, destination, price or text is remote. */
    static final class Presentation {
        final int maxWidthDp, cardRadiusDp, normalCardHeightDp, compactCardHeightDp;
        final int buttonRadiusDp, buttonHeightDp, entranceMs, selectionMs;

        Presentation(int maxWidthDp, int cardRadiusDp, int normalCardHeightDp, int compactCardHeightDp,
                     int buttonRadiusDp, int buttonHeightDp, int entranceMs, int selectionMs) {
            this.maxWidthDp = checked(maxWidthDp, 360, 560);
            this.cardRadiusDp = checked(cardRadiusDp, 8, 24);
            this.normalCardHeightDp = checked(normalCardHeightDp, 96, 120);
            this.compactCardHeightDp = checked(compactCardHeightDp, 72, 85);
            this.buttonRadiusDp = checked(buttonRadiusDp, 8, 24);
            this.buttonHeightDp = checked(buttonHeightDp, 48, 64);
            this.entranceMs = checked(entranceMs, 100, 500);
            this.selectionMs = checked(selectionMs, 80, 300);
        }

        private static int checked(int value, int min, int max) {
            if (value < min || value > max) throw new IllegalArgumentException("Invalid access presentation");
            return value;
        }

        static Presentation baseline() {
            return new Presentation(560, 13, 108, 72, 14, 52, 240, 150);
        }
    }

    // Injectable only at the package boundary for the outbound user action.
    // This interface has no influence on license/entitlement state.
    interface IntentDispatcher { void launch(Intent intent); }
    private final Presentation presentation;
    private final IntentDispatcher dispatcher;
    private final Runnable onPurchaseOpening;
    private IntConsumer onPlanSelected = plan -> {};

    CommercialAccessView(Context context, Reason reason, boolean lightTheme,
                         Presentation presentation, Runnable onPurchaseOpening) {
        this(context, reason, lightTheme, presentation, context::startActivity, onPurchaseOpening);
    }

    CommercialAccessView(Context context, Reason reason, boolean lightTheme,
                         Presentation presentation, IntentDispatcher dispatcher, Runnable onPurchaseOpening) {
        super(context);
        this.presentation = Objects.requireNonNull(presentation);
        this.dispatcher = Objects.requireNonNull(dispatcher);
        this.onPurchaseOpening = Objects.requireNonNull(onPurchaseOpening);
        this.reason = Objects.requireNonNull(reason);
        this.colors = new Palette(lightTheme);
        render();
    }

    private String str(int resource, Object... args) {
        return getContext().getString(resource, args);
    }

    private String dayUnit(Plan plan) {
        return getContext().getResources().getQuantityString(R.plurals.commercial_access_day_unit, plan.days);
    }

    private String duration(Plan plan) {
        return plan.days + " " + dayUnit(plan);
    }

    // A plan selection is presentation state, not commercial entitlement.
    int getSelectedPlanIndex() { return selected; }

    void restoreSelection(int index, IntConsumer listener) {
        onPlanSelected = Objects.requireNonNull(listener);
        if (index >= 0 && index < PLANS.length && selected != index) select(index, false);
    }

    public void bind(Reason reason, boolean lightTheme) {
        Objects.requireNonNull(reason);
        if (this.reason == reason && colors.light == lightTheme) return;
        this.reason = reason;
        this.colors = new Palette(lightTheme);
        render();
    }

    private static final class Palette {
        final boolean light;
        final int background, text, muted, faint, line, card, selected, primary, primaryInk, soft, accent;
        Palette(boolean light) {
            this.light = light;
            background = light ? 0xfff2f5f7 : 0xff0b1016;
            text = light ? 0xff14232d : 0xfff0f4f8;
            muted = light ? 0xff526575 : 0xff9aaabd;
            faint = light ? 0xff526575 : 0xff9aaabd;
            line = light ? 0xffc8d7e0 : 0xff354451;
            card = light ? 0xffffffff : 0xff121a23;
            selected = light ? 0xffe2f2f6 : 0xff193545;
            primary = 0xff80daef;
            primaryInk = 0xff10212b;
            soft = light ? 0xffdcecf1 : 0xff1e3947;
            accent = light ? 0xff406b7d : 0xff80daef;
        }
    }

    private Palette colors;
    private Reason reason;
    private int selected = 0;
    private LinearLayout sheet;
    private TextView button, footer;
    private final FrameLayout[] cards = new FrameLayout[PLANS.length];
    private final TextView[] names = new TextView[PLANS.length];
    private final TextView[] values = new TextView[PLANS.length];
    private final TextView[] units = new TextView[PLANS.length];
    private final CheckMark[] checks = new CheckMark[PLANS.length];
    private TextView summaryPlan, summaryPrice;
    private LinearLayout summaryRow;
    private int dp(float value) {
        return (int)(getResources().getDisplayMetrics().density * value + .5f);
    }
    private TextView text(String value, float size, int color, boolean bold) {
        TextView t = new TextView(getContext());
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(1), 1f);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return t;
    }
    private GradientDrawable bg(int color, float radius, int border, float stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (stroke > 0) d.setStroke(Math.max(1, dp(stroke)), border);
        return d;
    }
    private RippleDrawable ripple(int fill, float radius, int strokeColor, float border) {
        GradientDrawable shape = bg(fill, radius, strokeColor, border);
        return new RippleDrawable(ColorStateList.valueOf(colors.light ? 0x1f167b9c : 0x227fdaef), shape, bg(Color.WHITE, radius, 0, 0));
    }
    private LinearLayout vertical() {
        LinearLayout l = new LinearLayout(getContext());
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    private LinearLayout horizontal() {
        LinearLayout l = new LinearLayout(getContext());
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    private LinearLayout.LayoutParams lp(int width, int height, int top, int bottom) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(width, height);
        l.topMargin = dp(top); l.bottomMargin = dp(bottom);
        return l;
    }
    private void render() {
        if (sheet != null) sheet.animate().cancel();
        if (summaryRow != null) summaryRow.animate().cancel();
        removeAllViews();
        setBackgroundColor(colors.background);
        showAccessScreen();
    }

    private void showAccessScreen() {
        // Dedicated local access route: no overlay, no scrim, no hidden protected Home.
        sheet = vertical();
        sheet.setBackgroundColor(colors.background);
        int screenHeightDp = getResources().getConfiguration().screenHeightDp;
        boolean compact = screenHeightDp < 700;
        float fontScale = getResources().getConfiguration().fontScale;
        // In a very short viewport or extremely large text, let the whole
        // content (including the summary and its action) scroll as one.
        // This prevents a fixed footer from squeezing the choices offscreen.
        boolean wholePageScroll = screenHeightDp < 500 ||
                (screenHeightDp < 700 && fontScale >= 1.8f);
        int columns = fontScale >= 1.6f || (fontScale >= 1.4f && getResources().getConfiguration().screenWidthDp < 340) ? 1 : 2;
        boolean distributeSpace = !compact && columns == 2 && !wholePageScroll;
        boolean normalCompact = compact && columns == 2 && fontScale <= 1.15f;
        int cardHeight = normalCompact ? presentation.compactCardHeightDp : compact || columns == 1 ? 85 : presentation.normalCardHeightDp;
        int horizontalPadding = getResources().getConfiguration().screenWidthDp < 360 ? 16 : 21;
        sheet.setPadding(dp(horizontalPadding), dp(compact ? 16 : 23), dp(horizontalPadding), dp(15));
        FrameLayout.LayoutParams screenParams = new FrameLayout.LayoutParams(
                getWidth() > 0 ? Math.min(getWidth(), dp(presentation.maxWidthDp)) : MATCH, MATCH, Gravity.CENTER);
        addView(sheet, screenParams);
        if (android.os.Build.VERSION.SDK_INT >= 28) sheet.setAccessibilityPaneTitle(str(R.string.commercial_access_pane));

        // Header and cards scroll, while the summary/action stay together.
        // For extreme sizes that block joins the scroll so all controls remain reachable.
        ScrollView scroll = new ScrollView(getContext());
        scroll.setFillViewport(distributeSpace);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.setVerticalScrollBarEnabled(false);
        sheet.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        LinearLayout body = vertical();
        scroll.addView(body, new ScrollView.LayoutParams(MATCH, WRAP));
        LinearLayout brand = horizontal();
        LogoMark mark = new LogoMark();
        brand.addView(mark, new LinearLayout.LayoutParams(dp(29), dp(29)));
        TextView wordmark = text("GUARLY", 13, colors.accent, true);
        wordmark.setLetterSpacing(.17f);
        LinearLayout.LayoutParams wordmarkParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        wordmarkParams.setMarginStart(dp(9));
        brand.addView(wordmark, wordmarkParams);
        body.addView(brand, lp(MATCH, WRAP, 0, compact ? 23 : 38));

        boolean expired = reason == Reason.PLAN_EXPIRED;
        LinearLayout labelLine = horizontal();
        ClockMark clock = new ClockMark();
        clock.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        labelLine.addView(clock, new LinearLayout.LayoutParams(dp(14), dp(14)));
        TextView label = text(str(expired ? R.string.commercial_access_plan_ended :
                R.string.commercial_access_trial_ended), 10, colors.accent, true);
        label.setLetterSpacing(.15f);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        labelParams.setMarginStart(dp(7));
        labelLine.addView(label, labelParams);
        body.addView(labelLine, lp(MATCH, WRAP, 0, 10));

        TextView title = text(str(expired ? R.string.commercial_access_renew : R.string.commercial_access_continue), 29, colors.text, true);
        title.setLetterSpacing(-.032f);
        body.addView(title, lp(MATCH, WRAP, 0, 10));
        int subtitleRes = expired ? R.string.commercial_access_plan_ended_detail :
                R.string.commercial_access_trial_ended_detail;
        TextView subtitle = text(str(subtitleRes), 15, colors.muted, false);
        body.addView(subtitle, lp(MATCH, WRAP, 0, compact ? 18 : 28));
        // Divide any unused height gently between the title/grid and grid/footer.
        // This has zero effect when the content is naturally taller.
        if (distributeSpace) body.addView(new Space(getContext()), new LinearLayout.LayoutParams(MATCH, 0, 1f));
        body.addView(text(str(R.string.commercial_access_choose_duration), 14, colors.text, true), lp(MATCH, WRAP, 0, 12));

        int rowCount = (PLANS.length + columns - 1) / columns;
        for (int rowIndex = 0; rowIndex < rowCount; rowIndex++) {
            LinearLayout row = horizontal();
            row.setBaselineAligned(false);
            row.setGravity(Gravity.TOP);
            for (int col = 0; col < columns; col++) {
                final int idx = rowIndex * columns + col;
                if (idx >= PLANS.length) break;
                Plan p = PLANS[idx];
                FrameLayout card = new FrameLayout(getContext());
                card.setMinimumHeight(dp(cardHeight));
                card.setFocusable(true);
                card.setClickable(true);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { select(idx, true); }
                });
                card.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                    @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(host, info);
                        info.setClassName("android.widget.RadioButton");
                        info.setCheckable(true);
                        info.setChecked(idx == selected);
                    }
                });
                card.setContentDescription(str(R.string.commercial_access_plan_description, p.name, duration(p), p.price));
                LinearLayout inner = vertical();
                inner.setPadding(dp(13), dp(normalCompact ? 8 : compact ? 9 : 12), dp(13), dp(normalCompact ? 8 : compact ? 9 : 12));
                inner.setMinimumHeight(dp(cardHeight));
                inner.setGravity(Gravity.CENTER_VERTICAL);
                inner.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                card.addView(inner, new FrameLayout.LayoutParams(MATCH, WRAP));

                TextView name = text(p.name.toUpperCase(java.util.Locale.ROOT), 11, colors.muted, true);
                name.setLetterSpacing(.035f);
                // Reserve trailing space for the check so labels never overlap.
                LinearLayout.LayoutParams nameParams = lp(MATCH, WRAP, 0, normalCompact ? 5 : 7);
                nameParams.setMarginEnd(dp(19));
                inner.addView(name, nameParams);

                LinearLayout duration = horizontal();
                duration.setGravity(Gravity.BOTTOM);
                duration.setBaselineAligned(false);
                TextView value = text(Integer.toString(p.days), 31, colors.text, true);
                value.setLetterSpacing(-.02f);
                duration.addView(value, new LinearLayout.LayoutParams(WRAP, WRAP));
                TextView unit = text(dayUnit(p), 14, colors.muted, false);
                LinearLayout.LayoutParams unitParams = new LinearLayout.LayoutParams(WRAP, WRAP);
                unitParams.bottomMargin = dp(2);
                unitParams.setMarginStart(dp(4));
                duration.addView(unit, unitParams);
                inner.addView(duration, lp(MATCH, WRAP, 0, 0));

                CheckMark check = new CheckMark();
                check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                FrameLayout.LayoutParams checkParams = new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.TOP | Gravity.END);
                checkParams.topMargin = dp(12);
                checkParams.setMarginEnd(dp(12));
                card.addView(check, checkParams);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, WRAP, 1);
                if (columns == 2) {
                    if (col == 0) params.setMarginEnd(dp(4));
                    else params.setMarginStart(dp(4));
                }
                row.addView(card, params);
                cards[idx] = card; names[idx] = name; values[idx] = value; units[idx] = unit; checks[idx] = check;
            }
            body.addView(row, lp(MATCH, WRAP, 0, rowIndex == rowCount-1 ? 19 : 9));
        }
        if (distributeSpace) body.addView(new Space(getContext()), new LinearLayout.LayoutParams(MATCH, 0, 1f));

        LinearLayout action = vertical();
        action.setPadding(0, dp(8), 0, 0);
        (wholePageScroll ? body : sheet).addView(action, lp(MATCH, WRAP, 0, 0));
        View topRule = new View(getContext());
        topRule.setBackgroundColor(colors.line);
        action.addView(topRule, lp(MATCH, dp(1), 0, 13));

        summaryRow = horizontal();
        summaryRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView infinity = text("∞", 22, colors.accent, true);
        // Decorative symbol in a fixed 37dp box; the accessible label beside it remains scalable.
        infinity.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 22f);
        infinity.setGravity(Gravity.CENTER);
        infinity.setBackground(bg(colors.soft, 10, 0, 0));
        infinity.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        summaryRow.addView(infinity, new LinearLayout.LayoutParams(dp(37), dp(37)));
        LinearLayout summaryDetails = vertical();
        LinearLayout.LayoutParams detailsParams = new LinearLayout.LayoutParams(0, WRAP, 1);
        detailsParams.setMarginStart(dp(11));
        detailsParams.setMarginEnd(dp(6));
        summaryRow.addView(summaryDetails, detailsParams);
        summaryDetails.addView(text(str(R.string.commercial_access_unlimited), 13, colors.text, true), lp(MATCH, WRAP, 0, 4));
        summaryPlan = text("", 12, colors.muted, false);
        summaryDetails.addView(summaryPlan, lp(MATCH, WRAP, 0, 0));
        LinearLayout priceBox = vertical();
        priceBox.setGravity(Gravity.END);
        summaryPrice = text("", 24, colors.text, true);
        summaryPrice.setLetterSpacing(-.02f);
        summaryPrice.setGravity(Gravity.END);
        priceBox.addView(summaryPrice, lp(WRAP, WRAP, 0, 4));
        TextView priceHint = text(str(R.string.commercial_access_price), 11, colors.muted, false);
        priceBox.addView(priceHint, lp(WRAP, WRAP, 0, 0));
        summaryRow.addView(priceBox, new LinearLayout.LayoutParams(WRAP, WRAP));
        action.addView(summaryRow, lp(MATCH, WRAP, 0, 13));
        View bottomRule = new View(getContext());
        bottomRule.setBackgroundColor(colors.line);
        action.addView(bottomRule, lp(MATCH, dp(1), 0, 14));
        button = text(str(R.string.commercial_access_discord) + "  ↗", 16, colors.primaryInk, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(12), dp(13), dp(12), dp(13));
        button.setMinHeight(dp(presentation.buttonHeightDp));
        button.setBackground(ripple(colors.primary, presentation.buttonRadiusDp, 0, 0));
        button.setFocusable(true);
        button.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
        button.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openDiscord(); }
        });
        action.addView(button, lp(MATCH, WRAP, 0, 8));
        footer = text(str(R.string.commercial_access_discord_detail), 12, colors.faint, false);
        footer.setGravity(Gravity.CENTER);
        action.addView(footer, lp(MATCH, WRAP, 0, 0));
        select(selected, false);

        sheet.setTranslationY(dp(12));
        sheet.setAlpha(.8f);
        sheet.animate().translationY(0).alpha(1f).setInterpolator(new DecelerateInterpolator()).setDuration(presentation.entranceMs).start();
    }

    private void select(int plan, boolean animate) {
        int previous = selected;
        selected = plan;
        for (int i=0; i<cards.length; i++) {
            if (cards[i]==null) continue;
            boolean checked = i==selected;
            cards[i].setSelected(checked);
            cards[i].setBackground(ripple(checked ? colors.selected : colors.card, presentation.cardRadiusDp, checked ? colors.accent : colors.line, checked ? 1.5f : 1));
            names[i].setTextColor(checked ? colors.accent : colors.muted);
            values[i].setTextColor(checked ? colors.accent : colors.text);
            units[i].setTextColor(checked ? colors.accent : colors.muted);
            checks[i].setVisibility(checked ? View.VISIBLE : View.INVISIBLE);
        }
        Plan chosen = PLANS[selected];
        if (summaryPlan != null) summaryPlan.setText(str(R.string.commercial_access_plan_summary, chosen.name, duration(chosen)));
        if (summaryPrice != null) summaryPrice.setText(chosen.price);
        // Small native opacity transition: values are synchronously updated before animation.
        if (animate && previous != selected && summaryRow != null) {
            summaryRow.animate().cancel();
            summaryRow.setAlpha(.74f);
            summaryRow.animate().alpha(1f).setDuration(presentation.selectionMs).setInterpolator(new DecelerateInterpolator()).start();
            cards[selected].announceForAccessibility(str(R.string.commercial_access_plan_selected, chosen.name, chosen.price));
        }
        if (footer != null) {
            footer.setText(str(R.string.commercial_access_discord_detail));
            footer.setTextColor(colors.faint);
        }
        if (button != null) button.setContentDescription(str(R.string.commercial_access_discord));
        if (animate && previous != plan) onPlanSelected.accept(plan);
    }
    private void openDiscord() {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(DISCORD_URL));
        try {
            dispatcher.launch(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            String message = str(R.string.commercial_access_discord_failed);
            footer.setText(message);
            footer.setTextColor(colors.accent);
            footer.announceForAccessibility(message);
            return;
        }
        onPurchaseOpening.run();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (sheet == null) return;
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) sheet.getLayoutParams();
        int width = Math.min(w, dp(presentation.maxWidthDp));
        if (width > 0 && params.width != width) {
            params.width = width;
            sheet.setLayoutParams(params);
        }
    }

    @Override protected void onDetachedFromWindow() {
        if (sheet != null) {
            sheet.animate().cancel();
            sheet.setTranslationY(0f);
            sheet.setAlpha(1f);
        }
        if (summaryRow != null) {
            summaryRow.animate().cancel();
            summaryRow.setAlpha(1f);
        }
        super.onDetachedFromWindow();
    }

    private final class CheckMark extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        CheckMark() { super(CommercialAccessView.this.getContext()); }
        @Override protected void onDraw(Canvas c) {
            float w=getWidth(), h=getHeight();
            paint.setColor(colors.primary);
            paint.setStyle(Paint.Style.FILL);
            c.drawRoundRect(0, 0, w, h, dp(6), dp(6), paint);
            paint.setColor(colors.primaryInk);
            paint.setStrokeWidth(dp(2));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(w*.29f,h*.52f,w*.45f,h*.68f,paint);
            c.drawLine(w*.45f,h*.68f,w*.73f,h*.34f,paint);
        }
    }
    private final class ClockMark extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ClockMark() { super(CommercialAccessView.this.getContext()); }
        @Override protected void onDraw(Canvas c) {
            float w=getWidth(), h=getHeight();
            paint.setColor(colors.accent);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.25f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            c.drawCircle(w*.5f,h*.5f,Math.min(w,h)*.38f,paint);
            c.drawLine(w*.5f,h*.27f,w*.5f,h*.5f,paint);
            c.drawLine(w*.5f,h*.5f,w*.69f,h*.6f,paint);
        }
    }

    private final class LogoMark extends View {
        private final Drawable mark;
        LogoMark() {
            super(CommercialAccessView.this.getContext());
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            // Share the exact installed Guarly mark; do not duplicate its path.
            mark = Objects.requireNonNull(getContext().getDrawable(R.drawable.ic_zayon_mark)).mutate();
            mark.setTint(colors.accent);
        }
        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            int size = Math.min(w, h);
            int left = (w-size)/2;
            int top = (h-size)/2;
            mark.setBounds(left, top, left+size, top+size);
        }
        @Override protected void onDraw(Canvas canvas) {
            if (mark != null) mark.draw(canvas);
        }
    }

}
