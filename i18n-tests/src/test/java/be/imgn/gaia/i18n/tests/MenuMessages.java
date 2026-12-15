package be.imgn.gaia.i18n.tests;

import be.imgn.gaia.i18n.Messages;

/** Messages whose root file is in French. */
@Messages(rootLocale = "fr")
interface MenuMessages {

    String dishes(int count);
}
