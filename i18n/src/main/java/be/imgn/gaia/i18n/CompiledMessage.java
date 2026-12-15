package be.imgn.gaia.i18n;

import static java.util.Objects.requireNonNull;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.Format;
import java.text.MessageFormat;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.jspecify.annotations.Nullable;

/**
 * A message pattern made ready to format the arguments of a method in a locale: each argument is found by its position,
 * and has the format the JDK gives it in that locale. Safe for use by several threads.
 */
final class CompiledMessage {

    private static final Set<String> JAVA_TIME_TYPES = Set.of("dtf_date", "dtf_time", "dtf_datetime");
    private static final Set<String> JAVA_TIME_STYLES = Set.of("", "short", "medium", "long", "full");

    private final Part[] parts;

    private CompiledMessage(Part[] parts) {
        this.parts = parts;
    }

    /**
     * Compiles a pattern.
     *
     * @param names the names of the arguments, in the order {@link #format} takes them
     * @param language the locale the text of the pattern is written in, whose plural rules choose the branches
     * @param locale the locale that formats the arguments
     * @throws MessagePatternException if the pattern has an argument that is not in {@code names}
     */
    static CompiledMessage compile(List<Node> nodes, List<String> names, Locale language, Locale locale) {
        return new CompiledMessage(new Compiler(names, language, locale).compile(nodes));
    }

    /** Returns the pattern that makes {@link MessageFormat} format its first argument with a type and a style. */
    static String jdkPattern(String type, @Nullable String style) {
        return "{0," + type + (style == null ? "" : "," + style) + "}";
    }

    String format(@Nullable Object[] arguments) {
        var out = new StringBuilder();
        append(parts, out, arguments, null);
        return out.toString();
    }

    private static void append(Part[] parts, StringBuilder out, @Nullable Object[] arguments, @Nullable String number) {
        for (var part : parts) {
            part.append(out, arguments, number);
        }
    }

    /** A part of a message that writes itself. */
    private interface Part {

        /**
         * Appends the part.
         *
         * @param number the formatted number of the plural argument around the part, or null outside one
         */
        void append(StringBuilder out, @Nullable Object[] arguments, @Nullable String number);
    }

    private static final class Compiler {

        private final List<String> names;
        private final Locale language;
        private final Locale locale;
        // The formats of the JDK are not safe for use by several threads: each is used under its own lock.
        private final MessageFormat plain;
        private final NumberFormat numberFormat;

        Compiler(List<String> names, Locale language, Locale locale) {
            this.names = names;
            this.language = language;
            this.locale = locale;
            this.plain = new MessageFormat("{0}", locale);
            this.numberFormat = NumberFormat.getInstance(locale);
        }

        Part[] compile(List<Node> nodes) {
            return nodes.stream().map(this::compile).toArray(Part[]::new);
        }

        private Part compile(Node node) {
            return switch (node) {
                case Node.Text text -> (out, arguments, number) -> out.append(text.text());
                case Node.Pound pound -> (out, arguments, number) -> out.append(number);
                case Node.Argument argument -> argument(argument);
                case Node.Plural plural -> plural(plural);
                case Node.Select select -> select(select);
            };
        }

        private int indexOf(String name) {
            var index = names.indexOf(name);
            if (index < 0) {
                throw new MessagePatternException(
                        "The message has no argument named " + name + ": its arguments are " + names, -1);
            }
            return index;
        }

        private Part argument(Node.Argument argument) {
            var index = indexOf(argument.name());
            var type = argument.type();
            if (type == null) {
                return (out, arguments, number) -> {
                    var value = arguments[index];
                    if (value == null || value instanceof CharSequence) {
                        out.append(value);
                    } else {
                        synchronized (plain) {
                            out.append(plain.format(new Object[] {value}));
                        }
                    }
                };
            }
            var format = jdkFormat(type, argument.style());
            return (out, arguments, number) -> {
                var value = arguments[index];
                if (value == null) {
                    out.append(value);
                    return;
                }
                try {
                    synchronized (format) {
                        out.append(format.format(value));
                    }
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException(
                            "Cannot format the argument " + argument.name() + " as " + type + ": it is a "
                                    + value.getClass().getName(),
                            e);
                }
            };
        }

        private Format jdkFormat(String type, @Nullable String style) {
            // MessageFormat documents that a pattern of java.time is for its locale, but creates the formatter for
            // the default locale of the JVM, which writes the names of months and days in the wrong language.
            if (style != null
                    && JAVA_TIME_TYPES.contains(type.toLowerCase(Locale.ROOT))
                    && !JAVA_TIME_STYLES.contains(style.toLowerCase(Locale.ROOT))) {
                return DateTimeFormatter.ofPattern(style, locale).toFormat();
            }
            return new MessageFormat(jdkPattern(type, style), locale).getFormats()[0];
        }

        private Part plural(Node.Plural plural) {
            var index = indexOf(plural.name());
            var rules = plural.ordinal() ? PluralRules.ordinal(language) : PluralRules.cardinal(language);
            var exact = new HashMap<BigDecimal, Part[]>();
            plural.exact().forEach((value, nodes) -> exact.put(value, compile(nodes)));
            var categories = new EnumMap<PluralCategory, Part[]>(PluralCategory.class);
            plural.categories().forEach((category, nodes) -> categories.put(category, compile(nodes)));
            var other = requireNonNull(categories.get(PluralCategory.OTHER));
            return (out, arguments, outer) -> {
                if (!(arguments[index] instanceof Number number)) {
                    throw new IllegalArgumentException("The argument " + plural.name()
                            + " must be a number to choose a plural form, but is " + describe(arguments[index]));
                }
                String text;
                Part[] branch = null;
                synchronized (numberFormat) {
                    text = numberFormat.format(number);
                    var value = toBigDecimal(number);
                    if (value != null) {
                        branch = exact.get(value.stripTrailingZeros());
                        if (branch == null) {
                            branch = categories.get(rules.select(displayed(value, numberFormat)));
                        }
                    }
                }
                append(branch == null ? other : branch, out, arguments, text);
            };
        }

        private Part select(Node.Select select) {
            var index = indexOf(select.name());
            var branches = new HashMap<String, Part[]>();
            select.branches().forEach((keyword, nodes) -> branches.put(keyword, compile(nodes)));
            var other = requireNonNull(branches.get("other"));
            return (out, arguments, number) -> {
                var value = arguments[index];
                var keyword = value instanceof Enum<?> constant ? constant.name() : String.valueOf(value);
                append(branches.getOrDefault(keyword, other), out, arguments, number);
            };
        }

        private static String describe(@Nullable Object value) {
            return value == null ? "null" : "a " + value.getClass().getName();
        }

        /** Returns a number as a decimal one, or null if it is not finite. */
        private static @Nullable BigDecimal toBigDecimal(Number number) {
            return switch (number) {
                case BigDecimal decimal -> decimal;
                case BigInteger integer -> new BigDecimal(integer);
                case Byte _, Short _, Integer _, Long _, AtomicInteger _, AtomicLong _ ->
                    BigDecimal.valueOf(number.longValue());
                default -> {
                    var value = number.doubleValue();
                    yield Double.isFinite(value) ? BigDecimal.valueOf(value) : null;
                }
            };
        }

        /** Returns a number with the fraction digits a format displays it with, which its plural form depends on. */
        private static BigDecimal displayed(BigDecimal value, NumberFormat format) {
            var rounded = value.scale() > format.getMaximumFractionDigits()
                    ? value.setScale(format.getMaximumFractionDigits(), format.getRoundingMode())
                    : value;
            var digits = Math.max(rounded.stripTrailingZeros().scale(), format.getMinimumFractionDigits());
            return rounded.setScale(digits, RoundingMode.UNNECESSARY);
        }
    }
}
