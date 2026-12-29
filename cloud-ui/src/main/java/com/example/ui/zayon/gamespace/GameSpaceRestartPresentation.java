package com.example.ui.zayon.gamespace;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import com.example.ui.zayon.AnimInterpolators;

final class GameSpaceRestartPresentation {
    private GameSpaceRestartPresentation() {}

    static View inflate(CloudGameSpaceScreen screen, ViewGroup root, String label) {
        View dialog=screen.getLayoutInflater().inflate(com.example.guarly.cloud.resources.R.layout.gs_restart,root,false);
        ((TextView)dialog.findViewById(com.example.guarly.cloud.resources.R.id.rs_body)).setText(screen.getString(com.example.guarly.cloud.resources.R.string.gs_rs_body,label));
        return dialog;
    }

    static void show(ViewGroup root, View dialog) {
        dialog.setAlpha(0.0f);
        root.addView(dialog);
        dialog.animate().alpha(1.0f).setDuration(150L).setInterpolator(AnimInterpolators.h).start();
    }

    static void remove(CloudGameSpaceScreen screen, View view) {
        view.animate().cancel();
        ViewGroup viewGroup = (ViewGroup) screen.J0.getParent();
        if (viewGroup != null) {
            viewGroup.removeView(screen.J0);
        }
    }
}
