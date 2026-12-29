package com.example.cloud.ui;

import android.app.Activity;
import android.view.View;

/** Stable JVM boundary between the installed bootstrap and its verified UI dex generation. */
public interface CloudUiEntry {
    View createView(Activity host, CloudUiReadyCallback onFirstHomeDraw);
    void update(boolean remoteConfirmed);
    void dispose();
}
