package be.imgn.gaia.core.base;

import static be.imgn.gaia.core.base.Substring.after;
import static be.imgn.gaia.core.base.Substring.before;
import static be.imgn.gaia.core.base.Substring.between;
import static be.imgn.gaia.core.base.Substring.first;
import static be.imgn.gaia.core.base.Substring.last;
import static be.imgn.gaia.core.base.Substring.leading;
import static be.imgn.gaia.core.base.Substring.prefix;
import static be.imgn.gaia.core.base.Substring.suffix;
import static be.imgn.gaia.core.base.Substring.trailing;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.nio.CharBuffer;
import java.util.function.IntPredicate;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class SubstringTest {

    @Test
    void selectsTheFirstOrLastOccurrence() {
        assertThat(first('.').removeFrom("www.example.com")).isEqualTo("wwwexample.com");
        assertThat(last('.').removeFrom("www.example.com")).isEqualTo("www.examplecom");
        assertThat(first("::").replaceFrom("a::b::c", "/")).isEqualTo("a/b::c");
        assertThat(last("::").replaceFrom("a::b::c", "/")).isEqualTo("a::b/c");
        assertThat(last("aa").extractFrom("baaa")).hasValue("aa");
        assertThat(last("aa").removeFrom("baaa")).isEqualTo("ba");
    }

    @Test
    void selectsAnAffixOnlyAtItsEnd() {
        assertThat(prefix("www.").removeFrom("www.example.com")).isEqualTo("example.com");
        assertThat(prefix("www.").removeFrom("a.www.example.com")).isEqualTo("a.www.example.com");
        assertThat(suffix(".jar").removeFrom("gaia.jar")).isEqualTo("gaia");
        assertThat(suffix(".jar").removeFrom("gaia.jar.sha1")).isEqualTo("gaia.jar.sha1");
        assertThat(prefix('a').extractFrom("a")).hasValue("a");
        assertThat(suffix('a').replaceFrom("ba", "c")).isEqualTo("bc");
    }

    @Test
    void leavesTheTextUnchangedWithoutAnOccurrence() {
        assertThat(first('@').extractFrom("example.com")).isEmpty();
        assertThat(first('@').removeFrom("example.com")).isEqualTo("example.com");
        assertThat(last("@").replaceFrom("", "x")).isEmpty();
        assertThat(prefix("abc").extractFrom("ab")).isEmpty();
        assertThat(suffix("abc").extractFrom("bc")).isEmpty();
    }

    @Test
    void replacesLiterally() {
        assertThat(first(Pattern.compile("(\\d+)")).replaceFrom("v12", "$1\\")).isEqualTo("v$1\\");
    }

    @Test
    void acceptsAnyCharSequence() {
        assertThat(first('b').removeFrom(CharBuffer.wrap("abc"))).isEqualTo("ac");
        assertThat(prefix('/').addToIfAbsent(CharBuffer.wrap("a"))).isEqualTo("/a");
    }

    @Test
    void selectsTheFirstOccurrenceThatSatisfiesTheConditions() {
        var gmail = first('@').followedBy("gmail.com");

        assertThat(gmail.replaceFrom("x@y.com, ann@gmail.com", " at ")).isEqualTo("x@y.com, ann at gmail.com");
        assertThat(first('@').notFollowedBy("gmail.com").replaceFrom("ann@gmail.com, x@y.com", " at "))
                .isEqualTo("ann@gmail.com, x at y.com");
        assertThat(first('@').precededBy("ann").replaceFrom("bob@x.com, ann@y.com", " at "))
                .isEqualTo("bob@x.com, ann at y.com");
        assertThat(first(':').notPrecededBy("\\").replaceFrom("a\\:b:c", "=")).isEqualTo("a\\:b=c");
        assertThat(first("aa").followedBy("b").replaceFrom("aaab", "-")).isEqualTo("a-b");
        assertThat(gmail.extractFrom("ann@yahoo.com")).isEmpty();
    }

    @Test
    void selectsTheLastOccurrenceThatSatisfiesTheConditions() {
        assertThat(last('.').notFollowedBy("gz").removeFrom("a.tar.gz")).isEqualTo("atar.gz");
        assertThat(last('.').precededBy("a").followedBy("t").removeFrom("a.tar.gz"))
                .isEqualTo("atar.gz");
        assertThat(last('.').followedBy("zip").removeFrom("a.tar.gz")).isEqualTo("a.tar.gz");
    }

    @Test
    void combinesConditions() {
        var pattern = first('-').precededBy("a").notFollowedBy("c");

        assertThat(pattern.replaceFrom("a-c b-d a-d", "+")).isEqualTo("a-c b-d a+d");
    }

    @Test
    void checksConditionsOnAnAffix() {
        assertThat(prefix("http").notFollowedBy("s").replaceFrom("http://a", "https"))
                .isEqualTo("https://a");
        assertThat(prefix("http").notFollowedBy("s").replaceFrom("https://a", "https"))
                .isEqualTo("https://a");
        assertThat(suffix(".gz").precededBy(".tar").removeFrom("a.tar.gz")).isEqualTo("a.tar");
        assertThat(prefix("a").precededBy("x").extractFrom("a")).isEmpty();
        assertThat(suffix("a").followedBy("x").extractFrom("a")).isEmpty();
        assertThat(prefix("a").followedBy("b")).isNotInstanceOf(Substring.Affix.class);
    }

    @Test
    void selectsTheFirstOrLastMatchOfARegex() {
        var digits = Pattern.compile("\\d+");

        assertThat(first(digits).extractFrom("v12.3")).hasValue("12");
        assertThat(last(digits).extractFrom("a12")).hasValue("12");
        assertThat(last(digits).removeFrom("v1.2.10")).isEqualTo("v1.2.");
        assertThat(first(digits).extractFrom("v")).isEmpty();
        assertThat(last(digits).extractFrom("v")).isEmpty();
    }

    @Test
    void ignoresMatchesOfLengthZero() {
        var pattern = Pattern.compile("(?<=a)|c");

        assertThat(first(pattern).extractFrom("abc")).hasValue("c");
        assertThat(last(pattern).extractFrom("abca")).hasValue("c");
    }

    @Test
    void skipsMatchesOfARegexThatFailTheConditions() {
        var digits = Pattern.compile("\\d+");

        assertThat(first(digits).followedBy("x").extractFrom("12 34x 56x")).hasValue("34");
        assertThat(last(digits).followedBy("x").extractFrom("12x 34x 56")).hasValue("34");
        assertThat(first(digits).followedBy("5").extractFrom("1235")).isEmpty();
        assertThat(first(digits).precededBy("v").extractFrom("1v23")).hasValue("23");
        assertThat(first(Pattern.compile("[a-z]+")).followedBy("1").extractFrom("ab1"))
                .hasValue("ab");
        assertThat(first(Pattern.compile("[a-z]+")).precededBy("a").extractFrom("abc"))
                .hasValue("bc");
    }

    @Test
    void addsAnAffixIfAbsent() {
        var https = prefix("https://");

        assertThat(https.addToIfAbsent("example.com")).isEqualTo("https://example.com");
        assertThat(https.addToIfAbsent("https://example.com")).isEqualTo("https://example.com");
        assertThat(suffix('/').addToIfAbsent("/api")).isEqualTo("/api/");
        assertThat(suffix('/').addToIfAbsent("/api/")).isEqualTo("/api/");
        assertThat(suffix('/').addToIfAbsent("")).isEqualTo("/");
    }

    @Test
    void isTheCharSequenceOfItsLiteral() {
        var affix = prefix("https");

        assertThat(affix.length()).isEqualTo(5);
        assertThat(affix.charAt(1)).isEqualTo('t');
        assertThat(affix.subSequence(1, 3)).isEqualTo("tt");
        assertThat(affix).hasToString("https");
        assertThat(String.join("", affix, "://")).isEqualTo("https://");
    }

    @Test
    void comparesAffixesByKindAndLiteral() {
        assertThat(prefix('a')).isEqualTo(prefix("a")).hasSameHashCodeAs(prefix("a"));
        assertThat(suffix('a')).isEqualTo(suffix("a")).hasSameHashCodeAs(suffix("a"));
        assertThat(prefix('a')).isNotEqualTo(suffix('a')).isNotEqualTo(prefix('b'));
        assertThat((CharSequence) prefix("a")).isNotEqualTo("a");
    }

    @Test
    void rejectsEmptyLiterals() {
        assertThatIllegalArgumentException().isThrownBy(() -> first("")).withMessage("The literal must not be empty");
        assertThatIllegalArgumentException().isThrownBy(() -> last(""));
        assertThatIllegalArgumentException().isThrownBy(() -> prefix(""));
        assertThatIllegalArgumentException().isThrownBy(() -> suffix(""));
        assertThatIllegalArgumentException().isThrownBy(() -> first('a').followedBy(""));
        assertThatIllegalArgumentException().isThrownBy(() -> prefix('a').notFollowedBy(""));
        assertThatIllegalArgumentException().isThrownBy(() -> last('a').precededBy(""));
        assertThatIllegalArgumentException().isThrownBy(() -> suffix('a').notPrecededBy(""));
    }

    @Test
    void rejectsARegexThatMatchesTheEmptyString() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> first(Pattern.compile("a*")))
                .withMessage("The regex must not match the empty string: a*");
        assertThatIllegalArgumentException().isThrownBy(() -> last(Pattern.compile("a?")));
    }

    // Passing null is the point.
    @Test
    @SuppressWarnings("NullAway")
    void rejectsNulls() {
        assertThatNullPointerException().isThrownBy(() -> first((String) null)).withMessage("literal");
        assertThatNullPointerException().isThrownBy(() -> last((Pattern) null)).withMessage("regex");
        assertThatNullPointerException().isThrownBy(() -> prefix(null)).withMessage("literal");
        assertThatNullPointerException()
                .isThrownBy(() -> first('a').followedBy((String) null))
                .withMessage("literal");
        assertThatNullPointerException()
                .isThrownBy(() -> first('a').extractFrom(null))
                .withMessage("text");
        assertThatNullPointerException()
                .isThrownBy(() -> prefix('a').removeFrom(null))
                .withMessage("text");
        assertThatNullPointerException()
                .isThrownBy(() -> first('a').replaceFrom("a", null))
                .withMessage("replacement");
        assertThatNullPointerException()
                .isThrownBy(() -> suffix('a').addToIfAbsent(null))
                .withMessage("text");
    }

    @Test
    void addsAnAffixEvenIfPresent() {
        assertThat(prefix("../").addTo("a")).isEqualTo("../a");
        assertThat(prefix("../").addTo("../a")).isEqualTo("../../a");
        assertThat(suffix('!').addTo("a!")).isEqualTo("a!!");
        assertThat(suffix('!').addTo(CharBuffer.wrap(""))).isEqualTo("!");
    }

    @Test
    void selectsTheFirstOrLastCodePointThatPassesATest() {
        assertThat(first(Character::isDigit).extractFrom("ab12")).hasValue("1");
        assertThat(last(Character::isDigit).extractFrom("ab12c")).hasValue("2");
        assertThat(first(CodePointMatcher.anyOf("/\\")).replaceFrom("a\\b/c", ":"))
                .isEqualTo("a:b/c");
        assertThat(first(Character::isDigit).extractFrom("ab")).isEmpty();
        assertThat(last(Character::isDigit).extractFrom("")).isEmpty();
        assertThat(last(Character::isLetter).followedBy("1").extractFrom("a1b2c"))
                .hasValue("a");
        assertThat(last(Character::isLetter).followedBy("3").extractFrom("a1b2c"))
                .isEmpty();
        assertThat(last(Character::isLetter).followedBy("2").extractFrom("a1b2c"))
                .hasValue("b");
    }

    @Test
    void selectsASurrogatePairAsOneCodePoint() {
        IntPredicate emoji = c -> c == 0x1F600;

        assertThat(first(emoji).removeFrom("a😀b")).isEqualTo("ab");
        assertThat(last(emoji).in("😀😀")).hasValueSatisfying(match -> {
            assertThat(match.start()).isEqualTo(2);
            assertThat(match.length()).isEqualTo(2);
        });
        assertThat(leading(emoji).extractFrom("😀😀a")).hasValue("😀😀");
        assertThat(trailing(emoji).extractFrom("a😀😀")).hasValue("😀😀");
        assertThat(first('a').followedBy(emoji).isIn("a😀")).isTrue();
        assertThat(first('a').precededBy(emoji).isIn("😀a")).isTrue();
    }

    @Test
    void selectsTheLeadingOrTrailingRun() {
        assertThat(leading(Character::isWhitespace).removeFrom("  a b ")).isEqualTo("a b ");
        assertThat(trailing(Character::isWhitespace).removeFrom("  a b \n")).isEqualTo("  a b");
        assertThat(leading(Character::isDigit).extractFrom("12ab34")).hasValue("12");
        assertThat(trailing(Character::isDigit).extractFrom("12ab34")).hasValue("34");
        assertThat(leading(Character::isDigit).extractFrom("123")).hasValue("123");
        assertThat(trailing(Character::isDigit).extractFrom("123")).hasValue("123");
        assertThat(leading(Character::isDigit).extractFrom("a1")).isEmpty();
        assertThat(trailing(Character::isDigit).extractFrom("1a")).isEmpty();
        assertThat(leading(Character::isDigit).extractFrom("")).isEmpty();
    }

    @Test
    void selectsTheTextBeforeOrAfterAnOccurrence() {
        assertThat(before(first('=')).extractFrom("key=value=x")).hasValue("key");
        assertThat(after(first('=')).extractFrom("key=value=x")).hasValue("value=x");
        assertThat(after(last('.')).extractFrom("archive.tar.gz")).hasValue("gz");
        assertThat(before(last('.')).extractFrom("archive.tar.gz")).hasValue("archive.tar");
        assertThat(after(prefix("v")).extractFrom("v1.2")).hasValue("1.2");
        assertThat(before(suffix(".jar")).extractFrom("gaia.jar")).hasValue("gaia");
        assertThat(after(first(':')).removeFrom("a:b")).isEqualTo("a:");
        assertThat(before(first(':')).replaceFrom("a:b", "c")).isEqualTo("c:b");
    }

    @Test
    void selectsAnEmptyOccurrenceNextToADelimiter() {
        assertThat(before(first('=')).extractFrom("=a")).hasValue("");
        assertThat(after(first('=')).extractFrom("a=")).hasValue("");
        assertThat(between(first('('), first(')')).extractFrom("f()")).hasValue("");
        assertThat(between(first('('), first(')')).replaceFrom("f()", "x")).isEqualTo("f(x)");
    }

    @Test
    void selectsNothingWithoutTheDelimiter() {
        assertThat(before(first('=')).extractFrom("a")).isEmpty();
        assertThat(after(first('=')).removeFrom("a")).isEqualTo("a");
        assertThat(between(first('('), first(')')).extractFrom("f(x")).isEmpty();
        assertThat(between(first('('), first(')')).extractFrom("f)x(")).isEmpty();
    }

    @Test
    void selectsTheTextBetweenTwoOccurrences() {
        assertThat(between(first('('), first(')')).extractFrom(") f(x) (y)")).hasValue("x");
        assertThat(between(first('('), last(')')).extractFrom("f(g(x))")).hasValue("g(x)");
        assertThat(between(last('('), first(')')).extractFrom("f(g(x))")).hasValue("x");
        assertThat(between(first("<b>"), first("</b>")).replaceFrom("a <b>c</b>", "d"))
                .isEqualTo("a <b>d</b>");
        assertThat(between(first('"').notPrecededBy("\\"), first('"').notPrecededBy("\\"))
                        .extractFrom("\\\"a \"b\\\"c\" d"))
                .hasValue("b\\\"c");
        assertThat(between(prefix('['), suffix(']')).extractFrom("[a]]")).hasValue("a]");
    }

    @Test
    void checksConditionsOnTheTextBetweenDelimiters() {
        assertThat(after(first('=')).precededBy("a=").extractFrom("a=b")).hasValue("b");
        assertThat(after(first('=')).precededBy("x=").extractFrom("a=b")).isEmpty();
        assertThat(before(first('=')).followedBy(c -> c == '=').extractFrom("a=b"))
                .hasValue("a");
    }

    @Test
    void checksTheCodePointNextToAnOccurrence() {
        var word = first("cat").notPrecededBy(Character::isLetter).notFollowedBy(Character::isLetter);

        assertThat(word.replaceFrom("concat cats cat", "dog")).isEqualTo("concat cats dog");
        assertThat(word.isIn("cat")).isTrue();
        assertThat(word.isIn("scatter")).isFalse();
        assertThat(first('-').followedBy(Character::isDigit).replaceFrom("a-b -1", "+"))
                .isEqualTo("a-b +1");
        assertThat(first('-').followedBy(Character::isDigit).isIn("a-")).isFalse();
        assertThat(first('-').precededBy(Character::isDigit).isIn("-1")).isFalse();
        assertThat(last('-').precededBy(Character::isDigit).replaceFrom("1-2 a-b", "+"))
                .isEqualTo("1+2 a-b");
        assertThat(prefix("a").notPrecededBy(c -> true).isIn("ab")).isTrue();
        assertThat(suffix("b").notFollowedBy(c -> true).isIn("ab")).isTrue();
    }

    @Test
    void givesThePositionOfAnOccurrence() {
        var match = first("b").in(CharBuffer.wrap("abc")).orElseThrow();

        assertThat(match.start()).isEqualTo(1);
        assertThat(match.end()).isEqualTo(2);
        assertThat(match.length()).isEqualTo(1);
        assertThat(match.before()).isEqualTo("a");
        assertThat(match.after()).isEqualTo("c");
        assertThat(match).hasToString("b");
        assertThat(first("d").in("abc")).isEmpty();
        assertThat(prefix("a").in("abc")).map(Substring.Match::after).hasValue("bc");
        assertThat(first("d").isIn("abc")).isFalse();
        assertThat(suffix("c").isIn("abc")).isTrue();
    }

    @Test
    void selectsEveryOccurrenceInTurn() {
        var commas = first(',').repeatedly();

        assertThat(commas.replaceAllFrom("a,b,c", ", ")).isEqualTo("a, b, c");
        assertThat(commas.removeAllFrom(",a,,b,")).isEqualTo("ab");
        assertThat(commas.countIn("a,b,c")).isEqualTo(2);
        assertThat(commas.countIn("abc")).isZero();
        assertThat(commas.removeAllFrom("abc")).isEqualTo("abc");
        assertThat(commas.removeAllFrom("")).isEmpty();
        assertThat(commas.in("a,b,c").map(Substring.Match::start)).containsExactly(1, 3);
        assertThat(first("aa").repeatedly().countIn("aaaaa")).isEqualTo(2);
        assertThat(first(Pattern.compile("\\d+")).repeatedly().extractAllFrom("a1b22c333"))
                .containsExactly("1", "22", "333");
        assertThat(first(Character::isUpperCase).repeatedly().replaceAllFrom("aBcD", m -> "_" + m))
                .isEqualTo("a_Bc_D");
        assertThat(first('$').repeatedly().replaceAllFrom("a$b", "$1\\")).isEqualTo("a$1\\b");
    }

    @Test
    void repeatsWithConditionsOnTheWholeText() {
        assertThat(first('b').precededBy("a").repeatedly().countIn("abab")).isEqualTo(2);
        assertThat(first('.').notFollowedBy(".").notPrecededBy(".").repeatedly().replaceAllFrom("a.b..c.d", "/"))
                .isEqualTo("a/b..c/d");
        assertThat(first(Pattern.compile("(?<=a)b")).repeatedly().countIn("abab"))
                .isEqualTo(2);
    }

    @Test
    void repeatsAnAnchoredPatternFromThePreviousOccurrence() {
        assertThat(prefix("../").repeatedly().removeAllFrom("../../a/../b")).isEqualTo("a/../b");
        assertThat(prefix("../").repeatedly().countIn("../../a/../b")).isEqualTo(2);
        assertThat(suffix("/").repeatedly().removeAllFrom("a//")).isEqualTo("a/");
        assertThat(last(',').repeatedly().removeAllFrom("a,b,c")).isEqualTo("a,bc");
        assertThat(leading(Character::isDigit).repeatedly().extractAllFrom("123a"))
                .containsExactly("123");
    }

    @Test
    void repeatsPastEmptyOccurrences() {
        assertThat(between(first('['), first(']')).repeatedly().extractAllFrom("[a][][b]"))
                .containsExactly("a", "", "b");
        assertThat(before(first(',')).repeatedly().extractAllFrom(",,")).containsExactly("", "");
        assertThat(after(first(',')).repeatedly().extractAllFrom("a,")).containsExactly("");
    }

    @Test
    void findsRepeatedOccurrencesLazily() {
        assertThat(first('a').repeatedly().in("a".repeat(1000)).limit(2).count())
                .isEqualTo(2);
    }

    // Passing null is the point.
    @Test
    @SuppressWarnings("NullAway")
    void rejectsNullTestsAndPatterns() {
        assertThatNullPointerException()
                .isThrownBy(() -> first((IntPredicate) null))
                .withMessage("test");
        assertThatNullPointerException().isThrownBy(() -> leading(null)).withMessage("test");
        assertThatNullPointerException().isThrownBy(() -> before(null)).withMessage("delimiter");
        assertThatNullPointerException()
                .isThrownBy(() -> between(first('a'), null))
                .withMessage("close");
        assertThatNullPointerException()
                .isThrownBy(() -> first('a').precededBy((IntPredicate) null))
                .withMessage("test");
        assertThatNullPointerException()
                .isThrownBy(() -> first('a').repeatedly().in(null))
                .withMessage("text");
        assertThatNullPointerException()
                .isThrownBy(() -> first('a').repeatedly().replaceAllFrom("a", (String) null))
                .withMessage("replacement");
        assertThatNullPointerException()
                .isThrownBy(() -> prefix('a').addTo(null))
                .withMessage("text");
    }
}
