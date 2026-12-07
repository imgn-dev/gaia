package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The nodes and edges of a network: each edge with its endpoints, and each node with the edges that lead from it and to
 * it, and how many edges lead to each successor and from each predecessor. An undirected network keeps one map of each
 * per node, which serves both ways.
 *
 * @param <N> the type of the nodes
 * @param <E> the type of the edges
 */
final class NetworkAdjacency<N, E> {

    private final boolean directed;
    private final Map<N, Incidence<N, E>> nodes = new LinkedHashMap<>();
    private final Map<E, EndpointPair<N>> edges = new LinkedHashMap<>();

    NetworkAdjacency(boolean directed) {
        this.directed = directed;
    }

    boolean isDirected() {
        return directed;
    }

    Set<N> nodes() {
        return Collections.unmodifiableSet(nodes.keySet());
    }

    Set<E> edges() {
        return Collections.unmodifiableSet(edges.keySet());
    }

    /** Returns the endpoints of an edge, which may be of any type, or {@code null} if it is not in the network. */
    @Nullable
    EndpointPair<N> endpoints(Object edge) {
        return edges.get(edge);
    }

    EndpointPair<N> incidentNodes(E edge) {
        requireNonNull(edge, "edge");
        var endpoints = edges.get(edge);
        if (endpoints == null) {
            throw new IllegalArgumentException("Not an edge of the network: " + edge);
        }
        return endpoints;
    }

    Set<N> successors(N node) {
        return Collections.unmodifiableSet(incidence(node).successors.keySet());
    }

    Set<N> predecessors(N node) {
        return Collections.unmodifiableSet(incidence(node).predecessors.keySet());
    }

    Set<E> outEdges(N node) {
        return Collections.unmodifiableSet(incidence(node).outEdges.keySet());
    }

    Set<E> inEdges(N node) {
        return Collections.unmodifiableSet(incidence(node).inEdges.keySet());
    }

    Set<E> edgesConnecting(N nodeU, N nodeV) {
        var outEdges = incidence(nodeU).outEdges;
        incidence(nodeV);
        return Views.filter(Collections.unmodifiableSet(outEdges.keySet()), edge -> nodeV.equals(outEdges.get(edge)));
    }

    /** Returns the number of ends of edges at a node: each edge, and each edge from the node to itself once more. */
    int degree(N node) {
        var incidence = incidence(node);
        if (directed) {
            return incidence.outEdges.size() + incidence.inEdges.size();
        }
        return incidence.outEdges.size() + incidence.successors.getOrDefault(node, 0);
    }

    /** Tells whether an edge leads from {@code nodeU} to {@code nodeV}, which may be of any type. */
    boolean connects(Object nodeU, Object nodeV) {
        var incidence = nodes.get(nodeU);
        return incidence != null && incidence.successors.containsKey(nodeV);
    }

    /** Returns the number of pairs of nodes that edges connect. */
    int connectedPairCount() {
        var count = 0;
        var loops = 0;
        for (var entry : nodes.entrySet()) {
            count += entry.getValue().successors.size();
            if (entry.getValue().successors.containsKey(entry.getKey())) {
                loops++;
            }
        }
        // An undirected pair of two nodes is counted from each of them, and a loop once.
        return directed ? count : (count + loops) / 2;
    }

    boolean addNode(N node) {
        requireNonNull(node, "node");
        if (nodes.containsKey(node)) {
            return false;
        }
        nodes.put(node, new Incidence<>(directed));
        return true;
    }

    boolean addEdge(N nodeU, N nodeV, E edge) {
        requireNonNull(nodeU, "nodeU");
        requireNonNull(nodeV, "nodeV");
        requireNonNull(edge, "edge");
        EndpointPair<N> endpoints =
                directed ? new EndpointPair.Ordered<>(nodeU, nodeV) : new EndpointPair.Unordered<>(nodeU, nodeV);
        var existing = edges.get(edge);
        if (existing != null) {
            if (existing.equals(endpoints)) {
                return false;
            }
            throw new IllegalArgumentException("Edge " + edge + " already connects " + existing);
        }
        addNode(nodeU);
        addNode(nodeV);
        edges.put(edge, endpoints);
        var from = requireNonNull(nodes.get(nodeU));
        from.outEdges.put(edge, nodeV);
        from.successors.merge(nodeV, 1, Integer::sum);
        // In an undirected network, a loop is in the maps of its node once.
        if (directed || !nodeU.equals(nodeV)) {
            var to = requireNonNull(nodes.get(nodeV));
            to.inEdges.put(edge, nodeU);
            to.predecessors.merge(nodeU, 1, Integer::sum);
        }
        return true;
    }

    boolean removeEdge(E edge) {
        requireNonNull(edge, "edge");
        var endpoints = edges.remove(edge);
        if (endpoints == null) {
            return false;
        }
        var nodeU = endpoints.nodeU();
        var nodeV = endpoints.nodeV();
        var from = requireNonNull(nodes.get(nodeU));
        from.outEdges.remove(edge);
        decrement(from.successors, nodeV);
        if (directed || !nodeU.equals(nodeV)) {
            var to = requireNonNull(nodes.get(nodeV));
            to.inEdges.remove(edge);
            decrement(to.predecessors, nodeU);
        }
        return true;
    }

    boolean removeNode(N node) {
        requireNonNull(node, "node");
        var incidence = nodes.get(node);
        if (incidence == null) {
            return false;
        }
        for (var edge : List.copyOf(incidence.outEdges.keySet())) {
            removeEdge(edge);
        }
        for (var edge : List.copyOf(incidence.inEdges.keySet())) {
            removeEdge(edge);
        }
        nodes.remove(node);
        return true;
    }

    private static <N> void decrement(Map<N, Integer> counts, N node) {
        counts.computeIfPresent(node, (key, count) -> count == 1 ? null : count - 1);
    }

    private Incidence<N, E> incidence(N node) {
        requireNonNull(node, "node");
        var incidence = nodes.get(node);
        if (incidence == null) {
            throw new IllegalArgumentException("Not a node of the network: " + node);
        }
        return incidence;
    }

    /** The edges of a node and how many lead to each successor and from each predecessor. */
    private static final class Incidence<N, E> {

        /** Each edge that leads from the node, with the node it leads to. */
        private final Map<E, N> outEdges = new LinkedHashMap<>();

        /** Each edge that leads to the node, with the node it leads from: the same map in an undirected network. */
        private final Map<E, N> inEdges;

        private final Map<N, Integer> successors = new LinkedHashMap<>();
        private final Map<N, Integer> predecessors;

        Incidence(boolean directed) {
            inEdges = directed ? new LinkedHashMap<>() : outEdges;
            predecessors = directed ? new LinkedHashMap<>() : successors;
        }
    }
}
