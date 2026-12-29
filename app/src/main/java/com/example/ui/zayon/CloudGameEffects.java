package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Bitmap;
import java.util.function.BooleanSupplier;
import com.example.ui.zayon.gamespace.GameSpaceActivity;
import com.example.cloud.ui.CloudUiRuntime;

/** Signed-generation ABI for post-license effects; no host implementation. */
public interface CloudGameEffects {
    static CloudGameEffects orNull() { return CloudUiRuntime.gameEffectsOrNull(); }
    static CloudGameEffects require() {
        return java.util.Objects.requireNonNull(CloudUiRuntime.gameEffectsOrNull(), "Verified cloud effects unavailable");
    }
    boolean enableBatterySaver(BatterySaver owner);
    boolean applyShowTouches(ShowTouchesHelper owner);
    boolean blockNotifications(NotificationBlocker owner);
    void syncNetwork(NetworkOptimizer owner);
    void applyPrivateDns(NetworkOptimizer owner, int mode);
    boolean awaitNetworkConfirmation(BooleanSupplier confirmed, BooleanSupplier cancelled,
                                     java.util.function.LongSupplier uptimeMillis, java.util.function.LongConsumer sleep);
    boolean applyScanGuard(Context context, String str);
    boolean applyGraphics(Context context, String str, BooleanSupplier booleanSupplier);
    void warmGraphicsCapabilities(Context context);
    boolean textureBadgeSupported(Context context);
    boolean angleLibrariesPresent(android.content.pm.ApplicationInfo applicationInfo);
    int graphicsSupportFlags(Context context);
    boolean legacyGraphicsControlsAvailable();
    boolean scopedAngleTexture();
    boolean hasTextureAccess(GfxGameConfig profile);
    boolean textureSupported(Context context, String pkg);
    boolean changeRefreshRate(Context context, String pkg, int hz);
    void applyGameProfile(Context context, PrivilegeManager v1Var, String str, GfxGameConfig t20Var);
    void applyTexture(Context context, PrivilegeManager v1Var, String str, GfxGameConfig t20Var);
    String refreshApplyCommand(int i2, android.content.SharedPreferences sharedPreferences);
    void selectGameSpace(GameSpaceActivity activity, Context context, String pkg, long selectionId);
    void restartGameSpace(GameSpaceActivity activity, String pkg);
    boolean applyResolution(Context context, int w, int h, int dpi, String owner, boolean permanent,
                            DisplayResolutionApplier.GameScope scope, ResolutionShellState savedProfile);
    boolean applySavedResolutionProfile(Context context, DisplayResolutionApplier.GameScope scope,
                                          ResolutionShellState savedProfile);
    RamCleanResult clearRam(Context context);
    Bitmap captureScreenshot(Context context);
    float sampleCpu(ik owner);
    GfxDeviceCapabilities queryTextureCapability(Context context);
    ShellProcessHandle startGpuStream(PrivilegeManager shell, ShellLineCallback callback, Runnable ended);
    int sampleFps(mx owner);
    void mapTouchGeometry(r41 owner, int i, int i2, int i3, int i4, int i5);
    void updateManualTouch(r41 owner, TouchSensitivityState state, long generation, boolean stopLegacy);
    void updateTouch(r41 owner);
    void dispatchTouchUpdate(r41 owner, String[] lines, boolean active, long generation);
    void prepareGameLaunch(GameSpaceActivity activity, boolean z2, Context context, String str2);
}
