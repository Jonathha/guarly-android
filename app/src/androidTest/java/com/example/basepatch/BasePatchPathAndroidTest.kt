package com.example.basepatch

import android.system.Os
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Exercise real Android filesystem behavior, including a link whose target
 * does not exist (which java.io.File.exists() cannot identify). */
@RunWith(AndroidJUnit4::class)
class BasePatchPathAndroidTest {
    @Test fun rejectsDanglingAndExistingSymlinksWithoutChangingTargets() {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir.canonicalFile
        val directory = File.createTempFile("basepatch-path-", ".test", cache).also {
            assertTrue(it.delete())
            assertTrue(it.mkdir())
        }
        val missing = File(directory, "missing")
        val regular = File(directory, "regular")
        val dangling = File(directory, "dangling.part")
        val existing = File(directory, "existing.part")
        try {
            regular.writeText("baseline")
            assertTrue(BasePatchStore.safePath(missing))
            assertTrue(BasePatchStore.safePath(regular))
            Os.symlink(missing.path, dangling.path)
            Os.symlink(regular.path, existing.path)
            assertFalse("Dangling symlink is not a missing file", BasePatchStore.safePath(dangling))
            assertFalse("Existing symlink is not an ordinary patch", BasePatchStore.safePath(existing))
            assertFalse(missing.exists())
            assertEquals("baseline", regular.readText())
        } finally {
            // Delete only the fixture links, then their known local targets.
            dangling.delete()
            existing.delete()
            regular.delete()
            missing.delete()
            directory.delete()
        }
    }
}
