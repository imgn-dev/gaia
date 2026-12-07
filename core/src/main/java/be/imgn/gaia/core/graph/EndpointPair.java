package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import org.jspecify.annotations.Nullable;

/**
 * The two nodes that an edge connects: an {@link Ordered} pair, from a source to a target, in a directed graph, and an
 * {@link Unordered} pair in an undirected graph.
 *
 * @param <N> the type of the nodes
 * @since 0.3.0
 */
public sealed interface EndpointPair<N> permits EndpointPair.Ordered, EndpointPair.Unordered {

    /**
     * Returns the first node: the source of an ordered pair.
     *
     * @return the first node
     */
    N nodeU();

    /**
     * Returns the second node: the target of an ordered pair.
     *
     * @return the second node
     */
    N nodeV();

    /**
     * Returns the node at the other end of the edge.
     *
     * @param node one of the two nodes
     * @return the other node, or {@code node} itself if the edge connects it to itself
     * @throws IllegalArgumentException if {@code node} is neither of the two nodes
     */
    default N adjacentNode(N node) {
        requireNonNull(node, "node");
        if (node.equals(nodeU())) {
            return nodeV();
        }
        if (node.equals(nodeV())) {
            return nodeU();
        }
        throw new IllegalArgumentException(node + " is not an endpoint of " + this);
    }

    /**
     * The endpoints of an edge of a directed graph, from a source to a target. Two ordered pairs are equal when they
     * have the same source and the same target.
     *
     * @param source the node the edge starts from
     * @param target the node the edge leads to
     * @param <N> the type of the nodes
     * @since 0.3.0
     */
    record Ordered<N>(N source, N target) implements EndpointPair<N> {

        /**
         * Creates an ordered pair.
         *
         * @param source the node the edge starts from
         * @param target the node the edge leads to
         */
        public Ordered {
            requireNonNull(source, "source");
            requireNonNull(target, "target");
        }

        @Override
        public N nodeU() {
            return source;
        }

        @Override
        public N nodeV() {
            return target;
        }

        /**
         * Returns the pair as {@code <source -> target>}.
         *
         * @return the text of this pair
         */
        @Override
        public String toString() {
            return "<" + source + " -> " + target + ">";
        }
    }

    /**
     * The endpoints of an edge of an undirected graph. Two unordered pairs are equal when they have the same two nodes,
     * in either order.
     *
     * @param nodeU one of the nodes
     * @param nodeV the other node
     * @param <N> the type of the nodes
     * @since 0.3.0
     */
    record Unordered<N>(N nodeU, N nodeV) implements EndpointPair<N> {

        /**
         * Creates an unordered pair.
         *
         * @param nodeU one of the nodes
         * @param nodeV the other node
         */
        public Unordered {
            requireNonNull(nodeU, "nodeU");
            requireNonNull(nodeV, "nodeV");
        }

        /**
         * Tells whether an object is an unordered pair of the same two nodes, in either order.
         *
         * @param obj the object to compare with
         * @return whether {@code obj} is an equal pair
         */
        @Override
        public boolean equals(@Nullable Object obj) {
            return obj instanceof Unordered<?> other
                    && ((nodeU.equals(other.nodeU) && nodeV.equals(other.nodeV))
                            || (nodeU.equals(other.nodeV) && nodeV.equals(other.nodeU)));
        }

        /**
         * Returns the sum of the hash codes of the two nodes, which doesn't depend on their order.
         *
         * @return the hash code of this pair
         */
        @Override
        public int hashCode() {
            return nodeU.hashCode() + nodeV.hashCode();
        }

        /**
         * Returns the pair as {@code [nodeU, nodeV]}.
         *
         * @return the text of this pair
         */
        @Override
        public String toString() {
            return "[" + nodeU + ", " + nodeV + "]";
        }
    }
}
