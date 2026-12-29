package com.example.ui.zayon;
import android.content.Context;
import java.io.File;
import java.io.BufferedReader;
import java.io.FileReader;
import java.util.Locale;
import android.content.SharedPreferences;
import com.zayon.optimize.core.ZyCore;

/** Native capability query shared with cloud presentation; does not change graphics policy. */
public final class GameSpaceCapabilityQuery {
    private GameSpaceCapabilityQuery(){}
    public static GfxDeviceCapabilities texture(Context context) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects == null ? GfxProfileApplier.q() : effects.queryTextureCapability(context);
    }
    private static final String[] CHARGER_PATHS = {"/sys/class/power_supply/usb/usb_type",
            "/sys/class/power_supply/usb/real_type", "/sys/class/power_supply/usb/type",
            "/sys/class/power_supply/charger/real_type"};
    private static String readLine(File file) {
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) { return reader.readLine(); }
        catch (Exception unavailable) { return null; }
    }
    public static String chargerProtocol(PrivilegeManager manager) {
        StringBuilder types = new StringBuilder();
        for (String path : CHARGER_PATHS) {
            String type = readLine(new File(path));
            if (type != null) types.append(type).append('\n');
        }
        if (types.length() == 0 && manager.n() != null) {
            StringBuilder command = new StringBuilder("cat");
            for (String path : CHARGER_PATHS) command.append(' ').append(path);
            types.append(manager.l(command.append(" 2>/dev/null").toString()).a);
        }
        // usb_type lists supported modes and brackets the one in use.
        StringBuilder active = new StringBuilder();
        for (String line : types.toString().split("\n")) {
            int start = line.indexOf('[');
            int end = line.indexOf(']');
            active.append(start >= 0 && end > start ? line.substring(start + 1, end) : line).append(' ');
        }
        String value = active.toString().toUpperCase(Locale.US);
        if (value.contains("PPS")) return "PD / PPS";
        if (value.contains("PD")) return "PD";
        if (value.contains("HVDCP") || value.contains("QC")) return "QC";
        return null;
    }

}
