package com.example.ui.gamelab;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class DeviceStatusPolicyTest {
    @Test public void distinguishesUnknownDisconnectedAndUnvalidated() {
        assertEquals(DeviceStatusPolicy.Network.UNKNOWN, DeviceStatusPolicy.network(false, false, false, false, false));
        assertEquals(DeviceStatusPolicy.Network.DISCONNECTED, DeviceStatusPolicy.network(true, false, false, false, false));
        assertEquals(DeviceStatusPolicy.Network.UNKNOWN, DeviceStatusPolicy.network(true, true, false, false, false));
        assertEquals(DeviceStatusPolicy.Network.UNVALIDATED, DeviceStatusPolicy.network(true, true, true, false, false));
        assertEquals(DeviceStatusPolicy.Network.SIGN_IN, DeviceStatusPolicy.network(true, true, true, true, true));
        assertEquals(DeviceStatusPolicy.Network.VALIDATED, DeviceStatusPolicy.network(true, true, true, false, true));
    }

    @Test public void thermalNeverInventsUnavailableSensorValues() {
        assertEquals(DeviceStatusPolicy.Thermal.UNKNOWN, DeviceStatusPolicy.thermal(null));
        assertEquals(DeviceStatusPolicy.Thermal.UNKNOWN, DeviceStatusPolicy.thermal(-1));
        assertEquals(DeviceStatusPolicy.Thermal.UNKNOWN, DeviceStatusPolicy.thermal(7));
        assertEquals(DeviceStatusPolicy.Thermal.NONE, DeviceStatusPolicy.thermal(0));
        assertEquals(DeviceStatusPolicy.Thermal.SEVERE, DeviceStatusPolicy.thermal(3));
        assertEquals(DeviceStatusPolicy.Thermal.SHUTDOWN, DeviceStatusPolicy.thermal(6));
    }
}
