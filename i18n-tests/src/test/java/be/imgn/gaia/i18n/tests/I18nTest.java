package be.imgn.gaia.i18n.tests;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import be.imgn.gaia.i18n.I18n;
import be.imgn.gaia.i18n.LocaleChangeListener;
import be.imgn.gaia.i18n.MessagePatternException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class I18nTest {

    private static final Locale UKRAINIAN = Locale.forLanguageTag("uk");
    private static final Locale BELGIAN_FRENCH = Locale.forLanguageTag("fr-BE");

    @Test
    void messagesAreInTheLocale() {
        var messages = I18n.create(Locale.ENGLISH).get(CartMessages.class);

        assertThat(messages.title()).isEqualTo("Your cart");
        assertThat(messages.itemCount(0)).isEqualTo("Your cart is empty.");
        assertThat(messages.itemCount(1)).isEqualTo("You have 1 item.");
        assertThat(messages.itemCount(1234)).isEqualTo("You have 1,234 items.");
        assertThat(messages.greeting("Ada", LocalDate.of(2026, 12, 15)))
                .isEqualTo("Hello Ada, member since December 15, 2026.");
        assertThat(messages.total(new BigDecimal("1234.5"))).isEqualTo("Total: 1,234.50");
    }

    @Test
    void theSameObjectFollowsTheLocale() {
        var i18n = I18n.create(Locale.ENGLISH);
        var messages = i18n.get(CartMessages.class);

        assertThat(messages.itemCount(3)).isEqualTo("You have 3 items.");

        i18n.setLocale(Locale.FRENCH);

        assertThat(i18n.locale()).isEqualTo(Locale.FRENCH);
        assertThat(messages.itemCount(3)).isEqualTo("Vous avez 3 articles.");
        assertThat(messages.greeting("Ada", LocalDate.of(2026, 12, 15)))
                .isEqualTo("Bonjour Ada, membre depuis le 15 décembre 2026.");
        assertThat(messages.shout()).isEqualTo("VOTRE PANIER");

        i18n.setLocale(Locale.ENGLISH);

        assertThat(messages.itemCount(3)).isEqualTo("You have 3 items.");
        assertThat(i18n.get(CartMessages.class)).isSameAs(messages);
    }

    @ParameterizedTest
    @CsvSource({
        "1, У вас 1 товар.",
        "21, У вас 21 товар.",
        "2, У вас 2 товари.",
        "24, У вас 24 товари.",
        "5, У вас 5 товарів.",
        "11, У вас 11 товарів.",
        "0, У вас 0 товарів.",
    })
    void ukrainianHasItsPluralForms(int count, String expected) {
        var messages = I18n.create(UKRAINIAN).get(CartMessages.class);

        assertThat(messages.title()).isEqualTo("Ваш кошик");
        assertThat(messages.itemCount(count)).isEqualTo(expected);
    }

    @Test
    void eachI18nHasItsOwnLocale() {
        var english = I18n.create(Locale.ENGLISH);
        var french = I18n.create(Locale.FRENCH);

        assertThat(english.get(CartMessages.class)).isNotSameAs(french.get(CartMessages.class));
        assertThat(english.get(CartMessages.class).title()).isEqualTo("Your cart");
        assertThat(french.get(CartMessages.class).title()).isEqualTo("Votre panier");
    }

    @Test
    void aMessageIsReadFromTheMostSpecificFileThatHasIt() {
        var messages = I18n.create(BELGIAN_FRENCH).get(CartMessages.class);

        assertThat(messages.title()).isEqualTo("Votre caddie");
        assertThat(messages.itemCount(1)).isEqualTo("Vous avez 1 article.");
        assertThat(messages.gifts(2)).isEqualTo("2 gifts");
        assertThat(I18n.create(Locale.JAPANESE).get(CartMessages.class).title()).isEqualTo("Your cart");
    }

    @Test
    void aMessageOfTheRootFileKeepsThePluralFormsOfItsLanguage() {
        // 21 is "one" in Ukrainian, and "other" in English, the language of the message.
        assertThat(I18n.create(UKRAINIAN).get(CartMessages.class).gifts(21)).isEqualTo("21 gifts");
        // 0 is "one" in French, the language of the root file, and "other" in English.
        assertThat(I18n.create(Locale.ENGLISH).get(MenuMessages.class).dishes(0))
                .isEqualTo("0 plat");
    }

    @Test
    void argumentsAreFormattedForTheLocaleOfTheI18n() {
        assertThat(I18n.create(Locale.GERMAN).get(CartMessages.class).total(new BigDecimal("1234.5")))
                .isEqualTo("Total: 1.234,50");
    }

    @Test
    void listenersAreToldOfChanges() {
        var i18n = I18n.create(Locale.ENGLISH);
        var messages = i18n.get(CartMessages.class);
        var changes = new ArrayList<String>();
        LocaleChangeListener listener = (previous, current) ->
                changes.add(previous.toLanguageTag() + " to " + current.toLanguageTag() + ": " + messages.title());
        i18n.addLocaleChangeListener(listener);

        i18n.setLocale(Locale.FRENCH);
        i18n.setLocale(Locale.FRENCH);
        i18n.setLocale(UKRAINIAN);
        i18n.removeLocaleChangeListener(listener);
        i18n.setLocale(Locale.ENGLISH);

        assertThat(changes).containsExactly("en to fr: Votre panier", "fr to uk: Ваш кошик");
    }

    @Test
    void aNestedInterfaceHasFilesNamedAfterItsClassFile() {
        var i18n = I18n.create(Locale.ENGLISH);
        var messages = i18n.get(Screens.Login.class);

        assertThat(messages.prompt("ada")).isEqualTo("Password of ada:");

        i18n.setLocale(Locale.FRENCH);

        assertThat(messages.prompt("ada")).isEqualTo("Mot de passe de ada :");
    }

    @Test
    void theFilesCanHaveANameOfTheirOwn() {
        var i18n = I18n.create(Locale.ENGLISH);
        var messages = i18n.get(SettingsMessages.class);

        assertThat(messages.volume(7)).isEqualTo("Volume: 7");

        i18n.setLocale(BELGIAN_FRENCH);

        assertThat(messages.volume(7)).isEqualTo("Volume : 7");
    }

    @Test
    void argumentsOfSeveralKinds() {
        var messages = I18n.create(Locale.ENGLISH).get(ArgumentMessages.class);

        assertThat(messages.all("a", "b", "c")).isEqualTo("All of a, b, and c");
        assertThat(messages.all("a")).isEqualTo("All of a");
        assertThat(messages.array(new int[] {1, 2})).isEqualTo("some numbers");
        assertThat(messages.state(true, ArgumentMessages.Size.BIG)).isEqualTo("on and big");
        assertThat(messages.state(false, ArgumentMessages.Size.SMALL)).isEqualTo("off and small");
        assertThat(messages.value(null)).isEqualTo("It's null");
        assertThat(messages.value(12)).isEqualTo("It's 12");
    }

    @Test
    void aFileFormatCanBeAdded() {
        var i18n = I18n.create(Locale.FRENCH);
        var messages = i18n.get(NotesMessages.class);

        assertThat(messages.note(7)).isEqualTo("Remarque 7");
        assertThat(messages.author("Ada")).isEqualTo("By Ada");

        i18n.setLocale(BELGIAN_FRENCH);

        assertThat(messages.author("Ada")).isEqualTo("Par Ada");
        assertThat(messages.note(7)).isEqualTo("Ignored 7");
    }

    @Test
    void aPropertiesFileWinsOverAFileOfAnotherFormat() {
        assertThat(I18n.create(Locale.forLanguageTag("nl"))
                        .get(NotesMessages.class)
                        .note(7))
                .isEqualTo("Opmerking 7");
    }

    @Test
    void aTranslationThatIsNotValidFailsWhenItIsAskedFor() {
        var i18n = I18n.create(Locale.ENGLISH);
        var messages = i18n.get(BrokenMessages.class);

        assertThat(messages.text("Ada")).isEqualTo("Fine, Ada");

        i18n.setLocale(Locale.FRENCH);

        assertThatThrownBy(() -> messages.text("Ada"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The message text of BrokenMessages_fr.properties is not valid: The message has no"
                        + " argument named nom: its arguments are [name]")
                .hasCauseInstanceOf(MessagePatternException.class);

        i18n.setLocale(Locale.GERMAN);

        assertThatThrownBy(() -> messages.text("Ada"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("The message text of BrokenMessages_de.properties is not valid: } or , is"
                        + " expected after the name of the argument name");
    }

    @Test
    void anInterfaceWithoutImplementationIsRefused() {
        var i18n = I18n.create(Locale.ENGLISH);

        assertThatThrownBy(() -> i18n.get(Runnable.class))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("No implementation of java.lang.Runnable is found.");
    }
}
