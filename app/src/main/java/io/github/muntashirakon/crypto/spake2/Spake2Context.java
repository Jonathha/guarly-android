package io.github.muntashirakon.crypto.spake2;

import com.example.ui.zayon.b;
import com.example.cloud.ui.CloudNativeLibraries;
import java.io.File;
import java.util.Arrays;
import javax.security.auth.Destroyable;

/* JADX INFO: loaded from: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/io/github/muntashirakon/crypto/spake2/Spake2Context.smali */
@androidx.annotation.Keep
public class Spake2Context implements Destroyable {
    public static final int MAX_KEY_SIZE = 64;
    public static final int MAX_MSG_SIZE = 32;
    private final long mCtx;
    private boolean mDisablePasswordScalarHack;
    private volatile boolean mIsDestroyed;
    private final byte[] mMyMsg = new byte[32];

    private static String loadedToken;
    private static Throwable loadFailure;
    private final String revisionToken;

    private static synchronized String ensureLoaded() {
        String token = CloudNativeLibraries.verifiedModuleTokenOrNull();
        if (token == null || CloudNativeLibraries.moduleIdOrNull("spake2") == null
                || (loadedToken != null && !loadedToken.equals(token))) {
            throw new IllegalStateException("Motor de pareamento indisponível na revisão Nuvem ativa");
        }
        if (loadFailure != null) {
            throw new IllegalStateException("Motor de pareamento não carregado", loadFailure);
        }
        if (loadedToken == null) {
            File verified = CloudNativeLibraries.libraryFileOrNull("spake2");
            if (verified == null || !token.equals(CloudNativeLibraries.verifiedModuleTokenOrNull())) {
                throw new IllegalStateException("Motor de pareamento indisponível na revisão Nuvem ativa");
            }
            try {
                System.load(verified.getAbsolutePath());
                loadedToken = token;
            } catch (RuntimeException | LinkageError failure) {
                loadFailure = failure;
                try { CloudNativeLibraries.reportLoadFailure("spake2"); }
                catch (RuntimeException | LinkageError ignored) {}
                throw new IllegalStateException("Motor de pareamento não carregado", failure);
            }
        }
        return token;
    }

    public boolean isAuthorized() {
        try {
            return !this.mIsDestroyed && revisionToken.equals(CloudNativeLibraries.verifiedModuleTokenOrNull())
                    && CloudNativeLibraries.moduleIdOrNull("spake2") != null;
        } catch (RuntimeException | LinkageError unavailable) { return false; }
    }

    public Spake2Context(Spake2Role spake2Role, byte[] bArr, byte[] bArr2) {
        this.revisionToken = ensureLoaded();
        long jAllocNewContext;
        try {
            jAllocNewContext = allocNewContext(spake2Role.ordinal(), bArr, bArr2);
        } catch (LinkageError failure) {
            try { CloudNativeLibraries.reportLoadFailure("spake2"); }
            catch (RuntimeException | LinkageError ignored) {}
            throw new IllegalStateException("Motor de pareamento não inicializado", failure);
        }
        this.mCtx = jAllocNewContext;
        if (jAllocNewContext == 0) {
            throw new UnsupportedOperationException("Could not allocate native context");
        }
    }

    private static native long allocNewContext(int i, byte[] bArr, byte[] bArr2);

    private static native void destroy(long j);

    private static native byte[] generateMessage(long j, byte[] bArr);

    private static native byte[] processMessage(long j, byte[] bArr);

    @Override // javax.security.auth.Destroyable
    public synchronized void destroy() {
        if (this.mIsDestroyed) return;
        this.mIsDestroyed = true;
        Arrays.fill(this.mMyMsg, (byte) 0);
        // Safe cleanup of an existing native context even after lease expiry.
        destroy(this.mCtx);
    }

    public synchronized byte[] generateMessage(byte[] bArr) {
        if (!isAuthorized()) {
            b.d("Pairing context unavailable.");
            return null;
        }
        byte[] bArrGenerateMessage = generateMessage(this.mCtx, bArr);
        if (bArrGenerateMessage != null) {
            System.arraycopy(bArrGenerateMessage, 0, this.mMyMsg, 0, 32);
            return bArrGenerateMessage;
        }
        b.d("Generated empty message");
        return null;
    }

    public byte[] getMyMsg() {
        return this.mMyMsg;
    }

    @Override // javax.security.auth.Destroyable
    public boolean isDestroyed() {
        return this.mIsDestroyed;
    }

    public boolean isDisablePasswordScalarHack() {
        return this.mDisablePasswordScalarHack;
    }

    public synchronized byte[] processMessage(byte[] bArr) {
        if (!isAuthorized()) {
            b.d("Pairing context unavailable.");
            return null;
        }
        byte[] bArrProcessMessage = processMessage(this.mCtx, bArr);
        if (bArrProcessMessage != null) {
            return bArrProcessMessage;
        }
        b.d("No key was returned");
        return null;
    }

    public void setDisablePasswordScalarHack(boolean z) {
        this.mDisablePasswordScalarHack = z;
        throw new UnsupportedOperationException("Not implemented yet.");
    }
}
