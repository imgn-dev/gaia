package be.imgn.gaia.i18n.spi;

import be.imgn.gaia.core.io.ByteSource;
import java.io.IOException;
import java.util.Map;

/**
 * A format of the files the messages are read from. Properties files are read without one; a provider of this service,
 * found with {@link java.util.ServiceLoader}, adds a format, whose files stand in for properties files under the same
 * name: {@code CartMessages_fr.toml} for {@code CartMessages_fr.properties}. Where both exist, the properties file is
 * the one read.
 *
 * <p>A format only says how a file is read. Where the files are, and which one a locale reads, does not depend on it.
 *
 * <p>A provider must be on the annotation processor path too when {@code gaia-processor} compiles an interface whose
 * root file is in its format, for the processor to check that file.
 *
 * <p>Implementations must be safe for use by several threads.
 *
 * @since 0.3.0
 */
public interface MessageFileFormat {

    /**
     * Returns the format of properties files, which needs no provider: files read as
     * {@link java.util.PropertyResourceBundle} reads them, in UTF-8, or in ISO-8859-1 if they are not valid UTF-8.
     *
     * @return the format of {@code .properties} files
     */
    static MessageFileFormat properties() {
        return PropertiesFormat.INSTANCE;
    }

    /**
     * Returns the extension of the files in this format.
     *
     * @return the extension, without its dot, such as {@code toml}
     */
    String extension();

    /**
     * Reads a file.
     *
     * @param source the content of the file, which can be read several times
     * @return the pattern of each message, by its key
     * @throws IOException if the file cannot be read, or is not in this format
     */
    Map<String, String> read(ByteSource source) throws IOException;
}
