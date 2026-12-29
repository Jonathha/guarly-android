package com.example.cloud.ui;

import android.os.Bundle;
import com.example.ui.zayon.gamespace.GameSpaceActivity;

/** Stable presentation contract. Authorization, billing, launch and Android
 * lifecycle ownership remain in the APK host. */
public interface CloudGameSpaceEntry {
    void create(GameSpaceActivity activity, Bundle state);
    void resumed();
    void configurationChanged(android.content.res.Configuration config);
    void paused();
    void stopped();
    void destroyed();
    void save(Bundle state);
    boolean back();
    void showRestartChoice(String packageName);
    void refreshBalance();
    void requestSelectedLaunch();
    void setStartEnabled(boolean enabled);
    void showNotice(String kind, int color, String text);
    void capabilities(boolean available, com.example.ui.zayon.GfxDeviceCapabilities capabilities);
}
