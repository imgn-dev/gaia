package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The nodes of a graph, each with its successors and predecessors and the value of the edge to or from each. An
 * undirected graph keeps one map per node, which serves as both.
 *
 * @param <N> the type of the nodes
 * @param <V> the type of the values of the edges
 */
final class Adjacency<N, V> {

    private final boolean directed;
    private final Map<N, Neighbours<N, V>> nodes = new LinkedHashMap<>();
    private int edgeCount;

    Adjacency(boolean directed) {
        this.directed = directed;
    }

    boolean isDirected() {
        return directed;
    }

    Set<N> nodes() {
        return Collections.unmodifiableSet(nodes.keySet());
    }

    int edgeCount() {
        return edgeCount;
    }

    Set<N> successors(N node) {
        return Collections.unmodifiableSet(neighbours(node).successors.keySet());
    }

    Set<N> predecessors(N node) {
        return Collections.unmodifiableSet(neighbours(node).predecessors.keySet());
    }

    /** Returns the value of the edge from {@code nodeU} to {@code nodeV}, or {@code null} if there is none. */
    @Nullable
    V edgeValue(Object nodeU, Object nodeV) {
        var neighbours = nodes.get(nodeU);
        return neighbours == null ? null : neighbours.successors.get(nodeV);
    }

    boolean addNode(N node) {
        requireNonNull(node, "node");
        if (nodes.containsKey(node)) {
            return false;
        }
        nodes.put(node, new Neighbours<>(directed));
        return true;
    }

    /** Puts the value of an edge, adding the edge and its nodes if needed, and returns the previous value or null. */
    @Nullable
    V putEdge(N nodeU, N nodeV, V value) {
        requireNonNull(nodeU, "nodeU");
        requireNonNull(nodeV, "nodeV");
        addNode(nodeU);
        addNode(nodeV);
        var previous = requireNonNull(nodes.get(nodeU)).successors.put(nodeV, value);
        requireNonNull(nodes.get(nodeV)).predecessors.put(nodeU, value);
        if (previous == null) {
            edgeCount++;
        }
        return previous;
    }

    /** Removes an edge, and returns its value, or null if there was none. */
    @Nullable
    V removeEdge(N nodeU, N nodeV) {
        requireNonNull(nodeU, "nodeU");
        requireNonNull(nodeV, "nodeV");
        var neighbours = nodes.get(nodeU);
        if (neighbours == null) {
            return null;
        }
        var previous = neighbours.successors.remove(nodeV);
        if (previous != null) {
            requireNonNull(nodes.get(nodeV)).predecessors.remove(nodeU);
            edgeCount--;
        }
        return previous;
    }

    boolean removeNode(N node) {
        requireNonNull(node, "node");
        var neighbours = nodes.get(node);
        if (neighbours == null) {
            return false;
        }
        for (var successor : List.copyOf(neighbours.successors.keySet())) {
            removeEdge(node, successor);
        }
        for (var predecessor : List.copyOf(neighbours.predecessors.keySet())) {
            removeEdge(predecessor, node);
        }
        nodes.remove(node);
        return true;
    }

    private Neighbours<N, V> neighbours(N node) {
        requireNonNull(node, "node");
        var neighbours = nodes.get(node);
        if (neighbours == null) {
            throw new IllegalArgumentException("Not a node of the graph: " + node);
        }
        return neighbours;
    }

    /** The successors and predecessors of a node, which are the same map in an undirected graph. */
    private static final class Neighbours<N, V> {

        private final Map<N, V> successors = new LinkedHashMap<>();
        private final Map<N, V> predecessors;

        Neighbours(boolean directed) {
            predecessors = directed ? new LinkedHashMap<>() : successors;
        }
    }
}
