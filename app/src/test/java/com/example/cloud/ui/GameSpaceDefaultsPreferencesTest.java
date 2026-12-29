package com.example.cloud.ui;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import com.example.ui.zayon.TouchSensitivityState;
import com.example.ui.zayon.gp3;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public final class GameSpaceDefaultsPreferencesTest {
    @Test public void cloudDefaultsOnlyFillMissingSavedSensitivityValues() throws Exception {
        GameSpaceDefaults previous = GameSpaceDefaults.current();
        Context context = RuntimeEnvironment.getApplication();
        SharedPreferences prefs = context.getSharedPreferences("zayon_overlay", 0);
        prefs.edit().clear().commit();
        try {
            prefs.edit().putFloat("sensi_x0", 2.45f).putFloat("sensi_y1", 1.25f)
                    .putBoolean("sensi_global", true).putInt("sensi_zone", 3).commit();
            GameSpaceDefaults.pin(GameSpaceDefaults.parse(GameSpaceDefaultsTest.VARIANT_JSON));
            TouchSensitivityState touch = new gp3(context, 9).n0();
            assertEquals(2.45f, touch.d[0], 0f);
            assertEquals(1.25f, touch.e[1], 0f);
            assertEquals(1.8f, touch.d[1], 0f);
            assertEquals(1.8f, touch.e[0], 0f);
            assertTrue(touch.a);
            assertFalse(touch.b);
            assertEquals(3, touch.c);
            assertFalse(prefs.contains("sensi_x1"));
            assertFalse(prefs.contains("sensi_y0"));
            assertEquals(2.45f, prefs.getFloat("sensi_x0", 0f), 0f);
            assertEquals(1.25f, prefs.getFloat("sensi_y1", 0f), 0f);
        } finally {
            GameSpaceDefaults.pin(previous);
            prefs.edit().clear().commit();
        }
    }
}
