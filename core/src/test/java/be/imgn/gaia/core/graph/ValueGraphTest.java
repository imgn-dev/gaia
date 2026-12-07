package be.imgn.gaia.core.graph;

import static be.imgn.gaia.core.graph.Serialization.deserialize;
import static be.imgn.gaia.core.graph.Serialization.serialize;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class ValueGraphTest {

    @Nested
    class Values {

        @Test
        void putsAndReplacesTheValueOfAnEdge() {
            var graph = HashValueGraph.<String, Integer>directed();

            assertThat(graph.putEdgeValue("a", "b", 1)).isEmpty();
            assertThat(graph.putEdgeValue("a", "b", 2)).hasValue(1);
            assertThat(graph.edgeValue("a", "b")).hasValue(2);
            assertThat(graph.edgeValue("b", "a")).isEmpty();
            assertThat(graph.edgeValue("x", "y")).isEmpty();
            assertThat(graph.edges()).hasSize(1);
        }

        @Test
        void givesTheValueOfAnUndirectedEdgeEitherWay() {
            var graph = HashValueGraph.<String, Integer>undirected();
            graph.putEdgeValue("a", "b", 1);

            assertThat(graph.edgeValue("b", "a")).hasValue(1);
            assertThat(graph.putEdgeValue("b", "a", 3)).hasValue(1);
            assertThat(graph.edgeValue("a", "b")).hasValue(3);
            assertThat(graph.edges()).containsExactly(new EndpointPair.Unordered<>("a", "b"));
        }

        @Test
        void removesAnEdgeWithItsValue() {
            var graph = HashValueGraph.<String, Integer>directed();
            graph.putEdgeValue("a", "b", 1);
            graph.putEdgeValue("b", "b", 2);

            assertThat(graph.removeEdge("a", "b")).hasValue(1);
            assertThat(graph.removeEdge("a", "b")).isEmpty();
            assertThat(graph.removeNode("b")).isTrue();
            assertThat(graph.nodes()).containsExactly("a");
            assertThat(graph.edges()).isEmpty();
        }

        @Test
        void answersTheQueriesOfAGraph() {
            var graph = HashValueGraph.<String, Integer>directed();
            graph.putEdgeValue("a", "b", 1);
            graph.putEdgeValue("c", "a", 2);
            graph.putEdgeValue("a", "a", 3);
            graph.addNode("d");

            assertThat(graph.isDirected()).isTrue();
            assertThat(graph.nodes()).containsExactly("a", "b", "c", "d");
            assertThat(graph.successors("a")).containsExactly("b", "a");
            assertThat(graph.predecessors("a")).containsExactly("c", "a");
            assertThat(graph.adjacentNodes("a")).containsExactly("b", "a", "c");
            assertThat(graph.outDegree("a")).isEqualTo(2);
            assertThat(graph.inDegree("a")).isEqualTo(2);
            assertThat(graph.degree("a")).isEqualTo(4);
            assertThat(graph.hasEdge("c", "a")).isTrue();
            assertThat(graph.hasEdge("a", "c")).isFalse();
            assertThatIllegalArgumentException().isThrownBy(() -> graph.successors("x"));
        }

        @Test
        void isAGraphWithoutValues() {
            var graph = HashValueGraph.<String, Integer>undirected();
            var asGraph = graph.asGraph();
            graph.putEdgeValue("a", "b", 1);

            var expected = HashGraph.<String>undirected();
            expected.putEdge("b", "a");
            assertThat(asGraph).isEqualTo(expected);
            assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> asGraph.addNode("c"));
        }
    }

    @Nested
    class Comparing {

        @Test
        void equalsAValueGraphWithTheSameEdgesAndValues() {
            var graph = HashValueGraph.<String, Integer>directed();
            graph.putEdgeValue("a", "b", 1);
            graph.putEdgeValue("b", "c", 2);
            var other = HashValueGraph.<String, Integer>directed();
            other.addNode("a");
            other.putEdgeValue("b", "c", 2);
            other.putEdgeValue("a", "b", 1);

            assertThat(graph).isEqualTo(other).hasSameHashCodeAs(other);
            other.putEdgeValue("a", "b", 3);
            assertThat(graph).isNotEqualTo(other);
            assertThat(graph).isNotEqualTo(graph.asGraph());
        }

        @Test
        void hashesAsAMapOfItsEdges() {
            var graph = HashValueGraph.<String, Integer>directed();
            graph.putEdgeValue("a", "b", 1);

            assertThat(graph.hashCode())
                    .isEqualTo(31 * graph.nodes().hashCode()
                            + (new EndpointPair.Ordered<>("a", "b").hashCode()
                                    ^ Integer.valueOf(1).hashCode()));
        }

        @Test
        void showsItsEdgesWithTheirValues() {
            var graph = HashValueGraph.<String, Integer>directed();
            graph.putEdgeValue("a", "b", 1);
            graph.putEdgeValue("b", "a", 2);

            assertThat(graph).hasToString("{nodes=[a, b], edges={<a -> b>=1, <b -> a>=2}}");
        }

        @Test
        void copiesAValueGraph() {
            var graph = HashValueGraph.<String, Integer>undirected();
            graph.putEdgeValue("a", "b", 1);

            var copy = HashValueGraph.<String, Number>copyOf(graph);
            copy.putEdgeValue("a", "c", 2.5);

            assertThat(copy.isDirected()).isFalse();
            assertThat(copy.edgeValue("b", "a")).hasValue(1);
            assertThat(graph.nodes()).containsExactly("a", "b");
        }
    }

    @Nested
    class Copies {

        static Stream<Consumer<ValueGraph<String, Integer>>> mutators() {
            return Stream.of(
                    graph -> graph.addNode("a"),
                    graph -> graph.putEdgeValue("a", "b", 1),
                    graph -> graph.removeNode("z"),
                    graph -> graph.removeEdge("a", "b"));
        }

        @ParameterizedTest
        @MethodSource("mutators")
        void areUnmodifiable(Consumer<ValueGraph<String, Integer>> mutator) {
            var graph = HashValueGraph.<String, Integer>directed();
            graph.putEdgeValue("a", "b", 1);
            var copy = Graphs.valueGraphCopy(graph);

            assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> mutator.accept(copy));
            assertThat(copy).isEqualTo(graph);
        }

        @Test
        void surviveSerialization() throws Exception {
            var graph = HashValueGraph.<String, Integer>undirected();
            graph.putEdgeValue("a", "b", 1);
            graph.putEdgeValue("c", "c", 2);

            assertThat(deserialize(serialize(graph)))
                    .isInstanceOf(HashValueGraph.class)
                    .isEqualTo(graph);
            assertThat(deserialize(serialize(Graphs.valueGraphCopy(graph))))
                    .isNotInstanceOf(HashValueGraph.class)
                    .isEqualTo(graph);
        }
    }

    // Passing null is the point.
    @Nested
    class Arguments {

        @Test
        @SuppressWarnings("NullAway")
        void rejectsNulls() {
            var graph = HashValueGraph.<String, Integer>directed();

            assertThatNullPointerException()
                    .isThrownBy(() -> graph.putEdgeValue("a", "b", null))
                    .withMessage("value");
            assertThatNullPointerException()
                    .isThrownBy(() -> graph.putEdgeValue(null, "b", 1))
                    .withMessage("nodeU");
            assertThatNullPointerException().isThrownBy(() -> graph.edgeValue("a", null));
            assertThatNullPointerException()
                    .isThrownBy(() -> HashValueGraph.copyOf(null))
                    .withMessage("graph");
            assertThatNullPointerException()
                    .isThrownBy(() -> Graphs.valueGraphCopy(null))
                    .withMessage("graph");
        }
    }
}
