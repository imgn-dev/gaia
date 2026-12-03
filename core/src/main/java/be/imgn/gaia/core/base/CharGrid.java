package be.imgn.gaia.core.base;

import static java.util.Objects.requireNonNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * A rectangle of characters, such as a map drawn in text: the lines of a text are its rows.
 *
 * <pre>{@code
 * CharGrid grid = CharGrid.of("""
 *         #.S
 *         ..#
 *         """);
 *
 * grid.height()                        // 2
 * grid.width()                         // 3
 * grid.charAt(0, 2)                    // S
 * grid.find('S')                       // Optional[Cell[row=0, column=2, value=S]]
 * grid.adjacent(0, 2)                  // the cells below and to the left: #, .
 * grid.column(0)                       // #.
 * grid.rotateClockwise().rows()        // [.#, .., #S]
 * grid.splitColumns(String::isBlank)   // the grids between the columns of spaces
 * }</pre>
 *
 * <p>A cell is designated by its row, from 0 at the top, then by its column, from 0 on the left. A grid is made of
 * {@code char}s: a character outside the Basic Multilingual Plane takes two cells.
 *
 * <p>A grid is immutable and thread-safe: the methods that transform it return a new grid. Two grids are equal when
 * they have the same rows.
 *
 * @since 0.2.0
 */
public final class CharGrid {

    private static final CharGrid EMPTY = new CharGrid(new char[0], 0, 0);

    private static final int[][] ADJACENT = {{-1, 0}, {0, -1}, {0, 1}, {1, 0}};
    private static final int[][] SURROUNDING = {{-1, -1}, {-1, 0}, {-1, 1}, {0, -1}, {0, 1}, {1, -1}, {1, 0}, {1, 1}};

    /** The rows, one after the other. */
    private final char[] cells;

    private final int height;
    private final int width;

    private CharGrid(char[] cells, int height, int width) {
        this.cells = cells;
        this.height = height;
        this.width = width;
    }

    /**
     * Returns the grid whose rows are the lines of a text. Lines end with {@code \n} or {@code \r\n}; the line break at
     * the end of the text, if any, doesn't start an empty row. Rows that are shorter than the longest one are completed
     * with spaces.
     *
     * @param text the text
     * @return the grid of the lines of {@code text}, which has no row if {@code text} is empty
     */
    public static CharGrid of(CharSequence text) {
        requireNonNull(text, "text");
        var string = text.toString();
        return string.isEmpty() ? EMPTY : of(string.lines().toList());
    }

    /**
     * Returns the grid of the given rows. Rows that are shorter than the longest one are completed with spaces.
     *
     * @param rows the rows, from top to bottom
     * @return the grid of {@code rows}
     * @throws IllegalArgumentException if a row has a line break
     */
    public static CharGrid of(List<? extends CharSequence> rows) {
        requireNonNull(rows, "rows");
        var width = 0;
        for (var row : rows) {
            width = Math.max(width, row.length());
        }
        var cells = new char[Math.multiplyExact(rows.size(), width)];
        Arrays.fill(cells, ' ');
        for (var r = 0; r < rows.size(); r++) {
            var row = rows.get(r).toString();
            if (row.indexOf('\n') >= 0 || row.indexOf('\r') >= 0) {
                throw new IllegalArgumentException("Row " + r + " has a line break");
            }
            row.getChars(0, row.length(), cells, r * width);
        }
        return new CharGrid(cells, rows.size(), width);
    }

    /**
     * Returns the number of rows.
     *
     * @return the height
     */
    public int height() {
        return height;
    }

    /**
     * Returns the number of columns.
     *
     * @return the width
     */
    public int width() {
        return width;
    }

    /**
     * Returns whether this grid has a cell at the given row and column.
     *
     * @param row the row, which may be any number
     * @param column the column, which may be any number
     * @return whether the cell is in this grid
     */
    public boolean contains(int row, int column) {
        return row >= 0 && row < height && column >= 0 && column < width;
    }

    /**
     * Returns the character of a cell.
     *
     * @param row the row of the cell
     * @param column the column of the cell
     * @return the character
     * @throws IndexOutOfBoundsException if the cell is not in this grid
     */
    public char charAt(int row, int column) {
        Objects.checkIndex(row, height);
        Objects.checkIndex(column, width);
        return cells[row * width + column];
    }

    /**
     * Returns the character of a cell, or another character if the cell is not in this grid. This spares the code that
     * looks around a cell from checking the edges. To test whether the cell has a given character, use
     * {@link #hasAt(int, int, char)}, which needs no other character.
     *
     * @param row the row of the cell, which may be any number
     * @param column the column of the cell, which may be any number
     * @param outside the character of the cells that are not in this grid
     * @return the character of the cell, or {@code outside}
     */
    public char charAt(int row, int column, char outside) {
        return contains(row, column) ? cells[row * width + column] : outside;
    }

    /**
     * Returns whether a cell is in this grid and has a character. Unlike comparing {@link #charAt(int, int, char)} to
     * {@code c}, this can't be true outside the grid because the outside character happens to be {@code c}.
     *
     * @param row the row of the cell, which may be any number
     * @param column the column of the cell, which may be any number
     * @param c the character to test
     * @return whether the cell is in this grid and has {@code c}
     * @since 0.3.0
     */
    public boolean hasAt(int row, int column, char c) {
        return contains(row, column) && cells[row * width + column] == c;
    }

    /**
     * Returns a row.
     *
     * @param row the row
     * @return the characters of the row, from left to right
     * @throws IndexOutOfBoundsException if this grid has no such row
     */
    public String row(int row) {
        Objects.checkIndex(row, height);
        return new String(cells, row * width, width);
    }

    /**
     * Returns a column.
     *
     * @param column the column
     * @return the characters of the column, from top to bottom
     * @throws IndexOutOfBoundsException if this grid has no such column
     */
    public String column(int column) {
        Objects.checkIndex(column, width);
        var chars = new char[height];
        for (var r = 0; r < height; r++) {
            chars[r] = cells[r * width + column];
        }
        return new String(chars);
    }

    /**
     * Returns the rows.
     *
     * @return the rows, from top to bottom, as an unmodifiable list
     */
    public List<String> rows() {
        return strings(height, this::row);
    }

    /**
     * Returns the columns.
     *
     * @return the columns, from left to right, as an unmodifiable list
     */
    public List<String> columns() {
        return strings(width, this::column);
    }

    private static List<String> strings(int count, IntFunction<String> string) {
        return IntStream.range(0, count).mapToObj(string).toList();
    }

    /**
     * Returns the cells, row by row.
     *
     * @return the cells, from left to right in each row, from the top row to the bottom one
     */
    public Stream<Cell> cells() {
        return IntStream.range(0, cells.length).mapToObj(i -> new Cell(i / width, i % width, cells[i]));
    }

    /**
     * Returns the first cell that has a character.
     *
     * @param c the character to find
     * @return the first cell of the first row that has {@code c}, or an empty optional if no cell has it
     */
    public Optional<Cell> find(char c) {
        for (var i = 0; i < cells.length; i++) {
            if (cells[i] == c) {
                return Optional.of(new Cell(i / width, i % width, c));
            }
        }
        return Optional.empty();
    }

    /**
     * Returns the cells that have a character, row by row. Unlike filtering {@link #cells()}, this makes a {@link Cell}
     * only for the cells that have it.
     *
     * @param c the character to find
     * @return the cells that have {@code c}, from left to right in each row, from the top row to the bottom one
     * @since 0.3.0
     */
    public Stream<Cell> findAll(char c) {
        return IntStream.range(0, cells.length)
                .filter(i -> cells[i] == c)
                .mapToObj(i -> new Cell(i / width, i % width, c));
    }

    /**
     * Returns how many cells have a character.
     *
     * @param c the character to count
     * @return the number of cells that have {@code c}
     */
    public int count(char c) {
        var count = 0;
        for (var cell : cells) {
            if (cell == c) {
                count++;
            }
        }
        return count;
    }

    /**
     * Returns the cells that share a side with a cell: those above it, on its left, on its right and below it, in that
     * order, without those that are not in this grid.
     *
     * @param row the row of the cell, which may be any number
     * @param column the column of the cell, which may be any number
     * @return the cells next to it, four at most
     */
    public List<Cell> adjacent(int row, int column) {
        return around(row, column, ADJACENT);
    }

    /**
     * Returns the cells that share a side or a corner with a cell, row by row, without those that are not in this grid.
     *
     * @param row the row of the cell, which may be any number
     * @param column the column of the cell, which may be any number
     * @return the cells around it, eight at most
     */
    public List<Cell> surrounding(int row, int column) {
        return around(row, column, SURROUNDING);
    }

    private List<Cell> around(int row, int column, int[][] offsets) {
        var result = new ArrayList<Cell>(offsets.length);
        for (var offset : offsets) {
            var r = row + offset[0];
            var c = column + offset[1];
            if (contains(r, c)) {
                result.add(new Cell(r, c, cells[r * width + c]));
            }
        }
        return List.copyOf(result);
    }

    /**
     * Returns a part of this grid.
     *
     * @param row the first row of the part
     * @param column the first column of the part
     * @param height the number of rows of the part
     * @param width the number of columns of the part
     * @return the grid of the cells of that rectangle
     * @throws IndexOutOfBoundsException if the rectangle is not entirely in this grid
     */
    public CharGrid subgrid(int row, int column, int height, int width) {
        Objects.checkFromIndexSize(row, height, this.height);
        Objects.checkFromIndexSize(column, width, this.width);
        return transformed(height, width, (r, c) -> cells[(row + r) * this.width + column + c]);
    }

    /**
     * Returns this grid with its rows as columns: the cell at a row and a column goes to that column and that row.
     *
     * @return the transposed grid
     */
    public CharGrid transpose() {
        return transformed(width, height, (r, c) -> cells[c * width + r]);
    }

    /**
     * Returns this grid turned a quarter turn clockwise: its first row becomes the last column.
     *
     * @return the rotated grid
     */
    public CharGrid rotateClockwise() {
        return transformed(width, height, (r, c) -> cells[(height - 1 - c) * width + r]);
    }

    /**
     * Returns this grid turned a quarter turn counterclockwise: its first row becomes the first column, from bottom to
     * top.
     *
     * @return the rotated grid
     */
    public CharGrid rotateCounterclockwise() {
        return transformed(width, height, (r, c) -> cells[c * width + width - 1 - r]);
    }

    /**
     * Returns this grid with each row reversed: its first column becomes the last one.
     *
     * @return the grid, mirrored from left to right
     */
    public CharGrid flipHorizontally() {
        return transformed(height, width, (r, c) -> cells[r * width + width - 1 - c]);
    }

    /**
     * Returns this grid with each column reversed: its first row becomes the last one.
     *
     * @return the grid, mirrored from top to bottom
     */
    public CharGrid flipVertically() {
        return transformed(height, width, (r, c) -> cells[(height - 1 - r) * width + c]);
    }

    private static CharGrid transformed(int height, int width, CellSource source) {
        var cells = new char[height * width];
        for (var r = 0; r < height; r++) {
            for (var c = 0; c < width; c++) {
                cells[r * width + c] = source.charAt(r, c);
            }
        }
        return new CharGrid(cells, height, width);
    }

    /**
     * Splits this grid into the grids that are between separator rows. The separators are in none of them, and no grid
     * is empty: separators that follow each other, or that are at the top or at the bottom, are skipped.
     *
     * <p>For example, {@code splitRows(String::isBlank)} splits on blank rows.
     *
     * @param separator the test of a row that separates two grids
     * @return the grids, from top to bottom, as an unmodifiable list
     */
    public List<CharGrid> splitRows(Predicate<? super String> separator) {
        requireNonNull(separator, "separator");
        return split(height, i -> separator.test(row(i)), (start, size) -> subgrid(start, 0, size, width));
    }

    /**
     * Splits this grid into the grids that are between separator columns. The separators are in none of them, and no
     * grid is empty: separators that follow each other, or that are on the left or on the right, are skipped.
     *
     * <p>For example, {@code splitColumns(String::isBlank)} splits a worksheet on its columns of spaces.
     *
     * @param separator the test of a column that separates two grids
     * @return the grids, from left to right, as an unmodifiable list
     */
    public List<CharGrid> splitColumns(Predicate<? super String> separator) {
        requireNonNull(separator, "separator");
        return split(width, i -> separator.test(column(i)), (start, size) -> subgrid(0, start, height, size));
    }

    private static List<CharGrid> split(int count, Predicate<Integer> separator, Part part) {
        var grids = new ArrayList<CharGrid>();
        var start = -1;
        for (var i = 0; i <= count; i++) {
            var separates = i == count || separator.test(i);
            if (separates && start >= 0) {
                grids.add(part.of(start, i - start));
                start = -1;
            } else if (!separates && start < 0) {
                start = i;
            }
        }
        return List.copyOf(grids);
    }

    /**
     * Returns the characters of this grid, to work on them in place.
     *
     * @return a new array of the rows, each of them a new array
     */
    public char[][] toArray() {
        var rows = new char[height][];
        for (var r = 0; r < height; r++) {
            rows[r] = Arrays.copyOfRange(cells, r * width, (r + 1) * width);
        }
        return rows;
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        return obj instanceof CharGrid other
                && height == other.height
                && width == other.width
                && Arrays.equals(cells, other.cells);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * height + width) + Arrays.hashCode(cells);
    }

    /**
     * Returns the rows of this grid, separated by line feeds.
     *
     * @return the text of this grid, which {@link #of(CharSequence)} turns back into this grid
     */
    @Override
    public String toString() {
        return String.join("\n", rows());
    }

    /**
     * A cell of a grid.
     *
     * @param row the row of the cell, from 0 at the top
     * @param column the column of the cell, from 0 on the left
     * @param value the character of the cell
     * @since 0.2.0
     */
    public record Cell(int row, int column, char value) {}

    /** Gives the character of each cell of a grid to make. */
    @FunctionalInterface
    private interface CellSource {

        char charAt(int row, int column);
    }

    /** Makes the grid of some consecutive rows or columns. */
    @FunctionalInterface
    private interface Part {

        CharGrid of(int start, int size);
    }
}
