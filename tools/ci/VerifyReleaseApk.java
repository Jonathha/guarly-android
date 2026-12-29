import com.android.apksig.ApkVerifier;
import java.io.File;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Prints exactly one verified APK signer fingerprint; not a Source Stamp. */
class VerifyReleaseApk {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Expected exactly one APK path");
        var result = new ApkVerifier.Builder(new File(args[0])).build().verify();
        if (!result.isVerified() || result.getSignerCertificates().size() != 1) {
            throw new IllegalArgumentException("Release APK must have exactly one valid signer");
        }
        byte[] digest = MessageDigest.getInstance("SHA-256")
            .digest(result.getSignerCertificates().get(0).getEncoded());
        System.out.println(HexFormat.of().withUpperCase().formatHex(digest));
    }
}
