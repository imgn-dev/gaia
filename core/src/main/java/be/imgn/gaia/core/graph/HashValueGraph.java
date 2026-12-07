package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectStreamException;
import java.io.Serial;
import java.io.Serializable;
import java.util.Optional;

/**
 * A modifiable value graph backed by hash maps from each node to its successors and predecessors, with the values of
 * their edges. Its nodes must have consistent {@code equals} and {@code hashCode} methods.
 *
 * <ul>
 *   <li>It iterates over its nodes in the order they were added, and over the successors and predecessors of a node in
 *       the order their edges were added.
 *   <li>It rejects {@code null} nodes and values.
 *   <li>Its views are live and unmodifiable: it changes through its own methods only.
 *   <li>Its iterators fail fast, on a best-effort basis, when it changes while they iterate.
 *   <li>It is serializable if all its nodes and values are.
 *   <li>It is not thread-safe.
 * </ul>
 *
 * @param <N> the type of the nodes
 * @param <V> the type of the values of the edges
 * @since 0.3.0
 */
public final class HashValueGraph<N, V> extends AbstractValueGraph<N, V> implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private HashValueGraph(boolean directed) {
        super(new Adjacency<>(directed));
    }

    /**
     * Returns a new, empty directed value graph.
     *
     * @param <N> the type of the nodes
     * @param <V> the type of the values of the edges
     * @return a directed value graph without nodes
     */
    public static <N, V> HashValueGraph<N, V> directed() {
        return new HashValueGraph<>(true);
    }

    /**
     * Returns a new, empty undirected value graph.
     *
     * @param <N> the type of the nodes
     * @param <V> the type of the values of the edges
     * @return an undirected value graph without nodes
     */
    public static <N, V> HashValueGraph<N, V> undirected() {
        return new HashValueGraph<>(false);
    }

    /**
     * Returns a new value graph with the nodes and edges of another value graph, in its order, directed if it is.
     *
     * @param graph the value graph to copy
     * @param <N> the type of the nodes
     * @param <V> the type of the values of the edges
     * @return a modifiable copy of {@code graph}
     */
    public static <N, V> HashValueGraph<N, V> copyOf(ValueGraph<? extends N, ? extends V> graph) {
        requireNonNull(graph, "graph");
        var copy = new HashValueGraph<N, V>(graph.isDirected());
        copyInto(graph, copy.adjacency());
        return copy;
    }

    static <N, V, M extends N> void copyInto(ValueGraph<M, ? extends V> graph, Adjacency<N, V> adjacency) {
        for (M node : graph.nodes()) {
            adjacency.addNode(node);
        }
        for (var edge : graph.edges()) {
            adjacency.putEdge(
                    edge.nodeU(),
                    edge.nodeV(),
                    graph.edgeValue(edge.nodeU(), edge.nodeV()).orElseThrow());
        }
    }

    @Override
    public boolean addNode(N node) {
        return adjacency().addNode(node);
    }

    @Override
    public Optional<V> putEdgeValue(N nodeU, N nodeV, V value) {
        requireNonNull(value, "value");
        return Optional.ofNullable(adjacency().putEdge(nodeU, nodeV, value));
    }

    @Override
    public boolean removeNode(N node) {
        return adjacency().removeNode(node);
    }

    @Override
    public Optional<V> removeEdge(N nodeU, N nodeV) {
        return Optional.ofNullable(adjacency().removeEdge(nodeU, nodeV));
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

        SerializedForm(ValueGraph<?, ?> graph) {
            super(graph);
        }

        @Serial
        private Object readResolve() throws ObjectStreamException {
            return toValueGraph();
        }
    }
}
