package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.media.AudioManager;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import com.example.cloud.ui.CloudOverlaySession;
import com.zayon.optimize.overlay.OverlayService;
import java.util.Collections;
import java.util.function.Consumer;

/** Presentation only. Never enter controller startup, sampling or feature dispatch. */
public final class VisualOverlaySession implements CloudOverlaySession {
    private final WindowManager windows;
    private final Runnable stop;
    private final OverlayTheme theme;
    private final gp3 settings;
    private boolean expanded, closed;
    private View shown;
    private boolean powerPressed;

    public VisualOverlaySession(OverlayService service, WindowManager windows, boolean expanded, Runnable stop) {
        this.windows = windows;
        this.expanded = expanded;
        this.stop = stop;
        Context context = OverlayPanelControllerState.visualContext(service);
        theme = new OverlayTheme(context);
        settings = new gp3(context, 9);
    }

    @Override public void start(Consumer<View> attached) {
        if (closed || shown != null) return;
        render();
        attached.accept(shown);
    }

    private void render() {
        Display display = windows.getDefaultDisplay();
        DisplayMetrics metrics = new DisplayMetrics();
        display.getRealMetrics(metrics);
        theme.f = metrics.widthPixels;
        theme.g = metrics.heightPixels;
        theme.e = theme.f / 1280.0f;
        DisplayCutout cutout = display.getCutout();
        OverlayPanelControllerDisplayGeometry.scalePanel(theme, cutout == null ? 0 : cutout.getSafeInsetLeft(),
                cutout == null ? 0 : cutout.getSafeInsetRight());
        WindowManager.LayoutParams bounds = OverlayPanelControllerWindows.visualParams(theme.f, theme.g, expanded);
        View next;
        if (expanded) {
            OverlayPanelView panel = new OverlayPanelView(theme, OverlayPanelContentPresentation.slots(settings),
                    new TouchSensitivityState(), null);
            panel.C = OverlayPanelControllerDisplayGeometry.brightness(theme.a, -1.0f);
            panel.D = OverlayPanelContentPresentation.volumePercent((AudioManager) theme.a.getSystemService(Context.AUDIO_SERVICE));
            panel.n = String.valueOf(Math.round(display.getRefreshRate()));
            panel.j();
            panel.setOnTouchListener((view, event) -> {
                if (closed || shown != view) return true;
                float x = event.getX(), y = event.getY();
                int slot = panel.G.b(x, y);
                boolean power = slot >= 0 && panel.u[slot] == 7;
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        powerPressed = power;
                        break;
                    case MotionEvent.ACTION_UP:
                        if (powerPressed && power) stop.run();
                        else if (!power && (panel.J.a(x, y) || !panel.h(x, y))) toggle(view);
                        powerPressed = false;
                        break;
                    case MotionEvent.ACTION_CANCEL:
                        powerPressed = false;
                        break;
                }
                return true;
            });
            next = panel;
        } else {
            SharedPreferences prefs = (SharedPreferences) settings.i;
            String dock = prefs.getString("ball_dock", "");
            dy2 style = settings.F();
            float size = style.a * 64.0f / 100.0f;
            float x = Math.max(0, Math.min(theme.f / theme.e - size, prefs.getFloat("ball_x", 28)));
            float y = Math.max(-size / 2, Math.min(theme.g / theme.e - size, prefs.getFloat("ball_y", 250)));
            float[] frame = OverlayDockGeometry.dockedFrame(theme, x, y, dock, size, style.b / 100.0f,
                    cutout == null ? Collections.emptyList() : cutout.getBoundingRects());
            ec ball = new ec(theme);
            float scale = OverlayDockGeometry.updateBounds(theme, dock, bounds, frame);
            OverlayDockGeometry.updateShape(ball, frame, scale, bounds.x);
            ball.setAlpha(frame[8]);
            bounds.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            ball.setOnClickListener(this::toggle);
            next = ball;
        }
        if (shown != null) windows.removeViewImmediate(shown);
        powerPressed = false;
        shown = next;
        windows.addView(next, bounds);
    }

    private void toggle(View owner) {
        if (closed || shown != owner) return;
        expanded = !expanded;
        try { render(); }
        catch (RuntimeException | LinkageError failure) { stop.run(); }
    }

    @Override public void configurationChanged(Configuration configuration) {
        if (closed) return;
        com.example.cloud.ui.CloudUiResourceContext.refresh(theme.a, configuration);
        render();
    }

    @Override public boolean isVisible() { return !closed && shown != null; }
    @Override public void trimVisualCache() { OverlayIconBitmapCache.a.clear(); }
    @Override public void close(boolean relaunch) {
        closed = true;
        shown = null; // The host's window tracker detaches the remaining view.
    }
}
