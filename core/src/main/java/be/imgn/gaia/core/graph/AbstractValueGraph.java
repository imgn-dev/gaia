package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A value graph backed by an {@link Adjacency}. Its mutators throw {@link UnsupportedOperationException}: a modifiable
 * graph overrides them.
 *
 * @param <N> the type of the nodes
 * @param <V> the type of the values of the edges
 */
abstract class AbstractValueGraph<N, V> implements ValueGraph<N, V> {

    private final Adjacency<N, V> adjacency;
    private final Graph<N> graph;

    AbstractValueGraph(Adjacency<N, V> adjacency) {
        this.adjacency = adjacency;
        this.graph = new AsGraph<>(adjacency);
    }

    /** Returns what the graph is made of, for the mutators of a modifiable subclass. */
    final Adjacency<N, V> adjacency() {
        return adjacency;
    }

    @Override
    public boolean isDirected() {
        return adjacency.isDirected();
    }

    @Override
    public Set<N> nodes() {
        return adjacency.nodes();
    }

    @Override
    public Set<EndpointPair<N>> edges() {
        return graph.edges();
    }

    @Override
    public Set<N> successors(N node) {
        return adjacency.successors(node);
    }

    @Override
    public Set<N> predecessors(N node) {
        return adjacency.predecessors(node);
    }

    @Override
    public Set<N> adjacentNodes(N node) {
        return graph.adjacentNodes(node);
    }

    @Override
    public int outDegree(N node) {
        return graph.outDegree(node);
    }

    @Override
    public int inDegree(N node) {
        return graph.inDegree(node);
    }

    @Override
    public int degree(N node) {
        return graph.degree(node);
    }

    @Override
    public boolean hasEdge(N nodeU, N nodeV) {
        return adjacency.edgeValue(nodeU, nodeV) != null;
    }

    @Override
    public Optional<V> edgeValue(N nodeU, N nodeV) {
        requireNonNull(nodeU, "nodeU");
        requireNonNull(nodeV, "nodeV");
        return Optional.ofNullable(adjacency.edgeValue(nodeU, nodeV));
    }

    @Override
    public Graph<N> asGraph() {
        return graph;
    }

    @Override
    public boolean addNode(N node) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<V> putEdgeValue(N nodeU, N nodeV, V value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean removeNode(N node) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<V> removeEdge(N nodeU, N nodeV) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        if (obj == this) {
            return true;
        }
        if (!(obj instanceof ValueGraph<?, ?> other)
                || isDirected() != other.isDirected()
                || !nodes().equals(other.nodes())
                || !edges().equals(other.edges())) {
            return false;
        }
        return sameValues(other);
    }

    private <M, W> boolean sameValues(ValueGraph<M, W> other) {
        for (var edge : other.edges()) {
            var value = other.edgeValue(edge.nodeU(), edge.nodeV()).orElseThrow();
            if (!value.equals(adjacency.edgeValue(edge.nodeU(), edge.nodeV()))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        var hash = 31 * nodes().hashCode();
        for (var edge : edges()) {
            hash += edge.hashCode()
                    ^ requireNonNull(adjacency.edgeValue(edge.nodeU(), edge.nodeV()))
                            .hashCode();
        }
        return hash;
    }

    /**
     * Returns the nodes and edges of this graph, with their values, as {@code {nodes=[a, b], edges={<a -> b>=1}}}.
     *
     * @return the text of this graph
     */
    @Override
    public String toString() {
        var edges = new StringBuilder("{");
        for (var edge : edges()) {
            if (edges.length() > 1) {
                edges.append(", ");
            }
            edges.append(edge).append('=').append(adjacency.edgeValue(edge.nodeU(), edge.nodeV()));
        }
        return "{nodes=" + nodes() + ", edges=" + edges.append('}') + "}";
    }

    /** A value graph seen as a graph without values. */
    private static final class AsGraph<N> extends AbstractGraph<N> {

        private final Adjacency<N, ?> adjacency;

        AsGraph(Adjacency<N, ?> adjacency) {
            this.adjacency = adjacency;
        }

        @Override
        public boolean isDirected() {
            return adjacency.isDirected();
        }

        @Override
        public Set<N> nodes() {
            return adjacency.nodes();
        }

        @Override
        public Set<N> successors(N node) {
            return adjacency.successors(node);
        }

        @Override
        public Set<N> predecessors(N node) {
            return adjacency.predecessors(node);
        }

        @Override
        int edgeCount() {
            return adjacency.edgeCount();
        }

        @Override
        boolean containsEdge(Object nodeU, Object nodeV) {
            return adjacency.edgeValue(nodeU, nodeV) != null;
        }
    }
}
