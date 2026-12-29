package com.example.ui.zayon.touch;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import static org.junit.Assert.*;

public final class TouchProbeDiagnosticsTest {
    static byte[] packet(int magic,int stage,int error) {
        return ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(magic).putInt(stage).putInt(error).array();
    }
    @Test public void exactProtocolAndMalformedPackets() {
        assertEquals("open:errno=13",TouchProbeDiagnostics.evdev(packet(0x31465447,2,13)));
        assertEquals("ioctl-id:errno=25",TouchProbeDiagnostics.evdev(packet(0x31465447,5,25)));
        assertEquals("name-malformed:errno=0",TouchProbeDiagnostics.evdev(packet(0x31465447,7,0)));
        assertEquals("no-detail",TouchProbeDiagnostics.evdev(packet(0,2,13)));
        assertEquals("no-detail",TouchProbeDiagnostics.evdev(packet(0x31465447,99,0)));
        assertEquals("no-detail",TouchProbeDiagnostics.evdev(packet(0x31465447,2,-1)));
        assertEquals("no-detail",TouchProbeDiagnostics.evdev(new byte[40]));
        assertEquals("no-detail",TouchProbeDiagnostics.evdev(null));
    }
    @Test public void uinputDiagnosticsDistinguishAvailabilityFromEffect() {
        assertEquals("dev=open:errno=13;input-dev=open:errno=2",TouchProbeDiagnostics.uinput(new int[]{2,13,0,2,2,0}));
        assertEquals("dev=open-ok:errno=0:version=5;input-dev=not-attempted:errno=0",TouchProbeDiagnostics.uinput(new int[]{1,0,5,0,0,0}));
        assertEquals("dev=version-unsupported:errno=0:version=4;input-dev=not-attempted:errno=0",TouchProbeDiagnostics.uinput(new int[]{6,0,4,0,0,0}));
        assertEquals("no-detail",TouchProbeDiagnostics.uinput(new int[2]));
    }
    @Test public void terminalReasonOnlyAndSafeEventIndex() {
        String base="evdev-metadata-unavailable:proc-input-denied";
        assertEquals(base+";event3;native=open:errno=13;sysfs=name:open:errno=13;uinput=dev=open:errno=13;input-dev=open:errno=2",
                TouchProbeDiagnostics.terminalMetadata(base,"event3",packet(0x31465447,2,13),"name:open:errno=13",new int[]{2,13,0,2,2,0}));
        assertEquals("input-topology-changed",TouchProbeDiagnostics.terminalMetadata("input-topology-changed","event3",null,"unknown",null));
        assertEquals(base,TouchProbeDiagnostics.terminalMetadata(base,"private name",null,"unknown",null));
    }
}
