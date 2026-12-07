package be.imgn.gaia.core.graph;

import java.util.AbstractSet;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/** Live, unmodifiable views shared by the graphs of this package. */
final class Views {

    private Views() {}

    /** Returns the elements of {@code first}, then those of {@code second} that are not in {@code first}. */
    static <E> Set<E> union(Set<E> first, Set<E> second) {
        return new AbstractSet<>() {
            @Override
            public Iterator<E> iterator() {
                return Stream.concat(first.stream(), second.stream().filter(e -> !first.contains(e)))
                        .iterator();
            }

            @Override
            public int size() {
                var size = first.size();
                for (var element : second) {
                    if (!first.contains(element)) {
                        size++;
                    }
                }
                return size;
            }

            @Override
            public boolean contains(@Nullable Object o) {
                return first.contains(o) || second.contains(o);
            }
        };
    }

    /** Returns the elements of {@code set} that {@code filter} accepts. */
    static <E> Set<E> filter(Set<E> set, Predicate<Object> filter) {
        return new AbstractSet<>() {
            @Override
            public Iterator<E> iterator() {
                return set.stream().filter(filter).iterator();
            }

            @Override
            public int size() {
                return (int) set.stream().filter(filter).count();
            }

            @Override
            public boolean contains(@Nullable Object o) {
                return o != null && set.contains(o) && filter.test(o);
            }
        };
    }

    /**
     * Returns the edges of a graph, node by node: as ordered pairs if it is directed, and otherwise as unordered pairs,
     * each edge once.
     *
     * @param graph the graph, whose nodes and successors give the edges
     * @param size the number of edges
     * @param hasEdge tells whether there is an edge from a node to another
     */
    static <N> Set<EndpointPair<N>> edges(Graph<N> graph, IntSupplier size, BiPredicate<Object, Object> hasEdge) {
        return new AbstractSet<>() {
            @Override
            public Iterator<EndpointPair<N>> iterator() {
                return new EdgeIterator<>(graph);
            }

            @Override
            public int size() {
                return size.getAsInt();
            }

            @Override
            public boolean contains(@Nullable Object o) {
                return o instanceof EndpointPair<?> pair
                        && (pair instanceof EndpointPair.Ordered<?>) == graph.isDirected()
                        && hasEdge.test(pair.nodeU(), pair.nodeV());
            }
        };
    }

    private static final class EdgeIterator<N> implements Iterator<EndpointPair<N>> {

        private final Graph<N> graph;
        private final Iterator<N> nodes;

        /** The nodes whose edges have been given, in an undirected graph, where each edge comes once. */
        private final Set<N> done = new HashSet<>();

        private @Nullable N node;
        private Iterator<N> successors = Collections.emptyIterator();
        private @Nullable EndpointPair<N> next;

        EdgeIterator(Graph<N> graph) {
            this.graph = graph;
            this.nodes = graph.nodes().iterator();
        }

        @Override
        public boolean hasNext() {
            if (next == null) {
                next = advance();
            }
            return next != null;
        }

        @Override
        public EndpointPair<N> next() {
            var result = next != null ? next : advance();
            if (result == null) {
                throw new NoSuchElementException();
            }
            next = null;
            return result;
        }

        private @Nullable EndpointPair<N> advance() {
            while (true) {
                var from = node;
                if (from != null) {
                    while (successors.hasNext()) {
                        var to = successors.next();
                        if (graph.isDirected()) {
                            return new EndpointPair.Ordered<>(from, to);
                        }
                        if (to.equals(from) || !done.contains(to)) {
                            return new EndpointPair.Unordered<>(from, to);
                        }
                    }
                    if (!graph.isDirected()) {
                        done.add(from);
                    }
                }
                if (!nodes.hasNext()) {
                    return null;
                }
                var nextNode = nodes.next();
                node = nextNode;
                successors = graph.successors(nextNode).iterator();
            }
        }
    }
}
