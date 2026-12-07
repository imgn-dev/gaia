package be.imgn.gaia.core.graph;

import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A network backed by a {@link NetworkAdjacency}. Its mutators throw {@link UnsupportedOperationException}: a
 * modifiable network overrides them.
 *
 * @param <N> the type of the nodes
 * @param <E> the type of the edges
 */
abstract class AbstractNetwork<N, E> implements Network<N, E> {

    private final NetworkAdjacency<N, E> adjacency;
    private final Graph<N> graph;

    AbstractNetwork(NetworkAdjacency<N, E> adjacency) {
        this.adjacency = adjacency;
        this.graph = new AsGraph<>(adjacency);
    }

    /** Returns what the network is made of, for the mutators of a modifiable subclass. */
    final NetworkAdjacency<N, E> adjacency() {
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
    public Set<E> edges() {
        return adjacency.edges();
    }

    @Override
    public EndpointPair<N> incidentNodes(E edge) {
        return adjacency.incidentNodes(edge);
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
    public Set<E> outEdges(N node) {
        return adjacency.outEdges(node);
    }

    @Override
    public Set<E> inEdges(N node) {
        return adjacency.inEdges(node);
    }

    @Override
    public Set<E> incidentEdges(N node) {
        return isDirected() ? Views.union(outEdges(node), inEdges(node)) : outEdges(node);
    }

    @Override
    public Set<E> edgesConnecting(N nodeU, N nodeV) {
        return adjacency.edgesConnecting(nodeU, nodeV);
    }

    @Override
    public int outDegree(N node) {
        return isDirected() ? outEdges(node).size() : degree(node);
    }

    @Override
    public int inDegree(N node) {
        return isDirected() ? inEdges(node).size() : degree(node);
    }

    @Override
    public int degree(N node) {
        return adjacency.degree(node);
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
    public boolean addEdge(N nodeU, N nodeV, E edge) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean removeNode(N node) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean removeEdge(E edge) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        if (obj == this) {
            return true;
        }
        if (!(obj instanceof Network<?, ?> other)
                || isDirected() != other.isDirected()
                || !nodes().equals(other.nodes())
                || !edges().equals(other.edges())) {
            return false;
        }
        return sameEndpoints(other);
    }

    private <M, F> boolean sameEndpoints(Network<M, F> other) {
        for (var edge : other.edges()) {
            if (!other.incidentNodes(edge).equals(adjacency.endpoints(edge))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        var hash = 31 * nodes().hashCode();
        for (var edge : edges()) {
            hash += edge.hashCode() ^ incidentNodes(edge).hashCode();
        }
        return hash;
    }

    /**
     * Returns the nodes and edges of this network, with their nodes, as {@code {nodes=[a, b], edges={e=<a -> b>}}}.
     *
     * @return the text of this network
     */
    @Override
    public String toString() {
        var edges = new StringBuilder("{");
        for (var edge : edges()) {
            if (edges.length() > 1) {
                edges.append(", ");
            }
            edges.append(edge).append('=').append(incidentNodes(edge));
        }
        return "{nodes=" + nodes() + ", edges=" + edges.append('}') + "}";
    }

    /** A network seen as a graph that connects two nodes once. */
    private static final class AsGraph<N> extends AbstractGraph<N> {

        private final NetworkAdjacency<N, ?> adjacency;

        AsGraph(NetworkAdjacency<N, ?> adjacency) {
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
            return adjacency.connectedPairCount();
        }

        @Override
        boolean containsEdge(Object nodeU, Object nodeV) {
            return adjacency.connects(nodeU, nodeV);
        }
    }
}
