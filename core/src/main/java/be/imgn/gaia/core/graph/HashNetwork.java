package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectStreamException;
import java.io.Serial;
import java.io.Serializable;

/**
 * A modifiable network backed by hash maps from each edge to its nodes and from each node to its edges. Its nodes and
 * edges must have consistent {@code equals} and {@code hashCode} methods.
 *
 * <ul>
 *   <li>It iterates over its nodes and edges in the order they were added, and over the edges, successors and
 *       predecessors of a node in the order its edges were added.
 *   <li>It rejects {@code null} nodes and edges.
 *   <li>Its views are live and unmodifiable: it changes through its own methods only.
 *   <li>Its iterators fail fast, on a best-effort basis, when it changes while they iterate.
 *   <li>It is serializable if all its nodes and edges are.
 *   <li>It is not thread-safe.
 * </ul>
 *
 * @param <N> the type of the nodes
 * @param <E> the type of the edges
 * @since 0.3.0
 */
public final class HashNetwork<N, E> extends AbstractNetwork<N, E> implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private HashNetwork(boolean directed) {
        super(new NetworkAdjacency<>(directed));
    }

    /**
     * Returns a new, empty directed network.
     *
     * @param <N> the type of the nodes
     * @param <E> the type of the edges
     * @return a directed network without nodes
     */
    public static <N, E> HashNetwork<N, E> directed() {
        return new HashNetwork<>(true);
    }

    /**
     * Returns a new, empty undirected network.
     *
     * @param <N> the type of the nodes
     * @param <E> the type of the edges
     * @return an undirected network without nodes
     */
    public static <N, E> HashNetwork<N, E> undirected() {
        return new HashNetwork<>(false);
    }

    /**
     * Returns a new network with the nodes and edges of another network, in its order, directed if it is.
     *
     * @param network the network to copy
     * @param <N> the type of the nodes
     * @param <E> the type of the edges
     * @return a modifiable copy of {@code network}
     */
    public static <N, E> HashNetwork<N, E> copyOf(Network<? extends N, ? extends E> network) {
        requireNonNull(network, "network");
        var copy = new HashNetwork<N, E>(network.isDirected());
        copyInto(network, copy.adjacency());
        return copy;
    }

    static <N, E, M extends N, F extends E> void copyInto(Network<M, F> network, NetworkAdjacency<N, E> adjacency) {
        for (M node : network.nodes()) {
            adjacency.addNode(node);
        }
        for (F edge : network.edges()) {
            var endpoints = network.incidentNodes(edge);
            adjacency.addEdge(endpoints.nodeU(), endpoints.nodeV(), edge);
        }
    }

    @Override
    public boolean addNode(N node) {
        return adjacency().addNode(node);
    }

    @Override
    public boolean addEdge(N nodeU, N nodeV, E edge) {
        return adjacency().addEdge(nodeU, nodeV, edge);
    }

    @Override
    public boolean removeNode(N node) {
        return adjacency().removeNode(node);
    }

    @Override
    public boolean removeEdge(E edge) {
        return adjacency().removeEdge(edge);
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

        SerializedForm(Network<?, ?> network) {
            super(network);
        }

        @Serial
        private Object readResolve() throws ObjectStreamException {
            return toNetwork();
        }
    }
}
