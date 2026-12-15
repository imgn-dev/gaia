package be.imgn.gaia.i18n;

import java.util.Locale;

/**
 * Told when the locale of an {@link I18n} changes, for what must follow it: text already displayed, which does not
 * change on its own.
 *
 * @see I18n#addLocaleChangeListener(LocaleChangeListener)
 * @since 0.3.0
 */
@FunctionalInterface
public interface LocaleChangeListener {

    /**
     * Called after the locale changed, by the thread that changed it. The messages are in the new locale already.
     *
     * @param previous the locale before the change
     * @param current the locale now, which is not {@code previous}
     */
    void localeChanged(Locale previous, Locale current);
}
