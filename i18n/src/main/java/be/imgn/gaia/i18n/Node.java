package be.imgn.gaia.i18n;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** A part of a parsed message pattern. */
sealed interface Node {

    /** Text written as it is. */
    record Text(String text) implements Node {}

    /** The {@code #} of a plural branch: the number the branch was chosen for. */
    record Pound() implements Node {}

    /**
     * An argument formatted by the JDK, such as {@code {price, number, currency}}.
     *
     * @param type the format type of {@link java.text.MessageFormat}, or null for {@code {name}}
     * @param style the format style, as written after the type and its comma, or null without one
     */
    record Argument(
            String name, @Nullable String type, @Nullable String style) implements Node {}

    /**
     * A choice of a message by the plural form of a number.
     *
     * @param ordinal whether the form is the ordinal one, as in 1st, and not the cardinal one, as in 1 book
     * @param index where the argument starts in the pattern
     * @param exact the messages of exact numbers, such as {@code =0}, which are tried first
     * @param categories the messages of plural forms, of which {@code other} is always there
     */
    record Plural(
            String name,
            boolean ordinal,
            int index,
            Map<BigDecimal, List<Node>> exact,
            Map<PluralCategory, List<Node>> categories)
            implements Node {}

    /**
     * A choice of a message by a keyword.
     *
     * @param branches the message of each keyword, of which {@code other} is always there
     */
    record Select(String name, Map<String, List<Node>> branches) implements Node {}
}
