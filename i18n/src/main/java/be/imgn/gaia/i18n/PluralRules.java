package be.imgn.gaia.i18n;

import static java.util.Objects.requireNonNull;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The rules that give the plural form of a number in a language, from Unicode CLDR: 1 book, 2 books in English; 1
 * книга, 2 книги, 5 книг in Ukrainian. Cardinal rules count things, ordinal rules rank them: 1st, 2nd, 3rd, 4th.
 *
 * <pre>{@code
 * PluralRules.cardinal(Locale.ENGLISH).select(21);              // OTHER
 * PluralRules.cardinal(Locale.forLanguageTag("uk")).select(21); // ONE
 * PluralRules.ordinal(Locale.ENGLISH).select(22);               // TWO, as in 22nd
 * }</pre>
 *
 * <p>The form of a decimal number depends on the digits displayed: in English, 1 is {@link PluralCategory#ONE} and 1.0
 * is {@link PluralCategory#OTHER}, as in "1.0 books". {@link #select(BigDecimal)} takes them from the scale of the
 * number.
 *
 * <p>The rules are those of the language of a locale, or of its language and region or script where CLDR has rules for
 * them, as for Portuguese in Portugal. A language CLDR has no rules for has one form, {@link PluralCategory#OTHER}.
 *
 * <p>Instances are immutable.
 *
 * @since 0.3.0
 */
public final class PluralRules {

    private static final Pattern RULES = Pattern.compile("<pluralRules locales=\"([^\"]*)\">");
    private static final Pattern RULE = Pattern.compile("<pluralRule count=\"([a-z]+)\">([^@<]*)");
    private static final PluralRules OTHER_ONLY = new PluralRules(new EnumMap<>(PluralCategory.class));

    private final EnumMap<PluralCategory, PluralCondition> conditions;
    private final Set<PluralCategory> categories;

    private PluralRules(EnumMap<PluralCategory, PluralCondition> conditions) {
        this.conditions = conditions;
        var all = EnumSet.of(PluralCategory.OTHER);
        all.addAll(conditions.keySet());
        this.categories = Collections.unmodifiableSet(all);
    }

    /**
     * Returns the rules that count things in the language of a locale.
     *
     * @param locale the locale
     * @return its cardinal rules
     */
    public static PluralRules cardinal(Locale locale) {
        return find(Holder.CARDINAL, requireNonNull(locale, "locale"));
    }

    /**
     * Returns the rules that rank things in the language of a locale.
     *
     * @param locale the locale
     * @return its ordinal rules
     */
    public static PluralRules ordinal(Locale locale) {
        return find(Holder.ORDINAL, requireNonNull(locale, "locale"));
    }

    /**
     * Returns the plural forms the language has, in the order of {@link PluralCategory}.
     *
     * @return its categories, which are not modifiable and always include {@link PluralCategory#OTHER}
     */
    public Set<PluralCategory> categories() {
        return categories;
    }

    /**
     * Returns the plural form of an integer.
     *
     * @param number the number; its sign is ignored
     * @return its category
     */
    public PluralCategory select(long number) {
        return select(PluralOperands.of(number));
    }

    /**
     * Returns the plural form of a decimal number displayed with as many fraction digits as its scale: {@code new
     * BigDecimal("1.0")} is 1.0, not 1.
     *
     * @param number the number; its sign is ignored
     * @return its category
     */
    public PluralCategory select(BigDecimal number) {
        return select(PluralOperands.of(requireNonNull(number, "number")));
    }

    private PluralCategory select(PluralOperands operands) {
        for (var entry : conditions.entrySet()) {
            if (entry.getValue().matches(operands)) {
                return entry.getKey();
            }
        }
        return PluralCategory.OTHER;
    }

    private static PluralRules find(Map<String, PluralRules> rules, Locale locale) {
        var language = locale.getLanguage();
        var found = rules.get(language + "_" + locale.getScript());
        if (found == null) {
            found = rules.get(language + "_" + locale.getCountry());
        }
        if (found == null) {
            found = rules.get(language);
        }
        return found == null ? OTHER_ONLY : found;
    }

    /** Reads the rules when they are first asked for. */
    private static final class Holder {
        static final Map<String, PluralRules> CARDINAL = read("plurals.xml");
        static final Map<String, PluralRules> ORDINAL = read("ordinals.xml");

        /**
         * Reads a file of CLDR, which has one element per line: the locales of a set of rules, then each rule of the
         * set, as a category and a condition that examples follow.
         */
        private static Map<String, PluralRules> read(String file) {
            var rules = new HashMap<String, PluralRules>();
            try (var in = requireNonNull(PluralRules.class.getResourceAsStream(file), file);
                    var reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                var locales = new String[0];
                var conditions = new EnumMap<PluralCategory, PluralCondition>(PluralCategory.class);
                for (var line = reader.readLine(); line != null; line = reader.readLine()) {
                    var set = RULES.matcher(line);
                    var rule = RULE.matcher(line);
                    if (set.find()) {
                        locales = set.group(1).split(" ");
                        conditions = new EnumMap<>(PluralCategory.class);
                    } else if (rule.find()) {
                        var category = requireNonNull(PluralCategory.ofKeyword(rule.group(1)), line);
                        if (category != PluralCategory.OTHER) {
                            conditions.put(
                                    category,
                                    PluralCondition.parse(rule.group(2).strip()));
                        }
                    } else if (line.contains("</pluralRules>")) {
                        var parsed = new PluralRules(conditions);
                        for (var locale : locales) {
                            rules.put(locale, parsed);
                        }
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return Map.copyOf(rules);
        }
    }
}
