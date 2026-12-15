package be.imgn.gaia.i18n;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MessagePatternTest {

    private static final Locale UKRAINIAN = Locale.forLanguageTag("uk");
    private static final String ITEMS = "{count, plural, =0 {No item} one {# item} other {# items}}";
    private static final String UKRAINIAN_ITEMS =
            "{count, plural, one {# товар} few {# товари} many {# товарів} other {# товару}}";

    private enum Gender {
        FEMALE,
        MALE,
        UNKNOWN
    }

    private static String format(String pattern, Locale locale, Map<String, ?> arguments) {
        return MessagePattern.parse(pattern).format(locale, arguments);
    }

    @Test
    void textIsWrittenAsItIs() {
        assertThat(format("Hello, world.", Locale.ENGLISH, Map.of())).isEqualTo("Hello, world.");
        assertThat(format("", Locale.ENGLISH, Map.of())).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            quoteCharacter = '"',
            value = {
                "l'heure | l'heure",
                "it''s | it's",
                "'{name}' | {name}",
                "a '{' and a '}' | a { and a }",
                "'{it''s}' | {it's}",
                "rock 'n' roll | rock 'n' roll",
                "the end' | the end'",
                "price: 5 # | price: 5 #",
            })
    void apostrophesQuoteBracesOnly(String pattern, String expected) {
        assertThat(format(pattern, Locale.ENGLISH, Map.of())).isEqualTo(expected);
    }

    @Test
    void anArgumentWithoutATypeIsFormattedAsTheJdkDoes() {
        var arguments = new HashMap<String, Object>();
        arguments.put("name", "Ada");
        arguments.put("count", 1234567);
        arguments.put("nothing", null);

        assertThat(format("{name}: {count}, {nothing}", Locale.FRENCH, arguments))
                .isEqualTo("Ada: " + NumberFormat.getInstance(Locale.FRENCH).format(1234567) + ", null");
    }

    @Test
    void typesAndStylesAreThoseOfTheJdk() {
        var price = new BigDecimal("1234.5");

        assertThat(format("{price, number, currency}", Locale.FRANCE, Map.of("price", price)))
                .isEqualTo(NumberFormat.getCurrencyInstance(Locale.FRANCE).format(price));
        assertThat(format("{price,number,#,##0.00}", Locale.ENGLISH, Map.of("price", price)))
                .isEqualTo("1,234.50");
        assertThat(format("{count, number, integer}", Locale.ENGLISH, Map.of("count", 2.6)))
                .isEqualTo("3");
        assertThat(format("{day, dtf_date, long}", Locale.FRENCH, Map.of("day", LocalDate.of(2026, 12, 15))))
                .isEqualTo("15 décembre 2026");
        assertThat(format("{names, list, or}", Locale.ENGLISH, Map.of("names", List.of("a", "b", "c"))))
                .isEqualTo("a, b, or c");
        assertThat(format("{day, dtf_date, 'le' d MMMM}", Locale.FRENCH, Map.of("day", LocalDate.of(2026, 12, 15))))
                .isEqualTo("le 15 décembre");
    }

    @ParameterizedTest
    @CsvSource({"0, No item", "1, 1 item", "2, 2 items", "21, 21 items", "1234, '1,234 items'"})
    void englishPlurals(int count, String expected) {
        assertThat(format(ITEMS, Locale.ENGLISH, Map.of("count", count))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "1, 1 товар",
        "21, 21 товар",
        "101, 101 товар",
        "2, 2 товари",
        "4, 4 товари",
        "22, 22 товари",
        "0, 0 товарів",
        "5, 5 товарів",
        "11, 11 товарів",
        "14, 14 товарів",
        "100, 100 товарів",
    })
    void ukrainianPlurals(long count, String expected) {
        assertThat(format(UKRAINIAN_ITEMS, UKRAINIAN, Map.of("count", count))).isEqualTo(expected);
    }

    @Test
    void thePluralFormOfADecimalNumberIsThatOfTheNumberDisplayed() {
        assertThat(format(UKRAINIAN_ITEMS, UKRAINIAN, Map.of("count", 1.5))).isEqualTo("1,5 товару");
        assertThat(format(ITEMS, Locale.ENGLISH, Map.of("count", 1.0))).isEqualTo("1 item");
        assertThat(format(ITEMS, Locale.ENGLISH, Map.of("count", new BigDecimal("1.50"))))
                .isEqualTo("1.5 items");
        // Displayed as 1, with the three fraction digits of the default number format.
        assertThat(format(ITEMS, Locale.ENGLISH, Map.of("count", 1.0001))).isEqualTo("1 item");
        assertThat(format(ITEMS, Locale.ENGLISH, Map.of("count", Double.NaN))).isEqualTo("NaN items");
    }

    @Test
    void anExactNumberWinsOverItsPluralForm() {
        var pattern = "{count, plural, =1 {exactly one} =2.5 {two and a half} one {# thing} other {# things}}";

        assertThat(format(pattern, Locale.ENGLISH, Map.of("count", 1))).isEqualTo("exactly one");
        assertThat(format(pattern, Locale.ENGLISH, Map.of("count", new BigDecimal("1.0"))))
                .isEqualTo("exactly one");
        assertThat(format(pattern, Locale.ENGLISH, Map.of("count", 2.5))).isEqualTo("two and a half");
    }

    @ParameterizedTest
    @CsvSource({"1, 1st", "2, 2nd", "3, 3rd", "4, 4th", "11, 11th", "22, 22nd", "103, 103rd"})
    void ordinals(int rank, String expected) {
        var pattern = "{rank, selectordinal, one {#st} two {#nd} few {#rd} other {#th}}";

        assertThat(format(pattern, Locale.ENGLISH, Map.of("rank", rank))).isEqualTo(expected);
    }

    @Test
    void selectChoosesByKeyword() {
        var pattern = "{gender, select, FEMALE {her} MALE {his} other {their}} book";
        var nothing = new HashMap<String, Object>();
        nothing.put("gender", null);

        assertThat(format(pattern, Locale.ENGLISH, Map.of("gender", Gender.FEMALE)))
                .isEqualTo("her book");
        assertThat(format(pattern, Locale.ENGLISH, Map.of("gender", "MALE"))).isEqualTo("his book");
        assertThat(format(pattern, Locale.ENGLISH, Map.of("gender", Gender.UNKNOWN)))
                .isEqualTo("their book");
        assertThat(format(pattern, Locale.ENGLISH, nothing)).isEqualTo("their book");
    }

    @Test
    void branchesArePatternsThemselves() {
        var pattern = "{count, plural, one {{name} has # book, '#'1 of {gender, select, FEMALE {hers} other {theirs}}}"
                + " other {{name} has {gender, select, FEMALE {her # books} other {their # books}}}}";
        var arguments = Map.of("name", "Ada", "gender", Gender.FEMALE);

        assertThat(format(pattern, Locale.ENGLISH, with(arguments, "count", 1)))
                .isEqualTo("Ada has 1 book, #1 of hers");
        assertThat(format(pattern, Locale.ENGLISH, with(arguments, "count", 3))).isEqualTo("Ada has her 3 books");
    }

    private static Map<String, Object> with(Map<String, ?> arguments, String name, Object value) {
        var all = new HashMap<String, Object>(arguments);
        all.put(name, value);
        return all;
    }

    @Test
    void namesOfArguments() {
        var pattern = MessagePattern.parse(
                "{name}: {count, plural, one {{first, number}} other {{rank, selectordinal, other {#}}}}"
                        + " {kind, select, other {{last}}}");

        assertThat(pattern.argumentNames()).containsExactly("count", "first", "kind", "last", "name", "rank");
        assertThat(pattern.pluralArgumentNames()).containsExactly("count", "rank");
        assertThat(pattern)
                .hasToString("{name}: {count, plural, one {{first, number}} other {{rank, selectordinal,"
                        + " other {#}}}} {kind, select, other {{last}}}");
    }

    @Test
    void pluralFormsAreCheckedAgainstALanguage() {
        var pattern = MessagePattern.parse("Total: " + UKRAINIAN_ITEMS);

        pattern.checkPluralForms(UKRAINIAN);
        MessagePattern.parse(ITEMS).checkPluralForms(UKRAINIAN);
        assertThatThrownBy(() -> pattern.checkPluralForms(Locale.ENGLISH))
                .isInstanceOfSatisfying(
                        MessagePatternException.class,
                        e -> assertThat(e.index()).isEqualTo(7))
                .hasMessage("The argument count has a message for the plural form few, which English does not have:"
                        + " its forms are one, other (at index 7)");
        assertThatThrownBy(() -> MessagePattern.parse("{rank, selectordinal, one {#st} other {#th}}")
                        .checkPluralForms(UKRAINIAN))
                .hasMessageContaining("which Ukrainian does not have: its ordinal forms are few, other");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            quoteCharacter = '"',
            value = {
                "a } b | 2 | Unmatched }",
                "{0} | 1 | Arguments have names, not numbers: 0",
                "{} | 1 | An argument name is expected after {",
                "{name | 5 | } or , is expected after the name of the argument name",
                "{name,} | 6 | A format type is expected after the comma",
                "{n, choice, 0#none} | 4 | The choice format is not supported: use plural or select",
                "{n, color} | 4 | The JDK cannot format {n} as color: unknown format type: color",
                "{n, number, #.#.#} | 4 | The JDK cannot format {n} as number,#.#.#",
                "{n, number, #.# | 11 | No } ends the argument that has this format style",
                "{n, plural, one {a}} | 19 | The argument n has no message for the plural form other",
                "{n, plural, other {a} other {b}} | 22 | The plural form other has two messages",
                "{n, plural, some {a} other {b}} | 12 | Not a plural form: some.",
                "{n, plural, =x {a} other {b}} | 12 | A number is expected after =, as in =0",
                "{n, plural, offset:1 other {b}} | 12 | Plural offsets are not supported",
                "{n, plural, other {a} | 0 | No } ends the argument n",
                "{n, plural, other {a | 18 | No } ends the message of other",
                "{n, plural, other a} | 18 | { is expected after other, around its message",
                "{n, plural other {a}} | 11 | , is expected before the messages of the argument n",
                "{k, select, a {x}} | 17 | The argument k has no message for the keyword other",
                "{k, select, a {x} a {y} other {z}} | 18 | The keyword a has two messages",
                "{k, select, other {z} | 0 | No } ends the argument k",
                "a '{b | 2 | This apostrophe starts quoted text that no apostrophe ends",
            })
    void whatIsNotAPatternIsRefused(String pattern, int index, String message) {
        assertThatThrownBy(() -> MessagePattern.parse(pattern))
                .isInstanceOfSatisfying(
                        MessagePatternException.class,
                        e -> assertThat(e.index()).isEqualTo(index))
                .hasMessageStartingWith(message)
                .hasMessageEndingWith("(at index " + index + ")");
    }

    @Test
    void argumentsMustHaveValuesOfTheRightTypes() {
        assertThatThrownBy(() -> format("{name}", Locale.ENGLISH, Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The argument name has no value");
        assertThatThrownBy(() -> format(ITEMS, Locale.ENGLISH, Map.of("count", "three")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The argument count must be a number to choose a plural form, but is a java.lang.String");
        assertThatThrownBy(() -> format("{price, number}", Locale.ENGLISH, Map.of("price", "free")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Cannot format the argument price as number: it is a java.lang.String");
    }
}
