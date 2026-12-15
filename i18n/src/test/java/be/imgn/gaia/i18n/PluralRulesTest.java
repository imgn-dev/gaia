package be.imgn.gaia.i18n;

import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;

import be.imgn.gaia.core.base.Splitter;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PluralRulesTest {

    private static final Locale UKRAINIAN = Locale.forLanguageTag("uk");

    @ParameterizedTest
    @CsvSource({
        "0, OTHER",
        "1, ONE",
        "2, OTHER",
        "21, OTHER",
        "-1, ONE",
    })
    void englishHasOneAndOther(long number, PluralCategory expected) {
        var rules = PluralRules.cardinal(Locale.ENGLISH);

        assertThat(rules.select(number)).isEqualTo(expected);
        assertThat(rules.categories()).containsExactly(PluralCategory.ONE, PluralCategory.OTHER);
    }

    @ParameterizedTest
    @CsvSource({
        "1, ONE",
        "21, ONE",
        "101, ONE",
        "2, FEW",
        "4, FEW",
        "22, FEW",
        "0, MANY",
        "5, MANY",
        "11, MANY",
        "12, MANY",
        "14, MANY",
        "20, MANY",
        "100, MANY",
        "111, MANY",
    })
    void ukrainianHasFourForms(long number, PluralCategory expected) {
        var rules = PluralRules.cardinal(UKRAINIAN);

        assertThat(rules.select(number)).isEqualTo(expected);
        assertThat(rules.categories())
                .containsExactly(PluralCategory.ONE, PluralCategory.FEW, PluralCategory.MANY, PluralCategory.OTHER);
    }

    @Test
    void theFormOfADecimalNumberDependsOnItsFractionDigits() {
        assertThat(PluralRules.cardinal(Locale.ENGLISH).select(new BigDecimal("1")))
                .isEqualTo(PluralCategory.ONE);
        assertThat(PluralRules.cardinal(Locale.ENGLISH).select(new BigDecimal("1.0")))
                .isEqualTo(PluralCategory.OTHER);
        assertThat(PluralRules.cardinal(UKRAINIAN).select(new BigDecimal("1.5")))
                .isEqualTo(PluralCategory.OTHER);
        assertThat(PluralRules.cardinal(Locale.FRENCH).select(new BigDecimal("1.5")))
                .isEqualTo(PluralCategory.ONE);
    }

    @ParameterizedTest
    @CsvSource({"1, ONE", "2, TWO", "3, FEW", "4, OTHER", "11, OTHER", "12, OTHER", "13, OTHER", "22, TWO"})
    void englishOrdinals(long number, PluralCategory expected) {
        assertThat(PluralRules.ordinal(Locale.ENGLISH).select(number)).isEqualTo(expected);
    }

    @Test
    void aRegionCanHaveItsOwnRules() {
        var zero = new BigDecimal("0.5");

        assertThat(PluralRules.cardinal(Locale.forLanguageTag("pt-BR")).select(zero))
                .isEqualTo(PluralCategory.ONE);
        assertThat(PluralRules.cardinal(Locale.forLanguageTag("pt-PT")).select(zero))
                .isEqualTo(PluralCategory.OTHER);
        assertThat(PluralRules.cardinal(Locale.forLanguageTag("en-GB")).select(1))
                .isEqualTo(PluralCategory.ONE);
    }

    @Test
    void anUnknownLanguageHasOneForm() {
        var rules = PluralRules.cardinal(Locale.forLanguageTag("tlh"));

        assertThat(rules.categories()).containsExactly(PluralCategory.OTHER);
        assertThat(rules.select(1)).isEqualTo(PluralCategory.OTHER);
        assertThat(PluralRules.ordinal(Locale.ROOT).select(1)).isEqualTo(PluralCategory.OTHER);
    }

    @Test
    void largeNumbersKeepTheirLastDigits() {
        var rules = PluralRules.cardinal(UKRAINIAN);

        assertThat(rules.select(Long.MIN_VALUE)).isEqualTo(PluralCategory.MANY);
        assertThat(rules.select(new BigDecimal("123456789012345678901234567890121")))
                .isEqualTo(PluralCategory.ONE);
        assertThat(rules.select(new BigDecimal("1.00000000000000000000000001"))).isEqualTo(PluralCategory.OTHER);
    }

    /** Every example CLDR gives for a rule, in every locale, has the form of that rule. */
    @ParameterizedTest
    @ValueSource(strings = {"plurals.xml", "ordinals.xml"})
    void theExamplesOfCldrHaveTheirForms(String file) throws IOException {
        var sets = Pattern.compile("<pluralRules locales=\"([^\"]*)\">");
        var rule = Pattern.compile("<pluralRule count=\"([a-z]+)\">[^@<]*(@[^<]*)</pluralRule>");
        var failures = new ArrayList<String>();
        var checked = 0;
        try (var in = requireNonNull(PluralRules.class.getResourceAsStream(file));
                var reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            List<String> locales = List.of();
            for (var line = reader.readLine(); line != null; line = reader.readLine()) {
                var set = sets.matcher(line);
                var examples = rule.matcher(line);
                if (set.find()) {
                    locales = Splitter.on(' ').split(set.group(1));
                } else if (examples.find()) {
                    var expected = requireNonNull(PluralCategory.ofKeyword(examples.group(1)));
                    for (var name : locales) {
                        var rules = "plurals.xml".equals(file)
                                ? PluralRules.cardinal(locale(name))
                                : PluralRules.ordinal(locale(name));
                        for (var example : examples(examples.group(2))) {
                            checked++;
                            var actual = rules.select(new BigDecimal(example));
                            if (actual != expected) {
                                failures.add(name + " " + example + ": " + actual + ", not " + expected);
                            }
                        }
                    }
                }
            }
        }

        assertThat(failures).isEmpty();
        assertThat(checked).isGreaterThan(1000);
    }

    /** Returns the numbers of a list of examples such as {@code @integer 2~4, 22, … @decimal 0.5~1.0, …}. */
    private static List<String> examples(String list) {
        var examples = new ArrayList<String>();
        for (var example : Splitter.onPattern("[, ]+").omitEmptyStrings().split(list)) {
            // The compact notation, as in 1c6, is not something numbers are formatted in here.
            if (example.startsWith("@") || "…".equals(example) || example.contains("c") || example.contains("e")) {
                continue;
            }
            examples.addAll(Splitter.on('~').split(example));
        }
        return examples;
    }

    private static Locale locale(String name) {
        var parts = Splitter.on('_').split(name);
        if ("root".equals(name)) {
            return Locale.ROOT;
        }
        if (parts.size() == 1) {
            return Locale.of(name);
        }
        var builder = new Locale.Builder().setLanguage(parts.getFirst());
        return (parts.getLast().length() == 2 ? builder.setRegion(parts.getLast()) : builder.setScript(parts.getLast()))
                .build();
    }
}
