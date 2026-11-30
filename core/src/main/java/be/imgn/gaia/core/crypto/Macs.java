package be.imgn.gaia.core.crypto;

import static java.util.Objects.requireNonNull;

import java.security.InvalidKeyException;
import java.security.Key;
import java.security.NoSuchAlgorithmException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Message authentication codes (MACs) of the JDK, made by a method instead of a name that could be mistyped, and
 * already initialized with their key, without the checked {@link NoSuchAlgorithmException} and
 * {@link InvalidKeyException}.
 *
 * <pre>{@code
 * byte[] signature = Macs.hmacSha256(secret).doFinal(payload);
 * }</pre>
 *
 * <p>Every Java runtime must support {@link #hmacSha1(Key)} and {@link #hmacSha256(Key)}, so they never fail for want
 * of a provider. The JDK supports the others too, but a runtime whose security providers were configured differently,
 * such as one restricted to FIPS-approved algorithms, may not: they then throw {@link IllegalStateException}.
 *
 * <p>The key is either a {@link Key}, or the raw bytes of a secret key, which are copied. A key that the algorithm
 * cannot use throws {@link IllegalArgumentException}, and so does an empty array.
 *
 * <p>A MAC is not thread-safe, so each call returns a new one, from the most preferred security provider that supports
 * its algorithm and key. To check a MAC received from elsewhere, compare it with
 * {@link java.security.MessageDigest#isEqual(byte[], byte[])}, whose time doesn't depend on how many leading bytes
 * match.
 *
 * @see <a href="https://docs.oracle.com/en/java/javase/25/docs/specs/security/standard-names.html">Java Security
 *     Standard Algorithm Names</a>
 * @since 0.2.0
 */
public final class Macs {

    private Macs() {}

    /**
     * Returns a new HMAC with MD5, initialized with a key.
     *
     * @param key the secret key
     * @return a new MAC, ready to compute
     * @throws IllegalArgumentException if the algorithm cannot use {@code key}
     * @throws IllegalStateException if no security provider supports HmacMD5
     */
    public static Mac hmacMd5(Key key) {
        return mac("HmacMD5", key);
    }

    /**
     * Returns a new HMAC with MD5, initialized with a key given as raw bytes.
     *
     * @param key the bytes of the secret key; copied
     * @return a new MAC, ready to compute
     * @throws IllegalArgumentException if {@code key} is empty
     * @throws IllegalStateException if no security provider supports HmacMD5
     */
    public static Mac hmacMd5(byte[] key) {
        return mac("HmacMD5", key);
    }

    /**
     * Returns a new HMAC with SHA-1, initialized with a key. Every Java runtime supports it.
     *
     * @param key the secret key
     * @return a new MAC, ready to compute
     * @throws IllegalArgumentException if the algorithm cannot use {@code key}
     */
    public static Mac hmacSha1(Key key) {
        return mac("HmacSHA1", key);
    }

    /**
     * Returns a new HMAC with SHA-1, initialized with a key given as raw bytes. Every Java runtime supports it.
     *
     * @param key the bytes of the secret key; copied
     * @return a new MAC, ready to compute
     * @throws IllegalArgumentException if {@code key} is empty
     */
    public static Mac hmacSha1(byte[] key) {
        return mac("HmacSHA1", key);
    }

    /**
     * Returns a new HMAC with SHA-224, initialized with a key.
     *
     * @param key the secret key
     * @return a new MAC, ready to compute
     * @throws IllegalArgumentException if the algorithm cannot use {@code key}
     * @throws IllegalStateException if no security provider supports HmacSHA224
     */
    public static Mac hmacSha224(Key key) {
        return mac("HmacSHA224", key);
    }

    /**
     * Returns a new HMAC with SHA-224, initialized with a key given as raw bytes.
     *
     * @param key the bytes of the secret key; copied
     * @return a new MAC, ready to compute
     * @throws IllegalArgumentException if {@code key} is empty
     * @throws IllegalStateException if no security provider supports HmacSHA224
     */
    public static Mac hmacSha224(byte[] key) {
        return mac("HmacSHA224", key);
    }

    /**
     * Returns a new HMAC with SHA-256, initialized with a key. Every Java runtime supports it.
     *
     * @param key the secret key
     * @return a new MAC, ready to compute
     * @throws IllegalArgumentException if the algorithm cannot use {@code key}
     */
    public static Mac hmacSha256(Key key) {
        return mac("HmacSHA256", key);
    }

    /**
     * Returns a new HMAC with SHA-256, initialized with a key given as raw bytes. Every Java runtime supports it.
     *
     * @param key the bytes of the secret key; copied
     * @return a new MAC, ready to compute
     * @throws IllegalArgumentException if {@code key} is empty
     */
    public static Mac hmacSha256(byte[] key) {
        return mac("HmacSHA256", key);
    }

    /**
     * Returns a new HMAC with SHA-384, initialized with a key.
     *
     * @param key the secret key
     * @return a new MAC, ready to compute
     * @throws IllegalArgumentException if the algorithm cannot use {@code key}
     * @throws IllegalStateException if no security provider supports HmacSHA384
     */
    public static Mac hmacSha384(Key key) {
        return mac("HmacSHA384", key);
    }

    /**
     * Returns a new HMAC with SHA-384, initialized with a key given as raw bytes.
     *
     * @param key the bytes of the secret key; copied
     * @return a new MAC, ready to compute
     * @throws IllegalArgumentException if {@code key} is empty
     * @throws IllegalStateException if no security provider supports HmacSHA384
     */
    public static Mac hmacSha384(byte[] key) {
        return mac("HmacSHA384", key);
    }

    /**
     * Returns a new HMAC with SHA-512, initialized with a key.
     *
     * @param key the secret key
     * @return a new MAC, ready to compute
     * @throws IllegalArgumentException if the algorithm cannot use {@code key}
     * @throws IllegalStateException if no security provider supports HmacSHA512
     */
    public static Mac hmacSha512(Key key) {
        return mac("HmacSHA512", key);
    }

    /**
     * Returns a new HMAC with SHA-512, initialized with a key given as raw bytes.
     *
     * @param key the bytes of the secret key; copied
     * @return a new MAC, ready to compute
     * @throws IllegalArgumentException if {@code key} is empty
     * @throws IllegalStateException if no security provider supports HmacSHA512
     */
    public static Mac hmacSha512(byte[] key) {
        return mac("HmacSHA512", key);
    }

    private static Mac mac(String algorithm, byte[] key) {
        requireNonNull(key, "key");
        return mac(algorithm, new SecretKeySpec(key, algorithm));
    }

    private static Mac mac(String algorithm, Key key) {
        requireNonNull(key, "key");
        Mac mac;
        try {
            mac = Mac.getInstance(algorithm);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("No security provider supports " + algorithm, e);
        }
        try {
            mac.init(key);
        } catch (InvalidKeyException e) {
            throw new IllegalArgumentException("Invalid key for " + algorithm, e);
        }
        return mac;
    }
}
