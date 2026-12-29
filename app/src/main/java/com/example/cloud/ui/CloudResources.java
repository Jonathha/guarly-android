package com.example.cloud.ui;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;

/** Public module presentation API. No screen chooses or downloads its own generation. */
public final class CloudResources {
    private CloudResources() {}

    public static Context wrap(Context host) {
        return CloudUiRuntime.resourceContext(host);
    }

    public static Activity activity(Context context) {
        Context current = context;
        while (current instanceof ContextWrapper) {
            if (current instanceof Activity) return (Activity) current;
            Context next = ((ContextWrapper) current).getBaseContext();
            if (next == null || next == current) return null;
            current = next;
        }
        return current instanceof Activity ? (Activity) current : null;
    }
}
