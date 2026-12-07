package be.imgn.gaia.core.graph;

import static be.imgn.gaia.core.graph.Serialization.deserialize;
import static be.imgn.gaia.core.graph.Serialization.serialize;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIOException;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class GraphTest {

    private static EndpointPair<String> ordered(String source, String target) {
        return new EndpointPair.Ordered<>(source, target);
    }

    private static EndpointPair<String> unordered(String nodeU, String nodeV) {
        return new EndpointPair.Unordered<>(nodeU, nodeV);
    }

    @Nested
    class Directed {

        private final HashGraph<String> graph = HashGraph.directed();

        @Test
        void addsTheNodesOfAnEdge() {
            assertThat(graph.putEdge("a", "b")).isTrue();

            assertThat(graph.isDirected()).isTrue();
            assertThat(graph.nodes()).containsExactly("a", "b");
            assertThat(graph.edges()).containsExactly(ordered("a", "b"));
        }

        @Test
        void leadsFromTheSourceToTheTarget() {
            graph.putEdge("a", "b");
            graph.putEdge("c", "a");

            assertThat(graph.successors("a")).containsExactly("b");
            assertThat(graph.predecessors("a")).containsExactly("c");
            assertThat(graph.adjacentNodes("a")).containsExactly("b", "c");
            assertThat(graph.hasEdge("a", "b")).isTrue();
            assertThat(graph.hasEdge("b", "a")).isFalse();
            assertThat(graph.edges())
                    .contains(ordered("a", "b"))
                    .doesNotContain(ordered("b", "a"), unordered("a", "b"));
        }

        @Test
        void countsTheEdgesOfANode() {
            graph.putEdge("a", "b");
            graph.putEdge("c", "a");
            graph.putEdge("a", "a");

            assertThat(graph.outDegree("a")).isEqualTo(2);
            assertThat(graph.inDegree("a")).isEqualTo(2);
            assertThat(graph.degree("a")).isEqualTo(4);
            assertThat(graph.adjacentNodes("a")).containsExactly("b", "a", "c");
        }

        @Test
        void givesTheEdgesNodeByNode() {
            graph.putEdge("b", "c");
            graph.putEdge("a", "b");
            graph.putEdge("b", "a");

            assertThat(graph.edges()).containsExactly(ordered("b", "c"), ordered("b", "a"), ordered("a", "b"));
            assertThat(graph.edges()).hasSize(3);
        }

        @Test
        void keepsOneEdgeFromANodeToAnother() {
            graph.putEdge("a", "b");

            assertThat(graph.putEdge("a", "b")).isFalse();
            assertThat(graph.addNode("a")).isFalse();
            assertThat(graph.addNode("c")).isTrue();
            assertThat(graph.edges()).hasSize(1);
        }

        @Test
        void removesAnEdgeAndKeepsItsNodes() {
            graph.putEdge("a", "b");

            assertThat(graph.removeEdge("b", "a")).isFalse();
            assertThat(graph.removeEdge("a", "b")).isTrue();
            assertThat(graph.removeEdge("a", "b")).isFalse();
            assertThat(graph.nodes()).containsExactly("a", "b");
            assertThat(graph.edges()).isEmpty();
            assertThat(graph.predecessors("b")).isEmpty();
        }

        @Test
        void removesANodeWithItsEdges() {
            graph.putEdge("a", "b");
            graph.putEdge("b", "c");
            graph.putEdge("b", "b");
            graph.putEdge("c", "a");

            assertThat(graph.removeNode("b")).isTrue();
            assertThat(graph.removeNode("b")).isFalse();
            assertThat(graph.nodes()).containsExactly("a", "c");
            assertThat(graph.edges()).containsExactly(ordered("c", "a"));
            assertThat(graph.successors("a")).isEmpty();
            assertThat(graph.predecessors("c")).isEmpty();
        }
    }

    @Nested
    class Undirected {

        private final HashGraph<String> graph = HashGraph.undirected();

        @Test
        void connectsTwoNodesBothWays() {
            graph.putEdge("a", "b");

            assertThat(graph.isDirected()).isFalse();
            assertThat(graph.successors("b")).containsExactly("a");
            assertThat(graph.predecessors("a")).containsExactly("b");
            assertThat(graph.adjacentNodes("a")).containsExactly("b");
            assertThat(graph.hasEdge("b", "a")).isTrue();
            assertThat(graph.putEdge("b", "a")).isFalse();
            assertThat(graph.edges()).containsExactly(unordered("a", "b"));
            assertThat(graph.edges()).contains(unordered("b", "a")).doesNotContain(ordered("a", "b"));
        }

        @Test
        void givesEachEdgeOnceFromTheNodeThatComesFirst() {
            graph.putEdge("b", "c");
            graph.putEdge("a", "b");
            graph.putEdge("c", "c");

            assertThat(graph.edges())
                    .hasSize(3)
                    .extracting(EndpointPair::nodeU, EndpointPair::nodeV)
                    .containsExactly(tuple("b", "c"), tuple("b", "a"), tuple("c", "c"));
        }

        @Test
        void countsALoopTwice() {
            graph.putEdge("a", "b");
            graph.putEdge("a", "a");

            assertThat(graph.degree("a")).isEqualTo(3);
            assertThat(graph.inDegree("a")).isEqualTo(3);
            assertThat(graph.outDegree("a")).isEqualTo(3);
            assertThat(graph.degree("b")).isEqualTo(1);
        }

        @Test
        void removesAnEdgeEitherWay() {
            graph.putEdge("a", "b");
            graph.putEdge("a", "a");

            assertThat(graph.removeEdge("b", "a")).isTrue();
            assertThat(graph.removeNode("a")).isTrue();
            assertThat(graph.edges()).isEmpty();
            assertThat(graph.nodes()).containsExactly("b");
            assertThat(graph.adjacentNodes("b")).isEmpty();
        }
    }

    @Nested
    class Views {

        private final HashGraph<String> graph = HashGraph.directed();

        @Test
        void reflectTheChanges() {
            var nodes = graph.nodes();
            var edges = graph.edges();
            graph.putEdge("a", "b");
            var successors = graph.successors("a");
            var adjacent = graph.adjacentNodes("b");

            graph.putEdge("a", "c");
            graph.putEdge("c", "b");

            assertThat(nodes).containsExactly("a", "b", "c");
            assertThat(edges).hasSize(3);
            assertThat(successors).containsExactly("b", "c");
            assertThat(adjacent).containsExactly("a", "c");
        }

        @Test
        void areUnmodifiable() {
            graph.putEdge("a", "b");

            assertThatExceptionOfType(UnsupportedOperationException.class)
                    .isThrownBy(() -> graph.nodes().add("c"));
            assertThatExceptionOfType(UnsupportedOperationException.class)
                    .isThrownBy(() -> graph.successors("a").clear());
            assertThatExceptionOfType(UnsupportedOperationException.class)
                    .isThrownBy(() -> graph.edges().clear());
            assertThatExceptionOfType(UnsupportedOperationException.class)
                    .isThrownBy(() -> graph.adjacentNodes("a").remove("b"));
        }

        @Test
        void rejectANodeThatIsNotInTheGraph() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> graph.successors("x"))
                    .withMessage("Not a node of the graph: x");
            assertThatIllegalArgumentException().isThrownBy(() -> graph.predecessors("x"));
            assertThatIllegalArgumentException().isThrownBy(() -> graph.adjacentNodes("x"));
            assertThatIllegalArgumentException().isThrownBy(() -> graph.degree("x"));
            assertThat(graph.hasEdge("x", "y")).isFalse();
        }
    }

    @Nested
    class Comparing {

        @Test
        void equalsAGraphWithTheSameNodesAndEdgesInAnyOrder() {
            var graph = HashGraph.<String>directed();
            graph.putEdge("a", "b");
            graph.putEdge("b", "c");
            var other = HashGraph.<String>directed();
            other.addNode("c");
            other.putEdge("b", "c");
            other.putEdge("a", "b");

            assertThat(graph).isEqualTo(other).hasSameHashCodeAs(other);
            assertThat(graph.hashCode())
                    .isEqualTo(31 * graph.nodes().hashCode() + graph.edges().hashCode());
            other.putEdge("c", "a");
            assertThat(graph).isNotEqualTo(other);
        }

        @Test
        void doesNotEqualAGraphOfTheOtherKind() {
            var directed = HashGraph.<String>directed();
            var undirected = HashGraph.<String>undirected();
            directed.addNode("a");
            undirected.addNode("a");

            assertThat(directed).isNotEqualTo(undirected);
            directed.putEdge("a", "a");
            undirected.putEdge("a", "a");
            assertThat(directed).isNotEqualTo(undirected);
        }

        @Test
        void showsItsNodesAndEdges() {
            var directed = HashGraph.<String>directed();
            directed.putEdge("a", "b");
            var undirected = HashGraph.<String>undirected();
            undirected.putEdge("a", "b");

            assertThat(directed).hasToString("{nodes=[a, b], edges=[<a -> b>]}");
            assertThat(undirected).hasToString("{nodes=[a, b], edges=[[a, b]]}");
        }

        @Test
        void copiesAGraph() {
            var graph = HashGraph.<String>undirected();
            graph.putEdge("b", "a");
            graph.addNode("c");

            var copy = HashGraph.<Object>copyOf(graph);
            copy.putEdge("c", "a");

            assertThat(copy.isDirected()).isFalse();
            assertThat(copy.nodes()).containsExactly("b", "a", "c");
            assertThat(graph.edges()).hasSize(1);
        }
    }

    @Nested
    class Copies {

        private final HashGraph<String> graph = HashGraph.directed();

        static Stream<Consumer<Graph<String>>> mutators() {
            return Stream.of(
                    graph -> graph.addNode("a"),
                    graph -> graph.addNode("z"),
                    graph -> graph.putEdge("a", "b"),
                    graph -> graph.removeNode("a"),
                    graph -> graph.removeNode("z"),
                    graph -> graph.removeEdge("a", "b"),
                    graph -> graph.removeEdge("b", "a"));
        }

        @ParameterizedTest
        @MethodSource("mutators")
        void areUnmodifiable(Consumer<Graph<String>> mutator) {
            graph.putEdge("a", "b");
            var copy = Graphs.graphCopy(graph);

            assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> mutator.accept(copy));
            assertThat(copy).isEqualTo(graph);
        }

        @Test
        void doNotChangeWithTheGraphTheyCopy() {
            graph.putEdge("a", "b");
            var copy = Graphs.graphCopy(graph);

            graph.putEdge("b", "c");

            assertThat(copy.nodes()).containsExactly("a", "b");
            assertThat(copy.successors("b")).isEmpty();
            assertThat(copy.isDirected()).isTrue();
            assertThat(copy).hasToString("{nodes=[a, b], edges=[<a -> b>]}");
        }
    }

    @Nested
    class Serializing {

        @Test
        void keepsAModifiableGraph() throws Exception {
            var graph = HashGraph.<String>undirected();
            graph.putEdge("a", "b");
            graph.putEdge("c", "c");
            graph.addNode("d");

            var copy = deserialize(serialize(graph));

            assertThat(copy).isInstanceOf(HashGraph.class).isEqualTo(graph).hasToString(graph.toString());
        }

        @Test
        void keepsAnUnmodifiableGraph() throws Exception {
            var graph = HashGraph.<String>directed();
            graph.putEdge("a", "b");
            var copy = Graphs.graphCopy(graph);

            var deserialized = deserialize(serialize(copy));

            assertThat(deserialized).isNotInstanceOf(HashGraph.class).isEqualTo(graph);
        }

        @Test
        void rejectsATamperedNumberOfNodes() throws IOException {
            var graph = HashGraph.<String>directed();
            graph.putEdge("a", "b");
            var stream = serialize(graph);

            var negative = TamperedStreams.replacingFirstInt(stream, 2, -1);
            var huge = TamperedStreams.replacingFirstInt(stream, 2, 0x7fff_fff0);

            assertThatExceptionOfType(InvalidObjectException.class).isThrownBy(() -> deserialize(negative));
            assertThatIOException().isThrownBy(() -> deserialize(huge));
        }
    }

    @Nested
    class Arguments {

        // Passing null is the point.
        @Test
        @SuppressWarnings("NullAway")
        void rejectsNulls() {
            var graph = HashGraph.<String>directed();
            graph.addNode("a");

            assertThatNullPointerException()
                    .isThrownBy(() -> graph.addNode(null))
                    .withMessage("node");
            assertThatNullPointerException()
                    .isThrownBy(() -> graph.putEdge(null, "a"))
                    .withMessage("nodeU");
            assertThatNullPointerException()
                    .isThrownBy(() -> graph.putEdge("a", null))
                    .withMessage("nodeV");
            assertThatNullPointerException()
                    .isThrownBy(() -> graph.successors(null))
                    .withMessage("node");
            assertThatNullPointerException()
                    .isThrownBy(() -> graph.removeNode(null))
                    .withMessage("node");
            assertThatNullPointerException()
                    .isThrownBy(() -> HashGraph.copyOf(null))
                    .withMessage("graph");
            assertThatNullPointerException()
                    .isThrownBy(() -> Graphs.graphCopy(null))
                    .withMessage("graph");
            assertThatNullPointerException().isThrownBy(() -> new EndpointPair.Ordered<>("a", null));
            assertThatNullPointerException().isThrownBy(() -> new EndpointPair.Unordered<>(null, "a"));
        }

        @Test
        void comparesUnorderedPairsInEitherOrder() {
            assertThat(unordered("a", "b")).isEqualTo(unordered("b", "a")).hasSameHashCodeAs(unordered("b", "a"));
            assertThat(unordered("a", "b")).isNotEqualTo(unordered("a", "c")).isNotEqualTo(ordered("a", "b"));
            assertThat(ordered("a", "b")).isNotEqualTo(ordered("b", "a"));
            assertThat(ordered("a", "b").adjacentNode("b")).isEqualTo("a");
            assertThat(unordered("a", "a").adjacentNode("a")).isEqualTo("a");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> ordered("a", "b").adjacentNode("c"))
                    .withMessage("c is not an endpoint of <a -> b>");
        }
    }
}
