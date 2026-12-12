package be.imgn.gaia.core.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.entry;

import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class TreeRangeMapTest {

    private final TreeRangeMap<Integer, String> map = TreeRangeMap.create();

    @Test
    void startsEmpty() {
        assertThat(map.isEmpty()).isTrue();
        assertThat(map.asMap()).isEmpty();
        assertThat(map.span()).isEmpty();
        assertThat(map.get(1)).isEmpty();
        assertThat(map.entry(1)).isEmpty();
        assertThat(map).hasToString("{}");
    }

    @Test
    void keepsItsRangesInAscendingOrder() {
        map.put(Range.closed(10, 12), "foo");
        map.put(Range.atMost(-5), "bar");
        map.put(Range.open(1, 3), "baz");

        assertThat(map.asMap())
                .containsExactly(
                        entry(Range.atMost(-5), "bar"),
                        entry(Range.open(1, 3), "baz"),
                        entry(Range.closed(10, 12), "foo"));
        assertThat(map.isEmpty()).isFalse();
        assertThat(map).hasToString("{(-∞, -5]=bar, (1, 3)=baz, [10, 12]=foo}");
    }

    @Test
    void findsTheValueAndTheRangeOfAKey() {
        map.put(Range.closedOpen(1, 3), "foo");
        map.put(Range.openClosed(3, 5), "bar");
        map.put(Range.atLeast(10), "baz");

        assertThat(map.get(1)).contains("foo");
        assertThat(map.get(5)).contains("bar");
        assertThat(map.get(1_000)).contains("baz");
        assertThat(map.get(3)).isEmpty();
        assertThat(map.get(0)).isEmpty();
        assertThat(map.get(7)).isEmpty();
        assertThat(map.entry(4)).contains(entry(Range.openClosed(3, 5), "bar"));
        assertThat(map.entry(3)).isEmpty();
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> map.entry(4).orElseThrow().setValue("qux"));
    }

    @Test
    void replacesWhatARangeOverlaps() {
        map.put(Range.closed(1, 10), "foo");
        map.put(Range.closed(20, 30), "bar");

        map.put(Range.closed(3, 5), "baz");
        assertThat(map.asMap())
                .containsExactly(
                        entry(Range.closedOpen(1, 3), "foo"),
                        entry(Range.closed(3, 5), "baz"),
                        entry(Range.openClosed(5, 10), "foo"),
                        entry(Range.closed(20, 30), "bar"));

        map.put(Range.closedOpen(4, 25), "qux");
        assertThat(map.asMap())
                .containsExactly(
                        entry(Range.closedOpen(1, 3), "foo"),
                        entry(Range.closedOpen(3, 4), "baz"),
                        entry(Range.closedOpen(4, 25), "qux"),
                        entry(Range.closed(25, 30), "bar"));

        map.put(Range.all(), "all");
        assertThat(map.asMap()).containsExactly(entry(Range.all(), "all"));
    }

    @Test
    void joinsTheAdjacentRangesOfEqualValues() {
        map.put(Range.closedOpen(1, 3), "foo");
        map.put(Range.closed(3, 5), new String("foo"));
        assertThat(map.asMap()).containsExactly(entry(Range.closed(1, 5), "foo"));

        map.put(Range.open(5, 7), "bar");
        map.put(Range.closed(9, 11), "foo");
        assertThat(map.asMap())
                .containsExactly(
                        entry(Range.closed(1, 5), "foo"),
                        entry(Range.open(5, 7), "bar"),
                        entry(Range.closed(9, 11), "foo"));

        map.put(Range.open(5, 9), "foo");
        assertThat(map.asMap()).containsExactly(entry(Range.closed(1, 11), "foo"));

        map.put(Range.closed(4, 6), "foo");
        assertThat(map.asMap()).containsExactly(entry(Range.closed(1, 11), "foo"));
    }

    @Test
    void keepsApartTheRangesWithValuesBetweenThem() {
        map.put(Range.closed(1, 3), "foo");
        map.put(Range.closed(4, 6), "foo");
        map.put(Range.open(6, 8), "foo");

        assertThat(map.asMap()).containsExactly(entry(Range.closed(1, 3), "foo"), entry(Range.closedOpen(4, 8), "foo"));
    }

    @Test
    void ignoresEmptyRanges() {
        map.put(Range.closedOpen(3, 3), "foo");
        map.merge(Range.openClosed(3, 3), "foo", String::concat);
        assertThat(map.isEmpty()).isTrue();

        map.put(Range.closed(1, 5), "bar");
        map.put(Range.closedOpen(3, 3), "foo");
        map.merge(Range.closedOpen(3, 3), "foo", String::concat);
        map.remove(Range.closedOpen(3, 3));
        assertThat(map.asMap()).containsExactly(entry(Range.closed(1, 5), "bar"));
    }

    @Test
    void shortensAndSplitsTheRangesItRemovesFrom() {
        map.put(Range.closed(1, 10), "foo");
        map.put(Range.closed(20, 30), "bar");

        map.remove(Range.closed(3, 5));
        assertThat(map.asMap())
                .containsExactly(
                        entry(Range.closedOpen(1, 3), "foo"),
                        entry(Range.openClosed(5, 10), "foo"),
                        entry(Range.closed(20, 30), "bar"));

        map.remove(Range.open(2, 25));
        assertThat(map.asMap()).containsExactly(entry(Range.closed(1, 2), "foo"), entry(Range.closed(25, 30), "bar"));

        map.remove(Range.closed(3, 24));
        map.remove(Range.lessThan(1));
        assertThat(map.asMap()).containsExactly(entry(Range.closed(1, 2), "foo"), entry(Range.closed(25, 30), "bar"));

        map.remove(Range.all());
        assertThat(map.isEmpty()).isTrue();
    }

    @Test
    void mergesAValueWithThoseOfTheRangesItOverlaps() {
        TreeRangeMap<Integer, Integer> load = TreeRangeMap.create();

        load.merge(Range.closedOpen(9, 12), 2, Integer::sum);
        load.merge(Range.closedOpen(11, 14), 3, Integer::sum);
        assertThat(load.asMap())
                .containsExactly(
                        entry(Range.closedOpen(9, 11), 2),
                        entry(Range.closedOpen(11, 12), 5),
                        entry(Range.closedOpen(12, 14), 3));

        load.merge(Range.closedOpen(20, 22), 1, Integer::sum);
        load.merge(Range.all(), 10, Integer::sum);
        assertThat(load.asMap())
                .containsExactly(
                        entry(Range.lessThan(9), 10),
                        entry(Range.closedOpen(9, 11), 12),
                        entry(Range.closedOpen(11, 12), 15),
                        entry(Range.closedOpen(12, 14), 13),
                        entry(Range.closedOpen(14, 20), 10),
                        entry(Range.closedOpen(20, 22), 11),
                        entry(Range.atLeast(22), 10));
    }

    @Test
    void givesTheFunctionTheValueOfTheMapThenTheNewOne() {
        map.put(Range.closed(1, 5), "old");

        map.merge(Range.closed(3, 8), "new", (mapped, given) -> mapped + "+" + given);

        assertThat(map.asMap())
                .containsExactly(
                        entry(Range.closedOpen(1, 3), "old"),
                        entry(Range.closed(3, 5), "old+new"),
                        entry(Range.openClosed(5, 8), "new"));
    }

    @Test
    void joinsTheRangesThatAMergeMakesEqual() {
        TreeRangeMap<Integer, Integer> highest = TreeRangeMap.create();
        highest.put(Range.closedOpen(1, 3), 5);
        highest.put(Range.closedOpen(3, 6), 2);
        highest.put(Range.closedOpen(8, 9), 1);

        highest.merge(Range.closedOpen(2, 10), 5, Math::max);

        assertThat(highest.asMap()).containsExactly(entry(Range.closedOpen(1, 10), 5));
    }

    @Test
    void changesNothingWhenTheFunctionOfAMergeFails() {
        map.put(Range.closed(1, 5), "foo");
        map.put(Range.closed(7, 9), "bar");
        var before = Map.copyOf(map.asMap());

        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> map.merge(Range.closed(0, 8), "baz", (mapped, given) -> {
                    if (mapped.equals("bar")) {
                        throw new IllegalStateException("bar");
                    }
                    return given;
                }));
        assertThatNullPointerException()
                .isThrownBy(() -> map.merge(Range.closed(0, 8), "baz", (mapped, given) -> nullValue()));

        assertThat(map.asMap()).isEqualTo(before);
    }

    @Test
    void spansFromItsLowestToItsHighestBound() {
        map.put(Range.open(1, 3), "foo");
        assertThat(map.span()).contains(Range.open(1, 3));

        map.put(Range.atLeast(10), "bar");
        assertThat(map.span()).contains(Range.greaterThan(1));

        map.clear();
        assertThat(map.span()).isEmpty();
    }

    @Test
    void viewsItsMappingsAsAnUnmodifiableMap() {
        var view = map.asMap();
        map.put(Range.closed(1, 3), "foo");
        map.put(Range.closed(5, 7), "bar");
        Object rangeOfOtherValues = Range.closed("a", "b");
        Object notARange = "[1, 3]";

        assertThat(view).hasSize(2).isEqualTo(Map.of(Range.closed(1, 3), "foo", Range.closed(5, 7), "bar"));
        assertThat(view.get(Range.closed(1, 3))).isEqualTo("foo");
        assertThat(view.get(Range.closed(1, 2))).isNull();
        assertThat(view.get(Range.closed(2, 3))).isNull();
        assertThat(view.get(rangeOfOtherValues)).isNull();
        assertThat(view.get(notARange)).isNull();
        assertThat(view.get(null)).isNull();
        assertThat(view.containsKey(Range.closed(5, 7))).isTrue();
        assertThat(view.containsKey(Range.closed(5, 8))).isFalse();
        assertThat(view.containsValue("bar")).isTrue();
        assertThat(view.keySet()).containsExactly(Range.closed(1, 3), Range.closed(5, 7));
        assertThat(view.values()).containsExactly("foo", "bar");
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> view.put(Range.closed(8, 9), "baz"));
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(view::clear);
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> view.remove(Range.closed(1, 3)));
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> view.entrySet().iterator().next().setValue("baz"));
    }

    @Test
    void failsFastWhenItChangesDuringAnIteration() {
        map.put(Range.closed(1, 3), "foo");
        map.put(Range.closed(5, 7), "bar");
        var iterator = map.asMap().entrySet().iterator();
        iterator.next();

        map.put(Range.closed(9, 10), "baz");

        assertThatExceptionOfType(ConcurrentModificationException.class).isThrownBy(iterator::next);
    }

    @Test
    void equalsTheRangeMapsWithTheSameMappings() {
        TreeRangeMap<Integer, String> other = TreeRangeMap.create();
        map.put(Range.closedOpen(1, 3), "foo");
        map.put(Range.closed(3, 5), "foo");
        other.put(Range.closed(1, 5), "foo");

        assertThat(map).isEqualTo(other).hasSameHashCodeAs(other);

        other.put(Range.closed(5, 5), "bar");
        assertThat(map).isNotEqualTo(other).isNotEqualTo(map.asMap()).isNotEqualTo(null);
    }

    // Passing null is the point.
    @Test
    @SuppressWarnings("NullAway")
    void rejectsNull() {
        assertThatNullPointerException().isThrownBy(() -> map.get(null));
        assertThatNullPointerException().isThrownBy(() -> map.entry(null));
        assertThatNullPointerException().isThrownBy(() -> map.put(null, "foo"));
        assertThatNullPointerException().isThrownBy(() -> map.put(Range.closed(1, 3), null));
        assertThatNullPointerException().isThrownBy(() -> map.merge(null, "foo", String::concat));
        assertThatNullPointerException().isThrownBy(() -> map.merge(Range.closed(1, 3), null, String::concat));
        assertThatNullPointerException().isThrownBy(() -> map.merge(Range.closed(1, 3), "foo", null));
        assertThatNullPointerException().isThrownBy(() -> map.remove(null));
        assertThat(map.isEmpty()).isTrue();
    }

    @Test
    void mapsTheSameValuesAsMappingThemOneByOne() {
        var random = new Random(42);
        for (var round = 0; round < 200; round++) {
            TreeRangeMap<Integer, Integer> ranges = TreeRangeMap.create();
            var values = new Integer[40];
            for (var step = 0; step < 30; step++) {
                var range = randomRange(random, values.length);
                var given = random.nextInt(3);
                var operation = random.nextInt(3);
                switch (operation) {
                    case 0 -> ranges.put(range, given);
                    case 1 -> ranges.merge(range, given, Integer::sum);
                    default -> ranges.remove(range);
                }
                for (var key = 0; key < values.length; key++) {
                    if (range.contains(key)) {
                        values[key] = switch (operation) {
                            case 0 -> given;
                            case 1 -> values[key] == null ? given : values[key] + given;
                            default -> null;
                        };
                    }
                }
                for (var key = 0; key < values.length; key++) {
                    assertThat(ranges.get(key).orElse(null)).isEqualTo(values[key]);
                }
                assertNoRangeIsEmptyOrCouldJoinTheNext(ranges);
            }
        }
    }

    // Hides from the compiler that the value is null.
    @SuppressWarnings("NullAway")
    private static String nullValue() {
        return null;
    }

    private static Range<Integer> randomRange(Random random, int bound) {
        var first = random.nextInt(bound);
        var second = random.nextInt(bound);
        var lower = Math.min(first, second);
        var upper = Math.max(first, second);
        return switch (random.nextInt(6)) {
            case 0 -> Range.closed(lower, upper);
            case 1 -> Range.closedOpen(lower, upper);
            case 2 -> Range.openClosed(lower, upper);
            case 3 -> lower < upper ? Range.open(lower, upper) : Range.closed(lower, upper);
            case 4 -> Range.atLeast(lower);
            default -> Range.lessThan(upper);
        };
    }

    private static void assertNoRangeIsEmptyOrCouldJoinTheNext(TreeRangeMap<Integer, Integer> ranges) {
        var entries = new ArrayList<>(ranges.asMap().entrySet());
        for (var i = 0; i < entries.size(); i++) {
            var range = entries.get(i).getKey();
            assertThat(range.isEmpty()).isFalse();
            if (i > 0) {
                var previous = entries.get(i - 1);
                assertThat(previous.getKey().intersection(range).filter(common -> !common.isEmpty()))
                        .isEmpty();
                if (previous.getKey().isConnected(range)) {
                    assertThat(previous.getValue()).isNotEqualTo(entries.get(i).getValue());
                }
            }
        }
    }
}
