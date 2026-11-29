package io.github.sheikah45.fx2j.processor;

import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.CodeBlock;
import com.squareup.javapoet.FieldSpec;
import com.squareup.javapoet.JavaFile;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.ParameterSpec;
import com.squareup.javapoet.ParameterizedTypeName;
import com.squareup.javapoet.TypeSpec;
import com.squareup.javapoet.WildcardTypeName;
import io.github.sheikah45.fx2j.api.Fx2jBuilder;
import io.github.sheikah45.fx2j.api.Fx2jBuilderFinder;
import io.github.sheikah45.fx2j.processor.internal.model.StringJavaFileObject;
import io.github.sheikah45.fx2j.processor.internal.utils.JavaFileUtils;

import javax.lang.model.element.Modifier;
import javax.tools.JavaFileObject;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Generates the {@link Fx2jBuilderFinder} implementation that finds the generated builders, the service provider file
 * that registers it, and the module-info.java when the output is modular.
 */
public class Fx2jProcessor {

    private static final WildcardTypeName OBJECT_WILDCARD = WildcardTypeName.subtypeOf(Object.class);
    private static final ParameterizedTypeName BUILDER_TYPE_NAME = ParameterizedTypeName.get(
            ClassName.get(Fx2jBuilder.class), OBJECT_WILDCARD, OBJECT_WILDCARD);
    private static final WildcardTypeName EXTENDS_BUILDER = WildcardTypeName.subtypeOf(BUILDER_TYPE_NAME);
    private static final ParameterizedTypeName SUPPLIER_TYPE_NAME = ParameterizedTypeName.get(
            ClassName.get(Supplier.class), EXTENDS_BUILDER);
    private static final ParameterizedTypeName MAP_TYPE_NAME = ParameterizedTypeName.get(ClassName.get(HashMap.class),
                                                                                         ClassName.get(String.class),
                                                                                         SUPPLIER_TYPE_NAME);

    private final List<FxmlBuilderInfo> builderInfos;
    private final JavaFile builderFinderJavaFile;
    private final String builderFinderCanonicalClassName;
    private final String rootPackage;
    private final boolean modular;

    /**
     * Only needs the {@link FxmlBuilderInfo} of the builders that have already been generated, so fxml files whose
     * builders are unchanged do not have to be reprocessed.
     *
     * @param rootPackage  the root package the builders were generated in. The builder finder is generated in it and
     *                     it is the name of the generated module
     * @param builderInfos the information about every builder the builder finder should be able to find
     * @param modular      whether to generate a module-info.java
     */
    public Fx2jProcessor(String rootPackage,
                          Collection<FxmlBuilderInfo> builderInfos, boolean modular) {
        this.rootPackage = rootPackage;
        // Sorted so the generated files do not depend on the order the fxml files were processed in
        this.builderInfos = builderInfos.stream()
                                        .sorted(Comparator.comparing(
                                                info -> info.relativeFilePath().toString().replace("\\", "/")))
                                        .toList();
        this.modular = modular;
        builderFinderJavaFile = JavaFile.builder(this.rootPackage, buildBuilderFinderTypeSpec()).build();
        builderFinderCanonicalClassName = JavaFileUtils.getCanonicalClassName(builderFinderJavaFile);
    }

    private TypeSpec buildBuilderFinderTypeSpec() {
        return TypeSpec.classBuilder(Fx2jBuilderFinder.class.getSimpleName())
                       .addModifiers(Modifier.PUBLIC)
                       .addSuperinterface(Fx2jBuilderFinder.class)
                       .addField(buildLookupFieldSpec())
                       .addStaticBlock(buildInitializationCodeBlock())
                       .addMethod(buildFindMethodSpec())
                       .build();
    }

    private FieldSpec buildLookupFieldSpec() {
        return FieldSpec.builder(MAP_TYPE_NAME, "BUILDER_PATH_MAP", Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                        .initializer("$T.newHashMap($L)", HashMap.class, builderInfos.size())
                        .build();
    }

    private CodeBlock buildInitializationCodeBlock() {
        return builderInfos.stream().map(builderInfo -> {
            String urlPath = builderInfo.relativeFilePath().toString().replace("\\", "/");
            ClassName builderType = ClassName.bestGuess(builderInfo.canonicalClassName());
            return CodeBlock.builder().addStatement("BUILDER_PATH_MAP.put($S, $T::new)", urlPath, builderType).build();
        }).collect(CodeBlock.joining(""));
    }

    private MethodSpec buildFindMethodSpec() {
        return MethodSpec.methodBuilder("findBuilder")
                         .addModifiers(Modifier.PUBLIC)
                         .addParameter(ParameterSpec.builder(URL.class, "location").build())
                         .returns(BUILDER_TYPE_NAME)
                         .beginControlFlow("if (location == null)")
                         .addStatement("return null")
                         .endControlFlow()
                         .addStatement("$T path = location.getPath()", String.class)
                         .addStatement(
                                 "return BUILDER_PATH_MAP.entrySet().stream().filter(entry -> path.endsWith(entry.getKey())).map($T::getValue).map($T::get).findFirst().orElse(null)",
                                 Map.Entry.class, Supplier.class)
                         .build();
    }

    /**
     * Returns the root package of the generated builder finder.
     *
     * @return the root package the builder finder is generated in
     */
    public String getRootPackage() {
        return rootPackage;
    }

    /**
     * Writes the builder finder and, when modular, the module-info.java to the source root, and the service provider
     * file to the resources root.
     *
     * @param sourceRoot    the path to the root directory of the source files
     * @param resourcesRoot the path to the root directory of the resource files
     * @throws IOException if an I/O error occurs while writing the files
     */
    public void writeSourceFiles(Path sourceRoot, Path resourcesRoot) throws IOException {
        builderFinderJavaFile.writeTo(sourceRoot);
        writeServiceFile(resourcesRoot);

        if (modular) {
            writeModuleInfoFile(sourceRoot);
        }
    }

    private void writeServiceFile(Path resourceRoot) throws IOException {
        Path servicesFile = resourceRoot.resolve("META-INF/services/")
                                        .resolve(Fx2jBuilderFinder.class.getCanonicalName());
        Files.createDirectories(servicesFile.getParent());
        Files.writeString(servicesFile, builderFinderCanonicalClassName);
    }

    private void writeModuleInfoFile(Path sourceRoot) throws IOException {
        Files.writeString(sourceRoot.resolve("module-info.java"), getModuleInfoContent());
    }

    private String getModuleInfoContent() {
        String moduleRequires = builderInfos.stream()
                                            .map(FxmlBuilderInfo::requiredModules)
                                            .flatMap(Collection::stream)
                                            .distinct()
                                            .sorted()
                                            .map(module -> "requires " + module + ";")
                                            .collect(Collectors.joining("\n"));

        return """
               module %s {
                   requires io.github.sheikah45.fx2j.api;
               %s
               
                   provides %s with %s;
               }
               """.formatted(rootPackage, moduleRequires.indent(4), Fx2jBuilderFinder.class.getCanonicalName(),
                             getBuilderFinderCanonicalClassName());
    }

    /**
     * Returns the canonical class name of the generated builder finder.
     *
     * @return the canonical class name of the generated builder finder
     */
    public String getBuilderFinderCanonicalClassName() {
        return builderFinderCanonicalClassName;
    }

    Collection<JavaFileObject> createJavaFileObjects() {
        JavaFileObject moduleInfoFile = null;
        if (modular) {
            moduleInfoFile = new StringJavaFileObject("module-info", getModuleInfoContent());
        }

        return Stream.concat(Stream.ofNullable(moduleInfoFile), Stream.of(builderFinderJavaFile.toJavaFileObject()))
                     .toList();
    }

    boolean isModular() {
        return modular;
    }
}
