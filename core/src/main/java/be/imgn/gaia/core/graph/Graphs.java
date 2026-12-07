package be.imgn.gaia.core.graph;

/**
 * Static factories for unmodifiable graphs, value graphs and networks.
 *
 * <ul>
 *   <li>They are unmodifiable: every mutator method throws {@link UnsupportedOperationException}, even when the call
 *       would not change the graph. Their views are unmodifiable too.
 *   <li>They iterate over their nodes and edges in the order of the graph they copy.
 *   <li>They are serializable if all their nodes, values and edges are.
 *   <li>They are thread-safe.
 *   <li>{@code equals} and {@code hashCode} follow the contracts of {@link Graph}, {@link ValueGraph} and
 *       {@link Network}, so a copy equals the graph it copies.
 * </ul>
 *
 * @since 0.3.0
 */
public final class Graphs {

    private Graphs() {}

    /**
     * Returns an unmodifiable copy of a graph.
     *
     * @param graph the graph to copy
     * @param <N> the type of the nodes
     * @return a graph with the nodes and edges of {@code graph}
     */
    public static <N> Graph<N> graphCopy(Graph<? extends N> graph) {
        return ImmutableGraph.copyOf(graph);
    }

    /**
     * Returns an unmodifiable copy of a value graph.
     *
     * @param graph the value graph to copy
     * @param <N> the type of the nodes
     * @param <V> the type of the values of the edges
     * @return a value graph with the nodes, edges and values of {@code graph}
     */
    public static <N, V> ValueGraph<N, V> valueGraphCopy(ValueGraph<? extends N, ? extends V> graph) {
        return ImmutableValueGraph.copyOf(graph);
    }

    /**
     * Returns an unmodifiable copy of a network.
     *
     * @param network the network to copy
     * @param <N> the type of the nodes
     * @param <E> the type of the edges
     * @return a network with the nodes and edges of {@code network}
     */
    public static <N, E> Network<N, E> networkCopy(Network<? extends N, ? extends E> network) {
        return ImmutableNetwork.copyOf(network);
    }
}
