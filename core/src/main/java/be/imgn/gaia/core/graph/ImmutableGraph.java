package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectStreamException;
import java.io.Serial;
import java.io.Serializable;
import java.util.Set;

/** An unmodifiable graph, made by {@link Graphs#graphCopy(Graph)}. */
final class ImmutableGraph<N> extends AbstractGraph<N> implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private final transient Adjacency<N, Boolean> adjacency;

    private ImmutableGraph(Adjacency<N, Boolean> adjacency) {
        this.adjacency = adjacency;
    }

    static <N> Graph<N> copyOf(Graph<? extends N> graph) {
        requireNonNull(graph, "graph");
        var adjacency = new Adjacency<N, Boolean>(graph.isDirected());
        for (N node : graph.nodes()) {
            adjacency.addNode(node);
        }
        for (var edge : graph.edges()) {
            adjacency.putEdge(edge.nodeU(), edge.nodeV(), Boolean.TRUE);
        }
        return new ImmutableGraph<>(adjacency);
    }

    @Override
    public boolean isDirected() {
        return adjacency.isDirected();
    }

    @Override
    public Set<N> nodes() {
        return adjacency.nodes();
    }

    @Override
    public Set<N> successors(N node) {
        return adjacency.successors(node);
    }

    @Override
    public Set<N> predecessors(N node) {
        return adjacency.predecessors(node);
    }

    @Override
    int edgeCount() {
        return adjacency.edgeCount();
    }

    @Override
    boolean containsEdge(Object nodeU, Object nodeV) {
        return adjacency.edgeValue(nodeU, nodeV) != null;
    }

    @Serial
    private Object writeReplace() {
        return new SerializedForm(this);
    }

    @Serial
    private void readObject(ObjectInputStream in) throws InvalidObjectException {
        throw new InvalidObjectException("SerializedForm required");
    }

    private static final class SerializedForm extends SerializedGraph {

        @Serial
        private static final long serialVersionUID = 1L;

        SerializedForm(Graph<?> graph) {
            super(graph);
        }

        @Serial
        private Object readResolve() throws ObjectStreamException {
            return copyOf(toGraph());
        }
    }
}
