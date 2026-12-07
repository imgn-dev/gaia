package be.imgn.gaia.core.graph;

import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A graph whose edges are objects of their own, so that two nodes may be connected by several edges, such as the lines
 * of a transport network that run between the same two stations.
 *
 * <pre>{@code
 * Network<String, String> lines = HashNetwork.undirected();
 * lines.addEdge("Brussels", "Ghent", "IC 1");
 * lines.addEdge("Brussels", "Ghent", "IC 2");
 * lines.edgesConnecting("Ghent", "Brussels"); // [IC 1, IC 2]
 * lines.incidentNodes("IC 1");                 // [Brussels, Ghent]
 * }</pre>
 *
 * <p>Each edge is in a network once, connecting the same two nodes for as long as it is there. A network follows the
 * rules of a {@link Graph} otherwise: see there for directed and undirected graphs, the order of iteration, the nodes
 * that are not in the graph, and live views. Edges are iterated over in the order they were added. {@link #asGraph()}
 * is a view of it as a graph that connects two nodes once, however many edges connect them.
 *
 * @param <N> the type of the nodes
 * @param <E> the type of the edges
 * @since 0.3.0
 */
public interface Network<N, E> extends SuccessorsFunction<N> {

    /**
     * Tells whether each edge leads from a source to a target, rather than connecting two nodes both ways.
     *
     * @return whether this network is directed
     */
    boolean isDirected();

    /**
     * Returns a live view of the nodes, in the order they were added.
     *
     * @return the nodes of this network
     */
    Set<N> nodes();

    /**
     * Returns a live view of the edges, in the order they were added.
     *
     * @return the edges of this network
     */
    Set<E> edges();

    /**
     * Returns the nodes that an edge connects: ordered, from its source to its target, if this network is directed.
     *
     * @param edge an edge of this network
     * @return the endpoints of {@code edge}
     * @throws IllegalArgumentException if {@code edge} is not in this network
     */
    EndpointPair<N> incidentNodes(E edge);

    /**
     * Returns a live view of the nodes that an edge leads to from a node.
     *
     * @param node a node of this network
     * @return the successors of {@code node}
     * @throws IllegalArgumentException if {@code node} is not in this network
     */
    @Override
    Set<N> successors(N node);

    /**
     * Returns a live view of the nodes that an edge leads from to a node.
     *
     * @param node a node of this network
     * @return the predecessors of {@code node}, which are its successors if this network is undirected
     * @throws IllegalArgumentException if {@code node} is not in this network
     */
    Set<N> predecessors(N node);

    /**
     * Returns a live view of the nodes that an edge connects to a node, either way: its successors, then its
     * predecessors that are not successors.
     *
     * @param node a node of this network
     * @return the nodes adjacent to {@code node}
     * @throws IllegalArgumentException if {@code node} is not in this network
     */
    Set<N> adjacentNodes(N node);

    /**
     * Returns a live view of the edges that lead from a node.
     *
     * @param node a node of this network
     * @return the edges from {@code node}, which are all its edges if this network is undirected
     * @throws IllegalArgumentException if {@code node} is not in this network
     */
    Set<E> outEdges(N node);

    /**
     * Returns a live view of the edges that lead to a node.
     *
     * @param node a node of this network
     * @return the edges to {@code node}, which are all its edges if this network is undirected
     * @throws IllegalArgumentException if {@code node} is not in this network
     */
    Set<E> inEdges(N node);

    /**
     * Returns a live view of the edges that connect a node, either way: those that lead from it, then those that lead
     * to it and not from it.
     *
     * @param node a node of this network
     * @return the edges of {@code node}
     * @throws IllegalArgumentException if {@code node} is not in this network
     */
    Set<E> incidentEdges(N node);

    /**
     * Returns a live view of the edges that lead from a node to another, or connect them if this network is undirected.
     *
     * @param nodeU the node the edges start from
     * @param nodeV the node the edges lead to
     * @return the edges from {@code nodeU} to {@code nodeV}
     * @throws IllegalArgumentException if a node is not in this network
     */
    Set<E> edgesConnecting(N nodeU, N nodeV);

    /**
     * Returns the number of edges that lead from a node.
     *
     * @param node a node of this network
     * @return the number of edges from {@code node}, which is its {@link #degree} if this network is undirected
     * @throws IllegalArgumentException if {@code node} is not in this network
     */
    int outDegree(N node);

    /**
     * Returns the number of edges that lead to a node.
     *
     * @param node a node of this network
     * @return the number of edges to {@code node}, which is its {@link #degree} if this network is undirected
     * @throws IllegalArgumentException if {@code node} is not in this network
     */
    int inDegree(N node);

    /**
     * Returns the number of ends of edges at a node: an edge from the node to itself counts twice.
     *
     * @param node a node of this network
     * @return the degree of {@code node}
     * @throws IllegalArgumentException if {@code node} is not in this network
     */
    int degree(N node);

    /**
     * Returns a live, unmodifiable view of this network as a graph, in which two nodes are connected once if an edge of
     * this network connects them.
     *
     * @return this network as a {@link Graph}
     */
    Graph<N> asGraph();

    /**
     * Adds a node, without edges.
     *
     * @param node the node to add
     * @return whether the node was added: {@code false} if it was already in this network
     * @throws UnsupportedOperationException if this network is unmodifiable
     */
    boolean addNode(N node);

    /**
     * Adds an edge from a node to another, or between them if this network is undirected, and adds the nodes that are
     * not in this network yet.
     *
     * @param nodeU the node the edge starts from
     * @param nodeV the node the edge leads to, which may be {@code nodeU}
     * @param edge the edge
     * @return whether the edge was added: {@code false} if it already connected the same nodes
     * @throws IllegalArgumentException if {@code edge} is in this network already, connecting other nodes
     * @throws UnsupportedOperationException if this network is unmodifiable
     */
    boolean addEdge(N nodeU, N nodeV, E edge);

    /**
     * Removes a node and its edges.
     *
     * @param node the node to remove
     * @return whether the node was in this network
     * @throws UnsupportedOperationException if this network is unmodifiable
     */
    boolean removeNode(N node);

    /**
     * Removes an edge. Its nodes stay.
     *
     * @param edge the edge to remove
     * @return whether the edge was in this network
     * @throws UnsupportedOperationException if this network is unmodifiable
     */
    boolean removeEdge(E edge);

    /**
     * Tells whether an object is a network with the same nodes and edges, each edge connecting the same nodes, both
     * directed or both undirected. The order of the nodes and edges doesn't matter.
     *
     * @param obj the object to compare with
     * @return whether {@code obj} is an equal network
     */
    @Override
    boolean equals(@Nullable Object obj);

    /**
     * Returns {@code 31 * nodes().hashCode()} plus, for each edge, its hash code exclusive-or the hash code of its
     * {@link #incidentNodes}, as a {@link java.util.Map} from the edges to their nodes would.
     *
     * @return the hash code of this network
     */
    @Override
    int hashCode();
}
