package be.imgn.gaia.core.collect;

import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A set of comparable values, kept as ranges: the values it contains are those of the ranges added to it, without those
 * of the ranges removed from it.
 *
 * <pre>{@code
 * RangeSet<Integer> free = TreeRangeSet.create();
 * free.add(Range.closedOpen(9, 17));
 * free.remove(Range.closedOpen(12, 13));
 * free.contains(12); // false
 * free.ranges();     // [[9, 12), [13, 17)]
 * }</pre>
 *
 * <p>A range set keeps as few ranges as it can: ranges that overlap or are adjacent, as {@code [1, 3)} and {@code [3,
 * 5]} are, become one range, and empty ranges are left out. Two ranges with values between them stay apart, even if the
 * type has no value there: {@code [1, 3]} and {@code [4, 6]} are two ranges of integers, where {@code [1, 4)} and
 * {@code [4, 7)} become {@code [1, 7)}. With whole numbers, use ranges that are closed below and open above throughout.
 *
 * <p>A range set is not a {@link java.util.Collection}: it may contain values without end. Two range sets are equal if
 * their {@linkplain #ranges() ranges} are.
 *
 * @param <C> the type of the values
 * @since 0.3.0
 */
public interface RangeSet<C extends Comparable<? super C>> {

    /**
     * Returns whether this range set contains a value.
     *
     * @param value the value
     * @return {@code true} if a range of this range set contains {@code value}
     */
    boolean contains(C value);

    /**
     * Returns the range of this range set that contains a value.
     *
     * @param value the value
     * @return the range that contains {@code value}, or nothing if this range set does not contain it
     */
    Optional<Range<C>> rangeContaining(C value);

    /**
     * Returns whether a range of this range set {@linkplain Range#encloses encloses} a range.
     *
     * @param range the range
     * @return {@code true} if the bounds of {@code range} are within the bounds of one range of this range set
     */
    boolean encloses(Range<C> range);

    /**
     * Returns whether a range has values in this range set.
     *
     * @param range the range
     * @return {@code true} if the {@linkplain Range#intersection intersection} of {@code range} and a range of this
     *     range set is not empty
     */
    boolean intersects(Range<C> range);

    /**
     * Returns whether this range set contains no value.
     *
     * @return {@code true} if this range set has no range
     */
    boolean isEmpty();

    /**
     * Returns the smallest range that encloses all the ranges of this range set.
     *
     * @return the range from the lowest to the highest bound of this range set, or nothing if it is empty
     */
    Optional<Range<C>> span();

    /**
     * Adds the values of a range to this range set. The range is joined with the ranges it overlaps or is adjacent to.
     *
     * @param range the range to add
     */
    void add(Range<C> range);

    /**
     * Removes the values of a range from this range set. The ranges it overlaps are shortened, or split in two.
     *
     * @param range the range to remove
     */
    void remove(Range<C> range);

    /**
     * Adds the values of another range set to this one.
     *
     * @param other the range set whose ranges to add
     */
    void addAll(RangeSet<C> other);

    /**
     * Removes the values of another range set from this one.
     *
     * @param other the range set whose ranges to remove
     */
    void removeAll(RangeSet<C> other);

    /** Removes all the values from this range set. */
    void clear();

    /**
     * Returns the ranges of this range set, from the lowest to the highest: they are not empty, and no two of them
     * overlap or are adjacent.
     *
     * @return an unmodifiable view of the ranges, which changes when this range set does
     */
    Set<Range<C>> ranges();

    /**
     * Returns the values that this range set does not contain.
     *
     * @return a new range set, which does not change when this one does
     */
    RangeSet<C> complement();

    /**
     * Returns whether an object is a range set with the same ranges as this one.
     *
     * @param o the object to compare with
     * @return {@code true} if {@code o} is a range set whose {@link #ranges()} equal those of this one
     */
    @Override
    boolean equals(@Nullable Object o);

    /**
     * Returns the hash code of the {@linkplain #ranges() ranges} of this range set.
     *
     * @return the hash code
     */
    @Override
    int hashCode();
}
