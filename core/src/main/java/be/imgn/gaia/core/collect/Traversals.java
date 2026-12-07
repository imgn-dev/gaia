package be.imgn.gaia.core.collect;

import static java.util.Objects.requireNonNull;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.jspecify.annotations.Nullable;

/**
 * Walks through the nodes that can be reached from some nodes, one step after the other.
 *
 * <p>There is no graph type: a function gives the successors of each node, the nodes that can be reached from it in one
 * step. It can be a method of the caller's own types, a {@link Multimap#get(Object) multimap::get} or a function that
 * computes the next states of a simulation.
 *
 * <pre>{@code
 * SetMultimap<String, String> requires = ...;
 * Stream<Traversals.Reached<String>> modules = Traversals.breadthFirst(List.of("app"), requires::get);
 *
 * Set<String> withinOneStep = modules
 *         .takeWhile(reached -> reached.depth() <= 1)
 *         .map(Traversals.Reached::node)
 *         .collect(Collectors.toSet());
 * }</pre>
 *
 * @since 0.3.0
 */
public final class Traversals {

    private Traversals() {}

    /**
     * Returns the nodes that can be reached from some starting nodes, nearest first, each with its depth: the fewest
     * steps it takes to reach it.
     *
     * <p>The stream has each node once, at its depth: the starting nodes, in their order and at depth 0, then their
     * successors at depth 1, in the order that {@code successors} gives them, then theirs, and so on. Nodes are
     * compared with {@link Object#equals(Object)} and {@link Object#hashCode()}, so a cycle only leads to nodes that
     * were already reached.
     *
     * <p>The stream is lazy and may be infinite: it asks for the successors of a node when it moves past that node.
     * {@code takeWhile(reached -> reached.depth() <= n)} stops it after depth {@code n}, once it has asked for the
     * successors of every node at depth {@code n}.
     *
     * @param starts the nodes to start from, at depth 0
     * @param successors the function that gives the nodes reached in one step from a node
     * @param <N> the type of the nodes
     * @return the nodes reached, with their depth, in breadth-first order
     * @throws NullPointerException if {@code starts}, {@code successors} or a starting node is {@code null}; the stream
     *     throws it if {@code successors} returns {@code null} or a {@code null} node
     */
    public static <N> Stream<Reached<N>> breadthFirst(
            Collection<? extends N> starts, Function<? super N, ? extends Iterable<? extends N>> successors) {
        requireNonNull(starts, "starts");
        requireNonNull(successors, "successors");
        var queue = new ArrayDeque<Reached<N>>();
        var reached = new HashSet<N>();
        for (N start : starts) {
            requireNonNull(start, "A starting node is null");
            if (reached.add(start)) {
                queue.add(new Reached<>(start, 0));
            }
        }
        var nodes = new BreadthFirst<N>(queue, reached, successors);
        return StreamSupport.stream(nodes, false);
    }

    /**
     * A node of a traversal, with its depth.
     *
     * @param node the node
     * @param depth the fewest steps it takes to reach the node from the starting nodes, which are at depth 0
     * @param <N> the type of the nodes
     * @since 0.3.0
     */
    public record Reached<N>(N node, int depth) {}

    private static final class BreadthFirst<N> extends Spliterators.AbstractSpliterator<Reached<N>> {

        private final ArrayDeque<Reached<N>> queue;
        private final Set<N> reached;
        private final Function<? super N, ? extends Iterable<? extends N>> successors;

        /** The last node given, whose successors are only asked for when the next node is. */
        private @Nullable Reached<N> last;

        BreadthFirst(
                ArrayDeque<Reached<N>> queue,
                Set<N> reached,
                Function<? super N, ? extends Iterable<? extends N>> successors) {
            super(Long.MAX_VALUE, Spliterator.ORDERED | Spliterator.DISTINCT | Spliterator.NONNULL);
            this.queue = queue;
            this.reached = reached;
            this.successors = successors;
        }

        @Override
        public boolean tryAdvance(Consumer<? super Reached<N>> action) {
            var previous = last;
            if (previous != null) {
                last = null;
                visit(previous);
            }
            var next = queue.poll();
            if (next == null) {
                return false;
            }
            last = next;
            action.accept(next);
            return true;
        }

        private void visit(Reached<N> from) {
            var node = from.node();
            var next = successors.apply(node);
            requireNonNull(next, () -> "The successors of " + node + " are null");
            var depth = from.depth() + 1;
            for (N successor : next) {
                requireNonNull(successor, () -> "A successor of " + node + " is null");
                if (reached.add(successor)) {
                    queue.add(new Reached<>(successor, depth));
                }
            }
        }
    }
}
