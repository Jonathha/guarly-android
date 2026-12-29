package com.example.ui.zayon;

import android.app.Application;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import com.example.cloud.ui.CloudUiResourceContext;
import com.example.guarly.cloud.resources.R;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

/** Uses the actual generated resource archive, not host XML or a synthetic screen. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 35}, application = Application.class)
public class CloudUiResourceContextTest {
    private static Context configured(Context host, String language, int orientation) {
        Configuration configuration = new Configuration(host.getResources().getConfiguration());
        configuration.setLocale(Locale.forLanguageTag(language));
        configuration.orientation = orientation;
        return host.createConfigurationContext(configuration);
    }

    @Test public void actualCloudArchiveInflatesRealLayoutAndSharedResourceIds() {
        Context host = RuntimeEnvironment.getApplication();
        Resources base = host.getResources();
        Context pt = CloudResourceFixture.resourceContext(configured(host, "pt-BR", Configuration.ORIENTATION_LANDSCAPE));
        Context en = CloudResourceFixture.resourceContext(configured(host, "en", Configuration.ORIENTATION_PORTRAIT));
        assertNotSame(base, pt.getResources());
        assertSame(base, host.getResources());
        assertEquals(host.getPackageName(), pt.getPackageName());
        assertEquals("com.example.guarly.cloud.resources",
                pt.getResources().getResourcePackageName(R.layout.gs_restart));
        assertEquals(com.example.R.color.zy_accent, R.color.zy_accent);
        assertEquals(0, base.getIdentifier("gs_restart", "layout", host.getPackageName()));
        View restart = LayoutInflater.from(pt).inflate(R.layout.gs_restart, null, false);
        assertNotNull(restart.findViewById(R.id.rs_scrim));
        ZyBox skip = restart.findViewById(R.id.rs_skip);
        assertNotNull(skip);
        assertEquals(pt.getColor(R.color.zy_white_06), skip.j);
        assertEquals(14f * pt.getResources().getDisplayMetrics().density, skip.h, 0.1f);
        assertEquals("Só jogar", firstText(skip));
        View englishRestart = LayoutInflater.from(en).inflate(R.layout.gs_restart, null, false);
        assertEquals("Just play", firstText(englishRestart.findViewById(R.id.rs_skip)));
        for (int i = 0; i < 3; i++) {
            assertEquals("Só jogar", pt.getString(R.string.gs_rs_skip));
            assertEquals("Just play", en.getString(R.string.gs_rs_skip));
            assertNotNull(pt.getDrawable(R.drawable.ic_zayon_mark));
            assertNotNull(en.getDrawable(R.drawable.ic_zayon_mark));
        }
        assertEquals(Configuration.ORIENTATION_LANDSCAPE, pt.getResources().getConfiguration().orientation);
        assertEquals(Configuration.ORIENTATION_PORTRAIT, en.getResources().getConfiguration().orientation);
        assertSame(base, host.getResources());
    }

    @Test public void wrapperReconfigurationOnlyChangesItsOwnScopedResources() {
        Context host = RuntimeEnvironment.getApplication();
        Resources base = host.getResources();
        Context pt = CloudResourceFixture.resourceContext(configured(host, "pt-BR", Configuration.ORIENTATION_LANDSCAPE));
        Configuration next = new Configuration(pt.getResources().getConfiguration());
        next.setLocale(Locale.ENGLISH);
        next.orientation = Configuration.ORIENTATION_PORTRAIT;
        Context localized = pt.createConfigurationContext(next);
        assertEquals("Just play", localized.getString(R.string.gs_rs_skip));
        assertEquals("Só jogar", pt.getString(R.string.gs_rs_skip));
        assertSame(pt.getClassLoader(), localized.getClassLoader());
        Context nested = new ContextWrapper(pt);
        assertSame(nested, CloudResourceFixture.resourceContext(nested));
        assertTrue(CloudUiResourceContext.refresh(nested, next));
        assertEquals("Just play", nested.getString(R.string.gs_rs_skip));
        assertEquals(Configuration.ORIENTATION_PORTRAIT, nested.getResources().getConfiguration().orientation);
        next.setLocale(Locale.forLanguageTag("pt-BR"));
        next.orientation = Configuration.ORIENTATION_LANDSCAPE;
        assertTrue(CloudUiResourceContext.refresh(nested, next));
        assertEquals("Só jogar", nested.getString(R.string.gs_rs_skip));
        assertEquals("Just play", localized.getString(R.string.gs_rs_skip));
        assertFalse(CloudUiResourceContext.refresh(host, next));
        assertSame(base, host.getResources());
    }

    /** The real GameSpace Android shell uses AppCompatActivity. Catch inflater
     * Factory2/theme/resource-table interactions rather than only Application inflation. */
    public static class AppCompatFixture extends AppCompatActivity {
        @Override public void onCreate(Bundle state) {
            setTheme(com.example.R.style.Theme_Zayon_GameSpace);
            super.onCreate(state);
        }
    }

    @Test public void gameSpaceLayoutInflatesWithRealAppCompatInflater() {
        try (org.robolectric.android.controller.ActivityController<AppCompatFixture> controller =
                     Robolectric.buildActivity(AppCompatFixture.class).setup()) {
            AppCompatFixture activity = controller.get();
            Context ui = CloudResourceFixture.resourceContext(activity);
            View screen = LayoutInflater.from(ui).inflate(R.layout.activity_game_space, null, false);
            assertEquals(R.id.gs_root, screen.getId());
            assertNotNull(screen.findViewById(R.id.gs_screen));
            assertNotNull(screen.findViewById(R.id.gs_tab_game));
            activity.setContentView(screen);
            assertNotNull(activity.findViewById(R.id.gs_root));
            assertEquals(0, activity.getResources().getIdentifier("activity_game_space", "layout", activity.getPackageName()));
        }
    }

    private static String firstText(ViewGroup parent) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child instanceof TextView) return ((TextView) child).getText().toString();
            if (child instanceof ViewGroup) {
                String result = firstText((ViewGroup) child);
                if (result != null) return result;
            }
        }
        return null;
    }
}
