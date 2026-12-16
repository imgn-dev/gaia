package be.imgn.gaia.maven;

import be.imgn.gaia.core.io.ByteSource;
import be.imgn.gaia.i18n.MessagePattern;
import be.imgn.gaia.i18n.MessagePatternException;
import be.imgn.gaia.i18n.spi.MessageFileFormat;
import be.imgn.gaia.i18n.spi.MessagesIndex;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IllformedLocaleException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.TreeMap;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * Checks the files of an interface of messages other than its root file, which the annotation processor checks: the
 * translations, which nothing reads before the application runs.
 */
final class MessageFiles {

    // What gives the locales a resource bundle reads for a locale, and the names of their files.
    private static final ResourceBundle.Control NAMING =
            ResourceBundle.Control.getControl(ResourceBundle.Control.FORMAT_DEFAULT);
    private static final int SCRIPT_LENGTH = 4;
    private static final int MAX_LANGUAGE_LENGTH = 3;

    private final MessagesIndex index;
    private final List<MessageFileFormat> formats;
    private final Map<String, Method> methods = new HashMap<>();
    private final List<Problem> problems = new ArrayList<>();

    private MessageFiles(MessagesIndex index, List<MessageFileFormat> formats) {
        this.index = index;
        this.formats = formats;
        for (var method : index.messagesType().getMethods()) {
            if (Modifier.isAbstract(method.getModifiers())) {
                methods.put(method.getName(), method);
            }
        }
    }

    /**
     * Checks the translations of an interface.
     *
     * @param index the index generated for the interface
     * @param classes the directory of compiled classes, where the files are
     * @param formats the formats of the files
     * @param warnOfMissing whether to warn of the messages a translation leaves to the root file
     * @return what is wrong, in the order of the names of the files
     */
    static List<Problem> check(
            MessagesIndex index, Path classes, List<MessageFileFormat> formats, boolean warnOfMissing)
            throws IOException {
        var files = new MessageFiles(index, formats);
        var translations =
                files.read(classes.resolve(index.messagesType().getPackageName().replace('.', '/')));
        if (warnOfMissing) {
            files.warnOfMissing(translations);
        }
        return List.copyOf(files.problems);
    }

    /** Reads and checks the translations in the directory of the package, and returns them by their locales. */
    private Map<Locale, Translation> read(Path directory) throws IOException {
        var translations = new HashMap<Locale, Translation>();
        if (!Files.isDirectory(directory)) {
            return translations;
        }
        List<Path> files;
        try (var list = Files.list(directory)) {
            files = list.sorted().toList();
        }
        var prefix = index.baseName() + "_";
        // In the order the formats are tried in, so that the file that is read is the one checked.
        for (var format : formats) {
            var suffix = "." + format.extension();
            for (var file : files) {
                var name = file.getFileName().toString();
                if (!name.startsWith(prefix) || !name.endsWith(suffix)) {
                    continue;
                }
                var locale = locale(name.substring(prefix.length(), name.length() - suffix.length()));
                if (locale == null) {
                    continue;
                }
                var expected = NAMING.toBundleName(index.baseName(), locale) + suffix;
                if (!name.equals(expected)) {
                    problems.add(new Problem(true, name, "is never read: the file of that locale is " + expected));
                } else if (!translations.containsKey(locale)) {
                    var patterns = new TreeMap<>(format.read(ByteSource.of(file)));
                    translations.put(locale, new Translation(name, locale, patterns));
                    patterns.forEach((key, pattern) -> checkMessage(name, locale, key, pattern));
                }
            }
        }
        return translations;
    }

    /**
     * Returns the locale that the end of a file name stands for, as in {@code fr_BE}, or null if it is not one: the
     * file is then not a translation, but a file whose name starts as those of the interface do.
     */
    private static @Nullable Locale locale(String name) {
        var parts = new ArrayList<>(List.of(name.split("_", -1)));
        // Language codes have two or three letters: a longer word is part of the name of another file.
        if (parts.getFirst().length() < 2 || parts.getFirst().length() > MAX_LANGUAGE_LENGTH) {
            return null;
        }
        try {
            var builder = new Locale.Builder().setLanguage(parts.removeFirst());
            if (!parts.isEmpty() && parts.getFirst().length() == SCRIPT_LENGTH) {
                builder.setScript(parts.removeFirst());
            }
            if (!parts.isEmpty()) {
                builder.setRegion(parts.removeFirst());
            }
            if (!parts.isEmpty()) {
                builder.setVariant(String.join("_", parts));
            }
            var locale = builder.build();
            return locale.getLanguage().isEmpty() ? null : locale;
        } catch (IllformedLocaleException e) {
            return null;
        }
    }

    private void checkMessage(String file, Locale locale, String key, String text) {
        var names = index.messages().get(key);
        if (names == null) {
            error(
                    file,
                    "the message " + key + " is no method of "
                            + index.messagesType().getSimpleName());
            return;
        }
        MessagePattern pattern;
        try {
            pattern = MessagePattern.parse(text);
            pattern.checkPluralForms(locale);
        } catch (MessagePatternException e) {
            error(file, "the message " + key + " is not valid: " + e.getMessage());
            return;
        }
        for (var name : pattern.argumentNames()) {
            var position = names.indexOf(name);
            if (position < 0) {
                error(
                        file,
                        "the message " + key + " has an argument {" + name + "}, which is not a parameter of the"
                                + " method: its parameters are " + String.join(", ", names));
            } else if (pattern.pluralArgumentNames().contains(name) && !isNumber(key, position)) {
                error(file, "the message " + key + " chooses a plural form by " + name + ", which is not a number");
            }
        }
    }

    private boolean isNumber(String key, int position) {
        var method = methods.get(key);
        if (method == null || position >= method.getParameterCount()) {
            // An index that does not match its interface: not something a translation can be blamed for.
            return true;
        }
        var type = method.getParameterTypes()[position];
        return type.isPrimitive() ? type != boolean.class && type != char.class : Number.class.isAssignableFrom(type);
    }

    private void error(String file, String message) {
        problems.add(new Problem(true, file, message));
    }

    /**
     * Warns of the messages that a translation does not have, and that no file of a less specific locale has before the
     * root file.
     */
    private void warnOfMissing(Map<Locale, Translation> translations) {
        var sorted = new TreeMap<String, Translation>();
        translations.values().forEach(translation -> sorted.put(translation.file(), translation));
        for (var translation : sorted.values()) {
            var missing = new TreeSet<>(index.messages().keySet());
            for (var candidate : NAMING.getCandidateLocales(index.baseName(), translation.locale())) {
                var read = translations.get(candidate);
                if (read != null) {
                    missing.removeAll(read.patterns().keySet());
                }
            }
            if (!missing.isEmpty()) {
                problems.add(new Problem(
                        false,
                        translation.file(),
                        "has no translation of " + String.join(", ", missing) + ", read from the root file"));
            }
        }
    }

    /**
     * Something wrong in a file.
     *
     * @param error whether it is an error, and not a warning
     * @param file the name of the file
     * @param message what is wrong
     */
    record Problem(boolean error, String file, String message) {

        @Override
        public String toString() {
            return file + ": " + message;
        }
    }

    /** A translation: a file, the locale it is for, and its patterns by their keys. */
    private record Translation(String file, Locale locale, Map<String, String> patterns) {}
}
