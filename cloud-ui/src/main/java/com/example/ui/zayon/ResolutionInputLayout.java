package com.example.ui.zayon;

import android.text.Editable;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

final class ResolutionInputLayout {
    static void applyEditTextAlphaAndOffset(EditText editText,
            float alpha, float translationX) {
        if (Math.abs(editText.getAlpha() - alpha) > 0.001f) {
            editText.setAlpha(alpha);
        }
        if (Math.abs(editText.getTranslationX() - translationX) > 0.5f) {
            editText.setTranslationX(translationX);
        }
        int visibility = alpha <= 0.001f ? 4 : 0;
        if (editText.getVisibility() != visibility) {
            editText.setVisibility(visibility);
        }
    }

    static void setEditTextNumber(EditText editText, int value) {
        String text = String.valueOf(value);
        if (text.contentEquals(editText.getText())) {
            return;
        }
        editText.setText(text);
        if (editText.hasFocus()) {
            editText.setSelection(text.length());
        }
    }

    static void afterChange(OverlayResolutionView panel,
            int fieldIndex, Editable editable) {
        if (panel.isUpdatingEditTexts) {
            return;
        }
        int parsed = 0;
        try {
            parsed = Math.max(0, Integer.parseInt(editable.toString().trim()));
        } catch (NumberFormatException unused) {
        }
        if (fieldIndex == 0) {
            panel.targetWidth = parsed;
            panel.startPresetSelectionTween(0);
            panel.selectedPresetIndex = 0;
        } else if (fieldIndex == 1) {
            panel.targetHeight = parsed;
            panel.startPresetSelectionTween(0);
            panel.selectedPresetIndex = 0;
        } else {
            if (panel.autoDpiEnabled) {
                return;
            }
            int clamped = Math.min(800, parsed);
            panel.manualDpi = clamped;
            panel.startPresetSelectionTween(0);
            panel.selectedPresetIndex = 0;
            if (clamped != parsed) {
                panel.isUpdatingEditTexts = true;
                editable.replace(0, editable.length(), String.valueOf(clamped));
                panel.isUpdatingEditTexts = false;
            }
        }
        if (fieldIndex != 2 && panel.autoDpiEnabled) {
            panel.isUpdatingEditTexts = true;
            OverlayResolutionView.setEditTextNumber(panel.dpiEditText,
                    panel.getEffectiveDpi());
            panel.isUpdatingEditTexts = false;
        }
        panel.onResolutionInputChanged();
    }

    static void onLayout(
            OverlayResolutionView panel,
            boolean changed,
            int left,
            int top,
            int right,
            int bottom) {
        for (int i = 0; i < panel.getChildCount(); i++) {
            View child = panel.getChildAt(i);
            float[] bounds = panel.computeEditTextBounds(child, bottom - top);
            int childLeft = Math.round(bounds[0]);
            int childTop = Math.round(bounds[1]);
            child.layout(childLeft, childTop, child.getMeasuredWidth()
                    + childLeft, child.getMeasuredHeight() + childTop);
        }
    }

    static void measureChildren(OverlayResolutionView panel, int measuredHeight) {
        for (int i = 0; i < panel.getChildCount(); i++) {
            View child = panel.getChildAt(i);
            float[] bounds = panel.computeEditTextBounds(child, measuredHeight);
            child.measure(
                View.MeasureSpec.makeMeasureSpec(Math.max(0,
                Math.round(bounds[2] - bounds[0])), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(Math.max(0,
                Math.round(bounds[3] - bounds[1])), View.MeasureSpec.EXACTLY)
            );
        }
    }

    static void focus(OverlayResolutionView panel, boolean hasWindowFocus) {
        EditText pending;
        if (!hasWindowFocus || (pending = panel.pendingFocusEditText) == null) {
            return;
        }
        panel.pendingFocusEditText = null;
        // The keyboard request may outlive the editor's focus or state transition.
        panel.post(() -> {
            if (panel.isClosing || panel.screenMode != 0
                    || !panel.isAttachedToWindow()
                    || !pending.isEnabled() || panel.bridge.a.T0 != panel
                            || !panel.hasWindowFocus()) return;
            pending.requestFocus();
            InputMethodManager manager =
                    (InputMethodManager) panel.getContext().getSystemService("input_method");
            if (manager != null) manager.showSoftInput(pending, 0);
        });
    }
}
