package be.imgn.gaia.core.graph;

import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Nodes connected by edges, each edge leading from one node to another, or to the same node.
 *
 * <pre>{@code
 * Graph<String> requires = HashGraph.directed();
 * requires.putEdge("app", "core");
 * requires.putEdge("core", "base");
 * requires.successors("app");    // [core]
 * requires.predecessors("core"); // [app]
 * }</pre>
 *
 * <p>In a directed graph, an edge leads from a source to a target, and its endpoints are an
 * {@link EndpointPair.Ordered}. In an undirected graph, an edge connects two nodes both ways: each is a successor, a
 * predecessor and an adjacent node of the other, and its endpoints are an {@link EndpointPair.Unordered}. Two nodes are
 * connected by one edge at most; a {@link Network} allows more.
 *
 * <p>No graph of this package contains {@code null}, and they iterate over their nodes in the order they were added,
 * and over the successors, predecessors and adjacent nodes of a node in the order their edges were added. A query about
 * a node that is not in the graph throws {@link IllegalArgumentException}, except {@link #hasEdge}, which returns
 * {@code false}.
 *
 * <p>Its views are live and unmodifiable: {@link #nodes()}, {@link #edges()}, {@link #successors},
 * {@link #predecessors} and {@link #adjacentNodes} reflect the changes made to the graph through its own methods, which
 * an unmodifiable graph doesn't support: they throw {@link UnsupportedOperationException}, even when they would change
 * nothing.
 *
 * @param <N> the type of the nodes
 * @since 0.3.0
 */
public interface Graph<N> extends SuccessorsFunction<N> {

    /**
     * Tells whether each edge leads from a source to a target, rather than connecting two nodes both ways.
     *
     * @return whether this graph is directed
     */
    boolean isDirected();

    /**
     * Returns a live view of the nodes, in the order they were added.
     *
     * @return the nodes of this graph
     */
    Set<N> nodes();

    /**
     * Returns a live view of the edges, as the pairs of nodes they connect: ordered pairs if this graph is directed,
     * and unordered pairs otherwise. They come node by node, in the order of {@link #nodes()}: the edges from a node to
     * its successors, in the order of {@link #successors}; in an undirected graph, each edge comes once, with the node
     * that comes first as {@link EndpointPair#nodeU()}.
     *
     * @return the edges of this graph
     */
    Set<EndpointPair<N>> edges();

    /**
     * Returns a live view of the nodes that an edge leads to from a node.
     *
     * @param node a node of this graph
     * @return the successors of {@code node}
     * @throws IllegalArgumentException if {@code node} is not in this graph
     */
    @Override
    Set<N> successors(N node);

    /**
     * Returns a live view of the nodes that an edge leads from to a node.
     *
     * @param node a node of this graph
     * @return the predecessors of {@code node}, which are its successors if this graph is undirected
     * @throws IllegalArgumentException if {@code node} is not in this graph
     */
    Set<N> predecessors(N node);

    /**
     * Returns a live view of the nodes that an edge connects to a node, either way: its successors, then its
     * predecessors that are not successors.
     *
     * @param node a node of this graph
     * @return the nodes adjacent to {@code node}
     * @throws IllegalArgumentException if {@code node} is not in this graph
     */
    Set<N> adjacentNodes(N node);

    /**
     * Returns the number of edges that lead from a node.
     *
     * @param node a node of this graph
     * @return the number of edges from {@code node}, which is its {@link #degree} if this graph is undirected
     * @throws IllegalArgumentException if {@code node} is not in this graph
     */
    int outDegree(N node);

    /**
     * Returns the number of edges that lead to a node.
     *
     * @param node a node of this graph
     * @return the number of edges to {@code node}, which is its {@link #degree} if this graph is undirected
     * @throws IllegalArgumentException if {@code node} is not in this graph
     */
    int inDegree(N node);

    /**
     * Returns the number of ends of edges at a node: an edge from the node to itself counts twice.
     *
     * @param node a node of this graph
     * @return the degree of {@code node}
     * @throws IllegalArgumentException if {@code node} is not in this graph
     */
    int degree(N node);

    /**
     * Tells whether an edge leads from a node to another, or connects them if this graph is undirected.
     *
     * @param nodeU the node the edge starts from
     * @param nodeV the node the edge leads to
     * @return whether there is such an edge; {@code false} if a node is not in this graph
     */
    boolean hasEdge(N nodeU, N nodeV);

    /**
     * Adds a node, without edges.
     *
     * @param node the node to add
     * @return whether the node was added: {@code false} if it was already in this graph
     * @throws UnsupportedOperationException if this graph is unmodifiable
     */
    boolean addNode(N node);

    /**
     * Adds an edge from a node to another, or between them if this graph is undirected, and adds the nodes that are not
     * in this graph yet.
     *
     * @param nodeU the node the edge starts from
     * @param nodeV the node the edge leads to, which may be {@code nodeU}
     * @return whether the edge was added: {@code false} if it was already in this graph
     * @throws UnsupportedOperationException if this graph is unmodifiable
     */
    boolean putEdge(N nodeU, N nodeV);

    /**
     * Removes a node and its edges.
     *
     * @param node the node to remove
     * @return whether the node was in this graph
     * @throws UnsupportedOperationException if this graph is unmodifiable
     */
    boolean removeNode(N node);

    /**
     * Removes the edge from a node to another, or between them if this graph is undirected. The nodes stay.
     *
     * @param nodeU the node the edge starts from
     * @param nodeV the node the edge leads to
     * @return whether the edge was in this graph
     * @throws UnsupportedOperationException if this graph is unmodifiable
     */
    boolean removeEdge(N nodeU, N nodeV);

    /**
     * Tells whether an object is a graph with the same nodes and edges, both directed or both undirected. The order of
     * the nodes and edges doesn't matter.
     *
     * @param obj the object to compare with
     * @return whether {@code obj} is an equal graph
     */
    @Override
    boolean equals(@Nullable Object obj);

    /**
     * Returns {@code 31 * nodes().hashCode() + edges().hashCode()}.
     *
     * @return the hash code of this graph
     */
    @Override
    int hashCode();
}
