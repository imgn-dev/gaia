package be.imgn.gaia.i18n;

import static java.util.Objects.requireNonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * The text of a message, with named arguments in braces: {@code Hello {name}, you have {count, number, integer} new
 * messages.} The messages of an {@link I18n} are written this way.
 *
 * <h2>Arguments</h2>
 *
 * <ul>
 *   <li>{@code {name}} is the argument as {@link java.text.MessageFormat} writes one without a format: a number or a
 *       date in the default format of the locale, anything else with {@code toString()}.
 *   <li>{@code {name, type}} and {@code {name, type, style}} format the argument as {@link java.text.MessageFormat}
 *       does for that type and style: every type and style of the JDK that runs works, among them {@code {price,
 *       number, currency}}, {@code {size, number, #,##0.0}}, {@code {day, dtf_date, long}} for the types of
 *       {@code java.time}, and {@code {names, list, or}}. The {@code choice} type alone is refused: plural and select
 *       arguments replace it.
 *   <li>{@code {count, plural, one {# book} other {# books}}} chooses a message by the plural form of a number, with
 *       the {@linkplain PluralRules#cardinal(Locale) rules} of the language. Each message is in braces after the form
 *       it is for: {@code zero}, {@code one}, {@code two}, {@code few}, {@code many} or {@code other}, of which a
 *       language uses some, and {@code other} is required. An exact number, such as {@code =0 {no book}}, wins over the
 *       forms. In the messages, {@code #} is the number, formatted for the locale.
 *   <li>{@code {rank, selectordinal, one {#st} two {#nd} few {#rd} other {#th}}} does the same with the
 *       {@linkplain PluralRules#ordinal(Locale) ordinal rules}.
 *   <li>{@code {gender, select, female {her book} male {his book} other {their book}}} chooses a message by a keyword:
 *       the name of an enum constant, or the {@code toString()} of any other value. {@code other} is required, and is
 *       the message of every keyword that has none.
 * </ul>
 *
 * <p>The messages of plural and select arguments are patterns themselves, with arguments of their own. Spaces around
 * names, types, styles and keywords do not matter.
 *
 * <h2>Apostrophes</h2>
 *
 * <p>An apostrophe is an apostrophe: {@code l'heure} needs nothing. Before a brace, or before the {@code #} of a plural
 * message, it starts quoted text, which the next apostrophe ends: {@code '{name}'} is the text {@code {name}}. Two
 * apostrophes are always one. A format style is read as {@link java.text.MessageFormat} reads it.
 *
 * <p>Instances are immutable.
 *
 * @since 0.3.0
 */
public final class MessagePattern {

    private final String pattern;
    private final List<Node> nodes;
    private final Set<String> argumentNames;
    private final Set<String> pluralArgumentNames;

    private MessagePattern(String pattern, List<Node> nodes) {
        this.pattern = pattern;
        this.nodes = nodes;
        var names = new TreeSet<String>();
        var pluralNames = new TreeSet<String>();
        collect(nodes, names, pluralNames, new ArrayList<>());
        this.argumentNames = Collections.unmodifiableSet(names);
        this.pluralArgumentNames = Collections.unmodifiableSet(pluralNames);
    }

    /**
     * Parses a pattern.
     *
     * @param pattern the text of the message
     * @return the pattern
     * @throws MessagePatternException if the text is not a pattern
     */
    public static MessagePattern parse(String pattern) {
        requireNonNull(pattern, "pattern");
        return new MessagePattern(pattern, PatternParser.parse(pattern));
    }

    /**
     * Returns the names of the arguments of the pattern.
     *
     * @return the names, sorted and not modifiable
     */
    public Set<String> argumentNames() {
        return argumentNames;
    }

    /**
     * Returns the names of the arguments that choose a message by a plural form, which must be numbers.
     *
     * @return the names, sorted and not modifiable
     */
    public Set<String> pluralArgumentNames() {
        return pluralArgumentNames;
    }

    /**
     * Checks that the pattern names only plural forms that a language has: {@code few} has no use in English.
     *
     * @param language the locale the text of the pattern is written in
     * @throws MessagePatternException if a plural or selectordinal argument has a message for a form that the language
     *     does not have
     */
    public void checkPluralForms(Locale language) {
        requireNonNull(language, "language");
        var plurals = new ArrayList<Node.Plural>();
        collect(nodes, new TreeSet<>(), new TreeSet<>(), plurals);
        for (var plural : plurals) {
            var rules = plural.ordinal() ? PluralRules.ordinal(language) : PluralRules.cardinal(language);
            for (var category : plural.categories().keySet()) {
                if (!rules.categories().contains(category)) {
                    throw new MessagePatternException(
                            "The argument " + plural.name() + " has a message for the plural form "
                                    + category.keyword() + ", which " + language.getDisplayLanguage(Locale.ENGLISH)
                                    + " does not have: its " + (plural.ordinal() ? "ordinal " : "") + "forms are "
                                    + rules.categories().stream()
                                            .map(PluralCategory::keyword)
                                            .collect(Collectors.joining(", ")),
                            plural.index());
                }
            }
        }
    }

    /**
     * Formats the message.
     *
     * <p>Each call prepares the formats of the locale again: the messages of an {@link I18n} keep them.
     *
     * @param locale the locale that formats the arguments, and whose language the text is written in
     * @param arguments the value of each argument, by its name; values may be null
     * @return the message
     * @throws IllegalArgumentException if an argument has no value, if a plural argument is not a number, or if the JDK
     *     cannot format an argument as its type
     */
    public String format(Locale locale, Map<String, ?> arguments) {
        requireNonNull(locale, "locale");
        requireNonNull(arguments, "arguments");
        var names = List.copyOf(argumentNames);
        var values = new Object[names.size()];
        for (var index = 0; index < values.length; index++) {
            var name = names.get(index);
            if (!arguments.containsKey(name)) {
                throw new IllegalArgumentException("The argument " + name + " has no value");
            }
            values[index] = arguments.get(name);
        }
        return compile(names, locale, locale).format(values);
    }

    /** Makes the pattern ready to format arguments given in the order of their names. */
    CompiledMessage compile(List<String> names, Locale language, Locale locale) {
        return CompiledMessage.compile(nodes, names, language, locale);
    }

    private static void collect(
            List<Node> nodes, Set<String> names, Set<String> pluralNames, List<Node.Plural> plurals) {
        for (var node : nodes) {
            switch (node) {
                case Node.Argument argument -> names.add(argument.name());
                case Node.Plural plural -> {
                    names.add(plural.name());
                    pluralNames.add(plural.name());
                    plurals.add(plural);
                    plural.exact().values().forEach(branch -> collect(branch, names, pluralNames, plurals));
                    plural.categories().values().forEach(branch -> collect(branch, names, pluralNames, plurals));
                }
                case Node.Select select -> {
                    names.add(select.name());
                    select.branches().values().forEach(branch -> collect(branch, names, pluralNames, plurals));
                }
                case Node.Text _, Node.Pound _ -> {
                    // Neither has an argument.
                }
            }
        }
    }

    /**
     * Returns the text the pattern was parsed from.
     *
     * @return the text
     */
    @Override
    public String toString() {
        return pattern;
    }
}
