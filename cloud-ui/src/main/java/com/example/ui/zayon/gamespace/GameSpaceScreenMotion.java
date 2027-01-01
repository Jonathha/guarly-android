package com.example.ui.zayon.gamespace;

import android.view.View;

final class GameSpaceScreenMotion {
    private GameSpaceScreenMotion() {}

    static void revealBars(View rail, View dock, float density) {
        for (View bar : new View[]{rail, dock}) {
            bar.setAlpha(0f);
            bar.setTranslationY(6f * density);
            bar.animate().alpha(1f).translationY(0f).setDuration(180L).start();
        }
    }

    static void revealCards(View cards, float density) {
        cards.setAlpha(0f);
        cards.setTranslationY(10f * density);
        cards.animate().alpha(1f).translationY(0f).setDuration(230L).start();
    }
}
