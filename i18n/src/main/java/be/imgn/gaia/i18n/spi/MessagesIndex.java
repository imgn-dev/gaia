package be.imgn.gaia.i18n.spi;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Describes an interface annotated with {@link be.imgn.gaia.i18n.Messages @Messages} and creates its implementation:
 * implemented by the code {@code gaia-processor} generates for that interface, and found by
 * {@link be.imgn.gaia.i18n.I18n#get(Class)} with {@link java.util.ServiceLoader}.
 *
 * <p>Applications do not implement it. For an interface {@code com.example.CartMessages}, the processor generates
 * {@code com.example.$CartMessages$$Messages}, named as gaia-processing names a type generated for another, and
 * registers it as a provider of this service.
 *
 * @since 0.3.0
 */
public interface MessagesIndex {

    /**
     * Returns the interface this index is for.
     *
     * @return the interface
     */
    Class<?> messagesType();

    /**
     * Returns the language the root file of the interface is written in.
     *
     * @return a language tag, such as {@code en}
     */
    String rootLocale();

    /**
     * Returns the name of the files of the interface, without a locale or an extension.
     *
     * @return the name of the root file, without its extension, such as {@code CartMessages}
     */
    String baseName();

    /**
     * Returns the messages of the interface.
     *
     * @return for the key of each message, the names of its arguments in the order of the parameters of its method
     */
    Map<String, List<String>> messages();

    /**
     * Opens a file of the package of the interface, from the module of the interface, which can read every one of its
     * own resources.
     *
     * @param fileName the name of the file, without a path
     * @return a stream to read the file from, or empty if there is no such file
     * @throws IOException if the file cannot be opened
     */
    Optional<InputStream> open(String fileName) throws IOException;

    /**
     * Creates the implementation of the interface.
     *
     * @param bundle what the implementation asks its messages to
     * @return an instance of {@link #messagesType()}
     */
    Object create(MessageBundle bundle);
}
