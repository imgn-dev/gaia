package be.imgn.gaia.core.graph;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import be.imgn.gaia.core.graph.ShortestPaths.DoublePath;
import be.imgn.gaia.core.graph.ShortestPaths.LongPath;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ShortestPathsTest {

    private static final int SIZE = 20;

    private static ValueGraph<String, Integer> roads() {
        var roads = HashValueGraph.<String, Integer>undirected();
        roads.putEdgeValue("Brussels", "Ghent", 56);
        roads.putEdgeValue("Ghent", "Bruges", 50);
        roads.putEdgeValue("Brussels", "Bruges", 110);
        roads.putEdgeValue("Brussels", "Antwerp", 45);
        roads.putEdgeValue("Antwerp", "Bruges", 90);
        roads.addNode("Namur");
        return roads;
    }

    record Point(int x, int y) {

        List<Point> neighbours() {
            var neighbours = new ArrayList<Point>();
            for (var step : List.of(new Point(1, 0), new Point(0, 1), new Point(-1, 0), new Point(0, -1))) {
                var next = new Point(x + step.x, y + step.y);
                if (next.x >= 0 && next.x <= SIZE && next.y >= 0 && next.y <= SIZE) {
                    neighbours.add(next);
                }
            }
            return neighbours;
        }

        int distanceTo(Point other) {
            return Math.abs(x - other.x) + Math.abs(y - other.y);
        }
    }

    @Nested
    class FewestEdges {

        @Test
        void findsAPathWithTheFewestEdges() {
            var roads = roads();

            assertThat(ShortestPaths.shortestPath(List.of("Namur", "Ghent"), roads, "Antwerp"::equals))
                    .hasValue(List.of("Ghent", "Brussels", "Antwerp"));
        }

        @Test
        void findsAPathOfOneNodeFromATarget() {
            assertThat(ShortestPaths.shortestPath(List.of("Ghent"), roads(), "Ghent"::equals))
                    .hasValue(List.of("Ghent"));
        }

        @Test
        void findsNoPathToATargetThatCannotBeReached() {
            assertThat(ShortestPaths.shortestPath(List.of("Ghent"), roads(), "Namur"::equals))
                    .isEmpty();
        }

        @Test
        void searchesAnInfiniteGraph() {
            SuccessorsFunction<Integer> steps = n -> List.of(n + 1, n * 2);

            assertThat(ShortestPaths.shortestPath(List.of(1), steps, n -> n == 10))
                    .hasValue(List.of(1, 2, 4, 5, 10));
        }
    }

    @Nested
    class LongCosts {

        @Test
        void findsThePathWithTheSmallestCost() {
            var roads = roads();

            var path = ShortestPaths.shortestPathLong(
                    List.of("Brussels"),
                    roads,
                    (from, to) -> roads.edgeValue(from, to).orElseThrow(),
                    "Bruges"::equals);

            assertThat(path).hasValue(new LongPath<>(List.of("Brussels", "Ghent", "Bruges"), 106));
        }

        @Test
        void findsTheSameCostWithAnEstimate() {
            var start = new Point(0, 0);
            var end = new Point(SIZE, 0);
            var dijkstraSteps = new AtomicInteger();
            var aStarSteps = new AtomicInteger();

            var dijkstra = ShortestPaths.shortestPathLong(
                    List.of(start),
                    point -> {
                        dijkstraSteps.incrementAndGet();
                        return point.neighbours();
                    },
                    (from, to) -> 1,
                    end::equals);
            var aStar = ShortestPaths.shortestPathLong(
                    List.of(start),
                    point -> {
                        aStarSteps.incrementAndGet();
                        return point.neighbours();
                    },
                    (from, to) -> 1,
                    end::equals,
                    point -> point.distanceTo(end));

            assertThat(dijkstra)
                    .hasValueSatisfying(path -> assertThat(path.cost()).isEqualTo(SIZE));
            assertThat(aStar).hasValueSatisfying(path -> {
                assertThat(path.cost()).isEqualTo(SIZE);
                assertThat(path.nodes()).hasSize(SIZE + 1).startsWith(start).endsWith(end);
            });
            assertThat(aStarSteps.get()).isLessThan(dijkstraSteps.get());
        }

        @Test
        void searchesAnInfiniteGraph() {
            SuccessorsFunction<Long> steps = n -> List.of(n + 1, n * 2);

            assertThat(ShortestPaths.shortestPathLong(List.of(1L), steps, (from, to) -> to - from, n -> n == 10))
                    .hasValueSatisfying(path -> assertThat(path.cost()).isEqualTo(9));
        }

        @Test
        void findsThePathsToEveryNode() {
            var roads = roads();

            var tree = ShortestPaths.shortestPathsLong(
                    List.of("Brussels"),
                    roads,
                    (from, to) -> roads.edgeValue(from, to).orElseThrow());

            assertThat(tree.nodes()).containsExactly("Brussels", "Antwerp", "Ghent", "Bruges");
            assertThat(tree.distance("Bruges")).hasValue(106);
            assertThat(tree.distance("Brussels")).hasValue(0);
            assertThat(tree.distance("Namur")).isEmpty();
            assertThat(tree.pathTo("Bruges")).hasValue(new LongPath<>(List.of("Brussels", "Ghent", "Bruges"), 106));
            assertThat(tree.pathTo("Brussels")).hasValue(new LongPath<>(List.of("Brussels"), 0));
            assertThat(tree.pathTo("Namur")).isEmpty();
        }

        @Test
        void rejectsANegativeCost() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> ShortestPaths.shortestPathsLong(List.of("a"), node -> List.of("b"), (u, v) -> -1))
                    .withMessage("Negative cost from a to b: -1");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> ShortestPaths.shortestPathLong(
                            List.of("a"), node -> List.of("b"), (u, v) -> 1, "b"::equals, node -> -1))
                    .withMessage("Negative estimate for a: -1");
        }

        @Test
        void failsWhenACostOverflows() {
            SuccessorsFunction<Integer> chain = n -> List.of(n + 1);

            assertThatExceptionOfType(ArithmeticException.class)
                    .isThrownBy(() ->
                            ShortestPaths.shortestPathLong(List.of(0), chain, (u, v) -> Long.MAX_VALUE, n -> n == 3));
        }
    }

    @Nested
    class DoubleCosts {

        @Test
        void findsThePathWithTheSmallestCost() {
            var roads = roads();

            var path = ShortestPaths.shortestPathDouble(
                    List.of("Brussels"),
                    roads,
                    (from, to) -> roads.edgeValue(from, to).orElseThrow() / 2.0,
                    "Bruges"::equals);

            assertThat(path).hasValue(new DoublePath<>(List.of("Brussels", "Ghent", "Bruges"), 53));
        }

        @Test
        void findsTheSameCostWithAnEstimate() {
            var start = new Point(0, 0);
            var end = new Point(SIZE, SIZE);

            var aStar = ShortestPaths.shortestPathDouble(
                    List.of(start),
                    Point::neighbours,
                    (from, to) -> 0.5,
                    end::equals,
                    point -> point.distanceTo(end) / 2.0);

            assertThat(aStar).hasValueSatisfying(path -> assertThat(path.cost()).isEqualTo(SIZE));
        }

        @Test
        void findsThePathsToEveryNode() {
            var roads = roads();

            var tree = ShortestPaths.shortestPathsDouble(
                    List.of("Bruges"),
                    roads,
                    (from, to) -> roads.edgeValue(from, to).orElseThrow());

            assertThat(tree.nodes()).containsExactly("Bruges", "Ghent", "Antwerp", "Brussels");
            assertThat(tree.distance("Brussels")).hasValue(106);
            assertThat(tree.distance("Namur")).isEmpty();
            assertThat(tree.pathTo("Antwerp")).hasValue(new DoublePath<>(List.of("Bruges", "Antwerp"), 90));
            assertThat(tree.pathTo("Namur")).isEmpty();
        }

        @Test
        void rejectsACostThatIsNegativeOrNotANumber() {
            assertThatIllegalArgumentException()
                    .isThrownBy(
                            () -> ShortestPaths.shortestPathsDouble(List.of("a"), node -> List.of("b"), (u, v) -> -1))
                    .withMessage("Negative cost from a to b: -1.0");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> ShortestPaths.shortestPathDouble(
                            List.of("a"), node -> List.of("b"), (u, v) -> Double.NaN, "b"::equals))
                    .withMessage("Negative cost from a to b: NaN");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> ShortestPaths.shortestPathDouble(
                            List.of("a"), node -> List.of("b"), (u, v) -> 1, "b"::equals, node -> Double.NaN))
                    .withMessage("Negative estimate for a: NaN");
        }
    }

    @Nested
    class Paths {

        @Test
        void copyTheirNodes() {
            var nodes = new ArrayList<>(List.of("a", "b"));
            var path = new LongPath<>(nodes, 1);
            nodes.add("c");

            assertThat(path.nodes()).containsExactly("a", "b");
            assertThat(new DoublePath<>(nodes, 1.5).nodes()).containsExactly("a", "b", "c");
        }

        @Test
        void haveANodeAndACostThatIsNotNegative() {
            assertThatIllegalArgumentException().isThrownBy(() -> new LongPath<>(List.of(), 0));
            assertThatIllegalArgumentException().isThrownBy(() -> new LongPath<>(List.of("a"), -1));
            assertThatIllegalArgumentException().isThrownBy(() -> new DoublePath<>(List.of(), 0));
            assertThatIllegalArgumentException().isThrownBy(() -> new DoublePath<>(List.of("a"), Double.NaN));
        }
    }

    // Passing null is the point.
    @Nested
    class Arguments {

        @Test
        @SuppressWarnings("NullAway")
        void rejectsNulls() {
            SuccessorsFunction<String> none = node -> List.of();

            assertThatNullPointerException()
                    .isThrownBy(() -> ShortestPaths.shortestPath(null, none, "a"::equals))
                    .withMessage("starts");
            assertThatNullPointerException()
                    .isThrownBy(() -> ShortestPaths.shortestPath(List.of("a"), none, null))
                    .withMessage("target");
            assertThatNullPointerException()
                    .isThrownBy(() -> ShortestPaths.shortestPathLong(List.of("a"), none, null, "a"::equals))
                    .withMessage("cost");
            assertThatNullPointerException()
                    .isThrownBy(
                            () -> ShortestPaths.shortestPathLong(List.of("a"), none, (u, v) -> 1, "a"::equals, null))
                    .withMessage("estimate");
            assertThatNullPointerException()
                    .isThrownBy(() -> ShortestPaths.shortestPathsDouble(Arrays.asList("a", null), none, (u, v) -> 1))
                    .withMessage("A starting node is null");
            assertThatNullPointerException()
                    .isThrownBy(() -> ShortestPaths.shortestPathDouble(List.of("a"), null, (u, v) -> 1, "b"::equals))
                    .withMessage("successors");
            assertThatNullPointerException()
                    .isThrownBy(() -> ShortestPaths.shortestPathsLong(List.of("a"), none, (u, v) -> 1)
                            .distance(null))
                    .withMessage("node");
        }
    }
}
