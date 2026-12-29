package com.example.ui.zayon;

import android.view.KeyEvent;
import android.widget.TextView;

public final /* synthetic */ class OverlayEditorActionListener implements TextView.OnEditorActionListener {
    public final /* synthetic */ int a;
    public final /* synthetic */ Object b;

    public /* synthetic */ OverlayEditorActionListener(int i, Object obj) {
        this.a = i;
        this.b = obj;
    }

    @Override // android.widget.TextView.OnEditorActionListener
    public final boolean onEditorAction(TextView textView, int i, KeyEvent keyEvent) {
        int i2 = this.a;
        Object obj = this.b;
        switch (i2) {
            case 2:
                ((OverlayResolutionView) obj).dismissKeyboardAndClearFocus();
                return true;
            default:
                return false;
        }
    }
}
