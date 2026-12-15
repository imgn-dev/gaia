package be.imgn.gaia.i18n.spi;

import org.jspecify.annotations.Nullable;

/**
 * The messages of an interface, in the locale its {@link be.imgn.gaia.i18n.I18n} has at each call: what the
 * implementation that {@code gaia-processor} generates for the interface asks its messages to.
 *
 * <p>Applications do not implement or call it.
 *
 * @since 0.3.0
 */
public interface MessageBundle {

    /**
     * Formats a message.
     *
     * @param key the key of the message, which is the name of its method
     * @param arguments the arguments of the method, in the order of its parameters
     * @return the message, in the current locale
     * @throws java.util.MissingResourceException if no file has the message
     * @throws IllegalStateException if the pattern of the message is not valid
     * @throws IllegalArgumentException if an argument cannot be formatted as its pattern asks
     */
    String format(String key, @Nullable Object... arguments);
}
