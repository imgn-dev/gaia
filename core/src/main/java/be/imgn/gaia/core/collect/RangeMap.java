package be.imgn.gaia.core.collect;

import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;

/**
 * A map from ranges of comparable values to values: each value of a range is mapped to the value of that range.
 *
 * <pre>{@code
 * RangeMap<Integer, String> grades = TreeRangeMap.create();
 * grades.put(Range.closedOpen(0, 10), "fail");
 * grades.put(Range.closed(10, 20), "pass");
 * grades.put(Range.closed(18, 20), "honours");
 * grades.get(12); // Optional[pass]
 * grades.asMap(); // {[0, 10)=fail, [10, 18)=pass, [18, 20]=honours}
 * }</pre>
 *
 * <p>The ranges of a range map don't overlap, and none is empty: mapping a range replaces what it overlaps, and an
 * empty range is left out. A range map keeps as few ranges as it can: ranges that are adjacent, as {@code [1, 3)} and
 * {@code [3, 5]} are, and that have {@linkplain Object#equals equal} values, become one range. Two ranges with values
 * between them stay apart, even if the type has no value there, as {@code [1, 3]} and {@code [4, 6]} of integers do:
 * with whole numbers, use ranges that are closed below and open above throughout.
 *
 * <p>A range map is not a {@link Map}: it may map values without end. Two range maps are equal if their
 * {@linkplain #asMap() maps} are. No range map of this library has {@code null} values.
 *
 * @param <C> the type of the values of the ranges
 * @param <V> the type of the mapped values
 * @since 0.3.0
 */
public interface RangeMap<C extends Comparable<? super C>, V> {

    /**
     * Returns the value that a key is mapped to.
     *
     * @param key the key
     * @return the value of the range that contains {@code key}, or nothing if no range contains it
     */
    Optional<V> get(C key);

    /**
     * Returns the range that contains a key, with its value.
     *
     * @param key the key
     * @return the range that contains {@code key} and the value it is mapped to, as an unmodifiable entry, or nothing
     *     if no range contains it
     */
    Optional<Map.Entry<Range<C>, V>> entry(C key);

    /**
     * Returns whether this range map maps no value.
     *
     * @return {@code true} if this range map has no range
     */
    boolean isEmpty();

    /**
     * Returns the smallest range that encloses all the ranges of this range map.
     *
     * @return the range from the lowest to the highest bound of this range map, or nothing if it is empty
     */
    Optional<Range<C>> span();

    /**
     * Maps the values of a range to a value, in place of what they were mapped to.
     *
     * @param range the range to map
     * @param value the value to map it to
     */
    void put(Range<C> range, V value);

    /**
     * Maps the values of a range to a value, combined with what they were mapped to: the parts of the range that were
     * mapped to a value are mapped to the result of a function applied to that value and the given one, and the other
     * parts to the given value.
     *
     * <pre>{@code
     * RangeMap<Integer, Integer> load = TreeRangeMap.create();
     * load.merge(Range.closedOpen(9, 12), 2, Integer::sum);
     * load.merge(Range.closedOpen(11, 14), 3, Integer::sum);
     * load.asMap(); // {[9, 11)=2, [11, 12)=5, [12, 14)=3}
     * }</pre>
     *
     * @param range the range to map
     * @param value the value to map it to, or to combine with the values it is mapped to
     * @param function the function that combines a value of this range map, its first argument, with {@code value}, its
     *     second argument; it must not return {@code null}
     */
    void merge(Range<C> range, V value, BiFunction<? super V, ? super V, ? extends V> function);

    /**
     * Removes the mappings of the values of a range. The ranges it overlaps are shortened, or split in two.
     *
     * @param range the range to remove
     */
    void remove(Range<C> range);

    /** Removes all the mappings from this range map. */
    void clear();

    /**
     * Returns the ranges of this range map with their values, from the lowest range to the highest.
     *
     * @return an unmodifiable view of the mappings, which changes when this range map does
     */
    Map<Range<C>, V> asMap();

    /**
     * Returns whether an object is a range map with the same mappings as this one.
     *
     * @param o the object to compare with
     * @return {@code true} if {@code o} is a range map whose {@link #asMap()} equals that of this one
     */
    @Override
    boolean equals(@Nullable Object o);

    /**
     * Returns the hash code of the {@linkplain #asMap() map} of this range map.
     *
     * @return the hash code
     */
    @Override
    int hashCode();
}
