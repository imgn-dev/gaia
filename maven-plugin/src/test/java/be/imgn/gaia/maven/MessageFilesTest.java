package be.imgn.gaia.maven;

import static org.assertj.core.api.Assertions.assertThat;

import be.imgn.gaia.core.io.ByteSource;
import be.imgn.gaia.i18n.spi.MessageBundle;
import be.imgn.gaia.i18n.spi.MessageFileFormat;
import be.imgn.gaia.i18n.spi.MessagesIndex;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MessageFilesTest {

    private static final MessagesIndex INDEX = new MessagesIndex() {
        @Override
        public Class<?> messagesType() {
            return Cart.class;
        }

        @Override
        public String rootLocale() {
            return "en";
        }

        @Override
        public String baseName() {
            return "cart";
        }

        @Override
        public Map<String, List<String>> messages() {
            return Map.of("title", List.of(), "itemCount", List.of("count", "owner"));
        }

        @Override
        public Optional<InputStream> open(String fileName) {
            return Optional.empty();
        }

        @Override
        public Object create(MessageBundle bundle) {
            throw new UnsupportedOperationException();
        }
    };

    /** A format of one message per line, as {@code key: pattern}. */
    private static final MessageFileFormat LINES = new MessageFileFormat() {
        @Override
        public String extension() {
            return "lines";
        }

        @Override
        public Map<String, String> read(ByteSource source) throws IOException {
            var patterns = new HashMap<String, String>();
            for (var line :
                    source.asCharSource(StandardCharsets.UTF_8).read().lines().toList()) {
                patterns.put(line.substring(0, line.indexOf(": ")), line.substring(line.indexOf(": ") + 2));
            }
            return patterns;
        }
    };

    @TempDir
    Path classes;

    @Test
    void validTranslationsHaveNoProblem() throws Exception {
        file("cart.properties", "title=Cart\nitemCount={count, plural, one {# item} other {# items}} of {owner}");
        file("cart_fr.properties", "title=Panier\nitemCount={count, plural, one {# article} other {# articles}}");
        file("cart_fr_BE.properties", "title=Caddie");
        file("cart_uk.properties", """
                itemCount={count, plural, one {# товар} few {# товари} many {# товарів} other {# товару}} {owner}
                """);
        file("cart_zh_Hant_TW.properties", "title=購物車");

        assertThat(check(false)).isEmpty();
    }

    @Test
    void theRootFileAndOtherFilesAreNotTranslations() throws Exception {
        file("cart.properties", "title={");
        file("cart_items.properties", "anything={");
        file("cartoon_fr.properties", "anything={");
        file("cart_fr.txt", "anything={");

        assertThat(check(true)).isEmpty();
    }

    @Test
    void reportsWhatIsWrongInATranslation() throws Exception {
        file("cart_fr.properties", """
                title=Panier {
                itemCount={count, plural, one {# article} few {# articles} other {# articles}}
                extra=En trop
                """);
        file("cart_uk.properties", """
                title=Кошик {name}
                itemCount={owner, plural, one {# товар} few {# товари} many {# товарів} other {# товару}}
                """);

        assertThat(check(false))
                .extracting(MessageFiles.Problem::toString)
                .containsExactly(
                        "cart_fr.properties: the message extra is no method of Cart",
                        "cart_fr.properties: the message itemCount is not valid: The argument count has a message for"
                                + " the plural form few, which French does not have: its forms are one, many, other"
                                + " (at index 0)",
                        "cart_fr.properties: the message title is not valid: An argument name is expected after {:"
                                + " write '{' for a brace in the text (at index 8)",
                        "cart_uk.properties: the message itemCount chooses a plural form by owner, which is not a"
                                + " number",
                        "cart_uk.properties: the message title has an argument {name}, which is not a parameter of"
                                + " the method: its parameters are ");
        assertThat(check(false)).allMatch(MessageFiles.Problem::error);
    }

    @Test
    void reportsAFileThatIsNeverRead() throws Exception {
        file("cart_FR.properties", "title=Panier");

        assertThat(check(false))
                .extracting(MessageFiles.Problem::toString)
                .containsExactly("cart_FR.properties: is never read: the file of that locale is cart_fr.properties");
    }

    @Test
    void warnsOfMissingTranslationsWhenAsked() throws Exception {
        file("cart_fr.properties", "title=Panier");
        file("cart_fr_BE.properties", "itemCount={count} de {owner}");
        file("cart_uk.properties", "");

        assertThat(check(false)).isEmpty();
        assertThat(check(true))
                .extracting(MessageFiles.Problem::toString)
                .containsExactly(
                        "cart_fr.properties: has no translation of itemCount, read from the root file",
                        "cart_uk.properties: has no translation of itemCount, title, read from the root file");
        assertThat(check(true)).noneMatch(MessageFiles.Problem::error);
    }

    @Test
    void checksTheFileThatIsReadAmongFormats() throws Exception {
        file("cart_fr.lines", "title: Panier {");
        file("cart_nl.lines", "title: Winkelwagen {");
        file("cart_nl.properties", "title=Winkelwagen");

        assertThat(check(false)).extracting(MessageFiles.Problem::file).containsExactly("cart_fr.lines");
    }

    private List<MessageFiles.Problem> check(boolean warnOfMissing) throws IOException {
        return MessageFiles.check(INDEX, classes, List.of(MessageFileFormat.properties(), LINES), warnOfMissing);
    }

    private void file(String name, String content) throws IOException {
        var directory = classes.resolve(Cart.class.getPackageName().replace('.', '/'));
        Files.createDirectories(directory);
        Files.writeString(directory.resolve(name), content);
    }

    interface Cart {
        String title();

        String itemCount(int count, String owner);
    }
}
