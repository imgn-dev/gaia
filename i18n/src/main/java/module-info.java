import be.imgn.gaia.i18n.spi.MessageFileFormat;
import be.imgn.gaia.i18n.spi.MessagesIndex;

/**
 * Messages declared as the methods of an interface and written in properties files, one per language. See
 * {@link be.imgn.gaia.i18n.I18n}.
 */
module be.imgn.gaia.i18n {
    requires transitive be.imgn.gaia.core;
    requires transitive org.jspecify;

    exports be.imgn.gaia.i18n;
    exports be.imgn.gaia.i18n.spi;

    uses MessageFileFormat;
    uses MessagesIndex;
}
