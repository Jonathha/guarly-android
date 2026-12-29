package com.example.cloud.ui;

import com.example.ui.zayon.GfxDeviceCapabilities;
import com.example.ui.zayon.GfxGameConfig;
import com.example.ui.zayon.TouchSensitivityState;

import org.json.JSONException;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public final class GameSpaceDefaultsTest {
    private static final String BASE_JSON = "{"
            + "\"schema\":1,\"graphicsPreset\":{\"resolutionPercent\":70,"
            + "\"saturationTenths\":10,\"colorOption\":0,\"fpsOption\":3},"
            + "\"touchSensitivityDefault\":1.4}";
    static final String VARIANT_JSON = "{"
            + "\"schema\":1,\"graphicsPreset\":{\"resolutionPercent\":80,"
            + "\"saturationTenths\":12,\"colorOption\":1,\"fpsOption\":2},"
            + "\"touchSensitivityDefault\":1.8}";
    private GameSpaceDefaults before;
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Before public void rememberCurrent() {
        before = GameSpaceDefaults.current();
    }

    @After public void restoreCurrent() {
        GameSpaceDefaults.pin(before);
    }

    @Test public void actualPackagedPolicyIsValidForInstalledParser() throws Exception {
        // :app:testDebugUnitTest receives the actual ui-classes.jar produced by
        // cloudUiReleaseClasses. Do not assert a particular product default:
        // compatible changes to the source asset are intentional updates.
        String path = "guarly-cloud/game-space-defaults.json";
        File copied = folder.newFile();
        try (InputStream resource = GameSpaceDefaultsTest.class.getClassLoader().getResourceAsStream(path)) {
            assertNotNull("Required Game Space defaults absent from the compiled cloud module", resource);
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(copied))) {
                zip.putNextEntry(new ZipEntry(path));
                resource.transferTo(zip);
                zip.closeEntry();
            }
        }
        // The bytes from the real artifact traverse the exact installed JAR
        // reader, including size, schema and capability validation.
        assertNotNull(GameSpaceDefaults.readFromVerifiedJar(copied));
    }

    @Test public void baselineRetainsExistingBehavior() throws Exception {
        GameSpaceDefaults.pin(GameSpaceDefaults.parse(BASE_JSON));
        GfxGameConfig initial = GfxGameConfig.c(null);
        assertEquals(70, initial.q);
        assertEquals(10, initial.r);
        assertEquals(0, initial.s);
        assertEquals(3, initial.t);
        assertTrue(initial.f());
        assertTrue(initial.a());
        assertFalse(initial.p);
        assertArrayEquals(new float[]{1.4f,1.4f,1.4f,1.4f},
                new TouchSensitivityState().d, 0f);
    }

    @Test public void verifiedJarValuesReachRealGraphicsAndTouchModels() throws Exception {
        GameSpaceDefaults pinBeforeReading = GameSpaceDefaults.current();
        File jar = artifact("guarly-cloud/game-space-defaults.json", VARIANT_JSON);
        GameSpaceDefaults parsed = GameSpaceDefaults.readFromVerifiedJar(jar);
        assertSame(pinBeforeReading, GameSpaceDefaults.current());
        GameSpaceDefaults.pin(parsed);

        GfxGameConfig initial = GfxGameConfig.c(null);
        assertEquals(80, initial.q);
        assertEquals(2, initial.t);
        assertEquals(10, initial.r);
        assertEquals(0, initial.s);
        assertFalse(initial.p);
        assertTrue(initial.a());
        assertTrue(initial.f());

        GfxGameConfig preset = GfxGameConfig.defaultsForExplicitPreset();
        assertEquals(80, preset.q);
        assertEquals(12, preset.r);
        assertEquals(1, preset.s);
        assertEquals(2, preset.t);
        // Preset and initial defaults must not enable the feature on their own.
        assertTrue(preset.a());
        assertFalse(preset.p);
        preset.p = true;
        GfxDeviceCapabilities supported = new GfxDeviceCapabilities();
        supported.a = supported.b = supported.c = supported.d = true;
        GfxGameConfig applied = preset.d(supported);
        assertEquals(80, applied.d);
        assertEquals(12, applied.b);
        assertEquals(1, applied.c);
        assertEquals(2, applied.e);

        GfxGameConfig unavailable = preset.d(new GfxDeviceCapabilities());
        assertEquals(100, unavailable.d);
        assertEquals(10, unavailable.b);
        assertEquals(-1, unavailable.c);
        assertEquals(4, unavailable.e);

        TouchSensitivityState touch = new TouchSensitivityState();
        float[] expected = {1.8f,1.8f,1.8f,1.8f};
        assertArrayEquals(expected, touch.d, 0f);
        assertArrayEquals(expected, touch.e, 0f);
        assertFalse(touch.a);
        assertFalse(touch.b);
        assertEquals(1, touch.c);
        touch.d[0] = 2.2f;
        assertEquals(2.2f, touch.a().d[0], 0f);
        assertEquals(1.8f, new TouchSensitivityState().d[0], 0f);
    }

    @Test public void completeSavedValuesWinAndAreNotDiscardedByCoincidingNewDefault() throws Exception {
        GameSpaceDefaults.pin(GameSpaceDefaults.parse(BASE_JSON));
        GfxGameConfig saved = GfxGameConfig.c(null);
        saved.q = 80;
        saved.t = 2;
        String serialized = saved.e();
        GameSpaceDefaults.pin(GameSpaceDefaults.parse(VARIANT_JSON));
        GfxGameConfig restored = GfxGameConfig.c(serialized);
        assertEquals(serialized, restored.e());
        assertFalse(restored.f()); // GfxProfileApplier.v() must not remove it.
        saved.q = 65;
        saved.r = 11;
        saved.s = 2;
        saved.t = 1;
        serialized = saved.e();
        assertEquals(serialized, GfxGameConfig.c(serialized).e());
    }

    @Test public void legacyMissingOptionalFieldsAndBrokenPreferenceUseCurrentDefaults() throws Exception {
        GameSpaceDefaults.pin(GameSpaceDefaults.parse(VARIANT_JSON));
        GfxGameConfig legacy = GfxGameConfig.c("0,10,-1,100,4,0,0,0,0,0,0,0,1,0,0");
        assertEquals(80, legacy.q);
        assertEquals(2, legacy.t);
        assertTrue(legacy.f());
        assertEquals(80, GfxGameConfig.c("bad").q);
        assertTrue(GfxGameConfig.c("bad").f());
    }

    @Test public void invalidOrMissingAssetNeverChangesCurrentPolicy() throws Exception {
        GameSpaceDefaults initial = GameSpaceDefaults.current();
        for (String invalid : new String[]{
                VARIANT_JSON.replace("\"schema\":1", "\"schema\":2"),
                VARIANT_JSON.replace("\"resolutionPercent\":80", "\"resolutionPercent\":82"),
                VARIANT_JSON.replace("\"saturationTenths\":12", "\"saturationTenths\":21"),
                VARIANT_JSON.replace("\"colorOption\":1", "\"colorOption\":1.5"),
                VARIANT_JSON.replace("\"fpsOption\":2", "\"fpsOption\":\"2\""),
                VARIANT_JSON.replace("\"touchSensitivityDefault\":1.8", "\"touchSensitivityDefault\":5.1")
        }) {
            try {
                GameSpaceDefaults.readFromVerifiedJar(artifact("guarly-cloud/game-space-defaults.json", invalid));
                fail("Invalid values must not be accepted");
            } catch (JSONException expected) {
                assertSame(initial, GameSpaceDefaults.current());
            }
        }
        try {
            GameSpaceDefaults.readFromVerifiedJar(artifact("guarly-cloud/other.json", VARIANT_JSON));
            fail("Missing required policy must not be accepted");
        } catch (IOException expected) {
            assertSame(initial, GameSpaceDefaults.current());
        }
        try {
            GameSpaceDefaults.readFromVerifiedJar(artifact("guarly-cloud/game-space-defaults.json", ""));
            fail("Empty required policy must not be accepted");
        } catch (IOException expected) {
            assertSame(initial, GameSpaceDefaults.current());
        }
        // A usable revision can still be selected after the candidate failed.
        GameSpaceDefaults.pin(GameSpaceDefaults.readFromVerifiedJar(
                artifact("guarly-cloud/game-space-defaults.json", BASE_JSON)));
        assertEquals(70, GfxGameConfig.c(null).q);
    }

    private File artifact(String entry, String content) throws IOException {
        File jar = folder.newFile();
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(content.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return jar;
    }
}
