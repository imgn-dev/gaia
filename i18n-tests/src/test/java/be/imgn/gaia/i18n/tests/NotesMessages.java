package be.imgn.gaia.i18n.tests;

import be.imgn.gaia.i18n.Messages;

/** Messages with a translation in the format of {@link LinesFormat}. */
@Messages
interface NotesMessages {

    String note(int id);

    String author(String name);
}
