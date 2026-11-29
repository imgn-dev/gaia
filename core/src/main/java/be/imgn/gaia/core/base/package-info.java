/**
 * The foundation the other packages build on: preconditions, exceptions, charsets, versions, text, time measurement,
 * and system properties and environment variables.
 *
 * <p>{@link be.imgn.gaia.core.base.CodePointMatcher} works on the code points of a text,
 * {@link be.imgn.gaia.core.base.Substring} on a substring of it, {@link be.imgn.gaia.core.base.Splitter} on the
 * parts between its separators, {@link be.imgn.gaia.core.base.Scanner} on the values of a text that follows a
 * template, and {@link be.imgn.gaia.core.base.CharGrid} on a text as rows and columns of characters.
 *
 * <p>{@link be.imgn.gaia.core.base.SystemProperties} and {@link be.imgn.gaia.core.base.Environment} read from the
 * running JVM, or from fixed values in tests. Code that is given one, instead of calling
 * {@link System#getProperty(String)} or {@link System#getenv(String)}, can be tested on any platform.
 */
@NullMarked
package be.imgn.gaia.core.base;

import org.jspecify.annotations.NullMarked;
