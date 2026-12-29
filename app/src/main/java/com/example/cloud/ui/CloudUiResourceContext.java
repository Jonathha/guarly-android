package com.example.cloud.ui;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.view.LayoutInflater;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * One scoped presentation context for the process-pinned module. The host Activity
 * and application resource tables are never mutated. This class does not grant
 * access, execute modules or select a revision; CloudUiRuntime owns those steps.
 */
public final class CloudUiResourceContext extends ContextWrapper {
    public static final String RESOURCE_PACKAGE = "com.example.guarly.cloud.resources";
    private Resources resources;
    private Resources.Theme theme;
    private final List<Integer> appliedThemes = new ArrayList<>();
    private final ClassLoader loader;
    private final File archive;
    private LayoutInflater inflater;

    private CloudUiResourceContext(Context base, File archive, ClassLoader loader) throws PackageManager.NameNotFoundException {
        super(base);
        this.archive = archive;
        this.loader = loader;
        reload(new Configuration(base.getResources().getConfiguration()));
    }

    private void reload(Configuration config) throws PackageManager.NameNotFoundException {
        Context base = getBaseContext();
        PackageManager pm = base.getPackageManager();
        PackageInfo info = pm.getPackageArchiveInfo(archive.getAbsolutePath(), 0);
        if (info == null || info.applicationInfo == null || !RESOURCE_PACKAGE.equals(info.packageName)) {
            throw new IllegalStateException("Invalid cloud presentation resource package");
        }
        ApplicationInfo ai = info.applicationInfo;
        ai.sourceDir = archive.getAbsolutePath();
        ai.publicSourceDir = archive.getAbsolutePath();
        Resources next;
        if (Build.VERSION.SDK_INT >= 31) {
            next = pm.getResourcesForApplication(ai, config);
        } else {
            // Public pre-31 API; scope resource metrics/configuration to the supplied
            // UI context, never add assets to the host application resource table.
            Resources raw = pm.getResourcesForApplication(ai);
            next = new Resources(raw.getAssets(), base.getResources().getDisplayMetrics(), config);
        }
        int style = next.getIdentifier("CloudResourceTheme", "style", RESOURCE_PACKAGE);
        if (style == 0) throw new IllegalStateException("Cloud presentation theme missing");
        Resources.Theme nextTheme = next.newTheme();
        nextTheme.applyStyle(style, true);
        for (int applied : appliedThemes) nextTheme.applyStyle(applied, true);
        resources = next;
        theme = nextTheme;
        inflater = null;
    }

    /** Construct a scoped resource context from an already-verified resource file. */
    public static Context create(Context base, File archive, ClassLoader loader) {
        Context current = base;
        while (current instanceof ContextWrapper) {
            if (current instanceof CloudUiResourceContext) {
                CloudUiResourceContext existing = (CloudUiResourceContext) current;
                if (existing.loader == loader && existing.archive.equals(archive)) {
                    // Preserve the caller's outer theme/tint wrapper as well.
                    return base;
                }
                throw new IllegalStateException("Cannot replace the pinned cloud resource context");
            }
            Context next = ((ContextWrapper) current).getBaseContext();
            if (next == null || next == current) break;
            current = next;
        }
        try {
            return new CloudUiResourceContext(base, archive, loader);
        } catch (PackageManager.NameNotFoundException error) {
            throw new IllegalStateException("Cloud presentation resources unavailable", error);
        }
    }

    /**
     * Rebind a live scoped wrapper after a real configuration change (e.g. the
     * foreground overlay changes orientation). It may sit beneath a themed
     * ContextWrapper; the underlying Android Activity/Service is untouched.
     */
    public static boolean refresh(Context wrapped, Configuration updated) {
        Context current = wrapped;
        while (current instanceof ContextWrapper) {
            if (current instanceof CloudUiResourceContext) {
                CloudUiResourceContext scoped = (CloudUiResourceContext) current;
                try {
                    scoped.reload(new Configuration(updated));
                    return true;
                } catch (PackageManager.NameNotFoundException error) {
                    throw new IllegalStateException("Cloud resource configuration unavailable", error);
                }
            }
            Context next = ((ContextWrapper) current).getBaseContext();
            if (next == null || next == current) return false;
            current = next;
        }
        return false;
    }

    @Override public Resources getResources() { return resources; }
    @Override public AssetManager getAssets() { return resources.getAssets(); }
    @Override public Resources.Theme getTheme() { return theme; }
    @Override public void setTheme(int resid) {
        if (resid == 0) return;
        appliedThemes.add(resid);
        theme.applyStyle(resid, true);
    }
    @Override public ClassLoader getClassLoader() { return loader; }
    @Override public Context createConfigurationContext(Configuration overrideConfiguration) {
        return create(getBaseContext().createConfigurationContext(overrideConfiguration), archive, loader);
    }
    @Override public Object getSystemService(String name) {
        if (Context.LAYOUT_INFLATER_SERVICE.equals(name)) {
            if (inflater == null) inflater = LayoutInflater.from(getBaseContext()).cloneInContext(this);
            return inflater;
        }
        return super.getSystemService(name);
    }
}
