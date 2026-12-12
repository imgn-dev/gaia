package be.imgn.gaia.core.collect;

import static be.imgn.gaia.core.collect.TreeRangeSet.opposite;
import static be.imgn.gaia.core.collect.TreeRangeSet.overlap;
import static java.util.Objects.requireNonNull;

import be.imgn.gaia.core.collect.Range.Bound;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;

/**
 * A modifiable range map backed by a {@link TreeMap}.
 *
 * <ul>
 *   <li>It rejects {@code null} values.
 *   <li>Finding the value of a key takes a time logarithmic in the number of ranges. Mapping or removing a range does
 *       too, plus a time proportional to the number of ranges it overlaps.
 *   <li>The iterators of the views of {@link #asMap()} fail fast when a range is added or removed while they iterate.
 *   <li>It is not thread-safe.
 * </ul>
 *
 * @param <C> the type of the values of the ranges
 * @param <V> the type of the mapped values
 * @since 0.3.0
 */
public final class TreeRangeMap<C extends Comparable<? super C>, V> implements RangeMap<C, V> {

    // Each mapping, by its range. The ranges don't overlap, so their lower bounds order them and find them.
    private final TreeMap<Range<C>, Map.Entry<Range<C>, V>> entries =
            new TreeMap<>((first, second) -> Range.compare(first.lower(), true, second.lower(), true));

    private final Map<Range<C>, V> view = new AsMap();

    private TreeRangeMap() {}

    /**
     * Creates an empty range map.
     *
     * @param <C> the type of the values of the ranges
     * @param <V> the type of the mapped values
     * @return a new range map
     */
    public static <C extends Comparable<? super C>, V> TreeRangeMap<C, V> create() {
        return new TreeRangeMap<>();
    }

    @Override
    public Optional<V> get(C key) {
        return entry(key).map(Map.Entry::getValue);
    }

    @Override
    public Optional<Map.Entry<Range<C>, V>> entry(C key) {
        requireNonNull(key, "key");
        // The range that contains the key starts at the key or below it.
        return Optional.ofNullable(entries.floorEntry(Range.closed(key, key)))
                .map(Map.Entry::getValue)
                .filter(entry -> entry.getKey().contains(key));
    }

    @Override
    public boolean isEmpty() {
        return entries.isEmpty();
    }

    @Override
    public Optional<Range<C>> span() {
        if (entries.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(
                new Range<>(entries.firstKey().lower(), entries.lastKey().upper()));
    }

    @Override
    public void put(Range<C> range, V value) {
        requireNonNull(range, "range");
        requireNonNull(value, "value");
        if (range.isEmpty()) {
            return;
        }
        remove(range);
        putInGap(range, value);
    }

    @Override
    public void merge(Range<C> range, V value, BiFunction<? super V, ? super V, ? extends V> function) {
        requireNonNull(range, "range");
        requireNonNull(value, "value");
        requireNonNull(function, "function");
        if (range.isEmpty()) {
            return;
        }
        // The new mappings, from the lowest to the highest: computed first, so that a function that throws changes
        // nothing.
        var merged = new ArrayList<Map.Entry<Range<C>, V>>();
        // Where the part of the range that is not merged yet starts, or null when nothing is left of it.
        @Nullable Bound<C> rest = range.lower();
        for (var overlapped : overlapping(range)) {
            var common = overlapped.getKey().intersection(range).orElseThrow();
            if (Range.compare(requireNonNull(rest), true, common.lower(), true) < 0) {
                merged.add(Map.entry(new Range<>(rest, opposite(common.lower())), value));
            }
            merged.add(Map.entry(
                    common, requireNonNull(function.apply(overlapped.getValue(), value), "function returned null")));
            rest = common.upper() instanceof Bound.Unbounded<C> ? null : opposite(common.upper());
        }
        if (rest != null && Range.compare(rest, true, range.upper(), false) < 0) {
            merged.add(Map.entry(new Range<>(rest, range.upper()), value));
        }
        remove(range);
        merged.forEach(entry -> putInGap(entry.getKey(), entry.getValue()));
    }

    @Override
    public void remove(Range<C> range) {
        requireNonNull(range, "range");
        if (range.isEmpty()) {
            return;
        }
        for (var overlapped : overlapping(range)) {
            var mapped = overlapped.getKey();
            entries.remove(mapped);
            if (Range.compare(mapped.lower(), true, range.lower(), true) < 0) {
                var below = new Range<>(mapped.lower(), opposite(range.lower()));
                entries.put(below, Map.entry(below, overlapped.getValue()));
            }
            if (Range.compare(range.upper(), false, mapped.upper(), false) < 0) {
                var above = new Range<>(opposite(range.upper()), mapped.upper());
                entries.put(above, Map.entry(above, overlapped.getValue()));
            }
        }
    }

    @Override
    public void clear() {
        entries.clear();
    }

    @Override
    public Map<Range<C>, V> asMap() {
        return view;
    }

    @Override
    public boolean equals(@Nullable Object o) {
        return o instanceof RangeMap<?, ?> other && view.equals(other.asMap());
    }

    @Override
    public int hashCode() {
        return view.hashCode();
    }

    /**
     * Returns the ranges of this range map with their values, from the lowest range to the highest, such as {@code {[1,
     * 3)=foo, [5, +∞)=bar}}.
     *
     * @return this range map as text
     */
    @Override
    public String toString() {
        return view.toString();
    }

    /** Returns the mappings whose ranges have values in common with a range that is not empty, in order. */
    private List<Map.Entry<Range<C>, V>> overlapping(Range<C> range) {
        var overlapping = new ArrayList<Map.Entry<Range<C>, V>>();
        var floor = entries.floorEntry(range);
        if (floor != null && overlap(floor.getKey(), range)) {
            overlapping.add(floor.getValue());
        }
        for (var next : entries.tailMap(range, false).values()) {
            if (!overlap(next.getKey(), range)) {
                break;
            }
            overlapping.add(next);
        }
        return overlapping;
    }

    /** Maps a range that is not empty and overlaps no other, joined with the adjacent ranges of the same value. */
    private void putInGap(Range<C> range, V value) {
        var joined = range;
        var lower = entries.lowerEntry(range);
        if (lower != null
                && lower.getKey().isConnected(range)
                && lower.getValue().getValue().equals(value)) {
            joined = joined.span(lower.getKey());
            entries.remove(lower.getKey());
        }
        var higher = entries.higherEntry(range);
        if (higher != null
                && higher.getKey().isConnected(range)
                && higher.getValue().getValue().equals(value)) {
            joined = joined.span(higher.getKey());
            entries.remove(higher.getKey());
        }
        entries.put(joined, Map.entry(joined, value));
    }

    private final class AsMap extends AbstractMap<Range<C>, V> {

        private final Set<Map.Entry<Range<C>, V>> entrySet = new AbstractSet<>() {

            @Override
            public Iterator<Map.Entry<Range<C>, V>> iterator() {
                return Collections.unmodifiableCollection(entries.values()).iterator();
            }

            @Override
            public int size() {
                return entries.size();
            }
        };

        @Override
        public Set<Map.Entry<Range<C>, V>> entrySet() {
            return entrySet;
        }

        @Override
        public boolean containsKey(@Nullable Object key) {
            return get(key) != null;
        }

        @Override
        public @Nullable V get(@Nullable Object key) {
            if (!(key instanceof Range<?>)) {
                return null;
            }
            try {
                // The map finds the range with the same lower bound, whatever its upper bound.
                var entry = entries.get(key);
                return entry != null && entry.getKey().equals(key) ? entry.getValue() : null;
            } catch (ClassCastException _) {
                // A range of values that don't compare with those of this range map.
                return null;
            }
        }
    }
}
