package com.example.ui.zayon.gamespace;

import android.view.View;

final class GameSpaceScreenMotion {
    private GameSpaceScreenMotion() {}

    static void revealBars(CloudGameSpaceScreen screen) {
        for (View bar : new View[]{screen.I, screen.J}) {
            bar.setAlpha(0f);
            bar.setTranslationY(6f * screen.G);
            bar.animate().alpha(1f).translationY(0f).setDuration(180L).start();
        }
    }

    static void revealCards(CloudGameSpaceScreen screen) {
        screen.M.setAlpha(0f);
        screen.M.setTranslationY(10f * screen.G);
        screen.M.animate().alpha(1f).translationY(0f).setDuration(230L).start();
    }
}
