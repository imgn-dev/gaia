package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.jspecify.annotations.Nullable;

/**
 * Walks through the nodes that can be reached from some nodes, and orders the nodes of a directed graph so that each
 * comes before its successors.
 *
 * <p>Each method takes a {@link SuccessorsFunction}: a graph of this package, or a function that computes the
 * successors of a node, such as a method of the caller's own types, {@code multimap::get} or the next states of a
 * simulation. Nodes are compared with {@link Object#equals(Object)} and {@link Object#hashCode()}, so a cycle only
 * leads to nodes that were already reached.
 *
 * <pre>{@code
 * Graph<String> requires = ...;
 * Set<String> withinOneStep = Traversals.breadthFirst(List.of("app"), requires)
 *         .takeWhile(reached -> reached.depth() <= 1)
 *         .map(Traversals.Reached::node)
 *         .collect(Collectors.toSet());
 * List<String> buildOrder = Traversals.topologicalOrder(requires.nodes(), requires::predecessors);
 * }</pre>
 *
 * <p>The traversals are lazy streams, which may be infinite: they ask for the successors of a node when they need them.
 * {@link #topologicalOrder} and {@link #findCycle} go through all the nodes that can be reached, which must be finite.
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
     * successors at depth 1, in the order that {@code successors} gives them, then theirs, and so on.
     *
     * <p>The stream asks for the successors of a node when it moves past that node. {@code takeWhile(reached ->
     * reached.depth() <= n)} stops it after depth {@code n}, once it has asked for the successors of every node at
     * depth {@code n}.
     *
     * @param starts the nodes to start from, at depth 0
     * @param successors the function that gives the nodes reached in one step from a node
     * @param <N> the type of the nodes
     * @return the nodes reached, with their depth, in breadth-first order
     * @throws NullPointerException if {@code starts}, {@code successors} or a starting node is {@code null}; the stream
     *     throws it if {@code successors} returns {@code null} or a {@code null} node
     */
    public static <N> Stream<Reached<N>> breadthFirst(
            Collection<? extends N> starts, SuccessorsFunction<N> successors) {
        var nodes = Nodes.<N>copyOf(starts, "starts", "A starting node is null");
        requireNonNull(successors, "successors");
        var queue = new ArrayDeque<Reached<N>>();
        var reached = new HashSet<N>();
        for (N start : nodes) {
            if (reached.add(start)) {
                queue.add(new Reached<>(start, 0));
            }
        }
        return StreamSupport.stream(new BreadthFirst<>(queue, reached, successors), false);
    }

    /**
     * Returns the nodes that can be reached from some starting nodes, depth first, each node before its successors:
     * from the first starting node, its first successor, then the first successor of that node, and so on, before the
     * second successor of each, then the second starting node if it wasn't reached already.
     *
     * <p>The stream asks for the successors of a node when it moves past that node.
     *
     * @param starts the nodes to start from
     * @param successors the function that gives the nodes reached in one step from a node
     * @param <N> the type of the nodes
     * @return the nodes reached, each once, in depth-first pre-order
     * @throws NullPointerException if {@code starts}, {@code successors} or a starting node is {@code null}; the stream
     *     throws it if {@code successors} returns {@code null} or a {@code null} node
     */
    public static <N> Stream<N> depthFirstPreOrder(Collection<? extends N> starts, SuccessorsFunction<N> successors) {
        var nodes = Nodes.<N>copyOf(starts, "starts", "A starting node is null");
        requireNonNull(successors, "successors");
        return StreamSupport.stream(new PreOrder<>(nodes.iterator(), successors), false);
    }

    /**
     * Returns the nodes that can be reached from some starting nodes, depth first, each node after the nodes it leads
     * to that weren't reached before it: in the order a recursive walk from each starting node would finish them.
     *
     * <p>The stream asks for the successors of a node when it reaches that node.
     *
     * @param starts the nodes to start from
     * @param successors the function that gives the nodes reached in one step from a node
     * @param <N> the type of the nodes
     * @return the nodes reached, each once, in depth-first post-order
     * @throws NullPointerException if {@code starts}, {@code successors} or a starting node is {@code null}; the stream
     *     throws it if {@code successors} returns {@code null} or a {@code null} node
     */
    public static <N> Stream<N> depthFirstPostOrder(Collection<? extends N> starts, SuccessorsFunction<N> successors) {
        var nodes = Nodes.<N>copyOf(starts, "starts", "A starting node is null");
        requireNonNull(successors, "successors");
        return StreamSupport.stream(new PostOrder<>(nodes.iterator(), successors), false);
    }

    /**
     * Returns some nodes and all the nodes they lead to, each before its successors. Nodes that don't depend on each
     * other keep the order in which they are given or reached: the given nodes first, in their order.
     *
     * @param nodes the nodes to order, with all the nodes they lead to
     * @param successors the function that gives the nodes reached in one step from a node
     * @param <N> the type of the nodes
     * @return the nodes, each before its successors, in an unmodifiable list
     * @throws IllegalArgumentException if the nodes have a cycle, which the message shows, as in {@code a -> b -> a}
     * @throws NullPointerException if {@code nodes}, {@code successors} or a node is {@code null}, or if
     *     {@code successors} returns {@code null} or a {@code null} node
     */
    public static <N> List<N> topologicalOrder(Collection<? extends N> nodes, SuccessorsFunction<N> successors) {
        var given = Nodes.<N>copyOf(nodes, "nodes", "A node is null");
        requireNonNull(successors, "successors");
        var next = successorLists(given, successors);
        var predecessorCounts = new HashMap<N, Integer>();
        for (var targets : next.values()) {
            for (N target : targets) {
                predecessorCounts.merge(target, 1, Integer::sum);
            }
        }
        var ready = new ArrayDeque<N>();
        for (N node : next.keySet()) {
            if (!predecessorCounts.containsKey(node)) {
                ready.add(node);
            }
        }
        var order = new ArrayList<N>(next.size());
        while (!ready.isEmpty()) {
            N node = ready.remove();
            order.add(node);
            for (N target : requireNonNull(next.get(node))) {
                if (predecessorCounts.merge(target, -1, Integer::sum) == 0) {
                    ready.add(target);
                }
            }
        }
        if (order.size() < next.size()) {
            var ordered = new HashSet<>(order);
            var left = next.keySet().stream()
                    .filter(node -> !ordered.contains(node))
                    .toList();
            var cycle =
                    findCycle(left, node -> next.getOrDefault(node, List.of())).orElseThrow();
            throw new IllegalArgumentException("The graph has a cycle: "
                    + Stream.concat(cycle.stream(), Stream.of(cycle.getFirst()))
                            .map(String::valueOf)
                            .collect(Collectors.joining(" -> ")));
        }
        return List.copyOf(order);
    }

    /** Returns the successors of each node that the given nodes lead to, the given nodes first. */
    private static <N> Map<N, List<N>> successorLists(List<N> nodes, SuccessorsFunction<N> successors) {
        var next = new LinkedHashMap<N, List<N>>();
        var pending = new ArrayDeque<>(nodes);
        while (!pending.isEmpty()) {
            N node = pending.remove();
            if (!next.containsKey(node)) {
                var targets = new ArrayList<N>();
                Nodes.successors(successors, node).forEachRemaining(targets::add);
                next.put(node, targets);
                pending.addAll(targets);
            }
        }
        return next;
    }

    /**
     * Returns a cycle among some nodes and the nodes they lead to: nodes that each lead to the next, the last one
     * leading back to the first. An edge from a node to itself is a cycle of that one node.
     *
     * @param nodes the nodes to look from
     * @param successors the function that gives the nodes reached in one step from a node
     * @param <N> the type of the nodes
     * @return the nodes of a cycle, in an unmodifiable list, or an empty optional if there is none
     * @throws NullPointerException if {@code nodes}, {@code successors} or a node is {@code null}, or if
     *     {@code successors} returns {@code null} or a {@code null} node
     */
    public static <N> Optional<List<N>> findCycle(Collection<? extends N> nodes, SuccessorsFunction<N> successors) {
        var given = Nodes.<N>copyOf(nodes, "nodes", "A node is null");
        requireNonNull(successors, "successors");
        var finished = new HashSet<N>();
        var onPath = new HashSet<N>();
        var path = new ArrayDeque<Frame<N>>();
        for (N start : given) {
            if (finished.contains(start)) {
                continue;
            }
            path.push(new Frame<>(start, Nodes.successors(successors, start)));
            onPath.add(start);
            while (!path.isEmpty()) {
                var frame = path.element();
                if (frame.successors().hasNext()) {
                    N next = frame.successors().next();
                    if (onPath.contains(next)) {
                        return Optional.of(cycle(path, next));
                    }
                    if (!finished.contains(next)) {
                        path.push(new Frame<>(next, Nodes.successors(successors, next)));
                        onPath.add(next);
                    }
                } else {
                    path.pop();
                    onPath.remove(frame.node());
                    finished.add(frame.node());
                }
            }
        }
        return Optional.empty();
    }

    /** Returns the nodes of the path from {@code first} to its end, which leads back to {@code first}. */
    private static <N> List<N> cycle(ArrayDeque<Frame<N>> path, N first) {
        var cycle = new ArrayList<N>();
        for (var frames = path.descendingIterator(); frames.hasNext(); ) {
            N node = frames.next().node();
            if (!cycle.isEmpty() || node.equals(first)) {
                cycle.add(node);
            }
        }
        return List.copyOf(cycle);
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

    /** A node whose successors are being walked through. */
    private record Frame<N>(N node, Iterator<N> successors) {}

    private static final class BreadthFirst<N> extends Spliterators.AbstractSpliterator<Reached<N>> {

        private final ArrayDeque<Reached<N>> queue;
        private final Set<N> reached;
        private final SuccessorsFunction<N> successors;

        /** The last node given, whose successors are only asked for when the next node is. */
        private @Nullable Reached<N> last;

        BreadthFirst(ArrayDeque<Reached<N>> queue, Set<N> reached, SuccessorsFunction<N> successors) {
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
                var depth = previous.depth() + 1;
                for (var next = Nodes.successors(successors, previous.node()); next.hasNext(); ) {
                    N successor = next.next();
                    if (reached.add(successor)) {
                        queue.add(new Reached<>(successor, depth));
                    }
                }
            }
            var next = queue.poll();
            if (next == null) {
                return false;
            }
            last = next;
            action.accept(next);
            return true;
        }
    }

    private static final class PreOrder<N> extends Spliterators.AbstractSpliterator<N> {

        private final Iterator<N> starts;
        private final SuccessorsFunction<N> successors;
        private final Set<N> reached = new HashSet<>();
        private final ArrayDeque<Iterator<N>> path = new ArrayDeque<>();

        /** The last node given, whose successors are only asked for when the next node is. */
        private @Nullable N last;

        PreOrder(Iterator<N> starts, SuccessorsFunction<N> successors) {
            super(Long.MAX_VALUE, Spliterator.ORDERED | Spliterator.DISTINCT | Spliterator.NONNULL);
            this.starts = starts;
            this.successors = successors;
        }

        @Override
        public boolean tryAdvance(Consumer<? super N> action) {
            var previous = last;
            if (previous != null) {
                last = null;
                path.push(Nodes.successors(successors, previous));
            }
            while (!path.isEmpty()) {
                var next = path.element();
                if (!next.hasNext()) {
                    path.pop();
                } else {
                    N node = next.next();
                    if (reached.add(node)) {
                        return give(node, action);
                    }
                }
            }
            while (starts.hasNext()) {
                N start = starts.next();
                if (reached.add(start)) {
                    return give(start, action);
                }
            }
            return false;
        }

        private boolean give(N node, Consumer<? super N> action) {
            last = node;
            action.accept(node);
            return true;
        }
    }

    private static final class PostOrder<N> extends Spliterators.AbstractSpliterator<N> {

        private final Iterator<N> starts;
        private final SuccessorsFunction<N> successors;
        private final Set<N> reached = new HashSet<>();
        private final ArrayDeque<Frame<N>> path = new ArrayDeque<>();

        PostOrder(Iterator<N> starts, SuccessorsFunction<N> successors) {
            super(Long.MAX_VALUE, Spliterator.ORDERED | Spliterator.DISTINCT | Spliterator.NONNULL);
            this.starts = starts;
            this.successors = successors;
        }

        @Override
        public boolean tryAdvance(Consumer<? super N> action) {
            while (true) {
                var frame = path.peek();
                if (frame == null) {
                    if (!enterNextStart()) {
                        return false;
                    }
                } else if (frame.successors().hasNext()) {
                    N next = frame.successors().next();
                    if (reached.add(next)) {
                        path.push(new Frame<>(next, Nodes.successors(successors, next)));
                    }
                } else {
                    path.pop();
                    action.accept(frame.node());
                    return true;
                }
            }
        }

        private boolean enterNextStart() {
            while (starts.hasNext()) {
                N start = starts.next();
                if (reached.add(start)) {
                    path.push(new Frame<>(start, Nodes.successors(successors, start)));
                    return true;
                }
            }
            return false;
        }
    }
}
