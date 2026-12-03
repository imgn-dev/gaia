package be.imgn.gaia.core.base;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import be.imgn.gaia.core.base.CharGrid.Cell;
import java.nio.CharBuffer;
import java.util.List;
import org.junit.jupiter.api.Test;

class CharGridTest {

    private static final CharGrid GRID = CharGrid.of("""
            abc
            def
            """);

    @Test
    void readsTheLinesOfATextAsRows() {
        assertThat(GRID.height()).isEqualTo(2);
        assertThat(GRID.width()).isEqualTo(3);
        assertThat(GRID.rows()).containsExactly("abc", "def");
        assertThat(CharGrid.of("abc\r\ndef").rows()).containsExactly("abc", "def");
        assertThat(CharGrid.of(CharBuffer.wrap("abc\ndef\n"))).isEqualTo(GRID);
        assertThat(CharGrid.of(List.of(CharBuffer.wrap("abc"), CharBuffer.wrap("def"))))
                .isEqualTo(GRID);
    }

    @Test
    void keepsEmptyLinesButTheLastLineBreak() {
        assertThat(CharGrid.of("ab\n\ncd\n").rows()).containsExactly("ab", "  ", "cd");
        assertThat(CharGrid.of("ab\n\n").rows()).containsExactly("ab", "  ");
        assertThat(CharGrid.of("\nab").rows()).containsExactly("  ", "ab");
    }

    @Test
    void completesShortRowsWithSpaces() {
        var grid = CharGrid.of("    [D]\n[N] [C]\n[Z] [M] [P]\n");

        assertThat(grid.width()).isEqualTo(11);
        assertThat(grid.rows()).containsExactly("    [D]    ", "[N] [C]    ", "[Z] [M] [P]");
        assertThat(grid.column(5)).isEqualTo("DCM");
    }

    @Test
    void hasNoRowForAnEmptyText() {
        var empty = CharGrid.of("");

        assertThat(empty.height()).isZero();
        assertThat(empty.width()).isZero();
        assertThat(empty.rows()).isEmpty();
        assertThat(empty.columns()).isEmpty();
        assertThat(empty.cells()).isEmpty();
        assertThat(empty).hasToString("").isEqualTo(CharGrid.of(List.of()));
        assertThat(empty.transpose()).isEqualTo(empty);
        assertThat(empty.splitRows(String::isBlank)).isEmpty();
        assertThat(CharGrid.of("\n").rows()).containsExactly("");
    }

    @Test
    void rejectsARowWithALineBreak() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> CharGrid.of(List.of("ab", "c\nd")))
                .withMessage("Row 1 has a line break");
        assertThatIllegalArgumentException().isThrownBy(() -> CharGrid.of(List.of("a\r")));
    }

    @Test
    void givesTheCharacterOfACell() {
        assertThat(GRID.charAt(0, 0)).isEqualTo('a');
        assertThat(GRID.charAt(1, 2)).isEqualTo('f');
        assertThat(GRID.charAt(1, 0)).isEqualTo('d');
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> GRID.charAt(2, 0));
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> GRID.charAt(0, 3));
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> GRID.charAt(-1, 0));
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> GRID.charAt(0, -1));
    }

    @Test
    void givesAnotherCharacterOutsideTheGrid() {
        assertThat(GRID.charAt(1, 1, '#')).isEqualTo('e');
        assertThat(GRID.charAt(-1, 1, '#')).isEqualTo('#');
        assertThat(GRID.charAt(2, 1, '#')).isEqualTo('#');
        assertThat(GRID.charAt(1, -1, '#')).isEqualTo('#');
        assertThat(GRID.charAt(1, 3, '#')).isEqualTo('#');
        assertThat(GRID.contains(1, 2)).isTrue();
        assertThat(GRID.contains(0, 0)).isTrue();
        assertThat(GRID.contains(2, 0)).isFalse();
        assertThat(GRID.contains(0, 3)).isFalse();
        assertThat(GRID.contains(-1, 0)).isFalse();
        assertThat(GRID.contains(0, -1)).isFalse();
    }

    @Test
    void testsTheCharacterOfACellThatMayBeOutsideTheGrid() {
        assertThat(GRID.hasAt(1, 1, 'e')).isTrue();
        assertThat(GRID.hasAt(0, 0, 'a')).isTrue();
        assertThat(GRID.hasAt(1, 1, 'a')).isFalse();
        assertThat(GRID.hasAt(-1, 1, 'e')).isFalse();
        assertThat(GRID.hasAt(2, 1, 'e')).isFalse();
        assertThat(GRID.hasAt(1, -1, 'e')).isFalse();
        assertThat(GRID.hasAt(1, 3, 'e')).isFalse();
        assertThat(GRID.hasAt(Integer.MIN_VALUE, Integer.MAX_VALUE, 'e')).isFalse();
        assertThat(GRID.hasAt(Integer.MAX_VALUE, Integer.MIN_VALUE, 'e')).isFalse();
        assertThat(CharGrid.of("ab\nc\n").hasAt(1, 1, ' ')).isTrue();
        assertThat(CharGrid.of("").hasAt(0, 0, ' ')).isFalse();
    }

    @Test
    void givesRowsAndColumns() {
        assertThat(GRID.row(1)).isEqualTo("def");
        assertThat(GRID.column(1)).isEqualTo("be");
        assertThat(GRID.columns()).containsExactly("ad", "be", "cf");
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> GRID.row(2));
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> GRID.column(3));
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> GRID.rows().add("ghi"));
    }

    @Test
    void givesItsCellsRowByRow() {
        assertThat(GRID.cells())
                .containsExactly(
                        new Cell(0, 0, 'a'),
                        new Cell(0, 1, 'b'),
                        new Cell(0, 2, 'c'),
                        new Cell(1, 0, 'd'),
                        new Cell(1, 1, 'e'),
                        new Cell(1, 2, 'f'));
    }

    @Test
    void findsAndCountsACharacter() {
        var grid = CharGrid.of("#.S\n.S#\n");

        assertThat(grid.find('S')).hasValue(new Cell(0, 2, 'S'));
        assertThat(grid.find('#')).hasValue(new Cell(0, 0, '#'));
        assertThat(grid.find('x')).isEmpty();
        assertThat(grid.count('S')).isEqualTo(2);
        assertThat(grid.count('.')).isEqualTo(2);
        assertThat(grid.count('x')).isZero();
    }

    @Test
    void findsAllTheCellsOfACharacterRowByRow() {
        var grid = CharGrid.of("#.S\n.S#\nS..\n");

        assertThat(grid.findAll('x')).isEmpty();
        assertThat(grid.findAll('#')).containsExactly(new Cell(0, 0, '#'), new Cell(1, 2, '#'));
        assertThat(grid.findAll('S')).containsExactly(new Cell(0, 2, 'S'), new Cell(1, 1, 'S'), new Cell(2, 0, 'S'));
        assertThat(CharGrid.of("a.\n..\n").findAll('a')).containsExactly(new Cell(0, 0, 'a'));
        for (var c : new char[] {'#', '.', 'S', 'x'}) {
            assertThat(grid.findAll(c).findFirst()).isEqualTo(grid.find(c));
            assertThat(grid.findAll(c)).hasSize(grid.count(c));
        }
    }

    @Test
    void findsAllTheCellsOfACharacterInAnEmptyOrPaddedGrid() {
        assertThat(CharGrid.of("").findAll(' ')).isEmpty();
        assertThat(CharGrid.of(List.of("", "")).findAll(' ')).isEmpty();
        assertThat(CharGrid.of("ab\nc\n").findAll(' ')).containsExactly(new Cell(1, 1, ' '));
    }

    @Test
    void givesTheCellsNextToACell() {
        var grid = CharGrid.of("abc\ndef\nghi\n");

        assertThat(grid.adjacent(1, 1)).extracting(Cell::value).containsExactly('b', 'd', 'f', 'h');
        assertThat(grid.adjacent(0, 0)).containsExactly(new Cell(0, 1, 'b'), new Cell(1, 0, 'd'));
        assertThat(grid.adjacent(2, 2)).extracting(Cell::value).containsExactly('f', 'h');
        assertThat(grid.adjacent(-1, 1)).containsExactly(new Cell(0, 1, 'b'));
        assertThat(grid.adjacent(5, 5)).isEmpty();
        assertThat(grid.surrounding(1, 1))
                .extracting(Cell::value)
                .containsExactly('a', 'b', 'c', 'd', 'f', 'g', 'h', 'i');
        assertThat(grid.surrounding(0, 0)).extracting(Cell::value).containsExactly('b', 'd', 'e');
        assertThat(grid.surrounding(3, 3)).containsExactly(new Cell(2, 2, 'i'));
    }

    @Test
    void givesAPart() {
        var grid = CharGrid.of("abcd\nefgh\nijkl\n");

        assertThat(grid.subgrid(1, 1, 2, 2).rows()).containsExactly("fg", "jk");
        assertThat(grid.subgrid(0, 0, 3, 4)).isEqualTo(grid);
        assertThat(grid.subgrid(2, 3, 1, 1).rows()).containsExactly("l");
        assertThat(grid.subgrid(1, 1, 0, 2).height()).isZero();
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> grid.subgrid(2, 0, 2, 1));
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> grid.subgrid(0, 3, 1, 2));
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> grid.subgrid(-1, 0, 1, 1));
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> grid.subgrid(0, 0, -1, 1));
    }

    @Test
    void transposesRotatesAndFlips() {
        assertThat(GRID.transpose().rows()).containsExactly("ad", "be", "cf");
        assertThat(GRID.rotateClockwise().rows()).containsExactly("da", "eb", "fc");
        assertThat(GRID.rotateCounterclockwise().rows()).containsExactly("cf", "be", "ad");
        assertThat(GRID.flipHorizontally().rows()).containsExactly("cba", "fed");
        assertThat(GRID.flipVertically().rows()).containsExactly("def", "abc");
    }

    @Test
    void comesBackToItselfAfterAFullTurn() {
        assertThat(GRID.rotateClockwise().rotateCounterclockwise()).isEqualTo(GRID);
        assertThat(GRID.rotateClockwise().rotateClockwise().rotateClockwise().rotateClockwise())
                .isEqualTo(GRID);
        assertThat(GRID.rotateClockwise().rotateClockwise())
                .isEqualTo(GRID.flipHorizontally().flipVertically());
        assertThat(GRID.transpose().transpose()).isEqualTo(GRID);
        assertThat(GRID.transpose().flipHorizontally()).isEqualTo(GRID.rotateClockwise());
    }

    @Test
    void splitsOnRows() {
        var grid = CharGrid.of("\n0:\n##\n\n\n1:\n.#\n#.\n\n");

        assertThat(grid.splitRows(String::isBlank))
                .extracting(CharGrid::rows)
                .containsExactly(List.of("0:", "##"), List.of("1:", ".#", "#."));
        assertThat(grid.splitRows(row -> false)).containsExactly(grid);
        assertThat(grid.splitRows(row -> true)).isEmpty();
    }

    @Test
    void splitsOnColumns() {
        var worksheet = CharGrid.of("""
                123 328  51 64\s
                 45 64  387 23\s
                  6 98  215 314
                *   +   *   + \s
                """);

        var problems = worksheet.splitColumns(String::isBlank);

        assertThat(problems).hasSize(4);
        assertThat(problems.get(0).rows()).containsExactly("123", " 45", "  6", "*  ");
        assertThat(problems.get(2).rows()).containsExactly(" 51", "387", "215", "*  ");
        assertThat(problems.get(3).rows()).containsExactly("64 ", "23 ", "314", "+  ");
        assertThat(worksheet.splitColumns(column -> column.endsWith("*"))).hasSize(2);
    }

    @Test
    void copiesItsCharactersToAnArray() {
        var array = GRID.toArray();
        array[0][0] = 'x';

        assertThat(array).isDeepEqualTo(new char[][] {{'x', 'b', 'c'}, {'d', 'e', 'f'}});
        assertThat(GRID.charAt(0, 0)).isEqualTo('a');
    }

    @Test
    void isEqualToAGridWithTheSameRows() {
        assertThat(GRID)
                .isEqualTo(CharGrid.of("abc\ndef"))
                .hasSameHashCodeAs(CharGrid.of("abc\ndef"))
                .isNotEqualTo(CharGrid.of("abc\ndeg"))
                .isNotEqualTo(CharGrid.of("abcdef"))
                .isNotEqualTo(CharGrid.of("ab\ncd\nef"))
                .isNotEqualTo("abc\ndef");
        assertThat(CharGrid.of(List.of("", ""))).isNotEqualTo(CharGrid.of(List.of("")));
    }

    @Test
    void isItsRowsAsText() {
        assertThat(GRID).hasToString("abc\ndef");
        assertThat(CharGrid.of(GRID.toString())).isEqualTo(GRID);
        assertThat(CharGrid.of("a\n\nb")).hasToString("a\n \nb");
    }

    // Passing null is the point.
    @Test
    @SuppressWarnings("NullAway")
    void rejectsNulls() {
        assertThatNullPointerException()
                .isThrownBy(() -> CharGrid.of((CharSequence) null))
                .withMessage("text");
        assertThatNullPointerException()
                .isThrownBy(() -> CharGrid.of((List<String>) null))
                .withMessage("rows");
        assertThatNullPointerException().isThrownBy(() -> GRID.splitRows(null)).withMessage("separator");
        assertThatNullPointerException()
                .isThrownBy(() -> GRID.splitColumns(null))
                .withMessage("separator");
    }
}
