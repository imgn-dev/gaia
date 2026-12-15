package be.imgn.gaia.i18n.tests;

import be.imgn.gaia.i18n.Messages;

/** Messages with translations that are not valid. */
@Messages
interface BrokenMessages {

    String text(String name);
}
