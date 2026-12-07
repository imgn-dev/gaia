package be.imgn.gaia.core.base;

import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import be.imgn.gaia.core.base.Scanner.Values;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.atomic.AtomicReference;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.assertj.core.api.ListAssert;
import org.assertj.core.api.ObjectAssert;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ScannerTest {

    private static final Scanner SENSORS = Scanner.compile("Sensor at x=%d, y=%d: closest beacon is at x=%d, y=%d");

    // assertThat cannot tell which of its overloads a value is for, when its type comes from a lambda.
    private static <T> ObjectAssert<T> assertRead(T actual) {
        return assertThat(actual);
    }

    private static <E> ListAssert<E> assertList(List<E> actual) {
        return assertThat(actual);
    }

    private static Sensor sensor(Values v) {
        return new Sensor(v.nextInt(), v.nextInt(), v.nextInt(), v.nextInt());
    }

    private static String pair(Values values) {
        return values.nextString() + values.nextString();
    }

    enum Direction {
        LEFT,
        RIGHT
    }

    enum Operation {
        ADD,
        AND
    }

    record Sensor(int x, int y, int beaconX, int beaconY) {}

    record Range(long start, long end) {}

    record Rotation(Direction direction, int distance) {}

    record Draw(int count, String color) {}

    record Game(int id, List<List<Draw>> rounds) {}

    record Machine(int ax, int ay, int bx, int by, long px, long py) {}

    sealed interface Instruction {}

    record Copy(String from, String to) implements Instruction {}

    record Jump(String register, int offset) implements Instruction {}

    @Nested
    class Holes {

        @Test
        void readsIntegers() {
            assertThat(Scanner.compile("%d").map("42", Values::nextInt)).isEqualTo(42);
            assertThat(Scanner.compile("%i").map("-42", Values::nextInt)).isEqualTo(-42);
            assertList(Scanner.compile("X%d, Y%d").map("X+94, Y-34", v -> List.of(v.nextInt(), v.nextInt())))
                    .containsExactly(94, -34);
            assertRead(Scanner.compile("%d-%d").map("3-5", v -> new Range(v.nextLong(), v.nextLong())))
                    .isEqualTo(new Range(3, 5));
            assertThat(Scanner.compile("%d").map("007", Values::nextInt)).isEqualTo(7);
        }

        @Test
        void readsAnIntegerAsTheTypeThatIsAskedFor() {
            var scanner = Scanner.compile("%d");

            assertThat(scanner.map("2147483647", Values::nextInt)).isEqualTo(Integer.MAX_VALUE);
            assertThat(scanner.map("-2147483648", Values::nextInt)).isEqualTo(Integer.MIN_VALUE);
            assertThat(scanner.map("2147483648", Values::nextLong)).isEqualTo(2147483648L);
            assertThat(scanner.map("9223372036854775807", Values::nextLong)).isEqualTo(Long.MAX_VALUE);
            assertThat(scanner.map("-9223372036854775808", Values::nextLong)).isEqualTo(Long.MIN_VALUE);
            assertThat(scanner.map("12", Values::nextDouble)).isEqualTo(12.0);
            assertThat(scanner.map("+12", Values::nextString)).isEqualTo("+12");
        }

        @Test
        void rejectsAnIntegerThatDoesNotFit() {
            var scanner = Scanner.compile("%d");

            assertThatExceptionOfType(ArithmeticException.class)
                    .isThrownBy(() -> scanner.map("2147483648", Values::nextInt))
                    .withMessage("The value doesn't fit in an int: 2147483648");
            assertThatExceptionOfType(ArithmeticException.class)
                    .isThrownBy(() -> scanner.map("-2147483649", Values::nextInt));
            assertThatExceptionOfType(ArithmeticException.class)
                    .isThrownBy(() -> scanner.map("9223372036854775808", Values::nextLong))
                    .withMessage("The value doesn't fit in a long: 9223372036854775808");
            assertThatExceptionOfType(ArithmeticException.class)
                    .isThrownBy(() -> scanner.map("-9223372036854775809", Values::nextLong));
            assertThatExceptionOfType(ArithmeticException.class)
                    .isThrownBy(() -> scanner.map("99999999999999999999999", Values::nextLong));
        }

        @Test
        void readsDecimalNumbers() {
            var scanner = Scanner.compile("%f");

            assertThat(scanner.map("3.25", Values::nextDouble)).isEqualTo(3.25);
            assertThat(scanner.map("-3", Values::nextDouble)).isEqualTo(-3.0);
            assertThat(scanner.map(".5", Values::nextDouble)).isEqualTo(0.5);
            assertThat(scanner.tryMap("5.", Values::nextDouble)).isEmpty();
            assertThat(scanner.map("1.5e3", Values::nextDouble)).isEqualTo(1500.0);
            assertThat(scanner.map("2E-2", Values::nextDouble)).isEqualTo(0.02);
            assertThat(Scanner.compile("%fe").map("2e", Values::nextDouble)).isEqualTo(2.0);
            assertThat(Scanner.compile("%f.").map("2.", Values::nextString)).isEqualTo("2");
            assertThat(scanner.tryMap(".", Values::nextDouble)).isEmpty();
            assertThat(scanner.tryMap("-", Values::nextDouble)).isEmpty();
        }

        @Test
        void readsCharacters() {
            assertRead(Scanner.compile("%c%d").map("L68", v -> v.nextChar() + ":" + v.nextInt()))
                    .isEqualTo("L:68");
            assertThat(Scanner.compile("%c").map("😀", Values::nextCodePoint)).isEqualTo(0x1F600);
            assertRead(Scanner.compile("%c%c").map("😀a", v -> v.nextString() + v.nextChar()))
                    .isEqualTo("😀a");
            assertThat(Scanner.compile("a%c").tryMap("a\n", Values::nextChar)).isEmpty();
            assertThatIllegalStateException()
                    .isThrownBy(() -> Scanner.compile("%c").map("😀", Values::nextChar))
                    .withMessage("The value is not one char: 😀");
            assertThatIllegalStateException()
                    .isThrownBy(() -> Scanner.compile("%w").map("ab", Values::nextCodePoint))
                    .withMessage("The value is not one code point: ab");
        }

        @Test
        void readsWords() {
            assertRead(Scanner.compile("%w, %w").map("DD, II", v -> v.nextString() + v.nextString()))
                    .isEqualTo("DDII");
            assertThat(Scanner.compile("%w").map("snake_case1", Values::nextString))
                    .isEqualTo("snake_case1");
            assertThat(Scanner.compile("%w").map("naïve", Values::nextString)).isEqualTo("naïve");
            assertThat(Scanner.compile("%w").map("𝒳𝒴", Values::nextString)).isEqualTo("𝒳𝒴");
            assertThat(Scanner.compile("%w").tryMap("a-b", Values::nextString)).isEmpty();
            assertThat(Scanner.compile("%w").tryMap("", Values::nextString)).isEmpty();
        }

        @Test
        void readsTextUpToTheLiteralThatFollows() {
            assertList(Scanner.compile("%s: %s").map("a: b: c", v -> List.of(v.nextString(), v.nextString())))
                    .containsExactly("a", "b: c");
            assertThat(Scanner.compile("[%s]").map("[.##.]", Values::nextString))
                    .isEqualTo(".##.");
            assertRead(Scanner.compile("%s to %s = %d")
                            .map(
                                    "New York to Los Angeles = 464",
                                    v -> v.nextString() + "|" + v.nextString() + "|" + v.nextInt()))
                    .isEqualTo("New York|Los Angeles|464");
            assertRead(Scanner.compile("%s=%s").map("=", v -> v.nextString() + "|" + v.nextString()))
                    .isEqualTo("|");
            assertThat(Scanner.compile("mask = %s").map("mask = 1X0", Values::nextString))
                    .isEqualTo("1X0");
        }

        @Test
        void doesNotRetryALongerText() {
            assertThat(Scanner.compile("%s: %d").tryMap("a: b: 3", Values::nextString))
                    .isEmpty();
        }

        @Test
        void keepsTextOnOneLine() {
            assertList(Scanner.compile("%s\n%s").map("a b\r\nc", v -> List.of(v.nextString(), v.nextString())))
                    .containsExactly("a b", "c");
            assertThat(Scanner.compile("%s;").tryMap("a\nb;", Values::nextString))
                    .isEmpty();
            assertThat(Scanner.compile("name: %s").mapAll("name: a\nname: b c\n", Values::nextString))
                    .containsExactly("a", "b c");
        }

        @Test
        void readsAFixedNumberOfCharacters() {
            assertList(Scanner.compile("%3s%2s").map("abcde", v -> List.of(v.nextString(), v.nextString())))
                    .containsExactly("abc", "de");
            assertList(Scanner.compile("%3s|%3s").map("[N]|   ", v -> List.of(v.nextString(), v.nextString())))
                    .containsExactly("[N]", "   ");
            assertThat(Scanner.compile("%3s").tryMap("ab", Values::nextString)).isEmpty();
            assertThat(Scanner.compile("%3s").tryMap("ab\nc", Values::nextString))
                    .isEmpty();
            assertThat(Scanner.compile("%12s").map("abcdefghijkl", Values::nextString))
                    .isEqualTo("abcdefghijkl");
        }

        @Test
        void skipsAHoleWithAStar() {
            var valve = Scanner.compile("Valve %w has flow rate=%d; %*w %*w to %*w %[%w|, ]");

            assertRead(valve.map(
                            "Valve AA has flow rate=0; tunnels lead to valves DD, II, BB",
                            v -> v.nextString() + v.nextInt() + v.nextStrings()))
                    .isEqualTo("AA0[DD, II, BB]");
            assertRead(valve.map(
                            "Valve HH has flow rate=22; tunnel leads to valve GG",
                            v -> v.nextString() + v.nextInt() + v.nextStrings()))
                    .isEqualTo("HH22[GG]");
            assertThat(Scanner.compile("%*d %*f %*c %*s|%*2s%d").map("1 2.5 x y z|ab7", Values::nextInt))
                    .isEqualTo(7);
            assertThat(Scanner.compile("%*[%d|,];%d").map("1,2,3;4", Values::nextInt))
                    .isEqualTo(4);
        }

        @Test
        void readsEnumConstantsByNameOrByFirstLetter() {
            assertRead(Scanner.compile("%c%d").map("L68", v -> new Rotation(v.nextEnum(Direction.class), v.nextInt())))
                    .isEqualTo(new Rotation(Direction.LEFT, 68));
            assertRead(Scanner.compile("%w").map("right", v -> v.nextEnum(Direction.class)))
                    .isEqualTo(Direction.RIGHT);
            assertRead(Scanner.compile("%w").map("r", v -> v.nextEnum(Direction.class)))
                    .isEqualTo(Direction.RIGHT);
            assertRead(Scanner.compile("%w").map("AND", v -> v.nextEnum(Operation.class)))
                    .isEqualTo(Operation.AND);
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%w").map("up", v -> v.nextEnum(Direction.class)))
                    .withMessage("No constant of " + Direction.class.getName() + " for: up");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%c").map("A", v -> v.nextEnum(Operation.class)))
                    .withMessage("Several constants of " + Operation.class.getName() + " for: A");
        }

        @Test
        void matchesEscapedCharactersLiterally() {
            assertThat(Scanner.compile("%d%%").map("50%", Values::nextInt)).isEqualTo(50);
            assertRead(Scanner.compile("%d|%d").map("47|53", v -> v.nextInt() + v.nextInt()))
                    .isEqualTo(100);
            assertRead(Scanner.compile("%d%|%d]").map("47|53]", v -> v.nextInt() + v.nextInt()))
                    .isEqualTo(100);
            assertList(Scanner.compile("%[[%d%|%d%]|,]")
                            .map("[1|2],[3|4]", v -> v.nextList(e -> e.nextInt() * e.nextInt())))
                    .containsExactly(2, 12);
        }
    }

    @Nested
    class Whitespace {

        @Test
        void matchesAnyRunOfSpacesAndTabsForOne() {
            assertRead(Scanner.compile("%d %d").map("3   4", v -> v.nextInt() + v.nextInt()))
                    .isEqualTo(7);
            assertRead(Scanner.compile("%d   %d").map("3 4", v -> v.nextInt() + v.nextInt()))
                    .isEqualTo(7);
            assertRead(Scanner.compile("%d %d").map("3\t 4", v -> v.nextInt() + v.nextInt()))
                    .isEqualTo(7);
            assertRead(Scanner.compile("Card %d: %d").map("Card   1:  41", v -> v.nextInt() + v.nextInt()))
                    .isEqualTo(42);
        }

        @Test
        void requiresAtLeastOneSpace() {
            assertThat(Scanner.compile("%d %d").tryMap("3-4", Values::nextInt)).isEmpty();
            assertThat(Scanner.compile("a b").tryMap("ab", v -> "")).isEmpty();
            assertThat(Scanner.compile("a b").tryMap("a\nb", v -> "")).isEmpty();
        }

        @Test
        void matchesEitherLineBreakForOne() {
            var scanner = Scanner.compile("a=%d\nb=%d");

            assertRead(scanner.map("a=1\nb=2", v -> v.nextInt() + v.nextInt())).isEqualTo(3);
            assertRead(scanner.map("a=1\r\nb=2", v -> v.nextInt() + v.nextInt()))
                    .isEqualTo(3);
            assertRead(Scanner.compile("a=%d\r\nb=%d").map("a=1\nb=2", v -> v.nextInt() + v.nextInt()))
                    .isEqualTo(3);
            assertThat(scanner.tryMap("a=1 b=2", Values::nextInt)).isEmpty();
        }

        @Test
        void ignoresLineBreaksAtTheEndOfTheTemplate() {
            var scanner = Scanner.compile("""
                    a=%d
                    b=%d
                    """);

            assertRead(scanner.map("a=1\nb=2", v -> v.nextInt() + v.nextInt())).isEqualTo(3);
            assertThat(scanner).hasToString("a=%d\nb=%d\n");
        }

        @Test
        void matchesOtherTextExactly() {
            assertThat(Scanner.compile("x=%d").tryMap("X=1", Values::nextInt)).isEmpty();
            assertThat(Scanner.compile("x=%d").tryMap("x= 1", Values::nextInt)).isEmpty();
            assertRead(Scanner.compile("no holes").map("no holes", v -> "ok")).isEqualTo("ok");
        }
    }

    @Nested
    class Lists {

        @Test
        void readsAListOfSingleValues() {
            assertRead(Scanner.compile("%d: %[%d| ]").map("190: 10 19", v -> v.nextLong() + ":" + v.nextLongs().length))
                    .isEqualTo("190:2");
            assertThat(Scanner.compile("%[%d|,]").map("75,47,-61", Values::nextInts))
                    .containsExactly(75, 47, -61);
            assertThat(Scanner.compile("%[%d|,]").map("75,4000000000", Values::nextLongs))
                    .containsExactly(75L, 4000000000L);
            assertRead(Scanner.compile("%w: %[%w| ]").map("aaa: you hhh", v -> v.nextString() + v.nextStrings()))
                    .isEqualTo("aaa[you, hhh]");
            assertThat(Scanner.compile("%[%s|, ]").map("a b, c, d e", Values::nextStrings))
                    .containsExactly("a b", "c", "d e");
        }

        @Test
        void readsAListWithoutSeparator() {
            assertThat(Scanner.compile("%[%c]").map("<^>v", Values::nextStrings))
                    .containsExactly("<", "^", ">", "v");
            assertList(Scanner.compile("%[%c%d]").map("L68R48", v -> v.nextList(e -> e.nextChar() + "" + e.nextInt())))
                    .containsExactly("L68", "R48");
        }

        @Test
        void readsAnEmptyList() {
            assertThat(Scanner.compile("Program: %[%d|,]").map("Program: ", Values::nextInts))
                    .isEmpty();
            assertThat(Scanner.compile("(%[%d|,])").map("()", Values::nextStrings))
                    .isEmpty();
            assertList(Scanner.compile("(%[%d %w|,])").map("()", v -> v.nextList(e -> e.nextInt())))
                    .isEmpty();
        }

        @Test
        void endsAListBeforeASeparatorThatNoElementFollows() {
            var card = Scanner.compile("Card %d: %[%d| ] | %[%d| ]");

            assertRead(card.map(
                            "Card   1: 41 48 83 | 83 86  6 31",
                            v -> v.nextInt() + ":" + List.of(v.nextInts().length, v.nextInts().length)))
                    .isEqualTo("1:[3, 4]");
            assertThat(Scanner.compile("%[%d|,],x").map("1,2,x", Values::nextInts))
                    .containsExactly(1, 2);
        }

        @Test
        void readsAListOfRecords() {
            assertList(Scanner.compile("%[%d-%d|,]")
                            .map("11-22,95-115", v -> v.nextList(r -> new Range(r.nextLong(), r.nextLong()))))
                    .containsExactly(new Range(11, 22), new Range(95, 115));
        }

        @Test
        void readsNestedLists() {
            var game = Scanner.compile("Game %d: %[%[%d %w|, ]|; ]");

            assertRead(game.map(
                            "Game 1: 3 blue, 4 red; 1 red, 2 green, 6 blue; 2 green",
                            v -> new Game(
                                    v.nextInt(),
                                    v.nextList(round ->
                                            round.nextList(draw -> new Draw(draw.nextInt(), draw.nextString()))))))
                    .isEqualTo(new Game(
                            1,
                            List.of(
                                    List.of(new Draw(3, "blue"), new Draw(4, "red")),
                                    List.of(new Draw(1, "red"), new Draw(2, "green"), new Draw(6, "blue")),
                                    List.of(new Draw(2, "green")))));
        }

        @Test
        void readsAListOfLists() {
            var machine = Scanner.compile("[%s] %[(%[%d|,])| ] {%[%d|,]}");

            var read = machine.map(
                    "[.##.] (3) (1,3) (2) (0,1) {3,5,4,7}",
                    v -> List.of(v.nextString(), v.nextList(Values::nextInts), v.nextLongs()));

            assertThat(read.get(0)).isEqualTo(".##.");
            assertThat(read.get(1))
                    .asInstanceOf(InstanceOfAssertFactories.list(int[].class))
                    .containsExactly(new int[] {3}, new int[] {1, 3}, new int[] {2}, new int[] {0, 1});
            assertThat(read.get(2)).isEqualTo(new long[] {3, 5, 4, 7});
        }

        @Test
        void readsListsSeparatedByLineBreaks() {
            var scanner = Scanner.compile("%[%d-%d|\n]\n\n%[%d|\n]");

            assertRead(scanner.map(
                            "3-5\n10-14\n\n1\n5\n8\n",
                            v -> v.nextList(r -> new Range(r.nextLong(), r.nextLong()))
                                            .size() + ":" + v.nextLongs().length))
                    .isEqualTo("2:3");
        }

        @Test
        void endsATextElementAtTheSeparatorOrAtWhatFollowsTheList() {
            assertRead(Scanner.compile("%[%s|, ] -> %w").map("a b, c -> d", v -> v.nextStrings() + v.nextString()))
                    .isEqualTo("[a b, c]d");
            assertRead(Scanner.compile("%[%s] -> %w").map("a b -> d", v -> v.nextStrings() + v.nextString()))
                    .isEqualTo("[a b]d");
            assertList(Scanner.compile("%[%[%s|,]|;]!").map("a,b;c!", v -> v.nextList(Values::nextStrings)))
                    .containsExactly(List.of("a", "b"), List.of("c"));
        }

        @Test
        void stopsAnElementThatTakesNoCharacter() {
            assertThat(Scanner.compile("%[%s|]x").map("x", Values::nextStrings)).containsExactly("");
            assertList(Scanner.compile("%[%[%d]]x").map("12x", v -> v.nextList(Values::nextInts)))
                    .hasSize(1);
        }

        @Test
        void tellsListsFromSingleValues() {
            assertThatIllegalStateException()
                    .isThrownBy(() -> Scanner.compile("%[%d|,]").map("1,2", Values::nextInt))
                    .withMessage("The next value is a list");
            assertThatIllegalStateException()
                    .isThrownBy(() -> Scanner.compile("%d").map("1", Values::nextInts))
                    .withMessage("The next value is not a list");
            assertThatIllegalStateException()
                    .isThrownBy(() -> Scanner.compile("%d").map("1", v -> v.nextList(Values::nextInt)))
                    .withMessage("The next value is not a list");
            assertThatIllegalStateException()
                    .isThrownBy(() -> Scanner.compile("%[%d-%d|,]").map("1-2", Values::nextInts))
                    .withMessage("The elements of the list are not single values: read it with nextList");
            assertThatIllegalStateException()
                    .isThrownBy(() -> Scanner.compile("%[(%[%d|,])|;]").map("();()", Values::nextInts))
                    .withMessage("The elements of the list are not single values: read it with nextList");
        }

        @Test
        void requiresEveryValueOfAnElementToBeRead() {
            assertThatIllegalStateException()
                    .isThrownBy(() -> Scanner.compile("%[%d-%d|,]").map("1-2", v -> v.nextList(Values::nextInt)))
                    .withMessage("An element of the list has 1 more value(s) than were read: "
                            + "skip a hole with a star, as in %*d");
            assertThatExceptionOfType(NoSuchElementException.class)
                    .isThrownBy(() ->
                            Scanner.compile("%[%d|,]").map("1,2", v -> v.nextList(e -> e.nextInt() + e.nextInt())));
        }
    }

    @Nested
    class ReadingValues {

        @Test
        void requiresEveryValueToBeRead() {
            assertThatIllegalStateException()
                    .isThrownBy(() -> Scanner.compile("%d,%d,%d").map("1,2,3", Values::nextInt))
                    .withMessage("The template has 2 more value(s) than were read: skip a hole with a star, as in %*d");
        }

        @Test
        void hasNoValueBeyondTheHoles() {
            assertThatExceptionOfType(NoSuchElementException.class)
                    .isThrownBy(() -> Scanner.compile("%d").map("1", v -> v.nextInt() + v.nextInt()))
                    .withMessage("No value is left: all the holes have been read");
            assertThatExceptionOfType(NoSuchElementException.class)
                    .isThrownBy(() -> Scanner.compile("a").map("a", Values::nextString));
        }

        @Test
        void areOnlyAvailableDuringTheCallOfTheMapper() {
            var kept = new AtomicReference<Values>();
            Scanner.compile("%d").map("1", v -> {
                kept.set(v);
                return v.nextInt();
            });

            assertThatIllegalStateException()
                    .isThrownBy(() -> requireNonNull(kept.get()).nextInt())
                    .withMessage("The values are only available during the call of the mapper");
        }

        @Test
        void rejectsTextThatIsNotANumber() {
            assertThatExceptionOfType(NumberFormatException.class)
                    .isThrownBy(() -> Scanner.compile("%w").map("abc", Values::nextInt))
                    .withMessage("Not an integer: abc");
            assertThatExceptionOfType(NumberFormatException.class)
                    .isThrownBy(() -> Scanner.compile("%c").map("-", Values::nextLong))
                    .withMessage("Not an integer: -");
            assertThatExceptionOfType(NumberFormatException.class)
                    .isThrownBy(() -> Scanner.compile("%w").map("abc", Values::nextDouble));
        }
    }

    @Nested
    class Map {

        @Test
        void readsOneMatch() {
            assertThat(SENSORS.map("Sensor at x=2, y=18: closest beacon is at x=-2, y=15", ScannerTest::sensor))
                    .isEqualTo(new Sensor(2, 18, -2, 15));
        }

        @Test
        void ignoresLineBreaksAroundTheMatch() {
            assertThat(Scanner.compile("%d").map("\n\r\n42\n\n", Values::nextInt))
                    .isEqualTo(42);
            assertThat(Scanner.compile("%d").tryMap("\n42\r\n", Values::nextInt))
                    .hasValue(42);
        }

        @Test
        void tellsWhereTheTextStopsFollowingTheTemplate() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> SENSORS.map("Sensor at x=2, y=a", ScannerTest::sensor))
                    .withMessage("Expected an integer at line 1, column 18");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("a=%d\nb=%d").map("\na=1\nc=2", Values::nextInt))
                    .withMessage("Expected \"b=\" at line 3, column 1");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%d %d").map("1,2", Values::nextInt))
                    .withMessage("Expected a space at line 1, column 2");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%d\n%d").map("1 2", Values::nextInt))
                    .withMessage("Expected a line break at line 1, column 2");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%w").map("-", Values::nextString))
                    .withMessage("Expected a word at line 1, column 1");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%f").map("x", Values::nextDouble))
                    .withMessage("Expected a number at line 1, column 1");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%2s").map("x", Values::nextString))
                    .withMessage("Expected 2 characters at line 1, column 1");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("a%c").map("a", Values::nextChar))
                    .withMessage("Expected a character at line 1, column 2");
        }

        @Test
        void tellsWhereTheTextGoesOnAfterTheMatch() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%d").map("1 2", Values::nextInt))
                    .withMessage("Expected the end of the text at line 1, column 2");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%d").map("1\n2", Values::nextInt))
                    .withMessage("Expected the end of the text at line 1, column 2");
        }

        @Test
        void tellsWhereAListStopped() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%d: %[%d| ]").map("190: 10 abc", Values::nextInt))
                    .withMessage("Expected an integer at line 1, column 9");
        }

        @Test
        void returnsNothingForTextThatDoesNotFollowTheTemplate() {
            var mask = Scanner.compile("mask = %s");
            var mem = Scanner.compile("mem[%d] = %d");

            var read = new ArrayList<String>();
            for (var line : List.of("mask = 1X0", "mem[8] = 11", "mem[7] = 101")) {
                read.add(mask.tryMap(line, v -> "mask " + v.nextString())
                        .or(() -> mem.tryMap(line, v -> "mem " + v.nextLong() + " " + v.nextLong()))
                        .orElseThrow());
            }

            assertThat(read).containsExactly("mask 1X0", "mem 8 11", "mem 7 101");
            assertThat(mem.tryMap("mem[8] = 11 ", Values::nextLong)).isEmpty();
            assertThat(mem.tryMap("mem[8] = 11\nmem[7] = 1", Values::nextLong)).isEmpty();
        }

        @Test
        void readsAnyCharSequence() {
            var buffer = CharBuffer.wrap("x=12;").position(2).limit(4);

            assertThat(Scanner.compile("%d").map(buffer, Values::nextInt)).isEqualTo(12);
            assertThat(buffer.position()).isEqualTo(2);
            assertThat(Scanner.compile("%d")
                            .map(
                                    (CharSequence) List.of('1', '2').stream()
                                            .map(String::valueOf)
                                            .reduce(new StringBuilder(), StringBuilder::append, StringBuilder::append),
                                    Values::nextInt))
                    .isEqualTo(12);
        }
    }

    @Nested
    class MapAll {

        @Test
        void readsOneMatchPerLine() {
            var input = """
                    Sensor at x=2, y=18: closest beacon is at x=-2, y=15
                    Sensor at x=9, y=16: closest beacon is at x=10, y=16
                    """;

            assertThat(SENSORS.mapAll(input, ScannerTest::sensor))
                    .containsExactly(new Sensor(2, 18, -2, 15), new Sensor(9, 16, 10, 16));
        }

        @Test
        void readsNothingFromAnEmptyInput() {
            assertThat(SENSORS.mapAll("", ScannerTest::sensor)).isEmpty();
            assertThat(SENSORS.mapAll("\n\r\n", ScannerTest::sensor)).isEmpty();
        }

        @Test
        void readsMatchesOfSeveralLinesAndSkipsEmptyLines() {
            var machine = Scanner.compile("""
                    Button A: X%d, Y%d
                    Button B: X%d, Y%d
                    Prize: X=%d, Y=%d""");
            var input = """
                    Button A: X+94, Y+34
                    Button B: X+22, Y+67
                    Prize: X=8400, Y=5400

                    Button A: X+26, Y+66
                    Button B: X+67, Y+21
                    Prize: X=10000000012748, Y=12176
                    """;

            assertThat(machine.mapAll(
                            input.replace("\n", "\r\n"),
                            v -> new Machine(
                                    v.nextInt(), v.nextInt(), v.nextInt(), v.nextInt(), v.nextLong(), v.nextLong())))
                    .containsExactly(
                            new Machine(94, 34, 22, 67, 8400, 5400),
                            new Machine(26, 66, 67, 21, 10000000012748L, 12176));
        }

        @Test
        void readsEachMatchWhenTheStreamReachesIt() {
            var input = "1\n2\nx\n";

            assertThat(Scanner.compile("%d").mapAll(input, Values::nextInt).limit(2))
                    .containsExactly(1, 2);
            assertThatIllegalArgumentException()
                    .isThrownBy(() ->
                            Scanner.compile("%d").mapAll(input, Values::nextInt).toList())
                    .withMessage("Expected an integer at line 3, column 1");
        }

        @Test
        void requiresEachMatchToEndItsLine() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%d")
                            .mapAll("1\n2 3\n", Values::nextInt)
                            .toList())
                    .withMessage("Expected the end of the line at line 2, column 2");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%[%d| ]")
                            .mapAll("1 2\n3 x\n", Values::nextInts)
                            .toList())
                    .withMessage("Expected an integer at line 2, column 3");
        }

        @Test
        void readsTheSectionsOfAnInput() {
            var sections = Splitter.on("\n\n").split("3-5\n10-14\n\n1\n5\n");

            assertThat(Scanner.compile("%d-%d").mapAll(sections.get(0), v -> new Range(v.nextLong(), v.nextLong())))
                    .containsExactly(new Range(3, 5), new Range(10, 14));
            assertThat(Scanner.compile("%d").mapAll(sections.get(1), Values::nextLong))
                    .containsExactly(1L, 5L);
        }

        @Test
        void readsATextLargerThanItsBuffer() {
            var lines = 50_000;
            var input = new StringBuilder();
            for (var i = 0; i < lines; i++) {
                input.append("Sensor at x=").append(i).append(",  y=").append(-i);
                input.append(": closest beacon is at x=")
                        .append(i * 7L)
                        .append(", y=0")
                        .append(i % 2 == 0 ? "\n" : "\r\n");
            }

            var sensors = Scanner.compile("Sensor at x=%d, y=%d: closest beacon is at x=%d, y=%d")
                    .mapAll(input, v -> new long[] {v.nextInt(), v.nextInt(), v.nextLong(), v.nextInt()})
                    .toList();

            assertThat(sensors).hasSize(lines);
            for (var i = 0; i < lines; i++) {
                assertThat(sensors.get(i)).containsExactly(i, -i, i * 7L, 0);
            }
        }

        @Test
        void readsAListLargerThanItsBuffer() {
            var numbers = new StringBuilder();
            for (var i = 0; i < 30_000; i++) {
                numbers.append(i).append(i % 3 == 0 ? ",  " : ", ");
            }

            var read = Scanner.compile("[%[%d|, ]]").map("[" + numbers + "30000]", Values::nextInts);

            assertThat(read).hasSize(30_001).startsWith(0, 1, 2).endsWith(29_999, 30_000);
        }

        @Test
        void tellsWhereALargeTextStopsFollowingTheTemplate() {
            var input = "12\n".repeat(40_000) + "1x\n";

            assertThatIllegalArgumentException()
                    .isThrownBy(() ->
                            Scanner.compile("%d").mapAll(input, Values::nextInt).toList())
                    .withMessage("Expected the end of the line at line 40001, column 2");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%d")
                            .mapAll(new StringReader(input), Values::nextInt)
                            .toList())
                    .withMessage("Expected the end of the line at line 40001, column 2");
        }

        @Test
        void readsABuffer() {
            assertThat(Scanner.compile("%d").mapAll(CharBuffer.wrap("1\n2"), Values::nextInt))
                    .containsExactly(1, 2);
        }
    }

    @Nested
    class FindAll {

        @Test
        void findsEveryMatchAndIgnoresTheRest() {
            var mul = Scanner.compile("mul(%d,%d)");

            assertThat(mul.findAll(
                            "xmul(2,4)&mul[3,7]!^don't()_mul(5,5)+mul(32,64](mul(11,8)undo()?mul(8,5))",
                            v -> v.nextInt() * v.nextInt()))
                    .containsExactly(8, 25, 88, 40);
        }

        @Test
        void findsAllTheIntegersOfAText() {
            assertThat(Scanner.compile("%d").findAll("Sensor at x=2, y=-18: beacon 7", Values::nextInt))
                    .containsExactly(2, -18, 7);
        }

        @Test
        void findsMatchesThatDoNotOverlap() {
            assertThat(Scanner.compile("%c%c").findAll("abcde", ScannerTest::pair))
                    .containsExactly("ab", "cd");
            assertThat(Scanner.compile("aa").findAll("aaaaa", v -> "x")).hasSize(2);
        }

        @Test
        void findsMatchesAcrossLines() {
            assertThat(Scanner.compile("%d\n%d").findAll("a 1\n2 b\n3\r\n4", v -> v.nextInt() + v.nextInt()))
                    .containsExactly(3, 7);
        }

        @Test
        void findsMatchesInATextLargerThanItsBuffer() {
            var text = ("noise x=" + "12 ".repeat(3) + "mul(3,4) ").repeat(5_000);

            assertThat(Scanner.compile("mul(%d,%d)").findAll(text, v -> v.nextInt() * v.nextInt()))
                    .hasSize(5_000)
                    .containsOnly(12);
            assertThat(Scanner.compile("%d").findAll(text, Values::nextInt)).hasSize(25_000);
            assertThat(Scanner.compile("%w=%d").findAll(text, v -> v.nextString() + v.nextInt()))
                    .hasSize(5_000)
                    .containsOnly("x12");
        }

        @Test
        void findsNothingWithoutAMatch() {
            assertThat(Scanner.compile("mul(%d)").findAll("mul(x) mul", Values::nextInt))
                    .isEmpty();
            assertThat(Scanner.compile("%d").findAll("", Values::nextInt)).isEmpty();
        }

        @Test
        void advancesPastAMatchOfNoCharacter() {
            assertThat(Scanner.compile("%s").findAll("ab\nc", Values::nextString))
                    .containsExactly("ab", "", "c");
            assertThat(Scanner.compile("%[%d]").findAll("a1", Values::nextStrings))
                    .containsExactly(List.of(), List.of("1"));
        }

        @Test
        void findsMatchesInABuffer() {
            assertThat(Scanner.compile("%d").findAll(CharBuffer.wrap("a1b2"), Values::nextInt))
                    .containsExactly(1, 2);
        }
    }

    @Nested
    class Readables {

        @Test
        void readsOneMatchFromAReader() throws IOException {
            assertRead(Scanner.compile("%d-%d")
                            .map(new StringReader("\n3-5\n"), v -> new Range(v.nextLong(), v.nextLong())))
                    .isEqualTo(new Range(3, 5));
        }

        @Test
        void readsMatchesFromAReaderAsTheStreamAdvances() {
            var reader = new CountingReader("1\n".repeat(100_000));
            var stream = Scanner.compile("%d").mapAll(reader, Values::nextInt);

            assertThat(stream.limit(3)).containsExactly(1, 1, 1);
            assertThat(reader.read).isLessThan(100_000);
        }

        @Test
        void readsMatchesLargerThanTheBuffer() {
            var numbers = "123456789 ".repeat(5_000).strip();
            var input = (numbers + "\n").repeat(3);

            assertThat(Scanner.compile("%[%d| ]").mapAll(new SlowReader(input), v -> v.nextInts().length))
                    .containsExactly(5_000, 5_000, 5_000);
        }

        @Test
        void readsFromAnyReadable() {
            var buffer = CharBuffer.wrap("7\n8");
            Readable readable = target -> buffer.read(target);

            assertThat(Scanner.compile("%d").mapAll(readable, Values::nextInt)).containsExactly(7, 8);
        }

        @Test
        void findsMatchesInAReader() {
            assertThat(Scanner.compile("mul(%d,%d)")
                            .findAll(new SlowReader("xmul(2,4)&mul[3,7]mul(5,5)"), v -> v.nextInt() * v.nextInt()))
                    .containsExactly(8, 25);
        }

        @Test
        void tellsWhereAReaderStopsFollowingTheTemplate() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%d,%d")
                            .mapAll(new SlowReader("1,2\n\n3,4\n5;6\n"), v -> v.nextInt() + v.nextInt())
                            .toList())
                    .withMessage("Expected \",\" at line 4, column 2");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%d").map(new StringReader("1\n\nx"), Values::nextInt))
                    .withMessage("Expected the end of the text at line 1, column 2");
        }

        @Test
        void copiesTextOutOfTheBuffer() {
            var words = Scanner.compile("%w")
                    .mapAll(new SlowReader("ab\ncd\nef"), Values::nextString)
                    .toList();

            assertThat(words).containsExactly("ab", "cd", "ef");
        }

        @Test
        void reportsAFailureToRead() {
            var failing = new Reader() {
                @Override
                public int read(char[] buffer, int offset, int length) throws IOException {
                    throw new IOException("broken");
                }

                @Override
                public void close() {}
            };

            assertThatExceptionOfType(IOException.class)
                    .isThrownBy(() -> Scanner.compile("%d").map(failing, Values::nextInt))
                    .withMessage("broken");
            assertThatExceptionOfType(UncheckedIOException.class)
                    .isThrownBy(() -> Scanner.compile("%d")
                            .mapAll(failing, Values::nextInt)
                            .toList())
                    .withMessageContaining("broken");
            assertThatExceptionOfType(UncheckedIOException.class)
                    .isThrownBy(() -> Scanner.compile("%d")
                            .findAll(failing, Values::nextInt)
                            .toList());
        }

        @Test
        void leavesAnExceptionOfTheMapperAsItIs() {
            var failure = new UncheckedIOException(new IOException("mapper"));

            assertThatExceptionOfType(UncheckedIOException.class)
                    .isThrownBy(() -> Scanner.compile("%d").map(new StringReader("1"), v -> {
                        throw failure;
                    }))
                    .isSameAs(failure);
        }
    }

    @Nested
    class Templates {

        @Test
        void rejectsAnEmptyTemplate() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile(""))
                    .withMessage("The template must not be empty");
            assertThatIllegalArgumentException().isThrownBy(() -> Scanner.compile("\n\r\n"));
        }

        @Test
        void rejectsMalformedHoles() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("a %x"))
                    .withMessage("Unknown hole at index 2 of the template: a %x");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("a %"))
                    .withMessage("Unfinished hole at index 2 of the template: a %");
            assertThatIllegalArgumentException().isThrownBy(() -> Scanner.compile("%*"));
            assertThatIllegalArgumentException().isThrownBy(() -> Scanner.compile("%3"));
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%3d"))
                    .withMessage("Only %s takes a width, unlike the hole at index 0 of the template: %3d");
            assertThatIllegalArgumentException().isThrownBy(() -> Scanner.compile("%0s"));
        }

        @Test
        void rejectsMalformedLists() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("x%[|,]"))
                    .withMessage("A list without an element at index 1 of the template: x%[|,]");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%[%d|,"))
                    .withMessage("A list without its closing bracket at index 0 of the template: %[%d|,");
            assertThatIllegalArgumentException().isThrownBy(() -> Scanner.compile("%[%d"));
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%[%d|%d]"))
                    .withMessage("A hole in the separator of a list at index 5 of the template: %[%d|%d]");
            assertThatIllegalArgumentException().isThrownBy(() -> Scanner.compile("%[%d|,|;]"));
        }

        @Test
        void rejectsTextThatNothingEnds() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.compile("%s%d"))
                    .withMessage("A %s hole must be followed by literal text, or end the template: %s%d");
            assertThatIllegalArgumentException().isThrownBy(() -> Scanner.compile("%s%s"));
            assertThatIllegalArgumentException().isThrownBy(() -> Scanner.compile("%s%[%d|,]"));
            assertThatIllegalArgumentException().isThrownBy(() -> Scanner.compile("%[%s]"));
            assertThatIllegalArgumentException().isThrownBy(() -> Scanner.compile("%[%s]%d"));
            assertThatIllegalArgumentException().isThrownBy(() -> Scanner.compile("%[%s%d|,]"));
        }

        // Passing null is the point.
        @Test
        @SuppressWarnings("NullAway")
        void rejectsNulls() {
            var scanner = Scanner.compile("%d");

            assertThatNullPointerException()
                    .isThrownBy(() -> Scanner.compile(null))
                    .withMessage("template");
            assertThatNullPointerException()
                    .isThrownBy(() -> scanner.map((CharSequence) null, Values::nextInt))
                    .withMessage("text");
            assertThatNullPointerException()
                    .isThrownBy(() -> scanner.map((Readable) null, Values::nextInt))
                    .withMessage("in");
            assertThatNullPointerException()
                    .isThrownBy(() -> scanner.map("1", null))
                    .withMessage("mapper");
            assertThatNullPointerException()
                    .isThrownBy(() -> scanner.tryMap(null, Values::nextInt))
                    .withMessage("text");
            assertThatNullPointerException()
                    .isThrownBy(() -> scanner.mapAll((CharSequence) null, Values::nextInt))
                    .withMessage("input");
            assertThatNullPointerException()
                    .isThrownBy(() -> scanner.mapAll("1", null))
                    .withMessage("mapper");
            assertThatNullPointerException()
                    .isThrownBy(() -> scanner.findAll((Readable) null, Values::nextInt))
                    .withMessage("in");
            assertThatNullPointerException()
                    .isThrownBy(() -> scanner.map("1", v -> v.nextEnum(null)))
                    .withMessage("type");
            assertThatNullPointerException()
                    .isThrownBy(() -> Scanner.compile("%[%d]").map("1", v -> v.nextList(null)))
                    .withMessage("element");
        }
    }

    /** A reader that counts the characters it has given. */
    @Nested
    class Choices {

        private static final Scanner.Choice<Instruction> INSTRUCTION = Scanner.<Instruction>choice(
                        "cpy %w %w", v -> new Copy(v.nextString(), v.nextString()))
                .or("jnz %w %d", v -> new Jump(v.nextString(), v.nextInt()));

        @Test
        void readsEachShapeWithItsMapper() {
            assertThat(INSTRUCTION.map("cpy a b")).isEqualTo(new Copy("a", "b"));
            assertThat(INSTRUCTION.map("\njnz c -2\n")).isEqualTo(new Jump("c", -2));
            assertThat(INSTRUCTION.map(CharBuffer.wrap("jnz c 3"))).isEqualTo(new Jump("c", 3));
        }

        @Test
        void triesTheTemplatesInTheOrderTheyWereGiven() {
            var choice =
                    Scanner.<String>choice("%d", v -> "number " + v.nextInt()).or("%w", v -> "word " + v.nextString());

            assertThat(choice.map("12")).isEqualTo("number 12");
            assertThat(choice.map("ab")).isEqualTo("word ab");
        }

        @Test
        void triesTheNextTemplateWhenOneMatchesOnlyTheStartOfTheText() {
            var choice = Scanner.<Integer>choice("%d", Values::nextInt).or("%d %d", v -> v.nextInt() * v.nextInt());

            assertThat(choice.map("3 4")).isEqualTo(12);
            assertThat(choice.mapAll("2\n3 4\n5")).containsExactly(2, 12, 5);
        }

        @Test
        void letsAnEarlierTemplateHideALaterOne() {
            var hidden = Scanner.<String>choice("a=%d", v -> "one line " + v.nextInt())
                    .or("a=%d\nb=%d", v -> "two lines " + v.nextInt() + v.nextInt());
            var first = Scanner.<String>choice("a=%d\nb=%d", v -> "two lines " + v.nextInt() + v.nextInt())
                    .or("a=%d", v -> "one line " + v.nextInt());

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> hidden.mapAll("a=1\nb=2").toList())
                    .withMessage("Expected \"a=\" at line 2, column 1");
            assertThat(first.mapAll("a=1\nb=2\na=3")).containsExactly("two lines 12", "one line 3");
        }

        @Test
        void returnsNothingForTextThatFollowsNoTemplate() {
            assertThat(INSTRUCTION.tryMap("jnz c 3")).hasValue(new Jump("c", 3));
            assertThat(INSTRUCTION.tryMap("cpy a")).isEmpty();
            assertThat(INSTRUCTION.tryMap("cpy a b c")).isEmpty();
        }

        @Test
        void tellsTheFurthestPointThatATemplateReached() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> INSTRUCTION.map("jnz c x"))
                    .withMessage("Expected an integer at line 1, column 7");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> INSTRUCTION.map("cpy a b c"))
                    .withMessage("Expected the end of the text at line 1, column 8");
        }

        @Test
        void tellsEverythingThatWasExpectedAtTheFurthestPoint() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> INSTRUCTION.map("inc a"))
                    .withMessage("Expected \"cpy\" or \"jnz\" at line 1, column 1");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> Scanner.<Integer>choice("%d", Values::nextInt)
                            .or("%d", Values::nextInt)
                            .map("x"))
                    .withMessage("Expected an integer at line 1, column 1");
        }

        @Test
        void tellsWhereTheLinesStopFollowingTheTemplates() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() ->
                            INSTRUCTION.mapAll("cpy a b\n\njnz a 2\ninc a\n").toList())
                    .withMessage("Expected \"cpy\" or \"jnz\" at line 4, column 1");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> INSTRUCTION.mapAll("cpy a b c").toList())
                    .withMessage("Expected the end of the line at line 1, column 8");
        }

        @Test
        void readsMatchesOfSeveralLinesFromAReader() {
            var choice = Scanner.<String>choice(
                            "Button A: X%d, Y%d\nPrize: X=%d",
                            v -> "machine " + v.nextInt() + v.nextInt() + v.nextInt())
                    .or("Button A: X%d", v -> "button " + v.nextInt());
            var input = "Button A: X1, Y2\nPrize: X=3\n\nButton A: X4\nButton A: X5, Y6\nPrize: X=7\n";

            assertThat(choice.mapAll(new SlowReader(input))).containsExactly("machine 123", "button 4", "machine 567");
        }

        @Test
        void readsOneMatchFromAReader() throws IOException {
            assertThat(INSTRUCTION.map(new SlowReader("\njnz c 3\n"))).isEqualTo(new Jump("c", 3));
        }

        @Test
        void readsMatchesFromAReaderAsTheStreamAdvances() {
            var reader = new CountingReader("cpy a b\n".repeat(100_000));

            assertThat(INSTRUCTION.mapAll(reader).limit(2)).hasSize(2);
            assertThat(reader.read).isLessThan(800_000);
        }

        @Test
        void reportsAFailureToRead() {
            var failing = new Reader() {
                @Override
                public int read(char[] buffer, int offset, int length) throws IOException {
                    throw new IOException("broken");
                }

                @Override
                public void close() {}
            };

            assertThatExceptionOfType(IOException.class)
                    .isThrownBy(() -> INSTRUCTION.map(failing))
                    .withMessage("broken");
            assertThatExceptionOfType(UncheckedIOException.class)
                    .isThrownBy(() -> INSTRUCTION.mapAll(failing).toList())
                    .withMessageContaining("broken");
        }

        @Test
        void requiresEveryValueToBeRead() {
            var choice = Scanner.<Integer>choice("%d %d", Values::nextInt);

            assertThatIllegalStateException().isThrownBy(() -> choice.map("1 2"));
        }

        @Test
        void leavesTheChoiceItAddsToAsItIs() {
            var numbers = Scanner.<String>choice("%d", v -> "number " + v.nextInt());
            var both = numbers.or("%w", v -> "word " + v.nextString());

            assertThat(numbers.tryMap("ab")).isEmpty();
            assertThat(both.tryMap("ab")).hasValue("word ab");
        }

        @Test
        void rejectsAMalformedTemplate() {
            assertThatIllegalArgumentException().isThrownBy(() -> Scanner.choice("%s%s", Values::nextString));
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> INSTRUCTION.or("", v -> new Copy(v.nextString(), v.nextString())));
        }

        // Passing null is the point.
        @Test
        @SuppressWarnings("NullAway")
        void rejectsNulls() {
            assertThatNullPointerException()
                    .isThrownBy(() -> Scanner.choice(null, Values::nextInt))
                    .withMessage("template");
            assertThatNullPointerException()
                    .isThrownBy(() -> Scanner.choice("%d", null))
                    .withMessage("mapper");
            assertThatNullPointerException()
                    .isThrownBy(() -> INSTRUCTION.or(null, v -> new Copy("a", "b")))
                    .withMessage("template");
            assertThatNullPointerException()
                    .isThrownBy(() -> INSTRUCTION.or("%d", null))
                    .withMessage("mapper");
            assertThatNullPointerException()
                    .isThrownBy(() -> INSTRUCTION.map((CharSequence) null))
                    .withMessage("text");
            assertThatNullPointerException()
                    .isThrownBy(() -> INSTRUCTION.map((Readable) null))
                    .withMessage("in");
            assertThatNullPointerException()
                    .isThrownBy(() -> INSTRUCTION.tryMap(null))
                    .withMessage("text");
            assertThatNullPointerException()
                    .isThrownBy(() -> INSTRUCTION.mapAll((CharSequence) null))
                    .withMessage("input");
            assertThatNullPointerException()
                    .isThrownBy(() -> INSTRUCTION.mapAll((Readable) null))
                    .withMessage("in");
        }
    }

    private static final class CountingReader extends Reader {

        private final StringReader in;
        private int read;

        CountingReader(String text) {
            this.in = new StringReader(text);
        }

        @Override
        public int read(char[] buffer, int offset, int length) throws IOException {
            var count = in.read(buffer, offset, length);
            read += Math.max(count, 0);
            return count;
        }

        @Override
        public void close() {}
    }

    /** A reader that gives a few characters at a time. */
    private static final class SlowReader extends Reader {

        private static final int CHUNK = 3;

        private final StringReader in;

        SlowReader(String text) {
            this.in = new StringReader(text);
        }

        @Override
        public int read(char[] buffer, int offset, int length) throws IOException {
            return in.read(buffer, offset, Math.min(length, CHUNK));
        }

        @Override
        public void close() {}
    }
}
