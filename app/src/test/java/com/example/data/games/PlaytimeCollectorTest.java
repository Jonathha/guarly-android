package com.example.data.games;

import android.app.AppOpsManager;
import android.app.Application;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Process;
import com.example.ui.zayon.CloudResourceFixture;
import com.example.ui.zayon.gamespace.GameEntry;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Actual installed collector + downloaded implementation classes/resources,
 * with controlled Android PackageManager and UsageStats observations. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 34}, application = Application.class, shadows = PlaytimeCollectorTest.Usage.class)
public class PlaytimeCollectorTest {
    @Implements(UsageStatsManager.class)
    public static class Usage {
        static final Map<String, UsageStats> values = new HashMap<>();
        static int queries;
        static boolean fails;
        @Implementation protected Map<String, UsageStats> queryAndAggregateUsageStats(long begin, long end) {
            queries++;
            if (fails) throw new IllegalStateException("fixture usage failure");
            return new HashMap<>(values);
        }
    }

    private Context app;
    private static final String ZERO = "test.zero";
    private static final String GAME = "test.game";
    private static final String ABSENT = "test.absent";

    @Before public void prepare() {
        app = RuntimeEnvironment.getApplication();
        Usage.queries = 0;
        Usage.fails = false;
        Usage.values.clear();
        installFixture(ZERO, "Alpha", "Alpha application", ApplicationInfo.CATEGORY_UNDEFINED, false);
        installFixture(GAME, "Zeta", "Zeta application", ApplicationInfo.CATEGORY_GAME, true);
        installFixture(ABSENT, "Beta", "Beta application", ApplicationInfo.CATEGORY_UNDEFINED, false);
        installFixture(app.getPackageName(), "Self", "Self", ApplicationInfo.CATEGORY_GAME, true);
        // A second launcher activity for the same package must not duplicate the row.
        installFixture(GAME, "Zeta alternate", "Zeta application", ApplicationInfo.CATEGORY_GAME, true);
        record(ZERO, 0L);
        record(GAME, 125L * 60_000L);
    }

    private void installFixture(String pkg, String launcherLabel, String appLabel,
                                int category, boolean flagged) {
        Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        ApplicationInfo info = new ApplicationInfo();
        info.packageName = pkg;
        info.nonLocalizedLabel = appLabel;
        if (Build.VERSION.SDK_INT >= 26) info.category = category;
        if (flagged) info.flags |= ApplicationInfo.FLAG_IS_GAME;
        ActivityInfo activity = new ActivityInfo();
        activity.packageName = pkg;
        activity.name = pkg + "." + launcherLabel.replace(' ', '_');
        activity.applicationInfo = info;
        activity.enabled = true;
        ResolveInfo resolved = new ResolveInfo();
        resolved.activityInfo = activity;
        resolved.nonLocalizedLabel = launcherLabel;
        shadowOf(app.getPackageManager()).addResolveInfoForIntent(launch, resolved);
    }

    private void record(String pkg, long millis) {
        UsageStats stats = ReflectionHelpers.callConstructor(UsageStats.class);
        ReflectionHelpers.setField(stats, "mPackageName", pkg);
        ReflectionHelpers.setField(stats, "mTotalTimeInForeground", millis);
        Usage.values.put(pkg, stats);
    }

    private void permission(boolean allowed) {
        AppOpsManager ops = app.getSystemService(AppOpsManager.class);
        shadowOf(ops).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(),
                app.getPackageName(), allowed ? AppOpsManager.MODE_ALLOWED : AppOpsManager.MODE_IGNORED);
    }

    @Test public void permissionDenialDoesNotQueryAndLeavesEveryDurationUnknown() {
        permission(false);
        List<PlaytimeCollector.ObservedApp> rows = PlaytimeCollector.INSTANCE.observeLaunchable(
                app, Set.of(ZERO, GAME, ABSENT, app.getPackageName()), false);
        assertEquals(0, Usage.queries);
        assertEquals(3, rows.size());
        for (PlaytimeCollector.ObservedApp row : rows) {
            assertNull(row.getPlaytimeMinutes());
            assertNotEquals(app.getPackageName(), row.getPackageName());
            if (Build.VERSION.SDK_INT < 26) assertNull(row.getCategory());
        }
        assertTrue(PlaytimeCollector.INSTANCE.observeLaunchable(app, Set.of(), false).isEmpty());
        assertEquals(0, Usage.queries);
    }

    @Test public void observedZeroIsNotMissingAndProjectionNeverInventsRows() {
        permission(true);
        List<PlaytimeCollector.ObservedApp> rows = PlaytimeCollector.INSTANCE.observeLaunchable(
                app, Set.of(ZERO, GAME, ABSENT), false);
        assertEquals(1, Usage.queries);
        assertEquals(3, rows.size());
        Map<String, PlaytimeCollector.ObservedApp> byPackage = new HashMap<>();
        for (PlaytimeCollector.ObservedApp row : rows) byPackage.put(row.getPackageName(), row);
        assertEquals(Long.valueOf(0), byPackage.get(ZERO).getPlaytimeMinutes());
        assertEquals(Long.valueOf(125), byPackage.get(GAME).getPlaytimeMinutes());
        assertNull(byPackage.get(ABSENT).getPlaytimeMinutes());
        assertEquals("Alpha", byPackage.get(ZERO).getLabel());
        List<CloudGameCatalog.Entry> projection = CloudGameCatalog.project(rows, false, java.util.Locale.US);
        assertEquals(List.of(ZERO, ABSENT, GAME),
                projection.stream().map(CloudGameCatalog.Entry::getPackageName).collect(java.util.stream.Collectors.toList()));
        assertTrue(projection.get(0).isGameCandidate());
        List<CloudGameCatalog.Entry> gameSpace = CloudGameCatalog.project(rows, true, java.util.Locale.US);
        assertFalse(gameSpace.get(0).isGameCandidate());
        assertTrue(gameSpace.get(2).isGameCandidate());
        Context cloud = CloudResourceFixture.resourceContext(app);
        Map<String, GameEntry> gameRows = new HashMap<>();
        for (GameEntry row : CloudGameCatalog.gameSpaceEntries(cloud)) gameRows.put(row.a, row);
        assertEquals("Alpha application", gameRows.get(ZERO).b);
        assertEquals(CloudPlaytimeFormatter.format(cloud, 0), gameRows.get(ZERO).d);
        assertEquals(CloudPlaytimeFormatter.format(cloud, 125), gameRows.get(GAME).d);
        assertEquals("—", gameRows.get(ABSENT).d);
        assertNull(gameRows.get(app.getPackageName()));
    }

    @Test public void missingGameSpaceIconKeepsSquareBitmapContract() {
        android.graphics.Bitmap icon = CloudGameCatalog.renderGameSpaceIcon(app, "test.missing.icon", 32);
        assertEquals(32, icon.getWidth());
        assertEquals(32, icon.getHeight());
    }

    @Test public void usageFailureCannotTurnUnknownIntoZero() {
        permission(true);
        Usage.fails = true;
        List<PlaytimeCollector.ObservedApp> rows = PlaytimeCollector.INSTANCE.observeLaunchable(
                app, Set.of(ZERO, GAME), false);
        assertEquals(1, Usage.queries);
        assertEquals(2, rows.size());
        for (PlaytimeCollector.ObservedApp row : rows) assertNull(row.getPlaytimeMinutes());
        assertEquals("—", CloudGameCatalog.displayPlaytime(app, null));
    }
}
