package com.example.ui.zayon;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.SystemClock;
import com.example.guarly.cloud.resources.R;
import com.example.ui.zayon.gamespace.BatteryIconView;
import com.example.ui.zayon.gamespace.TempRangeView;
import java.util.Locale;

/** Original battery page ticker, now owned by the cloud battery page. */
public final class CloudBatteryTicker implements Runnable {
    private final rc page;
    public CloudBatteryTicker(rc page){this.page=page;}
    @Override public void run(){updateBattery(page);}
    private void updateBattery(rc page) {
        if (!page.f0 || page.g0) return;
        Intent battery = page.a.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery != null) {
            int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            int percent = level < 0 || scale <= 0 ? -1 : Math.round(level * 100f / scale);
            int plug = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
            boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL
                    || (status == BatteryManager.BATTERY_STATUS_UNKNOWN && plug != 0);
            int millivolts = battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
            if (millivolts > 0 && millivolts < 100) millivolts *= 1000;
            page.D.setText(millivolts > 0
                    ? String.format(Locale.US, "%.2f V", millivolts / 1000f).replace('.', ',') : "—");
            updateLevel(page, percent, charging);
            float current = updateCurrent(page, charging);
            updateEstimate(page, percent, charging);
            updateHealth(page, battery.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN));
            updateTemperature(page, battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE));
            updateCharger(page, charging, plug, millivolts, current);
        } else {
            updateTemperature(page, Integer.MIN_VALUE);
        }
        page.e.postDelayed(this, 1000L);
    }

    private static void updateLevel(rc page, int percent, boolean charging) {
        int color = charging ? page.N : page.M;
        page.i.setBorderColor(charging ? page.U : page.V);
        page.n.setImageResource(charging ? R.drawable.ic_battery_charging_full : R.drawable.ic_battery_5_bar);
        page.n.setColorFilter(color);
        page.q.setText(charging ? R.string.gs_batt_charging : R.string.gs_batt_discharging);
        page.q.setTextColor(color);
        page.r.setText(percent < 0 ? "—" : String.valueOf(percent));
        BatteryIconView icon = page.K;
        if (icon.s != charging) {
            icon.s = charging;
            icon.invalidate();
        }
        float fraction = Math.max(0f, Math.min(1f, percent / 100f));
        if (icon.q != fraction) {
            icon.q = fraction;
            hd.d(icon.t);
            icon.t = ValueAnimator.ofFloat(icon.r, fraction).setDuration(500L);
            icon.t.setInterpolator(AnimInterpolators.h);
            icon.t.addUpdateListener(animation -> { icon.r = ((Float) animation.getAnimatedValue()).floatValue(); icon.invalidate(); });
            icon.t.start();
        }
    }

    private static float updateCurrent(rc page, boolean charging) {
        if (charging != page.s0) {
            page.s0 = charging;
            page.q0 = page.r0 = 0;
            page.t0 = null;
            page.u0 = 0L;
        }
        page.F.setText(charging ? R.string.gs_batt_current_in : R.string.gs_batt_current_out);
        int microamps = page.h == null ? Integer.MIN_VALUE
                : page.h.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        if (microamps == Integer.MIN_VALUE || microamps == 0) {
            page.E.setText("—");
            page.E.setTextColor(page.S);
            return Float.NaN;
        }
        float milliamps = Math.abs(microamps) / 1000f;
        page.p0[page.r0] = milliamps;
        page.r0 = (page.r0 + 1) % page.p0.length;
        page.q0 = Math.min(page.q0 + 1, page.p0.length);
        page.E.setText(String.format(rc.x0, charging ? "+%,d mA" : "−%,d mA", Math.round(milliamps)));
        page.E.setTextColor(charging ? page.N : page.T);
        return milliamps;
    }

    private static void updateEstimate(rc page, int percent, boolean charging) {
        page.s.setText(charging ? R.string.gs_batt_est_full : R.string.gs_batt_est_remaining);
        if (charging && percent >= 100) {
            page.t.setText(R.string.gs_batt_full);
            return;
        }
        long minutes = -1;
        if (charging && Build.VERSION.SDK_INT >= 28 && page.h != null) {
            long remaining = page.h.computeChargeTimeRemaining();
            if (remaining > 0) minutes = remaining / 60000L;
        }
        // Average only samples from the current charging/discharging period.
        if (minutes < 0 && page.h != null && page.q0 >= 5) {
            float sum = 0f;
            for (int index = 0; index < page.q0; index++) sum += page.p0[index];
            float mean = sum / page.q0;
            int counter = page.h.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
            if (counter > 0 && mean > 10f && (!charging || percent > 0)) {
                float remainingMah = counter / 1000f;
                if (charging) remainingMah *= (100f - percent) / percent;
                minutes = Math.round(60f * remainingMah / mean);
            }
        }
        if (minutes < 0) page.t.setText("—");
        else if (minutes < 60) page.t.setText(page.b.getString(R.string.gs_batt_est_min, minutes));
        else page.t.setText(page.b.getString(R.string.gs_batt_est_hm, minutes / 60, minutes % 60));
    }

    private static void updateHealth(rc page, int health) {
        int label;
        int color = page.P;
        switch (health) {
            case BatteryManager.BATTERY_HEALTH_GOOD:
                label = R.string.gs_health_good;
                color = page.N;
                break;
            case BatteryManager.BATTERY_HEALTH_COLD:
                label = R.string.gs_health_cold;
                color = page.O;
                break;
            case BatteryManager.BATTERY_HEALTH_OVERHEAT:
                label = R.string.gs_health_overheat;
                break;
            case BatteryManager.BATTERY_HEALTH_DEAD:
                label = R.string.gs_health_dead;
                break;
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE:
                label = R.string.gs_health_overvoltage;
                break;
            default:
                page.G.setText("—");
                page.G.setTextColor(page.S);
                return;
        }
        page.G.setText(label);
        page.G.setTextColor(color);
    }

    private static void updateTemperature(rc page, int tenths) {
        long now = SystemClock.elapsedRealtime();
        if (tenths != Integer.MIN_VALUE && Float.isNaN(page.k0)) {
            page.k0 = page.l0 = page.m0 = tenths / 10f;
            page.j0 = now;
        }
        long minutes = Float.isNaN(page.k0) ? 0 : (now - page.j0) / 60000L;
        page.u.setText(page.b.getString(R.string.gs_batt_temp_session, minutes));
        TempRangeView range = page.L;
        if (tenths == Integer.MIN_VALUE) {
            page.C.setText("—");
            page.v.setText("—");
            page.C.setTextColor(page.S);
            page.v.setTextColor(page.Q);
            page.o.setColorFilter(page.Q);
            if (!Float.isNaN(range.t)) {
                hd.d(range.A);
                hd.d(range.B);
                range.t = Float.NaN;
                range.invalidate();
            }
            return;
        }
        float temp = tenths / 10f;
        page.l0 = Math.min(page.l0, temp);
        page.m0 = Math.max(page.m0, temp);
        page.n0 += temp;
        page.o0++;
        int color = temp < 40 ? page.N : temp < 45 ? page.O : page.P;
        page.C.setText(rc.b(temp) + "°C");
        page.C.setTextColor(color);
        page.o.setColorFilter(color);
        page.v.setText(temp < 40 ? R.string.gs_temp_normal : temp < 45 ? R.string.gs_temp_warm : R.string.gs_temp_hot);
        page.v.setTextColor(color);
        page.H.setText(rc.b(page.k0) + "°");
        page.I.setText(rc.b((float) (page.n0 / page.o0)) + "°");
        page.J.setText(rc.b(page.m0) + "°C");

        float min = TempRangeView.a(page.l0);
        float max = TempRangeView.a(page.m0);
        float marker = TempRangeView.a(temp);
        range.z = color;
        if (Float.isNaN(range.t)) {
            range.w = range.t = min;
            range.x = range.u = max;
            range.y = range.v = marker;
        } else {
            if (min != range.w || max != range.x) {
                range.w = min;
                range.x = max;
                hd.d(range.A);
                range.A = ValueAnimator.ofFloat(0f, 1f).setDuration(600L);
                range.A.setInterpolator(AnimInterpolators.h);
                range.A.addUpdateListener(new ViewValueAnimatorListener(range, range.t, range.u, 1));
                range.A.start();
            }
            if (marker != range.y) {
                range.y = marker;
                hd.d(range.B);
                range.B = hd.t(range.v, marker, 600L, 0L, AnimInterpolators.a, value -> {
                    range.v = value;
                    range.invalidate();
                });
            }
        }
        range.invalidate();
    }

    private static void updateCharger(rc page, boolean charging, int plug, int millivolts, float milliamps) {
        long now = SystemClock.elapsedRealtime();
        if (charging && !page.v0 && (page.u0 == 0 || now - page.u0 >= 5000L)) {
            page.v0 = true;
            page.u0 = now;
            page.f.execute(() -> CloudPageSensors.charger(page));
        }
        float watts = charging && millivolts > 0 ? millivolts * milliamps / 1_000_000f : Float.NaN;
        boolean fast = charging && (watts >= 15f || page.t0 != null);
        page.x.setText(!charging ? R.string.gs_fc_not_charging : fast ? R.string.gs_fc_active : R.string.gs_not_supported);
        page.x.setTextColor(fast ? page.M : page.Q);
        page.p.setColorFilter(fast ? page.M : page.Q);
        page.m.setBg(fast ? page.W : page.X);
        page.y.setTextColor(fast ? page.M : page.R);
        page.y.setText(Float.isNaN(watts) ? "—" : watts < 10f ? rc.b(watts) + " W" : Math.round(watts) + " W");
        page.z.setText(!charging ? "—" : plug == BatteryManager.BATTERY_PLUGGED_WIRELESS
                ? page.b.getString(R.string.gs_fc_plug_wireless) : page.i0 ? "USB-C" : "USB");
        page.A.setText(!charging ? "—" : page.t0 != null ? page.t0
                : fast ? "—" : page.b.getString(R.string.gs_fc_proto_standard));
        page.B.setText(!charging ? R.string.gs_fc_note_idle : fast ? R.string.gs_fc_note_detected : R.string.gs_fc_note_none);
    }

}
