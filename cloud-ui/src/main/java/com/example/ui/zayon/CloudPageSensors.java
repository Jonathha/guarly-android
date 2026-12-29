package com.example.ui.zayon;
import com.example.guarly.cloud.resources.R;
import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

/** Original thermal/charger presentation callbacks. The fixed privileged query stays on host. */
final class CloudPageSensors {
    static void charger(rc page){
        String protocol=GameSpaceCapabilityQuery.chargerProtocol(page.g);
        page.e.post(() -> { page.v0=false; if(!page.g0 && page.s0 && page.u0!=0) page.t0=protocol; });
    }
    static void temperature(qm0 page){
        float temp=readTemperature(page);
        page.e.post(() -> showTemperature(page,temp));
    }
    private static float readTemperature(qm0 page) {
        if (page.l0 == null) {
            ArrayList<String> paths = new ArrayList<>();
            File[] zones = new File("/sys/class/thermal").listFiles(new fq(1));
            if (zones != null) {
                for (File zone : zones) {
                    String type = qm0.b(new File(zone, "type"));
                    if (type == null) continue;
                    String name = type.toLowerCase(Locale.US);
                    if (!name.contains("cpu") && !name.contains("tsens")) continue;
                    String path = new File(zone, "temp").getPath();
                    if (!Float.isNaN(qm0.i(path))) paths.add(path);
                    if (paths.size() == 8) break;
                }
            }
            page.l0 = paths.toArray(new String[0]);
        }
        float hottest = Float.NaN;
        for (String path : page.l0) {
            float temp = qm0.i(path);
            if (Float.isNaN(hottest) || temp > hottest) hottest = temp;
        }
        if (!Float.isNaN(hottest)) return hottest;
        float[] battery = gq.a(page.a);
        return battery == null ? Float.NaN : battery[0];
    }

    private static void showTemperature(qm0 page, float temp) {
        if (!page.e0 || page.f0) return;
        if (Float.isNaN(temp)) {
            page.r.setText("—");
            page.s.setText("—");
            page.s.setTextColor(page.N);
            page.p.setColorFilter(page.N);
            page.o.setBorderColor(page.K);
            return;
        }
        int degrees = Math.round(temp);
        int color = degrees < 40 ? page.P : degrees < 45 ? page.Q : page.R;
        page.r.setText(degrees + "°C");
        page.s.setText(degrees < 40 ? R.string.gs_temp_normal : degrees < 45 ? R.string.gs_temp_warm : R.string.gs_temp_hot);
        page.s.setTextColor(color);
        page.p.setColorFilter(color);
        page.o.setBorderColor(degrees < 40 ? page.S : degrees < 45 ? page.T : page.U);
    }

}
