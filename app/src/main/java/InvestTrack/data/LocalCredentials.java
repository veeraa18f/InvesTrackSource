package InvestTrack.data;

import android.os.Build;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.UUID;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Formatos versionados para contraseñas y verificadores de códigos de recuperación. */
final class LocalCredentials {
    private static final SecureRandom RANDOM = new SecureRandom();
    // Contraseña publicada del perfil de ejemplo. Las cuentas nuevas usan una sal aleatoria.
    static final String DEMO_PASSWORD_HASH = "sha1$stir9prElQe20Pn1b3qkpg==$nNgybYo787kINyX5hO3blJPLJkox5dHxJ2+a65LR9DM=";

    private LocalCredentials() {}

    static String passwordHash(String password) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        String algorithm = Build.VERSION.SDK_INT >= 26 ? "sha256" : "sha1";
        return algorithm + "$" + encode(salt) + "$" + encode(derive(password, salt, algorithm));
    }

    static boolean passwordMatches(String password, String encoded) {
        String[] parts = encoded.split("\\$", -1);
        if (parts.length != 3 || (!parts[0].equals("sha256") && !parts[0].equals("sha1"))) {
            return false;
        }
        try {
            byte[] salt = Base64.decode(parts[1], Base64.NO_WRAP);
            byte[] hash = Base64.decode(parts[2], Base64.NO_WRAP);
            return salt.length == 16 && hash.length == 32
                    && MessageDigest.isEqual(hash, derive(password, salt, parts[0]));
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    static String newRecoveryCode() {
        return UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
    }

    static String recoveryHash(String userId, String code) {
        try {
            String normalized = code.trim().replace("-", "").toUpperCase(Locale.ROOT);
            return encode(MessageDigest.getInstance("SHA-256")
                    .digest((userId + ":" + normalized).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Cannot hash recovery code", exception);
        }
    }

    static boolean recoveryMatches(String userId, String code, String encoded) {
        return encoded != null && MessageDigest.isEqual(
                recoveryHash(userId, code).getBytes(StandardCharsets.UTF_8),
                encoded.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] derive(String password, byte[] salt, String format) {
        boolean legacy = format.equals("sha1");
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, legacy ? 1_400_000 : 600_000, 256);
        try {
            return SecretKeyFactory.getInstance(legacy ? "PBKDF2WithHmacSHA1" : "PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Cannot verify local password", exception);
        } finally {
            spec.clearPassword();
        }
    }

    private static String encode(byte[] bytes) {
        return Base64.encodeToString(bytes, Base64.NO_WRAP);
    }
}
