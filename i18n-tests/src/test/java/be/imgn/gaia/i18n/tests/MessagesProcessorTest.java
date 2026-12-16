package be.imgn.gaia.i18n.tests;

import static be.imgn.gaia.processing.testing.CompilationAssert.assertThat;

import be.imgn.gaia.processing.testing.Compilation;
import be.imgn.gaia.processing.testing.ProcessorAssert;
import be.imgn.gaia.processing.testing.TestCompiler;
import java.util.ServiceLoader;
import javax.annotation.processing.Processor;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import org.junit.jupiter.api.Test;

class MessagesProcessorTest {

    private static final String SERVICE_FILE = "META-INF/services/be.imgn.gaia.i18n.spi.MessagesIndex";
    private static final String ROOT_FILE = "example/CartMessages.properties";

    private static final JavaFileObject CART_MESSAGES = TestCompiler.source("example.CartMessages", """
            package example;

            import be.imgn.gaia.i18n.Messages;

            @Messages
            public interface CartMessages {
                String title();

                String itemCount(int count, String owner);

                String all(String... names);

                default String both() {
                    return title() + itemCount(1, "Ada");
                }
            }
            """);

    private static final String CART_PATTERNS = """
            title=Cart
            itemCount={count, plural, one {# item} other {# items}} of {owner}
            all={names, list}
            """;

    @Test
    void isRegistered() {
        ProcessorAssert.assertThat(processor().getClass()).isRegistered();
    }

    @Test
    void generatesAnImplementationThatCompilesCleanly() {
        var compilation = compile(CART_PATTERNS, CART_MESSAGES);

        assertThat(compilation).succeeded().hadNoWarnings();
        assertThat(compilation)
                .generatedSourceFile("example.$CartMessages$$Messages")
                .isEqualTo("""
                package example;

                import be.imgn.gaia.i18n.spi.MessageBundle;
                import be.imgn.gaia.i18n.spi.MessagesIndex;
                import java.io.InputStream;
                import java.util.List;
                import java.util.Map;
                import java.util.Optional;
                import javax.annotation.processing.Generated;

                @SuppressWarnings({"deprecation", "exports", "removal"})
                @Generated("be.imgn.gaia.processor.MessagesProcessor")
                public final class $CartMessages$$Messages implements MessagesIndex {
                    private static final Map<String, List<String>> MESSAGES = Map.ofEntries(
                            Map.entry("title", List.of()),
                            Map.entry("itemCount", List.of("count", "owner")),
                            Map.entry("all", List.of("names")));

                    public $CartMessages$$Messages() {
                    }

                    @Override
                    public Class<?> messagesType() {
                        return CartMessages.class;
                    }

                    @Override
                    public String rootLocale() {
                        return "en";
                    }

                    @Override
                    public String baseName() {
                        return "CartMessages";
                    }

                    @Override
                    public Map<String, List<String>> messages() {
                        return MESSAGES;
                    }

                    @Override
                    public Optional<InputStream> open(String fileName) {
                        return Optional.ofNullable(CartMessages.class.getResourceAsStream(fileName));
                    }

                    @Override
                    public Object create(MessageBundle bundle) {
                        return new Implementation(bundle);
                    }

                    private static final class Implementation implements CartMessages {
                        private final MessageBundle bundle;

                        Implementation(MessageBundle bundle) {
                            this.bundle = bundle;
                        }

                        @Override
                        public String title() {
                            return this.bundle.format("title");
                        }

                        @Override
                        public String itemCount(int count, String owner) {
                            return this.bundle.format("itemCount", count, owner);
                        }

                        @Override
                        public String all(String... names) {
                            return this.bundle.format("all", (Object) names);
                        }
                    }
                }
                """);
        assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, SERVICE_FILE)
                .isEqualTo("""
                example.$CartMessages$$Messages
                """);
    }

    @Test
    void aNestedInterfaceInheritsMessagesAndHasTheFileOfItsClass() {
        var compilation = TestCompiler.javac()
                .withProcessors(processor())
                .withOptions("-Xlint:all,-processing", "-Werror")
                .withResource(StandardLocation.CLASS_OUTPUT, "example/Outer$Inner.properties", """
                        base=Base {id}
                        own=Own
                        """)
                .compile(TestCompiler.source("example.Outer", """
                        package example;

                        import be.imgn.gaia.i18n.Messages;

                        class Outer {
                            interface Base {
                                String base(int id);
                            }

                            @Messages(rootLocale = "fr-BE")
                            interface Inner extends Base {
                                String own();
                            }
                        }
                        """));

        assertThat(compilation).succeeded().hadNoWarnings();
        assertThat(compilation)
                .generatedSourceFile("example.$Outer$Inner$$Messages")
                .contains("return \"fr-BE\";")
                .contains("Map.entry(\"own\", List.of()),")
                .contains("Map.entry(\"base\", List.of(\"id\")));")
                .contains("implements Outer.Inner {");
    }

    @Test
    void theRootFileCanBeInAnAddedFormat() {
        var compilation = TestCompiler.javac()
                .withProcessors(processor())
                .withResource(StandardLocation.CLASS_OUTPUT, "example/CartMessages.lines", """
                        title = Cart
                        itemCount = {count} of {owner}
                        """)
                .compile(CART_MESSAGES);

        assertThat(compilation)
                .hadErrorContaining("CartMessages.lines has no message all")
                .inFile("example/CartMessages.java")
                .onLine(11);
        assertThat(compilation).hadErrorCount(1);
    }

    @Test
    void theFilesCanHaveANameOfTheirOwn() {
        var source = TestCompiler.source("example.CartMessages", """
                package example;

                import be.imgn.gaia.i18n.Messages;

                @Messages(baseName = "cart")
                interface CartMessages {
                    String title();
                }
                """);
        var found = TestCompiler.javac()
                .withProcessors(processor())
                .withOptions("-Xlint:all,-processing", "-Werror")
                .withResource(StandardLocation.CLASS_OUTPUT, "example/cart.properties", "title=Cart")
                .compile(source);
        // With the file the name of the interface gives, and not the one the annotation names.
        var missing = compile("title=Cart", source);

        assertThat(found).succeeded().hadNoWarnings();
        assertThat(found).generatedSourceFile("example.$CartMessages$$Messages").contains("return \"cart\";");
        assertError(missing, "Cannot find the root file of the messages, cart.properties or cart.lines,", 6);
    }

    @Test
    void theNameOfTheFilesHasNoPath() {
        var compilation = compile("title=Cart", TestCompiler.source("example.CartMessages", """
                package example;

                import be.imgn.gaia.i18n.Messages;

                @Messages(baseName = "i18n/cart")
                interface CartMessages {
                    String title();
                }
                """));

        assertError(
                compilation,
                "Not the name of a file in the package of the interface, without a path, a locale or an extension:"
                        + " \"i18n/cart\"",
                5);
        assertThat(compilation).hadErrorCount(1);
    }

    @Test
    void theRootFileIsRequired() {
        var compilation = TestCompiler.javac().withProcessors(processor()).compile(CART_MESSAGES);

        assertThat(compilation)
                .hadErrorContaining("Cannot find the root file of the messages, CartMessages.properties or"
                        + " CartMessages.lines, in the class output, in package example: it belongs with the"
                        + " resources of the interface, which a build copies there before it compiles")
                .inFile("example/CartMessages.java")
                .onLine(6);
        assertThat(compilation).hadErrorCount(1);
    }

    @Test
    void theRootFileMustHaveTheMessagesOfTheMethodsAndNoOther() {
        var compilation = compile("""
                title=Cart
                all={names, list}
                extra=Extra
                other=Other
                """, CART_MESSAGES);

        assertError(compilation, "CartMessages.properties has no message itemCount", 9);
        assertError(
                compilation,
                "CartMessages.properties has messages that are no method of CartMessages: extra, other",
                6);
        assertThat(compilation).hadErrorCount(2);
    }

    @Test
    void patternsMustBeValidAndUseTheParametersByTheirNames() {
        var compilation = compile("""
                title=Cart {
                itemCount={count, plural, one {# item} few {# items} other {# items}} of {user}
                all=Everyone
                """, CART_MESSAGES);

        assertError(
                compilation,
                "The message title of CartMessages.properties is not valid: An argument name is expected after {: write"
                        + " '{' for a brace in the text (at index 6)",
                7);
        assertError(
                compilation,
                "The message itemCount of CartMessages.properties is not valid: The argument count has a message for"
                        + " the plural form few, which English does not have: its forms are one, other (at index 0)",
                9);
        assertError(compilation, "The message all of CartMessages.properties does not use the parameter names", 11);
        assertThat(compilation).hadErrorCount(3);
    }

    @Test
    void argumentsMustBeParametersOfTheRightTypes() {
        var compilation = compile("""
                title=Cart of {owner}
                itemCount={owner, plural, other {#}} {count, plural, other {#}}
                all={names, list}
                """, CART_MESSAGES);

        assertError(
                compilation,
                "The message title of CartMessages.properties has an argument {owner}, which is not a parameter of the"
                        + " method",
                7);
        assertError(
                compilation,
                "The message itemCount of CartMessages.properties chooses a plural form by owner, which must be a"
                        + " number, not java.lang.String",
                9);
        assertThat(compilation).hadErrorCount(2);
    }

    @Test
    void theInterfaceAndItsMethodsAreChecked() {
        var compilation = compile("", TestCompiler.source("example.CartMessages", """
                package example;

                import be.imgn.gaia.i18n.Messages;

                @Messages(rootLocale = "not a language")
                public sealed interface CartMessages<T> {
                    int count();

                    <U> String generic(U value);

                    String same();

                    String same(int count);

                    @Messages
                    final class Implementation implements CartMessages<String> {
                        public int count() { return 0; }
                        public <U> String generic(U value) { return ""; }
                        public String same() { return ""; }
                        public String same(int count) { return ""; }
                    }
                }
                """));

        assertError(compilation, "An interface of messages must not have type parameters", 6);
        assertError(compilation, "An interface of messages must not be sealed: its implementation is generated", 6);
        assertError(compilation, "Not the language tag of a language, such as en or fr-BE: \"not a language\"", 5);
        assertError(compilation, "A message must return a String, not int", 7);
        assertError(compilation, "A message must not have type parameters", 9);
        assertError(compilation, "Two messages cannot have the same name, which is their key: same", 13);
        assertError(compilation, "@Messages can only annotate interfaces", 16);
        assertThat(compilation).hadErrorCount(7);
    }

    private static Processor processor() {
        return ServiceLoader.load(Processor.class).stream()
                .filter(provider -> provider.type().getName().equals("be.imgn.gaia.processor.MessagesProcessor"))
                .findFirst()
                .orElseThrow()
                .get();
    }

    private static Compilation compile(String rootFile, JavaFileObject... sources) {
        return TestCompiler.javac()
                .withProcessors(processor())
                .withOptions("-Xlint:all,-processing", "-Werror")
                .withResource(StandardLocation.CLASS_OUTPUT, ROOT_FILE, rootFile)
                .compile(sources);
    }

    private static void assertError(Compilation compilation, String message, long line) {
        assertThat(compilation)
                .hadErrorContaining(message)
                .inFile("example/CartMessages.java")
                .onLine(line);
    }
}
