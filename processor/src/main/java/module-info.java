import be.imgn.gaia.i18n.spi.MessageFileFormat;
import be.imgn.gaia.processor.MessagesProcessor;
import be.imgn.gaia.processor.SubscribeProcessor;
import javax.annotation.processing.Processor;

/**
 * The annotation processors of gaia: the one of {@code gaia-core}, which generates the code that subscribes the
 * {@code @Subscribe} methods of each class, and the one of {@code gaia-i18n}, which generates the implementation of
 * each {@code @Messages} interface. It belongs on the annotation processor path of the code that declares such
 * methods and interfaces, and exports nothing: javac finds the processors as services.
 */
module be.imgn.gaia.processor {
    requires be.imgn.gaia.core;
    requires be.imgn.gaia.i18n;
    requires be.imgn.gaia.processing;

    uses MessageFileFormat;

    provides Processor with
            MessagesProcessor,
            SubscribeProcessor;
}
