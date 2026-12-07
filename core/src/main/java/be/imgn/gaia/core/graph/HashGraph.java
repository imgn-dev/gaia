package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectStreamException;
import java.io.Serial;
import java.io.Serializable;
import java.util.Set;

/**
 * A modifiable graph backed by hash maps from each node to its successors and predecessors. Its nodes must have
 * consistent {@code equals} and {@code hashCode} methods.
 *
 * <ul>
 *   <li>It iterates over its nodes in the order they were added, and over the successors and predecessors of a node in
 *       the order their edges were added.
 *   <li>It rejects {@code null} nodes.
 *   <li>Its views are live and unmodifiable: it changes through its own methods only.
 *   <li>Its iterators fail fast, on a best-effort basis, when it changes while they iterate.
 *   <li>It is serializable if all its nodes are.
 *   <li>It is not thread-safe.
 * </ul>
 *
 * @param <N> the type of the nodes
 * @since 0.3.0
 */
public final class HashGraph<N> extends AbstractGraph<N> implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final transient Adjacency<N, Boolean> adjacency;

    private HashGraph(boolean directed) {
        adjacency = new Adjacency<>(directed);
    }

    /**
     * Returns a new, empty directed graph.
     *
     * @param <N> the type of the nodes
     * @return a directed graph without nodes
     */
    public static <N> HashGraph<N> directed() {
        return new HashGraph<>(true);
    }

    /**
     * Returns a new, empty undirected graph.
     *
     * @param <N> the type of the nodes
     * @return an undirected graph without nodes
     */
    public static <N> HashGraph<N> undirected() {
        return new HashGraph<>(false);
    }

    /**
     * Returns a new graph with the nodes and edges of another graph, in its order, directed if it is.
     *
     * @param graph the graph to copy
     * @param <N> the type of the nodes
     * @return a modifiable copy of {@code graph}
     */
    public static <N> HashGraph<N> copyOf(Graph<? extends N> graph) {
        requireNonNull(graph, "graph");
        var copy = new HashGraph<N>(graph.isDirected());
        for (N node : graph.nodes()) {
            copy.addNode(node);
        }
        for (var edge : graph.edges()) {
            copy.putEdge(edge.nodeU(), edge.nodeV());
        }
        return copy;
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

    @Override
    public boolean addNode(N node) {
        return adjacency.addNode(node);
    }

    @Override
    public boolean putEdge(N nodeU, N nodeV) {
        return adjacency.putEdge(nodeU, nodeV, Boolean.TRUE) == null;
    }

    @Override
    public boolean removeNode(N node) {
        return adjacency.removeNode(node);
    }

    @Override
    public boolean removeEdge(N nodeU, N nodeV) {
        return adjacency.removeEdge(nodeU, nodeV) != null;
    }

    @Serial
    private Object writeReplace() {
        return new SerializedForm(this);
    }

    @Serial
    private void readObject(ObjectInputStream in) throws InvalidObjectException {
        throw new InvalidObjectException("SerializedForm required");
    }

    private static final class SerializedForm extends SerializedGraph {

        @Serial
        private static final long serialVersionUID = 1L;

        SerializedForm(Graph<?> graph) {
            super(graph);
        }

        @Serial
        private Object readResolve() throws ObjectStreamException {
            return toGraph();
        }
    }
}
