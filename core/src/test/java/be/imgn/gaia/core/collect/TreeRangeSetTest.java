package be.imgn.gaia.core.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class TreeRangeSetTest {

    private final TreeRangeSet<Integer> set = TreeRangeSet.create();

    @Test
    void startsEmpty() {
        assertThat(set.isEmpty()).isTrue();
        assertThat(set.ranges()).isEmpty();
        assertThat(set.span()).isEmpty();
        assertThat(set.contains(1)).isFalse();
        assertThat(set).hasToString("[]");
    }

    @Test
    void keepsItsRangesInAscendingOrder() {
        set.add(Range.closed(10, 12));
        set.add(Range.atMost(-5));
        set.add(Range.open(1, 3));

        assertThat(set.ranges()).containsExactly(Range.atMost(-5), Range.open(1, 3), Range.closed(10, 12));
        assertThat(set.isEmpty()).isFalse();
        assertThat(set).hasToString("[(-∞, -5], (1, 3), [10, 12]]");
    }

    @Test
    void joinsTheRangesThatOverlapOrAreAdjacent() {
        set.add(Range.closedOpen(1, 3));
        set.add(Range.closed(3, 5));
        assertThat(set.ranges()).containsExactly(Range.closed(1, 5));

        set.add(Range.open(5, 7));
        assertThat(set.ranges()).containsExactly(Range.closedOpen(1, 7));

        set.add(Range.closed(10, 12));
        set.add(Range.closed(20, 22));
        set.add(Range.closed(30, 32));
        set.add(Range.closed(6, 20));
        assertThat(set.ranges()).containsExactly(Range.closed(1, 22), Range.closed(30, 32));

        set.add(Range.closed(2, 4));
        assertThat(set.ranges()).containsExactly(Range.closed(1, 22), Range.closed(30, 32));

        set.add(Range.all());
        assertThat(set.ranges()).containsExactly(Range.all());
    }

    @Test
    void keepsApartTheRangesWithValuesBetweenThem() {
        set.add(Range.closed(1, 3));
        set.add(Range.closed(4, 6));
        set.add(Range.open(6, 8));
        set.add(Range.open(8, 9));

        assertThat(set.ranges()).containsExactly(Range.closed(1, 3), Range.closedOpen(4, 8), Range.open(8, 9));
    }

    @Test
    void ignoresEmptyRanges() {
        set.add(Range.closedOpen(3, 3));
        assertThat(set.isEmpty()).isTrue();

        set.add(Range.closed(1, 5));
        set.add(Range.openClosed(9, 9));
        set.remove(Range.closedOpen(3, 3));
        assertThat(set.ranges()).containsExactly(Range.closed(1, 5));
    }

    @Test
    void shortensAndSplitsTheRangesItRemovesFrom() {
        set.add(Range.closed(1, 10));

        set.remove(Range.closed(3, 5));
        assertThat(set.ranges()).containsExactly(Range.closedOpen(1, 3), Range.openClosed(5, 10));

        set.remove(Range.open(8, 9));
        assertThat(set.ranges()).containsExactly(Range.closedOpen(1, 3), Range.openClosed(5, 8), Range.closed(9, 10));

        set.remove(Range.atMost(1));
        set.remove(Range.atLeast(10));
        assertThat(set.ranges()).containsExactly(Range.open(1, 3), Range.openClosed(5, 8), Range.closedOpen(9, 10));

        set.remove(Range.closedOpen(2, 9));
        assertThat(set.ranges()).containsExactly(Range.open(1, 2), Range.closedOpen(9, 10));

        set.remove(Range.closed(3, 8));
        assertThat(set.ranges()).containsExactly(Range.open(1, 2), Range.closedOpen(9, 10));

        set.remove(Range.all());
        assertThat(set.isEmpty()).isTrue();
    }

    @Test
    void removesNothingFromAnAdjacentRange() {
        set.add(Range.closedOpen(1, 3));

        set.remove(Range.closed(3, 5));
        set.remove(Range.lessThan(1));

        assertThat(set.ranges()).containsExactly(Range.closedOpen(1, 3));
    }

    @Test
    void findsTheRangeOfAValue() {
        set.add(Range.closedOpen(1, 3));
        set.add(Range.openClosed(3, 5));
        set.add(Range.atLeast(10));

        assertThat(set.rangeContaining(1)).contains(Range.closedOpen(1, 3));
        assertThat(set.rangeContaining(5)).contains(Range.openClosed(3, 5));
        assertThat(set.rangeContaining(1_000)).contains(Range.atLeast(10));
        assertThat(set.rangeContaining(3)).isEmpty();
        assertThat(set.rangeContaining(0)).isEmpty();
        assertThat(set.rangeContaining(7)).isEmpty();
        assertThat(IntStream.rangeClosed(0, 11).filter(set::contains)).containsExactly(1, 2, 4, 5, 10, 11);
    }

    @Test
    void enclosesTheRangesWithinOneOfItsRanges() {
        set.add(Range.closedOpen(1, 5));
        set.add(Range.closed(7, 9));

        assertThat(set.encloses(Range.closedOpen(1, 5))).isTrue();
        assertThat(set.encloses(Range.open(2, 4))).isTrue();
        assertThat(set.encloses(Range.closed(8, 9))).isTrue();
        assertThat(set.encloses(Range.closedOpen(3, 3))).isTrue();
        assertThat(set.encloses(Range.closed(1, 5))).isFalse();
        assertThat(set.encloses(Range.closed(4, 8))).isFalse();
        assertThat(set.encloses(Range.closed(5, 6))).isFalse();
        assertThat(set.encloses(Range.atMost(3))).isFalse();
    }

    @Test
    void intersectsTheRangesItSharesValuesWith() {
        set.add(Range.closedOpen(1, 5));
        set.add(Range.closed(7, 9));

        assertThat(set.intersects(Range.closed(4, 6))).isTrue();
        assertThat(set.intersects(Range.closed(5, 7))).isTrue();
        assertThat(set.intersects(Range.atLeast(9))).isTrue();
        assertThat(set.intersects(Range.all())).isTrue();
        assertThat(set.intersects(Range.closedOpen(5, 7))).isFalse();
        assertThat(set.intersects(Range.lessThan(1))).isFalse();
        assertThat(set.intersects(Range.greaterThan(9))).isFalse();
        assertThat(set.intersects(Range.closedOpen(3, 3))).isFalse();
    }

    @Test
    void spansFromItsLowestToItsHighestBound() {
        set.add(Range.open(1, 3));
        assertThat(set.span()).contains(Range.open(1, 3));

        set.add(Range.atLeast(10));
        assertThat(set.span()).contains(Range.greaterThan(1));
    }

    @Test
    void complementsItsValues() {
        assertThat(set.complement().ranges()).containsExactly(Range.all());

        set.add(Range.closedOpen(1, 3));
        set.add(Range.greaterThan(10));
        var complement = set.complement();

        assertThat(complement.ranges()).containsExactly(Range.lessThan(1), Range.closed(3, 10));
        assertThat(complement.complement()).isEqualTo(set);

        set.clear();
        assertThat(complement.ranges()).containsExactly(Range.lessThan(1), Range.closed(3, 10));

        set.add(Range.all());
        assertThat(set.complement().isEmpty()).isTrue();
    }

    @Test
    void addsAndRemovesAnotherRangeSet() {
        TreeRangeSet<Integer> other = TreeRangeSet.create();
        other.add(Range.closed(2, 4));
        other.add(Range.closed(8, 12));
        set.add(Range.closed(1, 3));
        set.add(Range.closed(6, 9));

        set.addAll(other);
        assertThat(set.ranges()).containsExactly(Range.closed(1, 4), Range.closed(6, 12));

        set.removeAll(other);
        assertThat(set.ranges()).containsExactly(Range.closedOpen(1, 2), Range.closedOpen(6, 8));

        set.addAll(set);
        assertThat(set.ranges()).containsExactly(Range.closedOpen(1, 2), Range.closedOpen(6, 8));

        set.removeAll(set);
        assertThat(set.isEmpty()).isTrue();
    }

    @Test
    void viewsItsRangesAsAnUnmodifiableSet() {
        var ranges = set.ranges();
        set.add(Range.closed(1, 3));
        set.add(Range.closed(5, 7));

        assertThat(ranges).hasSize(2).isEqualTo(Set.of(Range.closed(1, 3), Range.closed(5, 7)));
        assertThat(ranges.contains(Range.closed(1, 3))).isTrue();
        assertThat(ranges.contains(Range.closed(1, 2))).isFalse();
        assertThat(ranges.contains(Range.closed(2, 3))).isFalse();
        Object rangeOfOtherValues = Range.closed("a", "b");
        Object notARange = "[1, 3]";
        assertThat(ranges.contains(rangeOfOtherValues)).isFalse();
        assertThat(ranges.contains(notARange)).isFalse();
        assertThat(ranges.contains(null)).isFalse();
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> ranges.add(Range.closed(8, 9)));
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(ranges::clear);
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> {
            var iterator = ranges.iterator();
            iterator.next();
            iterator.remove();
        });
    }

    @Test
    void failsFastWhenItChangesDuringAnIteration() {
        set.add(Range.closed(1, 3));
        set.add(Range.closed(5, 7));
        var iterator = set.ranges().iterator();
        iterator.next();

        set.add(Range.closed(9, 10));

        assertThatExceptionOfType(ConcurrentModificationException.class).isThrownBy(iterator::next);
    }

    @Test
    void equalsTheRangeSetsWithTheSameRanges() {
        TreeRangeSet<Integer> other = TreeRangeSet.create();
        set.add(Range.closedOpen(1, 3));
        set.add(Range.closed(3, 5));
        other.add(Range.closed(1, 5));

        assertThat(set).isEqualTo(other).hasSameHashCodeAs(other);

        other.remove(Range.closed(5, 5));
        assertThat(set).isNotEqualTo(other).isNotEqualTo(set.ranges()).isNotEqualTo(null);
    }

    // Passing null is the point.
    @Test
    @SuppressWarnings("NullAway")
    void rejectsNull() {
        assertThatNullPointerException().isThrownBy(() -> set.contains(null));
        assertThatNullPointerException().isThrownBy(() -> set.rangeContaining(null));
        assertThatNullPointerException().isThrownBy(() -> set.encloses(null));
        assertThatNullPointerException().isThrownBy(() -> set.intersects(null));
        assertThatNullPointerException().isThrownBy(() -> set.add(null));
        assertThatNullPointerException().isThrownBy(() -> set.remove(null));
        assertThatNullPointerException().isThrownBy(() -> set.addAll(null));
        assertThatNullPointerException().isThrownBy(() -> set.removeAll(null));
    }

    @Test
    void containsTheSameValuesAsAddingAndRemovingThemOneByOne() {
        var random = new Random(42);
        for (var round = 0; round < 200; round++) {
            TreeRangeSet<Integer> ranges = TreeRangeSet.create();
            var values = new boolean[40];
            for (var step = 0; step < 30; step++) {
                var range = randomRange(random, values.length);
                var adding = random.nextBoolean();
                if (adding) {
                    ranges.add(range);
                } else {
                    ranges.remove(range);
                }
                for (var value = 0; value < values.length; value++) {
                    if (range.contains(value)) {
                        values[value] = adding;
                    }
                }
                for (var value = 0; value < values.length; value++) {
                    assertThat(ranges.contains(value)).isEqualTo(values[value]);
                    assertThat(ranges.complement().contains(value)).isNotEqualTo(values[value]);
                }
                assertThat(ranges.intersects(range)).isEqualTo(adding && !range.isEmpty());
                if (!range.isEmpty()) {
                    assertThat(ranges.encloses(range)).isEqualTo(adding);
                }
                assertNoRangeIsEmptyOrConnectedToTheNext(List.copyOf(ranges.ranges()));
            }
        }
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

    private static void assertNoRangeIsEmptyOrConnectedToTheNext(List<Range<Integer>> ranges) {
        for (var i = 0; i < ranges.size(); i++) {
            assertThat(ranges.get(i).isEmpty()).isFalse();
            if (i > 0) {
                assertThat(ranges.get(i - 1).isConnected(ranges.get(i))).isFalse();
                assertThat(ranges.get(i - 1).span(ranges.get(i)).lower())
                        .isEqualTo(ranges.get(i - 1).lower());
            }
        }
    }
}
