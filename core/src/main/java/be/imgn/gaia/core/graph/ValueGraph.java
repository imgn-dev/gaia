package be.imgn.gaia.core.graph;

import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A graph whose edges each have a value, such as a weight, a distance or a label.
 *
 * <pre>{@code
 * ValueGraph<String, Integer> roads = HashValueGraph.undirected();
 * roads.putEdgeValue("Brussels", "Ghent", 56);
 * roads.putEdgeValue("Ghent", "Bruges", 50);
 * roads.edgeValue("Ghent", "Brussels"); // Optional[56]
 * }</pre>
 *
 * <p>It is a {@link Graph} otherwise, and follows the same rules: see there for directed and undirected graphs, the
 * order of iteration, the nodes that are not in the graph, and live views. {@link #asGraph()} is a view of it as a
 * graph without values.
 *
 * @param <N> the type of the nodes
 * @param <V> the type of the values of the edges
 * @since 0.3.0
 */
public interface ValueGraph<N, V> extends SuccessorsFunction<N> {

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
     * Returns a live view of the edges, as the pairs of nodes they connect, in the order that {@link Graph#edges()}
     * describes.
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
     * Returns the value of the edge from a node to another, or between them if this graph is undirected.
     *
     * @param nodeU the node the edge starts from
     * @param nodeV the node the edge leads to
     * @return the value of the edge, or an empty optional if there is no such edge or a node is not in this graph
     */
    Optional<V> edgeValue(N nodeU, N nodeV);

    /**
     * Returns a live, unmodifiable view of this graph without the values of its edges.
     *
     * @return this graph as a {@link Graph}
     */
    Graph<N> asGraph();

    /**
     * Adds a node, without edges.
     *
     * @param node the node to add
     * @return whether the node was added: {@code false} if it was already in this graph
     * @throws UnsupportedOperationException if this graph is unmodifiable
     */
    boolean addNode(N node);

    /**
     * Adds an edge from a node to another, or between them if this graph is undirected, with a value, or replaces the
     * value of the edge if there is one already. Adds the nodes that are not in this graph yet.
     *
     * @param nodeU the node the edge starts from
     * @param nodeV the node the edge leads to, which may be {@code nodeU}
     * @param value the value of the edge
     * @return the previous value of the edge, or an empty optional if the edge was added
     * @throws UnsupportedOperationException if this graph is unmodifiable
     */
    Optional<V> putEdgeValue(N nodeU, N nodeV, V value);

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
     * @return the value of the edge removed, or an empty optional if there was no such edge
     * @throws UnsupportedOperationException if this graph is unmodifiable
     */
    Optional<V> removeEdge(N nodeU, N nodeV);

    /**
     * Tells whether an object is a value graph with the same nodes, and the same edges with equal values, both directed
     * or both undirected. The order of the nodes and edges doesn't matter.
     *
     * @param obj the object to compare with
     * @return whether {@code obj} is an equal value graph
     */
    @Override
    boolean equals(@Nullable Object obj);

    /**
     * Returns {@code 31 * nodes().hashCode()} plus, for each edge, the hash code of its pair of nodes exclusive-or the
     * hash code of its value, as a {@link java.util.Map} from the edges to their values would.
     *
     * @return the hash code of this graph
     */
    @Override
    int hashCode();
}
