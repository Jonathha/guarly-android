package com.example.cloud.ui;

import android.view.View;
import android.content.res.Configuration;
import java.util.function.Consumer;

/** Only lifecycle signals cross the verified module boundary, never controller drawing state. */
public interface CloudOverlaySession {
    default void trimVisualCache() {}
    void start(Consumer<View> attached);
    boolean isVisible();
    void configurationChanged(Configuration configuration);
    void close(boolean relaunch);
}
