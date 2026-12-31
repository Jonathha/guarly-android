# Preserve JNI registration targets and Shizuku reflection entry points.
-keep class com.example.security.NativeGuard { *; }

-keep class rikka.shizuku.Shizuku {
    private static rikka.shizuku.ShizukuRemoteProcess newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}
-keep class rikka.shizuku.** { *; }

# Ed25519 provider algorithms are discovered by the JCA at runtime.
-keep class org.bouncycastle.** { *; }

# BC's LDAP certificate-store implementation references Java SE JNDI,
# which is not part of Android. Ed25519 verification does not use that path.
-dontwarn javax.naming.**

# Conscrypt pre-API-24 platform socket adapters reference internal Android JSSE classes
# absent from compileSdk; minSdk is 24 so those adapters are unused.
-dontwarn com.android.org.conscrypt.SSLParametersImpl
-dontwarn org.apache.harmony.xnet.provider.jsse.SSLParametersImpl

# OkHttp 4.10.0 has optional desktop-JVM JSSE adapters. Android selects
# Android10Platform/AndroidPlatform instead; these six classes are not packaged.
# Keep R8 missing-class diagnostics enabled for every other reference.
-dontwarn org.bouncycastle.jsse.BCSSLParameters
-dontwarn org.bouncycastle.jsse.BCSSLSocket
-dontwarn org.bouncycastle.jsse.provider.BouncyCastleJsseProvider
-dontwarn org.openjsse.javax.net.ssl.SSLParameters
-dontwarn org.openjsse.javax.net.ssl.SSLSocket
-dontwarn org.openjsse.net.ssl.OpenJSSE

# Feature screens are delivered as signed declarative data from R2.
# Fail the Release shrink step if an obsolete Kotlin screen survives into the APK.
-checkdiscard class com.example.ui.screens.**

# Rust key_ui: registro JNI de com.example.license.RustKeyUi (R8 não pode renomear/remover).
-keep class com.example.license.RustKeyUi { *; }

# Telas do Zayon portadas (com.example.ui.zayon.**): as views são infladas por
# NOME a partir dos XMLs de layout (LayoutInflater usa reflexão por nome de
# classe), então o R8 não pode renomear/remover essas classes nem os
# construtores (Context, AttributeSet) usados na inflação. Os métodos e campos
# públicos chamados pelo binder Kotlin/Java são referências normais e o R8 já
# os preserva pelo grafo de chamadas; só a inflação por nome precisa de keep.
# Não há JNI, métodos native, System.loadLibrary nem serialização no código
# portado (verificado por grep): ZyCore/libzycore.so NÃO foram copiados.
-keep public class com.example.ui.zayon.** extends android.view.View {
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
-keep public class com.example.ui.zayon.** extends android.view.ViewGroup {
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# The cloud dex is compiled separately and is not on the host R8 program graph.
# Keep the installed host's explicit presentation/control ABI and shared runtime
# public/protected members. Private implementation and unrelated security classes
# still shrink/obfuscate normally. The host contract binds this surface to an OB.
-keep,allowoptimization interface com.example.cloud.ui.CloudUiEntry { *; }
# Scalar route handoff to the separately compiled, authorized UI dex.
-keep,allowoptimization interface com.example.cloud.ui.CloudUiNavigation { *; }
-keep,allowoptimization enum com.example.cloud.ui.ProvisionalHomeRoute { *; }
-keep,allowoptimization interface com.example.cloud.ui.CloudUiReadyCallback { *; }
-keep,allowoptimization class com.example.MainActivity { public *; }
-keep,allowoptimization class com.example.R$* { public *; }
-keep,allowoptimization class com.example.ui.theme.** { public *; protected *; }
-keep,allowoptimization class com.example.data.games.** { public *; protected *; }
-keep,allowoptimization class com.example.data.shizuku.ShizukuStatus { public *; }
-keep,allowoptimization class com.example.data.logs.AppLogStore { public *; }
-keep,allowoptimization class com.example.data.logs.AppLogStore$CopyPayload { public *; }
-keep,allowoptimization class com.example.license.CreditsClient { public *; }
-keep,allowoptimization class com.example.license.CreditsClient$Result { public *; }
-keep,allowoptimization class com.example.license.CreditsClient$Plan { public *; }
-keep,allowoptimization class com.example.license.WalletSheet { public *; }
-keep,allowoptimization class com.example.ui.zayon.ZayonPlayerId { public *; }
-keep,allowoptimization class com.example.ui.zayon.gamespace.GameEntry { public *; }
-keep,allowoptimization class com.example.ui.zayon.gamespace.GameSpaceActivity { public *; }
-keep,allowoptimization class com.zayon.optimize.overlay.PanelAttempt { public *; }
-keep,allowoptimization class com.zayon.optimize.core.ZyCore { public *; }
# Compose's generated calls and Kotlin/lifecycle/AndroidView use the installed
# shared runtime, never copies in the downloaded module. R8 cannot see the module calls.
-keep,allowoptimization class androidx.compose.** { public *; protected *; }
-keep,allowoptimization class androidx.activity.** { public *; protected *; }
-keep,allowoptimization class androidx.lifecycle.** { public *; protected *; }
-keep,allowoptimization class androidx.core.** { public *; protected *; }
-keep,allowoptimization class androidx.recyclerview.** { public *; protected *; }
-keep,allowoptimization class androidx.appcompat.** { public *; protected *; }
-keep,allowoptimization class kotlin.** { public *; protected *; }
-keep,allowoptimization class kotlinx.coroutines.** { public *; protected *; }
# Production bootstrap must not silently keep another implementation of a cloud screen.
-checkdiscard class com.example.cloud.features.RealCloudUiEntry*
-checkdiscard class com.example.CloudMainAppKt*
-checkdiscard class com.example.ui.zayon.ZayonHomeScreenKt*
-checkdiscard class com.example.ui.zayon.ZayonProfileScreenKt*
-checkdiscard class com.example.ui.zayon.ZayonSettingsScreenKt*
-checkdiscard class com.example.ui.zayon.ZayonGamePickerSheetKt*
-checkdiscard class com.example.ui.gamelab.GameLabScreenKt*
-checkdiscard class com.example.ui.navigation.GuarlyNavigationKt*

-checkdiscard class com.example.ui.zayon.GuarlyProfileView*
-checkdiscard class com.example.ui.zayon.GuarlyIdentitySheet*
-checkdiscard class com.example.ui.zayon.GuarlyProfileVisuals*
-checkdiscard class com.example.ui.zayon.GuarlyIdentityStore*
-checkdiscard class com.example.cloud.features.HomeVisualSpec*
-checkdiscard class com.example.ui.components.OverlayPermissionDialogKt*


# Native host callbacks used by the cloud wallet's existing presentation.
-keep,allowoptimization interface com.example.cloud.ui.CloudWalletEntry { *; }
-keep,allowoptimization class com.example.ui.zayon.fc1 { public *; }
-keep,allowoptimization class com.example.ui.zayon.l60 { public *; }
-checkdiscard class com.example.ui.zayon.hd
-checkdiscard class com.example.ui.zayon.hd$*
-checkdiscard class com.example.ui.zayon.x5
-keep,allowoptimization class com.example.ui.zayon.FloatTweenCallback { public *; }
-checkdiscard class com.example.ui.zayon.ViewPropertyTweenCallback
-checkdiscard class com.example.cloud.features.RealCloudWalletEntry*
-checkdiscard class com.example.ui.zayon.TokenBalanceSheet*
-checkdiscard class com.example.ui.zayon.TokenGaugeView*
-checkdiscard class com.example.ui.zayon.TokenSheetBackgroundDrawable*


# The cloud navigation and its ViewModels are not host ABI. Persistent storage,
# permission transport and existing execution APIs remain on the installed side.
-keep,allowoptimization class com.example.data.database.** { public *; }
-keep,allowoptimization class com.example.data.shizuku.ShizukuManager { public *; }
-keep,allowoptimization class com.example.data.shizuku.PrivilegeRouter { public *; }
-keep,allowoptimization class com.example.data.shizuku.CommandResult { public *; }
-keep,allowoptimization class com.zayon.optimize.overlay.OverlayLauncher { public *; }
-checkdiscard class com.example.ui.viewmodel.**
-checkdiscard class com.example.ui.navigation.AppScreen
-checkdiscard class com.example.ui.navigation.NavigationStateKt
-checkdiscard class com.example.data.system.DeviceDiagnostics*
-checkdiscard class com.example.data.freefire.**
-checkdiscard class com.example.data.logs.ActiveAppsCollector*
-checkdiscard class com.example.data.logs.PingMath*
-checkdiscard class com.example.data.logs.PingSampler*

# Direct manifest-feature boundaries and migrated renderers.
-keep,allowoptimization interface com.example.cloud.ui.CloudGameSpaceEntry { *; }
-keep,allowoptimization interface com.example.cloud.ui.CloudGameSpaceLaunchPolicy { *; }
-keep,allowoptimization enum com.example.cloud.ui.CloudGameSpaceLaunchPolicy$* { *; }
-checkdiscard class com.example.cloud.features.RealCloudGameSpaceLaunchPolicy*
-keep,allowoptimization interface com.example.cloud.ui.CloudGfxPresetPolicy { *; }
-keep,allowoptimization class com.example.cloud.ui.CloudGfxPresetPolicy$* { public *; }
-checkdiscard class com.example.cloud.features.RealCloudGfxPresetPolicy*
-keep,allowoptimization interface com.example.cloud.ui.CloudFrameRatePolicy { *; }
-keep,allowoptimization class com.example.cloud.ui.CloudFrameRatePolicy$Result { public *; }
-checkdiscard class com.example.cloud.features.RealCloudFrameRatePolicy*
-keep,allowoptimization interface com.example.cloud.ui.CloudDeviceMetricsPolicy { *; }
-keep,allowoptimization class com.example.cloud.ui.DeviceMetricMath { public *; }
-checkdiscard class com.example.cloud.features.RealCloudDeviceMetricsPolicy*
-keep,allowoptimization interface com.example.cloud.ui.CloudTouchTestEntry { *; }
-checkdiscard class com.example.cloud.features.RealCloudGameSpaceEntry*
-checkdiscard class com.example.ui.zayon.gamespace.CloudGameSpaceScreen*
-checkdiscard class com.zayon.optimize.ui.gamelab.TouchTestController*
-checkdiscard class com.zayon.optimize.ui.gamelab.TouchTestView*
-checkdiscard class com.zayon.optimize.ui.gamelab.TouchTestLayout*
-checkdiscard class com.example.ui.zayon.GameLaunchSheet*
-checkdiscard class com.example.ui.zayon.GameLaunchAction*
-checkdiscard class com.example.ui.zayon.s80*
-checkdiscard class com.example.ui.zayon.modemain.PosterView*
-checkdiscard class com.example.ui.zayon.modemain.HoldButtonView*
-checkdiscard class com.example.ui.zayon.modemain.ChevronsView*
-checkdiscard class com.example.ui.zayon.modemain.GlassPillView*
-checkdiscard class com.example.data.system.RamDiagnostic*
-checkdiscard class com.example.data.system.StorageDiagnostic*
-checkdiscard class com.example.data.system.ThermalDiagnostic*
-checkdiscard class com.example.data.system.BatteryDetails*
-checkdiscard class com.example.data.system.DeviceSpec*
-checkdiscard class com.example.data.logs.ActiveApp*
-checkdiscard class com.example.data.logs.ActiveAppsSnapshot*
-checkdiscard class com.example.data.logs.PingStats*
-checkdiscard class com.example.data.logs.PingBucket*
-checkdiscard class com.example.data.freefire.FreeFirePackage*

-keep,allowoptimization class com.example.cloud.ui.CloudResources { public *; }

-checkdiscard class com.example.ui.zayon.ZyBox*
-checkdiscard class com.example.ui.zayon.ZyTextView*
-checkdiscard class com.example.ui.zayon.CustomViewStyleables*
-checkdiscard class com.example.ui.zayon.BarView*
-checkdiscard class com.example.ui.zayon.OrbView*
-checkdiscard class com.example.ui.zayon.LogoMarkView*
-checkdiscard class com.example.ui.zayon.RootBackgroundDrawable*
-checkdiscard class com.example.ui.zayon.FitFrame*
-checkdiscard class com.example.ui.zayon.GameIconView*
-checkdiscard class com.example.ui.zayon.HeroCardTweenCallback*
-checkdiscard class com.example.ui.zayon.NavBarScrollListener*
-checkdiscard class com.example.ui.zayon.NavTabHolder*
-checkdiscard class com.example.ui.zayon.NavTabSizeTween*
-checkdiscard class com.example.ui.zayon.NavTabColorTween*
-checkdiscard class com.example.ui.zayon.NavBarLayoutListener*
-checkdiscard class com.example.ui.zayon.ZyBoxColorTweenCallback*
-checkdiscard class com.example.ui.zayon.ZyBoxAnimationCallback*
-checkdiscard class com.example.ui.zayon.TokenCoinView*
-checkdiscard class com.example.ui.zayon.IslandSheetBackgroundDrawable*
-checkdiscard class com.example.ui.zayon.GuarlyMark*
-checkdiscard class com.example.ui.zayon.fa3*
-checkdiscard class com.example.ui.zayon.home.HeroCardView*
-checkdiscard class com.example.ui.zayon.nav.NavBarView*
-checkdiscard class com.example.ui.zayon.gamespace.BatteryIconView*
-checkdiscard class com.example.ui.zayon.gamespace.PerfGraphView*
-checkdiscard class com.example.ui.zayon.gamespace.SatPreviewView*
-checkdiscard class com.example.ui.zayon.gamespace.TempRangeView*
-checkdiscard class com.example.ui.zayon.profile.BottomFadeView*
-checkdiscard class com.example.ui.zayon.profile.EllipseGlowView*
-checkdiscard class com.example.ui.zayon.profile.PhoneGlyphView*
-checkdiscard class com.zayon.optimize.ui.gamelab.ScoreRingView*
-checkdiscard class com.zayon.optimize.ui.gamelab.StepperView*

-checkdiscard class com.example.ui.zayon.HueShiftContextWrapper*
-checkdiscard class com.example.ui.zayon.InterpolatedFloat*
-checkdiscard class com.example.ui.zayon.r10*
-checkdiscard class com.example.ui.zayon.FontResourcesCompat*
-checkdiscard class com.example.ui.zayon.BoxShadow*
-checkdiscard class com.example.ui.zayon.AnimInterpolators*
-checkdiscard class com.example.ui.zayon.k1*
-checkdiscard class com.example.ui.zayon.PaletteColorBox*
-checkdiscard class com.example.ui.zayon.PaletteDefaultFilter*
-checkdiscard class com.example.ui.zayon.PaletteSwatch*
-checkdiscard class com.example.ui.zayon.PaletteTarget*
-checkdiscard class com.example.ui.zayon.pg*
-checkdiscard class com.example.ui.zayon.ng*
-checkdiscard class com.example.ui.zayon.ji2*
-checkdiscard class com.example.ui.zayon.c90*
-checkdiscard class com.example.ui.zayon.rg*
-checkdiscard class com.example.ui.zayon.kg1*
-checkdiscard class com.example.ui.zayon.gamespace.GfxSlider*
-checkdiscard class com.example.ui.zayon.gamespace.GfxSliderListener*
-checkdiscard class com.example.ui.zayon.modemain.SheetPanel*
-checkdiscard class com.example.ui.zayon.perm.PermSheetPanel*
-checkdiscard class com.example.data.games.GameLibrary*

-keep,allowoptimization class com.example.cloud.ui.CloudUiResourceContext { public *; }

-keep,allowoptimization interface com.example.cloud.ui.CloudOverlayEntry { *; }
-keep,allowoptimization interface com.example.cloud.ui.CloudOverlaySession { *; }
-keep,allowoptimization class com.zayon.optimize.overlay.OverlayWindowTracker { public *; }
-keep,allowoptimization class com.example.ui.zayon.GameSpaceCapabilityQuery { public *; }
-checkdiscard class com.example.cloud.features.RealCloudOverlayEntry*
-checkdiscard class com.example.ui.zayon.OverlayPanelController*
-checkdiscard class com.example.ui.zayon.OverlayPanelView*
-checkdiscard class com.example.ui.zayon.TextureSheet*
-checkdiscard class com.example.ui.zayon.q20*
-checkdiscard class com.example.ui.zayon.qm0*
-checkdiscard class com.example.ui.zayon.rc*
-checkdiscard class com.example.ui.zayon.GameCatalogCache*
-checkdiscard class com.example.data.games.CloudGameCatalog*
-checkdiscard class com.example.data.gfx.GfxExecutor*
-checkdiscard class com.example.data.gfx.GfxState*
-checkdiscard class com.example.data.tweaks.TweakExecutor*
-checkdiscard class com.example.data.tweaks.ExecutionResult*
-checkdiscard class com.example.data.tweaks.TweakCatalog*
-checkdiscard class com.example.data.tweaks.TweakItem*
-checkdiscard class com.example.data.tweaks.TweakCategory*

-checkdiscard class com.example.ui.zayon.GameLibraryListener

# Explicit installed API used by the compiled Nuvem module. Keep public/protected
# members of these exact host classes; no feature implementation is retained here.
-keep,allowoptimization class com.example.license.GameSpaceBilling { public *; protected *; }
-keep,allowoptimization class com.example.license.GameSpaceSession { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.GameSpaceRestartProbe { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.GameSpaceRestartProbe$Request { public *; protected *; }
-keep,allowoptimization enum com.example.ui.zayon.GameSpaceRestartProbe$Result { *; }
-keep,allowoptimization class com.example.ui.zayon.AdbConnectCallback { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.AdbConnectionKeeper { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.BatterySaver { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.DisplayResolutionApplier { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.DnsFailureCallback { public *; protected *; }
-checkdiscard class com.example.ui.zayon.FloatValueTween
-keep,allowoptimization class com.example.ui.zayon.GfxDeviceCapabilities { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.GfxGameConfig { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.GfxProfileApplier { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.HeatMonitorConfig { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.IntColorCallback { public *; protected *; }
-checkdiscard class com.example.ui.zayon.MergedBottomInsetsListener
-keep,allowoptimization class com.example.ui.zayon.NetworkOptimizer { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.NetworkOptimizerSyncRunnable { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.NotificationBlocker { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.OverlayControlConfig { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.OverlayMacroConfig { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.OverlayServiceStateSupplier { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.OverlayStopLog { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.PrivilegeManager { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.PrivilegeStateListener { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.RamCleanResult { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.ShellBackend { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.ShellLineCallback { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.ShellProcessCloseRunnable { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.ShellProcessHandle { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.ShowTouchesHelper { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.TextureRuntimeEvidence$Gpu { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.TextureRuntimeEvidence { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.TouchSensitivityState { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.a5 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.a91 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.b4 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.b60 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.b { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.ba3 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.cg0 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.cl0 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.d60 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.dh0 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.dt0 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.du0 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.dy2 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.ed0 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.ee2 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.eg2 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.ew0 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.fg0 { public *; protected *; }
-checkdiscard class com.example.ui.zayon.fh3
-checkdiscard class com.example.ui.zayon.fq
-keep,allowoptimization class com.example.ui.zayon.ft0 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.gc0 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.gp3 { public *; protected *; }
-checkdiscard class com.example.ui.zayon.gq
-keep,allowoptimization class com.example.ui.zayon.gt0 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.hw0 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.ik { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.il0 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.iu { public *; protected *; }
-checkdiscard class com.example.ui.zayon.j1
-keep,allowoptimization class com.example.ui.zayon.jz1 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.ku0 { public *; protected *; }
-checkdiscard class com.example.ui.zayon.l1
-keep,allowoptimization class com.example.ui.zayon.ll3 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.mm0 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.mx { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.pj { public *; protected *; }
-checkdiscard class com.example.ui.zayon.q10
-keep,allowoptimization class com.example.ui.zayon.q41 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.qv3 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.r41 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.s20 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.td1 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.touch.ManualTouchGate$StateListener { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.tt1 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.u40 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.uc1 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.vx2 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.w20 { public *; protected *; }
-keep,allowoptimization class com.example.ui.zayon.xm { public *; protected *; }
-checkdiscard class com.example.ui.zayon.z00
-keep,allowoptimization class com.zayon.optimize.overlay.OverlayService { public *; protected *; }
-keep,allowoptimization class com.zayon.optimize.ui.gamelab.TouchTestActivity { public *; protected *; }

# Signed cloud effect ABI, runtime-created across the host/module classloader.
-keep interface com.example.ui.zayon.CloudGameEffects { *; }
-keep class com.example.ui.zayon.uv0 { public *; }
-keep interface com.example.ui.zayon.DnsFailureCallback { *; }
-keep class com.example.ui.zayon.EffectRecovery { public *; }
-keep class com.example.ui.zayon.AngleTextureProfile { public *; }
-checkdiscard class com.example.cloud.features.RealCloudGameEffects*
-keep class com.example.ui.zayon.DisplayResolutionApplier$GameScope { public *; }
-keep class com.example.ui.zayon.DisplayResolutionApplier$Read { public *; }
-keep class com.example.ui.zayon.ResolutionShellState { public *; }
-keep class com.example.ui.zayon.touch.ManualTouchGate { public *; }
-keep class com.example.ui.zayon.GameSpaceRestartStop { public *; }
-keep class com.example.ui.zayon.GameSpaceActionRunnable { public *; }

# Stable JNI bridge to the separately verified Stage 8 native archive.
-keep class com.example.cloud.security.PostKeyNative { native <methods>; }

# Stable read-only live presentation data for the separately compiled cloud UI.
-keep,allowoptimization class com.example.cloud.CloudLivePresentation { public *; }
