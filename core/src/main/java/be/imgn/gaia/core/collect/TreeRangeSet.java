package be.imgn.gaia.core.collect;

import static java.util.Objects.requireNonNull;

import be.imgn.gaia.core.collect.Range.Bound;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * A modifiable range set backed by a {@link TreeMap}.
 *
 * <ul>
 *   <li>Finding the range of a value takes a time logarithmic in the number of ranges. Adding or removing a range does
 *       too, plus a time proportional to the number of ranges it joins or removes.
 *   <li>The iterators of {@link #ranges()} fail fast when a range is added or removed while they iterate.
 *   <li>It is not thread-safe.
 * </ul>
 *
 * @param <C> the type of the values
 * @since 0.3.0
 */
public final class TreeRangeSet<C extends Comparable<? super C>> implements RangeSet<C> {

    // Each range, by itself. The ranges don't overlap, so their lower bounds order them and find them.
    private final TreeMap<Range<C>, Range<C>> ranges =
            new TreeMap<>((first, second) -> Range.compare(first.lower(), true, second.lower(), true));

    private final Set<Range<C>> view = new Ranges();

    private TreeRangeSet() {}

    /**
     * Creates an empty range set.
     *
     * @param <C> the type of the values
     * @return a new range set
     */
    public static <C extends Comparable<? super C>> TreeRangeSet<C> create() {
        return new TreeRangeSet<>();
    }

    @Override
    public boolean contains(C value) {
        return rangeContaining(value).isPresent();
    }

    @Override
    public Optional<Range<C>> rangeContaining(C value) {
        requireNonNull(value, "value");
        // The range that contains the value starts at the value or below it.
        return Optional.ofNullable(ranges.floorKey(Range.closed(value, value))).filter(range -> range.contains(value));
    }

    @Override
    public boolean encloses(Range<C> range) {
        requireNonNull(range, "range");
        var floor = ranges.floorKey(range);
        return floor != null && floor.encloses(range);
    }

    @Override
    public boolean intersects(Range<C> range) {
        requireNonNull(range, "range");
        if (range.isEmpty()) {
            return false;
        }
        var floor = ranges.floorKey(range);
        var higher = ranges.higherKey(range);
        return (floor != null && overlap(floor, range)) || (higher != null && overlap(higher, range));
    }

    @Override
    public boolean isEmpty() {
        return ranges.isEmpty();
    }

    @Override
    public Optional<Range<C>> span() {
        if (ranges.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(
                new Range<>(ranges.firstKey().lower(), ranges.lastKey().upper()));
    }

    @Override
    public void add(Range<C> range) {
        requireNonNull(range, "range");
        if (range.isEmpty()) {
            return;
        }
        var joined = range;
        // Only the range that starts at or below the new one can reach it from below.
        var floor = ranges.floorKey(range);
        if (floor != null && floor.isConnected(range)) {
            joined = joined.span(floor);
            ranges.remove(floor);
        }
        var above = ranges.tailMap(range, false).keySet().iterator();
        while (above.hasNext()) {
            var next = above.next();
            if (!next.isConnected(range)) {
                break;
            }
            joined = joined.span(next);
            above.remove();
        }
        ranges.put(joined, joined);
    }

    @Override
    public void remove(Range<C> range) {
        requireNonNull(range, "range");
        if (range.isEmpty()) {
            return;
        }
        var overlapping = new ArrayList<Range<C>>();
        var floor = ranges.floorKey(range);
        if (floor != null && overlap(floor, range)) {
            overlapping.add(floor);
        }
        for (var next : ranges.tailMap(range, false).keySet()) {
            if (!overlap(next, range)) {
                break;
            }
            overlapping.add(next);
        }
        for (var overlapped : overlapping) {
            ranges.remove(overlapped);
            if (Range.compare(overlapped.lower(), true, range.lower(), true) < 0) {
                var below = new Range<>(overlapped.lower(), opposite(range.lower()));
                ranges.put(below, below);
            }
            if (Range.compare(range.upper(), false, overlapped.upper(), false) < 0) {
                var above = new Range<>(opposite(range.upper()), overlapped.upper());
                ranges.put(above, above);
            }
        }
    }

    @Override
    public void addAll(RangeSet<C> other) {
        requireNonNull(other, "other");
        // A copy, in case the other range set is this one.
        List.copyOf(other.ranges()).forEach(this::add);
    }

    @Override
    public void removeAll(RangeSet<C> other) {
        requireNonNull(other, "other");
        // A copy, in case the other range set is this one.
        List.copyOf(other.ranges()).forEach(this::remove);
    }

    @Override
    public void clear() {
        ranges.clear();
    }

    @Override
    public Set<Range<C>> ranges() {
        return view;
    }

    @Override
    public TreeRangeSet<C> complement() {
        var complement = new TreeRangeSet<C>();
        complement.add(Range.all());
        complement.removeAll(this);
        return complement;
    }

    @Override
    public boolean equals(@Nullable Object o) {
        return o instanceof RangeSet<?> other && view.equals(other.ranges());
    }

    @Override
    public int hashCode() {
        return view.hashCode();
    }

    /**
     * Returns the ranges of this range set, from the lowest to the highest, such as {@code [[1, 3), [5, +∞)]}.
     *
     * @return this range set as text
     */
    @Override
    public String toString() {
        return view.toString();
    }

    /** Returns whether two ranges, neither of them empty, have values in common. */
    private static <C extends Comparable<? super C>> boolean overlap(Range<C> first, Range<C> second) {
        return Range.compare(first.lower(), true, second.upper(), false) < 0
                && Range.compare(second.lower(), true, first.upper(), false) < 0;
    }

    /** Returns the bound that ends a range where a range with the given bound starts, or the other way round. */
    private static <C> Bound<C> opposite(Bound<C> bound) {
        return switch (bound) {
            case Bound.Closed<C>(var endpoint) -> new Bound.Open<>(endpoint);
            case Bound.Open<C>(var endpoint) -> new Bound.Closed<>(endpoint);
            case Bound.Unbounded<C>() -> throw new AssertionError("no range beyond an absent bound");
        };
    }

    private final class Ranges extends AbstractSet<Range<C>> {

        @Override
        public Iterator<Range<C>> iterator() {
            return Collections.unmodifiableCollection(ranges.values()).iterator();
        }

        @Override
        public int size() {
            return ranges.size();
        }

        @Override
        public boolean contains(@Nullable Object o) {
            if (!(o instanceof Range<?>)) {
                return false;
            }
            try {
                // The map finds the range with the same lower bound, whatever its upper bound.
                return o.equals(ranges.get(o));
            } catch (ClassCastException _) {
                // A range of values that don't compare with those of this range set.
                return false;
            }
        }
    }
}
