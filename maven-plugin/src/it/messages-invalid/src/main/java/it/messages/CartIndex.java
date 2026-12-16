package it.messages;

import be.imgn.gaia.i18n.spi.MessageBundle;
import be.imgn.gaia.i18n.spi.MessagesIndex;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Written as gaia-processor generates the index of CartMessages, which this project does not run. */
public final class CartIndex implements MessagesIndex {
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
        return Map.of("title", List.of(), "itemCount", List.of("count"));
    }

    @Override
    public Optional<InputStream> open(String fileName) {
        return Optional.ofNullable(CartMessages.class.getResourceAsStream(fileName));
    }

    @Override
    public Object create(MessageBundle bundle) {
        return new CartMessages() {
            @Override
            public String title() {
                return bundle.format("title");
            }

            @Override
            public String itemCount(int count) {
                return bundle.format("itemCount", count);
            }
        };
    }
}
