package com.example.cloud.ui;

import com.zayon.optimize.overlay.OverlayService;
import android.view.WindowManager;
import java.util.function.Consumer;

/** Host owns Android service admission and cleanup when the feature is unavailable. */
public interface CloudOverlayEntry {
    CloudOverlaySession create(OverlayService service, WindowManager windows, String packageName, Consumer<String> stop, long requestedAt);
}
