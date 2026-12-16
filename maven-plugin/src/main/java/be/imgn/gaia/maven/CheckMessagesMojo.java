package be.imgn.gaia.maven;

import be.imgn.gaia.i18n.spi.MessageFileFormat;
import be.imgn.gaia.i18n.spi.MessagesIndex;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.jspecify.annotations.Nullable;

/**
 * Checks the translations of the messages of {@code gaia-i18n}: the files of each interface annotated with
 * {@code @Messages}, other than the root file, which the annotation processor checks when it compiles the interface.
 *
 * <p>The goal, bound to {@code process-classes}, finds the interfaces by the implementations the processor generates
 * and lists in {@code META-INF/services}. In the package of each, it reads the files named after the interface and a
 * locale, such as {@code CartMessages_fr.properties}, and fails the build if one of them has:
 *
 * <ul>
 *   <li>a message that is no method of the interface;
 *   <li>a message that is not a valid pattern, or that has a plural form its language does not have;
 *   <li>an argument that is not a parameter of the method, or a plural argument that is not a number;
 *   <li>a name the locale is never read under, such as {@code CartMessages_FR.properties}.
 * </ul>
 *
 * <p>A translation may leave messages out, which are then read from a less specific file: that is not reported, unless
 * {@link #warnOfMissing} asks for warnings.
 *
 * <p>Files in a format added with a {@code MessageFileFormat} are checked when the format is among the dependencies of
 * the project, or of the plugin.
 *
 * @since 0.3.0
 */
@Mojo(
        name = "check-messages",
        defaultPhase = LifecyclePhase.PROCESS_CLASSES,
        requiresDependencyResolution = ResolutionScope.COMPILE,
        threadSafe = true)
public final class CheckMessagesMojo extends AbstractMojo {

    private static final String SERVICE = MessagesIndex.class.getName();

    /** The directory of compiled classes, holding the generated implementations and the files of the messages. */
    @Parameter(defaultValue = "${project.build.outputDirectory}", required = true)
    private @Nullable File classesDirectory;

    /** The class path the interfaces are compiled with, which their implementations are loaded from. */
    @Parameter(defaultValue = "${project.compileClasspathElements}", required = true, readonly = true)
    private List<String> classpathElements = new ArrayList<>();

    /**
     * Whether to warn of the messages a translation does not have, and that are read from the root file in its locale.
     */
    @Parameter(property = "gaia.checkMessages.warnOfMissing", defaultValue = "false")
    private boolean warnOfMissing;

    /** Whether to skip the goal. */
    @Parameter(property = "gaia.checkMessages.skip", defaultValue = "false")
    private boolean skip;

    /** Creates the goal. Maven calls it. */
    public CheckMessagesMojo() {}

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("Skipping the check of the messages");
            return;
        }
        if (classesDirectory == null) {
            throw new MojoExecutionException("The classesDirectory parameter is missing");
        }
        var classes = classesDirectory.toPath();
        if (!Files.isRegularFile(classes.resolve(ProviderFiles.DIRECTORY).resolve(SERVICE))) {
            getLog().debug("No interface of messages in " + classes);
            return;
        }
        int errors;
        try {
            errors = check(classes);
        } catch (IOException | ReflectiveOperationException | LinkageError e) {
            throw new MojoExecutionException("Could not check the messages in " + classes, e);
        }
        if (errors > 0) {
            throw new MojoFailureException(
                    errors + (errors == 1 ? " error" : " errors") + " in the translations of the messages");
        }
    }

    /** Checks the translations of every interface, logs what is wrong, and returns the number of errors. */
    private int check(Path classes) throws IOException, ReflectiveOperationException, MojoExecutionException {
        var urls = new ArrayList<URL>();
        for (var element : classpathElements) {
            urls.add(Path.of(element).toUri().toURL());
        }
        var errors = 0;
        // Under the class loader of the plugin, so that the implementations are indexes as this class knows them.
        try (var loader = new URLClassLoader(urls.toArray(URL[]::new), MessagesIndex.class.getClassLoader())) {
            var formats = new ArrayList<MessageFileFormat>();
            formats.add(MessageFileFormat.properties());
            ServiceLoader.load(MessageFileFormat.class, loader).forEach(formats::add);
            for (var provider : ProviderFiles.read(classes, List.of(SERVICE)).getOrDefault(SERVICE, List.of())) {
                var index = (MessagesIndex)
                        loader.loadClass(provider).getConstructor().newInstance();
                var problems = MessageFiles.check(index, classes, formats, warnOfMissing);
                for (var problem : problems) {
                    if (problem.error()) {
                        errors++;
                        getLog().error(problem.toString());
                    } else {
                        getLog().warn(problem.toString());
                    }
                }
                getLog().debug("Checked the translations of "
                        + index.messagesType().getName());
            }
        }
        return errors;
    }
}
