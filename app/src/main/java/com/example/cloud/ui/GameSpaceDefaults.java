package com.example.cloud.ui;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Optional profile defaults, pinned once from the same verified generation as
 * the cloud UI. Native operation bounds and disabled-state sentinels remain
 * separate from these product defaults. Before the UI loads, local recovery
 * uses the previous safe defaults and never enables a graphics/touch feature. */
public final class GameSpaceDefaults {
    private static final String ENTRY = "guarly-cloud/game-space-defaults.json";
    private static final int MAX_BYTES = 4096;
    private static final GameSpaceDefaults BASELINE =
            new GameSpaceDefaults(70, 10, 0, 3, 1.4f);
    private static volatile GameSpaceDefaults current = BASELINE;

    public final int resolutionPercent;
    public final int saturationTenths;
    public final int colorOption;
    public final int fpsOption;
    public final float touchSensitivityDefault;

    private GameSpaceDefaults(int resolutionPercent, int saturationTenths,
                              int colorOption, int fpsOption, float sensitivity) {
        this.resolutionPercent = resolutionPercent;
        this.saturationTenths = saturationTenths;
        this.colorOption = colorOption;
        this.fpsOption = fpsOption;
        this.touchSensitivityDefault = sensitivity;
    }

    public static GameSpaceDefaults current() {
        return current;
    }

    public static boolean matchesBaselinePreset(int resolutionPercent, int fpsOption) {
        return resolutionPercent == BASELINE.resolutionPercent && fpsOption == BASELINE.fpsOption;
    }

    /** Only the cloud runtime can publish defaults, after all artifact and
     * resource checks complete. Parsing alone does not change process state. */
    static void pin(GameSpaceDefaults verified) {
        current = verified;
    }

    static GameSpaceDefaults readFromVerifiedJar(File jar) throws IOException, JSONException {
        try (ZipFile zip = new ZipFile(jar)) {
            ZipEntry entry = zip.getEntry(ENTRY);
            if (entry == null || entry.isDirectory() || entry.getSize() <= 0
                    || entry.getSize() > MAX_BYTES) {
                throw new IOException("Game Space defaults missing or invalid");
            }
            try (InputStream input = zip.getInputStream(entry)) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream((int) entry.getSize());
                byte[] buffer = new byte[1024];
                for (int read; (read = input.read(buffer)) != -1;) {
                    if (bytes.size() + read > MAX_BYTES) {
                        throw new IOException("Game Space defaults exceed their allowed size");
                    }
                    bytes.write(buffer, 0, read);
                }
                if (bytes.size() != entry.getSize()) {
                    throw new IOException("Game Space defaults incomplete");
                }
                return parse(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
            }
        }
    }

    static GameSpaceDefaults parse(String raw) throws JSONException {
        JSONObject json = new JSONObject(raw);
        integer(json, "schema", 1, 1);
        JSONObject gfx = json.getJSONObject("graphicsPreset");
        int resolution = integer(gfx, "resolutionPercent", 50, 90);
        if (resolution % 5 != 0) {
            throw new JSONException("Invalid resolution preset step");
        }
        int saturation = integer(gfx, "saturationTenths", 8, 20);
        int color = integer(gfx, "colorOption", 0, 2);
        int fps = integer(gfx, "fpsOption", 0, 3);
        Object rawSensitivity = json.get("touchSensitivityDefault");
        if (!(rawSensitivity instanceof Number)) {
            throw new JSONException("Invalid touch sensitivity default");
        }
        double sensitivity = ((Number) rawSensitivity).doubleValue();
        if (!Double.isFinite(sensitivity) || sensitivity < 1.0 || sensitivity > 5.0) {
            throw new JSONException("Touch sensitivity default outside installed capability");
        }
        return new GameSpaceDefaults(resolution, saturation, color, fps, (float) sensitivity);
    }

    private static int integer(JSONObject object, String name, int min, int max) throws JSONException {
        Object raw = object.get(name);
        if (!(raw instanceof Number)) {
            throw new JSONException("Invalid Game Space integer: " + name);
        }
        double number = ((Number) raw).doubleValue();
        int value = (int) number;
        if (!Double.isFinite(number) || number != value || value < min || value > max) {
            throw new JSONException("Game Space integer outside installed capability: " + name);
        }
        return value;
    }
}
