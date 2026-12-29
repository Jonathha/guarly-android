package com.example.cloud;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.util.Arrays;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;

public final class CloudCipherTest {
    private static final int CHUNK = 1048576;
    private static final byte[] CACHE = Base64.getUrlDecoder().decode("83HOaHuZw0qDOOzTEE5r0lSDJn4XBlitqnt0xjn1CL8");
    private static byte[] master() {
        byte[] bytes = new byte[32]; for (int i=0; i<bytes.length; i++) bytes[i]=(byte)i; return bytes;
    }
    private static String sha(byte[] b) throws GeneralSecurityException {
        StringBuilder s = new StringBuilder(); for (byte n : MessageDigest.getInstance("SHA-256").digest(b))
            s.append(String.format("%02x", n & 255)); return s.toString();
    }
    private static byte[] getKey(String hash) throws GeneralSecurityException {
        Mac m = Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(master(),"HmacSHA256"));
        return m.doFinal(("guarly-module-key-v1:"+hash).getBytes(StandardCharsets.UTF_8));
    }
    // Independent build-side implementation for cross-language wire fixtures.
    static byte[] wire(byte[] input) throws Exception {
        String hash = sha(input); byte[] key = getKey(hash);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int pos=0, i=0;pos<input.length;pos+=CHUNK,i++) {
            int n = Math.min(CHUNK,input.length-pos);
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,ByteBuffer.allocate(12).putInt(1).putLong(i).array()));
            c.updateAAD(("guarly-module-v1:"+hash+":"+input.length+":"+i).getBytes(StandardCharsets.UTF_8));
            out.write(c.doFinal(input,pos,n));
        }
        return out.toByteArray();
    }
    private static byte[] cache(byte[] plain,byte[] sealed,byte[] moduleKey) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CloudCipher.transportToCache(new ByteArrayInputStream(sealed),out,plain.length,sha(plain),moduleKey,CACHE,()->true);
        return out.toByteArray();
    }
    private static byte[] runtime(byte[] plain,byte[] cache,byte[] cacheKey) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CloudCipher.cacheToRuntime(new ByteArrayInputStream(cache),out,plain.length,sha(plain),cacheKey,()->true);
        return out.toByteArray();
    }
    private static byte[] boundary() {
        byte[] plain = new byte[CHUNK+1]; for(int i=0;i<CHUNK;i++)plain[i]=(byte)i; plain[CHUNK]='X'; return plain;
    }
    @Test public void independentPythonVectorsAndChunkBoundary() throws Exception {
        byte[] shortInput="Guarly v1 test fixture".getBytes(StandardCharsets.UTF_8);
        byte[] boundaryInput=boundary();
        assertEquals("cb0e0e4486d6c0e93b3e31f217645f5c2c7c8edaf6721fe11913a862c375e63e",sha(wire(shortInput)));
        assertEquals("902a97a72a8d8d065b5a73f5b07ce688129780a94338046618144520fb251569",sha(wire(boundaryInput)));
        for(byte[] plain:new byte[][]{shortInput,boundaryInput,Arrays.copyOf(boundaryInput,CHUNK)}) {
            byte[] sealed=wire(plain), key=getKey(sha(plain));
            assertEquals(CloudCipher.wireSize(plain.length),sealed.length);
            byte[] first=cache(plain,sealed,key),second=cache(plain,sealed,key);
            assertEquals(CloudCipher.cacheSize(plain.length),first.length);
            assertFalse(Arrays.equals(first,second)); // fresh cache nonce even for same object.
            assertArrayEquals(plain,runtime(plain,first,CACHE));
            assertArrayEquals(plain,runtime(plain,second,CACHE));
            assertEquals(plain.length,CloudCipher.plainProgress(plain.length,sealed.length));
        }
    }
    @Test public void transportRejectsTamperWrongKeyTruncatedTrailingOrSwappedChunks() throws Exception {
        byte[] plain=boundary(),sealed=wire(plain),key=getKey(sha(plain));
        byte[] tampered=sealed.clone(); tampered[17]^=1;
        assertThrows(GeneralSecurityException.class,()->cache(plain,tampered,key));
        assertThrows(GeneralSecurityException.class,()->cache(plain,sealed,new byte[32]));
        assertThrows(EOFException.class,()->cache(plain,Arrays.copyOf(sealed,sealed.length-1),key));
        assertThrows(GeneralSecurityException.class,()->cache(plain,Arrays.copyOf(sealed,sealed.length+1),key));
        byte[] swapped=sealed.clone();
        System.arraycopy(sealed,CHUNK+16,swapped,0,17);
        System.arraycopy(sealed,0,swapped,17,CHUNK+16);
        assertThrows(GeneralSecurityException.class,()->cache(plain,swapped,key));
    }
    @Test public void cacheRejectsWrongDeviceKeyCorruptionAndInsertion() throws Exception {
        byte[] plain=boundary(),data=cache(plain,wire(plain),getKey(sha(plain)));
        assertThrows(GeneralSecurityException.class,()->runtime(plain,data,new byte[32]));
        byte[] corrupt=data.clone(); corrupt[CHUNK+1]^=1;
        assertThrows(GeneralSecurityException.class,()->runtime(plain,corrupt,CACHE));
        assertThrows(EOFException.class,()->runtime(plain,Arrays.copyOf(data,data.length-1),CACHE));
        assertThrows(GeneralSecurityException.class,()->runtime(plain,Arrays.copyOf(data,data.length+1),CACHE));
    }
    @Test public void sessionRevocationInterruptsBeforePublishingBytes() throws Exception {
        byte[] plain=boundary(),sealed=wire(plain);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        assertThrows(InterruptedIOException.class,()->CloudCipher.transportToCache(new ByteArrayInputStream(sealed),out,plain.length,sha(plain),getKey(sha(plain)),CACHE,()->false));
        assertEquals(0,out.size());
        byte[] cached=cache(plain,sealed,getKey(sha(plain)));
        AtomicInteger checks = new AtomicInteger();
        ByteArrayOutputStream runtime=new ByteArrayOutputStream();
        assertThrows(InterruptedIOException.class,()->CloudCipher.cacheToRuntime(new ByteArrayInputStream(cached),runtime,plain.length,sha(plain),CACHE,()->checks.incrementAndGet()<=2));
        assertEquals(CHUNK,runtime.size()); // caller discards unpublished temporary output.
    }
    @Test public void progressRemainsBoundedInCiphertextTagAndAtResume() {
        long length=CHUNK+1L;
        assertEquals(0,CloudCipher.plainProgress(length,0));
        assertEquals(CHUNK,CloudCipher.plainProgress(length,CHUNK));
        assertEquals(CHUNK,CloudCipher.plainProgress(length,CHUNK+15L));
        assertEquals(CHUNK,CloudCipher.plainProgress(length,CHUNK+16L));
        assertEquals(length,CloudCipher.plainProgress(length,CloudCipher.wireSize(length)));
        assertThrows(IllegalArgumentException.class,()->CloudCipher.wireSize(0));
        assertThrows(IllegalArgumentException.class,()->CloudCipher.wireSize(250_000_001L));
    }
}
