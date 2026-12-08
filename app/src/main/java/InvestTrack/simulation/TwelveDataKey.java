package InvestTrack.simulation;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Guarda la clave de Twelve Data cifrada en el dispositivo mediante Android Keystore. */
final class TwelveDataKey {
    private static final String STORE = "AndroidKeyStore";
    private static final String ALIAS = "InvestTrackTwelveData";
    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;

    private TwelveDataKey() { }

    // Lectura. El archivo guarda el vector de cifrado seguido de la clave cifrada.
    static String read(Context context) throws GeneralSecurityException, IOException {
        byte[] encoded;
        try {
            encoded = file(context).readFully();
        } catch (FileNotFoundException missing) {
            return null;
        }
        SecretKey storageKey = (SecretKey) keyStore().getKey(ALIAS, null);
        if (storageKey == null || encoded.length <= IV_BYTES) {
            throw new GeneralSecurityException("Incomplete Twelve Data key");
        }
        Cipher cipher = Cipher.getInstance(CIPHER);
        cipher.init(Cipher.DECRYPT_MODE, storageKey, new GCMParameterSpec(128,
                Arrays.copyOf(encoded, IV_BYTES)));
        byte[] decoded = cipher.doFinal(encoded, IV_BYTES, encoded.length - IV_BYTES);
        return new String(decoded, StandardCharsets.UTF_8);
    }

    // Escritura. Si falla el guardado, AtomicFile conserva la versión anterior.
    static void save(Context context, String apiKey) throws GeneralSecurityException, IOException {
        KeyStore store = keyStore();
        SecretKey storageKey = (SecretKey) store.getKey(ALIAS, null);
        if (storageKey == null) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE);
            generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build());
            storageKey = generator.generateKey();
        }
        Cipher cipher = Cipher.getInstance(CIPHER);
        cipher.init(Cipher.ENCRYPT_MODE, storageKey);
        byte[] encrypted = cipher.doFinal(apiKey.getBytes(StandardCharsets.UTF_8));
        AtomicFile file = file(context);
        FileOutputStream output = file.startWrite();
        try {
            output.write(cipher.getIV());
            output.write(encrypted);
            file.finishWrite(output);
        } catch (IOException exception) {
            file.failWrite(output);
            throw exception;
        }
    }

    static void clear(Context context) {
        file(context).delete();
    }

    private static AtomicFile file(Context context) {
        return new AtomicFile(new File(context.getNoBackupFilesDir(), "twelve-data-key"));
    }

    private static KeyStore keyStore() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance(STORE);
        store.load(null);
        return store;
    }
}
