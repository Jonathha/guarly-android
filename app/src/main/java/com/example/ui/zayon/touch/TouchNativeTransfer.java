package com.example.ui.zayon.touch;

import android.content.Context;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import com.example.cloud.ui.CloudNativeLibraries;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.UUID;

/**
 * The Shizuku user service is not the application's UID and cannot assume
 * it can open app-private files. Pass a read-only descriptor to the signed
 * native archive, never a filesystem path or unverified extracted library.
 *
 * The service independently verifies the signed base/revision, archive
 * SHA-256, allowed ZIP layout and process ABI through CloudNativeLibraries.
 * The shell-UID temporary directory is private and uniquely created. Files
 * are unlinked after mapping, and a different generation cannot replace a
 * library in the same process.
 */
final class TouchNativeTransfer {
    static final String LIBRARY = "guarly_manual_touch";
    static final int MAX_TOKEN_CHARS = 256 * 1024; // stay below Binder transaction limit
    private static final long MAX_ARCHIVE_BYTES = 250_000_000L;
    private static final String TEMP_ROOT = "/data/local/tmp";
    private static String loadedToken, loadedModuleId;
    private static boolean attemptedMapping;
    enum Result { READY, UNAVAILABLE, LOAD_FAILED }

    private TouchNativeTransfer() {}

    static synchronized boolean isLoaded() { return loadedToken != null; }
    static synchronized boolean matches(String token, String moduleId) {
        return loadedToken != null && loadedToken.equals(token) && loadedModuleId.equals(moduleId);
    }

    /** Caller owns descriptor and closes it in its transaction's finally. */
    static synchronized Result load(Context context, ParcelFileDescriptor source,
                                     String token, String moduleId) {
        if (context == null || Process.myUid() != 2000 || source == null
                || token == null || token.isEmpty() || token.length() > MAX_TOKEN_CHARS
                || moduleId == null || !moduleId.matches("[a-z][a-z0-9-]{0,63}")) return Result.UNAVAILABLE;
        if (loadedToken != null) {
            // No hot swap even when another correctly signed generation exists.
            return loadedToken.equals(token) && loadedModuleId.equals(moduleId)
                    ? Result.READY : Result.UNAVAILABLE;
        }
        if (attemptedMapping) return Result.LOAD_FAILED; // no JNI retry in same process
        File directory = null;
        boolean ownDirectory = false;
        try {
            StructStat stat = Os.fstat(source.getFileDescriptor());
            if (!OsConstants.S_ISREG(stat.st_mode) || stat.st_size <= 0
                    || stat.st_size > MAX_ARCHIVE_BYTES
                    || (Os.fcntlInt(source.getFileDescriptor(), OsConstants.F_GETFL, 0)
                        & OsConstants.O_ACCMODE) != OsConstants.O_RDONLY) return Result.UNAVAILABLE;

            // Create the private shell directory atomically, without following
            // an attacker-controlled existing pathname. Failure is unavailable,
            // not a reason to widen file permissions or retain an APK fallback.
            directory = new File(TEMP_ROOT, "guarly-touch-" + UUID.randomUUID());
            Os.mkdir(directory.getAbsolutePath(), 0700);
            ownDirectory = true;
            StructStat dirStat = Os.lstat(directory.getAbsolutePath());
            if (!OsConstants.S_ISDIR(dirStat.st_mode) || dirStat.st_uid != Process.myUid()
                    || (dirStat.st_mode & 0077) != 0) return Result.UNAVAILABLE;
            File archive = new File(directory, "native.zip");
            if (!archive.createNewFile()) return Result.UNAVAILABLE;

            // Duplicate so AutoCloseInputStream closes only our own descriptor.
            // Verify the copied bytes, not the mutable original pathname.
            try (InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(
                    ParcelFileDescriptor.dup(source.getFileDescriptor()));
                 FileOutputStream output = new FileOutputStream(archive)) {
                // Start at offset zero even if the sender passed a positioned FD.
                Os.lseek(source.getFileDescriptor(), 0, OsConstants.SEEK_SET);
                Os.chmod(archive.getAbsolutePath(), 0400);
                long count = 0;
                byte[] buffer = new byte[65536];
                for (int read; (read = input.read(buffer)) != -1;) {
                    if (read <= 0 || (count += read) > stat.st_size) return Result.UNAVAILABLE;
                    output.write(buffer, 0, read);
                }
                if (count != stat.st_size) return Result.UNAVAILABLE;
                output.getFD().sync();
            }
            File destination = new File(directory, "verified");
            Os.mkdir(destination.getAbsolutePath(), 0700);
            File library = CloudNativeLibraries.extractForService(
                    context, token, moduleId, archive, LIBRARY, destination);
            // The verification helper guarantees authentic bytes and ABI.
            // Retain local containment/ownership checks at the execution boundary.
            if (library == null || !library.isFile() || library.canWrite()
                    || !library.getCanonicalPath().startsWith(destination.getCanonicalPath() + File.separator)) {
                return Result.UNAVAILABLE;
            }
            StructStat libraryStat = Os.lstat(library.getAbsolutePath());
            if (!OsConstants.S_ISREG(libraryStat.st_mode) || libraryStat.st_uid != Process.myUid()
                    || (libraryStat.st_mode & 0222) != 0) return Result.UNAVAILABLE;

            // Both JNI classes and this helper are defined by the same service
            // classloader. Loading the verified file binds their native exports.
            attemptedMapping = true;
            try {
                System.load(library.getAbsolutePath());
            } catch (RuntimeException | LinkageError failure) {
                return Result.LOAD_FAILED;
            }
            loadedToken = token;
            loadedModuleId = moduleId;
            return Result.READY;
        } catch (Exception | LinkageError unavailable) {
            // Android/SELinux can deny FD transfer, copy or executable mapping.
            // Never claim native support, relax SELinux or load from the APK.
            return Result.UNAVAILABLE;
        } finally {
            if (ownDirectory) deleteOwnedTree(directory);
        }
    }

    private static void deleteOwnedTree(File file) {
        try {
            StructStat stat = Os.lstat(file.getAbsolutePath());
            if (stat.st_uid != Process.myUid()) return;
            if (OsConstants.S_ISDIR(stat.st_mode)) {
                File[] children = file.listFiles();
                if (children != null) for (File child : children) deleteOwnedTree(child);
                // File.delete removes the directory entry only if empty.
                file.delete();
            } else {
                // lstat avoids following symlinks during cleanup.
                // File.delete removes the link itself, not its target.
                file.delete();
            }
        } catch (Exception ignored) {
            // It remains in a mode-0700 random directory, never made writable
            // to other UIDs; an unavailable cleanup is not an authorization.
        }
    }
}
