package be.imgn.gaia.processor;

import be.imgn.gaia.core.io.ByteSource;
import be.imgn.gaia.i18n.MessagePattern;
import be.imgn.gaia.i18n.MessagePatternException;
import be.imgn.gaia.i18n.spi.MessageFileFormat;
import be.imgn.gaia.processing.AnnotatedElements;
import be.imgn.gaia.processing.MoreElements;
import be.imgn.gaia.processing.MoreTypes;
import be.imgn.gaia.processing.ProcessingContext;
import be.imgn.gaia.processing.Step;
import be.imgn.gaia.processing.source.Annotation;
import be.imgn.gaia.processing.source.ClassName;
import be.imgn.gaia.processing.source.CodeBlock;
import be.imgn.gaia.processing.source.Field;
import be.imgn.gaia.processing.source.JavaFile;
import be.imgn.gaia.processing.source.Method;
import be.imgn.gaia.processing.source.ParameterizedTypeName;
import be.imgn.gaia.processing.source.Type;
import be.imgn.gaia.processing.source.TypeName;
import be.imgn.gaia.processing.source.WildcardTypeName;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.NoSuchFileException;
import java.util.ArrayList;
import java.util.IllformedLocaleException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.tools.StandardLocation;
import org.jspecify.annotations.Nullable;

/**
 * Checks each interface annotated with {@code @Messages} against its root file, and generates its implementation and
 * the index that creates it.
 */
final class MessagesStep implements Step {

    private static final String MESSAGES = "be.imgn.gaia.i18n.Messages";
    private static final ClassName MESSAGES_INDEX = ClassName.of("be.imgn.gaia.i18n.spi", "MessagesIndex");
    private static final ClassName MESSAGE_BUNDLE = ClassName.of("be.imgn.gaia.i18n.spi", "MessageBundle");
    private static final TypeName STRING = ClassName.of(String.class);
    private static final TypeName MESSAGES_TYPE = ParameterizedTypeName.of(
            ClassName.of(Map.class), STRING, ParameterizedTypeName.of(ClassName.of(List.class), STRING));

    private final ProcessingContext context;
    private final List<MessageFileFormat> formats;

    MessagesStep(ProcessingContext context) {
        this.context = context;
        // gaia-maven-plugin adds the provides directives to module-info.class after compilation.
        context.services().skipModuleCheck(MESSAGES_INDEX);
        var all = new ArrayList<MessageFileFormat>();
        all.add(MessageFileFormat.properties());
        // The formats on the annotation processor path, where this class is.
        ServiceLoader.load(MessageFileFormat.class, MessagesStep.class.getClassLoader())
                .forEach(all::add);
        this.formats = List.copyOf(all);
    }

    @Override
    public Set<String> annotations() {
        return Set.of(MESSAGES);
    }

    @Override
    public Set<? extends Element> process(AnnotatedElements elements) {
        context.forEach(ElementFilter.typesIn(elements.annotatedWith(MESSAGES)), this::generate);
        return Set.of();
    }

    private void generate(TypeElement type) {
        var errors = context.diagnostics().errorCount();
        var report = context.diagnostics().on(type);
        if (type.getKind() != ElementKind.INTERFACE) {
            report.error("@Messages can only annotate interfaces");
            return;
        }
        var packageName = MoreElements.packageOf(type).getQualifiedName().toString();
        if (!type.getTypeParameters().isEmpty()) {
            report.error("An interface of messages must not have type parameters");
        }
        if (type.getModifiers().contains(Modifier.SEALED)) {
            report.error("An interface of messages must not be sealed: its implementation is generated");
        }
        if (!MoreElements.isAccessible(type, packageName)) {
            report.error("An interface of messages must be accessible from its package, where its implementation is"
                    + " generated");
        }
        var rootLocale = rootLocale(type);
        var baseName = baseName(type);
        var methods = methods(type);
        if (context.diagnostics().errorCount() == errors) {
            checkRootFile(type, packageName, baseName, methods, rootLocale.orElseThrow());
        }
        if (context.diagnostics().errorCount() == errors) {
            write(type, packageName, methods);
        }
    }

    private void write(TypeElement type, String packageName, Map<String, ExecutableElement> methods) {
        var name = ClassName.of(type).generatedName("Messages");
        if (context.sources().isAvailable(name)) {
            context.sources()
                    .write(
                            JavaFile.newBuilder(packageName, index(name, type, methods))
                                    .build(),
                            type);
            context.services().add(MESSAGES_INDEX, name, type);
        } else {
            context.diagnostics().on(type).error("Cannot generate " + name + ": a type has that name already");
        }
    }

    /** Returns the language of the root file, as its tag, or empty after reporting that it is not one. */
    private Optional<String> rootLocale(TypeElement type) {
        var tag = context.annotation(type, MESSAGES).orElseThrow().string("rootLocale");
        try {
            if (!new Locale.Builder().setLanguageTag(tag).build().getLanguage().isEmpty()) {
                return Optional.of(tag);
            }
        } catch (IllformedLocaleException e) {
            // Reported below, as a tag without a language is.
        }
        context.diagnostics()
                .on(type)
                .annotation(MESSAGES)
                .attribute("rootLocale")
                .error("Not the language tag of a language, such as en or fr-BE: \"" + tag + "\"");
        return Optional.empty();
    }

    /** Returns the methods that are messages, by their keys, after reporting those that cannot be. */
    private Map<String, ExecutableElement> methods(TypeElement type) {
        var methods = new LinkedHashMap<String, ExecutableElement>();
        for (var method : context.abstractMethods(type)) {
            var report = context.diagnostics().on(reported(type, method));
            var key = method.getSimpleName().toString();
            var where = type.equals(method.getEnclosingElement()) ? "" : " (" + method + ")";
            if (!context.isSameType(method.getReturnType(), context.type(String.class))) {
                report.error("A message must return a String, not " + method.getReturnType() + where);
            }
            if (!method.getTypeParameters().isEmpty()) {
                report.error("A message must not have type parameters" + where);
            }
            if (methods.putIfAbsent(key, method) != null) {
                report.error("Two messages cannot have the same name, which is their key: " + key);
            }
        }
        return methods;
    }

    /** Returns where to report a problem of a method: the method, or the interface that inherits it. */
    private static Element reported(TypeElement type, ExecutableElement method) {
        return type.equals(method.getEnclosingElement()) ? method : type;
    }

    /**
     * Returns the name of the files of an interface, without a locale or an extension: the one its annotation gives,
     * after reporting it if it cannot be a file name, or else the name of the class file of the interface.
     */
    private String baseName(TypeElement type) {
        var baseName = context.annotation(type, MESSAGES).orElseThrow().string("baseName");
        if (baseName.isEmpty()) {
            var binaryName = context.elements().getBinaryName(type).toString();
            return binaryName.substring(binaryName.lastIndexOf('.') + 1);
        }
        if (baseName.isBlank() || baseName.contains("/") || baseName.contains("\\")) {
            context.diagnostics()
                    .on(type)
                    .annotation(MESSAGES)
                    .attribute("baseName")
                    .error("Not the name of a file in the package of the interface, without a path, a locale or an"
                            + " extension: \"" + baseName + "\"");
        }
        return baseName;
    }

    private void checkRootFile(
            TypeElement type,
            String packageName,
            String baseName,
            Map<String, ExecutableElement> methods,
            String rootLocale) {
        var report = context.diagnostics().on(type);
        for (var format : formats) {
            var fileName = baseName + "." + format.extension();
            Map<String, String> patterns;
            try (var in = open(packageName, fileName)) {
                patterns = format.read(ByteSource.wrap(in.readAllBytes()));
            } catch (IOException e) {
                if (e instanceof FileNotFoundException || e instanceof NoSuchFileException) {
                    continue;
                }
                report.error("Cannot read the root file " + fileName + ": " + e.getMessage());
                return;
            }
            for (var entry : methods.entrySet()) {
                checkMessage(type, entry.getValue(), fileName, patterns.get(entry.getKey()), rootLocale);
            }
            var unused = new TreeSet<>(patterns.keySet());
            unused.removeAll(methods.keySet());
            if (!unused.isEmpty()) {
                report.error(fileName + " has messages that are no method of " + type.getSimpleName() + ": "
                        + String.join(", ", unused));
            }
            return;
        }
        report.error("Cannot find the root file of the messages, " + baseName + "."
                + formats.stream()
                        .map(MessageFileFormat::extension)
                        .collect(Collectors.joining(" or " + baseName + "."))
                + ", in the class output, in "
                + (packageName.isEmpty() ? "the unnamed package" : "package " + packageName)
                + ": it belongs with the resources of the interface, which a build copies there before it compiles");
    }

    private InputStream open(String packageName, String fileName) throws IOException {
        return context.filer()
                .getResource(StandardLocation.CLASS_OUTPUT, packageName, fileName)
                .openInputStream();
    }

    private void checkMessage(
            TypeElement type, ExecutableElement method, String fileName, @Nullable String text, String rootLocale) {
        var key = method.getSimpleName().toString();
        var report = context.diagnostics().on(reported(type, method));
        if (text == null) {
            report.error(fileName + " has no message " + key);
            return;
        }
        MessagePattern pattern;
        try {
            pattern = MessagePattern.parse(text);
            pattern.checkPluralForms(Locale.forLanguageTag(rootLocale));
        } catch (MessagePatternException e) {
            report.error("The message " + key + " of " + fileName + " is not valid: " + e.getMessage());
            return;
        }
        var parameters = new LinkedHashMap<String, VariableElement>();
        for (var parameter : method.getParameters()) {
            parameters.put(parameter.getSimpleName().toString(), parameter);
        }
        for (var name : pattern.argumentNames()) {
            if (!parameters.containsKey(name)) {
                report.error("The message " + key + " of " + fileName + " has an argument {" + name
                        + "}, which is not a parameter of the method");
            }
        }
        parameters.forEach((name, parameter) -> {
            var parameterReport = type.equals(method.getEnclosingElement())
                    ? context.diagnostics().on(parameter)
                    : report;
            if (!pattern.argumentNames().contains(name)) {
                parameterReport.error("The message " + key + " of " + fileName + " does not use the parameter " + name);
            } else if (pattern.pluralArgumentNames().contains(name) && !isNumber(parameter.asType())) {
                parameterReport.error("The message " + key + " of " + fileName + " chooses a plural form by " + name
                        + ", which must be a number, not " + parameter.asType());
            }
        });
    }

    private boolean isNumber(TypeMirror type) {
        var kind = type.getKind();
        if (kind.isPrimitive()) {
            return kind != TypeKind.BOOLEAN && kind != TypeKind.CHAR;
        }
        return context.isSubtype(type, Number.class);
    }

    /** Returns the constant that has the names of the arguments of each message, by its key. */
    private static Field messages(Map<String, ExecutableElement> methods) {
        var entries = CodeBlock.newBuilder();
        var first = true;
        for (var entry : methods.entrySet()) {
            var names = entry.getValue().getParameters().stream()
                    .map(parameter ->
                            CodeBlock.of("$S", parameter.getSimpleName().toString()))
                    .collect(CodeBlock.joining(", "));
            entries.add(first ? "\n" : ",\n")
                    .add("$T.entry($S, $T.of($L))", Map.class, entry.getKey(), List.class, names);
            first = false;
        }
        return Field.newBuilder(MESSAGES_TYPE, "MESSAGES", Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .initializer("$T.ofEntries($L)", Map.class, entries.build())
                .build();
    }

    /** Returns a method of the index that returns a text. */
    private static Method constant(String name, String value) {
        return Method.newBuilder(name)
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .returns(STRING)
                .addStatement("return $S", value)
                .build();
    }

    private Type index(ClassName name, TypeElement type, Map<String, ExecutableElement> methods) {
        return Type.newClassBuilder(name)
                // Deprecating an interface of messages or its methods is its author's choice: the generated code
                // must not warn of it, which would fail builds with -Werror. Public for ServiceLoader alone: in an
                // exported package, javac would otherwise warn that its supertype comes from a module the module
                // of the interface does not require transitively.
                .addAnnotation(Annotation.newBuilder(SuppressWarnings.class)
                        .addMember("value", "$S", "deprecation")
                        .addMember("value", "$S", "exports")
                        .addMember("value", "$S", "removal")
                        .build())
                .addModifiers(Modifier.PUBLIC, Modifier.FINAL)
                .addSuperinterface(MESSAGES_INDEX)
                .addField(messages(methods))
                .addMethod(Method.newBuilder("messagesType")
                        .addAnnotation(Override.class)
                        .addModifiers(Modifier.PUBLIC)
                        .returns(ParameterizedTypeName.of(ClassName.of(Class.class), WildcardTypeName.unbounded()))
                        .addStatement("return $T.class", type)
                        .build())
                .addMethod(constant("rootLocale", rootLocale(type).orElseThrow()))
                .addMethod(constant("baseName", baseName(type)))
                .addMethod(Method.newBuilder("messages")
                        .addAnnotation(Override.class)
                        .addModifiers(Modifier.PUBLIC)
                        .returns(MESSAGES_TYPE)
                        .addStatement("return MESSAGES")
                        .build())
                .addMethod(Method.newBuilder("open")
                        .addAnnotation(Override.class)
                        .addModifiers(Modifier.PUBLIC)
                        .returns(
                                ParameterizedTypeName.of(ClassName.of(Optional.class), ClassName.of(InputStream.class)))
                        .addParameter(STRING, "fileName")
                        .addStatement(
                                "return $T.ofNullable($T.class.getResourceAsStream(fileName))", Optional.class, type)
                        .build())
                .addMethod(Method.newBuilder("create")
                        .addAnnotation(Override.class)
                        .addModifiers(Modifier.PUBLIC)
                        .returns(ClassName.OBJECT)
                        .addParameter(MESSAGE_BUNDLE, "bundle")
                        .addStatement("return new Implementation(bundle)")
                        .build())
                .addType(implementation(type, methods))
                .build();
    }

    private Type implementation(TypeElement type, Map<String, ExecutableElement> methods) {
        var implementation = Type.newClassBuilder("Implementation")
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .addSuperinterface(type.asType())
                .addField(MESSAGE_BUNDLE, "bundle", Modifier.PRIVATE, Modifier.FINAL)
                .addMethod(Method.newConstructorBuilder()
                        .addParameter(MESSAGE_BUNDLE, "bundle")
                        .addStatement("this.bundle = bundle")
                        .build());
        var supertype = MoreTypes.asDeclared(type.asType());
        methods.forEach((key, method) -> {
            var parameters = method.getParameters();
            var arguments = CodeBlock.newBuilder();
            for (var parameter : parameters) {
                // A single array would be taken for the arguments themselves.
                var cast = parameters.size() == 1 && parameter.asType().getKind() == TypeKind.ARRAY ? "(Object) " : "";
                arguments.add(", $L$N", cast, parameter.getSimpleName().toString());
            }
            implementation.addMethod(Method.overriding(method, supertype, context.types())
                    .addStatement("return this.bundle.format($S$L)", key, arguments.build())
                    .build());
        });
        return implementation.build();
    }
}
