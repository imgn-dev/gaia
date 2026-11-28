package be.imgn.gaia.core.base;

import static be.imgn.gaia.core.base.Preconditions.checkArgument;
import static java.util.Objects.requireNonNull;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.IntPredicate;

/**
 * A set of code points, and what to do with them in a text: find them, count them, remove them, keep only them, replace
 * them, trim them from the ends, or collapse runs of them.
 *
 * <pre>{@code
 * CodePointMatcher.anyOf("aeiou").countIn("education")                      // 5
 * CodePointMatcher.inRange('0', '9').retainFrom("+32 (0)2 555-12-12")       // 32025551212
 * CodePointMatcher.whitespace().trimAndCollapseFrom("  a \t b\n", ' ')      // a b
 * CodePointMatcher.of(Character::isLetter).negate().removeFrom("naïve!")    // naïve
 * CodePointMatcher.is('/').trimTrailingFrom("/api//")                       // /api
 * }</pre>
 *
 * <p>A matcher is an {@link IntPredicate} on code points, so it goes wherever one is accepted, and {@link #of} turns
 * any such predicate, such as {@code Character::isLetter} or {@code Ascii::isDigit}, into a matcher.
 *
 * <p>Text is read as code points, as {@link CharSequence#codePoints()} reads it: a surrogate pair is one code point,
 * and a surrogate without its pair is a code point of its own. So a matcher never splits a pair, and a {@code char}
 * widens to the code point of the same value. Indexes are in {@code char}s, as everywhere in {@link String}.
 *
 * <p>The methods that return text return a {@link String}: the text's {@link CharSequence#toString()} itself if they
 * change nothing.
 *
 * <p>A matcher is immutable, and thread-safe if the predicate it was made of, if any, is.
 *
 * @since 0.2.0
 */
public final class CodePointMatcher implements IntPredicate {

    private static final int ASCII_LIMIT = 0x80;

    private static final CodePointMatcher ANY = new CodePointMatcher(Character::isValidCodePoint, "any()");
    private static final CodePointMatcher NONE = new CodePointMatcher(c -> false, "none()");
    private static final CodePointMatcher ASCII = new CodePointMatcher(c -> c >= 0 && c < ASCII_LIMIT, "ascii()");
    private static final CodePointMatcher WHITESPACE = new CodePointMatcher(Character::isWhitespace, "whitespace()");

    private final IntPredicate predicate;
    private final String description;

    private CodePointMatcher(IntPredicate predicate, String description) {
        this.predicate = predicate;
        this.description = description;
    }

    /**
     * Returns a matcher of every code point.
     *
     * @return a matcher of every code point
     */
    public static CodePointMatcher any() {
        return ANY;
    }

    /**
     * Returns a matcher of no code point.
     *
     * @return a matcher of no code point
     */
    public static CodePointMatcher none() {
        return NONE;
    }

    /**
     * Returns a matcher of one code point.
     *
     * @param codePoint the code point to match
     * @return a matcher of {@code codePoint} only
     * @throws IllegalArgumentException if {@code codePoint} is not a code point
     */
    public static CodePointMatcher is(int codePoint) {
        checkCodePoint(codePoint);
        return new CodePointMatcher(c -> c == codePoint, "is(" + quote(codePoint) + ")");
    }

    /**
     * Returns a matcher of every code point but one.
     *
     * @param codePoint the code point not to match
     * @return a matcher of every code point other than {@code codePoint}
     * @throws IllegalArgumentException if {@code codePoint} is not a code point
     */
    public static CodePointMatcher isNot(int codePoint) {
        return is(codePoint).negate();
    }

    /**
     * Returns a matcher of the code points of a text.
     *
     * @param codePoints the code points to match, in any order
     * @return a matcher of the code points that {@code codePoints} contains
     */
    public static CodePointMatcher anyOf(CharSequence codePoints) {
        requireNonNull(codePoints, "codePoints");
        var sorted = codePoints.codePoints().sorted().distinct().toArray();
        var description = "anyOf(\"" + codePoints + "\")";
        return switch (sorted.length) {
            case 0 -> new CodePointMatcher(c -> false, description);
            case 1 -> new CodePointMatcher(c -> c == sorted[0], description);
            default ->
                sorted[sorted.length - 1] < ASCII_LIMIT
                        ? asciiSet(sorted, description)
                        : new CodePointMatcher(c -> Arrays.binarySearch(sorted, c) >= 0, description);
        };
    }

    private static CodePointMatcher asciiSet(int[] codePoints, String description) {
        var low = 0L;
        var high = 0L;
        for (var c : codePoints) {
            if (c < Long.SIZE) {
                low |= 1L << c;
            } else {
                high |= 1L << (c - Long.SIZE);
            }
        }
        var lowBits = low;
        var highBits = high;
        // A shift count uses the six low bits only, so c and c - 64 select the same bit.
        return new CodePointMatcher(
                c -> c >= 0 && c < ASCII_LIMIT && ((c < Long.SIZE ? lowBits : highBits) >>> c & 1) != 0, description);
    }

    /**
     * Returns a matcher of the code points that a text doesn't contain.
     *
     * @param codePoints the code points not to match, in any order
     * @return a matcher of the code points that {@code codePoints} doesn't contain
     */
    public static CodePointMatcher noneOf(CharSequence codePoints) {
        return anyOf(codePoints).negate();
    }

    /**
     * Returns a matcher of a range of code points.
     *
     * @param first the first code point of the range
     * @param last the last code point of the range, itself included
     * @return a matcher of the code points from {@code first} to {@code last}
     * @throws IllegalArgumentException if either is not a code point, or if {@code last} is less than {@code first}
     */
    public static CodePointMatcher inRange(int first, int last) {
        checkCodePoint(first);
        checkCodePoint(last);
        checkArgument(first <= last, "The range is empty: %s to %s", quote(first), quote(last));
        return new CodePointMatcher(c -> c >= first && c <= last, "inRange(" + quote(first) + ", " + quote(last) + ")");
    }

    /**
     * Returns a matcher of the ASCII code points: U+0000 to U+007F.
     *
     * @return a matcher of the ASCII code points
     */
    public static CodePointMatcher ascii() {
        return ASCII;
    }

    /**
     * Returns a matcher of whitespace, as {@link Character#isWhitespace(int)} defines it. It is the whitespace that
     * {@link String#strip()} removes, which doesn't include the no-break spaces.
     *
     * @return a matcher of whitespace
     */
    public static CodePointMatcher whitespace() {
        return WHITESPACE;
    }

    /**
     * Returns a matcher of the code points that pass a test.
     *
     * @param predicate the test, which is given code points
     * @return {@code predicate} itself if it is a matcher, otherwise a matcher of the code points that pass it
     */
    public static CodePointMatcher of(IntPredicate predicate) {
        requireNonNull(predicate, "predicate");
        return predicate instanceof CodePointMatcher matcher
                ? matcher
                : new CodePointMatcher(predicate, "of(" + predicate + ")");
    }

    private static void checkCodePoint(int codePoint) {
        checkArgument(Character.isValidCodePoint(codePoint), "Not a code point: %s", codePoint);
    }

    private static String quote(int codePoint) {
        return Character.isISOControl(codePoint) || Character.getType(codePoint) == Character.SURROGATE
                ? String.format("U+%04X", codePoint)
                : "'" + Character.toString(codePoint) + "'";
    }

    /**
     * Returns whether this matcher matches a code point.
     *
     * @param codePoint the code point; a {@code char} widens to it
     * @return whether it matches
     */
    @Override
    public boolean test(int codePoint) {
        return predicate.test(codePoint);
    }

    /**
     * Returns a matcher of the code points that both this matcher and a test match.
     *
     * @param other the other test
     * @return the intersection of this matcher and {@code other}
     */
    @Override
    public CodePointMatcher and(IntPredicate other) {
        requireNonNull(other, "other");
        return new CodePointMatcher(c -> predicate.test(c) && other.test(c), this + ".and(" + other + ")");
    }

    /**
     * Returns a matcher of the code points that this matcher or a test matches.
     *
     * @param other the other test
     * @return the union of this matcher and {@code other}
     */
    @Override
    public CodePointMatcher or(IntPredicate other) {
        requireNonNull(other, "other");
        return new CodePointMatcher(c -> predicate.test(c) || other.test(c), this + ".or(" + other + ")");
    }

    /**
     * Returns a matcher of the code points that this matcher doesn't match.
     *
     * @return the complement of this matcher
     */
    @Override
    public CodePointMatcher negate() {
        return new CodePointMatcher(c -> Character.isValidCodePoint(c) && !predicate.test(c), this + ".negate()");
    }

    /**
     * Returns whether this matcher matches at least one code point of a text.
     *
     * @param text the text to look in
     * @return whether {@code text} has a code point that matches
     */
    public boolean matchesAnyOf(CharSequence text) {
        return indexIn(text) >= 0;
    }

    /**
     * Returns whether this matcher matches every code point of a text.
     *
     * @param text the text to look in
     * @return whether all the code points of {@code text} match, which is the case if it is empty
     */
    public boolean matchesAllOf(CharSequence text) {
        requireNonNull(text, "text");
        return indexOf(text, 0, false) < 0;
    }

    /**
     * Returns whether this matcher matches no code point of a text.
     *
     * @param text the text to look in
     * @return whether no code point of {@code text} matches, which is the case if it is empty
     */
    public boolean matchesNoneOf(CharSequence text) {
        return indexIn(text) < 0;
    }

    /**
     * Returns the index of the first code point of a text that this matcher matches.
     *
     * @param text the text to look in
     * @return the index, or -1 if no code point matches
     */
    public int indexIn(CharSequence text) {
        requireNonNull(text, "text");
        return indexOf(text, 0, true);
    }

    /**
     * Returns the index of the first code point of a text, at an index or after it, that this matcher matches.
     *
     * @param text the text to look in
     * @param from the index to start looking at
     * @return the index, or -1 if no code point matches
     * @throws IndexOutOfBoundsException if {@code from} is negative or greater than the length of {@code text}
     */
    public int indexIn(CharSequence text, int from) {
        requireNonNull(text, "text");
        Objects.checkIndex(from, text.length() + 1);
        return indexOf(text, from, true);
    }

    /**
     * Returns the index of the last code point of a text that this matcher matches.
     *
     * @param text the text to look in
     * @return the index, or -1 if no code point matches
     */
    public int lastIndexIn(CharSequence text) {
        requireNonNull(text, "text");
        return lastIndexOf(text, text.length(), true);
    }

    /**
     * Returns how many code points of a text this matcher matches.
     *
     * @param text the text to look in
     * @return the number of code points that match
     */
    public int countIn(CharSequence text) {
        requireNonNull(text, "text");
        var count = 0;
        for (var i = 0; i < text.length(); ) {
            var c = Character.codePointAt(text, i);
            if (predicate.test(c)) {
                count++;
            }
            i += Character.charCount(c);
        }
        return count;
    }

    /**
     * Removes the code points that this matcher matches from a text.
     *
     * @param text the text to remove from
     * @return {@code text} without the code points that match
     */
    public String removeFrom(CharSequence text) {
        return replaceFrom(text, "");
    }

    /**
     * Removes the code points that this matcher doesn't match from a text.
     *
     * @param text the text to remove from
     * @return the code points of {@code text} that match, in order
     */
    public String retainFrom(CharSequence text) {
        return negate().removeFrom(text);
    }

    /**
     * Replaces each code point that this matcher matches in a text.
     *
     * @param text the text to replace in
     * @param replacement the code point to put in place of each one that matches
     * @return {@code text} with the replacements
     * @throws IllegalArgumentException if {@code replacement} is not a code point
     */
    public String replaceFrom(CharSequence text, int replacement) {
        checkCodePoint(replacement);
        return replaceFrom(text, Character.toString(replacement));
    }

    /**
     * Replaces each code point that this matcher matches in a text.
     *
     * @param text the text to replace in
     * @param replacement the text to put in place of each code point that matches
     * @return {@code text} with the replacements
     */
    public String replaceFrom(CharSequence text, CharSequence replacement) {
        requireNonNull(text, "text");
        requireNonNull(replacement, "replacement");
        var i = indexOf(text, 0, true);
        if (i < 0) {
            return text.toString();
        }
        var result = new StringBuilder(text.length()).append(text, 0, i);
        while (i < text.length()) {
            var c = Character.codePointAt(text, i);
            if (predicate.test(c)) {
                result.append(replacement);
            } else {
                result.appendCodePoint(c);
            }
            i += Character.charCount(c);
        }
        return result.toString();
    }

    /**
     * Removes the code points that this matcher matches from both ends of a text.
     *
     * @param text the text to trim
     * @return {@code text} from its first code point that doesn't match to its last one
     */
    public String trimFrom(CharSequence text) {
        requireNonNull(text, "text");
        return trim(text, true, true);
    }

    /**
     * Removes the code points that this matcher matches from the start of a text.
     *
     * @param text the text to trim
     * @return {@code text} from its first code point that doesn't match
     */
    public String trimLeadingFrom(CharSequence text) {
        requireNonNull(text, "text");
        return trim(text, true, false);
    }

    /**
     * Removes the code points that this matcher matches from the end of a text.
     *
     * @param text the text to trim
     * @return {@code text} up to its last code point that doesn't match
     */
    public String trimTrailingFrom(CharSequence text) {
        requireNonNull(text, "text");
        return trim(text, false, true);
    }

    private String trim(CharSequence text, boolean leading, boolean trailing) {
        var start = leading ? indexOf(text, 0, false) : 0;
        if (start < 0) {
            return "";
        }
        var end = text.length();
        if (trailing) {
            var last = lastIndexOf(text, end, false);
            end = last < 0 ? 0 : last + Character.charCount(Character.codePointAt(text, last));
        }
        return start == 0 && end == text.length()
                ? text.toString()
                : text.subSequence(start, end).toString();
    }

    /**
     * Replaces each run of code points that this matcher matches in a text by a single code point.
     *
     * <p>For example, {@code CodePointMatcher.is('/').collapseFrom("a//b///c/", '/')} is {@code a/b/c/}.
     *
     * @param text the text to collapse the runs of
     * @param replacement the code point to put in place of each run
     * @return {@code text} with the replacements
     * @throws IllegalArgumentException if {@code replacement} is not a code point
     */
    public String collapseFrom(CharSequence text, int replacement) {
        requireNonNull(text, "text");
        checkCodePoint(replacement);
        return collapse(text, 0, text.length(), replacement);
    }

    /**
     * Removes the code points that this matcher matches from both ends of a text, and replaces each run of them in
     * between by a single code point.
     *
     * <p>For example, {@code CodePointMatcher.whitespace().trimAndCollapseFrom(" a \t b\n", ' ')} is {@code a b}.
     *
     * @param text the text to trim and collapse the runs of
     * @param replacement the code point to put in place of each run
     * @return {@code text} trimmed, with the replacements
     * @throws IllegalArgumentException if {@code replacement} is not a code point
     */
    public String trimAndCollapseFrom(CharSequence text, int replacement) {
        requireNonNull(text, "text");
        checkCodePoint(replacement);
        var start = indexOf(text, 0, false);
        if (start < 0) {
            return "";
        }
        var last = lastIndexOf(text, text.length(), false);
        return collapse(text, start, last + Character.charCount(Character.codePointAt(text, last)), replacement);
    }

    private String collapse(CharSequence text, int start, int end, int replacement) {
        var result = new StringBuilder(end - start);
        var inRun = false;
        for (var i = start; i < end; ) {
            var c = Character.codePointAt(text, i);
            var matches = predicate.test(c);
            if (!matches) {
                result.appendCodePoint(c);
            } else if (!inRun) {
                result.appendCodePoint(replacement);
            }
            inRun = matches;
            i += Character.charCount(c);
        }
        return result.length() == text.length() && result.compareTo(new StringBuilder(text)) == 0
                ? text.toString()
                : result.toString();
    }

    /** Returns the index of the first code point at or after {@code from} that matches, or doesn't, or -1. */
    private int indexOf(CharSequence text, int from, boolean matching) {
        for (var i = from; i < text.length(); ) {
            var c = Character.codePointAt(text, i);
            if (predicate.test(c) == matching) {
                return i;
            }
            i += Character.charCount(c);
        }
        return -1;
    }

    /** Returns the index of the last code point before {@code to} that matches, or doesn't, or -1. */
    private int lastIndexOf(CharSequence text, int to, boolean matching) {
        for (var i = to; i > 0; ) {
            var c = Character.codePointBefore(text, i);
            i -= Character.charCount(c);
            if (predicate.test(c) == matching) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Returns how this matcher was made, such as {@code anyOf("aeiou").negate()}.
     *
     * @return a description of this matcher
     */
    @Override
    public String toString() {
        return description;
    }
}
