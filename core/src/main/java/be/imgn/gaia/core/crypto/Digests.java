package be.imgn.gaia.core.crypto;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Message digests of the JDK, made by a method instead of a name that could be mistyped, and without the checked
 * {@link NoSuchAlgorithmException}.
 *
 * <pre>{@code
 * byte[] hash = Digests.sha256().digest(data);
 * }</pre>
 *
 * <p>Every Java runtime must support {@link #sha1()}, {@link #sha256()} and {@link #sha384()}, so they never fail. The
 * JDK supports the others too, but a runtime whose security providers were configured differently, such as one
 * restricted to FIPS-approved algorithms, may not: they then throw {@link IllegalStateException}.
 *
 * <p>A digest is not thread-safe, so each call returns a new one, from the most preferred security provider that
 * supports its algorithm.
 *
 * @see <a href="https://docs.oracle.com/en/java/javase/25/docs/specs/security/standard-names.html">Java Security
 *     Standard Algorithm Names</a>
 * @since 0.2.0
 */
public final class Digests {

    private Digests() {}

    /**
     * Returns a new MD5 digest.
     *
     * @return a new digest
     * @throws IllegalStateException if no security provider supports MD5
     * @deprecated The JDK lists MD5 among its legacy algorithms, in the {@code jdk.security.legacyAlgorithms} security
     *     property: it is broken for security. Use {@link #sha256()}, or keep MD5 only for checksums that a format or a
     *     protocol requires.
     */
    @Deprecated(since = "0.2.0")
    public static MessageDigest md5() {
        return digest("MD5");
    }

    /**
     * Returns a new SHA-1 digest. Every Java runtime supports it.
     *
     * @return a new digest
     * @deprecated The JDK lists SHA-1 among its legacy algorithms, in the {@code jdk.security.legacyAlgorithms}
     *     security property: it is broken for security. Use {@link #sha256()}, or keep SHA-1 only for checksums that a
     *     format or a protocol requires.
     */
    @Deprecated(since = "0.2.0")
    public static MessageDigest sha1() {
        return digest("SHA-1");
    }

    /**
     * Returns a new SHA-224 digest.
     *
     * @return a new digest
     * @throws IllegalStateException if no security provider supports SHA-224
     */
    public static MessageDigest sha224() {
        return digest("SHA-224");
    }

    /**
     * Returns a new SHA-256 digest. Every Java runtime supports it.
     *
     * @return a new digest
     */
    public static MessageDigest sha256() {
        return digest("SHA-256");
    }

    /**
     * Returns a new SHA-384 digest. Every Java runtime supports it.
     *
     * @return a new digest
     */
    public static MessageDigest sha384() {
        return digest("SHA-384");
    }

    /**
     * Returns a new SHA-512 digest.
     *
     * @return a new digest
     * @throws IllegalStateException if no security provider supports SHA-512
     */
    public static MessageDigest sha512() {
        return digest("SHA-512");
    }

    private static MessageDigest digest(String algorithm) {
        try {
            return MessageDigest.getInstance(algorithm);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("No security provider supports " + algorithm, e);
        }
    }
}
