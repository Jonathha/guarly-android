package com.example.cloud

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CloudNativeBundleTest {
    @get:Rule val folder = TemporaryFolder()

    private fun elf(abi: String): ByteArray {
        val wide = abi in setOf("arm64-v8a","x86_64")
        val size = if (wide) 64 else 52
        val machine = mapOf("arm64-v8a" to 183,"armeabi-v7a" to 40,"x86" to 3,"x86_64" to 62).getValue(abi)
        val bytes = ByteArray(size)
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.put(byteArrayOf(0x7f,0x45,0x4c,0x46,if(wide)2 else 1,1,1))
        b.putShort(16,3); b.putShort(18,machine.toShort()); b.putInt(20,1)
        b.putShort(if(wide)52 else 40,size.toShort())
        return bytes
    }
    private fun zipBytes(entries: Map<String, ByteArray>, stored: Boolean = true): ByteArray {
        val buffer = ByteArrayOutputStream()
        ZipOutputStream(buffer).use { zip ->
            entries.toSortedMap().forEach { (name, bytes) ->
                val entry = ZipEntry(name).apply {
                    // DOS timestamp, no extra fields, no data descriptor.
                    setTime(946684800000L)
                    if (stored) {
                        method = ZipEntry.STORED
                        size = bytes.size.toLong(); compressedSize = size
                        crc = CRC32().apply { update(bytes) }.value
                    }
                }
                zip.putNextEntry(entry);zip.write(bytes);zip.closeEntry()
            }
        }
        return buffer.toByteArray()
    }
    private fun archive(bytes: ByteArray, abis: List<String>, id: String = "fixture-native"): CloudNativeBundle.Archive {
        val file = folder.newFile().apply { writeBytes(bytes); assertTrue(setReadOnly()) }
        return CloudNativeBundle.Archive(id,file,CloudStore.sha256(file),file.length(),abis)
    }
    private fun native(entries: Map<String, ByteArray>, abis: List<String>, id: String = "fixture-native", stored: Boolean = true) =
        archive(zipBytes(entries,stored),abis,id)
    private fun baseline() = CLOUD_NATIVE_ABIS.associate { "lib/$it/libguarly_manual_touch.so" to elf(it) } +
        ("lib/arm64-v8a/libzycore.so" to elf("arm64-v8a")) +
        ("lib/arm64-v8a/libspake2.so" to elf("arm64-v8a"))
    private fun failed(block: () -> Any?) {
        try { block(); fail("Expected malformed or unauthorized native archive rejection") }
        catch (_: IllegalArgumentException) { }
        catch (_: IllegalStateException) { }
        catch (_: java.io.IOException) { }
    }

    @Test fun securityEngineHasExactIndependentInventory() {
        val entries = CLOUD_NATIVE_ABIS.associate { "lib/$it/libguarly_security.so" to elf(it) }
        val approved = native(entries,CLOUD_NATIVE_ABIS.sorted(),"security-engine")
        CloudNativeBundle.validate(listOf(approved))
        failed { CloudNativeBundle.validate(listOf(native(entries - "lib/x86/libguarly_security.so",CLOUD_NATIVE_ABIS.sorted(),"security-engine"))) }
        failed { CloudNativeBundle.validate(listOf(native(entries + ("lib/x86/libextra.so" to elf("x86")),CLOUD_NATIVE_ABIS.sorted(),"security-engine"))) }
        failed { CloudNativeBundle.validate(listOf(native(entries,CLOUD_NATIVE_ABIS.sorted(),"fixture-other"))) }
    }

    @Test fun nativeInventoryIsVerifiedAndOnlyProcessAbiIsExtracted() {
        val module = native(baseline(),CLOUD_NATIVE_ABIS.sorted(),"native-features")
        CloudNativeBundle.validate(listOf(module))
        val cache = folder.newFolder()
        val x86 = requireNotNull(CloudNativeBundle.extract(listOf(module),"x86_64",cache))
        assertEquals(setOf("guarly_manual_touch"),x86.libraries.keys)
        assertEquals(listOf("libguarly_manual_touch.so"),x86.directory.listFiles()!!.map { it.name })
        val touch = requireNotNull(x86.libraries.getValue("guarly_manual_touch").verifiedFile())
        assertArrayEquals(elf("x86_64"),touch.readBytes())
        assertFalse(touch.canWrite())
        val arm = requireNotNull(CloudNativeBundle.extract(listOf(module),"arm64-v8a",cache))
        assertEquals(setOf("zycore","guarly_manual_touch","spake2"),arm.libraries.keys)
        assertNotEquals(x86.directory,arm.directory)
        assertArrayEquals(elf("arm64-v8a"),arm.libraries.getValue("zycore").file.readBytes())
        CloudNativeBundle.prune(cache,arm.directory)
        assertFalse(x86.directory.exists())
        assertTrue(arm.libraries.getValue("zycore").verifiedFile()!!.isFile)
    }

    @Test fun malformedOrUntrustedNativeArchivesNeverLeaveExtractedFiles() {
        val good = mapOf("lib/x86_64/libengine.so" to elf("x86_64"))
        val cache = folder.newFolder()
        val candidates = listOf(
            native(mapOf("../libengine.so" to elf("x86_64")),listOf("x86_64")),
            native(mapOf("lib/x86_64/libengine.so" to elf("arm64-v8a")),listOf("x86_64")),
            native(mapOf("lib/x86_64/libintegrity_guard.so" to elf("x86_64")),listOf("x86_64")),
            native(mapOf("lib/x86_64/libzycore.so" to elf("x86_64")),listOf("x86_64")),
            native(mapOf("lib/x86_64/libspake2.so" to elf("x86_64")),listOf("x86_64")),
            native(baseline().filterKeys { it != "lib/arm64-v8a/libspake2.so" },CLOUD_NATIVE_ABIS.sorted(),"native-features"),
            native(mapOf("lib/x86_64/libengine.so" to elf("x86_64")),listOf("arm64-v8a","x86_64")),
            native(good,listOf("x86_64"),stored = false),
            native(baseline().filterKeys { it != "lib/x86/libguarly_manual_touch.so" },CLOUD_NATIVE_ABIS.sorted(),"native-features"),
            native(good,listOf("x86_64")).copy(sha256="f".repeat(64))
        )
        for (candidate in candidates) {
            failed { CloudNativeBundle.extract(listOf(candidate),"x86_64",cache) }
            assertTrue(cache.listFiles()!!.isEmpty())
        }
        val a = native(good,listOf("x86_64"),"a")
        val b = native(good,listOf("x86_64"),"b")
        failed { CloudNativeBundle.validate(listOf(a,b)) }
        failed { CloudNativeBundle.extract(listOf(a,b),"x86_64",cache) }
        assertTrue(cache.listFiles()!!.isEmpty())
    }

    @Test fun localCentralMismatchCrcAndTrailingBytesRejected() {
        val good = zipBytes(mapOf("lib/x86_64/libengine.so" to elf("x86_64")))
        val nameLength = "lib/x86_64/libengine.so".length
        val changedPayload = good.copyOf().apply { this[30+nameLength+7] = 1 }
        val changedCentral = good.copyOf().apply {
            // One STORED 64-byte ELF; central starts after the local name/data.
            val central = 30 + nameLength + 64
            this[central+46] = 'x'.code.toByte()
        }
        val symlink = good.copyOf().apply {
            val central = 30 + nameLength + 64
            this[central+5] = 3 // Unix creator
            this[central+41] = 0xA0.toByte() // S_IFLNK external attributes
        }
        for (bytes in listOf(changedPayload,changedCentral,symlink,good+byteArrayOf(0))) {
            failed { CloudNativeBundle.validate(listOf(archive(bytes,listOf("x86_64")))) }
        }
    }

    @Test fun serviceExtractionCanRequestExactlyOneLibraryAndDetectTamperedCopy() {
        val module = native(baseline(),CLOUD_NATIVE_ABIS.sorted(),"native-features")
        val cache = folder.newFolder()
        val selected = requireNotNull(CloudNativeBundle.extract(listOf(module),"arm64-v8a",cache,"guarly_manual_touch"))
        assertEquals(setOf("guarly_manual_touch"),selected.libraries.keys)
        val lib = selected.libraries.getValue("guarly_manual_touch")
        assertNotNull(lib.verifiedFile())
        assertTrue(lib.file.setWritable(true))
        lib.file.writeBytes(elf("x86_64"))
        assertTrue(lib.file.setReadOnly())
        assertNull(lib.verifiedFile())
        failed { CloudNativeBundle.extract(listOf(module),"x86_64",cache,"zycore") }
    }
}
