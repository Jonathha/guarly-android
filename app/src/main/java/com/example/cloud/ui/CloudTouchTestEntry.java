package com.example.cloud.ui;

import androidx.activity.ComponentActivity;

/** Native Activity lifecycle boundary for the pinned cloud touch-test feature. */
public interface CloudTouchTestEntry {
    void create(ComponentActivity host);
    void resume();
    void pause();
    void dispose();
}
