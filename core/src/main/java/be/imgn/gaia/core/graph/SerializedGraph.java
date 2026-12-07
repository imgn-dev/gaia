package be.imgn.gaia.core.graph;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import org.jspecify.annotations.Nullable;

/**
 * The serialized form of the graphs, value graphs and networks of this package: whether the graph is directed, its
 * nodes, in order, then its edges, each as its two nodes and, for a value graph or a network, its value or the edge
 * itself. Deserializing adds them to a new graph through its public methods, so that a tampered stream cannot produce
 * an inconsistent graph or one with {@code null} in it.
 */
abstract class SerializedGraph implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** The parts of an edge of a graph: its two nodes. */
    private static final int NODES = 2;

    /** The parts of an edge of a value graph or a network: its two nodes, then its value or the edge itself. */
    private static final int NODES_AND_MORE = 3;

    private boolean directed;

    /** The number of parts of each edge. */
    private int arity;

    private transient Object[] nodes;

    /** Each edge as its two nodes, then its value or the edge itself, if any. */
    private transient Object[][] edges;

    SerializedGraph(Graph<?> graph) {
        directed = graph.isDirected();
        arity = NODES;
        nodes = graph.nodes().toArray();
        edges = graph.edges().stream()
                .map(edge -> new Object[] {edge.nodeU(), edge.nodeV()})
                .toArray(Object[][]::new);
    }

    SerializedGraph(ValueGraph<?, ?> graph) {
        directed = graph.isDirected();
        arity = NODES_AND_MORE;
        nodes = graph.nodes().toArray();
        edges = valueEdges(graph);
    }

    SerializedGraph(Network<?, ?> network) {
        directed = network.isDirected();
        arity = NODES_AND_MORE;
        nodes = network.nodes().toArray();
        edges = networkEdges(network);
    }

    private static <E> Object[][] networkEdges(Network<?, E> network) {
        return network.edges().stream()
                .map(edge -> {
                    var endpoints = network.incidentNodes(edge);
                    return new Object[] {endpoints.nodeU(), endpoints.nodeV(), edge};
                })
                .toArray(Object[][]::new);
    }

    private static <N> Object[][] valueEdges(ValueGraph<N, ?> graph) {
        return graph.edges().stream()
                .map(edge -> new Object[] {
                    edge.nodeU(),
                    edge.nodeV(),
                    graph.edgeValue(edge.nodeU(), edge.nodeV()).orElseThrow()
                })
                .toArray(Object[][]::new);
    }

    /** Returns a new graph with the nodes and edges read. */
    final HashGraph<Object> toGraph() throws InvalidObjectException {
        checkArity(NODES);
        HashGraph<Object> graph = directed ? HashGraph.directed() : HashGraph.undirected();
        try {
            for (var node : nodes) {
                graph.addNode(node);
            }
            for (var edge : edges) {
                graph.putEdge(edge[0], edge[1]);
            }
        } catch (IllegalArgumentException e) {
            throw invalid(e);
        }
        return graph;
    }

    /** Returns a new value graph with the nodes and edges read. */
    final HashValueGraph<Object, Object> toValueGraph() throws InvalidObjectException {
        checkArity(NODES_AND_MORE);
        HashValueGraph<Object, Object> graph = directed ? HashValueGraph.directed() : HashValueGraph.undirected();
        try {
            for (var node : nodes) {
                graph.addNode(node);
            }
            for (var edge : edges) {
                graph.putEdgeValue(edge[0], edge[1], edge[2]);
            }
        } catch (IllegalArgumentException e) {
            throw invalid(e);
        }
        return graph;
    }

    /** Returns a new network with the nodes and edges read. */
    final HashNetwork<Object, Object> toNetwork() throws InvalidObjectException {
        checkArity(NODES_AND_MORE);
        HashNetwork<Object, Object> network = directed ? HashNetwork.directed() : HashNetwork.undirected();
        try {
            for (var node : nodes) {
                network.addNode(node);
            }
            for (var edge : edges) {
                network.addEdge(edge[0], edge[1], edge[2]);
            }
        } catch (IllegalArgumentException e) {
            throw invalid(e);
        }
        return network;
    }

    private void checkArity(int expected) throws InvalidObjectException {
        if (arity != expected) {
            throw new InvalidObjectException("an edge has " + arity + " parts instead of " + expected);
        }
    }

    private static InvalidObjectException invalid(IllegalArgumentException cause) {
        var exception = new InvalidObjectException(cause.getMessage());
        exception.initCause(cause);
        return exception;
    }

    @Serial
    private void writeObject(ObjectOutputStream out) throws IOException {
        out.defaultWriteObject();
        out.writeInt(nodes.length);
        for (var node : nodes) {
            out.writeObject(node);
        }
        out.writeInt(edges.length);
        for (var edge : edges) {
            for (var part : edge) {
                out.writeObject(part);
            }
        }
    }

    @Serial
    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        if (arity != NODES && arity != NODES_AND_MORE) {
            throw new InvalidObjectException("an edge has " + arity + " parts");
        }
        // Growing with what the stream actually holds, rather than allocating the lengths it claims, keeps a tampered
        // length from exhausting the heap: the stream runs out of nodes or edges first.
        var readNodes = new ArrayList<Object>();
        var nodeCount = count(in, "nodes");
        for (var i = 0; i < nodeCount; i++) {
            readNodes.add(nonNull(in.readObject(), "node"));
        }
        var edgeCount = count(in, "edges");
        var readEdges = new ArrayList<Object[]>();
        for (var i = 0; i < edgeCount; i++) {
            var edge = new Object[arity];
            for (var j = 0; j < arity; j++) {
                edge[j] = nonNull(in.readObject(), "part of an edge");
            }
            readEdges.add(edge);
        }
        nodes = readNodes.toArray();
        edges = readEdges.toArray(Object[][]::new);
    }

    private static int count(ObjectInputStream in, String what) throws IOException {
        var count = in.readInt();
        if (count < 0) {
            throw new InvalidObjectException("negative number of " + what + ": " + count);
        }
        return count;
    }

    private static Object nonNull(@Nullable Object object, String what) throws InvalidObjectException {
        if (object == null) {
            throw new InvalidObjectException("null " + what);
        }
        return object;
    }
}
