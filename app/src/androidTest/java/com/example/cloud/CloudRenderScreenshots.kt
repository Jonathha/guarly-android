package com.example.cloud

import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue

internal object CloudRenderScreenshots {
    fun write(bitmap: Bitmap, directory: File, fixture: String, slot: String) {
        val destination = File(directory, "cloud-render-${fixture.removeSuffix(".jar")}$slot.png")
        FileOutputStream(destination).use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
