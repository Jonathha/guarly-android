package com.example.cloud

import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.CRC32

/** The signed archive is the authorization unit. Extraction is a separate
 * bounded operation, never a permission to execute unsigned or arbitrary paths. */
internal object CloudNativeBundle {
    private const val MAX_BYTES = 250_000_000L
    private const val MAX_ENTRIES = 1024
    private const val MAX_NAME_BYTES = 256
    private val LIB_NAME = Regex("[A-Za-z0-9_]+")
    private val ENTRY = Regex("lib/(arm64-v8a|armeabi-v7a|x86|x86_64)/lib([A-Za-z0-9_]+)[.]so")
    private val BOOTSTRAP = setOf("integrity_guard", "key_ui")
    private val MACHINES = mapOf("arm64-v8a" to 183, "armeabi-v7a" to 40, "x86" to 3, "x86_64" to 62)

    data class Archive(val moduleId: String, val file: File, val sha256: String,
                       val bytes: Long, val abis: List<String>) {
        fun verify() {
            require(SHA256.matches(sha256) && bytes in 1..MAX_BYTES &&
                abis.isNotEmpty() && abis.size == abis.toSet().size && abis.all(CLOUD_NATIVE_ABIS::contains))
            require(file.isFile && !file.canWrite() && file.length() == bytes && CloudStore.sha256(file) == sha256) {
                "Artefato nativo da Nuvem não autenticado."
            }
        }
    }
    data class Library(val archive: Archive, val file: File, val hash: String, val bytes: Long) {
        fun verifiedFile(): File? = file.takeIf {
            it.canonicalFile == it.absoluteFile && it.isFile && !it.canWrite() && it.length() == bytes &&
                runCatching { CloudStore.sha256(it) == hash }.getOrDefault(false)
        }
    }
    data class NativeSet(val directory: File, val libraries: Map<String, Library>)
    private data class Header(val name: String, val offset: Long, val flags: Int, val crc: Long, val bytes: Long)
    private fun ByteArray.at() = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
    private fun ByteBuffer.u16(i: Int) = getShort(i).toInt() and 0xffff
    private fun ByteBuffer.u32(i: Int) = getInt(i).toLong() and 0xffffffffL
    private fun read(input: RandomAccessFile, n: Int) = ByteArray(n).also { input.readFully(it) }
    private fun shaHex(digest: MessageDigest) = digest.digest().joinToString("") { "%02x".format(it) }

    fun safeName(name: String) = name.length in 1..128 && LIB_NAME.matches(name) && name !in BOOTSTRAP

    internal fun elfMatches(header: ByteArray, abi: String): Boolean {
        val wide = abi == "arm64-v8a" || abi == "x86_64"
        val size = if (wide) 64 else 52
        if (header.size < size || MACHINES[abi] == null) return false
        if (!header.copyOfRange(0, 4).contentEquals(byteArrayOf(0x7f, 0x45, 0x4c, 0x46)) ||
            header[4].toInt() != (if (wide) 2 else 1) || header[5].toInt() != 1 || header[6].toInt() != 1) return false
        return header.at().let {
            it.u16(16) == 3 && it.u16(18) == MACHINES[abi] && it.u32(20) == 1L &&
                it.u16(if (wide) 52 else 40) == size
        }
    }

    private fun verifyDirectory(directory: File): File {
        val canonical = directory.canonicalFile
        require(canonical.isDirectory || canonical.mkdirs()) { "Pasta de bibliotecas Nuvem indisponível." }
        return canonical
    }

    private fun readArchive(archive: Archive, abi: String?, stage: File?,
                            requested: String?, allPaths: MutableSet<String>,
                            selected: MutableMap<String, Library>) {
        archive.verify()
        val records = ArrayList<Header>()
        val present = mutableSetOf<String>()
        val localPaths = mutableSetOf<String>()
        var expanded = 0L
        RandomAccessFile(archive.file, "r").use { input ->
            fun readSig() = read(input,4).at().u32(0)
            while (true) {
                val offset = input.filePointer
                val first = readSig()
                if (first == 0x02014b50L) { input.seek(offset); break }
                require(first == 0x04034b50L && records.size < MAX_ENTRIES) { "Cabeçalho ZIP nativo inválido." }
                val h = read(input,26).at()
                val flags = h.u16(2); val method = h.u16(4)
                val crc = h.u32(10); val bytes = h.u32(14); val nameBytes = h.u16(22)
                require(h.u16(0) <= 20 && flags in listOf(0, 0x800) && method == 0 &&
                    bytes == h.u32(18) && bytes in 52..MAX_BYTES && h.u16(24) == 0 && nameBytes in 1..MAX_NAME_BYTES)
                val raw = read(input, nameBytes)
                require(raw.all { (it.toInt() and 0xff) in 0x20..0x7e })
                val name = String(raw, Charsets.US_ASCII)
                val match = requireNotNull(ENTRY.matchEntire(name)) { "Caminho de biblioteca Nuvem inválido." }
                val entryAbi = match.groupValues[1]
                val libraryName = match.groupValues[2]
                require(safeName(libraryName) && entryAbi in archive.abis &&
                    (libraryName !in setOf("zycore", "spake2") || entryAbi == "arm64-v8a") &&
                    (records.isEmpty() || records.last().name < name) && localPaths.add(name) && allPaths.add(name))
                val headerSize = if (entryAbi == "arm64-v8a" || entryAbi == "x86_64") 64 else 52
                require(bytes >= headerSize && input.filePointer + bytes <= input.length())
                expanded += bytes
                require(expanded <= MAX_BYTES)
                present.add(entryAbi)
                records.add(Header(name,offset,flags,crc,bytes))

                val selectedFile = if (stage != null && entryAbi == abi && (requested == null || requested == libraryName))
                    File(stage,"lib$libraryName.so") else null
                require(selectedFile == null || (!selectedFile.exists() && selectedFile.canonicalFile == selectedFile.absoluteFile &&
                    selectedFile.parentFile == stage))
                val digest = MessageDigest.getInstance("SHA-256")
                val actualCrc = CRC32()
                val output = selectedFile?.let(::FileOutputStream)
                try {
                    if (selectedFile != null) require(selectedFile.setReadOnly())
                    val head = read(input, headerSize)
                    require(elfMatches(head,entryAbi)) { "Biblioteca Nuvem incompatível com a ABI declarada." }
                    actualCrc.update(head); digest.update(head); output?.write(head)
                    var remaining = bytes - headerSize
                    val buffer = ByteArray(64 * 1024)
                    while (remaining > 0) {
                        val count = minOf(buffer.size.toLong(),remaining).toInt()
                        input.readFully(buffer,0,count)
                        actualCrc.update(buffer,0,count); digest.update(buffer,0,count); output?.write(buffer,0,count)
                        remaining -= count
                    }
                    require(actualCrc.value == crc)
                    output?.fd?.sync()
                    if (selectedFile != null) {
                        val hash = shaHex(digest)
                        require(selectedFile.length() == bytes && !selectedFile.canWrite() && CloudStore.sha256(selectedFile) == hash)
                        require(selected.put(libraryName, Library(archive,selectedFile,hash,bytes)) == null)
                    }
                } finally { output?.close() }
            }
            val centralStart = input.filePointer
            require(records.isNotEmpty() && present == archive.abis.toSet())
            if (archive.moduleId == "security-engine") {
                require(archive.abis.toSet() == CLOUD_NATIVE_ABIS)
                require(localPaths == CLOUD_NATIVE_ABIS.map { "lib/$it/libguarly_security.so" }.toSet())
            } else {
                require(localPaths.none { it.endsWith("/libguarly_security.so") })
            }
            if (archive.moduleId == "native-features") {
                if (archive.abis == listOf("arm64-v8a")) {
                    require(localPaths == setOf("lib/arm64-v8a/libzycore.so", "lib/arm64-v8a/libspake2.so"))
                } else {
                    // Historical inventory inspection only; new production
                    // manifests reject this older ABI set before extraction.
                    require(archive.abis.toSet() == CLOUD_NATIVE_ABIS)
                    require(CLOUD_NATIVE_ABIS.all { "lib/$it/libguarly_manual_touch.so" in localPaths })
                    require("lib/arm64-v8a/libzycore.so" in localPaths && "lib/arm64-v8a/libspake2.so" in localPaths)
                }
            }
            for (record in records) {
                require(readSig() == 0x02014b50L)
                val c = read(input,42).at()
                val external = c.u32(34)
                val unix = (c.u16(0) shr 8) == 3
                val type = (external ushr 16) and 0xf000
                require(c.u16(2) <= 20 && c.u16(4) == record.flags && c.u16(6) == 0 &&
                    c.u32(12) == record.crc && c.u32(16) == record.bytes && c.u32(20) == record.bytes &&
                    c.u16(24) == record.name.length && c.u16(26) == 0 && c.u16(28) == 0 && c.u16(30) == 0 &&
                    c.u32(38) == record.offset && (external and 0x10L) == 0L &&
                    (!unix || type in setOf(0L,0x8000L)))
                require(read(input,c.u16(24)).contentEquals(record.name.toByteArray(Charsets.US_ASCII)))
            }
            val endOffset = input.filePointer
            require(readSig() == 0x06054b50L)
            val e = read(input,18).at()
            require(e.u16(0) == 0 && e.u16(2) == 0 && e.u16(4) == records.size && e.u16(6) == records.size &&
                e.u32(8) == endOffset-centralStart && e.u32(12) == centralStart && e.u16(16) == 0 && input.filePointer == input.length())
        }
        // Check that no path/contents changed in the signed archive during parsing.
        archive.verify()
    }

    /** Validate the complete native closure before activation or pointer moves,
     * without writing extracted files or executing code. */
    fun validate(archives: List<Archive>) {
        val allPaths = mutableSetOf<String>()
        val unused = mutableMapOf<String, Library>()
        archives.sortedBy(Archive::moduleId).forEach { readArchive(it,null,null,null,allPaths,unused) }
    }

    /** All supported archives are parsed, including entries for other ABIs. The
     * current ABI is extracted into a unique private directory and is only
     * returned once the whole signed closure has passed. No load occurs here. */
    fun extract(archives: List<Archive>, abi: String, cache: File, requested: String? = null): NativeSet? {
        if (archives.isEmpty()) return null
        require(abi in CLOUD_NATIVE_ABIS && (requested == null || safeName(requested)))
        val root = verifyDirectory(cache)
        val stage = File.createTempFile("native-", ".stage", root)
        require(stage.delete() && stage.mkdir() && stage.canonicalFile == stage.absoluteFile)
        val allPaths = mutableSetOf<String>()
        val libraries = LinkedHashMap<String, Library>()
        var complete = false
        try {
            archives.sortedBy(Archive::moduleId).forEach { readArchive(it,abi,stage,requested,allPaths,libraries) }
            require(requested == null || libraries.containsKey(requested)) { "Biblioteca Nuvem indisponível para a ABI." }
            complete = true
            return NativeSet(stage,libraries.toMap())
        } finally { if (!complete) discard(stage) }
    }

    /** Only generated staging directories with exact file names are deleted.
     * Do not follow symlinks or touch the signed object store. */
    private fun discard(dir: File) {
        if (dir.canonicalFile != dir.absoluteFile) return
        dir.listFiles()?.forEach { file ->
            if (file.canonicalFile == file.absoluteFile && file.isFile && file.name.startsWith("lib") &&
                file.name.endsWith(".so") && safeName(file.name.removePrefix("lib").removeSuffix(".so"))) file.delete()
        }
        dir.delete()
    }

    /** Called only after the application has pinned its one generation. The
     * shell service extracts independently into its own private directory. */
    fun prune(cache: File, keep: File?) {
        val root = cache.canonicalFile
        root.listFiles()?.filter { it != keep && it.isDirectory && it.name.matches(Regex("native-[0-9]+[.]stage")) }
            ?.forEach(::discard)
    }
}
