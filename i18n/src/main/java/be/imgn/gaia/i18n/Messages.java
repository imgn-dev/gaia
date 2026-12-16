package be.imgn.gaia.i18n;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an interface whose methods are messages: {@code gaia-processor} generates its implementation, which
 * {@link I18n#get(Class)} returns.
 *
 * <pre>{@code
 * @Messages
 * public interface CartMessages {
 *     String itemCount(int count);
 * }
 * }</pre>
 *
 * <p>Each abstract method is a message. Its name is the key of the message, its parameters are the arguments of the
 * {@linkplain MessagePattern pattern}, by their names, and it returns a {@code String}. Default and static methods are
 * left alone.
 *
 * <p>The patterns are in files in the package of the interface, named after it as resource bundles are: for
 * {@code com.example.CartMessages}, the root file {@code com/example/CartMessages.properties}, then
 * {@code CartMessages_fr.properties}, {@code CartMessages_fr_BE.properties} and so on. A nested interface has the name
 * of its class file, such as {@code Outer$Inner.properties}. {@link #baseName()} gives the files another name.
 *
 * <p>The root file is required, and the processor checks it when it compiles the interface: every method must have its
 * message there, every message its method, and every pattern must use the parameters of its method, all of them and by
 * their names. The other files may leave messages out, which are then read from a less specific file, down to the root
 * one.
 *
 * @see I18n
 * @since 0.3.0
 */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.TYPE)
public @interface Messages {

    /**
     * The language the root file is written in, as a language tag such as {@code en} or {@code fr-BE}. The plural forms
     * of its messages are those of that language, whatever the locale they are asked in.
     *
     * @return the language tag of the root file
     */
    String rootLocale() default "en";

    /**
     * The name of the files, without a locale or an extension, in place of the name of the interface: with
     * {@code cart}, the root file is {@code cart.properties} and the French one {@code cart_fr.properties}. The files
     * stay in the package of the interface: the name has no path.
     *
     * @return the name of the root file without its extension, or an empty text for the name of the interface
     */
    String baseName() default "";
}
