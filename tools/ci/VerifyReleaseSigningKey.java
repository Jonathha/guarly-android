import java.io.File;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.util.Arrays;

class VerifyReleaseSigningKey {
    public static void main(String[] args) {
        char[] storePassword = System.getenv("STORE_PASSWORD").toCharArray();
        char[] keyPassword = System.getenv("KEY_PASSWORD").toCharArray();
        boolean usable;
        try {
            KeyStore store = KeyStore.getInstance(new File(args[0]), storePassword);
            usable = store.getKey(System.getenv("KEY_ALIAS"), keyPassword) instanceof PrivateKey;
        } catch (Exception ignored) {
            usable = false;
        } finally {
            Arrays.fill(storePassword, '\0');
            Arrays.fill(keyPassword, '\0');
        }
        if (!usable) System.exit(1);
    }
}
