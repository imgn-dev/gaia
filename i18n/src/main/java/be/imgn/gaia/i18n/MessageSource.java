package be.imgn.gaia.i18n;

import be.imgn.gaia.core.io.ByteSource;
import be.imgn.gaia.i18n.spi.MessageFileFormat;
import be.imgn.gaia.i18n.spi.MessagesIndex;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.ServiceLoader;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The files of an interface of messages, read once each, whatever the number of {@link I18n} that use the interface.
 */
final class MessageSource {

    // Kept by the class of the interface, and so for as long as the class is loaded, no longer.
    private static final ClassValue<MessageSource> SOURCES = new ClassValue<>() {
        @Override
        protected MessageSource computeValue(Class<?> type) {
            return new MessageSource(type);
        }
    };

    // What gives the locales a resource bundle reads for a locale, and the names of their files.
    private static final ResourceBundle.Control NAMING =
            ResourceBundle.Control.getControl(ResourceBundle.Control.FORMAT_DEFAULT);

    private final MessagesIndex index;
    private final Map<String, List<String>> parameters;
    private final Locale rootLanguage;
    private final String baseName;
    private final List<MessageFileFormat> formats;
    private final ConcurrentHashMap<Locale, MessageFile> files = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Locale, Localized> localized = new ConcurrentHashMap<>();

    private MessageSource(Class<?> type) {
        this.index = find(MessagesIndex.class, type).stream()
                .filter(candidate -> candidate.messagesType() == type)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No implementation of " + type.getName()
                        + " is found. gaia-processor generates it when it compiles an interface annotated with"
                        + " @Messages, and lists it in META-INF/services; a named module must also provide it as a "
                        + MessagesIndex.class.getName() + ", which gaia-maven-plugin adds to its descriptor"));
        this.parameters = index.messages();
        this.rootLanguage = Locale.forLanguageTag(index.rootLocale());
        var name = type.getName();
        this.baseName = name.substring(name.lastIndexOf('.') + 1);
        var all = new ArrayList<MessageFileFormat>();
        all.add(MessageFileFormat.properties());
        all.addAll(find(MessageFileFormat.class, type));
        this.formats = List.copyOf(all);
    }

    /**
     * Returns the source of an interface.
     *
     * @throws IllegalArgumentException if the interface has no implementation
     */
    static MessageSource of(Class<?> type) {
        return SOURCES.get(type);
    }

    /**
     * Returns the providers of a service that the interface can see: those of its module layer if it is in a named
     * module, of its class loader otherwise.
     */
    private static <S> List<S> find(Class<S> service, Class<?> type) {
        var layer = type.getModule().getLayer();
        var loader = type.getModule().isNamed() && layer != null
                ? ServiceLoader.load(layer, service)
                : ServiceLoader.load(service, type.getClassLoader());
        var providers = new ArrayList<S>();
        loader.forEach(providers::add);
        return providers;
    }

    MessagesIndex index() {
        return index;
    }

    /** Returns the messages in a locale. */
    Localized in(Locale locale) {
        return localized.computeIfAbsent(locale, Localized::new);
    }

    /** Returns the file of a locale a resource bundle reads, which has no message if there is no such file. */
    private MessageFile file(Locale candidate) {
        return files.computeIfAbsent(candidate, this::read);
    }

    private MessageFile read(Locale candidate) {
        var language = candidate.equals(Locale.ROOT) ? rootLanguage : candidate;
        var name = NAMING.toBundleName(baseName, candidate);
        for (var format : formats) {
            var fileName = name + "." + format.extension();
            try {
                var opened = index.open(fileName);
                if (opened.isPresent()) {
                    try (var in = opened.get()) {
                        return new MessageFile(fileName, language, format.read(ByteSource.wrap(in.readAllBytes())));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(
                        "Cannot read " + fileName + " of "
                                + index.messagesType().getName(),
                        e);
            }
        }
        return new MessageFile(name, language, Map.of());
    }

    /**
     * A file of messages.
     *
     * @param name the name of the file
     * @param language the locale its text is written in
     * @param patterns the pattern of each message, by its key
     */
    private record MessageFile(String name, Locale language, Map<String, String> patterns) {}

    /** The messages in a locale, each made ready when it is first asked for. */
    final class Localized {

        private final Locale locale;
        private final List<MessageFile> chain;
        private final ConcurrentHashMap<String, CompiledMessage> compiled = new ConcurrentHashMap<>();

        private Localized(Locale locale) {
            this.locale = locale;
            this.chain = NAMING.getCandidateLocales(baseName, locale).stream()
                    .map(MessageSource.this::file)
                    .toList();
        }

        /**
         * Returns a message.
         *
         * @throws MissingResourceException if no file has the message
         * @throws IllegalStateException if the pattern of the message is not valid
         */
        CompiledMessage message(String key) {
            return compiled.computeIfAbsent(key, this::compile);
        }

        private CompiledMessage compile(String key) {
            var names = parameters.get(key);
            for (var file : chain) {
                var pattern = file.patterns().get(key);
                if (pattern != null && names != null) {
                    try {
                        return MessagePattern.parse(pattern).compile(names, file.language(), locale);
                    } catch (MessagePatternException e) {
                        throw new IllegalStateException(
                                "The message " + key + " of " + file.name() + " is not valid: " + e.getMessage(), e);
                    }
                }
            }
            throw new MissingResourceException(
                    "No file of " + index.messagesType().getName() + " has the message " + key + " for the locale "
                            + locale.toLanguageTag(),
                    index.messagesType().getName(),
                    key);
        }
    }
}
