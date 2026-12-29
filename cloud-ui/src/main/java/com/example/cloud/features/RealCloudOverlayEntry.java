package com.example.cloud.features;

import com.example.cloud.ui.CloudOverlayEntry;
import com.example.cloud.ui.CloudOverlaySession;
import com.example.ui.zayon.OverlayPanelController;
import com.zayon.optimize.overlay.OverlayService;
import android.view.WindowManager;
import java.util.function.Consumer;

public final class RealCloudOverlayEntry implements CloudOverlayEntry {
    @Override public CloudOverlaySession create(OverlayService service, WindowManager windows, String packageName, Consumer<String> stop, long requestedAt) {
        return new OverlayPanelController(service, windows, packageName, stop, requestedAt);
    }
}
