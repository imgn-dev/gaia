package be.imgn.gaia.i18n.tests;

import be.imgn.gaia.i18n.Messages;

/** Messages whose files have a name of their own. */
@Messages(baseName = "settings")
interface SettingsMessages {

    String volume(int level);
}
