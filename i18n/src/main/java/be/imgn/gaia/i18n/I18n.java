package be.imgn.gaia.i18n;

import static java.util.Objects.requireNonNull;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Messages in a locale that can change: the objects it gives keep answering in its current locale.
 *
 * <pre>{@code
 * I18n i18n = I18n.create(Locale.ENGLISH);
 * CartMessages messages = i18n.get(CartMessages.class);
 *
 * messages.itemCount(3);          // "You have 3 items."
 * i18n.setLocale(Locale.FRENCH);
 * messages.itemCount(3);          // "Vous avez 3 articles."
 * }</pre>
 *
 * <p>{@code CartMessages} is an interface annotated with {@link Messages @Messages}, which describes where its messages
 * are written. The object {@link #get(Class)} returns can be kept for as long as the {@code I18n}: it reads the locale
 * at each call, so one message is never in two languages.
 *
 * <p>Each {@code I18n} has its own locale: parts of an application that are in different languages each have their own.
 * A {@link LocaleChangeListener} is told of the changes, to update text that is displayed already.
 *
 * <h2>Which file a message is read from</h2>
 *
 * <p>For a locale, the files are those a resource bundle would read, from the most specific to the root file: for
 * {@code fr-BE}, {@code CartMessages_fr_BE}, {@code CartMessages_fr}, then {@code CartMessages}. A message is read from
 * the first of them that has it. Unlike a resource bundle, the files of the default locale of the JVM are not read in
 * between.
 *
 * <p>Arguments are formatted for the locale of the {@code I18n}, and plural forms are those of the language of the file
 * the message is read from: a message that is only in an English root file keeps the plural forms of English in every
 * locale.
 *
 * <p>Instances are safe for use by several threads.
 *
 * @since 0.3.0
 */
public final class I18n {

    private final ConcurrentHashMap<Class<?>, Object> messages = new ConcurrentHashMap<>();
    private final List<LocaleChangeListener> listeners = new CopyOnWriteArrayList<>();
    private volatile Locale locale;

    private I18n(Locale locale) {
        this.locale = locale;
    }

    /**
     * Creates an {@code I18n}.
     *
     * @param locale its locale
     * @return a new instance
     */
    public static I18n create(Locale locale) {
        return new I18n(requireNonNull(locale, "locale"));
    }

    /**
     * Returns the locale the messages are in.
     *
     * @return the current locale
     */
    public Locale locale() {
        return locale;
    }

    /**
     * Changes the locale the messages are in, then tells the listeners, in the order they were added. Nothing happens
     * if the locale is the current one already.
     *
     * @param locale the new locale
     */
    public void setLocale(Locale locale) {
        requireNonNull(locale, "locale");
        Locale previous;
        synchronized (this) {
            previous = this.locale;
            this.locale = locale;
        }
        if (!previous.equals(locale)) {
            for (var listener : listeners) {
                listener.localeChanged(previous, locale);
            }
        }
    }

    /**
     * Returns the messages of an interface, in the locale this {@code I18n} has when each of them is asked for.
     *
     * @param type an interface annotated with {@link Messages @Messages}
     * @param <T> the interface
     * @return its implementation, the same at each call
     * @throws IllegalArgumentException if no implementation of the interface is found: {@code gaia-processor} generates
     *     it when it compiles the interface, and registers it for {@link java.util.ServiceLoader}
     */
    public <T> T get(Class<T> type) {
        requireNonNull(type, "type");
        return type.cast(messages.computeIfAbsent(type, this::implement));
    }

    private Object implement(Class<?> type) {
        var source = MessageSource.of(type);
        return source.index()
                .create((key, arguments) -> source.in(locale).message(key).format(arguments));
    }

    /**
     * Adds a listener of the changes of the locale.
     *
     * @param listener the listener; added twice, it is told twice
     */
    public void addLocaleChangeListener(LocaleChangeListener listener) {
        listeners.add(requireNonNull(listener, "listener"));
    }

    /**
     * Removes a listener of the changes of the locale. Nothing happens if it was not added.
     *
     * @param listener the listener; added twice, it is removed once
     */
    public void removeLocaleChangeListener(LocaleChangeListener listener) {
        listeners.remove(requireNonNull(listener, "listener"));
    }
}
