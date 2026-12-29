package com.example.ui.zayon;

import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.guarly.cloud.resources.R;

/** The original per-game graphics tab presentation, split from host library/palette state. */
public final class CloudGfxTabs {
    public Object i, j, k, l;
    public CloudGfxTabs(q20 q20Var, int i, String[] strArr, String[] strArr2, boolean z, int i2, float f, boolean[] zArr, j20 j20Var) {
        this.l = q20Var;
        View view = q20Var.h;
        float f2 = q20Var.d;
        LinearLayout linearLayout = (LinearLayout) view.findViewById(i);
        linearLayout.removeAllViews();
        int length = strArr.length;
        this.i = new ZyBox[length];
        this.j = new TextView[length];
        this.k = zArr != null ? zArr : new boolean[length];
        for (int i3 = 0; i3 < length; i3++) {
            ZyBox zyBoxC = ZyBox.c(linearLayout.getContext(), 8.0f, false, 0.0f);
            LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, Math.round(i2 * f2), 1.0f);
            if (i3 > 0) {
                layoutParams.setMarginStart(Math.round(3.0f * f2));
            }
            LinearLayout linearLayout2 = new LinearLayout(linearLayout.getContext());
            linearLayout2.setOrientation(1);
            linearLayout2.setGravity(17);
            ZyTextView zyTextViewK = q20.k(linearLayout.getContext(), strArr[i3], f, z ? R.font.oxanium_bold : R.font.chakra_petch_semibold);
            linearLayout2.addView(zyTextViewK);
            if (strArr2 != null) {
                ZyTextView zyTextViewK2 = q20.k(linearLayout.getContext(), strArr2[i3], 9.0f, R.font.chakra_petch_regular);
                zyTextViewK2.setLetterSpacing(0.06f);
                zyTextViewK2.setTextColor(q20Var.m0);
                LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
                layoutParams2.topMargin = Math.round(f2);
                linearLayout2.addView(zyTextViewK2, layoutParams2);
            }
            zyBoxC.addView(linearLayout2, new ViewGroup.LayoutParams(-1, -1));
            zyBoxC.setOnClickListener(new p20(this, i3, j20Var, 0));
            linearLayout.addView(zyBoxC, layoutParams);
            ((ZyBox[]) this.i)[i3] = zyBoxC;
            ((TextView[]) this.j)[i3] = zyTextViewK;
        }
        i(-1);
    }

    public void i(int i) {
        int i2;
        ZyBox[] zyBoxArr = (ZyBox[]) this.i;
        q20 q20Var = (q20) this.l;
        boolean[] zArr = (boolean[]) this.k;
        for (int i3 = 0; i3 < zyBoxArr.length; i3++) {
            boolean z = i3 == i && !zArr[i3];
            zyBoxArr[i3].setBg(z ? q20Var.b0 : 0);
            zyBoxArr[i3].setAlpha(zArr[i3] ? 0.4f : 1.0f);
            TextView textView = ((TextView[]) this.j)[i3];
            if (zArr[i3]) {
                i2 = q20Var.f0;
            } else {
                i2 = z ? q20Var.a0 : q20Var.e0;
            }
            textView.setTextColor(i2);
        }
    }
}
