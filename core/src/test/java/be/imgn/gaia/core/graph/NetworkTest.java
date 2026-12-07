package be.imgn.gaia.core.graph;

import static be.imgn.gaia.core.graph.Serialization.deserialize;
import static be.imgn.gaia.core.graph.Serialization.serialize;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class NetworkTest {

    @Nested
    class Directed {

        private final HashNetwork<String, String> network = HashNetwork.directed();

        @Test
        void connectsTwoNodesWithSeveralEdges() {
            assertThat(network.addEdge("a", "b", "ab1")).isTrue();
            assertThat(network.addEdge("a", "b", "ab2")).isTrue();
            network.addEdge("b", "a", "ba");

            assertThat(network.nodes()).containsExactly("a", "b");
            assertThat(network.edges()).containsExactly("ab1", "ab2", "ba");
            assertThat(network.edgesConnecting("a", "b")).containsExactly("ab1", "ab2");
            assertThat(network.edgesConnecting("b", "a")).containsExactly("ba");
            assertThat(network.edgesConnecting("a", "b"))
                    .hasSize(2)
                    .contains("ab2")
                    .doesNotContain("ba");
            assertThat(network.incidentNodes("ab1")).isEqualTo(new EndpointPair.Ordered<>("a", "b"));
            assertThat(network.successors("a")).containsExactly("b");
            assertThat(network.predecessors("a")).containsExactly("b");
        }

        @Test
        void givesTheEdgesOfANode() {
            network.addEdge("a", "b", "ab");
            network.addEdge("c", "a", "ca");
            network.addEdge("a", "a", "aa");

            assertThat(network.outEdges("a")).containsExactly("ab", "aa");
            assertThat(network.inEdges("a")).containsExactly("ca", "aa");
            assertThat(network.incidentEdges("a")).containsExactly("ab", "aa", "ca");
            assertThat(network.outDegree("a")).isEqualTo(2);
            assertThat(network.inDegree("a")).isEqualTo(2);
            assertThat(network.degree("a")).isEqualTo(4);
            assertThat(network.adjacentNodes("a")).containsExactly("b", "a", "c");
        }

        @Test
        void keepsAnEdgeBetweenTheSameNodes() {
            network.addEdge("a", "b", "e");

            assertThat(network.addEdge("a", "b", "e")).isFalse();
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> network.addEdge("b", "a", "e"))
                    .withMessage("Edge e already connects <a -> b>");
        }

        @Test
        void removesAnEdgeAndKeepsItsNodes() {
            network.addEdge("a", "b", "ab1");
            network.addEdge("a", "b", "ab2");

            assertThat(network.removeEdge("ab1")).isTrue();
            assertThat(network.removeEdge("ab1")).isFalse();
            assertThat(network.successors("a")).containsExactly("b");
            assertThat(network.removeEdge("ab2")).isTrue();
            assertThat(network.successors("a")).isEmpty();
            assertThat(network.nodes()).containsExactly("a", "b");
        }

        @Test
        void removesANodeWithItsEdges() {
            network.addEdge("a", "b", "ab");
            network.addEdge("b", "b", "bb");
            network.addEdge("c", "b", "cb");
            network.addEdge("c", "a", "ca");

            assertThat(network.removeNode("b")).isTrue();
            assertThat(network.edges()).containsExactly("ca");
            assertThat(network.outEdges("a")).isEmpty();
            assertThat(network.successors("c")).containsExactly("a");
        }

        @Test
        void isAGraphThatConnectsTwoNodesOnce() {
            network.addEdge("a", "b", "ab1");
            network.addEdge("a", "b", "ab2");
            network.addEdge("b", "b", "bb");

            var graph = network.asGraph();

            assertThat(graph.edges())
                    .hasSize(2)
                    .containsExactly(new EndpointPair.Ordered<>("a", "b"), new EndpointPair.Ordered<>("b", "b"));
            assertThat(graph.degree("b")).isEqualTo(3);
            assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> graph.putEdge("b", "a"));
        }

        @Test
        void rejectsANodeOrAnEdgeThatIsNotInTheNetwork() {
            network.addNode("a");

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> network.incidentNodes("x"))
                    .withMessage("Not an edge of the network: x");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> network.outEdges("x"))
                    .withMessage("Not a node of the network: x");
            assertThatIllegalArgumentException().isThrownBy(() -> network.edgesConnecting("a", "x"));
        }
    }

    @Nested
    class Undirected {

        private final HashNetwork<String, String> network = HashNetwork.undirected();

        @Test
        void connectsTwoNodesBothWays() {
            network.addEdge("a", "b", "ab1");
            network.addEdge("b", "a", "ab2");

            assertThat(network.edgesConnecting("b", "a")).containsExactly("ab1", "ab2");
            assertThat(network.incidentNodes("ab2")).isEqualTo(new EndpointPair.Unordered<>("a", "b"));
            assertThat(network.addEdge("b", "a", "ab1")).isFalse();
            assertThat(network.inEdges("a")).containsExactly("ab1", "ab2");
            assertThat(network.successors("b")).containsExactly("a");
            assertThat(network.degree("a")).isEqualTo(2);
        }

        @Test
        void countsALoopTwice() {
            network.addEdge("a", "a", "aa");
            network.addEdge("a", "b", "ab");

            assertThat(network.incidentEdges("a")).containsExactly("aa", "ab");
            assertThat(network.degree("a")).isEqualTo(3);
            assertThat(network.outDegree("a")).isEqualTo(3);
            assertThat(network.asGraph().edges()).hasSize(2);
            assertThat(network.asGraph().degree("a")).isEqualTo(3);
        }

        @Test
        void removesALoop() {
            network.addEdge("a", "a", "aa");

            assertThat(network.removeNode("a")).isTrue();
            assertThat(network.edges()).isEmpty();
        }
    }

    @Nested
    class Comparing {

        @Test
        void equalsANetworkWithTheSameEdgesBetweenTheSameNodes() {
            var network = HashNetwork.<String, String>undirected();
            network.addEdge("a", "b", "e1");
            network.addEdge("b", "c", "e2");
            var other = HashNetwork.<String, String>undirected();
            other.addNode("a");
            other.addEdge("c", "b", "e2");
            other.addEdge("b", "a", "e1");

            assertThat(network).isEqualTo(other).hasSameHashCodeAs(other);
            assertThat(network.hashCode())
                    .isEqualTo(31 * network.nodes().hashCode()
                            + ("e1".hashCode() ^ network.incidentNodes("e1").hashCode())
                            + ("e2".hashCode() ^ network.incidentNodes("e2").hashCode()));
            other.removeEdge("e2");
            other.addEdge("a", "c", "e2");
            assertThat(network).isNotEqualTo(other);
        }

        @Test
        void showsItsEdgesWithTheirNodes() {
            var network = HashNetwork.<String, String>directed();
            network.addEdge("a", "b", "e");

            assertThat(network).hasToString("{nodes=[a, b], edges={e=<a -> b>}}");
        }

        @Test
        void copiesANetwork() {
            var network = HashNetwork.<String, String>directed();
            network.addEdge("a", "b", "e");

            var copy = HashNetwork.<String, Object>copyOf(network);
            copy.addEdge("b", "a", 1);

            assertThat(copy.isDirected()).isTrue();
            assertThat(copy.incidentNodes("e")).isEqualTo(network.incidentNodes("e"));
            assertThat(network.edges()).containsExactly("e");
        }
    }

    @Nested
    class Copies {

        static Stream<Consumer<Network<String, String>>> mutators() {
            return Stream.of(
                    network -> network.addNode("a"),
                    network -> network.addEdge("a", "b", "e"),
                    network -> network.removeNode("z"),
                    network -> network.removeEdge("e"));
        }

        @ParameterizedTest
        @MethodSource("mutators")
        void areUnmodifiable(Consumer<Network<String, String>> mutator) {
            var network = HashNetwork.<String, String>directed();
            network.addEdge("a", "b", "e");
            var copy = Graphs.networkCopy(network);

            assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> mutator.accept(copy));
            assertThat(copy).isEqualTo(network);
        }

        @Test
        void surviveSerialization() throws Exception {
            var network = HashNetwork.<String, String>undirected();
            network.addEdge("a", "b", "e1");
            network.addEdge("a", "b", "e2");
            network.addEdge("c", "c", "e3");

            assertThat(deserialize(serialize(network)))
                    .isInstanceOf(HashNetwork.class)
                    .isEqualTo(network)
                    .hasToString(network.toString());
            assertThat(deserialize(serialize(Graphs.networkCopy(network))))
                    .isNotInstanceOf(HashNetwork.class)
                    .isEqualTo(network);
        }

        @Test
        void rejectAStreamWithAnEdgeBetweenTwoPairsOfNodes() throws IOException {
            var network = HashNetwork.<String, String>directed();
            network.addEdge("a", "b", "e1");
            network.addEdge("b", "a", "e2");

            var tampered = TamperedStreams.replacingFirstString(serialize(network), "e2", "e1");

            assertThatExceptionOfType(InvalidObjectException.class)
                    .isThrownBy(() -> deserialize(tampered))
                    .withMessage("Edge e1 already connects <a -> b>");
        }
    }

    // Passing null is the point.
    @Nested
    class Arguments {

        @Test
        @SuppressWarnings("NullAway")
        void rejectsNulls() {
            var network = HashNetwork.<String, String>directed();

            assertThatNullPointerException()
                    .isThrownBy(() -> network.addEdge("a", "b", null))
                    .withMessage("edge");
            assertThatNullPointerException()
                    .isThrownBy(() -> network.addEdge(null, "b", "e"))
                    .withMessage("nodeU");
            assertThatNullPointerException()
                    .isThrownBy(() -> network.incidentNodes(null))
                    .withMessage("edge");
            assertThatNullPointerException()
                    .isThrownBy(() -> network.removeEdge(null))
                    .withMessage("edge");
            assertThatNullPointerException()
                    .isThrownBy(() -> HashNetwork.copyOf(null))
                    .withMessage("network");
            assertThatNullPointerException()
                    .isThrownBy(() -> Graphs.networkCopy(null))
                    .withMessage("network");
        }
    }
}
