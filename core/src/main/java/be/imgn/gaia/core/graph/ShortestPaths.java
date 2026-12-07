package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToDoubleBiFunction;
import java.util.function.ToDoubleFunction;
import java.util.function.ToLongBiFunction;
import java.util.function.ToLongFunction;
import org.jspecify.annotations.Nullable;

/**
 * Finds the shortest paths from some nodes: with the fewest edges, or with the smallest total cost of their edges.
 *
 * <pre>{@code
 * ValueGraph<String, Integer> roads = ...;
 * Optional<ShortestPaths.LongPath<String>> route = ShortestPaths.shortestPathLong(
 *         List.of("Brussels"), roads, (from, to) -> roads.edgeValue(from, to).orElseThrow(), "Bruges"::equals);
 *
 * Optional<List<State>> solution = ShortestPaths.shortestPath(List.of(start), State::moves, State::isSolved);
 * }</pre>
 *
 * <p>Each method takes a {@link SuccessorsFunction}: a graph of this package, or a function that computes the
 * successors of a node, such as the states that follow a state of a puzzle. The methods that look for a target stop
 * when they find it, so they work on infinite graphs where a target can be reached; {@code shortestPathsLong} and
 * {@code shortestPathsDouble} go through all the nodes that can be reached, which must be finite.
 *
 * <p>Costs are {@code long} or {@code double} numbers, by methods whose names say which, given by a function of the two
 * nodes of each edge. They must not be negative: a negative cost, or a cost that is not a number, throws
 * {@link IllegalArgumentException} when the search meets it. A sum of {@code long} costs that overflows throws
 * {@link ArithmeticException}.
 *
 * @since 0.3.0
 */
public final class ShortestPaths {

    private ShortestPaths() {}

    /**
     * Returns a path with the fewest edges from one of some starting nodes to a target, found breadth first.
     *
     * @param starts the nodes the path may start from
     * @param successors the function that gives the nodes reached in one step from a node
     * @param target tells whether a node is a target
     * @param <N> the type of the nodes
     * @return the nodes of the path, from a starting node to a target, in an unmodifiable list, or an empty optional if
     *     no target can be reached; a starting node that is a target is a path of its own
     * @throws NullPointerException if an argument or a starting node is {@code null}, or if {@code successors} returns
     *     {@code null} or a {@code null} node
     */
    public static <N> Optional<List<N>> shortestPath(
            Collection<? extends N> starts, SuccessorsFunction<N> successors, Predicate<? super N> target) {
        var nodes = Nodes.<N>copyOf(starts, "starts", "A starting node is null");
        requireNonNull(successors, "successors");
        requireNonNull(target, "target");
        var previous = new HashMap<N, N>();
        var reached = new HashSet<N>();
        var pending = new ArrayDeque<N>();
        for (N start : nodes) {
            if (reached.add(start)) {
                if (target.test(start)) {
                    return Optional.of(List.of(start));
                }
                pending.add(start);
            }
        }
        while (!pending.isEmpty()) {
            N node = pending.remove();
            for (var next = Nodes.successors(successors, node); next.hasNext(); ) {
                N successor = next.next();
                if (reached.add(successor)) {
                    previous.put(successor, node);
                    if (target.test(successor)) {
                        return Optional.of(Nodes.path(previous, successor));
                    }
                    pending.add(successor);
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Returns a path with the smallest total cost from one of some starting nodes to a target, found with Dijkstra's
     * algorithm.
     *
     * @param starts the nodes the path may start from
     * @param successors the function that gives the nodes reached in one step from a node
     * @param cost the cost of the edge from a node to one of its successors, which must not be negative
     * @param target tells whether a node is a target
     * @param <N> the type of the nodes
     * @return the path, from a starting node to a target, or an empty optional if no target can be reached
     * @throws IllegalArgumentException if a cost is negative
     * @throws ArithmeticException if the cost of a path overflows a {@code long}
     * @throws NullPointerException if an argument or a starting node is {@code null}, or if {@code successors} returns
     *     {@code null} or a {@code null} node
     */
    public static <N> Optional<LongPath<N>> shortestPathLong(
            Collection<? extends N> starts,
            SuccessorsFunction<N> successors,
            ToLongBiFunction<? super N, ? super N> cost,
            Predicate<? super N> target) {
        requireNonNull(target, "target");
        return Optional.ofNullable(new LongSearch<>(starts, successors, cost, node -> 0L)
                .run(target)
                .toTarget());
    }

    /**
     * Returns a path with the smallest total cost from one of some starting nodes to a target, found with the A*
     * algorithm: Dijkstra's, guided towards the targets by an estimate of the cost that is left from each node.
     *
     * <p>The estimate must be consistent: never more than the cost of an edge plus the estimate from the node it leads
     * to, and 0 at a target. Then it never overestimates, and the path is a shortest one; it isn't checked. The closer
     * it is to the real cost, the fewer nodes the search goes through. An estimate of 0 is Dijkstra's algorithm.
     *
     * @param starts the nodes the path may start from
     * @param successors the function that gives the nodes reached in one step from a node
     * @param cost the cost of the edge from a node to one of its successors, which must not be negative
     * @param target tells whether a node is a target
     * @param estimate the estimate of the smallest cost from a node to a target, which must not be negative
     * @param <N> the type of the nodes
     * @return the path, from a starting node to a target, or an empty optional if no target can be reached
     * @throws IllegalArgumentException if a cost or an estimate is negative
     * @throws ArithmeticException if the cost of a path overflows a {@code long}
     * @throws NullPointerException if an argument or a starting node is {@code null}, or if {@code successors} returns
     *     {@code null} or a {@code null} node
     */
    public static <N> Optional<LongPath<N>> shortestPathLong(
            Collection<? extends N> starts,
            SuccessorsFunction<N> successors,
            ToLongBiFunction<? super N, ? super N> cost,
            Predicate<? super N> target,
            ToLongFunction<? super N> estimate) {
        requireNonNull(target, "target");
        requireNonNull(estimate, "estimate");
        return Optional.ofNullable(
                new LongSearch<>(starts, successors, cost, estimate).run(target).toTarget());
    }

    /**
     * Returns the paths with the smallest total cost from some starting nodes to every node they lead to, found with
     * Dijkstra's algorithm.
     *
     * @param starts the nodes the paths start from
     * @param successors the function that gives the nodes reached in one step from a node
     * @param cost the cost of the edge from a node to one of its successors, which must not be negative
     * @param <N> the type of the nodes
     * @return the shortest paths to the nodes reached
     * @throws IllegalArgumentException if a cost is negative
     * @throws ArithmeticException if the cost of a path overflows a {@code long}
     * @throws NullPointerException if an argument or a starting node is {@code null}, or if {@code successors} returns
     *     {@code null} or a {@code null} node
     */
    public static <N> LongPathTree<N> shortestPathsLong(
            Collection<? extends N> starts,
            SuccessorsFunction<N> successors,
            ToLongBiFunction<? super N, ? super N> cost) {
        var search = new LongSearch<>(starts, successors, cost, node -> 0L).run(null);
        return new LongPathTree<>(search.distances, search.previous, search.settled);
    }

    /**
     * Returns a path with the smallest total cost from one of some starting nodes to a target, found with Dijkstra's
     * algorithm.
     *
     * @param starts the nodes the path may start from
     * @param successors the function that gives the nodes reached in one step from a node
     * @param cost the cost of the edge from a node to one of its successors, which must not be negative
     * @param target tells whether a node is a target
     * @param <N> the type of the nodes
     * @return the path, from a starting node to a target, or an empty optional if no target can be reached
     * @throws IllegalArgumentException if a cost is negative or is not a number
     * @throws NullPointerException if an argument or a starting node is {@code null}, or if {@code successors} returns
     *     {@code null} or a {@code null} node
     */
    public static <N> Optional<DoublePath<N>> shortestPathDouble(
            Collection<? extends N> starts,
            SuccessorsFunction<N> successors,
            ToDoubleBiFunction<? super N, ? super N> cost,
            Predicate<? super N> target) {
        requireNonNull(target, "target");
        return Optional.ofNullable(new DoubleSearch<>(starts, successors, cost, node -> 0.0)
                .run(target)
                .toTarget());
    }

    /**
     * Returns a path with the smallest total cost from one of some starting nodes to a target, found with the A*
     * algorithm, as {@link #shortestPathLong(Collection, SuccessorsFunction, ToLongBiFunction, Predicate,
     * ToLongFunction)} does, with {@code double} costs.
     *
     * @param starts the nodes the path may start from
     * @param successors the function that gives the nodes reached in one step from a node
     * @param cost the cost of the edge from a node to one of its successors, which must not be negative
     * @param target tells whether a node is a target
     * @param estimate the estimate of the smallest cost from a node to a target, which must not be negative
     * @param <N> the type of the nodes
     * @return the path, from a starting node to a target, or an empty optional if no target can be reached
     * @throws IllegalArgumentException if a cost or an estimate is negative or is not a number
     * @throws NullPointerException if an argument or a starting node is {@code null}, or if {@code successors} returns
     *     {@code null} or a {@code null} node
     */
    public static <N> Optional<DoublePath<N>> shortestPathDouble(
            Collection<? extends N> starts,
            SuccessorsFunction<N> successors,
            ToDoubleBiFunction<? super N, ? super N> cost,
            Predicate<? super N> target,
            ToDoubleFunction<? super N> estimate) {
        requireNonNull(target, "target");
        requireNonNull(estimate, "estimate");
        return Optional.ofNullable(new DoubleSearch<>(starts, successors, cost, estimate)
                .run(target)
                .toTarget());
    }

    /**
     * Returns the paths with the smallest total cost from some starting nodes to every node they lead to, found with
     * Dijkstra's algorithm.
     *
     * @param starts the nodes the paths start from
     * @param successors the function that gives the nodes reached in one step from a node
     * @param cost the cost of the edge from a node to one of its successors, which must not be negative
     * @param <N> the type of the nodes
     * @return the shortest paths to the nodes reached
     * @throws IllegalArgumentException if a cost is negative or is not a number
     * @throws NullPointerException if an argument or a starting node is {@code null}, or if {@code successors} returns
     *     {@code null} or a {@code null} node
     */
    public static <N> DoublePathTree<N> shortestPathsDouble(
            Collection<? extends N> starts,
            SuccessorsFunction<N> successors,
            ToDoubleBiFunction<? super N, ? super N> cost) {
        var search = new DoubleSearch<>(starts, successors, cost, node -> 0.0).run(null);
        return new DoublePathTree<>(search.distances, search.previous, search.settled);
    }

    /**
     * A path and its total cost.
     *
     * @param nodes the nodes of the path, from its start to its end, which are the same node for a path without edges
     * @param cost the sum of the costs of its edges
     * @param <N> the type of the nodes
     * @since 0.3.0
     */
    public record LongPath<N>(List<N> nodes, long cost) {

        /**
         * Creates a path.
         *
         * @param nodes the nodes of the path, from its start to its end, copied
         * @param cost the sum of the costs of its edges
         * @throws IllegalArgumentException if {@code nodes} is empty or {@code cost} is negative
         */
        public LongPath {
            nodes = List.copyOf(nodes);
            if (nodes.isEmpty()) {
                throw new IllegalArgumentException("A path has at least one node");
            }
            if (cost < 0) {
                throw new IllegalArgumentException("The cost of a path is not negative: " + cost);
            }
        }
    }

    /**
     * A path and its total cost.
     *
     * @param nodes the nodes of the path, from its start to its end, which are the same node for a path without edges
     * @param cost the sum of the costs of its edges
     * @param <N> the type of the nodes
     * @since 0.3.0
     */
    public record DoublePath<N>(List<N> nodes, double cost) {

        /**
         * Creates a path.
         *
         * @param nodes the nodes of the path, from its start to its end, copied
         * @param cost the sum of the costs of its edges
         * @throws IllegalArgumentException if {@code nodes} is empty, or {@code cost} is negative or is not a number
         */
        public DoublePath {
            nodes = List.copyOf(nodes);
            if (nodes.isEmpty()) {
                throw new IllegalArgumentException("A path has at least one node");
            }
            if (!(cost >= 0)) {
                throw new IllegalArgumentException("The cost of a path is not negative: " + cost);
            }
        }
    }

    /**
     * The shortest paths from some starting nodes to every node they lead to, with {@code long} costs.
     *
     * @param <N> the type of the nodes
     * @since 0.3.0
     */
    public static final class LongPathTree<N> {

        private final Map<N, Long> distances;
        private final Map<N, N> previous;
        private final Set<N> nodes;

        private LongPathTree(Map<N, Long> distances, Map<N, N> previous, Set<N> nodes) {
            this.distances = distances;
            this.previous = previous;
            this.nodes = Collections.unmodifiableSet(nodes);
        }

        /**
         * Returns the nodes reached, nearest first.
         *
         * @return the nodes that a path leads to, the starting nodes included
         */
        public Set<N> nodes() {
            return nodes;
        }

        /**
         * Returns the cost of the shortest path to a node.
         *
         * @param node the node
         * @return the cost, or an empty optional if {@code node} cannot be reached
         */
        public OptionalLong distance(N node) {
            requireNonNull(node, "node");
            return nodes.contains(node) ? OptionalLong.of(requireNonNull(distances.get(node))) : OptionalLong.empty();
        }

        /**
         * Returns a shortest path to a node.
         *
         * @param node the node
         * @return the path from a starting node to {@code node}, or an empty optional if it cannot be reached
         */
        public Optional<LongPath<N>> pathTo(N node) {
            requireNonNull(node, "node");
            return nodes.contains(node)
                    ? Optional.of(new LongPath<>(Nodes.path(previous, node), requireNonNull(distances.get(node))))
                    : Optional.empty();
        }
    }

    /**
     * The shortest paths from some starting nodes to every node they lead to, with {@code double} costs.
     *
     * @param <N> the type of the nodes
     * @since 0.3.0
     */
    public static final class DoublePathTree<N> {

        private final Map<N, Double> distances;
        private final Map<N, N> previous;
        private final Set<N> nodes;

        private DoublePathTree(Map<N, Double> distances, Map<N, N> previous, Set<N> nodes) {
            this.distances = distances;
            this.previous = previous;
            this.nodes = Collections.unmodifiableSet(nodes);
        }

        /**
         * Returns the nodes reached, nearest first.
         *
         * @return the nodes that a path leads to, the starting nodes included
         */
        public Set<N> nodes() {
            return nodes;
        }

        /**
         * Returns the cost of the shortest path to a node.
         *
         * @param node the node
         * @return the cost, or an empty optional if {@code node} cannot be reached
         */
        public OptionalDouble distance(N node) {
            requireNonNull(node, "node");
            return nodes.contains(node)
                    ? OptionalDouble.of(requireNonNull(distances.get(node)))
                    : OptionalDouble.empty();
        }

        /**
         * Returns a shortest path to a node.
         *
         * @param node the node
         * @return the path from a starting node to {@code node}, or an empty optional if it cannot be reached
         */
        public Optional<DoublePath<N>> pathTo(N node) {
            requireNonNull(node, "node");
            return nodes.contains(node)
                    ? Optional.of(new DoublePath<>(Nodes.path(previous, node), requireNonNull(distances.get(node))))
                    : Optional.empty();
        }
    }

    /** A node to settle, with the cost of the path that reached it and the order it was queued in, to break ties. */
    private record LongEntry<N>(N node, long distance, long priority, long order) {

        static final Comparator<LongEntry<?>> ORDER =
                Comparator.<LongEntry<?>>comparingLong(LongEntry::priority).thenComparingLong(LongEntry::order);
    }

    /** Dijkstra's or the A* algorithm, with {@code long} costs. */
    private static final class LongSearch<N> {

        private final SuccessorsFunction<N> successors;
        private final ToLongBiFunction<? super N, ? super N> cost;
        private final ToLongFunction<? super N> estimate;
        private final PriorityQueue<LongEntry<N>> queue = new PriorityQueue<>(LongEntry.ORDER);
        private final Map<N, Long> distances = new HashMap<>();
        private final Map<N, N> previous = new HashMap<>();

        /** The nodes whose shortest path is known, in the order they were settled. */
        private final Set<N> settled = new LinkedHashSet<>();

        private long order;
        private @Nullable N target;

        LongSearch(
                Collection<? extends N> starts,
                SuccessorsFunction<N> successors,
                ToLongBiFunction<? super N, ? super N> cost,
                ToLongFunction<? super N> estimate) {
            var nodes = Nodes.<N>copyOf(starts, "starts", "A starting node is null");
            this.successors = requireNonNull(successors, "successors");
            this.cost = requireNonNull(cost, "cost");
            this.estimate = estimate;
            for (N start : nodes) {
                if (!distances.containsKey(start)) {
                    distances.put(start, 0L);
                    queue.add(new LongEntry<>(start, 0, estimate(start), order++));
                }
            }
        }

        /** Settles nodes until it settles a target, or all of them if {@code isTarget} is null. */
        LongSearch<N> run(@Nullable Predicate<? super N> isTarget) {
            while (!queue.isEmpty()) {
                var entry = queue.remove();
                N node = entry.node();
                if (!settled.add(node)) {
                    continue;
                }
                if (isTarget != null && isTarget.test(node)) {
                    target = node;
                    return this;
                }
                for (var next = Nodes.successors(successors, node); next.hasNext(); ) {
                    N successor = next.next();
                    var edge = cost.applyAsLong(node, successor);
                    if (edge < 0) {
                        throw new IllegalArgumentException(
                                "Negative cost from " + node + " to " + successor + ": " + edge);
                    }
                    var distance = Math.addExact(entry.distance(), edge);
                    if (settled.contains(successor)) {
                        continue;
                    }
                    var known = distances.get(successor);
                    if (known == null || distance < known) {
                        distances.put(successor, distance);
                        previous.put(successor, node);
                        queue.add(new LongEntry<>(
                                successor, distance, Math.addExact(distance, estimate(successor)), order++));
                    }
                }
            }
            return this;
        }

        private long estimate(N node) {
            var value = estimate.applyAsLong(node);
            if (value < 0) {
                throw new IllegalArgumentException("Negative estimate for " + node + ": " + value);
            }
            return value;
        }

        @Nullable
        LongPath<N> toTarget() {
            var end = target;
            return end == null ? null : new LongPath<>(Nodes.path(previous, end), requireNonNull(distances.get(end)));
        }
    }

    /** A node to settle, with the cost of the path that reached it and the order it was queued in, to break ties. */
    private record DoubleEntry<N>(N node, double distance, double priority, long order) {

        static final Comparator<DoubleEntry<?>> ORDER = Comparator.<DoubleEntry<?>>comparingDouble(
                        DoubleEntry::priority)
                .thenComparingLong(DoubleEntry::order);
    }

    /** Dijkstra's or the A* algorithm, with {@code double} costs. */
    private static final class DoubleSearch<N> {

        private final SuccessorsFunction<N> successors;
        private final ToDoubleBiFunction<? super N, ? super N> cost;
        private final ToDoubleFunction<? super N> estimate;
        private final PriorityQueue<DoubleEntry<N>> queue = new PriorityQueue<>(DoubleEntry.ORDER);
        private final Map<N, Double> distances = new HashMap<>();
        private final Map<N, N> previous = new HashMap<>();

        /** The nodes whose shortest path is known, in the order they were settled. */
        private final Set<N> settled = new LinkedHashSet<>();

        private long order;
        private @Nullable N target;

        DoubleSearch(
                Collection<? extends N> starts,
                SuccessorsFunction<N> successors,
                ToDoubleBiFunction<? super N, ? super N> cost,
                ToDoubleFunction<? super N> estimate) {
            var nodes = Nodes.<N>copyOf(starts, "starts", "A starting node is null");
            this.successors = requireNonNull(successors, "successors");
            this.cost = requireNonNull(cost, "cost");
            this.estimate = estimate;
            for (N start : nodes) {
                if (!distances.containsKey(start)) {
                    distances.put(start, 0.0);
                    queue.add(new DoubleEntry<>(start, 0, estimate(start), order++));
                }
            }
        }

        /** Settles nodes until it settles a target, or all of them if {@code isTarget} is null. */
        DoubleSearch<N> run(@Nullable Predicate<? super N> isTarget) {
            while (!queue.isEmpty()) {
                var entry = queue.remove();
                N node = entry.node();
                if (!settled.add(node)) {
                    continue;
                }
                if (isTarget != null && isTarget.test(node)) {
                    target = node;
                    return this;
                }
                for (var next = Nodes.successors(successors, node); next.hasNext(); ) {
                    N successor = next.next();
                    var edge = cost.applyAsDouble(node, successor);
                    if (!(edge >= 0)) {
                        throw new IllegalArgumentException(
                                "Negative cost from " + node + " to " + successor + ": " + edge);
                    }
                    var distance = entry.distance() + edge;
                    if (settled.contains(successor)) {
                        continue;
                    }
                    var known = distances.get(successor);
                    if (known == null || distance < known) {
                        distances.put(successor, distance);
                        previous.put(successor, node);
                        queue.add(new DoubleEntry<>(successor, distance, distance + estimate(successor), order++));
                    }
                }
            }
            return this;
        }

        private double estimate(N node) {
            var value = estimate.applyAsDouble(node);
            if (!(value >= 0)) {
                throw new IllegalArgumentException("Negative estimate for " + node + ": " + value);
            }
            return value;
        }

        @Nullable
        DoublePath<N> toTarget() {
            var end = target;
            return end == null ? null : new DoublePath<>(Nodes.path(previous, end), requireNonNull(distances.get(end)));
        }
    }
}
