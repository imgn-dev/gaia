package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Splits a graph into the groups of nodes that are connected to each other.
 *
 * <pre>{@code
 * Graph<String> roads = HashGraph.undirected();
 * ...
 * List<Set<String>> islands = Components.connected(roads.nodes(), roads);
 *
 * Graph<String> calls = HashGraph.directed();
 * ...
 * List<Set<String>> recursive = Components.stronglyConnected(calls.nodes(), calls);
 * }</pre>
 *
 * <p>Each method takes a {@link SuccessorsFunction}: a graph of this package, or a function that computes the
 * successors of a node. They go through all the nodes that can be reached from the nodes they are given, which must be
 * finite.
 *
 * @since 0.3.0
 */
public final class Components {

    private Components() {}

    /**
     * Returns the connected components of an undirected graph: the groups of nodes that edges connect, directly or
     * through other nodes. Each node is in one component, and a node without edges is a component of its own.
     *
     * <p>The successors must go both ways, as in an undirected graph: if a node is a successor of another, the other is
     * a successor of it. To find the components of a directed graph, regardless of the direction of its edges, pass its
     * adjacent nodes, as in {@code Components.connected(graph.nodes(), graph::adjacentNodes)}.
     *
     * @param nodes the nodes to group, with all the nodes they lead to
     * @param successors the function that gives the nodes connected to a node by an edge
     * @param <N> the type of the nodes
     * @return the components, each an unmodifiable set, in the order of their first node; the nodes of a component in
     *     breadth-first order from that node
     * @throws NullPointerException if {@code nodes}, {@code successors} or a node is {@code null}, or if
     *     {@code successors} returns {@code null} or a {@code null} node
     */
    public static <N> List<Set<N>> connected(Collection<? extends N> nodes, SuccessorsFunction<N> successors) {
        var given = Nodes.<N>copyOf(nodes, "nodes", "A node is null");
        requireNonNull(successors, "successors");
        var grouped = new HashSet<N>();
        var components = new ArrayList<Set<N>>();
        for (N start : given) {
            if (!grouped.add(start)) {
                continue;
            }
            var component = new LinkedHashSet<N>();
            component.add(start);
            var pending = new ArrayDeque<N>();
            pending.add(start);
            while (!pending.isEmpty()) {
                for (var next = Nodes.successors(successors, pending.remove()); next.hasNext(); ) {
                    N node = next.next();
                    if (grouped.add(node)) {
                        component.add(node);
                        pending.add(node);
                    }
                }
            }
            components.add(Collections.unmodifiableSet(component));
        }
        return List.copyOf(components);
    }

    /**
     * Returns the strongly connected components of a directed graph: the largest groups of nodes in which each node
     * leads to each other one. Each node is in one component; a node on no cycle is a component of its own.
     *
     * <p>A component comes after the components that it leads to, so that the list is in reverse topological order of
     * the graph of the components: its first component leads to no other.
     *
     * @param nodes the nodes to group, with all the nodes they lead to
     * @param successors the function that gives the nodes reached in one step from a node
     * @param <N> the type of the nodes
     * @return the components, each an unmodifiable set whose nodes are in the order they were reached
     * @throws NullPointerException if {@code nodes}, {@code successors} or a node is {@code null}, or if
     *     {@code successors} returns {@code null} or a {@code null} node
     */
    public static <N> List<Set<N>> stronglyConnected(Collection<? extends N> nodes, SuccessorsFunction<N> successors) {
        var given = Nodes.<N>copyOf(nodes, "nodes", "A node is null");
        requireNonNull(successors, "successors");
        return new Tarjan<>(successors).components(given);
    }

    /** Tarjan's algorithm, with an explicit stack of the nodes being walked through instead of recursion. */
    private static final class Tarjan<N> {

        private final SuccessorsFunction<N> successors;

        /** The order in which each node was reached. */
        private final HashMap<N, Integer> index = new HashMap<>();

        /** The smallest index of a node on the stack that each node leads to. */
        private final HashMap<N, Integer> lowLink = new HashMap<>();

        /** The nodes reached whose component is not known yet, last reached on top. */
        private final ArrayDeque<N> stack = new ArrayDeque<>();

        private final Set<N> onStack = new HashSet<>();
        private final ArrayDeque<Frame<N>> path = new ArrayDeque<>();
        private final List<Set<N>> components = new ArrayList<>();

        Tarjan(SuccessorsFunction<N> successors) {
            this.successors = successors;
        }

        List<Set<N>> components(List<N> nodes) {
            for (N start : nodes) {
                if (index.containsKey(start)) {
                    continue;
                }
                enter(start);
                while (!path.isEmpty()) {
                    var frame = path.element();
                    if (frame.successors().hasNext()) {
                        N next = frame.successors().next();
                        if (!index.containsKey(next)) {
                            enter(next);
                        } else if (onStack.contains(next)) {
                            lower(frame.node(), requireNonNull(index.get(next)));
                        }
                    } else {
                        path.pop();
                        leave(frame.node());
                    }
                }
            }
            return List.copyOf(components);
        }

        private void enter(N node) {
            var order = index.size();
            index.put(node, order);
            lowLink.put(node, order);
            stack.push(node);
            onStack.add(node);
            path.push(new Frame<>(node, Nodes.successors(successors, node)));
        }

        private void leave(N node) {
            int low = requireNonNull(lowLink.get(node));
            if (low == requireNonNull(index.get(node))) {
                var component = new ArrayList<N>();
                N member;
                do {
                    member = stack.pop();
                    onStack.remove(member);
                    component.add(member);
                } while (!member.equals(node));
                Collections.reverse(component);
                components.add(Collections.unmodifiableSet(new LinkedHashSet<>(component)));
            }
            var parent = path.peek();
            if (parent != null) {
                lower(parent.node(), low);
            }
        }

        private void lower(N node, int value) {
            lowLink.merge(node, value, Math::min);
        }
    }

    /** A node whose successors are being walked through. */
    private record Frame<N>(N node, Iterator<N> successors) {}
}
