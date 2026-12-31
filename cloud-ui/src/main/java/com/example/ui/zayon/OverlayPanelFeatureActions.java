package com.example.ui.zayon;

final class OverlayPanelFeatureActions {
    private static final int TOUCH_TEST = 0;
    private static final int SAMPLING_TEST = 2;
    private static final int NETWORK_CHECK = 12;
    private static final int THERMAL_CHECK = 22;
    private static final int REFRESH_RATE = 9;
    private static final int SETTINGS = 1;
    private static final int HEAT_MONITOR = 23;
    private static final int ADS_CLICK = 19;
    private static final int RESOLUTION = 3;
    private static final int MEMORY = 15;
    private static final int MONITORING = 5;
    private static final int LOCATION_CONTROL = 4;
    private static final int BATTERY = 13;
    private static final int TIMER = 21;
    private static final int NETWORK = 14;
    private static final int EXIT_TO_APP = 6;
    private static final int POWER_CONTROL = 7;
    private static final int NOTIFICATIONS = 16;
    private static final int SCREENSHOT = 11;
    private static final int REST_TIMER = 20;

    // The feature identifier chooses a callback; the controller retains ownership of the operation.
    static void activate(OverlayPanelView panel, int feature) {
        switch (feature) {
            case TOUCH_TEST:
                SafeOverlayDiagnostics.openTouchTest(panel, 0);
                return;
            case SAMPLING_TEST:
                SafeOverlayDiagnostics.openTouchTest(panel, 3);
                return;
            case NETWORK_CHECK:
                SafeOverlayDiagnostics.showStatus(panel, false);
                return;
            case THERMAL_CHECK:
                SafeOverlayDiagnostics.showStatus(panel, true);
                return;
            case REFRESH_RATE:
                OverlayPanelConfigActions.refreshRateConfig(panel);
                return;
            case SETTINGS:
                OverlayPanelConfigActions.ballAppearanceConfig(panel);
                return;
            case HEAT_MONITOR:
                OverlayPanelMonitorActions.heatConfig(panel);
                return;
            case ADS_CLICK:
                OverlayPanelFeatureActions.featureNineteen(panel);
                return;
            case RESOLUTION:
                OverlayPanelConfigActions.resolutionConfig(panel);
                return;
            case MEMORY:
                OverlayPanelFeatureActions.featureFifteen(panel);
                return;
            case MONITORING:
                OverlayPanelConfigActions.monitoringConfig(panel);
                return;
            case LOCATION_CONTROL:
                OverlayPanelDeviceActions.featureFour(panel);
                return;
            case BATTERY:
                OverlayPanelDeviceActions.batteryConfig(panel);
                return;
            case TIMER:
                OverlayPanelMonitorActions.timerConfig(panel);
                return;
            case NETWORK:
                OverlayPanelMonitorActions.networkConfig(panel);
                return;
            case EXIT_TO_APP:
                OverlayPanelConfigActions.returnToApp(panel);
                return;
            case POWER_CONTROL:
                OverlayPanelConfigActions.dismissPanel(panel);
                return;
            case NOTIFICATIONS:
                OverlayPanelFeatureActions.featureSixteen(panel);
                return;
            case SCREENSHOT:
                OverlayPanelDeviceActions.featureEleven(panel);
                return;
            case REST_TIMER:
                OverlayPanelMonitorActions.restConfig(panel);
                return;
            default:
                panel.K.a(0, panel.s.a.getString(com.example.guarly.cloud.resources.R.string.tp_pl_coming_soon));
        }
    }

    static void featureNineteen(OverlayPanelView panel) {
        OverlayPanelController dl0Var8 = panel.t;
        dl0Var8.m.execute(new dk0(dl0Var8, 11));
    }

    static void featureFifteen(OverlayPanelView panel) {
        OverlayPanelController dl0Var10 = panel.t;
        if (!dl0Var10.P0 && !dl0Var10.M) {
            if (PrivilegeManager.e(dl0Var10.a).n() == null) {
                OverlayPanelView dm0Var5 = dl0Var10.z;
                if (dm0Var5 != null) {
                    dm0Var5.n(2, dl0Var10.a.getString(com.example.guarly.cloud.resources.R.string.hd_enable_access));
                }
            } else {
                dl0Var10.P0 = true;
                dl0Var10.Q0 = false;
                dl0Var10.R0 = null;
                dk0 dk0Var = new dk0(dl0Var10, 5);
                if (dl0Var10.z == null || dl0Var10.B) {
                    dk0Var.run();
                } else {
                    dl0Var10.w(dk0Var, false);
                }
                dl0Var10.m.execute(new dk0(dl0Var10, 6));
            }
        }
    }

    static void featureSixteen(OverlayPanelView panel) {
        OverlayPanelController dl0Var17 = panel.t;
        dl0Var17.m.execute(new dk0(dl0Var17, 7));
    }
}
