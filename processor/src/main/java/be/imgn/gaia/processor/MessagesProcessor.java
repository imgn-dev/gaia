package be.imgn.gaia.processor;

import be.imgn.gaia.processing.ProcessingContext;
import be.imgn.gaia.processing.Step;
import be.imgn.gaia.processing.StepProcessor;
import java.util.List;

/**
 * Generates, for each interface annotated with {@code @Messages}, its implementation and the {@code MessagesIndex} that
 * creates it, registers the index as a provider of that service, and checks the root file of the interface.
 */
public final class MessagesProcessor extends StepProcessor {

    /** Creates the processor, as javac does. */
    public MessagesProcessor() {}

    @Override
    protected List<Step> steps(ProcessingContext context) {
        return List.of(new MessagesStep(context));
    }
}
