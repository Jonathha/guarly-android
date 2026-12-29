package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewGroup;
import androidx.core.graphics.Insets;
import androidx.core.view.WindowInsetsCompat;
import com.example.R;
import io.github.muntashirakon.adb.AdbStream;

public final /* synthetic */ class b4 implements ShellLineCallback, FloatTweenCallback {
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;
    public final /* synthetic */ Object j;

    public /* synthetic */ b4(Object obj, int i, Object obj2) {
        this.h = i;
        this.i = obj;
        this.j = obj2;
    }

    @Override // defpackage.ShellLineCallback
    public void b(String str) {
        ShellLineCallback bc1Var = (ShellLineCallback) this.i;
        AdbStream adbStream = (AdbStream) this.j;
        int iIndexOf = str.indexOf("__ZEC__");
        if (iIndexOf < 0) {
            bc1Var.b(str);
            return;
        }
        if (iIndexOf > 0) {
            bc1Var.b(str.substring(0, iIndexOf));
        }
        try {
            adbStream.close();
        } catch (Exception unused) {
        }
    }



    @Override // defpackage.FloatTweenCallback
    public void h(float f) {
    }
}
