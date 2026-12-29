package com.zayon.optimize.ui.gamelab;

import android.content.Intent;
import android.os.Bundle;
import androidx.activity.ComponentActivity;
import com.example.MainActivity;
import com.example.cloud.ui.CloudTouchTestEntry;
import com.example.cloud.ui.CloudUiRuntime;
import com.example.data.logs.AppLogStore;
import com.example.license.GameSpaceSession;

/** Installed manifest entry. The actual diagnostic interface and measurement
 * controller belong to the single verified, process-pinned cloud module. */
public final class TouchTestActivity extends ComponentActivity {
    private static final String ENTRY = "com.zayon.optimize.ui.gamelab.TouchTestController";
    private CloudTouchTestEntry feature;
    private long featureRevision;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        featureRevision = GameSpaceSession.activityRevision();
        if (!GameSpaceSession.activityAccess(featureRevision)) {
            returnToGuarly();
            return;
        }
        try {
            feature = CloudUiRuntime.createFeature(ENTRY, CloudTouchTestEntry.class);
            feature.create(this);
            GameSpaceSession.watchActivityAccess(this, featureRevision, this::sessionUnavailable);
        } catch (Exception | LinkageError error) {
            failed(error);
        }
    }

    @Override public void onResume() {
        super.onResume();
        if (feature != null) {
            if (!GameSpaceSession.activityAccess(featureRevision)) {
                sessionUnavailable();
                if (isFinishing() || !GameSpaceSession.activityAccess(featureRevision) || feature == null) return;
            }
            try { feature.resume(); }
            catch (Exception | LinkageError error) { failed(error); }
        }
    }

    @Override public void onPause() {
        if (feature != null) {
            try { feature.pause(); }
            catch (Exception | LinkageError error) { failed(error); }
        }
        super.onPause();
    }

    @Override public void onDestroy() {
        disposeFeature();
        super.onDestroy();
    }

    private boolean sessionUnavailable() {
        if (isFinishing() || isDestroyed()) return true;
        if (GameSpaceSession.activityAccess(featureRevision)) return false;
        AppLogStore.warn("gamelab", "Sessão encerrada com diagnóstico de toque aberto");
        disposeFeature();
        returnToGuarly();
        return true;
    }

    private void disposeFeature() {
        CloudTouchTestEntry current = feature;
        feature = null;
        if (current != null) {
            try { current.dispose(); }
            catch (Exception | LinkageError error) {
                AppLogStore.error("gamelab", "Falha ao fechar diagnóstico de toque", error);
            }
        }
    }

    private void failed(Throwable error) {
        AppLogStore.error("gamelab", "Não foi possível abrir o diagnóstico de toque", error);
        disposeFeature();
        returnToGuarly();
    }

    private void returnToGuarly() {
        if (isFinishing() || isDestroyed()) return;
        // Restoring this Activity after Android killed the process must use the
        // normal activation/module loader, not load code or fallback UI itself.
        try {
            Intent main = new Intent(this, MainActivity.class);
            main.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(main);
        } catch (RuntimeException error) {
            AppLogStore.error("gamelab", "Falha ao retornar ao aplicativo", error);
        }
        finish();
    }
}
