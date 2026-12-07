package be.imgn.gaia.core.graph;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import be.imgn.gaia.core.collect.HashSetMultimap;
import be.imgn.gaia.core.graph.Traversals.Reached;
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

    @Test
    void walksDepthFirstInPreOrder() {
        assertThat(Traversals.depthFirstPreOrder(List.of("a"), TraversalsTest::successors))
                .containsExactly("a", "b", "d", "e", "c");
        assertThat(Traversals.depthFirstPreOrder(List.of("d", "a"), TraversalsTest::successors))
                .containsExactly("d", "e", "a", "b", "c");
    }

    @Test
    void walksDepthFirstInPostOrder() {
        assertThat(Traversals.depthFirstPostOrder(List.of("a"), TraversalsTest::successors))
                .containsExactly("e", "d", "b", "c", "a");
        assertThat(Traversals.depthFirstPostOrder(List.of("d", "a"), TraversalsTest::successors))
                .containsExactly("e", "d", "b", "c", "a");
    }

    @Test
    void asksForTheSuccessorsOfANodeInPreOrderWhenItMovesPastIt() {
        var asked = new ArrayList<String>();
        var first = Traversals.depthFirstPreOrder(List.of("a"), node -> {
                    asked.add(node);
                    return successors(node);
                })
                .limit(2)
                .toList();

        assertThat(first).containsExactly("a", "b");
        assertThat(asked).containsExactly("a");
    }

    @Test
    void walksAGraph() {
        var graph = HashGraph.<String>undirected();
        graph.putEdge("a", "b");
        graph.putEdge("b", "c");
        graph.addNode("d");

        assertThat(Traversals.depthFirstPreOrder(graph.nodes(), graph)).containsExactly("a", "b", "c", "d");
        assertThat(Traversals.breadthFirst(List.of("c"), graph).map(Reached::node))
                .containsExactly("c", "b", "a");
    }

    @Test
    void ordersEachNodeBeforeItsSuccessors() {
        var graph = HashGraph.<String>directed();
        graph.putEdge("x", "y");
        graph.putEdge("x", "z");
        graph.putEdge("y", "w");
        graph.putEdge("z", "w");
        graph.addNode("v");

        assertThat(Traversals.topologicalOrder(List.of("x"), graph)).containsExactly("x", "y", "z", "w");
        assertThat(Traversals.topologicalOrder(graph.nodes(), graph)).containsExactly("x", "v", "y", "z", "w");
        assertThat(Traversals.topologicalOrder(graph.nodes(), graph::predecessors))
                .containsExactly("w", "v", "y", "z", "x");
        assertThat(Traversals.topologicalOrder(List.of("p", "q"), node -> List.of()))
                .containsExactly("p", "q");
    }

    @Test
    void refusesToOrderACycle() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Traversals.topologicalOrder(List.of("a"), TraversalsTest::successors))
                .withMessage("The graph has a cycle: a -> c -> a");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Traversals.topologicalOrder(List.of("s"), node -> List.of(node)))
                .withMessage("The graph has a cycle: s -> s");
    }

    @Test
    void findsACycle() {
        assertThat(Traversals.findCycle(List.of("a"), TraversalsTest::successors))
                .hasValue(List.of("a", "c"));
        assertThat(Traversals.findCycle(List.of("b"), TraversalsTest::successors))
                .isEmpty();
        assertThat(Traversals.findCycle(List.of("s"), node -> List.of(node))).hasValue(List.of("s"));
        assertThat(Traversals.findCycle(List.of(0), n -> n < 3 ? List.of(n + 1) : List.of(1)))
                .hasValue(List.of(1, 2, 3));
    }

    @Test
    void walksAChainTooDeepForRecursion() {
        SuccessorsFunction<Integer> chain = n -> n < 1_000_000 ? List.of(n + 1) : List.of();
        SuccessorsFunction<Integer> loop = n -> List.of(n < 1_000_000 ? n + 1 : 0);

        assertThat(Traversals.depthFirstPostOrder(List.of(0), chain).findFirst())
                .hasValue(1_000_000);
        assertThat(Traversals.depthFirstPreOrder(List.of(0), chain).count()).isEqualTo(1_000_001);
        assertThat(Traversals.topologicalOrder(List.of(0), chain))
                .hasSize(1_000_001)
                .endsWith(1_000_000);
        assertThat(Traversals.findCycle(List.of(0), chain)).isEmpty();
        assertThat(Traversals.findCycle(List.of(0), loop))
                .hasValueSatisfying(cycle -> assertThat(cycle).hasSize(1_000_001));
    }

    // Passing null is the point.
    @Test
    @SuppressWarnings("NullAway")
    void rejectsNullsInTheOtherWalks() {
        assertThatNullPointerException()
                .isThrownBy(() -> Traversals.depthFirstPreOrder(null, TraversalsTest::successors))
                .withMessage("starts");
        assertThatNullPointerException()
                .isThrownBy(() -> Traversals.depthFirstPostOrder(List.of("a"), null))
                .withMessage("successors");
        assertThatNullPointerException()
                .isThrownBy(() -> Traversals.topologicalOrder(Arrays.asList("a", null), TraversalsTest::successors))
                .withMessage("A node is null");
        assertThatNullPointerException()
                .isThrownBy(() -> Traversals.findCycle(List.of("a"), node -> null))
                .withMessage("The successors of a are null");
        assertThatNullPointerException()
                .isThrownBy(() -> Traversals.depthFirstPostOrder(List.of("a"), node -> Arrays.asList((String) null))
                        .toList())
                .withMessage("A successor of a is null");
    }
}
