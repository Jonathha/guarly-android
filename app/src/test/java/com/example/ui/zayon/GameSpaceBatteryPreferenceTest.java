package com.example.ui.zayon;

import android.app.Application;
import android.content.Context;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class GameSpaceBatteryPreferenceTest {
    @Test public void cloudToggleIsReadByExistingNativeEngineWithoutPretendingApplied() {
        Context context = RuntimeEnvironment.getApplication();
        android.content.SharedPreferences preferences = context.getSharedPreferences("zayon_hemat_baterai", 0);
        preferences.edit().clear().commit();
        assertFalse(BatterySaver.isBatterySaverOn(context));
        assertTrue(GameSpaceBatteryPreference.toggle(context));
        assertTrue(BatterySaver.isBatterySaverOn(context));
        assertFalse(preferences.getBoolean("applied", false));
        assertFalse(GameSpaceBatteryPreference.toggle(context));
        assertFalse(BatterySaver.isBatterySaverOn(context));
    }
}
