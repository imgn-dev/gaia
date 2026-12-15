package be.imgn.gaia.i18n.tests;

import be.imgn.gaia.core.io.ByteSource;
import be.imgn.gaia.i18n.spi.MessageFileFormat;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** A file format of one message per line, as {@code key = pattern}. */
public final class LinesFormat implements MessageFileFormat {

    /** Creates the format, as the service loader does. */
    public LinesFormat() {}

    @Override
    public String extension() {
        return "lines";
    }

    @Override
    public Map<String, String> read(ByteSource source) throws IOException {
        var patterns = new HashMap<String, String>();
        for (var line :
                source.asCharSource(StandardCharsets.UTF_8).read().lines().toList()) {
            var separator = line.indexOf(" = ");
            if (separator < 0) {
                throw new IOException("Not a message: " + line);
            }
            patterns.put(line.substring(0, separator), line.substring(separator + 3));
        }
        return patterns;
    }
}
