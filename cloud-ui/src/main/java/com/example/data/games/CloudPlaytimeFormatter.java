package com.example.data.games;

import android.content.Context;
import com.example.guarly.cloud.resources.R;

/** Formats real usage statistics using the active Nuvem generation's translations. */
public final class CloudPlaytimeFormatter {
    private CloudPlaytimeFormatter() {}

    public static String format(Context context, long minutes) {
        long hours = minutes / 60;
        long rest = minutes % 60;
        return hours > 0
                ? context.getString(R.string.hm_playtime_hm, hours, rest)
                : context.getString(R.string.hm_playtime_m, rest);
    }
}
