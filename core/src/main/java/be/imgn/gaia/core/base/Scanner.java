package be.imgn.gaia.core.base;

import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.jspecify.annotations.Nullable;

/**
 * Reads values out of text that follows a template, such as {@code "Sensor at x=%d, y=%d"}: literal text with holes
 * where the values are.
 *
 * <pre>{@code
 * record Sensor(int x, int y, int beaconX, int beaconY) {}
 *
 * Scanner sensor = Scanner.compile("Sensor at x=%d, y=%d: closest beacon is at x=%d, y=%d");
 * List<Sensor> sensors = sensor
 *         .mapAll(input, v -> new Sensor(v.nextInt(), v.nextInt(), v.nextInt(), v.nextInt()))
 *         .toList();
 *
 * Scanner.compile("%d: %[%d| ]").map("190: 10 19", v -> new Equation(v.nextLong(), v.nextLongs()));
 * Scanner.compile("mul(%d,%d)").findAll("xmul(2,4)&mul[3,7]mul(5,5)", v -> v.nextInt() * v.nextInt());  // 8, 25
 * }</pre>
 *
 * <p>A template is compiled once and matched from left to right in one pass. It has no alternatives and is not a
 * regular expression: text that comes in several shapes takes one template per shape, in a {@link Choice}.
 *
 * <h2>Template syntax</h2>
 *
 * <p>A template is literal text and holes. A hole is a percent sign, then an optional star, then an optional width,
 * then one of the letters below or an opening bracket. Anything else after a percent sign is rejected by
 * {@link #compile}, apart from the escapes.
 *
 * <ul>
 *   <li>{@code %d}, or {@code %i}: a decimal integer. It is an optional {@code +} or {@code -}, then one or more of the
 *       digits {@code 0} to {@code 9}, as many as there are. It is read as an {@code int} or as a {@code long},
 *       whichever the mapper asks for.
 *   <li>{@code %f}: a decimal number. It is an optional {@code +} or {@code -}, then digits, a dot and digits, where
 *       either the digits before the dot or the dot and those after it may be missing; then, optionally, {@code e} or
 *       {@code E}, an optional sign and digits. So {@code 12}, {@code -1.5e3} and {@code .5} are numbers, and the dot
 *       of {@code 3.} is not part of the number.
 *   <li>{@code %c}: one code point, other than a line break.
 *   <li>{@code %w}: a word. It is one or more letters and digits, of any script, and underscores, as many as there are.
 *   <li>{@code %s}: text, which may be empty and never contains a line break. It is the shortest text up to the literal
 *       text that follows the hole in the template, all of that literal text up to the next hole, or else up to the end
 *       of the line. A longer text is never tried, even if the rest of the template then doesn't match. So literal text
 *       or the end of the template must follow the hole: {@code %s%d} is rejected. At the end of the element of a list,
 *       the text ends at the separator, or at the literal text that follows the list.
 *   <li>{@code %3s}: text of exactly that many characters, none of which is a line break. The width is a positive
 *       number, and only {@code %s} takes one.
 *   <li>{@code %[element|separator]}: a list. {@code element} is a template of its own, with at least one hole or
 *       character, and {@code separator} is literal text, without holes; {@code %[element]} has no separator. The list
 *       is the element, matched as many times as it can be, with the separator in between. It may be empty. It ends
 *       before the first separator that no element follows, so {@code "%[%d| ] | %[%d| ]"} reads {@code 41 48 | 83 86};
 *       it also ends after an element that matches no character. Lists nest: {@code %[(%[%d|,])| ]} reads {@code (3)
 *       (1,3) (2)}.
 *   <li>{@code %*d}, {@code %*w}, {@code %*[...]} and so on: the same hole with a star, which is matched but not given
 *       to the mapper.
 *   <li>{@code %%}: a percent sign. {@code %|} and {@code %]} are a bar and a closing bracket: they must be written so
 *       inside a list, where a bare bar starts the separator and a bare bracket ends the list, and may be anywhere.
 * </ul>
 *
 * <p>Literal text is everything else:
 *
 * <ul>
 *   <li>A run of spaces and tabs matches one or more spaces and tabs, so a single space in {@code "%d %d"} reads any
 *       number of them between two numbers. It never matches a line break.
 *   <li>A line break, {@code \n} or {@code \r\n}, matches either of the two. Line breaks at the end of the template are
 *       ignored.
 *   <li>Any other character matches itself, exactly: letters match in their own case only.
 * </ul>
 *
 * <h2>Values</h2>
 *
 * <p>The mapper is given the {@link Values} of one match and reads them in the order of the holes, which makes them the
 * arguments of a constructor: Java evaluates arguments from left to right. It must read all of them, and may not keep
 * the {@code Values} beyond its own call.
 *
 * <h2>Inputs</h2>
 *
 * <p>Text is given as a {@link CharSequence}, or as a {@link Readable} such as a {@link java.io.Reader}, of which only
 * the match in progress is kept in memory. Matching never goes back further than the last separator of a list, and
 * integers are read as they are matched.
 *
 * <p>A scanner is immutable and thread-safe.
 *
 * @since 0.2.0
 */
public final class Scanner {

    private static final int RADIX = 10;
    private static final int TAPE_SIZE = 16;

    /** Marks, in {@link Tape#arity}, an entry that is a single value and not a list. */
    private static final int SINGLE = -1;

    /** Marks, in {@link Tape#arity}, a single value that is an integer, already read into {@link Tape#number}. */
    private static final int NUMBER = -2;

    /** The most digits that are sure to fit in a {@code long}. */
    private static final int SAFE_DIGITS = 18;

    private static final int ASCII = 128;

    /** The length from which literal text is compared with {@link Arrays#mismatch}, which then pays off. */
    private static final int WIDE_COMPARISON = 8;

    private final String template;
    private final Node[] nodes;
    private final int valueCount;

    private Scanner(String template, Node[] nodes) {
        this.template = template;
        this.nodes = nodes;
        this.valueCount = countValues(nodes);
    }

    /**
     * Compiles a template.
     *
     * @param template the template, in the syntax this class describes
     * @return a scanner of the text that follows {@code template}
     * @throws IllegalArgumentException if {@code template} is empty or malformed
     */
    public static Scanner compile(String template) {
        requireNonNull(template, "template");
        var compiler = new Compiler(template);
        var nodes = compiler.sequence(false, true);
        var length = nodes.length;
        while (length > 0 && nodes[length - 1] instanceof Break) {
            length--;
        }
        if (length == 0) {
            throw new IllegalArgumentException("The template must not be empty");
        }
        nodes = Arrays.copyOf(nodes, length);
        compiler.resolveStops(nodes, List.of(), true);
        return new Scanner(template, Compiler.merge(nodes));
    }

    /**
     * Compiles the first template of a choice between templates, for text that comes in several shapes.
     * {@link Choice#or} adds the others.
     *
     * <p>The type of the results is usually written out, as in {@code Scanner.<Instruction>choice(...)}: otherwise it
     * is the type that the first mapper returns.
     *
     * @param template the template, in the syntax this class describes
     * @param mapper the function that turns the values of a match of {@code template} into a result
     * @param <T> the type of the results
     * @return a choice that has {@code template} only
     * @throws IllegalArgumentException if {@code template} is empty or malformed
     * @since 0.3.0
     */
    public static <T> Choice<T> choice(String template, Function<? super Values, ? extends T> mapper) {
        var scanner = compile(template);
        return new Choice<>(List.of(new Choice.Alternative<>(scanner, requireNonNull(mapper, "mapper"))));
    }

    private static int countValues(Node[] nodes) {
        var count = 0;
        for (var node : nodes) {
            if (node.captures()) {
                count++;
            }
        }
        return count;
    }

    /**
     * Reads the values of a text that the template matches entirely. Line breaks before and after the match are
     * ignored.
     *
     * @param text the text to read
     * @param mapper the function that turns the values into the result
     * @param <T> the type of the result
     * @return the result of {@code mapper}
     * @throws IllegalArgumentException if {@code text} doesn't follow the template; the message tells where
     */
    public <T> T map(CharSequence text, Function<? super Values, ? extends T> mapper) {
        requireNonNull(text, "text");
        requireNonNull(mapper, "mapper");
        return mapWhole(new Run(new Input(text.toString()), valueCount), mapper);
    }

    /**
     * Reads the values of a buffer that the template matches entirely, as {@link #map(CharSequence, Function)} does:
     * the buffer is read as a {@link CharSequence}, without being consumed.
     *
     * @param text the text to read
     * @param mapper the function that turns the values into the result
     * @param <T> the type of the result
     * @return the result of {@code mapper}
     * @throws IllegalArgumentException if {@code text} doesn't follow the template; the message tells where
     */
    public <T> T map(CharBuffer text, Function<? super Values, ? extends T> mapper) {
        return map((CharSequence) text, mapper);
    }

    /**
     * Reads the values of a stream of characters that the template matches entirely. Line breaks before and after the
     * match are ignored. The stream is read to its end and is not closed.
     *
     * @param in the characters to read
     * @param mapper the function that turns the values into the result
     * @param <T> the type of the result
     * @return the result of {@code mapper}
     * @throws IllegalArgumentException if the characters don't follow the template; the message tells where
     * @throws IOException if {@code in} cannot be read
     */
    public <T> T map(Readable in, Function<? super Values, ? extends T> mapper) throws IOException {
        requireNonNull(in, "in");
        requireNonNull(mapper, "mapper");
        try {
            return mapWhole(new Run(new Input(in), valueCount), mapper);
        } catch (ReadFailure e) {
            throw e.getCause();
        }
    }

    /**
     * Reads the values of a text if the template matches it entirely. Line breaks before and after the match are
     * ignored.
     *
     * @param text the text to read
     * @param mapper the function that turns the values into the result
     * @param <T> the type of the result
     * @return the result of {@code mapper}, or an empty optional if {@code text} doesn't follow the template
     */
    public <T> Optional<T> tryMap(CharSequence text, Function<? super Values, ? extends T> mapper) {
        requireNonNull(text, "text");
        requireNonNull(mapper, "mapper");
        var run = new Run(new Input(text.toString()), valueCount);
        var start = skipBreaks(run.input, 0);
        var end = run.match(nodes, start);
        if (end < 0 || run.input.has(skipBreaks(run.input, end))) {
            return Optional.empty();
        }
        return Optional.of(apply(run, mapper));
    }

    /**
     * Reads the values of each match in a text that is made of matches of the template, one after the other on lines of
     * their own. Line breaks, and so empty lines, between the matches are ignored.
     *
     * <p>Each match is read when the stream reaches it.
     *
     * @param input the text to read
     * @param mapper the function that turns the values of one match into an element
     * @param <T> the type of the elements
     * @return the results of {@code mapper}, in order; the stream throws {@link IllegalArgumentException} where
     *     {@code input} stops following the template, with a message that tells where
     */
    public <T> Stream<T> mapAll(CharSequence input, Function<? super Values, ? extends T> mapper) {
        requireNonNull(input, "input");
        requireNonNull(mapper, "mapper");
        return stream(new Run(new Input(input.toString()), valueCount), mapper, false);
    }

    /**
     * Reads the values of each match in a buffer, as {@link #mapAll(CharSequence, Function)} does: the buffer is read
     * as a {@link CharSequence}, without being consumed.
     *
     * @param input the text to read
     * @param mapper the function that turns the values of one match into an element
     * @param <T> the type of the elements
     * @return the results of {@code mapper}, in order
     */
    public <T> Stream<T> mapAll(CharBuffer input, Function<? super Values, ? extends T> mapper) {
        return mapAll((CharSequence) input, mapper);
    }

    /**
     * Reads the values of each match in a stream of characters that is made of matches of the template, one after the
     * other on lines of their own. Line breaks, and so empty lines, between the matches are ignored.
     *
     * <p>Each match is read when the stream reaches it, and only the match in progress is kept in memory. {@code in} is
     * not closed, and more of it may have been read than the matches returned so far.
     *
     * @param in the characters to read
     * @param mapper the function that turns the values of one match into an element
     * @param <T> the type of the elements
     * @return the results of {@code mapper}, in order; the stream throws {@link IllegalArgumentException} where the
     *     characters stop following the template, and {@link UncheckedIOException} if {@code in} cannot be read
     */
    public <T> Stream<T> mapAll(Readable in, Function<? super Values, ? extends T> mapper) {
        requireNonNull(in, "in");
        requireNonNull(mapper, "mapper");
        return stream(new Run(new Input(in), valueCount), mapper, false);
    }

    /**
     * Reads the values of every match of the template in a text, wherever the matches are: what is between them is
     * ignored. Matches don't overlap.
     *
     * <p>Each match is found when the stream reaches it.
     *
     * @param text the text to search
     * @param mapper the function that turns the values of one match into an element
     * @param <T> the type of the elements
     * @return the results of {@code mapper}, in order
     */
    public <T> Stream<T> findAll(CharSequence text, Function<? super Values, ? extends T> mapper) {
        requireNonNull(text, "text");
        requireNonNull(mapper, "mapper");
        return stream(new Run(new Input(text.toString()), valueCount), mapper, true);
    }

    /**
     * Reads the values of every match of the template in a buffer, as {@link #findAll(CharSequence, Function)} does:
     * the buffer is read as a {@link CharSequence}, without being consumed.
     *
     * @param text the text to search
     * @param mapper the function that turns the values of one match into an element
     * @param <T> the type of the elements
     * @return the results of {@code mapper}, in order
     */
    public <T> Stream<T> findAll(CharBuffer text, Function<? super Values, ? extends T> mapper) {
        return findAll((CharSequence) text, mapper);
    }

    /**
     * Reads the values of every match of the template in a stream of characters, wherever the matches are: what is
     * between them is ignored. Matches don't overlap.
     *
     * <p>Each match is found when the stream reaches it. {@code in} is not closed, and more of it may have been read
     * than the matches returned so far.
     *
     * @param in the characters to search
     * @param mapper the function that turns the values of one match into an element
     * @param <T> the type of the elements
     * @return the results of {@code mapper}, in order; the stream throws {@link UncheckedIOException} if {@code in}
     *     cannot be read
     */
    public <T> Stream<T> findAll(Readable in, Function<? super Values, ? extends T> mapper) {
        requireNonNull(in, "in");
        requireNonNull(mapper, "mapper");
        return stream(new Run(new Input(in), valueCount), mapper, true);
    }

    /**
     * Returns the template of this scanner.
     *
     * @return the template, as it was given to {@link #compile}
     */
    @Override
    public String toString() {
        return template;
    }

    private <T> T mapWhole(Run run, Function<? super Values, ? extends T> mapper) {
        var start = skipBreaks(run.input, 0);
        var end = run.match(nodes, start);
        if (end < 0) {
            throw run.mismatch();
        }
        var rest = skipBreaks(run.input, end);
        if (run.input.has(rest)) {
            throw run.mismatchAfter(end, "the end of the text");
        }
        return apply(run, mapper);
    }

    private <T> T apply(Run run, Function<? super Values, ? extends T> mapper) {
        var values = run.values;
        values.index = 0;
        values.remaining = valueCount;
        run.scope.open = true;
        try {
            T result = mapper.apply(values);
            values.checkAllRead("The template");
            return result;
        } finally {
            run.scope.open = false;
        }
    }

    private <T> Stream<T> stream(Run run, Function<? super Values, ? extends T> mapper, boolean find) {
        var matches = new Spliterators.AbstractSpliterator<T>(Long.MAX_VALUE, Spliterator.ORDERED) {
            @Override
            public boolean tryAdvance(Consumer<? super T> action) {
                return find ? findNext(run, mapper, action) : mapNext(run, mapper, action);
            }
        };
        return StreamSupport.stream(matches, false);
    }

    private <T> boolean mapNext(Run run, Function<? super Values, ? extends T> mapper, Consumer<? super T> action) {
        var input = run.input;
        input.consume(skipBreaks(input, 0));
        if (!input.has(0)) {
            return false;
        }
        var end = run.match(nodes, 0);
        if (end < 0) {
            throw run.mismatch();
        }
        if (input.has(end) && !isBreak(input.at(end))) {
            throw run.mismatchAfter(end, "the end of the line");
        }
        T result = apply(run, mapper);
        input.consume(end);
        action.accept(result);
        return true;
    }

    private <T> boolean findNext(Run run, Function<? super Values, ? extends T> mapper, Consumer<? super T> action) {
        var input = run.input;
        while (skipToStart(input)) {
            var end = run.match(nodes, 0);
            if (end < 0) {
                input.consume(1);
                continue;
            }
            T result = apply(run, mapper);
            input.consume(Math.max(end, 1));
            action.accept(result);
            return true;
        }
        return false;
    }

    /** Consumes the characters that a match cannot start with, and tells whether a character is left. */
    private boolean skipToStart(Input input) {
        if (nodes[0] instanceof Literal literal && literal.parts[0] instanceof Text) {
            return input.skipTo(literal.exact[0]);
        }
        return nodes[0] instanceof IntegerHole ? input.skipToInteger() : input.has(0);
    }

    private static int skipBreaks(Input input, int from) {
        var index = from;
        while (input.has(index) && isBreak(input.at(index))) {
            index++;
        }
        return index;
    }

    private static boolean isBreak(char c) {
        return c == '\n' || c == '\r';
    }

    private static boolean isBlank(char c) {
        return c == ' ' || c == '\t';
    }

    private static IllegalArgumentException mismatch(Input input, int index, String expected) {
        return new IllegalArgumentException("Expected " + expected + " at " + input.where(index));
    }

    /**
     * The values of one match of a template, in the order of its holes. Each {@code next} method reads one value and
     * moves on to the next one.
     *
     * <p>All the values must be read, in order: a hole whose value is not wanted is written with a star, as in
     * {@code %*d}. The values are only available during the call of the mapper they are given to.
     *
     * @since 0.2.0
     */
    public static final class Values {

        private final Scope scope;
        private int index;
        private int remaining;

        private Values(Scope scope, int index, int remaining) {
            this.scope = scope;
            this.index = index;
            this.remaining = remaining;
        }

        /**
         * Reads the next value as an {@code int}.
         *
         * @return the value
         * @throws ArithmeticException if the value doesn't fit in an {@code int}
         * @throws NumberFormatException if the value is not an integer, which a {@code %d} hole rules out
         * @throws NoSuchElementException if no value is left
         * @throws IllegalStateException if the next value is a list, or if the mapper has returned
         */
        public int nextInt() {
            return (int) integer(single(), Integer.MIN_VALUE, Integer.MAX_VALUE, "an int");
        }

        /**
         * Reads the next value as a {@code long}.
         *
         * @return the value
         * @throws ArithmeticException if the value doesn't fit in a {@code long}
         * @throws NumberFormatException if the value is not an integer, which a {@code %d} hole rules out
         * @throws NoSuchElementException if no value is left
         * @throws IllegalStateException if the next value is a list, or if the mapper has returned
         */
        public long nextLong() {
            return integer(single(), Long.MIN_VALUE, Long.MAX_VALUE, "a long");
        }

        /**
         * Reads the next value as a {@code double}.
         *
         * @return the value
         * @throws NumberFormatException if the value is not a number, which a {@code %f} or {@code %d} hole rules out
         * @throws NoSuchElementException if no value is left
         * @throws IllegalStateException if the next value is a list, or if the mapper has returned
         */
        public double nextDouble() {
            return Double.parseDouble(text(single()));
        }

        /**
         * Reads the next value as text: what the hole matched, whatever its kind.
         *
         * @return the value
         * @throws NoSuchElementException if no value is left
         * @throws IllegalStateException if the next value is a list, or if the mapper has returned
         */
        public String nextString() {
            return text(single());
        }

        /**
         * Reads the next value as a {@code char}.
         *
         * @return the value
         * @throws NoSuchElementException if no value is left
         * @throws IllegalStateException if the next value is not exactly one {@code char}, which a {@code %c} hole only
         *     rules out within the Basic Multilingual Plane, or if it is a list, or if the mapper has returned
         */
        public char nextChar() {
            var text = text(single());
            if (text.length() != 1) {
                throw new IllegalStateException("The value is not one char: " + text);
            }
            return text.charAt(0);
        }

        /**
         * Reads the next value as a code point.
         *
         * @return the value
         * @throws NoSuchElementException if no value is left
         * @throws IllegalStateException if the next value is not exactly one code point, which a {@code %c} hole rules
         *     out, or if it is a list, or if the mapper has returned
         */
        public int nextCodePoint() {
            var text = text(single());
            if (text.isEmpty() || text.codePointCount(0, text.length()) != 1) {
                throw new IllegalStateException("The value is not one code point: " + text);
            }
            return text.codePointAt(0);
        }

        /**
         * Reads the next value as a constant of an enum: the one with that name, whatever the case, or else, for a
         * value of one character, the only one whose name starts with it, whatever the case.
         *
         * <p>For example, with {@code enum Direction {LEFT, RIGHT}}, the values {@code left}, {@code LEFT} and
         * {@code L} are all {@code LEFT}.
         *
         * @param type the class of the enum
         * @param <E> the type of the enum
         * @return the constant
         * @throws IllegalArgumentException if the value designates no constant of {@code type}, or several
         * @throws NoSuchElementException if no value is left
         * @throws IllegalStateException if the next value is a list, or if the mapper has returned
         */
        public <E extends Enum<E>> E nextEnum(Class<E> type) {
            requireNonNull(type, "type");
            var text = text(single());
            E found = null;
            var count = 0;
            for (var constant : type.getEnumConstants()) {
                var name = constant.name();
                if (name.equalsIgnoreCase(text)) {
                    return constant;
                }
                if (text.length() == 1 && name.regionMatches(true, 0, text, 0, 1)) {
                    found = constant;
                    count++;
                }
            }
            if (found == null || count > 1) {
                throw new IllegalArgumentException(
                        (count > 1 ? "Several constants" : "No constant") + " of " + type.getName() + " for: " + text);
            }
            return found;
        }

        /**
         * Reads the next value, a list whose elements have a single hole, as an array of {@code int}s.
         * {@code nextList(Values::nextInt)} reads it as a list of {@link Integer}s.
         *
         * @return the elements
         * @throws ArithmeticException if an element doesn't fit in an {@code int}
         * @throws NoSuchElementException if no value is left
         * @throws IllegalStateException if the next value is not such a list, or if the mapper has returned
         */
        public int[] nextInts() {
            var list = flatList();
            var result = new int[scope.tape.count[list]];
            for (var i = 0; i < result.length; i++) {
                result[i] = (int) integer(list + 1 + i, Integer.MIN_VALUE, Integer.MAX_VALUE, "an int");
            }
            return result;
        }

        /**
         * Reads the next value, a list whose elements have a single hole, as an array of {@code long}s.
         * {@code nextList(Values::nextLong)} reads it as a list of {@link Long}s.
         *
         * @return the elements
         * @throws ArithmeticException if an element doesn't fit in a {@code long}
         * @throws NoSuchElementException if no value is left
         * @throws IllegalStateException if the next value is not such a list, or if the mapper has returned
         */
        public long[] nextLongs() {
            var list = flatList();
            var result = new long[scope.tape.count[list]];
            for (var i = 0; i < result.length; i++) {
                result[i] = integer(list + 1 + i, Long.MIN_VALUE, Long.MAX_VALUE, "a long");
            }
            return result;
        }

        /**
         * Reads the next value, a list whose elements have a single hole, as a list of strings.
         *
         * @return the elements, as an unmodifiable list
         * @throws NoSuchElementException if no value is left
         * @throws IllegalStateException if the next value is not such a list, or if the mapper has returned
         */
        public List<String> nextStrings() {
            var list = flatList();
            var result = new String[scope.tape.count[list]];
            for (var i = 0; i < result.length; i++) {
                result[i] = text(list + 1 + i);
            }
            return List.of(result);
        }

        /**
         * Reads the next value, a list, by turning the values of each of its elements into an object. The function is
         * given the values of one element, under the same rules as a mapper: it must read them all, in order.
         *
         * <p>For example, {@code "Game %d: %[%d %w|, ]"} reads {@code "Game 1: 3 blue, 4 red"} with {@code v -> new
         * Game(v.nextInt(), v.nextList(c -> new Cubes(c.nextInt(), c.nextString())))}. A list of lists is read with a
         * function that reads a list, such as {@code v.nextList(Values::nextInts)}.
         *
         * @param element the function that turns the values of one element into an object
         * @param <T> the type of the objects
         * @return the objects, in order, as an unmodifiable list
         * @throws NoSuchElementException if no value is left
         * @throws IllegalStateException if the next value is not a list, or if the mapper has returned
         */
        public <T extends @Nullable Object> List<T> nextList(Function<? super Values, ? extends T> element) {
            requireNonNull(element, "element");
            var list = take();
            var tape = scope.tape;
            Preconditions.checkState(tape.arity[list] >= 0, "The next value is not a list");
            var result = new ArrayList<T>(tape.count[list]);
            var elements = new Values(scope, list + 1, 0);
            for (var i = 0; i < tape.count[list]; i++) {
                elements.remaining = tape.arity[list];
                result.add(element.apply(elements));
                elements.checkAllRead("An element of the list");
            }
            return Collections.unmodifiableList(result);
        }

        private void checkAllRead(String owner) {
            if (remaining != 0) {
                throw new IllegalStateException(owner + " has " + remaining
                        + " more value(s) than were read: skip a hole with a star, as in %*d");
            }
        }

        /** Moves past the next value, single or list, and returns its place on the tape. */
        private int take() {
            Preconditions.checkState(scope.open, "The values are only available during the call of the mapper");
            if (remaining == 0) {
                throw new NoSuchElementException("No value is left: all the holes have been read");
            }
            var entry = index;
            var tape = scope.tape;
            index = tape.arity[entry] < 0 ? entry + 1 : tape.start[entry];
            remaining--;
            return entry;
        }

        private int single() {
            var entry = take();
            Preconditions.checkState(scope.tape.arity[entry] < 0, "The next value is a list");
            return entry;
        }

        private int flatList() {
            var list = take();
            var tape = scope.tape;
            Preconditions.checkState(tape.arity[list] >= 0, "The next value is not a list");
            var flat = tape.arity[list] == 1 && tape.start[list] == list + 1 + tape.count[list];
            for (var i = list + 1; flat && i < tape.start[list]; i++) {
                flat = tape.arity[i] < 0;
            }
            Preconditions.checkState(flat, "The elements of the list are not single values: read it with nextList");
            return list;
        }

        private String text(int entry) {
            return scope.input.text(scope.tape.start[entry], scope.tape.count[entry]);
        }

        private long integer(int entry, long min, long max, String type) {
            if (scope.tape.arity[entry] == NUMBER) {
                var number = scope.tape.number[entry];
                if (number < min || number > max) {
                    throw notAnInteger(entry, false, type);
                }
                return number;
            }
            return parsed(entry, min, max, type);
        }

        /** Reads an integer from its characters: one that was too long to be read while it was matched. */
        private long parsed(int entry, long min, long max, String type) {
            // The value is in the buffer: nothing is read while a mapper runs.
            var buffer = scope.input.buffer;
            var start = scope.input.head + scope.tape.start[entry];
            var end = scope.input.head + scope.tape.count[entry];
            var negative = start < end && buffer[start] == '-';
            if (start < end && (negative || buffer[start] == '+')) {
                start++;
            }
            if (start == end) {
                throw notAnInteger(entry, true, type);
            }
            var result = negated(buffer, start, end, entry, type);
            if (result < (negative ? min : -max)) {
                throw notAnInteger(entry, false, type);
            }
            return negative ? result : -result;
        }

        /** Reads digits as a negative number, whose range is the larger one. */
        private long negated(char[] buffer, int start, int end, int entry, String type) {
            var result = 0L;
            for (var i = start; i < end; i++) {
                var digit = buffer[i] - '0';
                var malformed = digit < 0 || digit >= RADIX;
                if (malformed || result < (Long.MIN_VALUE + digit) / RADIX) {
                    throw notAnInteger(entry, malformed, type);
                }
                result = result * RADIX - digit;
            }
            return result;
        }

        private RuntimeException notAnInteger(int entry, boolean malformed, String type) {
            return malformed
                    ? new NumberFormatException("Not an integer: " + text(entry))
                    : new ArithmeticException("The value doesn't fit in " + type + ": " + text(entry));
        }
    }

    /**
     * A choice between templates, for text that comes in several shapes: each template has the mapper that turns its
     * values into the common type of the results.
     *
     * <pre>{@code
     * sealed interface Instruction {}
     * record Copy(String from, String to) implements Instruction {}
     * record Jump(String register, int offset) implements Instruction {}
     *
     * Scanner.Choice<Instruction> instruction = Scanner
     *         .<Instruction>choice("cpy %w %w", v -> new Copy(v.nextString(), v.nextString()))
     *         .or("jnz %w %d", v -> new Jump(v.nextString(), v.nextInt()));
     * List<Instruction> program = instruction.mapAll(input).toList();
     * }</pre>
     *
     * <p>The templates are tried in the order they were given, and the first one that matches wins, as the cases of a
     * {@code switch} do. A template that matches only the start of the text, or of a line in {@code mapAll}, doesn't
     * match, and the next one is tried. But a template that matches the same text as a later one hides it: when a
     * template of one line matches the first line of a template of several lines, the template of several lines goes
     * first.
     *
     * <p>When no template matches, the exception tells the furthest point that any of them reached, and what they
     * expected there.
     *
     * <p>A choice is immutable and thread-safe.
     *
     * @param <T> the type of the results
     * @since 0.3.0
     */
    public static final class Choice<T> {

        private final List<Alternative<T>> alternatives;

        private Choice(List<Alternative<T>> alternatives) {
            this.alternatives = alternatives;
        }

        /**
         * Returns a choice that tries one more template after the templates of this choice.
         *
         * @param template the template, in the syntax that {@link Scanner} describes
         * @param mapper the function that turns the values of a match of {@code template} into a result
         * @return a new choice, which ends with {@code template}
         * @throws IllegalArgumentException if {@code template} is empty or malformed
         */
        public Choice<T> or(String template, Function<? super Values, ? extends T> mapper) {
            var alternatives = new ArrayList<>(this.alternatives);
            alternatives.add(new Alternative<>(compile(template), requireNonNull(mapper, "mapper")));
            return new Choice<>(List.copyOf(alternatives));
        }

        /**
         * Reads a text that one of the templates matches entirely, with the mapper of the first such template. Line
         * breaks before and after the match are ignored.
         *
         * @param text the text to read
         * @return the result of the mapper
         * @throws IllegalArgumentException if {@code text} doesn't follow any of the templates; the message tells where
         */
        public T map(CharSequence text) {
            requireNonNull(text, "text");
            return mapWhole(runs(new Input(text.toString())));
        }

        /**
         * Reads a buffer that one of the templates matches entirely, as {@link #map(CharSequence)} does: the buffer is
         * read as a {@link CharSequence}, without being consumed.
         *
         * @param text the text to read
         * @return the result of the mapper
         * @throws IllegalArgumentException if {@code text} doesn't follow any of the templates; the message tells where
         */
        public T map(CharBuffer text) {
            return map((CharSequence) text);
        }

        /**
         * Reads a stream of characters that one of the templates matches entirely, with the mapper of the first such
         * template. Line breaks before and after the match are ignored. The stream is read to its end and is not
         * closed.
         *
         * @param in the characters to read
         * @return the result of the mapper
         * @throws IllegalArgumentException if the characters don't follow any of the templates; the message tells where
         * @throws IOException if {@code in} cannot be read
         */
        public T map(Readable in) throws IOException {
            requireNonNull(in, "in");
            try {
                return mapWhole(runs(new Input(in)));
            } catch (ReadFailure e) {
                throw e.getCause();
            }
        }

        /**
         * Reads a text if one of the templates matches it entirely, with the mapper of the first such template. Line
         * breaks before and after the match are ignored.
         *
         * @param text the text to read
         * @return the result of the mapper, or an empty optional if {@code text} doesn't follow any of the templates
         */
        public Optional<T> tryMap(CharSequence text) {
            requireNonNull(text, "text");
            var runs = runs(new Input(text.toString()));
            var matched = matchWhole(runs, new Failure());
            return matched < 0 ? Optional.empty() : Optional.of(apply(matched, runs[matched]));
        }

        /**
         * Reads each match in a text that is made of matches of the templates, one after the other on lines of their
         * own, with the mapper of the first template that matches each one. Line breaks, and so empty lines, between
         * the matches are ignored.
         *
         * <p>Each match is read when the stream reaches it.
         *
         * @param input the text to read
         * @return the results of the mappers, in order; the stream throws {@link IllegalArgumentException} where
         *     {@code input} stops following the templates, with a message that tells where
         */
        public Stream<T> mapAll(CharSequence input) {
            requireNonNull(input, "input");
            return stream(runs(new Input(input.toString())));
        }

        /**
         * Reads each match in a buffer, as {@link #mapAll(CharSequence)} does: the buffer is read as a
         * {@link CharSequence}, without being consumed.
         *
         * @param input the text to read
         * @return the results of the mappers, in order; the stream throws {@link IllegalArgumentException} where
         *     {@code input} stops following the templates, with a message that tells where
         */
        public Stream<T> mapAll(CharBuffer input) {
            return mapAll((CharSequence) input);
        }

        /**
         * Reads each match in a stream of characters that is made of matches of the templates, one after the other on
         * lines of their own, with the mapper of the first template that matches each one. Line breaks, and so empty
         * lines, between the matches are ignored.
         *
         * <p>Each match is read when the stream reaches it, and only the match in progress is kept in memory.
         * {@code in} is not closed, and more of it may have been read than the matches returned so far.
         *
         * @param in the characters to read
         * @return the results of the mappers, in order; the stream throws {@link IllegalArgumentException} where the
         *     characters stop following the templates, and {@link UncheckedIOException} if {@code in} cannot be read
         */
        public Stream<T> mapAll(Readable in) {
            requireNonNull(in, "in");
            return stream(runs(new Input(in)));
        }

        /** Returns one run per template, all of them on the same input. */
        private Run[] runs(Input input) {
            var runs = new Run[alternatives.size()];
            for (var i = 0; i < runs.length; i++) {
                runs[i] = new Run(input, alternatives.get(i).scanner.valueCount);
            }
            return runs;
        }

        private T mapWhole(Run[] runs) {
            var failure = new Failure();
            var matched = matchWhole(runs, failure);
            if (matched < 0) {
                throw failure.exception(runs[0].input);
            }
            return apply(matched, runs[matched]);
        }

        /** Returns the index of the first template that matches the whole input, or -1. */
        private int matchWhole(Run[] runs, Failure failure) {
            var input = runs[0].input;
            var start = skipBreaks(input, 0);
            for (var i = 0; i < runs.length; i++) {
                var end = runs[i].match(alternatives.get(i).scanner.nodes, start);
                if (end >= 0 && !input.has(skipBreaks(input, end))) {
                    return i;
                }
                failure.note(runs[i], end, "the end of the text");
            }
            return -1;
        }

        private T apply(int index, Run run) {
            var alternative = alternatives.get(index);
            return alternative.scanner.apply(run, alternative.mapper);
        }

        private Stream<T> stream(Run[] runs) {
            var matches = new Spliterators.AbstractSpliterator<T>(Long.MAX_VALUE, Spliterator.ORDERED) {
                @Override
                public boolean tryAdvance(Consumer<? super T> action) {
                    return mapNext(runs, action);
                }
            };
            return StreamSupport.stream(matches, false);
        }

        private boolean mapNext(Run[] runs, Consumer<? super T> action) {
            var input = runs[0].input;
            input.consume(skipBreaks(input, 0));
            if (!input.has(0)) {
                return false;
            }
            var failure = new Failure();
            for (var i = 0; i < runs.length; i++) {
                var end = runs[i].match(alternatives.get(i).scanner.nodes, 0);
                if (end >= 0 && (!input.has(end) || isBreak(input.at(end)))) {
                    T result = apply(i, runs[i]);
                    input.consume(end);
                    action.accept(result);
                    return true;
                }
                failure.note(runs[i], end, "the end of the line");
            }
            throw failure.exception(input);
        }

        private record Alternative<T>(Scanner scanner, Function<? super Values, ? extends T> mapper) {}
    }

    /** The furthest point that the templates of a choice reached, and what they expected there. */
    private static final class Failure {

        private int index = -1;
        private final Set<String> expected = new LinkedHashSet<>();

        /**
         * Notes why a run failed: what it expected where it stopped, or, if it matched up to {@code end}, the end that
         * it expected there, unless something failed beyond that point, such as one more element of a list.
         */
        void note(Run run, int end, String expectedEnd) {
            if (end >= 0 && run.failedAt <= end) {
                note(end, expectedEnd);
            } else {
                note(Math.max(run.failedAt, 0), requireNonNull(run.expected));
            }
        }

        private void note(int at, String what) {
            if (at > index) {
                index = at;
                expected.clear();
            }
            if (at == index) {
                expected.add(what);
            }
        }

        IllegalArgumentException exception(Input input) {
            return mismatch(input, index, String.join(" or ", expected));
        }
    }

    /** What the values of one match read from, and whether they still may. */
    private static final class Scope {

        private final Input input;
        private final Tape tape;
        private boolean open;

        Scope(Input input, Tape tape) {
            this.input = input;
            this.tape = tape;
        }
    }

    /**
     * The values of one match, in the order of their holes. An entry is either a single value, from {@code start} to
     * {@code count} in the input, with an arity of {@link #SINGLE}; or a list of {@code count} elements of
     * {@code arity} values each, whose entries follow up to the entry {@code start}, exclusive.
     */
    private static final class Tape {

        private int[] start;
        private int[] count;
        private int[] arity;

        /** The value of each entry whose arity is {@link #NUMBER}. */
        private long[] number;

        private int size;

        Tape(int capacity) {
            start = new int[capacity];
            count = new int[capacity];
            arity = new int[capacity];
            number = new long[capacity];
        }

        int add(int start, int count, int arity) {
            if (size == this.start.length) {
                var capacity = Math.max(size * 2, TAPE_SIZE);
                this.start = Arrays.copyOf(this.start, capacity);
                this.count = Arrays.copyOf(this.count, capacity);
                this.arity = Arrays.copyOf(this.arity, capacity);
                this.number = Arrays.copyOf(this.number, capacity);
            }
            this.start[size] = start;
            this.count[size] = count;
            this.arity[size] = arity;
            return size++;
        }
    }

    /**
     * The matches of one input, one at a time: the input, the values of the match in progress, and the furthest point
     * where something failed in it.
     */
    private static final class Run {

        private final Input input;
        private final Tape tape;
        private final Scope scope;
        private final Values values;
        private int failedAt;
        private @Nullable String expected;
        private int probing;

        Run(Input input, int valueCount) {
            this.input = input;
            this.tape = new Tape(valueCount);
            this.scope = new Scope(input, tape);
            this.values = new Values(scope, 0, 0);
        }

        /** Matches a whole template from {@code index}, and returns where the match ends, or -1. */
        int match(Node[] nodes, int index) {
            tape.size = 0;
            failedAt = -1;
            expected = null;
            return sequence(nodes, index);
        }

        /**
         * Matches nodes one after the other from {@code index}, and returns where the match ends, or -1.
         *
         * <p>The steps that most templates are made of, which are literal text and integers, are matched here, on the
         * characters that are in the buffer already. Their nodes only match what is written otherwise or reaches the
         * end of the buffer, where more characters may have to be read, and report what doesn't match.
         */
        int sequence(Node[] nodes, int index) {
            var in = input;
            var end = index;
            for (var node : nodes) {
                var from = in.head + end;
                var to = -1;
                if (node instanceof Literal literal) {
                    to = literal(in.buffer, from, in.tail, literal);
                } else if (node instanceof IntegerHole hole) {
                    to = integer(in.buffer, from, in.tail, hole.captures());
                }
                end = to >= 0 ? to - in.head : node.match(this, end);
                if (end < 0) {
                    return -1;
                }
            }
            return end;
        }

        /** Matches literal text that is written in the input as it is in the template, with single spaces. */
        private static int literal(char[] chars, int from, int limit, Literal literal) {
            var value = literal.exact;
            var end = from + value.length;
            if (end > limit || !same(chars, from, value)) {
                return -1;
            }
            if (literal.endsWithBlank) {
                while (end < limit && isBlank(chars[end])) {
                    end++;
                }
                return end < limit ? end : -1;
            }
            return end;
        }

        private static boolean same(char[] chars, int from, char[] value) {
            if (value.length >= WIDE_COMPARISON) {
                // Compared several characters at a time.
                return Arrays.mismatch(chars, from, from + value.length, value, 0, value.length) < 0;
            }
            for (var i = 0; i < value.length; i++) {
                if (chars[from + i] != value[i]) {
                    return false;
                }
            }
            return true;
        }

        /** Matches an integer that ends before {@code limit}, reads it if it surely fits in a long, and notes it. */
        private int integer(char[] chars, int from, int limit, boolean capture) {
            var i = from;
            if (i < limit && (chars[i] == '-' || chars[i] == '+')) {
                i++;
            }
            var first = i;
            var number = 0L;
            while (i < limit) {
                var digit = chars[i] - '0';
                if (digit < 0 || digit >= RADIX) {
                    break;
                }
                number = number * RADIX + digit;
                i++;
            }
            if (i == first || i == limit) {
                return -1;
            }
            if (capture) {
                var head = input.head;
                var entry = tape.add(from - head, i - head, i - first <= SAFE_DIGITS ? NUMBER : SINGLE);
                tape.number[entry] = chars[from] == '-' ? -number : number;
            }
            return i;
        }

        /** Tells whether literal nodes match at {@code index}, without recording a failure. */
        boolean startsWith(Node[] literals, int index) {
            probing++;
            try {
                return sequence(literals, index) >= 0;
            } finally {
                probing--;
            }
        }

        int fail(int index, String expected) {
            if (probing == 0 && index >= failedAt) {
                failedAt = index;
                this.expected = expected;
            }
            return -1;
        }

        /**
         * Reports text left after a match that ended at {@code end}. If something failed beyond that point, such as one
         * more element of a list, that failure is the one to report.
         */
        IllegalArgumentException mismatchAfter(int end, String expectedEnd) {
            return failedAt > end ? mismatch() : Scanner.mismatch(input, end, expectedEnd);
        }

        IllegalArgumentException mismatch() {
            return Scanner.mismatch(input, Math.max(failedAt, 0), requireNonNull(expected));
        }
    }

    /** One step of a template. */
    private abstract static class Node {

        /** Matches at {@code index}, and returns where the match ends, or -1. */
        abstract int match(Run run, int index);

        boolean literal() {
            return false;
        }

        boolean captures() {
            return false;
        }
    }

    /**
     * A run of literal steps: text, spaces and line breaks. It is matched at once when the input has it as the template
     * does, with single spaces and bare line feeds, and step by step otherwise.
     */
    private static final class Literal extends Node {

        private final Node[] parts;
        private final char[] exact;
        private final boolean endsWithBlank;

        Literal(Node[] parts) {
            this.parts = parts;
            var text = new StringBuilder();
            for (var part : parts) {
                if (part instanceof Text value) {
                    text.append(value.value);
                } else {
                    text.append(part instanceof Blank ? ' ' : '\n');
                }
            }
            this.exact = text.toString().toCharArray();
            this.endsWithBlank = parts[parts.length - 1] instanceof Blank;
        }

        @Override
        int match(Run run, int index) {
            var end = index;
            for (var part : parts) {
                end = part.match(run, end);
                if (end < 0) {
                    return -1;
                }
            }
            return end;
        }

        @Override
        boolean literal() {
            return true;
        }
    }

    private static final class Text extends Node {

        private final char[] value;
        private final String expectation;

        Text(String value) {
            this.value = value.toCharArray();
            this.expectation = "\"" + value + "\"";
        }

        @Override
        int match(Run run, int index) {
            return run.input.startsWith(value, index) ? index + value.length : run.fail(index, expectation);
        }

        @Override
        boolean literal() {
            return true;
        }
    }

    private static final class Blank extends Node {

        @Override
        int match(Run run, int index) {
            var end = run.input.blanks(index);
            return end > index ? end : run.fail(index, "a space");
        }

        @Override
        boolean literal() {
            return true;
        }
    }

    private static final class Break extends Node {

        @Override
        int match(Run run, int index) {
            var input = run.input;
            var end = input.has(index) && input.at(index) == '\r' ? index + 1 : index;
            return input.has(end) && input.at(end) == '\n' ? end + 1 : run.fail(index, "a line break");
        }

        @Override
        boolean literal() {
            return true;
        }
    }

    /** A hole for a single value. */
    private abstract static class Hole extends Node {

        private final boolean capture;
        private final String expectation;

        Hole(boolean capture, String expectation) {
            this.capture = capture;
            this.expectation = expectation;
        }

        /** Returns where the value that starts at {@code index} ends, or -1. */
        abstract int end(Input input, Run run, int index);

        @Override
        final int match(Run run, int index) {
            var end = end(run.input, run, index);
            if (end < 0) {
                return run.fail(index, expectation);
            }
            if (capture) {
                run.tape.add(index, end, SINGLE);
            }
            return end;
        }

        @Override
        final boolean captures() {
            return capture;
        }

        static int sign(Input input, int index) {
            return input.has(index) && (input.at(index) == '-' || input.at(index) == '+') ? index + 1 : index;
        }
    }

    private static final class IntegerHole extends Hole {

        IntegerHole(boolean capture) {
            super(capture, "an integer");
        }

        @Override
        int end(Input input, Run run, int index) {
            var start = sign(input, index);
            var end = input.digits(start);
            return end > start ? end : -1;
        }
    }

    private static final class DecimalHole extends Hole {

        DecimalHole(boolean capture) {
            super(capture, "a number");
        }

        @Override
        int end(Input input, Run run, int index) {
            var start = sign(input, index);
            var end = input.digits(start);
            var digits = end > start;
            // A dot is part of the number only if a digit follows it: "3." is the number 3, then a dot.
            if (input.has(end) && input.at(end) == '.') {
                var fraction = input.digits(end + 1);
                if (fraction > end + 1) {
                    digits = true;
                    end = fraction;
                }
            }
            return digits ? exponent(input, end) : -1;
        }

        private static int exponent(Input input, int index) {
            if (input.has(index) && (input.at(index) == 'e' || input.at(index) == 'E')) {
                var start = sign(input, index + 1);
                var end = input.digits(start);
                return end > start ? end : index;
            }
            return index;
        }
    }

    private static final class CodePointHole extends Hole {

        CodePointHole(boolean capture) {
            super(capture, "a character");
        }

        @Override
        int end(Input input, Run run, int index) {
            if (!input.has(index) || isBreak(input.at(index))) {
                return -1;
            }
            var pair = Character.isHighSurrogate(input.at(index))
                    && input.has(index + 1)
                    && Character.isLowSurrogate(input.at(index + 1));
            return index + (pair ? 2 : 1);
        }
    }

    private static final class WordHole extends Hole {

        /** The ASCII characters of a word. */
        private static final boolean[] WORD = new boolean[ASCII];

        static {
            for (var c = 0; c < ASCII; c++) {
                WORD[c] = c == '_' || Character.isLetterOrDigit(c);
            }
        }

        WordHole(boolean capture) {
            super(capture, "a word");
        }

        @Override
        int end(Input input, Run run, int index) {
            var end = input.span(index, WORD);
            // Only a character beyond ASCII is left to look at.
            while (input.has(end) && input.at(end) >= ASCII) {
                var c = input.at(end);
                if (Character.isLetterOrDigit(c)) {
                    end++;
                } else if (Character.isHighSurrogate(c)
                        && input.has(end + 1)
                        && Character.isLetterOrDigit(Character.toCodePoint(c, input.at(end + 1)))) {
                    end += 2;
                } else {
                    break;
                }
                end = input.span(end, WORD);
            }
            return end > index ? end : -1;
        }
    }

    private static final class FixedHole extends Hole {

        private final int width;

        FixedHole(boolean capture, int width) {
            super(capture, width + " characters");
            this.width = width;
        }

        @Override
        int end(Input input, Run run, int index) {
            if (!input.has(index + width - 1)) {
                return -1;
            }
            for (var i = 0; i < width; i++) {
                if (isBreak(input.at(index + i))) {
                    return -1;
                }
            }
            return index + width;
        }
    }

    private static final class StringHole extends Hole {

        /** The literal texts that may follow this hole: it ends before the first place where one of them is. */
        private List<Node[]> stops = List.of();

        /**
         * The ASCII characters that are surely part of the text: all but line breaks and those that a text of
         * {@link #stops} starts with.
         */
        private final boolean[] plain = new boolean[ASCII];

        /** The characters beyond ASCII that a text of {@link #stops} starts with. */
        private String otherEnds = "";

        StringHole(boolean capture) {
            super(capture, "text");
            Arrays.fill(plain, true);
            plain['\n'] = false;
            plain['\r'] = false;
        }

        void stops(List<Node[]> stops) {
            var others = new StringBuilder();
            for (var stop : stops) {
                if (stop[0] instanceof Blank) {
                    plain[' '] = false;
                    plain['\t'] = false;
                } else if (stop[0] instanceof Text text && text.value[0] < ASCII) {
                    plain[text.value[0]] = false;
                } else if (stop[0] instanceof Text text) {
                    others.append(text.value[0]);
                }
            }
            this.otherEnds = others.toString();
            this.stops = stops.stream().map(Compiler::merge).toList();
        }

        @Override
        int end(Input input, Run run, int index) {
            var end = input.span(index, plain);
            while (input.has(end)) {
                var c = input.at(end);
                var mayEnd = c < ASCII || otherEnds.indexOf(c) >= 0;
                if (isBreak(c) || (mayEnd && stopsAt(run, end))) {
                    break;
                }
                end = input.span(end + 1, plain);
            }
            return end;
        }

        private boolean stopsAt(Run run, int index) {
            for (var stop : stops) {
                if (run.startsWith(stop, index)) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final class ListHole extends Node {

        private Node[] element;
        private Node[] separator;
        private final boolean capture;
        private final int arity;

        ListHole(Node[] element, Node[] separator, boolean capture) {
            this.element = element;
            this.separator = separator;
            this.capture = capture;
            this.arity = countValues(element);
        }

        @Override
        int match(Run run, int index) {
            var tape = run.tape;
            var entry = capture ? tape.add(0, 0, arity) : -1;
            var count = 0;
            var end = index;
            while (true) {
                var mark = tape.size;
                var next = count == 0 ? end : run.sequence(separator, end);
                if (next >= 0) {
                    next = run.sequence(element, next);
                }
                // An element that takes no character after the first one would repeat forever.
                if (next < 0 || (count > 0 && next == end)) {
                    tape.size = mark;
                    break;
                }
                count++;
                end = next;
            }
            if (capture) {
                tape.start[entry] = tape.size;
                tape.count[entry] = count;
            }
            return end;
        }

        @Override
        boolean captures() {
            return capture;
        }
    }

    /** Turns a template into nodes. */
    private static final class Compiler {

        private final String template;
        private int position;

        Compiler(String template) {
            this.template = template;
        }

        /**
         * Reads nodes up to the end of the template or, in a list, up to the bar or the closing bracket, which is left
         * unread.
         */
        Node[] sequence(boolean inList, boolean capture) {
            var nodes = new ArrayList<Node>();
            var text = new StringBuilder();
            while (position < template.length()) {
                var c = template.charAt(position);
                if (inList && (c == '|' || c == ']')) {
                    break;
                }
                var special = c == '%' || isBlank(c) || isBreak(c);
                if (!special) {
                    text.append(c);
                    position++;
                } else if (c != '%' || !escape(text)) {
                    flush(text, nodes);
                    nodes.add(c == '%' ? hole(capture) : whitespace(c));
                }
            }
            flush(text, nodes);
            return nodes.toArray(Node[]::new);
        }

        private static void flush(StringBuilder text, List<Node> nodes) {
            if (!text.isEmpty()) {
                nodes.add(new Text(text.toString()));
                text.setLength(0);
            }
        }

        /** Reads an escaped character, such as the two percent signs that stand for one, if there is one. */
        private boolean escape(StringBuilder text) {
            var next = position + 1 < template.length() ? template.charAt(position + 1) : '\0';
            if (next == '%' || next == '|' || next == ']') {
                text.append(next);
                position += 2;
                return true;
            }
            return false;
        }

        private Node whitespace(char first) {
            if (isBreak(first)) {
                position += first == '\r' && template.startsWith("\n", position + 1) ? 2 : 1;
                return new Break();
            }
            while (position < template.length() && isBlank(template.charAt(position))) {
                position++;
            }
            return new Blank();
        }

        /** Reads a hole, from its percent sign. */
        private Node hole(boolean capture) {
            var start = position++;
            var captured = capture && !template.startsWith("*", position);
            if (!captured && capture) {
                position++;
            }
            var width = width();
            if (position == template.length()) {
                throw malformed("Unfinished hole", start);
            }
            var type = template.charAt(position++);
            if (type == 's') {
                return text(captured, width, start);
            }
            if (width >= 0) {
                throw malformed("Only %s takes a width, unlike the hole", start);
            }
            return switch (type) {
                case 'd', 'i' -> new IntegerHole(captured);
                case 'f' -> new DecimalHole(captured);
                case 'c' -> new CodePointHole(captured);
                case 'w' -> new WordHole(captured);
                case '[' -> list(captured, start);
                default -> throw malformed("Unknown hole", start);
            };
        }

        private Node text(boolean captured, int width, int start) {
            if (width == 0) {
                throw malformed("A width that is not positive, in the hole", start);
            }
            return width > 0 ? new FixedHole(captured, width) : new StringHole(captured);
        }

        /** Reads the width of a hole, and returns it, or -1 if it has none. */
        private int width() {
            var width = -1;
            while (position < template.length()
                    && template.charAt(position) >= '0'
                    && template.charAt(position) <= '9') {
                width = Math.addExact(Math.multiplyExact(Math.max(width, 0), RADIX), template.charAt(position) - '0');
                position++;
            }
            return width;
        }

        private ListHole list(boolean capture, int start) {
            var element = sequence(true, capture);
            if (element.length == 0) {
                throw malformed("A list without an element", start);
            }
            Node[] separator = {};
            if (template.startsWith("|", position)) {
                position++;
                var separatorStart = position;
                separator = sequence(true, false);
                for (var node : separator) {
                    if (!node.literal()) {
                        throw malformed("A hole in the separator of a list", separatorStart);
                    }
                }
            }
            if (!template.startsWith("]", position)) {
                throw malformed("A list without its closing bracket", start);
            }
            position++;
            return new ListHole(element, separator, capture);
        }

        /**
         * Gives each {@code %s} hole of a sequence the literal texts that end it. A hole at the end of the sequence
         * ends at whatever may follow the sequence: {@code follow}, or the end of the line if {@code atEnd}.
         */
        void resolveStops(Node[] nodes, List<Node[]> follow, boolean atEnd) {
            for (var i = 0; i < nodes.length; i++) {
                var after = literalsFrom(nodes, i + 1);
                var last = i + 1 == nodes.length;
                if (nodes[i] instanceof StringHole hole) {
                    hole.stops(stops(after, last, follow));
                    if (hole.stops.isEmpty() && !(last && atEnd)) {
                        throw new IllegalArgumentException(
                                "A %s hole must be followed by literal text, or end the template: " + template);
                    }
                } else if (nodes[i] instanceof ListHole list) {
                    var afterElement = new ArrayList<Node[]>(stops(after, last, follow));
                    if (list.separator.length > 0) {
                        afterElement.add(list.separator);
                    }
                    // Without a separator or text after the list, nothing tells where a %s that ends an element
                    // ends itself: the next element follows it directly.
                    resolveStops(list.element, List.copyOf(afterElement), false);
                }
            }
        }

        /** Gathers each run of literal nodes into one node, in a sequence and in the lists it has. */
        static Node[] merge(Node[] nodes) {
            var merged = new ArrayList<Node>();
            var i = 0;
            while (i < nodes.length) {
                var literals = literalsFrom(nodes, i);
                if (literals.length > 0) {
                    merged.add(new Literal(literals));
                    i += literals.length;
                } else {
                    if (nodes[i] instanceof ListHole list) {
                        list.element = merge(list.element);
                        list.separator = merge(list.separator);
                    }
                    merged.add(nodes[i++]);
                }
            }
            return merged.toArray(Node[]::new);
        }

        private static List<Node[]> stops(Node[] after, boolean last, List<Node[]> follow) {
            if (after.length > 0) {
                return List.<Node[]>of(after);
            }
            return last ? follow : List.of();
        }

        private static Node[] literalsFrom(Node[] nodes, int from) {
            var to = from;
            while (to < nodes.length && nodes[to].literal()) {
                to++;
            }
            return Arrays.copyOfRange(nodes, from, to);
        }

        private IllegalArgumentException malformed(String problem, int index) {
            return new IllegalArgumentException(problem + " at index " + index + " of the template: " + template);
        }
    }

    /**
     * The characters to match, seen through a window that starts where the match in progress does: index 0 is the first
     * character that has not been consumed.
     *
     * <p>Whatever the characters come from, they go through a buffer, a chunk at a time, so that the matching code only
     * ever reads an array. The buffer holds the match in progress, and grows if that is larger than a chunk.
     */
    private static final class Input {

        private static final int CHUNK = 1 << 15;
        private static final int MIN_BUFFER = 16;

        private final @Nullable String text;
        private final @Nullable Readable in;

        /** The index in {@link #text} of the first character that is not in the buffer yet. */
        private int textNext;

        private boolean exhausted;
        private char[] buffer;
        private int head;
        private int tail;

        /** The position of the first character of the buffer, for characters that come from {@link #in}. */
        private long line = 1;

        private long column = 1;

        Input(String text) {
            this.text = text;
            this.in = null;
            this.buffer = new char[Math.min(text.length(), CHUNK)];
        }

        Input(Readable in) {
            this.text = null;
            this.in = in;
            this.buffer = new char[CHUNK];
        }

        /** Tells whether there is a character at {@code index}, reading more of the input if needed. */
        boolean has(int index) {
            return head + index < tail || load(index);
        }

        /** Returns the character at {@code index}, which {@link #has} must have reported. */
        char at(int index) {
            return buffer[head + index];
        }

        String text(int start, int end) {
            return new String(buffer, head + start, end - start);
        }

        /** Drops the first {@code count} characters of the window. */
        void consume(int count) {
            head += count;
        }

        /** Returns the index of the first character, from {@code index}, that is not an ASCII digit. */
        int digits(int index) {
            var end = index;
            while (true) {
                var chars = buffer;
                var limit = tail;
                var i = head + end;
                while (i < limit && chars[i] >= '0' && chars[i] <= '9') {
                    i++;
                }
                end = i - head;
                if (i < limit || !load(end)) {
                    return end;
                }
            }
        }

        /** Returns the index of the first character, from {@code index}, that is not a space or a tab. */
        int blanks(int index) {
            var end = index;
            while (true) {
                var chars = buffer;
                var limit = tail;
                var i = head + end;
                while (i < limit && isBlank(chars[i])) {
                    i++;
                }
                end = i - head;
                if (i < limit || !load(end)) {
                    return end;
                }
            }
        }

        /**
         * Returns the index of the first character, from {@code index}, that is beyond ASCII or that {@code table}
         * doesn't have.
         */
        int span(int index, boolean[] table) {
            var end = index;
            while (true) {
                var chars = buffer;
                var limit = tail;
                var i = head + end;
                while (i < limit && chars[i] < ASCII && table[chars[i]]) {
                    i++;
                }
                end = i - head;
                if (i < limit || !load(end)) {
                    return end;
                }
            }
        }

        boolean startsWith(char[] value, int index) {
            if (!has(index + value.length - 1)) {
                return false;
            }
            var chars = buffer;
            var from = head + index;
            for (var i = 0; i < value.length; i++) {
                if (chars[from + i] != value[i]) {
                    return false;
                }
            }
            return true;
        }

        /** Consumes the characters before the first {@code c}, and tells whether there is one. */
        boolean skipTo(char c) {
            while (true) {
                var chars = buffer;
                var limit = tail;
                var i = head;
                while (i < limit && chars[i] != c) {
                    i++;
                }
                head = i;
                if (i < limit) {
                    return true;
                }
                if (!load(0)) {
                    return false;
                }
            }
        }

        /** Consumes the characters before the first digit or sign, and tells whether there is one. */
        boolean skipToInteger() {
            while (true) {
                var chars = buffer;
                var limit = tail;
                var i = head;
                while (i < limit && (char) (chars[i] - '0') >= RADIX && chars[i] != '-' && chars[i] != '+') {
                    i++;
                }
                head = i;
                if (i < limit) {
                    return true;
                }
                if (!load(0)) {
                    return false;
                }
            }
        }

        private boolean load(int index) {
            while (head + index >= tail) {
                if (exhausted) {
                    return false;
                }
                fill();
            }
            return true;
        }

        private void fill() {
            if (head > 0) {
                if (in != null) {
                    advance(head);
                }
                System.arraycopy(buffer, head, buffer, 0, tail - head);
                tail -= head;
                head = 0;
            }
            if (tail == buffer.length) {
                buffer = Arrays.copyOf(buffer, Math.max(buffer.length * 2, MIN_BUFFER));
            }
            if (text != null) {
                var count = Math.min(buffer.length - tail, text.length() - textNext);
                text.getChars(textNext, textNext + count, buffer, tail);
                textNext += count;
                tail += count;
                exhausted = count == 0;
            } else {
                read(requireNonNull(in));
            }
        }

        private void read(Readable in) {
            try {
                var count = in.read(CharBuffer.wrap(buffer, tail, buffer.length - tail));
                if (count < 0) {
                    exhausted = true;
                } else {
                    tail += count;
                }
            } catch (IOException e) {
                throw new ReadFailure(e);
            }
        }

        /** Moves {@link #line} and {@link #column} past the first {@code count} characters of the buffer. */
        private void advance(int count) {
            for (var i = 0; i < count; i++) {
                if (buffer[i] == '\n') {
                    line++;
                    column = 1;
                } else {
                    column++;
                }
            }
        }

        /** Describes the position of {@code index} in the whole input, for a message. */
        String where(int index) {
            var atLine = line;
            var atColumn = column;
            if (text != null) {
                // Counted in the text itself, so that nothing is counted while all goes well.
                var position = textNext - (tail - head) + index;
                var lineStart = 0;
                for (var i = text.indexOf('\n'); i >= 0 && i < position; i = text.indexOf('\n', i + 1)) {
                    atLine++;
                    lineStart = i + 1;
                }
                atColumn = (long) position - lineStart + 1;
            } else {
                for (var i = 0; i < head + index; i++) {
                    if (buffer[i] == '\n') {
                        atLine++;
                        atColumn = 1;
                    } else {
                        atColumn++;
                    }
                }
            }
            return "line " + atLine + ", column " + atColumn;
        }
    }

    /** A failure to read the input, on its way out of the matching code. */
    private static final class ReadFailure extends UncheckedIOException {

        private static final long serialVersionUID = 1L;

        ReadFailure(IOException cause) {
            super(cause);
        }
    }
}
