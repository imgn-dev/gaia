package be.imgn.gaia.core.io;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import be.imgn.gaia.core.base.Charsets;
import be.imgn.gaia.core.base.Scanner;
import java.io.ByteArrayOutputStream;
import java.io.FilterReader;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnmappableCharacterException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CharSourceTest {

    private static final String LINES = "first\nsecond\r\nthird\rfourth";

    @TempDir
    Path directory;

    @Test
    void readsAWrappedSequence() throws IOException {
        var source = CharSource.wrap("text");

        assertThat(source.read()).isEqualTo("text");
        assertThat(source.lengthIfKnown()).hasValue(4);
        assertThat(source.isEmpty()).isFalse();
    }

    @Test
    void readsTheCurrentContentOfAWrappedSequence() throws IOException {
        var text = new StringBuilder("one");
        var source = CharSource.wrap(text);

        text.append(" two");

        assertThat(source.read()).isEqualTo("one two");
        try (var in = source.openReader()) {
            assertThat(in.transferTo(new StringWriter())).isEqualTo(7);
        }
    }

    @Test
    void readsNothingFromTheEmptySource() throws IOException {
        var source = CharSource.empty();

        assertThat(source.read()).isEmpty();
        assertThat(source.length()).isZero();
        assertThat(source.isEmpty()).isTrue();
        assertThat(source.readFirstLine()).isEmpty();
        assertThat(source.readLines()).isEmpty();
    }

    @Test
    void readsALambda() throws IOException {
        CharSource source = () -> CharReader.of(new StringReader("text"));

        assertThat(source.read()).isEqualTo("text");
        assertThat(source.lengthIfKnown()).isEmpty();
        assertThat(source.length()).isEqualTo(4);
        assertThat(source.isEmpty()).isFalse();
        assertThat(((CharSource) () -> CharReader.of(new StringReader(""))).isEmpty())
                .isTrue();
    }

    @Test
    void closesTheStreamsItOpens() throws IOException {
        var source = new TrackedSource(LINES);

        source.read();
        source.length();
        source.isEmpty();
        source.readFirstLine();
        source.readLines();
        source.forEachLine(line -> {});
        source.copyTo(new StringBuilder());
        try (var lines = source.lines()) {
            assertThat(lines.count()).isEqualTo(4);
        }

        assertThat(source.opened).isEqualTo(8);
        assertThat(source.closed).isEqualTo(8);
    }

    @Test
    void readsLinesEndedByAnyTerminator() throws IOException {
        var source = CharSource.wrap(LINES);

        assertThat(source.readFirstLine()).hasValue("first");
        assertThat(source.readLines()).containsExactly("first", "second", "third", "fourth");
        try (var lines = source.lines()) {
            assertThat(lines).containsExactly("first", "second", "third", "fourth");
        }
        var read = new ArrayList<String>();
        source.forEachLine(read::add);
        assertThat(read).containsExactly("first", "second", "third", "fourth");
    }

    @Test
    void readsLinesIntoAnUnmodifiableList() throws IOException {
        List<String> lines = CharSource.wrap(LINES).readLines();

        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> lines.add("fifth"));
    }

    @Test
    void readsAFinalLineTerminatorAsNoLine() throws IOException {
        assertThat(CharSource.wrap("a\nb\n").readLines()).containsExactly("a", "b");
        assertThat(CharSource.wrap("\n").readLines()).containsExactly("");
    }

    @Test
    void copiesToAnAppendable() throws IOException {
        var out = new StringBuilder("> ");

        assertThat(CharSource.wrap("text").copyTo(out)).isEqualTo(4);
        assertThat(out).hasToString("> text");
    }

    @Test
    void copiesToASink() throws IOException {
        var out = new StringWriter();

        assertThat(CharSource.wrap("text").copyTo(() -> CharWriter.of(out))).isEqualTo(4);
        assertThat(out).hasToString("text");
    }

    @Test
    void readsATextFile() throws IOException {
        var file = Files.writeString(directory.resolve("text"), "café", StandardCharsets.ISO_8859_1);

        assertThat(CharSource.of(file, StandardCharsets.ISO_8859_1).read()).isEqualTo("café");
        assertThat(CharSource.of(file.toUri().toURL(), StandardCharsets.ISO_8859_1)
                        .read())
                .isEqualTo("café");
        assertThat(CharSource.of(file.toUri(), StandardCharsets.ISO_8859_1).read())
                .isEqualTo("café");
    }

    @Test
    void readsATextFileInTheDefaultCharset() throws IOException {
        var file = Files.writeString(directory.resolve("text"), "café ✓", Charsets.DEFAULT_CHARSET);

        assertThat(CharSource.of(file).read()).isEqualTo("café ✓");
        assertThat(CharSource.of(file.toUri().toURL()).read()).isEqualTo("café ✓");
        assertThat(CharSource.of(file.toUri()).read()).isEqualTo("café ✓");
    }

    @Test
    void rejectsAUriThatIsNotAUrl() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> CharSource.of(URI.create("relative/path"), StandardCharsets.UTF_8));
    }

    @Test
    void readsConcatenatedSources() throws IOException {
        var source = CharSource.concat(CharSource.wrap("one"), CharSource.empty(), CharSource.wrap(" two"));

        assertThat(source.read()).isEqualTo("one two");
        assertThat(source.lengthIfKnown()).hasValue(7);
        assertThat(source.isEmpty()).isFalse();
    }

    @Test
    void opensEachConcatenatedSourceWhenItsTurnComes() throws IOException {
        var first = new TrackedSource("1");
        var second = new TrackedSource("2");

        try (var in = CharSource.concat(List.of(first, second)).openReader()) {
            assertThat(second.opened).isZero();
            assertThat(in.readString(1)).isEqualTo("1");
            assertThat(in.readString(1)).isEqualTo("2");

            assertThat(first.closed).isEqualTo(1);
            assertThat(second.opened).isEqualTo(1);
        }
        assertThat(second.closed).isEqualTo(1);
    }

    @Test
    void doesNotKnowTheLengthOfConcatenatedSourcesIfOneIsUnknown() throws IOException {
        var source = CharSource.concat(CharSource.wrap("one"), () -> CharReader.of(new StringReader(" two")));

        assertThat(source.lengthIfKnown()).isEmpty();
        assertThat(source.length()).isEqualTo(7);
    }

    @Test
    void readsNothingFromNoConcatenatedSources() throws IOException {
        assertThat(CharSource.concat().read()).isEmpty();
        assertThat(CharSource.concat().isEmpty()).isTrue();
    }

    @Test
    void encodesCharacters() throws IOException {
        var source = CharSource.wrap("café ✓ 😀").asByteSource(StandardCharsets.UTF_8);

        assertThat(source.read().toByteArray()).isEqualTo("café ✓ 😀".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void encodesCharactersInTheDefaultCharset() throws IOException {
        var source = CharSource.wrap("café ✓ 😀").asByteSource();

        assertThat(source.read().toByteArray()).isEqualTo("café ✓ 😀".getBytes(Charsets.DEFAULT_CHARSET));
    }

    @Test
    void encodesCharactersBeyondABuffer() throws IOException {
        var text = "aé😀".repeat(10_000);
        var source = CharSource.wrap(text).asByteSource(StandardCharsets.UTF_8);
        var expected = text.getBytes(StandardCharsets.UTF_8);

        assertThat(source.read().toByteArray()).isEqualTo(expected);
        var out = new ByteArrayOutputStream();
        try (var in = source.openReader()) {
            while (!in.exhausted()) {
                out.write(in.readByte());
            }
        }
        assertThat(out.toByteArray()).isEqualTo(expected);
    }

    @Test
    void encodesNothingForNoCharacters() throws IOException {
        assertThat(CharSource.empty().asByteSource(StandardCharsets.UTF_8).read())
                .isEqualTo(Bytes.empty());
    }

    @Test
    void failsOnACharacterTheCharsetCannotEncode() {
        var source = CharSource.wrap("a✓b").asByteSource(StandardCharsets.ISO_8859_1);

        assertThatExceptionOfType(UnmappableCharacterException.class).isThrownBy(source::read);
    }

    @Test
    void failsOnAMalformedSurrogatePair() {
        var source = CharSource.wrap("a\uD83D").asByteSource(StandardCharsets.UTF_8);

        assertThatExceptionOfType(MalformedInputException.class).isThrownBy(source::read);
    }

    @Test
    void readsOnlyTheBytesBeforeACharacterThatFailsToEncode() throws IOException {
        var source = CharSource.wrap("ab\uD800c").asByteSource(StandardCharsets.UTF_8);

        try (var in = source.openReader()) {
            assertThatExceptionOfType(MalformedInputException.class).isThrownBy(in::readByte);
            assertThat(in.readByte()).isEqualTo((byte) 'a');
            assertThat(in.readByte()).isEqualTo((byte) 'b');
            assertThatExceptionOfType(MalformedInputException.class).isThrownBy(in::readByte);
        }
    }

    @Test
    void encodesTheCharactersReadAfterTheReaderFails() throws IOException {
        CharSource source = () -> CharReader.of(new FilterReader(new StringReader("ab")) {
            private boolean failed;

            @Override
            public int read(char[] buffer, int offset, int length) throws IOException {
                if (!failed) {
                    failed = true;
                    throw new IOException("Failed once");
                }
                return super.read(buffer, offset, length);
            }
        });

        try (var in = source.asByteSource(StandardCharsets.UTF_8).openReader()) {
            assertThatExceptionOfType(IOException.class)
                    .isThrownBy(in::readByte)
                    .withMessage("Failed once");
            assertThat(in.readAll().toByteArray()).containsExactly('a', 'b');
        }
    }

    @Test
    void closesTheReaderOfTheEncodedBytes() throws IOException {
        var source = new TrackedSource("text");

        source.asByteSource(StandardCharsets.UTF_8).read();

        assertThat(source.closed).isEqualTo(1);
    }

    @Test
    void rejectsACharsetThatCannotEncode() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> CharSource.wrap("text").asByteSource(Charset.forName("ISO-2022-CN")))
                .withMessage("ISO-2022-CN does not support encoding");
    }

    @Test
    void readsTheValuesOfOneMatch() throws IOException {
        var source = CharSource.wrap("\n3 x 4\n\n");

        assertThat(source.<Integer>read(Scanner.compile("%d x %d"), v -> v.nextInt() * v.nextInt()))
                .isEqualTo(12);
    }

    @Test
    void readsTheValuesOfEveryMatch() throws IOException {
        var source = CharSource.wrap("move 1 from 2 to 3\n\nmove 4 from 5 to 6\n");

        List<String> moves = source.readAll(
                Scanner.compile("move %d from %d to %d"), v -> v.nextInt() + ":" + v.nextInt() + ">" + v.nextInt());

        assertThat(moves).containsExactly("1:2>3", "4:5>6");
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> moves.add("7:8>9"));
        assertThat(CharSource.empty().readAll(Scanner.compile("%d"), Scanner.Values::nextInt))
                .isEmpty();
    }

    @Test
    void failsWhereTheTextStopsFollowingTheTemplate() {
        var source = new TrackedSource("1\n2\nthree\n");
        var scanner = Scanner.compile("%d");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> source.read(scanner, Scanner.Values::nextInt))
                .withMessage("Expected the end of the text at line 1, column 2");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> source.readAll(scanner, Scanner.Values::nextInt))
                .withMessageContaining("line 3");
        assertThat(source.opened).isEqualTo(2);
        assertThat(source.closed).isEqualTo(2);
    }

    @Test
    void throwsTheFailureToReadAsItIs() {
        CharSource source = () -> CharReader.of(new FilterReader(new StringReader("1\n2\n")) {
            @Override
            public int read(char[] buffer, int offset, int length) throws IOException {
                throw new IOException("Cannot read");
            }
        });
        var scanner = Scanner.compile("%d");

        assertThatExceptionOfType(IOException.class)
                .isThrownBy(() -> source.read(scanner, Scanner.Values::nextInt))
                .withMessage("Cannot read");
        assertThatExceptionOfType(IOException.class)
                .isThrownBy(() -> source.readAll(scanner, Scanner.Values::nextInt))
                .withMessage("Cannot read");
    }

    // Passing null is the point.
    @Test
    @SuppressWarnings("NullAway")
    void rejectsANullScannerOrMapper() {
        var source = CharSource.wrap("1");
        var scanner = Scanner.compile("%d");

        assertThatNullPointerException()
                .isThrownBy(() -> source.read(null, Scanner.Values::nextInt))
                .withMessage("scanner");
        assertThatNullPointerException()
                .isThrownBy(() -> source.read(scanner, null))
                .withMessage("mapper");
        assertThatNullPointerException()
                .isThrownBy(() -> source.readAll(null, Scanner.Values::nextInt))
                .withMessage("scanner");
        assertThatNullPointerException()
                .isThrownBy(() -> source.readAll(scanner, null))
                .withMessage("mapper");
    }

    @Test
    void readsOneMatchOfAChoice() throws IOException {
        var source = CharSource.wrap("\nsquare 3\n");

        assertThat(source.read(Scanner.<String>choice("circle %d", v -> "circle of " + v.nextInt())
                        .or("square %d", v -> "square of " + v.nextInt())))
                .isEqualTo("square of 3");
    }

    @Test
    void readsEveryMatchOfAChoice() throws IOException {
        var source = CharSource.wrap("add 1 2\n\nneg 3\n");
        var choice = Scanner.<Integer>choice("add %d %d", v -> v.nextInt() + v.nextInt())
                .or("neg %d", v -> -v.nextInt());

        List<Integer> results = source.readAll(choice);

        assertThat(results).containsExactly(3, -3);
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> results.add(0));
        assertThat(CharSource.empty().readAll(choice)).isEmpty();
    }

    @Test
    void failsWhereTheTextStopsFollowingTheChoice() {
        var source = new TrackedSource("1\n2\nthree\n");
        var choice = Scanner.<Integer>choice("%d", Scanner.Values::nextInt).or("x%d", Scanner.Values::nextInt);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> source.read(choice))
                .withMessage("Expected the end of the text at line 1, column 2");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> source.readAll(choice))
                .withMessage("Expected an integer or \"x\" at line 3, column 1");
        assertThat(source.opened).isEqualTo(2);
        assertThat(source.closed).isEqualTo(2);
    }

    @Test
    void throwsTheFailureToReadAChoiceAsItIs() {
        CharSource source = () -> CharReader.of(new FilterReader(new StringReader("1\n2\n")) {
            @Override
            public int read(char[] buffer, int offset, int length) throws IOException {
                throw new IOException("Cannot read");
            }
        });
        var choice = Scanner.<Integer>choice("%d", Scanner.Values::nextInt);

        assertThatExceptionOfType(IOException.class)
                .isThrownBy(() -> source.read(choice))
                .withMessage("Cannot read");
        assertThatExceptionOfType(IOException.class)
                .isThrownBy(() -> source.readAll(choice))
                .withMessage("Cannot read");
    }

    // Passing null is the point.
    @Test
    @SuppressWarnings("NullAway")
    void rejectsANullChoice() {
        var source = CharSource.wrap("1");

        assertThatNullPointerException()
                .isThrownBy(() -> source.read((Scanner.Choice<Integer>) null))
                .withMessage("choice");
        assertThatNullPointerException()
                .isThrownBy(() -> source.readAll((Scanner.Choice<Integer>) null))
                .withMessage("choice");
    }

    @Test
    void opensAReader() throws IOException {
        try (var in = CharSource.wrap("a\nb").openReader()) {
            assertThat(in.readLine(10)).hasValue("a");
            assertThat(in.readAll()).isEqualTo("b");
        }
    }

    // Counts the streams it opens and closes.
    private static final class TrackedSource implements CharSource {

        private final String text;
        private int opened;
        private int closed;

        TrackedSource(String text) {
            this.text = text;
        }

        @Override
        public CharReader openReader() {
            opened++;
            return CharReader.of(new FilterReader(new StringReader(text)) {
                @Override
                public void close() throws IOException {
                    closed++;
                    super.close();
                }
            });
        }
    }
}
