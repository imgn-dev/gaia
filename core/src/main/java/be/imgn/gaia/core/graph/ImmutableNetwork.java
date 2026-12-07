package be.imgn.gaia.core.graph;

import static java.util.Objects.requireNonNull;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectStreamException;
import java.io.Serial;
import java.io.Serializable;

/** An unmodifiable network, made by {@link Graphs#networkCopy(Network)}. */
final class ImmutableNetwork<N, E> extends AbstractNetwork<N, E> implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private ImmutableNetwork(NetworkAdjacency<N, E> adjacency) {
        super(adjacency);
    }

    static <N, E> Network<N, E> copyOf(Network<? extends N, ? extends E> network) {
        requireNonNull(network, "network");
        var adjacency = new NetworkAdjacency<N, E>(network.isDirected());
        HashNetwork.copyInto(network, adjacency);
        return new ImmutableNetwork<>(adjacency);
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

        SerializedForm(Network<?, ?> network) {
            super(network);
        }

        @Serial
        private Object readResolve() throws ObjectStreamException {
            return copyOf(toNetwork());
        }
    }
}
