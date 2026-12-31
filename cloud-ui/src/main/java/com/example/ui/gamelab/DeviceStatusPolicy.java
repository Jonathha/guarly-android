package com.example.ui.gamelab;

/** Maps factual Android observations without inferring missing telemetry. */
public final class DeviceStatusPolicy {
    public enum Network { UNKNOWN, DISCONNECTED, SIGN_IN, VALIDATED, UNVALIDATED }
    public enum Thermal { UNKNOWN, NONE, LIGHT, MODERATE, SEVERE, CRITICAL, EMERGENCY, SHUTDOWN }

    private DeviceStatusPolicy() {}

    public static Network network(boolean available, boolean hasNetwork, boolean capabilitiesKnown,
                           boolean captivePortal, boolean validated) {
        if (!available) return Network.UNKNOWN;
        if (!hasNetwork) return Network.DISCONNECTED;
        if (!capabilitiesKnown) return Network.UNKNOWN;
        if (captivePortal) return Network.SIGN_IN;
        return validated ? Network.VALIDATED : Network.UNVALIDATED;
    }

    public static Thermal thermal(Integer value) {
        if (value == null) return Thermal.UNKNOWN;
        switch (value) {
            case 0: return Thermal.NONE;
            case 1: return Thermal.LIGHT;
            case 2: return Thermal.MODERATE;
            case 3: return Thermal.SEVERE;
            case 4: return Thermal.CRITICAL;
            case 5: return Thermal.EMERGENCY;
            case 6: return Thermal.SHUTDOWN;
            default: return Thermal.UNKNOWN;
        }
    }
}
