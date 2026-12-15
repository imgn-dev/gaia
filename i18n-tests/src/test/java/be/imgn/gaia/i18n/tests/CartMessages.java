package be.imgn.gaia.i18n.tests;

import be.imgn.gaia.i18n.Messages;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;

/** Messages in English, French, French of Belgium and Ukrainian. */
@Messages
public interface CartMessages {

    String title();

    String itemCount(int count);

    String greeting(String name, LocalDate since);

    String total(BigDecimal amount);

    /** A message no translation has. */
    String gifts(long count);

    default String shout() {
        return title().toUpperCase(Locale.ROOT);
    }
}
