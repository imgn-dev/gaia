package be.imgn.gaia.core.base;

import static be.imgn.gaia.core.base.Preconditions.checkArgument;
import static java.util.Objects.requireNonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.regex.Matcher;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Finds a substring in a text, to extract it, remove it or replace it, and adds a prefix or a suffix to a text.
 *
 * <pre>{@code
 * Substring.prefix("www.").removeFrom("www.example.com")                   // example.com
 * Substring.suffix('/').addToIfAbsent("/api")                              // /api/
 * Substring.last('.').removeFrom("archive.tar.gz")                         // archive.targz
 * Substring.after(Substring.last('.')).extractFrom("archive.tar.gz")       // Optional[gz]
 * Substring.between(Substring.first('('), Substring.first(')')).extractFrom("f(x)")  // Optional[x]
 * Substring.first('@').followedBy("gmail.com").replaceFrom(s, " at ")      // the first @ before gmail.com
 * Substring.first(Pattern.compile("\\d+")).extractFrom("v12.3")            // Optional[12]
 * Substring.leading(Character::isWhitespace).removeFrom("  a b")           // a b
 * Substring.first(',').repeatedly().replaceAllFrom("a,b,c", ", ")          // a, b, c
 * }</pre>
 *
 * <p>A {@link Pattern} selects at most one occurrence in a text: the first one, the last one, the one at the start or
 * the end, or the text before, after or between other occurrences. Conditions narrow it down to occurrences that are,
 * or are not, preceded or followed by a literal string or a kind of code point, and {@link Pattern#repeatedly()}
 * selects every occurrence in turn. A literal string or character is never a regular expression, and an empty one is
 * rejected.
 *
 * <p>Tests on characters are {@link IntPredicate}s that are given code points, such as a {@link CodePointMatcher},
 * {@code Character::isLetter} or {@code Ascii::isDigit}: a surrogate pair is one code point.
 *
 * @since 0.2.0
 */
public final class Substring {

    private Substring() {}

    /**
     * Returns a pattern that selects the first occurrence of a literal string.
     *
     * @param literal the string to find
     * @return a pattern on the first occurrence of {@code literal}
     * @throws IllegalArgumentException if {@code literal} is empty
     */
    public static Pattern first(String literal) {
        return new LiteralSearch(Anchor.FIRST, checkLiteral(literal), List.of());
    }

    /**
     * Returns a pattern that selects the first occurrence of a character.
     *
     * @param literal the character to find
     * @return a pattern on the first occurrence of {@code literal}
     */
    public static Pattern first(char literal) {
        return first(String.valueOf(literal));
    }

    /**
     * Returns a pattern that selects the first match of a regular expression, as {@link Matcher#find()} finds it.
     * Matches of length zero are ignored.
     *
     * @param regex the regular expression
     * @return a pattern on the first match of {@code regex}
     * @throws IllegalArgumentException if {@code regex} matches the empty string
     */
    public static Pattern first(java.util.regex.Pattern regex) {
        return new RegexSearch(false, checkRegex(regex), List.of());
    }

    /**
     * Returns a pattern that selects the first code point that passes a test.
     *
     * @param test the test of the code point to find
     * @return a pattern on the first code point that passes {@code test}
     */
    public static Pattern first(IntPredicate test) {
        return new CodePointSearch(false, requireNonNull(test, "test"), List.of());
    }

    /**
     * Returns a pattern that selects the last occurrence of a literal string.
     *
     * @param literal the string to find
     * @return a pattern on the last occurrence of {@code literal}
     * @throws IllegalArgumentException if {@code literal} is empty
     */
    public static Pattern last(String literal) {
        return new LiteralSearch(Anchor.LAST, checkLiteral(literal), List.of());
    }

    /**
     * Returns a pattern that selects the last occurrence of a character.
     *
     * @param literal the character to find
     * @return a pattern on the last occurrence of {@code literal}
     */
    public static Pattern last(char literal) {
        return last(String.valueOf(literal));
    }

    /**
     * Returns a pattern that selects the last match of a regular expression: the last of the matches that
     * {@link Matcher#find()} finds in turn, from left to right. Matches of length zero are ignored.
     *
     * <p>For example, the last match of {@code \d+} in {@code "a12"} is {@code 12}, not {@code 2}.
     *
     * @param regex the regular expression
     * @return a pattern on the last match of {@code regex}
     * @throws IllegalArgumentException if {@code regex} matches the empty string
     */
    public static Pattern last(java.util.regex.Pattern regex) {
        return new RegexSearch(true, checkRegex(regex), List.of());
    }

    /**
     * Returns a pattern that selects the last code point that passes a test.
     *
     * @param test the test of the code point to find
     * @return a pattern on the last code point that passes {@code test}
     */
    public static Pattern last(IntPredicate test) {
        return new CodePointSearch(true, requireNonNull(test, "test"), List.of());
    }

    /**
     * Returns a pattern that selects the code points at the start of a text that pass a test, up to the first one that
     * doesn't. A text that doesn't start with such a code point has no occurrence.
     *
     * @param test the test of the code points to find
     * @return a pattern on the leading code points that pass {@code test}
     */
    public static Pattern leading(IntPredicate test) {
        return new RunSearch(false, requireNonNull(test, "test"), List.of());
    }

    /**
     * Returns a pattern that selects the code points at the end of a text that pass a test, back to the last one that
     * doesn't. A text that doesn't end with such a code point has no occurrence.
     *
     * @param test the test of the code points to find
     * @return a pattern on the trailing code points that pass {@code test}
     */
    public static Pattern trailing(IntPredicate test) {
        return new RunSearch(true, requireNonNull(test, "test"), List.of());
    }

    /**
     * Returns a pattern that selects the text before the occurrence of another pattern. There is no occurrence if
     * {@code delimiter} has none; there is an empty one if nothing is before it.
     *
     * <p>For example, {@code before(first('='))} selects {@code key} in {@code "key=value"}.
     *
     * @param delimiter the pattern of the occurrence that ends the text to select
     * @return a pattern on the text before {@code delimiter}
     */
    public static Pattern before(Pattern delimiter) {
        return new RelativeSearch(null, searchOf(requireNonNull(delimiter, "delimiter")), List.of());
    }

    /**
     * Returns a pattern that selects the text after the occurrence of another pattern. There is no occurrence if
     * {@code delimiter} has none; there is an empty one if nothing is after it.
     *
     * <p>For example, {@code after(last('.'))} selects {@code gz} in {@code "archive.tar.gz"}.
     *
     * @param delimiter the pattern of the occurrence that starts the text to select
     * @return a pattern on the text after {@code delimiter}
     */
    public static Pattern after(Pattern delimiter) {
        return new RelativeSearch(searchOf(requireNonNull(delimiter, "delimiter")), null, List.of());
    }

    /**
     * Returns a pattern that selects the text between the occurrences of two other patterns. {@code close} is searched
     * after the occurrence of {@code open} only. There is no occurrence if either has none; there is an empty one if
     * nothing is between them.
     *
     * <p>For example, {@code between(first('('), first(')'))} selects {@code x} in {@code ") f(x)"}, and
     * {@code between(first('('), last(')'))} selects {@code g(x)} in {@code "f(g(x))"}.
     *
     * @param open the pattern of the occurrence that starts the text to select
     * @param close the pattern of the occurrence that ends the text to select
     * @return a pattern on the text between {@code open} and {@code close}
     */
    public static Pattern between(Pattern open, Pattern close) {
        return new RelativeSearch(
                searchOf(requireNonNull(open, "open")), searchOf(requireNonNull(close, "close")), List.of());
    }

    private static Search searchOf(Pattern pattern) {
        return switch (pattern) {
            case Affix affix -> affix.search;
            case Search search -> search;
        };
    }

    /**
     * Returns an affix that a text must start with.
     *
     * @param literal the prefix
     * @return the prefix {@code literal}
     * @throws IllegalArgumentException if {@code literal} is empty
     */
    public static Affix prefix(String literal) {
        return new Affix(Anchor.PREFIX, checkLiteral(literal));
    }

    /**
     * Returns an affix of one character that a text must start with.
     *
     * @param literal the prefix
     * @return the prefix {@code literal}
     */
    public static Affix prefix(char literal) {
        return prefix(String.valueOf(literal));
    }

    /**
     * Returns an affix that a text must end with.
     *
     * @param literal the suffix
     * @return the suffix {@code literal}
     * @throws IllegalArgumentException if {@code literal} is empty
     */
    public static Affix suffix(String literal) {
        return new Affix(Anchor.SUFFIX, checkLiteral(literal));
    }

    /**
     * Returns an affix of one character that a text must end with.
     *
     * @param literal the suffix
     * @return the suffix {@code literal}
     */
    public static Affix suffix(char literal) {
        return suffix(String.valueOf(literal));
    }

    private static String checkLiteral(String literal) {
        requireNonNull(literal, "literal");
        checkArgument(!literal.isEmpty(), "The literal must not be empty");
        return literal;
    }

    private static java.util.regex.Pattern checkRegex(java.util.regex.Pattern regex) {
        requireNonNull(regex, "regex");
        checkArgument(!regex.matcher("").matches(), "The regex must not match the empty string: %s", regex);
        return regex;
    }

    /**
     * Selects at most one occurrence in a text, to extract, remove or replace it.
     *
     * <p>Conditions select the first or last occurrence that satisfies all of them, not the first or last occurrence if
     * it does. They are checked against the whole text, right before or right after the occurrence, and are not part of
     * it: {@code first('@').followedBy("gmail.com")} selects only the {@code @}. Each condition returns a new pattern
     * and leaves this one unchanged.
     *
     * <p>A match of a regular expression that fails a condition is skipped, never shortened: the search resumes one
     * character after its start. So {@code first(Pattern.compile("\\d+")).followedBy("5")} finds nothing in
     * {@code "1235"}.
     *
     * <p>A pattern on the text before, after or between other occurrences has that text as its only candidate:
     * conditions on it make it select that text or nothing, while conditions on the patterns it is made of choose the
     * delimiters.
     *
     * <p>A pattern is immutable, and thread-safe if the tests it was given are.
     *
     * @since 0.2.0
     */
    public sealed interface Pattern permits Affix, Search {

        /**
         * Returns a pattern like this one that selects only an occurrence immediately followed by {@code literal}.
         *
         * @param literal the text that must follow
         * @return a pattern with the condition
         * @throws IllegalArgumentException if {@code literal} is empty
         */
        Pattern followedBy(String literal);

        /**
         * Returns a pattern like this one that selects only an occurrence immediately followed by a code point that
         * passes {@code test}. An occurrence that starts the text is not selected.
         *
         * @param test the test of the code point that must follow
         * @return a pattern with the condition
         */
        Pattern followedBy(IntPredicate test);

        /**
         * Returns a pattern like this one that selects only an occurrence not immediately followed by {@code literal}.
         *
         * @param literal the text that must not follow
         * @return a pattern with the condition
         * @throws IllegalArgumentException if {@code literal} is empty
         */
        Pattern notFollowedBy(String literal);

        /**
         * Returns a pattern like this one that selects only an occurrence not immediately followed by a code point that
         * passes {@code test}. An occurrence that ends the text is selected.
         *
         * @param test the test of the code point that must not follow
         * @return a pattern with the condition
         */
        Pattern notFollowedBy(IntPredicate test);

        /**
         * Returns a pattern like this one that selects only an occurrence immediately preceded by {@code literal}.
         *
         * @param literal the text that must precede
         * @return a pattern with the condition
         * @throws IllegalArgumentException if {@code literal} is empty
         */
        Pattern precededBy(String literal);

        /**
         * Returns a pattern like this one that selects only an occurrence immediately preceded by a code point that
         * passes {@code test}. An occurrence that starts the text is not selected.
         *
         * @param test the test of the code point that must precede
         * @return a pattern with the condition
         */
        Pattern precededBy(IntPredicate test);

        /**
         * Returns a pattern like this one that selects only an occurrence not immediately preceded by {@code literal}.
         *
         * @param literal the text that must not precede
         * @return a pattern with the condition
         * @throws IllegalArgumentException if {@code literal} is empty
         */
        Pattern notPrecededBy(String literal);

        /**
         * Returns a pattern like this one that selects only an occurrence not immediately preceded by a code point that
         * passes {@code test}. An occurrence that starts the text is selected.
         *
         * @param test the test of the code point that must not precede
         * @return a pattern with the condition
         */
        Pattern notPrecededBy(IntPredicate test);

        /**
         * Returns the occurrence this pattern selects in {@code text}.
         *
         * @param text the text to search
         * @return the occurrence, or an empty optional if there is none
         */
        Optional<String> extractFrom(CharSequence text);

        /**
         * Removes the occurrence this pattern selects from {@code text}.
         *
         * @param text the text to search
         * @return {@code text} without the occurrence, or unchanged if there is none
         */
        String removeFrom(CharSequence text);

        /**
         * Replaces the occurrence this pattern selects in {@code text}. The replacement is literal: unlike with
         * {@link Matcher#replaceFirst(String)}, {@code $} and {@code \} have no special meaning.
         *
         * @param text the text to search
         * @param replacement the text to put in place of the occurrence
         * @return {@code text} with the occurrence replaced, or unchanged if there is none
         */
        String replaceFrom(CharSequence text, String replacement);

        /**
         * Returns whether this pattern selects an occurrence in {@code text}.
         *
         * @param text the text to search
         * @return whether there is an occurrence
         */
        boolean isIn(CharSequence text);

        /**
         * Returns the occurrence this pattern selects in {@code text}, with its position.
         *
         * @param text the text to search
         * @return the occurrence, or an empty optional if there is none
         */
        Optional<Match> in(CharSequence text);

        /**
         * Returns a pattern that selects every occurrence in turn: this pattern's occurrence in the text, then its
         * occurrence in what follows that one, and so on.
         *
         * @return a pattern on all the occurrences
         */
        Repeating repeatedly();
    }

    /**
     * An occurrence in a text, with its position. {@link #toString()} returns the occurrence itself.
     *
     * @since 0.2.0
     */
    public static final class Match {

        private final String text;
        private final int start;
        private final int end;

        private Match(String text, int start, int end) {
            this.text = text;
            this.start = start;
            this.end = end;
        }

        /**
         * Returns the index in the text of the first character of the occurrence.
         *
         * @return the start, inclusive
         */
        public int start() {
            return start;
        }

        /**
         * Returns the index in the text of the character after the last one of the occurrence.
         *
         * @return the end, exclusive
         */
        public int end() {
            return end;
        }

        /**
         * Returns the number of characters of the occurrence.
         *
         * @return the length
         */
        public int length() {
            return end - start;
        }

        /**
         * Returns the text before the occurrence.
         *
         * @return the text up to {@link #start()}
         */
        public String before() {
            return text.substring(0, start);
        }

        /**
         * Returns the text after the occurrence.
         *
         * @return the text from {@link #end()}
         */
        public String after() {
            return text.substring(end);
        }

        /**
         * Returns the occurrence.
         *
         * @return the text from {@link #start()} to {@link #end()}
         */
        @Override
        public String toString() {
            return text.substring(start, end);
        }
    }

    /**
     * Selects every occurrence of a {@link Pattern} in a text: the pattern's occurrence in the text, then its
     * occurrence in what follows that one, and so on. Occurrences never overlap.
     *
     * <p>Each search is for occurrences that start after the previous one, and conditions still see the whole text. So
     * the first occurrence of a literal repeats into all its occurrences, a prefix into all its consecutive repetitions
     * at the start of the text, and the last occurrence or a suffix into itself alone.
     *
     * @since 0.2.0
     */
    public static final class Repeating {

        private final Search search;

        private Repeating(Search search) {
            this.search = search;
        }

        /**
         * Returns the occurrences in {@code text}, with their positions. Each one is found when the stream reaches it.
         *
         * @param text the text to search
         * @return the occurrences, in order
         */
        public Stream<Match> in(CharSequence text) {
            requireNonNull(text, "text");
            var string = text.toString();
            return Stream.iterate(search.match(string, 0), Objects::nonNull, previous -> next(string, previous));
        }

        // After an empty occurrence, the search resumes one code point further, or it would find it again.
        private @Nullable Match next(String text, Match previous) {
            var from = previous.end();
            if (previous.length() == 0) {
                if (from == text.length()) {
                    return null;
                }
                from += Character.charCount(text.codePointAt(from));
            }
            return search.match(text, from);
        }

        /**
         * Returns the occurrences in {@code text}.
         *
         * @param text the text to search
         * @return the occurrences, in order, as an unmodifiable list
         */
        public List<String> extractAllFrom(CharSequence text) {
            return in(text).map(Match::toString).toList();
        }

        /**
         * Returns how many occurrences {@code text} has.
         *
         * @param text the text to search
         * @return the number of occurrences
         */
        public int countIn(CharSequence text) {
            return Math.toIntExact(in(text).count());
        }

        /**
         * Removes the occurrences from {@code text}.
         *
         * @param text the text to search
         * @return {@code text} without the occurrences
         */
        public String removeAllFrom(CharSequence text) {
            return replaceAllFrom(text, "");
        }

        /**
         * Replaces the occurrences in {@code text}. The replacement is literal: unlike with
         * {@link Matcher#replaceAll(String)}, {@code $} and {@code \} have no special meaning.
         *
         * @param text the text to search
         * @param replacement the text to put in place of each occurrence
         * @return {@code text} with the occurrences replaced
         */
        public String replaceAllFrom(CharSequence text, CharSequence replacement) {
            requireNonNull(replacement, "replacement");
            return replaceAllFrom(text, match -> replacement);
        }

        /**
         * Replaces the occurrences in {@code text} by the result of a function.
         *
         * @param text the text to search
         * @param replacement the function that gives the text to put in place of an occurrence
         * @return {@code text} with the occurrences replaced
         */
        public String replaceAllFrom(CharSequence text, Function<? super Match, ? extends CharSequence> replacement) {
            requireNonNull(text, "text");
            requireNonNull(replacement, "replacement");
            var string = text.toString();
            var result = new StringBuilder(string.length());
            var position = 0;
            for (var match = search.match(string, 0); match != null; match = next(string, match)) {
                result.append(string, position, match.start()).append(replacement.apply(match));
                position = match.end();
            }
            return position == 0 && result.isEmpty()
                    ? string
                    : result.append(string, position, string.length()).toString();
        }
    }

    /**
     * A literal string that a text starts or ends with: a prefix or a suffix. As a {@link CharSequence}, an affix is
     * its literal, and {@link #toString()} returns it.
     *
     * <p>Two affixes are equal when they are both prefixes or both suffixes, with equal literals. An affix is never
     * equal to another kind of {@code CharSequence}, such as a {@code String}.
     *
     * <p>Conditions return a plain {@link Pattern}, not an affix.
     *
     * @since 0.2.0
     */
    public static final class Affix implements Pattern, CharSequence {

        private final LiteralSearch search;

        private Affix(Anchor anchor, String literal) {
            this.search = new LiteralSearch(anchor, literal, List.of());
        }

        @Override
        public Pattern followedBy(String literal) {
            return search.followedBy(literal);
        }

        @Override
        public Pattern followedBy(IntPredicate test) {
            return search.followedBy(test);
        }

        @Override
        public Pattern notFollowedBy(String literal) {
            return search.notFollowedBy(literal);
        }

        @Override
        public Pattern notFollowedBy(IntPredicate test) {
            return search.notFollowedBy(test);
        }

        @Override
        public Pattern precededBy(String literal) {
            return search.precededBy(literal);
        }

        @Override
        public Pattern precededBy(IntPredicate test) {
            return search.precededBy(test);
        }

        @Override
        public Pattern notPrecededBy(String literal) {
            return search.notPrecededBy(literal);
        }

        @Override
        public Pattern notPrecededBy(IntPredicate test) {
            return search.notPrecededBy(test);
        }

        @Override
        public Optional<String> extractFrom(CharSequence text) {
            return search.extractFrom(text);
        }

        @Override
        public boolean isIn(CharSequence text) {
            return search.isIn(text);
        }

        @Override
        public Optional<Match> in(CharSequence text) {
            return search.in(text);
        }

        @Override
        public Repeating repeatedly() {
            return search.repeatedly();
        }

        @Override
        public String removeFrom(CharSequence text) {
            return search.removeFrom(text);
        }

        @Override
        public String replaceFrom(CharSequence text, String replacement) {
            return search.replaceFrom(text, replacement);
        }

        /**
         * Adds this affix to {@code text}, even if it is already there: prepends a prefix, appends a suffix.
         *
         * @param text the text to add this affix to
         * @return {@code text} with this affix
         */
        public String addTo(CharSequence text) {
            requireNonNull(text, "text");
            return search.anchor == Anchor.PREFIX ? search.literal + text : text + search.literal;
        }

        /**
         * Adds this affix to {@code text} unless it is already there: prepends a prefix, appends a suffix.
         *
         * @param text the text to add this affix to
         * @return {@code text} with this affix
         */
        public String addToIfAbsent(CharSequence text) {
            requireNonNull(text, "text");
            var string = text.toString();
            if (search.anchor == Anchor.PREFIX) {
                return string.startsWith(search.literal) ? string : search.literal + string;
            }
            return string.endsWith(search.literal) ? string : string + search.literal;
        }

        @Override
        public int length() {
            return search.literal.length();
        }

        @Override
        public char charAt(int index) {
            return search.literal.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return search.literal.substring(start, end);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            return obj instanceof Affix other
                    && search.anchor == other.search.anchor
                    && search.literal.equals(other.search.literal);
        }

        @Override
        public int hashCode() {
            return 31 * search.literal.hashCode() + (search.anchor == Anchor.PREFIX ? 1 : 0);
        }

        /**
         * Returns the literal of this affix.
         *
         * @return the literal
         */
        @Override
        public String toString() {
            return search.literal;
        }
    }

    private enum Anchor {
        FIRST,
        LAST,
        PREFIX,
        SUFFIX
    }

    /** An occurrence in a text: from {@code start}, inclusive, to {@code end}, exclusive. */
    private record Occurrence(int start, int end) {}

    /** A literal or a code point that must, or must not, be right before or right after an occurrence. */
    private record Condition(
            boolean after,
            boolean negated,
            @Nullable String literal,
            @Nullable IntPredicate test) {

        boolean holds(String text, int start, int end) {
            boolean found;
            if (literal != null) {
                found = text.regionMatches(after ? end : start - literal.length(), literal, 0, literal.length());
            } else if (after) {
                found = end < text.length() && requireNonNull(test).test(text.codePointAt(end));
            } else {
                found = start > 0 && requireNonNull(test).test(text.codePointBefore(start));
            }
            return found != negated;
        }
    }

    /** A pattern that searches the occurrence itself. */
    private abstract static sealed class Search implements Pattern
            permits LiteralSearch, RegexSearch, CodePointSearch, RunSearch, RelativeSearch {

        private final List<Condition> conditions;

        Search(List<Condition> conditions) {
            this.conditions = conditions;
        }

        /**
         * Returns the occurrence this pattern selects among those that start at {@code from} or after it, where
         * {@code from} stands for the start of the text. Conditions see the whole text.
         */
        abstract @Nullable Occurrence find(String text, int from);

        abstract Pattern withConditions(List<Condition> conditions);

        final @Nullable Match match(String text, int from) {
            var occurrence = find(text, from);
            return occurrence == null ? null : new Match(text, occurrence.start(), occurrence.end());
        }

        final boolean accepts(String text, int start, int end) {
            for (var condition : conditions) {
                if (!condition.holds(text, start, end)) {
                    return false;
                }
            }
            return true;
        }

        private Pattern with(Condition condition) {
            var all = new ArrayList<>(conditions);
            all.add(condition);
            return withConditions(List.copyOf(all));
        }

        private Pattern with(boolean after, boolean negated, String literal) {
            return with(new Condition(after, negated, checkLiteral(literal), null));
        }

        private Pattern with(boolean after, boolean negated, IntPredicate test) {
            return with(new Condition(after, negated, null, requireNonNull(test, "test")));
        }

        @Override
        public Pattern followedBy(String literal) {
            return with(true, false, literal);
        }

        @Override
        public Pattern followedBy(IntPredicate test) {
            return with(true, false, test);
        }

        @Override
        public Pattern notFollowedBy(String literal) {
            return with(true, true, literal);
        }

        @Override
        public Pattern notFollowedBy(IntPredicate test) {
            return with(true, true, test);
        }

        @Override
        public Pattern precededBy(String literal) {
            return with(false, false, literal);
        }

        @Override
        public Pattern precededBy(IntPredicate test) {
            return with(false, false, test);
        }

        @Override
        public Pattern notPrecededBy(String literal) {
            return with(false, true, literal);
        }

        @Override
        public Pattern notPrecededBy(IntPredicate test) {
            return with(false, true, test);
        }

        @Override
        public Optional<String> extractFrom(CharSequence text) {
            return in(text).map(Match::toString);
        }

        @Override
        public boolean isIn(CharSequence text) {
            requireNonNull(text, "text");
            return find(text.toString(), 0) != null;
        }

        @Override
        public Optional<Match> in(CharSequence text) {
            requireNonNull(text, "text");
            return Optional.ofNullable(match(text.toString(), 0));
        }

        @Override
        public Repeating repeatedly() {
            return new Repeating(this);
        }

        @Override
        public String removeFrom(CharSequence text) {
            return replaceFrom(text, "");
        }

        @Override
        public String replaceFrom(CharSequence text, String replacement) {
            requireNonNull(text, "text");
            requireNonNull(replacement, "replacement");
            var string = text.toString();
            var occurrence = find(string, 0);
            if (occurrence == null) {
                return string;
            }
            return string.substring(0, occurrence.start()) + replacement + string.substring(occurrence.end());
        }
    }

    /** One code point that passes a test: the first one or the last one. */
    private static final class CodePointSearch extends Search {

        private final boolean last;
        private final IntPredicate test;

        CodePointSearch(boolean last, IntPredicate test, List<Condition> conditions) {
            super(conditions);
            this.last = last;
            this.test = test;
        }

        @Override
        @Nullable
        Occurrence find(String text, int from) {
            if (last) {
                for (var end = text.length(); end > from; ) {
                    var start = end - Character.charCount(text.codePointBefore(end));
                    if (start >= from && test.test(text.codePointAt(start)) && accepts(text, start, end)) {
                        return new Occurrence(start, end);
                    }
                    end = start;
                }
                return null;
            }
            for (var start = from; start < text.length(); ) {
                var codePoint = text.codePointAt(start);
                var end = start + Character.charCount(codePoint);
                if (test.test(codePoint) && accepts(text, start, end)) {
                    return new Occurrence(start, end);
                }
                start = end;
            }
            return null;
        }

        @Override
        Pattern withConditions(List<Condition> conditions) {
            return new CodePointSearch(last, test, conditions);
        }
    }

    /** The code points that pass a test at the start or at the end of a text. */
    private static final class RunSearch extends Search {

        private final boolean trailing;
        private final IntPredicate test;

        RunSearch(boolean trailing, IntPredicate test, List<Condition> conditions) {
            super(conditions);
            this.trailing = trailing;
            this.test = test;
        }

        @Override
        @Nullable
        Occurrence find(String text, int from) {
            var start = from;
            var end = text.length();
            if (trailing) {
                start = end;
                while (start > from) {
                    var codePoint = text.codePointBefore(start);
                    var previous = start - Character.charCount(codePoint);
                    if (previous < from || !test.test(codePoint)) {
                        break;
                    }
                    start = previous;
                }
            } else {
                end = start;
                while (end < text.length() && test.test(text.codePointAt(end))) {
                    end += Character.charCount(text.codePointAt(end));
                }
            }
            return end > start && accepts(text, start, end) ? new Occurrence(start, end) : null;
        }

        @Override
        Pattern withConditions(List<Condition> conditions) {
            return new RunSearch(trailing, test, conditions);
        }
    }

    /** The text after the occurrence of {@code open}, if any, and before the one of {@code close}, if any. */
    private static final class RelativeSearch extends Search {

        private final @Nullable Search open;
        private final @Nullable Search close;

        RelativeSearch(@Nullable Search open, @Nullable Search close, List<Condition> conditions) {
            super(conditions);
            this.open = open;
            this.close = close;
        }

        @Override
        @Nullable
        Occurrence find(String text, int from) {
            var start = from;
            if (open != null) {
                var opening = open.find(text, from);
                if (opening == null) {
                    return null;
                }
                start = opening.end();
            }
            var end = text.length();
            if (close != null) {
                var closing = close.find(text, start);
                if (closing == null) {
                    return null;
                }
                end = closing.start();
            }
            return accepts(text, start, end) ? new Occurrence(start, end) : null;
        }

        @Override
        Pattern withConditions(List<Condition> conditions) {
            return new RelativeSearch(open, close, conditions);
        }
    }

    private static final class LiteralSearch extends Search {

        private final Anchor anchor;
        private final String literal;

        LiteralSearch(Anchor anchor, String literal, List<Condition> conditions) {
            super(conditions);
            this.anchor = anchor;
            this.literal = literal;
        }

        @Override
        @Nullable
        Occurrence find(String text, int from) {
            var start = switch (anchor) {
                case FIRST -> firstStart(text, from);
                case LAST -> lastStart(text, from);
                case PREFIX -> text.startsWith(literal, from) && accepts(text, from) ? from : -1;
                case SUFFIX -> {
                    var i = text.length() - literal.length();
                    yield i >= from && text.endsWith(literal) && accepts(text, i) ? i : -1;
                }
            };
            return start < 0 ? null : new Occurrence(start, start + literal.length());
        }

        private int firstStart(String text, int from) {
            var i = text.indexOf(literal, from);
            while (i >= 0 && !accepts(text, i)) {
                i = text.indexOf(literal, i + 1);
            }
            return i;
        }

        private int lastStart(String text, int from) {
            var i = text.lastIndexOf(literal);
            while (i >= from && !accepts(text, i)) {
                i = text.lastIndexOf(literal, i - 1);
            }
            return i >= from ? i : -1;
        }

        private boolean accepts(String text, int start) {
            return accepts(text, start, start + literal.length());
        }

        @Override
        Pattern withConditions(List<Condition> conditions) {
            return new LiteralSearch(anchor, literal, conditions);
        }
    }

    private static final class RegexSearch extends Search {

        private final boolean last;
        private final java.util.regex.Pattern regex;

        RegexSearch(boolean last, java.util.regex.Pattern regex, List<Condition> conditions) {
            super(conditions);
            this.last = last;
            this.regex = regex;
        }

        // Scans the matches as Matcher.find() does in turn, except that after a match that fails a condition, the
        // scan resumes one character after its start rather than after its end.
        @Override
        @Nullable
        Occurrence find(String text, int from) {
            Matcher matcher = regex.matcher(text);
            Occurrence found = null;
            var position = from;
            while (position <= text.length() && matcher.find(position)) {
                var start = matcher.start();
                var end = matcher.end();
                if (end > start && accepts(text, start, end)) {
                    found = new Occurrence(start, end);
                    if (!last) {
                        return found;
                    }
                    position = end;
                } else {
                    position = start + 1;
                }
            }
            return found;
        }

        @Override
        Pattern withConditions(List<Condition> conditions) {
            return new RegexSearch(last, regex, conditions);
        }
    }
}
