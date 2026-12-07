package be.imgn.gaia.core.graph;

/**
 * Gives the successors of a node: the nodes that an edge leads to from it, in one step.
 *
 * <p>The algorithms of this package take one, so they work both on the graphs of this package and on graphs that are
 * computed as they are walked, such as the states that follow each state of a game, which may be infinite:
 *
 * <pre>{@code
 * SuccessorsFunction<Position> moves = position -> position.legalMoves();
 * SuccessorsFunction<String> requires = requiresMultimap::get;
 * }</pre>
 *
 * <p>The successors of a node must not be {@code null} and must not contain {@code null}. An undirected graph gives
 * each node its neighbours: the edge from a node to its neighbour leads back from the neighbour.
 *
 * @param <N> the type of the nodes
 * @since 0.3.0
 */
@FunctionalInterface
public interface SuccessorsFunction<N> {

    /**
     * Returns the successors of a node.
     *
     * @param node the node
     * @return the nodes that an edge leads to from {@code node}
     */
    Iterable<? extends N> successors(N node);
}
