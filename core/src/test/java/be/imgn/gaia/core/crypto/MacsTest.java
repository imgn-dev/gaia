package be.imgn.gaia.core.crypto;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.security.InvalidKeyException;
import java.security.Key;
import java.util.HexFormat;
import java.util.function.Function;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class MacsTest {

    // RFC 4231, test case 2.
    private static final byte[] KEY = "Jefe".getBytes(US_ASCII);
    private static final byte[] DATA = "what do ya want for nothing?".getBytes(US_ASCII);
    private static final String HMAC_SHA256 = "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843";

    @Test
    void givesEachAlgorithmUnderItsStandardName() {
        assertAlgorithm(Macs::hmacMd5, Macs::hmacMd5, "HmacMD5");
        assertAlgorithm(Macs::hmacSha1, Macs::hmacSha1, "HmacSHA1");
        assertAlgorithm(Macs::hmacSha224, Macs::hmacSha224, "HmacSHA224");
        assertAlgorithm(Macs::hmacSha256, Macs::hmacSha256, "HmacSHA256");
        assertAlgorithm(Macs::hmacSha384, Macs::hmacSha384, "HmacSHA384");
        assertAlgorithm(Macs::hmacSha512, Macs::hmacSha512, "HmacSHA512");
    }

    @Test
    void computesTheMacOfTheAlgorithmWithRawKeyBytes() {
        assertThat(hex(Macs.hmacSha256(KEY).doFinal(DATA))).isEqualTo(HMAC_SHA256);
    }

    @Test
    void computesTheMacOfTheAlgorithmWithAKey() {
        assertThat(hex(Macs.hmacSha256(new SecretKeySpec(KEY, "HmacSHA256")).doFinal(DATA)))
                .isEqualTo(HMAC_SHA256);
    }

    @Test
    void givesANewMacEachTime() {
        assertThat(Macs.hmacSha256(KEY)).isNotSameAs(Macs.hmacSha256(KEY));
    }

    @Test
    void rejectsAKeyTheAlgorithmCannotUse() {
        Key publicKey = new Key() {
            @Override
            public String getAlgorithm() {
                return "RSA";
            }

            @Override
            public String getFormat() {
                return "X.509";
            }

            @Override
            public byte[] getEncoded() {
                return new byte[] {1};
            }
        };

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Macs.hmacSha256(publicKey))
                .withMessage("Invalid key for HmacSHA256")
                .withCauseInstanceOf(InvalidKeyException.class);
    }

    @Test
    void rejectsAnEmptyKey() {
        assertThatIllegalArgumentException().isThrownBy(() -> Macs.hmacSha256(new byte[0]));
    }

    // Passing null is the point.
    @Test
    @SuppressWarnings("NullAway")
    void rejectsNullKeys() {
        assertThatNullPointerException()
                .isThrownBy(() -> Macs.hmacSha256((Key) null))
                .withMessage("key");
        assertThatNullPointerException()
                .isThrownBy(() -> Macs.hmacSha256((byte[]) null))
                .withMessage("key");
    }

    private static void assertAlgorithm(
            Function<byte[], Mac> withBytes, Function<Key, Mac> withKey, String standardName) {
        assertThat(withBytes.apply(KEY).getAlgorithm()).isEqualTo(standardName);
        assertThat(withKey.apply(new SecretKeySpec(KEY, standardName)).getAlgorithm())
                .isEqualTo(standardName);
    }

    private static String hex(byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }
}
