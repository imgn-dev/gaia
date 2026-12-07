package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectStreamException;
import java.io.Serial;
import java.io.Serializable;

/** An unmodifiable value graph, made by {@link Graphs#valueGraphCopy(ValueGraph)}. */
final class ImmutableValueGraph<N, V> extends AbstractValueGraph<N, V> implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private ImmutableValueGraph(Adjacency<N, V> adjacency) {
        super(adjacency);
    }

    static <N, V> ValueGraph<N, V> copyOf(ValueGraph<? extends N, ? extends V> graph) {
        requireNonNull(graph, "graph");
        var adjacency = new Adjacency<N, V>(graph.isDirected());
        HashValueGraph.copyInto(graph, adjacency);
        return new ImmutableValueGraph<>(adjacency);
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

        SerializedForm(ValueGraph<?, ?> graph) {
            super(graph);
        }

        @Serial
        private Object readResolve() throws ObjectStreamException {
            return copyOf(toValueGraph());
        }
    }
}
