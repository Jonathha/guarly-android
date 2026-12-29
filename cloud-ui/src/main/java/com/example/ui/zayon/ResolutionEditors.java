package com.example.ui.zayon;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.InputFilter;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

final class ResolutionEditors {
    static void dismissKeyboardAndClearFocus(OverlayResolutionView panel) {
        panel.pendingFocusEditText = null;
        View focused = panel.findFocus();
        InputMethodManager imm =
                (InputMethodManager) panel.getContext().getSystemService("input_method");
        if (imm != null && panel.getWindowToken() != null) {
            imm.hideSoftInputFromWindow(panel.getWindowToken(), 0);
        }
        if (focused != null) {
            focused.clearFocus();
        }
        panel.bridge.b(false);
    }

    static void styleEditText(OverlayResolutionView panel, EditText editText) {
        editText.setTextSize(0, panel.uiScale * 22.0f);
        if (Build.VERSION.SDK_INT >= 29) {
            GradientDrawable cursor = new GradientDrawable();
            cursor.setColor(panel.colorText);
            cursor.setSize(Math.max(1, Math.round(panel.uiScale)),
                    Math.round(panel.uiScale * 22.0f));
            editText.setTextCursorDrawable(cursor);
        }
    }

    static void syncEditTextsFromState(OverlayResolutionView panel) {
        panel.isUpdatingEditTexts = true;
        OverlayResolutionView.setEditTextNumber(panel.widthEditText, panel.targetWidth);
        OverlayResolutionView.setEditTextNumber(panel.heightEditText, panel.targetHeight);
        OverlayResolutionView.setEditTextNumber(panel.dpiEditText,
                panel.getEffectiveDpi());
        panel.isUpdatingEditTexts = false;
    }

    static EditText createNumericEditText(OverlayResolutionView panel, int maxLength) {
        EditText editText = new EditText(panel.getContext());
        editText.setBackground(null);
        editText.setPadding(0, 0, 0, 0);
        editText.setIncludeFontPadding(false);
        editText.setSingleLine(true);
        editText.setGravity(8388629);
        editText.setTypeface(panel.theme.p);
        editText.setTextColor(panel.colorText);
        editText.setHighlightColor(panel.colorAccent35);
        Context context = panel.getContext();
        if ((context instanceof HueShiftContextWrapper)
                && Build.VERSION.SDK_INT >= 29) {
            Drawable handle = editText.getTextSelectHandle();
            Drawable handleLeft = editText.getTextSelectHandleLeft();
            Drawable handleRight = editText.getTextSelectHandleRight();
            int accent = panel.colorAccent;
            if (handle != null) {
                Drawable mutated = handle.mutate();
                mutated.setTint(accent);
                editText.setTextSelectHandle(mutated);
            }
            if (handleLeft != null) {
                Drawable mutatedLeft = handleLeft.mutate();
                mutatedLeft.setTint(accent);
                editText.setTextSelectHandleLeft(mutatedLeft);
            }
            if (handleRight != null) {
                Drawable mutatedRight = handleRight.mutate();
                mutatedRight.setTint(accent);
                editText.setTextSelectHandleRight(mutatedRight);
            }
        }
        panel.styleEditText(editText);
        editText.setInputType(2);
        editText.setImeOptions(301989894);
        editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
        editText.setOnEditorActionListener(new OverlayEditorActionListener(2, panel));
        editText.setOnTouchListener(new MergedTouchListener(3, panel));
        return editText;
    }

    static float[] computeEditTextBounds(OverlayResolutionView panel,
            View child, int height) {
        float leftPad;
        float top;
        float width;
        String unit;
        float scale = panel.uiScale;
        float topBase = pj.b(scale, 528.0f, height, 2.0f);
        float leftBase = scale * 420.0f;
        float x = 34.0f;
        if (child == panel.dpiEditText) {
            top = 354.75f;
            width = 334.22223f;
            leftPad = 48.0f;
            unit = "dpi";
        } else {
            EditText widthEdit = panel.widthEditText;
            x = child != widthEdit ? 398.0f : 34.0f;
            leftPad = (panel.dimensionLabelPaint.measureText(child == widthEdit
                    ? panel.widthLabelText
                            : panel.heightLabelText) / panel.uiScale) + 18.0f + 10.0f;
            top = 226.45f;
            width = 296.0f;
            unit = "px";
        }
        float unitWidth = panel.unitTextPaint.measureText(unit);
        float scale2 = panel.uiScale;
        return new float[]{
            ((leftPad + x) * scale2) + leftBase,
            (top * scale2) + topBase,
            ((x + (((width - 18.0f) - (unitWidth / scale2)) - 10.0f)) * scale2) + leftBase,
            ((top + 58.0f) * scale2) + topBase
        };
    }
}
