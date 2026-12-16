import be.imgn.gaia.i18n.spi.MessageFileFormat;
import be.imgn.gaia.i18n.spi.MessagesIndex;
import be.imgn.gaia.i18n.tests.$ArgumentMessages$$Messages;
import be.imgn.gaia.i18n.tests.$BrokenMessages$$Messages;
import be.imgn.gaia.i18n.tests.$CartMessages$$Messages;
import be.imgn.gaia.i18n.tests.$MenuMessages$$Messages;
import be.imgn.gaia.i18n.tests.$NotesMessages$$Messages;
import be.imgn.gaia.i18n.tests.$Screens$Login$$Messages;
import be.imgn.gaia.i18n.tests.$SettingsMessages$$Messages;
import be.imgn.gaia.i18n.tests.LinesFormat;
import javax.annotation.processing.Processor;

/*
 * Tests of {@code be.imgn.gaia.i18n} and of the processor of gaia-processor that generates the implementations of
 * its interfaces of messages. Compiled as a module, so they can use exported packages only, like any user.
 *
 * <p>The interfaces of be.imgn.gaia.i18n.tests are compiled through the processor, which generates their indexes.
 * The provides directive lists those indexes, as the register-services goal of gaia-maven-plugin would add them.
 *
 * <p>LinesFormat is a file format added to those gaia-i18n reads.
 *
 * <p>Open, so that JUnit can reach the tests.
 */
open module be.imgn.gaia.i18n.tests {
    requires be.imgn.gaia.core;
    requires be.imgn.gaia.i18n;
    requires be.imgn.gaia.processing.testing;
    requires java.compiler;
    requires org.assertj.core;
    requires org.jspecify;
    requires org.junit.jupiter.api;
    requires org.junit.jupiter.params;

    uses Processor;

    provides MessageFileFormat with
            LinesFormat;
    provides MessagesIndex with
            $ArgumentMessages$$Messages,
            $BrokenMessages$$Messages,
            $CartMessages$$Messages,
            $MenuMessages$$Messages,
            $NotesMessages$$Messages,
            $Screens$Login$$Messages,
            $SettingsMessages$$Messages;
}
