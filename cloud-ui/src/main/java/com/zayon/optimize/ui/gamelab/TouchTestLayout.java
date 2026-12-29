package com.zayon.optimize.ui.gamelab;

import android.content.Context;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import androidx.core.content.res.ResourcesCompat;
import com.example.guarly.cloud.resources.R;
import com.example.ui.zayon.ZyBox;
import com.example.ui.zayon.ZyTextView;

/**
 * Original touch-test hierarchy moved out of the installed APK. Uses the same
 * reusable host widgets, IDs, fonts, theme palette and exact layout dimensions;
 * the screen's structure and presentation now live with its cloud controller.
 */
final class TouchTestLayout {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private final Context c;

    private TouchTestLayout(Context context) { c = context; }

    static View create(Context context) { return new TouchTestLayout(context).build(); }

    private int dp(float value) {
        return Math.round(c.getResources().getDisplayMetrics().density * value);
    }
    private int color(int id) { return c.getColor(id); }
    private int size(int value) { return value < 0 ? value : dp(value); }

    private FrameLayout.LayoutParams frame(int width, int height) {
        return new FrameLayout.LayoutParams(size(width), size(height));
    }
    private FrameLayout.LayoutParams frame(int width, int height, int gravity) {
        return new FrameLayout.LayoutParams(size(width), size(height), gravity);
    }
    private LinearLayout.LayoutParams linear(int width, int height) {
        return new LinearLayout.LayoutParams(size(width), size(height));
    }
    private LinearLayout.LayoutParams weighted(int width, int height, float weight) {
        return new LinearLayout.LayoutParams(size(width), size(height), weight);
    }

    private void pad(View view, int start, int top, int end, int bottom) {
        view.setPaddingRelative(dp(start), dp(top), dp(end), dp(bottom));
    }
    private LinearLayout row(int gravity) {
        LinearLayout view = new LinearLayout(c);
        view.setOrientation(LinearLayout.HORIZONTAL);
        if (gravity != 0) view.setGravity(gravity);
        return view;
    }
    private LinearLayout column(int gravity) {
        LinearLayout view = new LinearLayout(c);
        view.setOrientation(LinearLayout.VERTICAL);
        if (gravity != 0) view.setGravity(gravity);
        return view;
    }
    private ZyBox box(int id, int bg, int border, float radius, boolean pill, float borderDp) {
        // This is the original widget's own programmatic factory: its radius,
        // pill and stroke are converted using the same density as its XML attrs.
        ZyBox view = ZyBox.c(c, radius, pill, borderDp);
        if (id != 0) view.setId(id);
        if (bg != 0) view.setBg(color(bg));
        if (border != 0) view.setBorderColor(color(border));
        return view;
    }
    private ZyTextView text(int id, float sp, int textColor, int font, int label, boolean oneLine) {
        ZyTextView view = new ZyTextView(c);
        if (id != 0) view.setId(id);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (textColor != 0) view.setTextColor(color(textColor));
        view.setTypeface(ResourcesCompat.getFont(c, font));
        if (label != 0) view.setText(label);
        if (oneLine) view.setSingleLine(true);
        return view;
    }
    private ImageView image(int id, int drawable, int tint) {
        ImageView view = new ImageView(c);
        if (id != 0) view.setId(id);
        if (drawable != 0) view.setImageResource(drawable);
        if (tint != 0) view.setImageTintList(ColorStateList.valueOf(color(tint)));
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    private FrameLayout build() {
        FrameLayout root = new FrameLayout(c);
        root.setId(R.id.tt_root);
        root.setBackgroundColor(color(R.color.zy_gl_test_bg));

        TouchTestView area = new TouchTestView(c, null);
        area.setId(R.id.tt_area);
        root.addView(area, frame(MATCH, MATCH));

        LinearLayout header = row(Gravity.CENTER_VERTICAL);
        header.setId(R.id.tt_header);
        pad(header, 20, 48, 20, 0);
        root.addView(header, frame(MATCH, WRAP));

        ZyBox close = box(R.id.tt_close, R.color.zy_gl_capsule, R.color.zy_white_12, 0, true, 1);
        close.addView(image(0, R.drawable.ic_close, R.color.zy_text_hi), frame(20, 20, Gravity.CENTER));
        header.addView(close, linear(40, 40));

        ZyBox heading = box(0, R.color.zy_gl_capsule, 0, 14, false, 0);
        pad(heading, 12, 6, 12, 6);
        LinearLayout.LayoutParams headingParams = weighted(0, WRAP, 1f);
        headingParams.setMarginStart(dp(12));
        header.addView(heading, headingParams);
        LinearLayout titles = column(0);
        heading.addView(titles, frame(MATCH, WRAP));
        titles.addView(text(R.id.tt_title, 15, R.color.zy_text_hi, R.font.chakra_petch_bold, 0, true),
                linear(WRAP, WRAP));
        titles.addView(text(R.id.tt_hint, 11.5f, R.color.zy_text_mute, R.font.chakra_petch_regular, 0, true),
                linear(WRAP, WRAP));

        ZyBox metricBox = box(0, R.color.zy_gl_capsule, 0, 14, false, 0);
        pad(metricBox, 12, 8, 12, 8);
        LinearLayout.LayoutParams metricParams = linear(WRAP, WRAP);
        metricParams.setMarginStart(dp(12));
        header.addView(metricBox, metricParams);
        ZyTextView metric = text(R.id.tt_metric, 16, R.color.zy_accent, R.font.oxanium_bold, 0, true);
        // Exact original zyHalfLeading=.125 behavior, applied after XML-equivalent text size.
        int halfLeading = Math.round(metric.getTextSize() * .125f);
        metric.setPadding(metric.getPaddingLeft(), metric.getPaddingTop() + halfLeading,
                metric.getPaddingRight(), metric.getPaddingBottom() + halfLeading);
        metricBox.addView(metric, frame(WRAP, WRAP));

        ZyBox done = box(R.id.tt_done, R.color.zy_gl_capsule_90, R.color.zy_accent_45, 0, true, 1);
        pad(done, 29, 0, 29, 0);
        FrameLayout.LayoutParams doneParams = frame(WRAP, 48, Gravity.BOTTOM | Gravity.CENTER);
        doneParams.bottomMargin = dp(40);
        root.addView(done, doneParams);
        LinearLayout doneRow = row(Gravity.CENTER_VERTICAL);
        done.addView(doneRow, frame(WRAP, MATCH));
        doneRow.addView(image(0, R.drawable.ic_done_all, R.color.zy_accent), linear(20, 20));
        ZyTextView doneText = text(0, 14, R.color.zy_text_hi, R.font.chakra_petch_bold, R.string.gl_tt_done, false);
        LinearLayout.LayoutParams doneTextParams = linear(WRAP, WRAP);
        doneTextParams.setMarginStart(dp(8));
        doneRow.addView(doneText, doneTextParams);

        LinearLayout result = column(Gravity.CENTER);
        result.setId(R.id.tt_result);
        result.setBackgroundColor(color(R.color.zy_gl_result_bg));
        result.setVisibility(View.GONE);
        result.setClickable(true);
        result.setAlpha(0f);
        pad(result, 28, 0, 28, 0);
        root.addView(result, frame(MATCH, MATCH));

        FrameLayout ringBox = new FrameLayout(c);
        ringBox.setId(R.id.tt_ring_box);
        result.addView(ringBox, linear(150, 150));
        ScoreRingView ring = new ScoreRingView(c, null);
        ring.setId(R.id.tt_ring);
        ringBox.addView(ring, frame(MATCH, MATCH));
        LinearLayout scoreGroup = column(Gravity.CENTER);
        ringBox.addView(scoreGroup, frame(MATCH, MATCH));
        ZyTextView score = text(R.id.tt_score, 44, R.color.zy_text_hi, R.font.oxanium_bold, 0, false);
        score.setText("0");
        score.setIncludeFontPadding(false);
        scoreGroup.addView(score, linear(WRAP, WRAP));
        ZyTextView scoreLabel = text(0, 10, R.color.zy_text_dim, R.font.chakra_petch_regular,
                R.string.gl_tt_score_label, false);
        scoreLabel.setLetterSpacing(.2f);
        scoreGroup.addView(scoreLabel, linear(WRAP, WRAP));

        ZyBox pill = box(R.id.tt_pill, 0, 0, 0, true, 1);
        pad(pill, 17, 8, 17, 8);
        LinearLayout.LayoutParams pillParams = linear(WRAP, WRAP);
        pillParams.topMargin = dp(16);
        result.addView(pill, pillParams);
        LinearLayout pillRow = row(Gravity.CENTER_VERTICAL);
        pill.addView(pillRow, frame(WRAP, WRAP));
        pillRow.addView(image(R.id.tt_pill_icon, 0, 0), linear(18, 18));
        ZyTextView pillText = text(R.id.tt_pill_text, 15, 0, R.font.chakra_petch_bold, 0, false);
        LinearLayout.LayoutParams pillTextParams = linear(WRAP, WRAP);
        pillTextParams.setMarginStart(dp(6));
        pillRow.addView(pillText, pillTextParams);

        ZyTextView detail = text(R.id.tt_detail, 13, R.color.zy_text_soft, R.font.chakra_petch_regular, 0, false);
        detail.setGravity(Gravity.CENTER);
        detail.setLineSpacing(0f, 1.2f);
        LinearLayout.LayoutParams detailParams = linear(WRAP, WRAP);
        detailParams.topMargin = dp(16);
        result.addView(detail, detailParams);

        LinearLayout actions = row(0);
        LinearLayout.LayoutParams actionsParams = linear(MATCH, 48);
        actionsParams.topMargin = dp(22);
        result.addView(actions, actionsParams);
        ZyBox retry = box(R.id.tt_retry, R.color.zy_white_06, R.color.zy_white_12, 16, false, 1);
        actions.addView(retry, weighted(0, MATCH, 1f));
        retry.addView(actionRow(R.drawable.ic_replay, R.color.zy_text_hi, R.string.gl_tt_retry,
                R.font.chakra_petch_semibold), frame(WRAP, MATCH, Gravity.CENTER));

        ZyBox fix = box(R.id.tt_tofix, R.color.zy_accent_fill, 0, 16, false, 0);
        LinearLayout.LayoutParams fixParams = weighted(0, MATCH, 1f);
        fixParams.setMarginStart(dp(8));
        actions.addView(fix, fixParams);
        fix.addView(actionRow(R.drawable.ic_healing, R.color.zy_on_accent, R.string.gl_tt_to_fix,
                R.font.chakra_petch_bold), frame(WRAP, MATCH, Gravity.CENTER));

        ZyTextView close2 = text(R.id.tt_close2, 13, R.color.zy_text_mute, R.font.chakra_petch_regular,
                R.string.gl_close, false);
        pad(close2, 6, 6, 6, 6);
        LinearLayout.LayoutParams close2Params = linear(WRAP, WRAP);
        close2Params.topMargin = dp(16);
        result.addView(close2, close2Params);
        return root;
    }

    private LinearLayout actionRow(int drawable, int tint, int label, int font) {
        LinearLayout row = row(Gravity.CENTER_VERTICAL);
        row.addView(image(0, drawable, tint), linear(18, 18));
        ZyTextView text = text(0, 14, tint, font, label, false);
        LinearLayout.LayoutParams params = linear(WRAP, WRAP);
        params.setMarginStart(dp(6));
        row.addView(text, params);
        return row;
    }
}
