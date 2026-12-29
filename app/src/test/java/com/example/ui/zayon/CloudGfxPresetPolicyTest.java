package com.example.ui.zayon;

import com.example.cloud.ui.CloudGfxPresetPolicy;
import com.example.cloud.features.RealCloudGfxPresetPolicy;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CloudGfxPresetPolicyTest {
    private static GfxDeviceCapabilities capabilities(int mask) {
        GfxDeviceCapabilities caps = new GfxDeviceCapabilities();
        caps.a = (mask & 1) != 0;
        caps.b = (mask & 2) != 0;
        caps.c = (mask & 4) != 0;
        caps.d = (mask & 8) != 0;
        return caps;
    }

    private static GfxGameConfig configured() {
        GfxGameConfig value = new GfxGameConfig();
        value.a = 90;
        value.b = 11;
        value.c = 0;
        value.d = 100;
        value.e = 2;
        value.g = 2;
        value.q = 80;
        value.r = 14;
        value.s = 1;
        value.t = 2;
        value.p = true;
        return value;
    }

    @Test public void actualCloudImplementationMatchesPreviousMappingAcrossCapabilitiesAndPresetRanges() {
        CloudGfxPresetPolicy actual = new RealCloudGfxPresetPolicy();
        GfxGameConfig value = configured();
        for (int mask = 0; mask < 16; mask++) {
            for (int resolution = 50; resolution <= 90; resolution += 5) {
                for (int saturation : new int[] {8, 10, 14, 20}) {
                    for (int color = 0; color <= 2; color++) {
                        for (int fps = 0; fps <= 3; fps++) {
                            value.q = resolution;
                            value.r = saturation;
                            value.s = color;
                            value.t = fps;
                            GfxDeviceCapabilities caps = capabilities(mask);
                            String before = value.e();
                            assertEquals(value.d(caps, null).e(), value.d(caps, actual).e());
                            assertEquals(before, value.e());
                        }
                    }
                }
            }
        }
    }

    @Test public void compatiblePolicyChangesActualMappedConfigurationButNeverGrantsCapabilities() {
        GfxGameConfig value = configured();
        String saved = value.e();
        CloudGfxPresetPolicy alternate = (q, r, s, t) ->
                new CloudGfxPresetPolicy.Values(65, 12, -1, 4);
        GfxGameConfig applied = value.d(capabilities(15), alternate);
        assertEquals(65, applied.d);
        assertEquals(12, applied.b);
        assertEquals(-1, applied.c);
        assertEquals(4, applied.e);
        assertEquals(value.a, applied.a);
        assertEquals(value.g, applied.g);
        assertEquals(saved, value.e());
        // The installed effective resolution field accepts 50..100; the saved
        // preset slider's 5-point increment is not an extra host restriction.
        assertEquals(81, value.d(capabilities(1), (q,r,s,t) ->
                new CloudGfxPresetPolicy.Values(81,12,-1,4)).d);
        assertEquals(100, value.d(capabilities(1), (q,r,s,t) ->
                new CloudGfxPresetPolicy.Values(100,12,-1,4)).d);

        for (int mask = 0; mask < 16; mask++) {
            GfxGameConfig result = value.d(capabilities(mask), alternate);
            assertEquals((mask & 1) == 0 ? value.d : 65, result.d);
            assertEquals((mask & 2) == 0 ? value.b : 12, result.b);
            assertEquals((mask & 4) == 0 ? value.c : -1, result.c);
            assertEquals((mask & 8) == 0 ? value.e : 4, result.e);
        }
    }

    @Test public void inactivePresetDoesNotInvokePolicy() {
        GfxGameConfig value = configured();
        value.p = false;
        assertEquals(value.e(), value.d(capabilities(15), (a,b,c,d) -> {
            fail("Inactive preset must not invoke policy");
            return null;
        }).e());
    }

    @Test public void invalidOrFailedPolicyPreservesOriginalMapping() {
        GfxGameConfig value = configured();
        GfxDeviceCapabilities caps = capabilities(15);
        String expected = value.d(caps, null).e();
        CloudGfxPresetPolicy.Values[] invalid = {
                null,
                new CloudGfxPresetPolicy.Values(0,14,1,2),
                new CloudGfxPresetPolicy.Values(101,14,1,2),
                new CloudGfxPresetPolicy.Values(80,100,1,2),
                new CloudGfxPresetPolicy.Values(80,14,10,2),
                new CloudGfxPresetPolicy.Values(80,14,1,99)
        };
        for (CloudGfxPresetPolicy.Values bad : invalid) {
            assertEquals(expected, value.d(caps, (q,r,s,t) -> bad).e());
        }
        assertEquals(expected, value.d(caps, (q,r,s,t) -> {throw new IllegalStateException("fixture");}).e());
    }
}
