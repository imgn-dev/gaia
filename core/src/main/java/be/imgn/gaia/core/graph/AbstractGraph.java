package be.imgn.gaia.core.graph;

import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A graph whose queries derive from its nodes and the successors and predecessors of each node. Its mutators throw
 * {@link UnsupportedOperationException}: a modifiable graph overrides them.
 *
 * @param <N> the type of the nodes
 */
abstract class AbstractGraph<N> implements Graph<N> {

    /** Returns the number of edges. */
    abstract int edgeCount();

    /** Tells whether there is an edge from {@code nodeU} to {@code nodeV}, which may be of any type. */
    abstract boolean containsEdge(Object nodeU, Object nodeV);

    @Override
    public Set<EndpointPair<N>> edges() {
        return Views.edges(this, this::edgeCount, this::containsEdge);
    }

    @Override
    public Set<N> adjacentNodes(N node) {
        return isDirected() ? Views.union(successors(node), predecessors(node)) : successors(node);
    }

    @Override
    public int outDegree(N node) {
        return isDirected() ? successors(node).size() : degree(node);
    }

    @Override
    public int inDegree(N node) {
        return isDirected() ? predecessors(node).size() : degree(node);
    }

    @Override
    public int degree(N node) {
        var successors = successors(node);
        if (isDirected()) {
            return successors.size() + predecessors(node).size();
        }
        return successors.size() + (successors.contains(node) ? 1 : 0);
    }

    @Override
    public boolean hasEdge(N nodeU, N nodeV) {
        return containsEdge(nodeU, nodeV);
    }

    @Override
    public boolean addNode(N node) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean putEdge(N nodeU, N nodeV) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean removeNode(N node) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean removeEdge(N nodeU, N nodeV) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        return obj == this
                || (obj instanceof Graph<?> other
                        && isDirected() == other.isDirected()
                        && nodes().equals(other.nodes())
                        && edges().equals(other.edges()));
    }

    @Override
    public int hashCode() {
        return 31 * nodes().hashCode() + edges().hashCode();
    }

    /**
     * Returns the nodes and edges of this graph, as {@code {nodes=[a, b], edges=[<a -> b>]}}.
     *
     * @return the text of this graph
     */
    @Override
    public String toString() {
        return "{nodes=" + nodes() + ", edges=" + edges() + "}";
    }
}
