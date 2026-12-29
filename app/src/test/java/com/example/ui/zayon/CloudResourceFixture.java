package com.example.ui.zayon;

import android.content.Context;
import com.example.cloud.ui.CloudUiResourceContext;
import java.io.File;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** Real module resource archive for test-only UI instantiation. No production
 * revision pointer or KEY is altered. Missing build input is a test failure. */
public final class CloudResourceFixture {
    private CloudResourceFixture() {}

    public static Context resourceContext(Context base) {
        String path = System.getProperty("guarly.cloud.resources.apk");
        if (path == null || !new File(path).isFile()) {
            throw new AssertionError("Generated cloud UI resource archive missing: " + path);
        }
        if (base instanceof CloudUiResourceContext) return base;
        return CloudUiResourceContext.create(base, new File(path), CloudResourceFixture.class.getClassLoader());
    }

    @Implements(className = "com.example.cloud.ui.CloudUiRuntime")
    public static class ShadowRuntime {
        private static final CloudGameEffects EFFECTS = new com.example.cloud.features.RealCloudGameEffects();
        @Implementation protected static CloudGameEffects gameEffectsOrNull() { return EFFECTS; }
        @Implementation protected static Context resourceContext(Context base) {
            return CloudResourceFixture.resourceContext(base);
        }
    }
}
