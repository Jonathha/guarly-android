package com.example.cloud.ui;

import android.app.Activity;
import androidx.activity.ComponentActivity;

/** Only the presentation boundary. Credit/session operations are still performed by the installed host. */
public interface CloudWalletEntry {
    void show(ComponentActivity activity);
    void dismiss(ComponentActivity activity);
    void showLow(Activity activity, int balance, int cost, int maximum,
                 String action, String done, Runnable onDone);
}
