package com.example.cloud

import android.app.Application
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CloudRevisionTest {
    @get:Rule val folder = TemporaryFolder()
    private val base = CloudBase("a".repeat(64), 716, "b".repeat(64))
    private val key = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    private val proofKey = KeyPairGenerator.getInstance("EC").apply {
        initialize(java.security.spec.ECGenParameterSpec("secp256r1"))
    }.generateKeyPair()
    private fun signProof(bytes: ByteArray) = Signature.getInstance("SHA256withECDSA").run {
        initSign(proofKey.private); update(bytes); sign()
    }
    private fun hash(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it) }
    private fun enc(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    private fun sign(bytes: ByteArray) = Signature.getInstance("Ed25519").run {
        initSign(key.private); update(bytes); sign()
    }
    private fun decode(token: String, expected: CloudBase) = CloudManifest.verify(token, expected) { bytes, sig ->
        Signature.getInstance("Ed25519").run { initVerify(key.public); update(bytes); verify(sig) }
    }
    private fun revision(n: Int) = "00000000-0000-4000-8000-${n.toString().padStart(12,'0')}"
    private fun payload(n: Int, files: List<ByteArray>, host: CloudBase = base): JSONObject = JSONObject()
        .put("schema",1).put("appId","com.jonathha.ffgameoptimizer").put("revisionId",revision(n))
        .put("generation",n).put("hostContract",host.host)
        .put("purpose","guarly-cloud-manifest-v1")
        .put("base",JSONObject().put("versionCode",host.code).put("apkSha256",host.apk))
        .put("sourceCommit","a".repeat(40)).put("createdAt","2026-12-24T00:00:00.000Z")
        .put("modules",JSONArray(files.mapIndexed { idx, bytes ->
            JSONObject().put("id",if(idx == 0) "ui-shell" else "module-$idx")
                .put("name","Module $idx").put("kind","dex-jar")
                .put("sha256",hash(bytes)).put("sizeBytes",bytes.size)
                .put("dependencies", JSONArray(if(idx == 0) (1 until files.size).map { "module-$it" } else emptyList<String>())).put("minSdk",24).put("abis",JSONArray())
        }))
    private fun signed(json: JSONObject): String {
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        return enc(bytes) + "." + enc(sign(bytes))
    }
    private fun manifest(n: Int, files: List<ByteArray>) = decode(signed(payload(n,files)),base)
    private fun store(dir: File = folder.root) = CloudStore(dir,base,::decode)
    private fun install(store: CloudStore, m: CloudManifest, bytes: List<ByteArray>) {
        m.modules.zip(bytes).forEach { (module, data) ->
            store.partial(module.hash).writeBytes(data)
            store.commitObject(module)
        }
        store.stage(m)
    }

    private fun nativeZip(omit: String? = null, security: Boolean = false): ByteArray {
        val entries = if (security) CLOUD_NATIVE_ABIS.map { "lib/$it/libguarly_security.so" to it } else CLOUD_NATIVE_ABIS.map { "lib/$it/libguarly_manual_touch.so" to it } +
            listOf("lib/arm64-v8a/libzycore.so" to "arm64-v8a", "lib/arm64-v8a/libspake2.so" to "arm64-v8a")
        val result = ByteArrayOutputStream()
        ZipOutputStream(result).use { zip ->
            entries.sortedBy { it.first }.filter { it.first != omit }.forEach { (name,abi) ->
                val wide = abi == "arm64-v8a" || abi == "x86_64"
                val length = if (wide) 64 else 52
                val machine = mapOf("arm64-v8a" to 183,"armeabi-v7a" to 40,"x86" to 3,"x86_64" to 62).getValue(abi)
                val data = ByteArray(length)
                ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).apply {
                    put(byteArrayOf(0x7f,0x45,0x4c,0x46,if(wide)2 else 1,1,1))
                    putShort(16,3); putShort(18,machine.toShort()); putInt(20,1)
                    putShort(if(wide)52 else 40,length.toShort())
                }
                zip.putNextEntry(ZipEntry(name).apply {
                    setTime(946684800000L); method = ZipEntry.STORED
                    size = length.toLong(); compressedSize = size
                    crc = CRC32().apply { update(data) }.value
                })
                zip.write(data); zip.closeEntry()
            }
        }
        return result.toByteArray()
    }
    private fun nativePayload(n: Int, files: List<ByteArray>): JSONObject =
        payload(n,files).apply {
            getJSONArray("modules").getJSONObject(0).put("dependencies",JSONArray(listOf("native-features")))
            getJSONArray("modules").getJSONObject(1).put("id","native-features").put("kind","native-zip")
                .put("abis",JSONArray(CLOUD_NATIVE_ABIS.sorted()))
        }

    @Test fun touchFreeProductionRejectsRetiredInventoryWithoutChangingSignatureChecks() {
        val files = listOf("UI".toByteArray(), nativeZip(), nativeZip(security = true))
        val json = nativePayload(50, files)
        val mods = json.getJSONArray("modules")
        mods.getJSONObject(0).put("dependencies", JSONArray(listOf("native-features", "security-engine")))
        mods.getJSONObject(1).put("dependencies", JSONArray(listOf("security-engine")))
        mods.getJSONObject(2).put("id", "security-engine").put("kind", "native-zip")
            .put("abis", JSONArray(CLOUD_NATIVE_ABIS.sorted()))
        json.put("apkCatalog", JSONObject().put("sha256", "f".repeat(64)).put("sizeBytes", 1000))
        val production = CloudStore(folder.root, base, ::decode, requireTouchFreeFeatures = true,
            requireSecurityStage = true)
        assertFalse(production.verifyOffer(decode(signed(json), base)))
        mods.getJSONObject(1).put("abis", JSONArray(listOf("arm64-v8a")))
        val current = decode(signed(json), base)
        assertTrue(current.hasRetiredTouchFreeFeatures())
        assertTrue(production.verifyOffer(current))
        mods.getJSONObject(0).put("dependencies", JSONArray(listOf("security-engine")))
        assertFalse(production.verifyOffer(decode(signed(json), base)))
    }

    @Test fun stageEightRequiresCatalogAndIndependentNativeDependency() {
        val ui = "UI".toByteArray()
        val engine = nativeZip(security = true)
        val native = nativeZip()
        val catalog = ("official-fixture".repeat(12)).toByteArray()
        val files = listOf(ui,native,engine)
        val json = nativePayload(8,files)
        val mods = json.getJSONArray("modules")
        mods.getJSONObject(0).put("dependencies",JSONArray(listOf("native-features","security-engine")))
        mods.getJSONObject(1).put("dependencies",JSONArray(listOf("security-engine")))
        mods.getJSONObject(2).put("id","security-engine").put("kind","native-zip")
            .put("abis",JSONArray(CLOUD_NATIVE_ABIS.sorted()))
        val live = CloudStore(folder.root,base,::decode,requireNativeFeatures = true,requireSecurityStage = true)
        val withoutCatalog = decode(signed(json),base)
        assertFalse(live.verifyOffer(withoutCatalog))
        json.put("apkCatalog",JSONObject().put("sha256",hash(catalog)).put("sizeBytes",catalog.size))
        val verified = decode(signed(json),base)
        assertTrue(verified.hasSecurityStage())
        assertTrue(live.verifyOffer(verified))
        assertThrows(IllegalArgumentException::class.java) { install(live,verified,files) }
        val obj = requireNotNull(verified.apkCatalog).objectModule()
        live.partial(obj.hash).writeBytes(catalog)
        live.commitObject(obj)
        install(live,verified,files)
        assertEquals(verified.revision,live.select(verified.revision)?.revisionId)
        assertEquals("json",live.objectFile(obj.hash,obj.kind).extension)
        assertFalse(live.select(verified.revision)!!.modules.containsKey("apk-catalog"))
        live.collectGarbage(verified.revision)
        assertTrue(live.valid(obj))
        live.objectFile(obj.hash,obj.kind).delete()
        assertNull(live.active())
        assertEquals("",live.advertisedId(verified.revision))
    }

    @Test fun signedProofVersionIsRequiredOnlyByNewProductionStore() {
        val files = listOf("UI".toByteArray(),nativeZip(),nativeZip(security = true))
        val json = nativePayload(12,files)
        val mods = json.getJSONArray("modules")
        mods.getJSONObject(0).put("dependencies",JSONArray(listOf("native-features","security-engine")))
        mods.getJSONObject(1).put("dependencies",JSONArray(listOf("security-engine")))
        mods.getJSONObject(2).put("id","security-engine").put("kind","native-zip")
            .put("abis",JSONArray(CLOUD_NATIVE_ABIS.sorted()))
        json.put("apkCatalog",JSONObject().put("sha256","f".repeat(64)).put("sizeBytes",1000))
        val legacy = decode(signed(json),base)
        val live = CloudStore(folder.root,base,::decode,requireNativeFeatures=true,
            requireSecurityStage=true,requireDownloadProof=true)
        assertTrue(legacy.hasSecurityStage())
        assertNull(legacy.downloadProofVersion)
        assertFalse(live.verifyOffer(legacy))
        for (invalid in listOf(0,2,"1",true)) {
            json.put("downloadProofVersion",invalid)
            assertThrows(IllegalArgumentException::class.java) { decode(signed(json),base) }
        }
        json.put("downloadProofVersion",DOWNLOAD_PROOF_VERSION)
        val modern = decode(signed(json),base)
        assertEquals(DOWNLOAD_PROOF_VERSION,modern.downloadProofVersion)
        assertTrue(live.verifyOffer(modern))
        val attempt = FakeConnection(200,emptyMap(),ByteArrayInputStream(
            """{"success":true,"confirmed":true}""".toByteArray()))
        val measurement = requireNotNull(modern.apkCatalog).hash
        CloudTransport.confirm(offer(modern),modern,measurement,{true},::signProof) { path ->
            assertEquals("/api/cloud-update/confirm",path)
            attempt
        }
        val body = attempt.sentBody.toByteArray()
        val claims = JSONObject(String(body,Charsets.UTF_8))
        assertEquals(setOf("revisionId","catalogSha256","engineSha256","measurementSha256"),claims.keys().asSequence().toSet())
        assertEquals(measurement,claims.getString("measurementSha256"))
        val nonce = attempt.getRequestProperty("X-Guarly-Proof-Nonce")
        assertEquals(22,nonce.length)
        val signature = Base64.decode(attempt.getRequestProperty("X-Guarly-Proof-Signature"),Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val canonical = CloudRequestProof.canonical("POST","/api/cloud-update/confirm",requireNotNull(offer(modern).grant),
            attempt.getRequestProperty("X-Guarly-Proof-Time"),nonce,"","",body)
        assertTrue(Signature.getInstance("SHA256withECDSAinP1363Format").run {
            initVerify(proofKey.public); update(canonical); verify(signature)
        })
        val interrupted = FakeConnection(200,emptyMap(),object : InputStream() {
            override fun read(): Int = throw java.net.SocketException("connection reset")
        })
        assertThrows(java.net.SocketException::class.java) {
            CloudTransport.confirm(offer(modern),modern,measurement,{true},::signProof) { interrupted }
        }
        val rejection = FakeConnection(403,emptyMap(),ByteArrayInputStream(
            """{"success":false,"code":"CLOUD_CONFIRM_INVALID"}""".toByteArray()))
        val failure = assertThrows(CloudHttpError::class.java) {
            CloudTransport.confirm(offer(modern),modern,measurement,{true},::signProof) { rejection }
        }
        assertEquals("CLOUD_CONFIRM_INVALID",failure.code)
        assertNotEquals(nonce,rejection.getRequestProperty("X-Guarly-Proof-Nonce"))
        assertFalse(CloudSignalPolicy.renew(failure.status,failure.code))
        assertThrows(IllegalArgumentException::class.java) {
            CloudTransport.confirm(offer(modern),modern,"e".repeat(64),{true},::signProof) { error("no network") }
        }
    }

    @Test fun invalidCatalogAndDependencyMetadataAreRejected() {
        val files = listOf("UI".toByteArray(),nativeZip(),nativeZip(security = true))
        val json = nativePayload(9,files)
        val mods = json.getJSONArray("modules")
        mods.getJSONObject(0).put("dependencies",JSONArray(listOf("native-features","security-engine")))
        mods.getJSONObject(2).put("id","security-engine").put("kind","native-zip")
            .put("abis",JSONArray(CLOUD_NATIVE_ABIS.sorted()))
        json.put("apkCatalog",JSONObject().put("sha256","f".repeat(64)).put("sizeBytes",1000))
        assertFalse(decode(signed(json),base).hasSecurityStage())
        mods.getJSONObject(1).put("dependencies",JSONArray(listOf("security-engine")))
        assertTrue(decode(signed(json),base).hasSecurityStage())
        for (invalid in listOf(0L,99L,4_194_305L)) {
            json.put("apkCatalog",JSONObject().put("sha256","f".repeat(64)).put("sizeBytes",invalid))
            assertThrows(IllegalArgumentException::class.java) { decode(signed(json),base) }
        }
        json.put("apkCatalog",JSONObject().put("sha256",hash(files[0])).put("sizeBytes",1000))
        assertThrows(IllegalArgumentException::class.java) { decode(signed(json),base) }
    }

    @Test fun productionRequiresVerifiedNativeGraphAndRetainsPreviousCompleteRevision() {
        val live = CloudStore(folder.root,base,::decode,requireNativeFeatures = true)
        val dex = "signed fixture ui".toByteArray()
        val legacy = manifest(1,listOf(dex))
        assertFalse(live.verifyOffer(legacy))
        val firstBytes = listOf(dex,nativeZip())
        val first = decode(signed(nativePayload(2,firstBytes)),base)
        assertTrue(first.hasNativeFeatures())
        install(live,first,firstBytes)
        val pinned = requireNotNull(live.select(first.revision))
        assertEquals("zip",pinned.modules.getValue("native-features").extension)
        assertEquals("jar",pinned.modules.getValue("ui-shell").extension)
        assertEquals(mapOf("native-features" to CLOUD_NATIVE_ABIS.sorted()),pinned.nativeModules)
        assertEquals(first.token,pinned.manifestToken)
        live.healthy(first.revision)

        val incompleteBytes = listOf("candidate UI".toByteArray(),nativeZip("lib/arm64-v8a/libspake2.so"))
        val incomplete = decode(signed(nativePayload(3,incompleteBytes)),base)
        assertThrows(IllegalArgumentException::class.java) { install(live,incomplete,incompleteBytes) }
        assertEquals(first.revision,live.active()?.revisionId)
        assertFalse(live.hasStagedRevision(incomplete.revision))

        val nextBytes = listOf("updated UI".toByteArray(),nativeZip())
        val next = decode(signed(nativePayload(4,nextBytes)),base)
        install(live,next,nextBytes)
        assertEquals(next.revision,live.select(next.revision)?.revisionId)
        live.failed(next.revision)
        assertEquals(first.revision,CloudStore(folder.root,base,::decode,requireNativeFeatures = true).active()?.revisionId)
    }

    @Test fun signedNativeMetadataMustBeCanonicalAndBoundToTheAbi() {
        val files = listOf("signed fixture ui".toByteArray(),nativeZip())
        for (abis in listOf(emptyList(),listOf("x86","x86"),listOf("z80"),CLOUD_NATIVE_ABIS.sortedDescending())) {
            val invalid = nativePayload(1,files)
            invalid.getJSONArray("modules").getJSONObject(1).put("abis",JSONArray(abis))
            assertThrows(IllegalArgumentException::class.java) { decode(signed(invalid),base) }
        }
        val mixedKinds = nativePayload(1,listOf(files[1],files[1]))
        assertThrows(IllegalArgumentException::class.java) { decode(signed(mixedKinds),base) }
    }

    private class FakeConnection(private val response: Int, private val headers: Map<String,String>,
                                 private val body: InputStream) : HttpURLConnection(URL("https://fixture.invalid/object")) {
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy() = false
        override fun getResponseCode() = response
        override fun getHeaderField(name: String?) = headers[name]
        val sentBody = ByteArrayOutputStream()
        override fun getOutputStream() = sentBody
        override fun getInputStream() = body
        override fun getErrorStream() = body
    }
    private fun connection(module: CloudModule, bytes: ByteArray, offset: Int = 0, tag: String = module.hash,
                           interrupted: Boolean = false): FakeConnection {
        val body = if (!interrupted) ByteArrayInputStream(bytes.copyOfRange(offset,bytes.size)) else object:InputStream() {
            var readCount = 0
            override fun read():Int = if (readCount >= 2) throw IOException("fixture connection lost")
                else bytes[readCount++].toInt() and 255
            override fun read(b:ByteArray, off:Int, len:Int):Int {
                if (readCount >= 2) throw IOException("fixture connection lost")
                val n = minOf(2-readCount,len); System.arraycopy(bytes,readCount,b,off,n); readCount += n; return n
            }
        }
        val headers = mutableMapOf("ETag" to "\"$tag\"","Content-Length" to (bytes.size-offset).toString())
        if (offset > 0) headers["Content-Range"] = "bytes $offset-${bytes.size-1}/${bytes.size}"
        return FakeConnection(if(offset > 0)206 else 200,headers,body)
    }
    private fun offer(m: CloudManifest) = CloudOffer("available",m.revision,m.token,"fixture-grant")
    @Test fun threeOfNineAndPartialResumeWithoutRedownloadingVerifiedObjects() {
        val files = (0..8).map { "artifact-$it".toByteArray() }
        val m = manifest(1,files)
        val before = store()
        m.modules.take(3).forEachIndexed { i, module ->
            CloudTransport.fetch(offer(m),m,module,before,{true},{}, ::signProof,{connection(module,files[i])})
        }
        val fourth = m.modules[3]
        assertThrows(IOException::class.java) {
            CloudTransport.fetch(offer(m),m,fourth,before,{true},{},::signProof,{connection(fourth,files[3],interrupted=true)})
        }
        assertEquals(2L,before.partial(fourth.hash).length())
        // New store instance represents new process. Complete objects and bytes persist.
        val after = store()
        assertEquals(3,m.modules.count(after::valid))
        var opened = 0
        var resumed: FakeConnection? = null
        m.modules.forEachIndexed { i,module ->
            CloudTransport.fetch(offer(m),m,module,after,{true},{},::signProof,{ _ ->
                opened++
                connection(module,files[i],if(i==3)2 else 0).also {
                    if(i==3) {
                        resumed = it
                        assertEquals(2L,after.partial(module.hash).length())
                    }
                }
            })
        }
        assertEquals(6,opened)
        assertEquals("bytes=2-",resumed?.getRequestProperty("Range"))
        assertEquals("\"${fourth.hash}\"",resumed?.getRequestProperty("If-Range"))
        assertEquals(9,m.modules.count(after::valid))
        after.stage(m)
        assertNull(after.active())
        assertEquals(m.revision,after.select(m.revision)?.revisionId)
    }
    @Test fun resumeWithFullResponseReplacesOnlyPartialAndRejectsWrongHash() {
        val bytes = "real-bytes".toByteArray()
        val m = manifest(1,listOf(bytes))
        val module = m.modules.single()
        val store = store()
        store.partial(module.hash).writeBytes(bytes.copyOfRange(0,3))
        CloudTransport.fetch(offer(m),m,module,store,{true},{},::signProof,{connection(module,bytes)})
        assertTrue(store.valid(module))
        val next = manifest(2,listOf("fresh".toByteArray()))
        val wrong = next.modules.single()
        assertThrows(CloudIntegrityError::class.java) {
            CloudTransport.fetch(offer(next),next,wrong,store,{true},{},::signProof,{connection(wrong,"wrong".toByteArray())})
        }
        assertFalse(store.valid(wrong))
        assertFalse(store.partial(wrong.hash).exists())
        assertTrue(store.valid(module))
    }
    @Test fun interruptedFullResponseKeepsMatchingPrefixForNextRange() {
        val bytes = "complete-data".toByteArray()
        val m = manifest(1,listOf(bytes))
        val module = m.modules.single()
        val store = store()
        val prefix = bytes.copyOf(6)
        store.partial(module.hash).writeBytes(prefix)
        val progress = mutableListOf<Long>()
        assertThrows(IOException::class.java) {
            CloudTransport.fetch(offer(m),m,module,store,{true},{progress.add(it)},::signProof,
                {connection(module,bytes,interrupted=true)})
        }
        assertArrayEquals(prefix,store.partial(module.hash).readBytes())
        assertTrue(progress.all { it >= prefix.size })
        assertFalse(store.valid(module))
        CloudTransport.fetch(offer(m),m,module,store,{true},{},::signProof,
            {connection(module,bytes,prefix.size)})
        assertTrue(store.valid(module))
    }
    @Test fun interruptedFullResponseDropsMismatchedTail() {
        val bytes = "complete-data".toByteArray()
        val m = manifest(1,listOf(bytes))
        val module = m.modules.single()
        val store = store()
        store.partial(module.hash).writeBytes("corrupt".toByteArray().also { it[0] = 0 })
        assertThrows(IOException::class.java) {
            CloudTransport.fetch(offer(m),m,module,store,{true},{},::signProof,
                {connection(module,bytes,interrupted=true)})
        }
        assertArrayEquals(bytes.copyOf(2),store.partial(module.hash).readBytes())
        assertFalse(store.valid(module))
    }
    @Test fun incorrectResumeValidatorNeverAppendsToPartial() {
        val bytes = "complete-data".toByteArray()
        val m = manifest(1,listOf(bytes))
        val module=m.modules.single()
        val store=store()
        val prefix=bytes.copyOfRange(0,4)
        store.partial(module.hash).writeBytes(prefix)
        assertThrows(CloudIntegrityError::class.java) {
            CloudTransport.fetch(offer(m),m,module,store,{true},{},::signProof,{connection(module,bytes,4,tag="c".repeat(64))})
        }
        assertArrayEquals(prefix,store.partial(module.hash).readBytes())
        assertFalse(store.valid(module))
    }

    @Test fun manifestSignatureBaseDependenciesAndStaleGenerationAreChecked() {
        val bytes = listOf("hello".toByteArray())
        val m = manifest(1,bytes)
        val bad = m.token.substringBefore('.') + "." + enc(ByteArray(64))
        assertThrows(IllegalArgumentException::class.java) { decode(bad,base) }
        assertThrows(IllegalArgumentException::class.java) { decode(m.token,base.copy(apk="c".repeat(64))) }
        val cycle = payload(2,bytes)
        cycle.getJSONArray("modules").getJSONObject(0).put("dependencies",JSONArray(listOf("ui-shell")))
        assertThrows(IllegalArgumentException::class.java) { decode(signed(cycle),base) }
        val unsupported=payload(2,bytes)
        unsupported.getJSONArray("modules").getJSONObject(0).put("kind","asset")
        assertThrows(IllegalArgumentException::class.java) { decode(signed(unsupported),base) }
        val unreachable=payload(2,listOf("one".toByteArray(),"two".toByteArray()))
        unreachable.getJSONArray("modules").getJSONObject(0).put("dependencies",JSONArray())
        assertThrows(IllegalArgumentException::class.java) { decode(signed(unreachable),base) }
        val store=store()
        val newer=manifest(3,bytes)
        install(store,newer,bytes)
        assertFalse(store.verifyOffer(m))
    }
    @Test fun stageCannotReplaceCurrentUntilColdSelectionAndFailureRollsBack() {
        val a = listOf("old module".toByteArray())
        val b = listOf("new module".toByteArray())
        val old = manifest(1,a)
        val next = manifest(2,b)
        val live=store()
        install(live,old,a)
        assertEquals(old.revision,live.select(old.revision)?.revisionId)
        live.healthy(old.revision)
        install(live,next,b)
        assertEquals(old.revision,live.active()?.revisionId)
        assertEquals(next.revision,live.advertisedId(old.revision))
        assertTrue(live.hasStagedRevision(next.revision))
        val cold=store()
        // Pending module cannot activate absent Worker-authorized latest revision.
        assertEquals(old.revision,cold.select(null)?.revisionId)
        assertEquals(next.revision,cold.select(next.revision)?.revisionId)
        cold.failed(next.revision)
        assertEquals(old.revision,store().active()?.revisionId)
        assertFalse(cold.verifyOffer(next))
        assertEquals(old.revision,cold.advertisedId())
    }

    @Test fun completedInitialDownloadAdvertisesItsRevisionAndUsesCurrentAcknowledgmentOnReopen() {
        val data = listOf("downloaded interface".toByteArray())
        val first = manifest(1,data)
        val downloading = store()
        assertEquals("",downloading.advertisedId())
        install(downloading,first,data)
        assertNull(downloading.active())
        assertEquals(first.revision,downloading.advertisedId())
        var manifestVerifications = 0
        val reopened = CloudStore(folder.root,base,decoder = { token, expected ->
            manifestVerifications++
            decode(token,expected)
        })
        val reply = CloudOffer("current",first.revision,null,"fresh-authorized-grant")
        assertEquals(first.revision,reopened.advertisedId())
        manifestVerifications = 0
        assertEquals(first.revision,reopened.select(reply.acknowledgedRevision())?.revisionId)
        assertEquals(1,manifestVerifications) // a single verification inside the locked selection
        assertTrue(reopened.valid(first.modules.single()))
        reopened.healthy(first.revision)
        assertEquals(first.revision,store().advertisedId())
    }

    @Test fun completeStartupCacheOnlyChangesPresentationNotAuthorizationOrTrialState() {
        val firstBytes = listOf("initial interface".toByteArray())
        val first = manifest(1,firstBytes)
        val s = store()
        assertFalse(s.hasReadyStartupRevision(first.revision))
        val initial = CloudUpdateState.securityPreparation(false)
        assertTrue(initial.busy)
        assertTrue(initial.finalValidation)
        assertFalse(initial.cachedValidation)
        assertNull(initial.active)

        install(s,first,firstBytes)
        assertFalse(s.hasReadyStartupRevision(revision(2))) // staged but not this authorized head
        assertTrue(s.hasReadyStartupRevision(first.revision))
        assertNull(s.active()) // the visual cache lookup never changes durable selection
        val ptr = File(folder.root,"state.json").readBytes()
        val cached = CloudUpdateState.securityPreparation(true)
        assertTrue(cached.busy)
        assertTrue(cached.cachedValidation)
        assertFalse(cached.finalValidation)
        assertNull(cached.active) // mandatory Stage8 still pending
        repeat(3) { assertTrue(s.hasReadyStartupRevision(first.revision)) }
        assertArrayEquals(ptr,File(folder.root,"state.json").readBytes())

        assertEquals(first.revision,s.select(first.revision)?.revisionId)
        s.healthy(first.revision)
        // Running compatible cache while a different candidate is authorized:
        // show neutral opening until verified selection, not repeat stage eight.
        assertTrue(s.hasReadyStartupRevision(revision(2)))
        assertEquals(first.revision,s.active()?.revisionId)
        assertTrue(s.objectFile(first.modules.single().hash).delete())
        assertFalse(s.hasReadyStartupRevision(first.revision))
        assertTrue(CloudUpdateState.securityPreparation(false).finalValidation)
        // Paused/denied state must not retain a cached-validation opening.
        assertFalse(CloudUpdateState().cachedValidation)
        assertNull(CloudUpdateState().active)
    }

    @Test fun startupCacheHintRespectsRollbackAndManualHeldCandidateWithoutMutatingPointers() {
        val data = listOf("first trial".toByteArray())
        val first = manifest(1,data)
        val s=store()
        install(s,first,data)
        assertEquals(first.revision,s.select(first.revision)?.revisionId)
        assertEquals(first.revision,s.select(first.revision)?.revisionId)
        val exhausted = File(folder.root,"state.json").readBytes()
        assertFalse(s.hasReadyStartupRevision(first.revision))
        assertTrue(s.hasReadyStartupRevision(first.revision,allowHeld=true))
        assertArrayEquals(exhausted,File(folder.root,"state.json").readBytes())
        assertNull(s.select(first.revision))
        assertTrue(s.isHeld(first.revision))
        assertFalse(s.hasReadyStartupRevision(first.revision))
        assertTrue(s.hasReadyStartupRevision(first.revision,allowHeld=true))
    }

    @Test fun productionStartupCacheRequiresCompleteAuthenticatedPresentationAndAllNativeObjects() {
        val files = listOf("candidate UI".toByteArray(),nativeZip(),nativeZip(security=true))
        val catalog = ("catalog fixture".repeat(12)).toByteArray()
        val presentation = """{"labels":{"home.title":{"pt":"Início"}},"schemaVersion":1}""".toByteArray()
        val json=nativePayload(1,files)
        val mods=json.getJSONArray("modules")
        mods.getJSONObject(0).put("dependencies",JSONArray(listOf("native-features","security-engine")))
        mods.getJSONObject(1).put("dependencies",JSONArray(listOf("security-engine")))
        mods.getJSONObject(2).put("id","security-engine").put("kind","native-zip")
            .put("abis",JSONArray(CLOUD_NATIVE_ABIS.sorted()))
        json.put("apkCatalog",JSONObject().put("sha256",hash(catalog)).put("sizeBytes",catalog.size))
        json.put("downloadProofVersion",DOWNLOAD_PROOF_VERSION)
        json.put("livePresentationVersion",LIVE_PRESENTATION_VERSION)
        json.put("uiPresentation",JSONObject().put("sha256",hash(presentation)).put("sizeBytes",presentation.size))
        val verified=decode(signed(json),base)
        val live=CloudStore(folder.root,base,::decode,requireNativeFeatures=true,requireSecurityStage=true,
            requireDownloadProof=true,requireLivePresentation=true)
        live.beginTransfer(verified)
        assertFalse(live.hasReadyStartupRevision(verified.revision))
        verified.modules.zip(files).forEach { (module,bytes) ->
            live.partial(module.hash).writeBytes(bytes);live.commitObject(module)
        }
        val catalogObj=requireNotNull(verified.apkCatalog).objectModule()
        live.partial(catalogObj.hash).writeBytes(catalog);live.commitObject(catalogObj)
        assertFalse(live.hasReadyStartupRevision(verified.revision))
        val visual=requireNotNull(verified.uiPresentation).objectModule()
        val waitingVisual=live.transferProgress(verified)
        assertEquals(files.size+1,waitingVisual.total)
        assertEquals(files.size,waitingVisual.completed)
        assertEquals(files.sumOf { it.size.toLong() },waitingVisual.bytes)
        assertEquals(waitingVisual.bytes+presentation.size,waitingVisual.totalBytes)
        live.partial(visual.hash).writeBytes(presentation.copyOfRange(0,10))
        assertEquals(waitingVisual.bytes+10,live.transferProgress(verified).bytes)
        live.partial(visual.hash).writeBytes(presentation);live.commitObject(visual)
        val complete=live.transferProgress(verified)
        assertEquals(complete.total,complete.completed)
        assertEquals(complete.totalBytes,complete.bytes)
        live.stage(verified)
        assertTrue(live.hasReadyStartupRevision(verified.revision))
        assertNull(live.active())
        assertTrue(live.objectFile(visual.hash,visual.kind).delete())
        assertFalse(live.hasReadyStartupRevision(verified.revision))
    }

    @Test fun corruptionAfterCatalogAdvertisementCannotSuppressManifestRepair() {
        val a = listOf("active bytecode".toByteArray())
        val b = listOf("pending bytecode".toByteArray())
        val old = manifest(1,a); val candidate = manifest(2,b)
        val live = store(); install(live,old,a); live.select(old.revision); live.healthy(old.revision)
        install(live,candidate,b)
        val advertised = live.advertisedId(old.revision)
        assertEquals(candidate.revision,advertised)
        assertTrue(live.objectFile(candidate.modules.single().hash).delete())
        val ack = CloudOffer("current",advertised,null,"grant")
        val reopened = store()
        assertEquals(old.revision,reopened.select(ack.acknowledgedRevision())?.revisionId)
        assertFalse(reopened.hasStagedRevision(advertised))
        // The coordinator's recovery request uses this catalogue; the Worker
        // will return the available manifest instead of current for candidate.
        assertEquals(old.revision,reopened.advertisedId(old.revision))
        install(reopened,candidate,b)
        assertEquals(candidate.revision,store().select(candidate.revision)?.revisionId)
    }

    @Test fun pendingBelowStoredHighGenerationIsNotAdvertisedOrPromoted() {
        val a = listOf("active".toByteArray()); val b = listOf("pending".toByteArray())
        val old = manifest(1,a); val candidate = manifest(2,b)
        val live = store(); install(live,old,a); live.select(old.revision); live.healthy(old.revision)
        install(live,candidate,b)
        val pointer = File(folder.root,"state.json")
        pointer.writeText(JSONObject(pointer.readText()).put("highGeneration",3).toString())
        val reopened = store()
        assertFalse(reopened.hasStagedRevision(candidate.revision))
        assertEquals(old.revision,reopened.advertisedId())
        assertEquals(old.revision,reopened.select(candidate.revision)?.revisionId)
    }
    @Test fun interruptedTrialFallsBackWithoutPermanentlyRejectingRevision() {
        val a=listOf("old module".toByteArray()); val b=listOf("new module".toByteArray())
        val old=manifest(1,a); val candidate=manifest(2,b)
        val live=store(); install(live,old,a); live.select(old.revision); live.healthy(old.revision)
        install(live,candidate,b)
        assertEquals(candidate.revision,store().select(candidate.revision)?.revisionId)
        assertEquals(candidate.revision,store().select(candidate.revision)?.revisionId)
        assertEquals(old.revision,store().select(candidate.revision)?.revisionId)
        assertTrue(store().verifyOffer(candidate))
    }
    @Test fun corruptLocalObjectFallsBackAndSameSignedRevisionCanBeRepaired() {
        val a=listOf("previous".toByteArray()); val b=listOf("current".toByteArray())
        val old=manifest(1,a); val current=manifest(2,b)
        val live=store(); install(live,old,a); live.select(old.revision); live.healthy(old.revision)
        install(live,current,b)
        live.select(current.revision); live.healthy(current.revision)
        assertTrue(live.objectFile(current.modules.single().hash).delete())
        assertNull(live.active())
        assertEquals(old.revision,store().select(current.revision)?.revisionId)
        val repair=store()
        assertTrue(repair.verifyOffer(current))
        install(repair,current,b)
        assertEquals(current.revision,store().select(current.revision)?.revisionId)
    }

    @Test fun firstRestartReservationIsSingleUseAndDoesNotSpendAColdTrial() {
        val bytes = listOf("first".toByteArray())
        val first = manifest(1,bytes)
        val live = store()
        install(live, first, bytes)
        assertEquals(first.revision, live.select(first.revision)?.revisionId)
        assertTrue(live.canOfferFirstRestart(first.revision))
        assertTrue(live.canOfferFirstRestart(first.revision)) // showing a button does not claim the restart
        assertTrue(live.reserveFirstRestart(first.revision) { true })
        assertFalse(live.canOfferFirstRestart(first.revision))
        assertFalse(live.reserveFirstRestart(first.revision) { error("duplicate") })
        val cold = store()
        assertFalse(cold.canOfferFirstRestart(first.revision))
        assertFalse(cold.reserveFirstRestart(first.revision) { error("cache") })
        repeat(2) { assertEquals(first.revision, cold.select(first.revision)?.revisionId) }
        assertNull(cold.select(first.revision))
    }

    @Test fun firstRestartOfferRejectsExistingMarkerOrOlderObJournalWithoutWrites() {
        val root = folder.newFolder("cloud-install-test")
        val marker = File(folder.root, "completed-marker")
        val apk = "a".repeat(64)
        assertTrue(CloudUpdateCoordinator.firstInstallMarkerAvailable(marker, root, apk))
        val current = File(root, apk).apply { mkdir() }
        File(current, "state.json").writeText("{}")
        assertTrue(CloudUpdateCoordinator.firstInstallMarkerAvailable(marker, root, apk))
        assertFalse(marker.exists())
        val previous = File(root, "b".repeat(64)).apply { mkdir() }
        File(previous, "state.json").writeText("{}")
        assertFalse(CloudUpdateCoordinator.firstInstallMarkerAvailable(marker, root, apk))
        assertFalse(marker.exists())
        assertTrue(previous.deleteRecursively())
        marker.writeText("1")
        assertFalse(CloudUpdateCoordinator.firstInstallMarkerAvailable(marker, root, apk))
    }

    @Test fun firstInstallUnprovenTrialHoldsUntilExplicitRetryOrNewGeneration() {
        val a=listOf("first".toByteArray()); val b=listOf("newer".toByteArray())
        val first=manifest(1,a); val newer=manifest(2,b)
        val live=store(); install(live,first,a)
        assertEquals(first.revision,live.select(first.revision)?.revisionId)
        assertEquals(first.revision,store().select(first.revision)?.revisionId)
        assertEquals("",store().activeId())
        assertEquals("",store().advertisedId())
        assertNull(store().select(first.revision))
        assertTrue(store().isHeld(first.revision))
        assertEquals("",store().advertisedId())
        assertNull(store().select(first.revision))
        assertEquals(first.revision,store().select(first.revision,allowHeld=true)?.revisionId)
        // Another two incomplete launches may be OS kills, not a permanent ban.
        store().select(first.revision)
        assertNull(store().select(first.revision))
        val fresh=store(); install(fresh,newer,b)
        assertEquals(newer.revision,fresh.select(newer.revision)?.revisionId)
    }

    @Test fun firstInstallExplicitFailureAllowsOnlyDeliberateRetryWithoutLkg() {
        val a=listOf("first".toByteArray()); val first=manifest(1,a)
        val s=store(); install(s,first,a); s.select(first.revision)
        s.failed(first.revision)
        assertNull(s.active())
        assertTrue(s.isHeld(first.revision))
        assertTrue(s.verifyOffer(first))
        assertNull(s.select(first.revision))
        assertEquals(first.revision,s.select(first.revision,allowHeld=true)?.revisionId)
    }

    @Test fun cleanupKeepsActivePreviousPendingAndInFlightArtifactsAndPartials() {
        val a=listOf("old".toByteArray()); val b=listOf("current".toByteArray())
        val c=listOf("pending".toByteArray()); val d=listOf("partial future".toByteArray())
        val discarded=manifest(1,listOf("orphan".toByteArray()))
        val old=manifest(2,a); val current=manifest(3,b); val pending=manifest(4,c); val future=manifest(5,d)
        val s=store()
        install(s,discarded,listOf("orphan".toByteArray())); s.select(discarded.revision); s.healthy(discarded.revision)
        install(s,old,a); s.select(old.revision); s.healthy(old.revision)
        install(s,current,b); s.select(current.revision); s.healthy(current.revision)
        install(s,pending,c)
        s.beginTransfer(future)
        val partial=s.partial(future.modules.single().hash)
        partial.writeBytes(d.first().copyOfRange(0,4))
        s.collectGarbage(current.revision)
        assertFalse(s.objectFile(discarded.modules.single().hash).exists())
        assertTrue(s.valid(old.modules.single()))
        assertTrue(s.valid(current.modules.single()))
        assertTrue(s.valid(pending.modules.single()))
        assertEquals(4L,partial.length())
    }

    @Test fun renewalAcceptsOnlyTheSameOrImmediatelyFollowingSaveInOneSession() {
        assertTrue(CloudSignalPolicy.continuousRenewal(4L, 5L, true, true))
        assertTrue(CloudSignalPolicy.continuousRenewal(4L, 4L, true, true))
        assertFalse(CloudSignalPolicy.continuousRenewal(4L, 6L, true, true))
        assertFalse(CloudSignalPolicy.continuousRenewal(4L, 3L, true, true))
        assertFalse(CloudSignalPolicy.continuousRenewal(4L, 5L, false, true))
        assertFalse(CloudSignalPolicy.continuousRenewal(4L, 5L, true, false))
    }

    @Test fun freshGrantRetainsOnlyAValidPinnedStageOfSameAuthorization() {
        assertTrue(CloudSignalPolicy.retainPinnedStage(true,true,true,true))
        assertFalse(CloudSignalPolicy.retainPinnedStage(false,true,true,true))
        assertFalse(CloudSignalPolicy.retainPinnedStage(true,false,true,true))
        assertFalse(CloudSignalPolicy.retainPinnedStage(true,true,false,true))
        assertFalse(CloudSignalPolicy.retainPinnedStage(true,true,true,false))
        assertTrue(CloudSignalPolicy.renew(429,"CLOUD_PROOF_BUSY"))
        assertEquals(CloudRetryPlan(3000L,true),CloudRecoveryPolicy.retry(CloudHttpError(429,"CLOUD_PROOF_BUSY"),1))
    }

    @Test fun proofClockUsesServerEpochAndMonotonicElapsedNotWallClock() {
        val offer = CloudOffer.read(JSONObject().put("status","current").put("revisionId",revision(1))
            .put("downloadToken","fixture").put("proofServerTime",1_800_000_000L))
        val received = requireNotNull(offer.proofReceivedElapsedMs)
        assertEquals(1_800_000_000L,offer.proofTime())
        val older = offer.copy(proofReceivedElapsedMs = received - 3000L)
        assertTrue(older.proofTime() in 1_800_000_003L..1_800_000_004L)
        val invalid = CloudOffer.read(JSONObject().put("status","current").put("revisionId",revision(1))
            .put("downloadToken","fixture").put("proofServerTime",0))
        assertNull(invalid.proofServerTime)
        assertTrue(invalid.proofTime() in (System.currentTimeMillis()/1000L - 1)..(System.currentTimeMillis()/1000L + 1))
        assertTrue(CloudSignalPolicy.renew(403,"CLOUD_PROOF_INVALID"))
        assertTrue(CloudSignalPolicy.renew(409,"CLOUD_PROOF_REPLAYED"))
        assertTrue(CloudSignalPolicy.renew(403,"CLOUD_CONFIRM_REQUIRED"))
    }

    @Test fun signalRenewalAndTemporaryUnavailabilityPreserveCorrectCapability() {
        val previous=CloudOffer("current",revision(1),null,"still-valid")
        val unavailable=CloudOffer("unavailable",null,null,null)
        assertSame(previous,CloudSignalPolicy.next(previous,unavailable,renewed=false))
        assertNull(CloudSignalPolicy.next(previous,unavailable,renewed=true))
        val current=CloudOffer("current",revision(1),null,"same-token")
        assertSame(current,CloudSignalPolicy.next(previous,current,renewed=false))
        assertTrue(CloudSignalPolicy.renew(401,"DOWNLOAD_GRANT_EXPIRED"))
        assertTrue(CloudSignalPolicy.renew(409,"CLOUD_REVISION_CHANGED"))
        assertFalse(CloudSignalPolicy.renew(409,"OB_REQUIRED"))
        assertFalse(CloudSignalPolicy.renew(403,"SESSION_DENIED"))
    }

    @Test fun completedTransferConfirmsSameHeadUsingExistingGrantWithoutAnotherManifest() {
        val m = manifest(1,listOf("download".toByteArray()))
        val offered = offer(m)
        var calls = 0
        val response = JSONObject().put("success",true).put("cloud",JSONObject()
            .put("status","current").put("revisionId",m.revision)).toString()
        val latest = CloudTransport.signal(offered, ::signProof) { path ->
            calls++
            assertEquals("/api/cloud-update/signal",path)
            FakeConnection(200,emptyMap(),ByteArrayInputStream(response.toByteArray()))
        }
        assertEquals(1,calls)
        assertEquals(offered.grant,latest.grant)
        assertNull(latest.manifest)
        assertTrue(CloudSignalPolicy.confirms(latest,m))
        assertTrue(CloudSignalPolicy.confirms(offered,m))
        assertFalse(CloudSignalPolicy.confirms(latest.copy(revision=revision(2)),m))
        assertFalse(CloudSignalPolicy.confirms(latest.copy(revision=null),m))
        assertFalse(CloudSignalPolicy.confirms(latest.copy(grant=null),m))
        assertFalse(CloudSignalPolicy.confirms(offered.copy(manifest="different token"),m))
        assertNull(CloudOffer("current",null,null,"grant").acknowledgedRevision())
        val denial = JSONObject().put("success",false).put("code","SESSION_DENIED").toString()
        val error = assertThrows(CloudHttpError::class.java) {
            CloudTransport.signal(offered, ::signProof) { FakeConnection(403,emptyMap(),ByteArrayInputStream(denial.toByteArray())) }
        }
        assertEquals(403,error.status)
        assertEquals("SESSION_DENIED",error.code)
        assertFalse(CloudSignalPolicy.renew(error.status,error.code))
    }

    @Test fun confirmHeadRenewsOnlyAnExpiredOrSupersededGrantAndNeverRevokedSession() {
        val m = manifest(1,listOf("downloaded".toByteArray()))
        val previous = offer(m)
        val current = CloudOffer("current",m.revision,null,previous.grant)
        val renewed = previous.copy(grant="new-grant")
        var signals = 0
        var renewals = 0
        fun confirm(signal: () -> CloudOffer) = CloudSignalPolicy.confirmHead(previous,{
            signals++
            assertSame(previous,it)
            signal()
        }) { renewals++; renewed }
        assertSame(current,confirm { current })
        assertEquals(0,renewals)
        assertSame(renewed,confirm { throw CloudHttpError(401,"DOWNLOAD_GRANT_EXPIRED") })
        assertEquals(1,renewals)
        assertSame(renewed,confirm { throw CloudHttpError(409,"CLOUD_REVISION_CHANGED") })
        assertEquals(2,renewals)
        assertThrows(CloudHttpError::class.java) { confirm { throw CloudHttpError(403,"SESSION_DENIED") } }
        assertThrows(CloudHttpError::class.java) { confirm { throw CloudHttpError(409,"OB_REQUIRED") } }
        assertEquals(2,renewals)
        assertEquals(5,signals)
    }

    @Test fun definitiveSessionChangePreventsDownloadAndStage() {
        val bytes = listOf("licensed data".toByteArray())
        val m=manifest(1,bytes); val store=store()
        assertThrows(CloudStaleSession::class.java) {
            CloudTransport.fetch(offer(m),m,m.modules.first(),store,{false},{},::signProof,{error("must not open network")})
        }
        assertFalse(store.valid(m.modules.first()))
        assertNull(store.active())
        assertThrows(IllegalArgumentException::class.java) { store.stage(m) }
    }

    @Test fun retainedProgressCountsUniquePrefixesAndVerifiedModulesSeparately() {
        val a = "shared".toByteArray()
        val b = "unfinished".toByteArray()
        val c = "later".toByteArray()
        val m = manifest(1,listOf(a,a,b,c))
        val s = store()
        s.beginTransfer(m)
        val shared = m.modules.first()
        s.partial(shared.hash).writeBytes(a)
        s.commitObject(shared)
        s.partial(m.modules[2].hash).writeBytes(b.copyOfRange(0,3))
        s.partial(m.modules[3].hash).writeBytes(c.copyOfRange(0,2))
        val reopened = store()
        val progress = requireNotNull(reopened.retainedTransferProgress())
        assertEquals(4,progress.total)
        assertEquals(2,progress.completed) // two module IDs refer to one verified object
        assertEquals((a.size+b.size+c.size).toLong(),progress.totalBytes)
        assertEquals((a.size+3+2).toLong(),progress.bytes)
        assertNull(reopened.active()) // progress does not authorize execution
        progress.update(m.modules[2].hash, b.size.toLong())
        assertEquals(2,progress.completed) // full transfer is not proof yet
        progress.complete(m.modules[2].hash)
        assertEquals(3,progress.completed)
        progress.update(m.modules[3].hash, 0) // a full HTTP response restarted this prefix
        assertEquals((a.size+b.size).toLong(),progress.bytes)
        progress.recheckIncomplete(shared.hash,0L)
        assertEquals(1,progress.completed)
        assertEquals(b.size.toLong(),progress.bytes)
    }

    @Test fun staleSessionDuringReadRetainsPreviousBytesOnlyAndCannotStage() {
        val bytes = "resume-later".toByteArray()
        val m = manifest(1,listOf(bytes))
        val module = m.modules.single()
        val s = store()
        s.beginTransfer(m)
        var allowed = true
        val body = object: InputStream() {
            var offset = 0
            override fun read(): Int = error("read buffer expected")
            override fun read(b:ByteArray, off:Int, len:Int):Int {
                if (offset >= 2) allowed = false // revocation while network read is in progress
                val count = minOf(2,len,bytes.size-offset)
                if (count == 0) return -1
                System.arraycopy(bytes,offset,b,off,count)
                offset += count
                return count
            }
        }
        val headers = mapOf("ETag" to "\"${module.hash}\"","Content-Length" to bytes.size.toString())
        assertThrows(CloudStaleSession::class.java) {
            CloudTransport.fetch(offer(m),m,module,s,{allowed},{}, ::signProof,{
                FakeConnection(200,headers,body)
            })
        }
        assertEquals(2L,s.partial(module.hash).length())
        assertFalse(s.valid(module))
        assertThrows(IllegalArgumentException::class.java) { s.stage(m) }
        val reopened = store()
        assertEquals(2L,requireNotNull(reopened.retainedTransferProgress()).bytes)
        allowed = true
        CloudTransport.fetch(offer(m),m,module,reopened,{allowed},{},::signProof,{connection(module,bytes,2)})
        assertTrue(reopened.valid(module))
        reopened.stage(m)
        assertNull(reopened.select(null))
        assertEquals(m.revision,reopened.select(m.revision)?.revisionId)
    }

    @Test fun fullPartialCannotBecomeExecutableAfterSessionChangesDuringValidation() {
        val bytes = "complete but not committed".toByteArray()
        val m = manifest(1,listOf(bytes))
        val s=store()
        val module=m.modules.single()
        s.beginTransfer(m)
        s.partial(module.hash).writeBytes(bytes)
        var checks=0
        assertThrows(CloudStaleSession::class.java) {
            CloudTransport.fetch(offer(m),m,module,s,{++checks == 1},{},::signProof,{error("no network")})
        }
        assertFalse(s.valid(module))
        assertEquals(bytes.size.toLong(),s.partial(module.hash).length())
        CloudTransport.fetch(offer(m),m,module,s,{true},{},::signProof,{error("verified partial needs no network")})
        assertTrue(s.valid(module))
    }

    @Test fun transientSignalWithoutJsonKeepsHttpStatusForAutomaticRecovery() {
        val m = manifest(1,listOf("data".toByteArray()))
        for (status in listOf(429,503)) {
            val failure = assertThrows(CloudHttpError::class.java) {
                CloudTransport.signal(offer(m), ::signProof) {
                    FakeConnection(status,emptyMap(),ByteArrayInputStream("<html>Unavailable</html>".toByteArray()))
                }
            }
            assertEquals(status,failure.status)
            assertNotNull(CloudRecoveryPolicy.retry(failure,1))
        }
        assertThrows(CloudIntegrityError::class.java) {
            CloudTransport.signal(offer(m), ::signProof) {
                FakeConnection(200,emptyMap(),ByteArrayInputStream("not-json".toByteArray()))
            }
        }
    }

    @Test fun automaticRetryBackoffAndPermanentFailurePolicyAreDistinct() {
        assertEquals(CloudRetryPlan(3000L,false),CloudRecoveryPolicy.retry(IOException(),1))
        assertEquals(CloudRetryPlan(10000L,false),CloudRecoveryPolicy.retry(IOException(),2))
        assertEquals(CloudRetryPlan(30000L,false),CloudRecoveryPolicy.retry(IOException(),10))
        assertEquals(CloudRetryPlan(30000L,false),CloudRecoveryPolicy.retry(CloudStorageUnavailable(),1))
        assertEquals(CloudRetryPlan(60000L,false),CloudRecoveryPolicy.retry(CloudStorageUnavailable(),2))
        assertNull(CloudRecoveryPolicy.retry(CloudStorageUnavailable(),3))
        assertEquals(CloudRetryPlan(10000L,true),CloudRecoveryPolicy.retry(CloudAwaitingOffer(),1))
        assertEquals(CloudRetryPlan(60000L,true),CloudRecoveryPolicy.retry(CloudAwaitingOffer(),3))
        assertNull(CloudRecoveryPolicy.retry(CloudAwaitingOffer(),4))
        assertNotNull(CloudRecoveryPolicy.retry(CloudIntegrityError(),2))
        assertNull(CloudRecoveryPolicy.retry(CloudIntegrityError(),3))
        assertNull(CloudRecoveryPolicy.retry(CloudManifestRejected(),1))
        assertNull(CloudRecoveryPolicy.retry(CloudStaleSession(),1))
        assertNull(CloudRecoveryPolicy.retry(CloudHttpError(403,"KEY_DENIED"),1))
        assertNull(CloudRecoveryPolicy.retry(CloudHttpError(409,"OB_REQUIRED"),1))
        assertEquals(CloudRetryPlan(3000L,true),CloudRecoveryPolicy.retry(CloudHttpError(416,"RANGE"),1))
    }

    @Test fun supersededTransferReusesSharedBytesWithoutSelectingOldIncompleteRevision() {
        val shared = "same artifact".toByteArray()
        val partial = "same prefix artifact".toByteArray()
        val old = manifest(1,listOf(shared,partial,"old-only".toByteArray()))
        val latest = manifest(2,listOf(shared,partial,"new-only".toByteArray()))
        val s = store()
        s.beginTransfer(old)
        val first = old.modules.first()
        s.partial(first.hash).writeBytes(shared)
        s.commitObject(first)
        s.partial(old.modules[1].hash).writeBytes(partial.copyOfRange(0,4))
        val reopened=store()
        reopened.beginTransfer(latest)
        val progress=requireNotNull(reopened.retainedTransferProgress())
        assertEquals((shared.size+4).toLong(),progress.bytes)
        assertEquals(1,progress.completed)
        assertNull(reopened.select(old.revision))
        val newest = listOf(shared,partial,"new-only".toByteArray())
        var requests=0
        latest.modules.forEachIndexed { i, module ->
            CloudTransport.fetch(offer(latest),latest,module,reopened,{true},{},::signProof,{
                requests++
                connection(module,newest[i],if(i==1)4 else 0)
            })
        }
        assertEquals(2,requests)
        reopened.stage(latest)
        assertNull(reopened.select(old.revision))
        assertEquals(latest.revision,reopened.select(latest.revision)?.revisionId)
    }

    @Test fun failedDiskWriteCannotStageOrReplacePreviousGoodRevision() {
        val goodBytes = listOf("good".toByteArray())
        val good = manifest(1,goodBytes)
        val newerBytes = listOf("new".toByteArray())
        val next = manifest(2,newerBytes)
        val s = store()
        install(s,good,goodBytes); s.select(good.revision); s.healthy(good.revision)
        s.beginTransfer(next)
        val part = s.partial(next.modules.single().hash)
        assertTrue(part.mkdir()) // emulate a blocked local write, not device storage capacity
        assertThrows(CloudStorageUnavailable::class.java) {
            CloudTransport.fetch(offer(next),next,next.modules.single(),s,{true},{},::signProof,{
                connection(next.modules.single(),newerBytes.single())
            })
        }
        assertEquals(good.revision,s.active()?.revisionId)
        assertThrows(IllegalArgumentException::class.java) { s.stage(next) }
        assertTrue(part.delete())
        val restarted = store()
        CloudTransport.fetch(offer(next),next,next.modules.single(),restarted,{true},{},::signProof,{
            connection(next.modules.single(),newerBytes.single())
        })
        restarted.stage(next)
        assertEquals(good.revision,restarted.active()?.revisionId)
    }

}
