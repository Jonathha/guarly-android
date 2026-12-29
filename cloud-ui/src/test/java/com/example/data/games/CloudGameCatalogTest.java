package com.example.data.games;

import android.content.pm.ApplicationInfo;
import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.Test;
import static org.junit.Assert.*;

public class CloudGameCatalogTest {
    @Test public void preservesExistingClassificationsAndSortOrderWithNullableFacts() {
        for (Integer category : new Integer[]{null, ApplicationInfo.CATEGORY_GAME,
                ApplicationInfo.CATEGORY_UNDEFINED, ApplicationInfo.CATEGORY_AUDIO}) {
            for (boolean flagged : new boolean[]{false,true}) {
                PlaytimeCollector.ObservedApp seen = new PlaytimeCollector.ObservedApp(
                        "pkg", "Label", null, category, flagged);
                boolean home = flagged || category == null || category == ApplicationInfo.CATEGORY_GAME
                        || category == ApplicationInfo.CATEGORY_UNDEFINED;
                boolean gs = flagged || (category != null && category == ApplicationInfo.CATEGORY_GAME);
                CloudGameCatalog.Entry a = CloudGameCatalog.project(List.of(seen), false, Locale.US).get(0);
                CloudGameCatalog.Entry b = CloudGameCatalog.project(List.of(seen), true, Locale.US).get(0);
                assertEquals(home, a.isGameCandidate());
                assertEquals(gs, b.isGameCandidate());
                assertNull(a.getPlaytimeMinutes());
                assertNull(b.getPlaytimeMinutes());
                assertEquals(seen.getPackageName(), a.getPackageName());
            }
        }

        List<PlaytimeCollector.ObservedApp> source = new ArrayList<>(List.of(
                new PlaytimeCollector.ObservedApp("z", "Zeta", null, 0, true),
                new PlaytimeCollector.ObservedApp("a", "Árvore", 0L, -1, false),
                new PlaytimeCollector.ObservedApp("b", "Beta", 61L, 1, false)));
        for (Locale locale : List.of(Locale.US, Locale.forLanguageTag("pt-BR"), Locale.forLanguageTag("sv-SE"))) {
            List<PlaytimeCollector.ObservedApp> expected = new ArrayList<>(source);
            Collator collator = Collator.getInstance(locale);
            expected.sort((a,b)->collator.compare(a.getLabel(), b.getLabel()));
            List<CloudGameCatalog.Entry> projected = CloudGameCatalog.project(source, false, locale);
            for (int index=0; index<expected.size(); index++) {
                assertEquals(expected.get(index).getPackageName(), projected.get(index).getPackageName());
                assertEquals(expected.get(index).getLabel(), projected.get(index).getLabel());
                assertEquals(expected.get(index).getPlaytimeMinutes(), projected.get(index).getPlaytimeMinutes());
            }
        }
        assertEquals("z", source.get(0).getPackageName());
    }
}
