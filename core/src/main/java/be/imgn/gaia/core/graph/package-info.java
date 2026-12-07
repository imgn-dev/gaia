/**
 * Graphs, and algorithms on them: traversals, topological order and cycles, components, and shortest paths.
 *
 * <p>A {@link be.imgn.gaia.core.graph.Graph} connects nodes with edges, a {@link be.imgn.gaia.core.graph.ValueGraph}
 * gives each edge a value, such as a weight or a label, and a {@link be.imgn.gaia.core.graph.Network} makes each edge
 * an object of its own, so that two nodes may be connected by several edges. Each is directed or undirected, and allows
 * an edge from a node to itself. Their nodes, values and edges are never {@code null}, and they iterate over their
 * nodes in the order they were added.
 * {@link be.imgn.gaia.core.graph.HashGraph}, {@link be.imgn.gaia.core.graph.HashValueGraph} and
 * {@link be.imgn.gaia.core.graph.HashNetwork} are modifiable, and {@link be.imgn.gaia.core.graph.Graphs} makes
 * unmodifiable copies.
 *
 * <p>The algorithms of {@link be.imgn.gaia.core.graph.Traversals}, {@link be.imgn.gaia.core.graph.Components} and
 * {@link be.imgn.gaia.core.graph.ShortestPaths} take a {@link be.imgn.gaia.core.graph.SuccessorsFunction}: a graph of
 * this package, or a function that computes the successors of a node, such as the states that follow a state of a
 * simulation. They don't recurse, so a deep graph doesn't overflow the stack.
 */
@NullMarked
package be.imgn.gaia.core.graph;

import org.jspecify.annotations.NullMarked;
