package be.imgn.gaia.core.crypto;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.assertj.core.api.Assertions.assertThat;

import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class DigestsTest {

    private static final byte[] ABC = "abc".getBytes(US_ASCII);

    // md5() and sha1() are deprecated, but still have to work.
    @Test
    @SuppressWarnings("deprecation")
    void givesEachAlgorithmUnderItsStandardName() {
        assertAlgorithm(Digests::md5, "MD5");
        assertAlgorithm(Digests::sha1, "SHA-1");
        assertAlgorithm(Digests::sha224, "SHA-224");
        assertAlgorithm(Digests::sha256, "SHA-256");
        assertAlgorithm(Digests::sha384, "SHA-384");
        assertAlgorithm(Digests::sha512, "SHA-512");
    }

    // md5() and sha1() are deprecated, but still have to work.
    @Test
    @SuppressWarnings("deprecation")
    void computesTheDigestOfTheAlgorithm() {
        assertThat(hex(Digests.md5().digest(ABC))).isEqualTo("900150983cd24fb0d6963f7d28e17f72");
        assertThat(hex(Digests.sha1().digest(ABC))).isEqualTo("a9993e364706816aba3e25717850c26c9cd0d89d");
        assertThat(hex(Digests.sha256().digest(ABC)))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void givesANewDigestEachTime() {
        assertThat(Digests.sha256()).isNotSameAs(Digests.sha256());
    }

    private static void assertAlgorithm(Supplier<MessageDigest> digest, String standardName) {
        assertThat(digest.get().getAlgorithm()).isEqualTo(standardName);
    }

    private static String hex(byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }
}
