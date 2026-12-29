package com.example.basepatch

import android.app.Application
import android.util.Base64
import com.example.cloud.CloudHttpError
import com.example.cloud.CloudIntegrityError
import com.example.cloud.CloudStorageUnavailable
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.security.KeyPairGenerator
import java.security.Signature

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BasePatchUpdateTest {
    @get:Rule val folder = TemporaryFolder()
    private val pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    private val nativeAbis = listOf("arm64-v8a","armeabi-v7a","x86","x86_64")

    private fun native(abi: String, marker: Int): ByteArray {
        val bytes = ByteArray(96) { marker.toByte() }
        val (elfClass,machine) = when (abi) {
            "arm64-v8a" -> 2 to 183
            "armeabi-v7a" -> 1 to 40
            "x86" -> 1 to 3
            "x86_64" -> 2 to 62
            else -> error("fixture ABI")
        }
        byteArrayOf(0x7f,'E'.code.toByte(),'L'.code.toByte(),'F'.code.toByte(),
            elfClass.toByte(),1,1).copyInto(bytes)
        bytes[16]=3;bytes[17]=0;bytes[18]=machine.toByte();bytes[19]=0
        return bytes
    }
    private fun font(marker: Int) = ByteArray(80) { marker.toByte() }.also {
        byteArrayOf(0,1,0,0,0,1).copyInto(it)
    }
    private fun digest(bytes: ByteArray) = BasePatchInstallation.digest(bytes.inputStream(),bytes.size.toLong())
    private val nativeOriginals = nativeAbis.associateWith { native(it,10) }
    private val startupOriginal = RuntimeEnvironment.getApplication().assets.open(StartupPresentation.ASSET).use { it.readBytes() }
    private val signalsOriginal = RuntimeEnvironment.getApplication().assets.open(IntegritySignals.ASSET).use { it.readBytes() }
    private val dataOriginals = mapOf(BasePatchSlots.HEADING to font(11),BasePatchSlots.BODY to font(12),
        BasePatchSlots.STARTUP_PRESENTATION to startupOriginal, BasePatchSlots.INTEGRITY_SIGNALS to signalsOriginal)
    private val installation = BasePatchInstallation("a".repeat(64),719,"b".repeat(64),"arm64-v8a",
        mapOf(BasePatchSlots.KEY_UI to digest(nativeOriginals.getValue("arm64-v8a")),
            BasePatchSlots.HEADING to digest(dataOriginals.getValue(BasePatchSlots.HEADING)),
            BasePatchSlots.BODY to digest(dataOriginals.getValue(BasePatchSlots.BODY)),
            BasePatchSlots.STARTUP_PRESENTATION to digest(startupOriginal),
            BasePatchSlots.INTEGRITY_SIGNALS to digest(signalsOriginal)))
    private fun revision(n: Int) = "00000000-0000-4000-8000-${n.toString().padStart(12,'0')}"
    private fun payload(n: Int, changes: Map<String,ByteArray> = emptyMap()): JSONObject {
        val entries = mutableListOf<JSONObject>()
        fun entry(id: String, abi: String, original: ByteArray, target: ByteArray) = JSONObject()
            .put("id",id).put("kind",BasePatchSlots.kind(id)).put("abi",abi)
            .put("baseSha256",digest(original).sha256).put("sha256",digest(target).sha256).put("sizeBytes",target.size)
        nativeAbis.forEach { abi ->
            val original = nativeOriginals.getValue(abi)
            val target = if (abi==installation.abi) changes[BasePatchSlots.KEY_UI] ?: original else original
            entries += entry(BasePatchSlots.KEY_UI,abi,original,target)
        }
        dataOriginals.forEach { (id,original) -> entries += entry(id,"any",original,changes[id] ?: original) }
        return JSONObject().put("purpose","guarly-local-patches-v1").put("schema",1)
            .put("appId","com.jonathha.ffgameoptimizer").put("revisionId",revision(n)).put("generation",n)
            .put("hostContract",installation.hostContract).put("sourceCommit","c".repeat(40))
            .put("createdAt","2026-12-25T19:00:00.000Z")
            .put("base",JSONObject().put("versionCode",installation.versionCode).put("apkSha256",installation.apkSha256))
            .put("patches",JSONArray(entries))
    }
    private fun sign(json: JSONObject): String {
        val bytes = json.toString().toByteArray()
        val sig = Signature.getInstance("Ed25519").run { initSign(pair.private); update(bytes); sign() }
        fun encoded(b:ByteArray) = Base64.encodeToString(b,Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return "${encoded(bytes)}.${encoded(sig)}"
    }
    private fun decode(token:String, base:BasePatchInstallation) = BasePatchManifest.verify(token,base) { p,s ->
        Signature.getInstance("Ed25519").run { initVerify(pair.public);update(p);verify(s) }
    }
    private fun manifest(n:Int,changes:Map<String,ByteArray> = emptyMap()) = decode(sign(payload(n,changes)),installation)
    private fun store(dir: File=folder.root) = BasePatchStore(dir.canonicalFile,installation,::decode)
    private fun changes(n:Int) = mapOf(
        BasePatchSlots.KEY_UI to native("arm64-v8a",n),
        BasePatchSlots.HEADING to font(n+1),
        BasePatchSlots.BODY to font(n+2)
    )
    private fun prepare(s:BasePatchStore,m:BasePatchManifest,data:Map<String,ByteArray>) {
        s.beginTransfer(m)
        m.applicable.filter(BasePatchEntry::changed).forEach { entry ->
            if (!s.valid(entry)) {
                s.partialFile(entry).writeBytes(data.getValue(entry.id))
                s.commitObject(entry)
            }
        }
        s.stageVerified(m)
    }

    private class FixtureConnection(
        private val response: Int, private val headers: Map<String,String>, private val body: InputStream
    ) : HttpURLConnection(URL("https://patch-fixture.invalid")) {
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy() = false
        override fun getResponseCode() = response
        override fun getHeaderField(name: String?) = headers[name]
        override fun getInputStream() = body
        override fun getErrorStream() = body
    }
    private data class Request(val path:String,val connection:HttpURLConnection)
    private class Fixture(
        var head:BasePatchManifest,
        var bytesByHash:Map<String,ByteArray>
    ) {
        val requests=mutableListOf<Request>()
        var interruptHash:String?=null
        var corruptHash:String?=null
        var onManifest: (() -> Unit)? = null
        fun open(path:String):HttpURLConnection {
            val c=if(path.startsWith("/api/ff-local-patches/manifest?")) {
                onManifest?.invoke()
                val offered=path.substringAfter("revisionId=","").substringBefore('&')
                val j=if(offered==head.revisionId)JSONObject().put("status","current").put("revisionId",head.revisionId)
                    else JSONObject().put("status","available").put("revisionId",head.revisionId).put("manifestToken",head.token)
                FixtureConnection(200,emptyMap(),j.toString().byteInputStream())
            } else {
                val hash=path.substringBefore('?').substringAfterLast('/')
                val data=bytesByHash.getValue(hash)
                object:HttpURLConnection(URL("https://patch-fixture.invalid")) {
                    private fun offset()=getRequestProperty("Range")?.substringAfter("bytes=")?.substringBefore('-')?.toInt()?:0
                    override fun connect(){}
                    override fun disconnect(){}
                    override fun usingProxy()=false
                    override fun getResponseCode()=if(offset()>0)206 else 200
                    override fun getHeaderField(name:String?)=when(name){
                        "ETag"->"\"$hash\""
                        "Content-Length"->(data.size-offset()).toString()
                        "Content-Range"->"bytes ${offset()}-${data.size-1}/${data.size}"
                        else->null
                    }
                    override fun getInputStream():InputStream {
                        val body=data.copyOfRange(offset(),data.size)
                        if(corruptHash==hash) body[body.lastIndex]=(body.last().toInt() xor 1).toByte()
                        if(interruptHash==hash) {
                            interruptHash=null
                            return object:InputStream(){
                                private var sent=false
                                override fun read():Int=error("buffer read required")
                                override fun read(b:ByteArray,off:Int,len:Int):Int {
                                    if (sent) throw EOFException("interrupted fixture")
                                    sent=true
                                    val n=minOf(13,len,body.size)
                                    System.arraycopy(body,0,b,off,n); return n
                                }
                            }
                        }
                        return ByteArrayInputStream(body)
                    }
                    override fun getErrorStream():InputStream=ByteArrayInputStream(ByteArray(0))
                }
            }
            requests += Request(path,c)
            return c
        }
        fun objects()=requests.filter{"/object/" in it.path}
        fun manifestRequests()=requests.filter{"/manifest?" in it.path}
    }
    private fun fixture(m:BasePatchManifest,data:Map<String,ByteArray>) = Fixture(m,
        m.applicable.filter(BasePatchEntry::changed).associate { it.sha256 to data.getValue(it.id) })
    private fun refresh(s:BasePatchStore,f:Fixture,pinned:String?=null,integrity:()->Boolean={true}) =
        BasePatchSynchronizer(installation,s,BasePatchTransport(installation,f::open),::decode)
            .refresh(pinned,{true},integrity)

    @Test fun registeredInventoryAndExactObAreSignedAndSeparateFromNuvem() {
        val m=manifest(1,changes(20))
        assertEquals(BasePatchSlots.ids,m.applicable.map{it.id}.toSet())
        assertEquals("arm64-v8a",m.applicable.first { it.id==BasePatchSlots.KEY_UI }.abi)
        for (bad in listOf(
            payload(1).put("purpose","guarly-cloud-manifest-v1"),
            payload(1).put("hostContract","d".repeat(64)),
            payload(1).put("base",JSONObject().put("versionCode",720).put("apkSha256",installation.apkSha256)),
            payload(1).put("patches", JSONArray()),
            payload(1).apply{getJSONArray("patches").getJSONObject(0).put("id","integrity_guard")},
            payload(1).apply{getJSONArray("patches").getJSONObject(0).put("baseSha256","d".repeat(64))},
            payload(1).apply{getJSONArray("patches").getJSONObject(0).put("kind","data")},
            payload(1).apply{getJSONArray("patches").getJSONObject(0).put("sizeBytes",1)},
            payload(1).apply{getJSONArray("patches").getJSONObject(4).put("kind","dex-jar")}
        )) assertThrows(IllegalArgumentException::class.java){decode(sign(bad),installation)}
        val invalid=m.token.substringBefore('.')+"."+Base64.encodeToString(ByteArray(64),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        assertThrows(IllegalArgumentException::class.java){decode(invalid,installation)}
    }

    @Test fun newHostRejectsOldInventoryWithoutStartupSlot() {
        val oldPayload = payload(1)
        val entries = oldPayload.getJSONArray("patches")
        val withoutPresentation = JSONArray()
        for (i in 0 until entries.length()) {
            val entry = entries.getJSONObject(i)
            if (entry.getString("id") != BasePatchSlots.STARTUP_PRESENTATION) withoutPresentation.put(entry)
        }
        oldPayload.put("patches", withoutPresentation)
        assertThrows(IllegalArgumentException::class.java) { decode(sign(oldPayload), installation) }
    }

    @Test fun newHostRejectsSevenEntryInventoryWithoutSignals() {
        val oldPayload = payload(1)
        val entries = oldPayload.getJSONArray("patches")
        val withoutSignals = JSONArray()
        for (i in 0 until entries.length()) {
            val entry = entries.getJSONObject(i)
            if (entry.getString("id") != BasePatchSlots.INTEGRITY_SIGNALS) withoutSignals.put(entry)
        }
        assertEquals(7, withoutSignals.length())
        oldPayload.put("patches", withoutSignals)
        assertThrows(IllegalArgumentException::class.java) { decode(sign(oldPayload), installation) }
    }

    @Test fun verifiedSignalsStageOfflineAndMalformedCorrectionPreservesPrevious() {
        assertEquals(IntegritySignals.installedObservation.rootArtifacts,IntegritySignals.parse(signalsOriginal).rootArtifacts)
        val live = store()
        val valid = """{"schema":1,"rootArtifacts":["/data/adb/test-marker"]}""".toByteArray()
        val changed = mapOf(BasePatchSlots.INTEGRITY_SIGNALS to valid)
        val signed = manifest(1, changed)
        assertEquals(BasePatchResult.STAGED, refresh(live,fixture(signed,changed)))
        val selected = requireNotNull(store().selectForProcess())
        val entry = selected.manifest.applicable.single { it.changed }
        assertEquals(BasePatchSlots.INTEGRITY_SIGNALS,entry.id)
        val file = requireNotNull(live.openForAttempt(selected,entry))
        assertEquals("json",file.extension)
        assertFalse(file.canWrite())
        val decoded = file.inputStream().use(IntegritySignals::read)
        assertTrue(decoded.observesRoot { it == "/data/adb/test-marker" })
        assertTrue(decoded.observesRoot { it == "/system/bin/su" })
        live.loaded(selected,entry)

        val invalid = """{"schema":1,"rootArtifacts":["/data/adb/../system"]}""".toByteArray()
        val badData = mapOf(BasePatchSlots.INTEGRITY_SIGNALS to invalid)
        val candidate = manifest(2,badData)
        val f = fixture(candidate,badData)
        assertEquals(BasePatchResult.REJECTED,refresh(live,f))
        assertEquals(BasePatchResult.HELD,refresh(live,f))
        assertEquals(signed.revisionId,store().selectForProcess()?.manifest?.revisionId)
    }

    @Test fun startupOnlyCorrectionDownloadsOnceAndSelectsActualTypedData() {
        val changed = startupOriginal.toString(Charsets.UTF_8)
            .replace("\"updateWidthDp\": 420", "\"updateWidthDp\": 360").toByteArray()
        assertEquals(360, StartupPresentation.parse(changed).updateWidthDp)
        val data = mapOf(BasePatchSlots.STARTUP_PRESENTATION to changed)
        val m = manifest(1, data)
        val s = store()
        val f = fixture(m, data)
        assertEquals(BasePatchResult.STAGED, refresh(s, f))
        assertEquals(1, f.objects().size)
        assertEquals(BasePatchResult.CURRENT, refresh(s, f))
        assertEquals(1, f.objects().size)
        val snapshot = requireNotNull(store().selectForProcess())
        val entry = snapshot.manifest.applicable.single { it.changed }
        val file = requireNotNull(s.openForAttempt(snapshot, entry))
        assertFalse(file.canWrite())
        assertEquals("json", file.extension)
        assertEquals(360, file.inputStream().use { StartupPresentation.read(it) }.updateWidthDp)
        s.loaded(snapshot, entry)
        assertEquals(m.revisionId, store().selectForProcess()?.manifest?.revisionId)
    }

    @Test fun startupJsonGarbageCollectionRetainsPinnedAndRecoveryRevisions() {
        val s = store()
        fun revisionData(generation: Int, width: Int): Pair<BasePatchManifest,BasePatchEntry> {
            val bytes = startupOriginal.toString(Charsets.UTF_8)
                .replace("\"updateWidthDp\": 420", "\"updateWidthDp\": $width").toByteArray()
            val data = mapOf(BasePatchSlots.STARTUP_PRESENTATION to bytes)
            val m = manifest(generation, data)
            prepare(s, m, data)
            assertEquals(m.revisionId, store().selectForProcess()?.manifest?.revisionId)
            return m to m.applicable.single { it.changed }
        }
        val first = revisionData(1, 360)
        val second = revisionData(2, 440)
        val third = revisionData(3, 460)
        s.collectGarbage(first.first.revisionId)
        assertTrue(s.objectFile(first.second).isFile)
        assertTrue(s.objectFile(second.second).isFile)
        assertTrue(s.objectFile(third.second).isFile)
        s.collectGarbage(null)
        assertFalse(s.objectFile(first.second).exists())
        assertTrue(s.objectFile(second.second).isFile)
        assertTrue(s.objectFile(third.second).isFile)
    }

    @Test fun signedMalformedStartupDataIsQuarantinedAndDoesNotReplacePriorRevision() {
        val baseline = manifest(1)
        val s = store()
        prepare(s, baseline, emptyMap())
        assertEquals(baseline.revisionId, store().selectForProcess()?.manifest?.revisionId)
        val bad = startupOriginal.toString(Charsets.UTF_8)
            .replace("\"updateWidthDp\": 420", "\"updateWidthDp\": 9999").toByteArray()
        val data = mapOf(BasePatchSlots.STARTUP_PRESENTATION to bad)
        val offer = manifest(2, data)
        val f = fixture(offer, data)
        assertEquals(BasePatchResult.REJECTED, refresh(s, f))
        assertEquals(1, f.objects().size)
        assertEquals(BasePatchResult.HELD, refresh(s, f))
        assertEquals(1, f.objects().size)
        assertEquals(baseline.revisionId, store().selectForProcess()?.manifest?.revisionId)
    }

    @Test fun processAbiUsesActualInstalledArchitectureNotDeviceFirstAbi() {
        assertEquals("armeabi-v7a",BasePatchInstallation.processAbi(arrayOf("armeabi-v7a"),"/data/app/x/lib/arm","armv7l"))
        assertEquals("arm64-v8a",BasePatchInstallation.processAbi(arrayOf("arm64-v8a","x86_64"),"/data/app/x/lib/arm64","x86_64"))
        assertEquals("x86_64",BasePatchInstallation.processAbi(arrayOf("x86_64"),"/data/app/x/lib/x86_64","amd64"))
        assertThrows(IllegalStateException::class.java){
            BasePatchInstallation.processAbi(arrayOf("arm64-v8a","x86_64"),null,"unknown")
        }
    }

    @Test fun unchangedFirstInstallAndCurrentNeverRequestObjects() {
        val m=manifest(1)
        val s=store()
        val f=fixture(m,emptyMap())
        assertNull(s.selectForProcess())
        assertEquals(BasePatchResult.STAGED,refresh(s,f))
        assertEquals(2,f.manifestRequests().size) // offer + exact head confirmation, D1 only
        assertTrue(f.objects().isEmpty())
        assertEquals(BasePatchResult.CURRENT,refresh(s,f))
        assertEquals(3,f.manifestRequests().size)
        assertTrue(f.objects().isEmpty())
        val snap=requireNotNull(store().selectForProcess())
        assertEquals(m.revisionId,snap.manifest.revisionId)
        snap.manifest.applicable.forEach{assertNull(s.openForAttempt(snap,it))}
        assertTrue(f.requests.all{ installation.apkSha256 in it.path && installation.hostContract in it.path &&
            "abi=arm64-v8a" in it.path && "versionCode=719" in it.path })
    }

    @Test fun nativeAndBothFontsStageAtomicallyAndIdenticalFontsDownloadOnce() {
        val d=changes(30).toMutableMap()
        d[BasePatchSlots.BODY]=d.getValue(BasePatchSlots.HEADING)
        val m=manifest(1,d)
        val s=store()
        val f=fixture(m,d)
        assertEquals(BasePatchResult.STAGED,refresh(s,f))
        assertEquals(2,f.objects().size)
        assertEquals(BasePatchResult.CURRENT,refresh(s,f))
        assertEquals(2,f.objects().size)
        val snap=requireNotNull(store().selectForProcess())
        val selected=snap.manifest.applicable.filter(BasePatchEntry::changed).map { entry ->
            requireNotNull(s.openForAttempt(snap,entry)).also {
                assertFalse(it.canWrite())
                assertEquals(entry.sha256,digest(it.readBytes()).sha256)
                s.loaded(snap,entry)
            }
        }
        assertEquals(2,selected.distinct().size)
    }

    @Test fun partialDownloadAndVerifiedObjectsSurviveReopeningWithoutRedownload() {
        val d=changes(40); val m=manifest(1,d); val s=store(); val f=fixture(m,d)
        val body=m.applicable.first { it.id==BasePatchSlots.BODY }
        f.interruptHash=body.sha256
        assertThrows(EOFException::class.java){refresh(s,f)}
        assertEquals(13L,s.partialFile(body).length())
        assertEquals(2,m.applicable.filter(BasePatchEntry::changed).count(s::valid))
        val reopened=store()
        assertNull(reopened.selectForProcess()) // no incomplete activation
        f.requests.clear()
        assertEquals(BasePatchResult.STAGED,refresh(reopened,f))
        assertEquals(1,f.objects().size)
        assertEquals("bytes=13-",f.objects().single().connection.getRequestProperty("Range"))
        assertEquals("\"${body.sha256}\"",f.objects().single().connection.getRequestProperty("If-Range"))
        assertEquals(m.revisionId,store().selectForProcess()?.manifest?.revisionId)
    }

    @Test fun corruptBytesAndStorageFailureRetainLastKnownGood() {
        val d=changes(50); val old=manifest(1,d); val s=store();prepare(s,old,d)
        val active=requireNotNull(store().selectForProcess())
        val nextData=changes(60); val next=manifest(2,nextData); val f=fixture(next,nextData)
        val native=next.applicable.first{it.id==BasePatchSlots.KEY_UI}
        f.corruptHash=native.sha256
        assertThrows(CloudIntegrityError::class.java){refresh(s,f,active.manifest.revisionId)}
        assertFalse(s.partialFile(native).exists())
        assertEquals(old.revisionId,store().selectForProcess()?.manifest?.revisionId)
        f.corruptHash=null
        assertTrue(s.partialFile(native).mkdir())
        assertThrows(CloudStorageUnavailable::class.java){refresh(s,f,old.revisionId)}
        assertEquals(old.revisionId,store().selectForProcess()?.manifest?.revisionId)
        assertTrue(s.partialFile(native).delete())
        assertEquals(BasePatchResult.STAGED,refresh(s,f,old.revisionId))
        // Existing loaded snapshot has not changed.
        assertEquals(old.revisionId,active.manifest.revisionId)
        assertEquals(next.revisionId,store().selectForProcess()?.manifest?.revisionId)
    }

    @Test fun signedWrongFormatIsQuarantinedWithoutRepeatingObjectFetch() {
        val bad=changes(70).toMutableMap()
        bad[BasePatchSlots.KEY_UI]=native("x86_64",70) // valid ELF, wrong declared process ABI
        val m=manifest(1,bad);val s=store();val f=fixture(m,bad)
        assertEquals(BasePatchResult.REJECTED,refresh(s,f))
        assertEquals(1,f.objects().size)
        assertEquals(BasePatchResult.HELD,refresh(s,f))
        assertEquals(1,f.objects().size)
        assertNull(store().selectForProcess())
    }

    @Test fun highwaterPersistsAfterPartialAndRejectsOlderSignedOffer() {
        val d=changes(80);val newer=manifest(2,d);val s=store();val f=fixture(newer,d)
        f.interruptHash=newer.applicable.first().sha256
        assertThrows(EOFException::class.java){refresh(s,f)}
        val stale=manifest(1,d);val oldFixture=fixture(stale,d)
        assertEquals(BasePatchResult.HELD,refresh(store(),oldFixture))
        assertTrue(oldFixture.objects().isEmpty())
        assertEquals(BasePatchResult.STAGED,refresh(store(),f))
    }

    @Test fun supersededHeadReusesSharedObjectsAndOnlyStagesNewRevision() {
        val firstData=changes(90);val first=manifest(1,firstData)
        val nextData=firstData.toMutableMap().also{it[BasePatchSlots.BODY]=font(99)}
        val next=manifest(2,nextData);val s=store();val f=fixture(first,firstData)
        var manifests=0
        f.onManifest={
            if (++manifests==2) {
                f.head=next
                f.bytesByHash=f.bytesByHash + next.applicable.filter(BasePatchEntry::changed).associate { it.sha256 to nextData.getValue(it.id) }
            }
        }
        assertEquals(BasePatchResult.STAGED,refresh(s,f))
        assertEquals(4,f.objects().size)
        assertEquals(next.revisionId,store().selectForProcess()?.manifest?.revisionId)
    }

    @Test fun confirmedLoadFailureRollsBackWholeGenerationAndQuarantinesExactDigest() {
        val d=changes(100);val first=manifest(1,d);val s=store();prepare(s,first,d)
        val initial=requireNotNull(store().selectForProcess())
        initial.manifest.applicable.filter(BasePatchEntry::changed).forEach{e->assertNotNull(s.openForAttempt(initial,e));s.loaded(initial,e)}
        val newerData=changes(110);val newer=manifest(2,newerData);prepare(s,newer,newerData)
        val trial=requireNotNull(store().selectForProcess())
        val native=trial.manifest.applicable.first { it.id==BasePatchSlots.KEY_UI }
        assertNotNull(s.openForAttempt(trial,native))
        s.rejected(trial,native)
        assertEquals(first.revisionId,store().selectForProcess()?.manifest?.revisionId)
        assertFalse(s.canStage(manifest(3,newerData))) // same failing artifact
        assertTrue(s.canStage(manifest(3,changes(120))))
    }

    @Test fun interruptedLoadHoldIsNotPermanentDigestBanAndUnusedSlotsDontCount() {
        val d=changes(130);val m=manifest(1,d);val s=store();prepare(s,m,d)
        repeat(2) {
            val trial=requireNotNull(store().selectForProcess())
            val native=trial.manifest.applicable.first{it.id==BasePatchSlots.KEY_UI}
            assertNotNull(s.openForAttempt(trial,native))
        }
        assertNull(store().selectForProcess()) // two interrupted attempts
        assertFalse(s.canStage(m))
        // Future signed generation may reuse the digest: this wasn't a
        // confirmed loader failure.
        val newer=manifest(2,d)
        assertTrue(s.canStage(newer));prepare(s,newer,d)
        repeat(4) { assertEquals(newer.revisionId,store().selectForProcess()?.manifest?.revisionId) }
    }

    @Test fun revokedIntegrityBeforeStageNeverPublishesDownloadedObjects() {
        val d=changes(140);val m=manifest(1,d);val s=store();val f=fixture(m,d)
        assertThrows(BasePatchStale::class.java){refresh(s,f,integrity={false})}
        assertEquals(3,m.applicable.filter(BasePatchEntry::changed).count(s::valid))
        assertNull(store().selectForProcess())
        f.requests.clear()
        assertEquals(BasePatchResult.STAGED,refresh(store(),f))
        assertTrue(f.objects().isEmpty())
    }

    @Test fun corruptOrMissingAdvertisedObjectTriggersCatalogueRepair() {
        val d=changes(150);val m=manifest(1,d);val s=store();prepare(s,m,d)
        val bad=m.applicable.first()
        val f=fixture(m,d)
        var requests=0
        f.onManifest={
            if(++requests==1) assertTrue(s.objectFile(bad).delete())
        }
        assertEquals(BasePatchResult.STAGED,refresh(s,f))
        assertEquals(1,f.objects().size)
        assertEquals(m.revisionId,store().selectForProcess()?.manifest?.revisionId)
    }

    @Test fun danglingPartLinkCannotBeOpenedAndOtherFilesStayIntact() {
        val d=changes(160);val m=manifest(1,d);val s=store();s.beginTransfer(m)
        val first=m.applicable.first()
        val target=File(folder.root,"not-a-patch-target")
        val part=s.partialFile(first)
        Files.createSymbolicLink(part.toPath(),target.toPath())
        assertFalse(BasePatchStore.safePath(part))
        val f=fixture(m,d)
        assertThrows(CloudStorageUnavailable::class.java){refresh(s,f)}
        assertFalse(target.exists())
        assertTrue(Files.deleteIfExists(part.toPath()))
    }

    @Test fun retryBackoffIsBoundedAndAuthorizationSchemaAreNotOrdinaryNetworkErrors() {
        assertEquals(3000L,BasePatchRetryPolicy.delayMs(EOFException(),1))
        assertEquals(30000L,BasePatchRetryPolicy.delayMs(EOFException(),3))
        assertNull(BasePatchRetryPolicy.delayMs(EOFException(),4))
        assertEquals(60000L,BasePatchRetryPolicy.delayMs(CloudStorageUnavailable(),2))
        assertNull(BasePatchRetryPolicy.delayMs(CloudStorageUnavailable(),3))
        assertNull(BasePatchRetryPolicy.delayMs(IllegalArgumentException(),1))
        assertEquals(60_000L,BasePatchRetryPolicy.delayMs(CloudHttpError(429,"LOCAL_OBJECT_BUSY"),1))
        assertEquals(60_000L,BasePatchRetryPolicy.delayMs(CloudHttpError(429,"LOCAL_OBJECT_BUSY"),2))
        assertNull(BasePatchRetryPolicy.delayMs(CloudHttpError(429,"LOCAL_OBJECT_BUSY"),3))
    }

    @Test fun exactApkAndAbiHaveIndependentCachesAndReinstallFetchesOnlyRealDelta() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        fun context(root:File) = object:android.content.ContextWrapper(app) {
            override fun getApplicationContext():android.content.Context = this
            override fun getNoBackupFilesDir():File = root
        }
        fun directory(root:File, base:BasePatchInstallation) =
            File(root,"base-patches/${base.apkSha256}/${base.abi}").canonicalFile
        val originalRoot=folder.newFolder("installed")
        val originalContext=context(originalRoot)
        assertFalse(BasePatchStore.hasCachedState(originalContext))
        val d=mapOf(BasePatchSlots.KEY_UI to native("arm64-v8a",170))
        val m=manifest(1,d)
        val initial=BasePatchStore(directory(originalRoot,installation),installation,::decode)
        val f=fixture(m,d)
        assertEquals(BasePatchResult.STAGED,refresh(initial,f))
        assertEquals(1,f.objects().size) // neither unchanged font nor other ABI
        assertEquals(m.revisionId,initial.selectForProcess()?.manifest?.revisionId)
        assertTrue(BasePatchStore.hasCachedState(originalContext))

        val otherApk=installation.copy(apkSha256="d".repeat(64))
        assertNull(BasePatchStore.forInstallation(originalContext,otherApk).selectForProcess())
        assertThrows(IllegalArgumentException::class.java){decode(m.token,otherApk)}
        val otherAbi=installation.copy(abi="x86_64",originals=installation.originals +
            (BasePatchSlots.KEY_UI to digest(nativeOriginals.getValue("x86_64"))))
        assertNull(BasePatchStore.forInstallation(originalContext,otherAbi).selectForProcess())
        val applicable=decode(m.token,otherAbi).applicable.first { it.id==BasePatchSlots.KEY_UI }
        assertEquals("x86_64", applicable.abi)
        assertFalse(applicable.changed)

        // Android may remove app data during uninstall/reinstall. Start with
        // no catalogue and use the signed current revision of the same OB;
        // the packaged originals already supply every unchanged component.
        val reinstallRoot=folder.newFolder("reinstalled")
        assertFalse(BasePatchStore.hasCachedState(context(reinstallRoot)))
        val reinstalled=BasePatchStore(directory(reinstallRoot,installation),installation,::decode)
        val fresh=fixture(m,d)
        assertEquals(BasePatchResult.STAGED,refresh(reinstalled,fresh))
        assertEquals(1,fresh.objects().size)
        assertEquals(m.revisionId,reinstalled.selectForProcess()?.manifest?.revisionId)
    }

    @Test fun newerSignedGenerationCanRestoreEmbeddedBaseButOldGenerationCannotDowngradeIt() {
        val d=changes(180);val old=manifest(1,d);val s=store();prepare(s,old,d)
        val pinned=requireNotNull(s.selectForProcess())
        pinned.manifest.applicable.filter(BasePatchEntry::changed).forEach{e->assertNotNull(s.openForAttempt(pinned,e));s.loaded(pinned,e)}
        val restored=manifest(2) // explicit authenticated inventory equal to installed bytes
        val f=fixture(restored,emptyMap())
        assertEquals(BasePatchResult.STAGED,refresh(s,f,pinned.manifest.revisionId))
        assertTrue(f.objects().isEmpty())
        assertEquals(old.revisionId,pinned.manifest.revisionId)
        val selected=requireNotNull(store().selectForProcess())
        assertEquals(restored.revisionId,selected.manifest.revisionId)
        assertTrue(selected.manifest.applicable.none(BasePatchEntry::changed))
        selected.manifest.applicable.forEach{assertNull(s.openForAttempt(selected,it))}
        assertFalse(s.canStage(old))
    }


    @Test fun fragmentedSoftQuotaResponseRetainsSixtySecondRetryAndPartial() {
        val d=changes(190);val m=manifest(1,d);val s=store();s.beginTransfer(m)
        val entry=m.applicable.first()
        val prefix=d.getValue(entry.id).copyOfRange(0,12)
        s.partialFile(entry).writeBytes(prefix)
        val json="""{"code":"LOCAL_OBJECT_BUSY"}""".toByteArray()
        val fragmented=object:InputStream(){
            var offset=0
            override fun read():Int=if(offset==json.size)-1 else json[offset++].toInt() and 255
            override fun read(b:ByteArray,off:Int,len:Int):Int{
                if(offset==json.size)return -1
                val count=minOf(3,len,json.size-offset)
                System.arraycopy(json,offset,b,off,count);offset+=count
                return count
            }
        }
        val transport=BasePatchTransport(installation) {
            FixtureConnection(429,mapOf("Retry-After" to "60"),fragmented)
        }
        val error=assertThrows(CloudHttpError::class.java){transport.fetch(m,entry,s,{true})}
        assertEquals("LOCAL_OBJECT_BUSY",error.code)
        assertEquals(60_000L,BasePatchRetryPolicy.delayMs(error,1))
        assertArrayEquals(prefix,s.partialFile(entry).readBytes())
        assertFalse(s.valid(entry))
    }

}
