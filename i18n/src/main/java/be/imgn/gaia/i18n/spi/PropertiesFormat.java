package be.imgn.gaia.i18n.spi;

import be.imgn.gaia.core.io.ByteSource;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.PropertyResourceBundle;

/** Reads properties files as the resource bundles of the JDK do. */
final class PropertiesFormat implements MessageFileFormat {

    static final PropertiesFormat INSTANCE = new PropertiesFormat();

    private PropertiesFormat() {}

    @Override
    public String extension() {
        return "properties";
    }

    @Override
    public Map<String, String> read(ByteSource source) throws IOException {
        PropertyResourceBundle bundle;
        try (var reader = source.openReader()) {
            bundle = new PropertyResourceBundle(reader.asInputStream());
        }
        var patterns = new HashMap<String, String>();
        for (var key : bundle.keySet()) {
            patterns.put(key, bundle.getString(key));
        }
        return Map.copyOf(patterns);
    }
}
