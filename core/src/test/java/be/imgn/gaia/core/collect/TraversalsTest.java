package be.imgn.gaia.core.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import be.imgn.gaia.core.collect.Traversals.Reached;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class TraversalsTest {

    // a -> b, c; b -> d; c -> d, a; d -> e
    private static final Map<String, List<String>> GRAPH =
            Map.of("a", List.of("b", "c"), "b", List.of("d"), "c", List.of("d", "a"), "d", List.of("e"));

    private static List<String> successors(String node) {
        return GRAPH.getOrDefault(node, List.of());
    }

    @Test
    void reachesEachNodeOnceAtItsDepth() {
        assertThat(Traversals.breadthFirst(List.of("a"), TraversalsTest::successors))
                .containsExactly(
                        new Reached<>("a", 0),
                        new Reached<>("b", 1),
                        new Reached<>("c", 1),
                        new Reached<>("d", 2),
                        new Reached<>("e", 3));
    }

    @Test
    void startsFromEveryStartingNodeAtDepthZero() {
        assertThat(Traversals.breadthFirst(List.of("d", "c", "d"), TraversalsTest::successors))
                .containsExactly(
                        new Reached<>("d", 0),
                        new Reached<>("c", 0),
                        new Reached<>("e", 1),
                        new Reached<>("a", 1),
                        new Reached<>("b", 2));
    }

    @Test
    void reachesNothingFromNoStartingNode() {
        assertThat(Traversals.breadthFirst(List.<String>of(), TraversalsTest::successors))
                .isEmpty();
    }

    @Test
    void givesTheDistanceToEveryReachableNode() {
        var distances = Traversals.breadthFirst(List.of("b"), TraversalsTest::successors)
                .collect(Collectors.toMap(Reached::node, Reached::depth));

        assertThat(distances).isEqualTo(Map.of("b", 0, "d", 1, "e", 2));
    }

    @Test
    void walksAnInfiniteGraphLazily() {
        var nodes = Traversals.breadthFirst(List.of(1), n -> List.of(n + 1, n * 2))
                .takeWhile(reached -> reached.depth() <= 2)
                .map(Reached::node)
                .toList();

        assertThat(nodes).containsExactly(1, 2, 3, 4);
    }

    @Test
    void asksForTheSuccessorsOfANodeWhenItMovesPastIt() {
        var asked = new ArrayList<String>();
        var stream = Traversals.breadthFirst(List.of("a"), node -> {
            asked.add(node);
            return successors(node);
        });

        var withinOneStep = stream.takeWhile(reached -> reached.depth() <= 1)
                .map(Reached::node)
                .toList();

        assertThat(withinOneStep).containsExactly("a", "b", "c");
        assertThat(asked).containsExactly("a", "b", "c");
    }

    @Test
    void walksTheValuesOfAMultimap() {
        var roads = HashSetMultimap.<String, String>create();
        for (var road : List.of(List.of("Brussels", "Ghent"), List.of("Ghent", "Bruges"))) {
            roads.put(road.get(0), road.get(1));
            roads.put(road.get(1), road.get(0));
        }

        assertThat(Traversals.breadthFirst(List.of("Bruges"), roads::get).map(Reached::node))
                .containsExactly("Bruges", "Ghent", "Brussels");
    }

    // Passing null is the point.
    @Test
    @SuppressWarnings("NullAway")
    void rejectsNulls() {
        assertThatNullPointerException()
                .isThrownBy(() -> Traversals.breadthFirst(null, TraversalsTest::successors))
                .withMessage("starts");
        assertThatNullPointerException()
                .isThrownBy(() -> Traversals.breadthFirst(List.of("a"), null))
                .withMessage("successors");
        assertThatNullPointerException()
                .isThrownBy(() -> Traversals.breadthFirst(Arrays.asList("a", null), TraversalsTest::successors))
                .withMessage("A starting node is null");
        assertThatNullPointerException()
                .isThrownBy(() ->
                        Traversals.breadthFirst(List.of("a"), node -> null).toList())
                .withMessage("The successors of a are null");
        assertThatNullPointerException()
                .isThrownBy(() -> Traversals.breadthFirst(List.of("a"), node -> Arrays.asList("b", null))
                        .toList())
                .withMessage("A successor of a is null");
    }
}
