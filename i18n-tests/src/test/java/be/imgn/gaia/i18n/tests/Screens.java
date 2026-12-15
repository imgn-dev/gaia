package be.imgn.gaia.i18n.tests;

import be.imgn.gaia.i18n.Messages;

final class Screens {

    private Screens() {}

    /** Messages of a nested interface, whose files have the name of its class file. */
    @Messages
    interface Login {

        String prompt(String user);
    }
}
