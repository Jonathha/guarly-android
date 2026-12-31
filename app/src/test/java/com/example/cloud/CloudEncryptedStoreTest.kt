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
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CloudEncryptedStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val base = CloudBase("a".repeat(64),722,"b".repeat(64))
    private val revision = "00000000-0000-4000-8000-000000000001"
    private val keyString = "83HOaHuZw0qDOOzTEE5r0lSDJn4XBlitqnt0xjn1CL8" // public fixture only
    private val plain = ByteArray(1048577) { (it and 255).toByte() }
    private val hash = MessageDigest.getInstance("SHA-256").digest(plain).joinToString("") { "%02x".format(it) }
    private val module = CloudModule("ui-shell","UI",CLOUD_DEX_KIND,hash,plain.size.toLong(),emptyList(),
        encryptionVersion = CLOUD_ENCRYPTION_VERSION)
    private val manifest = CloudManifest(revision,1L,base,listOf(module),"signed fixture")
    private fun enc(b: ByteArray) = Base64.encodeToString(b,Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    private fun key() = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(ByteArray(32) { it.toByte() },"HmacSHA256"))
        doFinal("guarly-module-key-v1:$hash".toByteArray())
    }
    private fun store() = CloudStore(File(folder.root,"persist"),base, { token, _ ->
        require(token == manifest.token); manifest
    }, requireEncryption = true, runtimeRoot = File(folder.root,"runtime"))
    private fun authorize(store: CloudStore, secret: String = keyString, valid: () -> Boolean = {true}, confirmed: Boolean = true) {
        store.authorize(CloudCacheKey.decode(secret),valid)
        if (confirmed) store.confirmProduct(valid)
    }
    private fun install(store: CloudStore) {
        authorize(store)
        store.partial(hash).writeBytes(CloudCipherTest.wire(plain))
        store.commitEncryptedObject(module,key(),{true})
        store.stage(manifest)
    }

    @Test fun persistedCiphertextRequiresFreshSessionOnColdStartup() {
        val first=store(); install(first)
        assertEquals(revision,first.select(revision)?.revisionId)
        assertArrayEquals(plain,first.objectFile(hash).readBytes())
        val encrypted = File(folder.root,"persist/objects/$hash.cache1")
        assertTrue(encrypted.isFile)
        assertEquals(CloudCipher.cacheSize(module.bytes),encrypted.length())
        assertFalse(File(folder.root,"persist/objects/$hash.jar").exists())
        assertFalse(first.partial(hash).exists())
        first.clearAuthorization()
        assertFalse(first.valid(module))
        val cold=store() // cold-runtime cleanup
        assertFalse(cold.objectFile(hash).exists())
        assertFalse(cold.valid(module))
        assertEquals(revision,cold.advertisedId()) // signed structural hint, never execution.
        assertNull(cold.active())
        authorize(cold,confirmed=false)
        assertTrue(cold.hasReadyStartupRevision(revision))
        assertFalse(cold.objectFile(hash).exists()) // product not materialized pre-confirm.
        assertFalse(cold.valid(module))
        cold.confirmProduct { true }
        assertTrue(cold.valid(module)) // no network.
        assertArrayEquals(plain,cold.objectFile(hash).readBytes())
        assertEquals(revision,cold.select(revision)?.revisionId)
    }

    @Test fun wrongKeyTamperingAndRevocationNeverApproveRuntime() {
        val first=store(); install(first)
        val cold=store()
        authorize(cold,enc(ByteArray(32)))
        assertFalse(cold.valid(module))
        assertFalse(cold.objectFile(hash).exists())
        var current=true
        authorize(cold,valid={current})
        assertTrue(cold.valid(module))
        current=false
        assertFalse(cold.valid(module))
        current=true
        val encrypted=File(folder.root,"persist/objects/$hash.cache1")
        assertTrue(encrypted.setWritable(true))
        java.io.RandomAccessFile(encrypted,"rw").use { file -> file.seek(70); val old=file.readByte(); file.seek(70); file.writeByte(old.toInt() xor 1) }
        assertTrue(encrypted.setReadOnly())
        assertFalse(cold.valid(module))
        assertNull(cold.confirmedRuntimeMismatch(module)) // repairable encrypted-cache damage, no measured runtime mismatch
    }

    @Test fun measuredPreviouslyVerifiedRuntimeMismatchIsDistinctFromMissingCache() {
        val store=store();install(store)
        assertNull(store.confirmedRuntimeMismatch(module))
        val fixture=store.objectFile(hash)
        assertTrue(fixture.setWritable(true))
        fixture.writeBytes(byteArrayOf(1,2,3)) // local synthetic fixture only
        assertTrue(fixture.setReadOnly())
        val observed=store.confirmedRuntimeMismatch(module)
        assertEquals(CloudStore.sha256(fixture),observed)
        assertNotEquals(hash,observed)
        store.clearAuthorization()
        assertNull(store.confirmedRuntimeMismatch(module))
    }

    @Test fun retainedProductCannotOutliveOriginalProofOrAuthorizeAnotherObject() {
        val store=store(); install(store)
        var priorProofLive=true
        val different=module.copy(id="other-product")
        assertTrue(store.authorize(CloudCacheKey.decode(keyString),{true},retainProduct=true,
            retainOnly={ priorProofLive && it == module }))
        assertTrue(store.valid(module))
        assertFalse(store.valid(different))
        // Reauthorization while confirming cannot remove or extend the previous limit.
        assertTrue(store.authorize(CloudCacheKey.decode(keyString),{true},retainProduct=true))
        assertFalse(store.valid(different))
        assertTrue(store.authorize(CloudCacheKey.decode(keyString),{true},retainProduct=true,
            retainOnly={true}))
        assertFalse(store.valid(different))
        priorProofLive=false
        assertFalse(store.valid(module))
        assertFalse(store.valid(different))
        store.confirmProduct { true }
        assertTrue(store.valid(module))
        store.clearAuthorization()
        assertFalse(store.valid(module))
    }

    @Test fun productionStoreRejectsPlaintextDowngradeAndMissingKey() {
        val store=store()
        val legacy=manifest.copy(modules=listOf(module.copy(encryptionVersion=null)))
        assertFalse(store.verifyOffer(legacy))
        store.partial(hash).writeBytes(plain)
        assertThrows(IllegalArgumentException::class.java) { store.commitObject(legacy.modules.single()) }
        assertFalse(store.objectFile(hash).exists())
        store.authorize(null,{true})
        assertThrows(CloudStaleSession::class.java) { store.confirmProduct { true } }
    }

    private class Reply(private val status: Int, private val headers: Map<String,String>, private val body: ByteArray):
        HttpURLConnection(URL("https://fixture.invalid")) {
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy() = false
        override fun getResponseCode() = status
        override fun getHeaderField(name: String?) = headers[name]
        override fun getInputStream() = ByteArrayInputStream(body)
    }
    private fun offer() = CloudOffer("available",revision,manifest.token,"g".repeat(43),cacheKey=CloudCacheKey.decode(keyString))
    private val proof: (ByteArray)->ByteArray = { byteArrayOf(0x30,6,2,1,1,2,1,2) }
    @Test fun transportResumesCiphertextMidChunkAndCommitsEncryptedCache() {
        val store=store(); authorize(store)
        val cipher=CloudCipherTest.wire(plain)
        val cut=1048576 + 5 // inside tag, never truncate valid encrypted prefix to plaintext.
        store.partial(hash).writeBytes(cipher.copyOf(cut))
        val response=Reply(206,mapOf("ETag" to "\"$hash\"","Content-Length" to (cipher.size-cut).toString(),
            "Content-Range" to "bytes $cut-${cipher.size-1}/${cipher.size}","X-Guarly-Module-Key" to enc(key())),
            cipher.copyOfRange(cut,cipher.size))
        var progress=0L
        CloudTransport.fetch(offer(),manifest,module,store,{true},{ progress=it },proof) { response }
        assertEquals("bytes=$cut-",response.getRequestProperty("Range"))
        assertEquals(module.bytes,progress)
        assertTrue(store.valid(module))
        assertArrayEquals(plain,store.objectFile(hash).readBytes())
        assertFalse(store.partial(hash).exists())
    }

    @Test fun transportRequiresKeyAndRejectsPlaintextResponse() {
        val store=store(); authorize(store)
        val cipher=CloudCipherTest.wire(plain)
        val response=Reply(200,mapOf("ETag" to "\"$hash\"","Content-Length" to cipher.size.toString()),cipher)
        assertThrows(CloudIntegrityError::class.java) {
            CloudTransport.fetch(offer(),manifest,module,store,{true},{},proof) { response }
        }
        assertFalse(store.partial(hash).exists())
        val downgrade=Reply(200,mapOf("ETag" to "\"$hash\"","Content-Length" to plain.size.toString(),
            "X-Guarly-Module-Key" to enc(key())),plain)
        assertThrows(CloudIntegrityError::class.java) {
            CloudTransport.fetch(offer(),manifest,module,store,{true},{},proof) { downgrade }
        }
        assertFalse(store.objectFile(hash).exists())
    }

    @Test fun currentSignalKeepsAuthenticatedRamKeyWithoutAnotherRequest() {
        val json=JSONObject().put("status","current").put("revisionId",revision).put("downloadToken","g".repeat(43)).put("cacheKey",keyString)
        val current=CloudOffer.read(json)
        assertNotNull(current.cacheKey)
        assertFalse(current.toString().contains(keyString))
        val reply=Reply(200,emptyMap(),("""{"success":true,"cloud":{"status":"current","revisionId":"$revision"}}""").toByteArray())
        val result=CloudTransport.signal(current,proof) { reply }
        assertSame(current.cacheKey,result.cacheKey)
        assertEquals(current.grant,result.grant)
        assertNull(CloudOffer.read(JSONObject(json.toString()).put("cacheKey",keyString+"=")).cacheKey)
        val invalid=Reply(200,emptyMap(),("""{"success":true,"cloud":{"status":"current","revisionId":"$revision","cacheKey":"invalid"}}""").toByteArray())
        assertThrows(CloudIntegrityError::class.java) { CloudTransport.signal(current,proof) { invalid } }
    }

    @Test fun ciphertextPartCannotRedirectWritesToOtherAppFiles() {
        val store=store(); authorize(store)
        val journal=File(folder.root,"recovery.json").apply { writeText("keep") }
        val partial=File(folder.root,"persist/objects/$hash.part")
        java.nio.file.Files.createSymbolicLink(partial.toPath(),journal.toPath())
        assertThrows(CloudStorageUnavailable::class.java) { store.partial(hash) }
        assertThrows(CloudStorageUnavailable::class.java) {
            CloudTransport.fetch(offer(),manifest,module,store,{true},{},proof) { error("no network") }
        }
        assertEquals("keep",journal.readText())
    }

    @Test fun runtimeCleanupRefusesRedirectedChildAndPreservesExternalJournal() {
        val runtime=File(folder.root,"cloud-runtime").apply { mkdirs() }
        val external=File(folder.root,"external").apply { mkdirs() }
        val journal=File(external,"recovery.json").apply { writeText("keep") }
        java.nio.file.Files.createSymbolicLink(File(runtime,"redirected").toPath(),external.toPath())
        assertFalse(CloudStore.deleteRuntimeTree(runtime))
        assertEquals("keep",journal.readText())
        assertTrue(File(runtime,"redirected").delete())
        assertTrue(CloudStore.deleteRuntimeTree(runtime))
        assertTrue(journal.exists())
    }

    @Test fun migrationRemovesOnlyObsoletePlaintextArtifacts() {
        val cloud=File(folder.root,"cloud").apply { mkdirs() }
        val old=File(cloud,"d".repeat(64)).apply { mkdirs() }
        val current=File(cloud,base.apk).apply { mkdirs() }
        val oldObjects=File(old,"objects").apply { mkdirs() }
        val currentObjects=File(current,"objects").apply { mkdirs() }
        val oldJar=File(oldObjects,"$hash.jar").apply { writeBytes(plain) }
        val oldPart=File(oldObjects,"$hash.part").apply { writeBytes(plain) }
        val oldZip=File(oldObjects,"$hash.zip").apply { writeBytes(plain) }
        val encryptedOld=File(oldObjects,"$hash.cache1").apply { writeBytes(byteArrayOf(1)) }
        val journal=File(old,"recovery.json").apply { writeText("preserve") }
        val currentArtifact=File(currentObjects,"$hash.part").apply { writeBytes(byteArrayOf(2)) }
        assertTrue(CloudStore.pruneLegacyPlaintextCaches(cloud,base.apk))
        assertFalse(oldJar.exists()); assertFalse(oldPart.exists()); assertFalse(oldZip.exists())
        assertTrue(encryptedOld.exists()); assertTrue(journal.exists()); assertTrue(currentArtifact.exists())
    }

    @Test fun signedManifestRecognizesExactNumericEncryptedField() {
        val json=JSONObject().put("schema",1).put("purpose","guarly-cloud-manifest-v1")
            .put("appId","com.jonathha.ffgameoptimizer").put("sourceCommit","c".repeat(40))
            .put("revisionId",revision).put("generation",1).put("hostContract",base.host)
            .put("base",JSONObject().put("versionCode",base.code).put("apkSha256",base.apk))
        val entry=JSONObject().put("id",module.id).put("name",module.name).put("kind",module.kind)
            .put("sha256",hash).put("sizeBytes",module.bytes).put("minSdk",24)
            .put("abis",JSONArray()).put("dependencies",JSONArray()).put("encrypted",1)
        json.put("modules",JSONArray().put(entry))
        fun decoded()=CloudManifest.verify(enc(json.toString().toByteArray())+"."+enc(ByteArray(64)),base) { _,_->true }
        assertTrue(decoded().hasEncryptedModules())
        for (bad in listOf("1",true,0,2,1.5)) {
            entry.put("encrypted",bad)
            assertThrows(IllegalArgumentException::class.java) { decoded() }
        }
        entry.remove("encrypted")
        assertFalse(decoded().hasEncryptedModules())
    }
}
