package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Checks of the nodes that the algorithms of this package are given, and that successor functions return. */
final class Nodes {

    private Nodes() {}

    /** Returns a copy of some nodes, which must not be null: {@code nullNode} tells when one is. */
    static <N> List<N> copyOf(Collection<? extends N> nodes, String name, String nullNode) {
        requireNonNull(nodes, name);
        var copy = new ArrayList<N>(nodes.size());
        for (N node : nodes) {
            copy.add(requireNonNull(node, nullNode));
        }
        return copy;
    }

    /** Returns the successors of a node, failing on null where the successor function returns it. */
    static <N> Iterator<N> successors(SuccessorsFunction<N> successors, N node) {
        Iterable<? extends N> next = successors.successors(node);
        requireNonNull(next, () -> "The successors of " + node + " are null");
        var iterator = next.iterator();
        return new Iterator<>() {
            @Override
            public boolean hasNext() {
                return iterator.hasNext();
            }

            @Override
            public N next() {
                return requireNonNull(iterator.next(), () -> "A successor of " + node + " is null");
            }
        };
    }

    /** Returns the path that leads to a node, from the node that has no previous one. */
    static <N> List<N> path(Map<N, N> previous, N end) {
        var path = new ArrayList<N>();
        for (N node = end; node != null; node = previous.get(node)) {
            path.add(node);
        }
        Collections.reverse(path);
        return Collections.unmodifiableList(path);
    }
}
