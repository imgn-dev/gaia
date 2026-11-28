package be.imgn.gaia.core.base;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.nio.CharBuffer;
import java.util.function.IntPredicate;
import org.junit.jupiter.api.Test;

class CodePointMatcherTest {

    private static final int GRINNING = 0x1F600;
    private static final String SMILE = "😀";

    private static final CodePointMatcher SURROGATES =
            CodePointMatcher.inRange(Character.MIN_SURROGATE, Character.MAX_SURROGATE);
    private static final CodePointMatcher VOWELS = CodePointMatcher.anyOf("aeiou");
    private static final CodePointMatcher DIGITS = CodePointMatcher.inRange('0', '9');

    @Test
    void matchesAnyOrNoCodePoint() {
        assertThat(CodePointMatcher.any().test('a')).isTrue();
        assertThat(CodePointMatcher.any().test(GRINNING)).isTrue();
        assertThat(CodePointMatcher.any().test(-1)).isFalse();
        assertThat(CodePointMatcher.any().test(Character.MAX_CODE_POINT + 1)).isFalse();
        assertThat(CodePointMatcher.none().test('a')).isFalse();
    }

    @Test
    void matchesOneCodePoint() {
        assertThat(CodePointMatcher.is('a').test('a')).isTrue();
        assertThat(CodePointMatcher.is('a').test('b')).isFalse();
        assertThat(CodePointMatcher.is(GRINNING).test(GRINNING)).isTrue();
        assertThat(CodePointMatcher.isNot('a').test('a')).isFalse();
        assertThat(CodePointMatcher.isNot('a').test('b')).isTrue();
    }

    @Test
    void matchesTheCodePointsOfAText() {
        assertThat(VOWELS.test('e')).isTrue();
        assertThat(VOWELS.test('b')).isFalse();
        assertThat(VOWELS.test('a' + 64)).isFalse();
        assertThat(VOWELS.test('a' + 128)).isFalse();
        assertThat(VOWELS.test(-1)).isFalse();
        assertThat(CodePointMatcher.anyOf("").test('a')).isFalse();
        assertThat(CodePointMatcher.anyOf("a").test('a')).isTrue();
        assertThat(CodePointMatcher.anyOf("\0\u007F").retainFrom("a\0b\u007F")).isEqualTo("\0\u007F");
        assertThat(CodePointMatcher.noneOf("ab").retainFrom("abcabd")).isEqualTo("cd");
    }

    @Test
    void matchesCodePointsBeyondAscii() {
        var matcher = CodePointMatcher.anyOf("zé" + SMILE + "a");

        assertThat(matcher.test('é')).isTrue();
        assertThat(matcher.test(GRINNING)).isTrue();
        assertThat(matcher.test('a')).isTrue();
        assertThat(matcher.test('e')).isFalse();
        assertThat(matcher.test(SMILE.charAt(0))).isFalse();
    }

    @Test
    void matchesARange() {
        assertThat(DIGITS.matchesAllOf("0123456789")).isTrue();
        assertThat(DIGITS.test('/')).isFalse();
        assertThat(DIGITS.test(':')).isFalse();
        assertThat(CodePointMatcher.inRange('a', 'a').test('a')).isTrue();
        assertThat(CodePointMatcher.inRange(0x1F600, 0x1F64F).test(GRINNING)).isTrue();
    }

    @Test
    void matchesAsciiAndWhitespace() {
        assertThat(CodePointMatcher.ascii().matchesAllOf("a\0\u007F")).isTrue();
        assertThat(CodePointMatcher.ascii().test(0x80)).isFalse();
        assertThat(CodePointMatcher.ascii().test(-1)).isFalse();
        assertThat(CodePointMatcher.whitespace().matchesAllOf(" \t\r\n ")).isTrue();
        assertThat(CodePointMatcher.whitespace().test(' ')).isFalse();
    }

    @Test
    void wrapsAPredicate() {
        assertThat(CodePointMatcher.of(Character::isLetter).retainFrom("a1é2")).isEqualTo("aé");
        assertThat(CodePointMatcher.of(Ascii::isDigit).countIn("a1b2")).isEqualTo(2);
        assertThat(CodePointMatcher.of(VOWELS)).isSameAs(VOWELS);
    }

    @Test
    void combinesMatchers() {
        assertThat(VOWELS.or(DIGITS).retainFrom("a1b2e")).isEqualTo("a12e");
        assertThat(CodePointMatcher.ascii().and(Character::isLetter).retainFrom("aé1b"))
                .isEqualTo("ab");
        assertThat(VOWELS.negate().retainFrom("education")).isEqualTo("dctn");
        assertThat(VOWELS.negate().negate().retainFrom("education")).isEqualTo("euaio");
        assertThat(VOWELS.negate().test(-1)).isFalse();
    }

    @Test
    void isAnIntPredicate() {
        IntPredicate predicate = VOWELS;

        assertThat("education".codePoints().filter(predicate).count()).isEqualTo(5);
    }

    @Test
    void tellsWhetherATextHasMatches() {
        assertThat(VOWELS.matchesAnyOf("xyza")).isTrue();
        assertThat(VOWELS.matchesAnyOf("xyz")).isFalse();
        assertThat(VOWELS.matchesAnyOf("")).isFalse();
        assertThat(VOWELS.matchesAllOf("aei")).isTrue();
        assertThat(VOWELS.matchesAllOf("aeb")).isFalse();
        assertThat(VOWELS.matchesAllOf("")).isTrue();
        assertThat(VOWELS.matchesNoneOf("xyz")).isTrue();
        assertThat(VOWELS.matchesNoneOf("xya")).isFalse();
        assertThat(VOWELS.matchesNoneOf("")).isTrue();
    }

    @Test
    void findsAndCountsMatches() {
        assertThat(VOWELS.indexIn("xyaze")).isEqualTo(2);
        assertThat(VOWELS.indexIn("xyaze", 2)).isEqualTo(2);
        assertThat(VOWELS.indexIn("xyaze", 3)).isEqualTo(4);
        assertThat(VOWELS.indexIn("xyaze", 5)).isEqualTo(-1);
        assertThat(VOWELS.indexIn("xyz")).isEqualTo(-1);
        assertThat(VOWELS.lastIndexIn("xyaze!")).isEqualTo(4);
        assertThat(VOWELS.lastIndexIn("xyz")).isEqualTo(-1);
        assertThat(VOWELS.countIn("education")).isEqualTo(5);
        assertThat(VOWELS.countIn("")).isZero();
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> VOWELS.indexIn("a", 2));
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> VOWELS.indexIn("a", -1));
    }

    @Test
    void readsASurrogatePairAsOneCodePoint() {
        var smile = CodePointMatcher.is(GRINNING);
        var text = "a" + SMILE + SMILE + "b";

        assertThat(smile.indexIn(text)).isEqualTo(1);
        assertThat(smile.lastIndexIn(text)).isEqualTo(3);
        assertThat(smile.countIn(text)).isEqualTo(2);
        assertThat(smile.removeFrom(text)).isEqualTo("ab");
        assertThat(smile.retainFrom(text)).isEqualTo(SMILE + SMILE);
        assertThat(smile.replaceFrom(text, '?')).isEqualTo("a??b");
        assertThat(smile.trimFrom(SMILE + "a" + SMILE)).isEqualTo("a");
        assertThat(smile.collapseFrom(text, GRINNING)).isEqualTo("a" + SMILE + "b");
        assertThat(CodePointMatcher.is('a').replaceFrom("a", GRINNING)).isEqualTo(SMILE);
        assertThat(SURROGATES.matchesNoneOf(text)).isTrue();
        assertThat(SURROGATES.countIn(SMILE.substring(0, 1) + "a")).isEqualTo(1);
    }

    @Test
    void removesRetainsAndReplaces() {
        assertThat(VOWELS.removeFrom("education")).isEqualTo("dctn");
        assertThat(DIGITS.retainFrom("+32 (0)2 555-12-12")).isEqualTo("32025551212");
        assertThat(VOWELS.replaceFrom("banana", '*')).isEqualTo("b*n*n*");
        assertThat(VOWELS.replaceFrom("banana", "<a>")).isEqualTo("b<a>n<a>n<a>");
        assertThat(VOWELS.replaceFrom("aa", "")).isEmpty();
        assertThat(VOWELS.removeFrom(CharBuffer.wrap("abc"))).isEqualTo("bc");
    }

    @Test
    void returnsTheTextItselfWhenNothingChanges() {
        var text = "xyz";

        assertThat(VOWELS.removeFrom(text)).isSameAs(text);
        assertThat(VOWELS.replaceFrom(text, '*')).isSameAs(text);
        assertThat(VOWELS.trimFrom(text)).isSameAs(text);
        assertThat(VOWELS.collapseFrom(text, '*')).isSameAs(text);
        assertThat(VOWELS.trimAndCollapseFrom(text, '*')).isSameAs(text);
    }

    @Test
    void trims() {
        var slash = CodePointMatcher.is('/');

        assertThat(slash.trimFrom("//a/b//")).isEqualTo("a/b");
        assertThat(slash.trimLeadingFrom("//a/b//")).isEqualTo("a/b//");
        assertThat(slash.trimTrailingFrom("//a/b//")).isEqualTo("//a/b");
        assertThat(slash.trimFrom("///")).isEmpty();
        assertThat(slash.trimLeadingFrom("///")).isEmpty();
        assertThat(slash.trimTrailingFrom("///")).isEmpty();
        assertThat(slash.trimFrom("")).isEmpty();
        assertThat(CodePointMatcher.whitespace().trimFrom(" \ta b\n")).isEqualTo("a b");
    }

    @Test
    void collapsesRuns() {
        var slash = CodePointMatcher.is('/');

        assertThat(slash.collapseFrom("a//b///c/", '/')).isEqualTo("a/b/c/");
        assertThat(slash.collapseFrom("//", '-')).isEqualTo("-");
        assertThat(slash.collapseFrom("a/b", '-')).isEqualTo("a-b");
        assertThat(slash.collapseFrom("", '-')).isEmpty();
        assertThat(CodePointMatcher.whitespace().trimAndCollapseFrom("  a \t b\n", ' '))
                .isEqualTo("a b");
        assertThat(CodePointMatcher.whitespace().trimAndCollapseFrom(" \n", ' '))
                .isEmpty();
        assertThat(CodePointMatcher.whitespace().trimAndCollapseFrom("a\tb", ' '))
                .isEqualTo("a b");
    }

    @Test
    void describesItself() {
        assertThat(CodePointMatcher.any()).hasToString("any()");
        assertThat(CodePointMatcher.is('a')).hasToString("is('a')");
        assertThat(CodePointMatcher.is('\n')).hasToString("is(U+000A)");
        assertThat(CodePointMatcher.is(GRINNING)).hasToString("is('" + SMILE + "')");
        assertThat(CodePointMatcher.inRange('0', '9')).hasToString("inRange('0', '9')");
        assertThat(VOWELS.negate()).hasToString("anyOf(\"aeiou\").negate()");
        assertThat(CodePointMatcher.noneOf("ab")).hasToString("anyOf(\"ab\").negate()");
        assertThat(VOWELS.or(DIGITS).and(CodePointMatcher.ascii()))
                .hasToString("anyOf(\"aeiou\").or(inRange('0', '9')).and(ascii())");
    }

    @Test
    void rejectsWhatIsNoCodePoint() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> CodePointMatcher.is(-1))
                .withMessage("Not a code point: -1");
        assertThatIllegalArgumentException().isThrownBy(() -> CodePointMatcher.isNot(Character.MAX_CODE_POINT + 1));
        assertThatIllegalArgumentException().isThrownBy(() -> CodePointMatcher.inRange(-1, 'a'));
        assertThatIllegalArgumentException().isThrownBy(() -> CodePointMatcher.inRange('a', 0x110000));
        assertThatIllegalArgumentException().isThrownBy(() -> VOWELS.replaceFrom("a", -1));
        assertThatIllegalArgumentException().isThrownBy(() -> VOWELS.collapseFrom("a", -1));
        assertThatIllegalArgumentException().isThrownBy(() -> VOWELS.trimAndCollapseFrom("a", -1));
    }

    @Test
    void rejectsAnEmptyRange() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> CodePointMatcher.inRange('b', 'a'))
                .withMessage("The range is empty: 'b' to 'a'");
    }

    // Passing null is the point.
    @Test
    @SuppressWarnings("NullAway")
    void rejectsNulls() {
        assertThatNullPointerException()
                .isThrownBy(() -> CodePointMatcher.anyOf(null))
                .withMessage("codePoints");
        assertThatNullPointerException()
                .isThrownBy(() -> CodePointMatcher.of(null))
                .withMessage("predicate");
        assertThatNullPointerException().isThrownBy(() -> VOWELS.and(null)).withMessage("other");
        assertThatNullPointerException().isThrownBy(() -> VOWELS.or(null)).withMessage("other");
        assertThatNullPointerException().isThrownBy(() -> VOWELS.indexIn(null)).withMessage("text");
        assertThatNullPointerException().isThrownBy(() -> VOWELS.countIn(null)).withMessage("text");
        assertThatNullPointerException()
                .isThrownBy(() -> VOWELS.removeFrom(null))
                .withMessage("text");
        assertThatNullPointerException()
                .isThrownBy(() -> VOWELS.replaceFrom("a", null))
                .withMessage("replacement");
        assertThatNullPointerException().isThrownBy(() -> VOWELS.trimFrom(null)).withMessage("text");
        assertThatNullPointerException()
                .isThrownBy(() -> VOWELS.collapseFrom(null, 'a'))
                .withMessage("text");
    }
}
