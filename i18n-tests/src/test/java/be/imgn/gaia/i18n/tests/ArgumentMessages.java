package be.imgn.gaia.i18n.tests;

import be.imgn.gaia.i18n.Messages;
import org.jspecify.annotations.Nullable;

/** Messages with arguments of several kinds. */
@Messages
interface ArgumentMessages {

    enum Size {
        BIG,
        SMALL
    }

    String all(String... names);

    String array(int[] numbers);

    String state(boolean enabled, Size size);

    String value(@Nullable Object bundle);
}
