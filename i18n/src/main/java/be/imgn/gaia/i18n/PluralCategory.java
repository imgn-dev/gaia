package be.imgn.gaia.i18n;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The plural forms a language can tell apart, as Unicode CLDR names them. Each language uses some of them: English
 * {@link #ONE} and {@link #OTHER}, Ukrainian {@link #ONE}, {@link #FEW}, {@link #MANY} and {@link #OTHER}, Japanese
 * {@link #OTHER} alone. The names are labels: in Ukrainian, 21 is {@link #ONE}.
 *
 * @see PluralRules
 * @since 0.3.0
 */
public enum PluralCategory {
    /** The form for zero, in the languages that have one, such as Arabic and Welsh. */
    ZERO,
    /** The singular form, in most languages. */
    ONE,
    /** The dual form, in the languages that have one, such as Arabic and Slovenian. */
    TWO,
    /** The form for small numbers, in the languages that have one, such as 2 to 4 in Ukrainian. */
    FEW,
    /** The form for large numbers, in the languages that have one, such as 5 to 20 in Ukrainian. */
    MANY,
    /** The form for every number that has no other: every language has it. */
    OTHER;

    /**
     * Returns the keyword of this category in message patterns and in CLDR: its name in lower case, such as
     * {@code few}.
     *
     * @return the keyword
     */
    public String keyword() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Returns the category of a keyword, or null if there is none. */
    static @Nullable PluralCategory ofKeyword(String keyword) {
        for (var category : values()) {
            if (category.keyword().equals(keyword)) {
                return category;
            }
        }
        return null;
    }
}
