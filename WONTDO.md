# Won't do

Features that were considered for gaia and rejected, with the reason and what to use instead.

## Atomic sinks

A `ByteSink` or `CharSink` that writes a file atomically, such as `CharSink.atomic(file, UTF_8)` built on
`AtomicFiles`.

A sink hands out its writer through `openWriter()`, and the caller decides when to close it. Code that writes to
the writer inside a try-with-resources block closes it when it fails too, so a sink that commits the file on
`close()` would publish a partial file. The writer cannot tell a failure apart from the end of the content: the
failure is usually in the caller's code between two writes, such as while formatting what to write.

Instead, use `AtomicFiles.write(file, out -> ...)`, which commits the file only if the callback returns normally.
A library that writes a format fits inside that callback when it can write to an `Appendable` or an
`OutputStream`:

```java
AtomicFiles.write(file, out -> {
    var writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
    Toml.write(table, writer);
    writer.flush();
});
```

## Plugin system

A plugin manager that loads modules from a directory at runtime, each in a `ModuleLayer` of its own, with a
lifecycle, dependencies between plugins, enable/disable state, hot reload and extension points, plus a launcher
that runs the application in a layer of its own so plugins cannot reach it.

That is a framework, not a library: it owns how the application starts, which layers and class loaders its code
runs in, and when plugin code is called. gaia holds libraries that an application calls, so the plugin system
will be a separate project.

## Public segmented buffer

A public buffer type for `ByteReader` and `ByteWriter`, made of segments that move from one buffer to another
without copying, with a pool of segments to reuse.

It would about double the API of the readers and writers, and moving segments pays off mainly in proxies and
pipelines that pass bytes along without looking at them; a pool gains little on current JVMs, which allocate short-lived
arrays cheaply. Each reader and writer has a private buffer instead, which can become segmented later without changing
the API.

## Timeouts and non-blocking streams

Deadlines and timeouts on reads and writes, or readers and writers that don't block.

Socket timeouts (`Socket.setSoTimeout`), `Future.get` with a timeout, and virtual threads, which make blocking cheap,
already cover them.

## Compressing, hashing and encrypting streams

Readers and writers that compress, hash or encrypt what goes through them.

The JDK has them as streams: `GZIPInputStream`, `DeflaterOutputStream`, `DigestInputStream`, `CipherOutputStream`
and others. `ByteReader.asInputStream()` and `ByteWriter.asOutputStream()` plug them in.

## File system abstraction

An interface over files and directories, with an in-memory implementation for tests.

`java.nio.file` is one already, and `gaia-memfs` provides an in-memory `FileSystem` for it.

## Ciphers, signatures and key pairs

Methods such as `Digests` and `Macs` for `Cipher`, `Signature`, `KeyPairGenerator` and the other cryptographic
engines of the JDK.

Their names are not where the danger lies. The transformations every Java runtime must support include AES/ECB,
DESede and RSA with PKCS #1 v1.5 padding, which a method would make as easy to pick as AES/GCM, and using a cipher
safely is about its parameters: nonces that are never reused, the length of the tag, the size of the key. A safe API
for them is a design of its own, such as Google's Tink, not a list of names. It hides the nonce and the algorithm
in what it outputs, so it owns a format for ciphertexts and keys, and gaia doesn't own formats.

Instead, use the JDK directly, or a library built for it, such as Tink.

## Transforming the values of a map

`Maps.transformValues(map, function)`: a map with the same keys, whose values are the results of a function.

A stream does it in one statement with what exists, and keeps the iteration order of the map:

```java
Map<K, W> transformed = map.entrySet().stream()
        .collect(Maps.toMap(Map.Entry::getKey, entry -> function.apply(entry.getValue())));
```

It would have to copy the map, as the statement above does: a live view that calls the function again on every read
is rarely what the caller wants. It was asked for twice, both times for puzzle solutions, where it would have saved a
three-line helper.

To reopen it: a use in a project that isn't a puzzle, where the statement above is not enough.

## 2D positions and directions

A type for a position in a grid, or an enum of the four directions with their steps and opposites, and `CharGrid`
methods that take them, such as `CharGrid.neighbor(row, column, direction)`.

A direction doesn't stay alone: turning left and right, diagonals and moving a position by a direction follow, and
that is a 2D geometry package. It has to choose which way rows grow, what a turn to the left is, and whether
coordinates are `int`, `long` or `double`, and every caller then lives with those choices. The only uses so far are
puzzle solutions, which is not enough to make them. `CharGrid` is text in rows and columns, and takes a row and a
column as two `int`.

Instead, declare the steps where they are needed. The cells that `CharGrid.adjacent` and `surrounding` return carry
their row and column, so the side a cell is on is the difference with the row and column that were asked for.

To reopen it: grid positions needed by a project that isn't a puzzle. The question is then the position type as a
whole, not a direction enum on its own.
