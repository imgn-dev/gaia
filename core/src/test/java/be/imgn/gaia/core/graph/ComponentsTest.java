package be.imgn.gaia.core.graph;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ComponentsTest {

    @Test
    void groupsTheNodesThatEdgesConnect() {
        var graph = HashGraph.<String>undirected();
        graph.putEdge("a", "b");
        graph.putEdge("c", "b");
        graph.putEdge("d", "e");
        graph.addNode("f");

        assertThat(Components.connected(graph.nodes(), graph))
                .containsExactly(Set.of("a", "b", "c"), Set.of("d", "e"), Set.of("f"));
        assertThat(Components.connected(graph.nodes(), graph).getFirst()).containsExactly("a", "b", "c");
    }

    @Test
    void groupsTheNodesOfADirectedGraphRegardlessOfDirection() {
        var graph = HashGraph.<String>directed();
        graph.putEdge("a", "b");
        graph.putEdge("c", "b");
        graph.putEdge("d", "d");

        assertThat(Components.connected(graph.nodes(), graph::adjacentNodes))
                .containsExactly(Set.of("a", "b", "c"), Set.of("d"));
    }

    @Test
    void groupsTheNodesThatLeadToEachOther() {
        var graph = HashGraph.<String>directed();
        graph.putEdge("a", "b");
        graph.putEdge("b", "c");
        graph.putEdge("c", "a");
        graph.putEdge("c", "d");
        graph.putEdge("d", "e");
        graph.putEdge("e", "d");
        graph.addNode("f");

        var components = Components.stronglyConnected(graph.nodes(), graph);

        assertThat(components).containsExactly(Set.of("d", "e"), Set.of("a", "b", "c"), Set.of("f"));
        assertThat(components.get(0)).containsExactly("d", "e");
        assertThat(components.get(1)).containsExactly("a", "b", "c");
    }

    @Test
    void putsEachComponentAfterTheComponentsItLeadsTo() {
        var graph = HashGraph.<Integer>directed();
        graph.putEdge(1, 2);
        graph.putEdge(2, 3);
        graph.putEdge(1, 3);

        assertThat(Components.stronglyConnected(graph.nodes(), graph)).containsExactly(Set.of(3), Set.of(2), Set.of(1));
        assertThat(Components.stronglyConnected(List.of(2), graph)).containsExactly(Set.of(3), Set.of(2));
    }

    @Test
    void groupsAChainTooDeepForRecursion() {
        SuccessorsFunction<Integer> chain = n -> n < 1_000_000 ? List.of(n + 1) : List.of();
        SuccessorsFunction<Integer> loop = n -> List.of(n < 1_000_000 ? n + 1 : 0);

        var separate = Components.stronglyConnected(List.of(0), chain);
        var together = Components.stronglyConnected(List.of(0), loop);

        assertThat(separate).hasSize(1_000_001);
        assertThat(separate.getFirst()).containsExactly(1_000_000);
        assertThat(together).hasSize(1);
        assertThat(together.getFirst()).hasSize(1_000_001);
        SuccessorsFunction<Integer> line =
                n -> n == 0 ? List.of(1) : n < 1_000_000 ? List.of(n - 1, n + 1) : List.of(n - 1);
        assertThat(Components.connected(List.of(500_000), line).getFirst()).hasSize(1_000_001);
    }

    // Passing null is the point.
    @Test
    @SuppressWarnings("NullAway")
    void rejectsNulls() {
        assertThatNullPointerException()
                .isThrownBy(() -> Components.connected(null, node -> List.of()))
                .withMessage("nodes");
        assertThatNullPointerException()
                .isThrownBy(() -> Components.stronglyConnected(List.of("a"), null))
                .withMessage("successors");
        assertThatNullPointerException()
                .isThrownBy(() -> Components.stronglyConnected(Arrays.asList("a", null), node -> List.of()))
                .withMessage("A node is null");
        assertThatNullPointerException()
                .isThrownBy(() -> Components.connected(List.of("a"), node -> null))
                .withMessage("The successors of a are null");
    }
}
