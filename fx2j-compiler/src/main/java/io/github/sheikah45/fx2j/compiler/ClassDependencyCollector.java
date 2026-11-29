package io.github.sheikah45.fx2j.compiler;

import org.jspecify.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Determines which classes in the classpath directories the generated code of an fxml file depends on, so that a
 * change to a class only reprocesses the fxml files that used it.
 * <p>
 * Starting from the classes the processor referenced, it follows supertypes and the types in the signatures of declared
 * fields, methods and constructors, since the processor reflects on all of those. Only classes in classpath
 * directories are followed and recorded. Classes in jars are not, because any change to a jar recompiles every fxml
 * file.
 */
final class ClassDependencyCollector {

    /**
     * Recorded when the dependencies could not be determined, so the fxml file is reprocessed for any class change.
     */
    static final String ANY_CLASS = "*";

    private final List<Path> classDirectories;
    private final Fx2jLogger logger;
    private final Map<String, Boolean> inClassDirectoryCache = new HashMap<>();
    private final Map<Class<?>, Set<Class<?>>> directDependencyCache = new HashMap<>();

    /**
     * Creates a collector for the given classpath directories.
     *
     * @param classDirectories the classpath directories whose classes are followed and recorded
     * @param logger           receives the log output when the dependencies cannot be determined
     */
    ClassDependencyCollector(List<Path> classDirectories, Fx2jLogger logger) {
        this.classDirectories = List.copyOf(classDirectories);
        this.logger = logger;
    }

    private static Class<?> elementClass(Class<?> clazz) {
        Class<?> elementClass = clazz;
        while (elementClass.isArray()) {
            elementClass = elementClass.getComponentType();
        }
        return elementClass;
    }

    private static void addClasses(@Nullable Type type, Set<Class<?>> classes, Set<Type> visitedTypes) {
        if (type == null || !visitedTypes.add(type)) {
            return;
        }

        switch (type) {
            case Class<?> clazz -> classes.add(clazz);
            case ParameterizedType parameterizedType -> {
                addClasses(parameterizedType.getRawType(), classes, visitedTypes);
                addClasses(parameterizedType.getOwnerType(), classes, visitedTypes);
                for (Type typeArgument : parameterizedType.getActualTypeArguments()) {
                    addClasses(typeArgument, classes, visitedTypes);
                }
            }
            case GenericArrayType genericArrayType ->
                    addClasses(genericArrayType.getGenericComponentType(), classes, visitedTypes);
            case WildcardType wildcardType -> {
                for (Type bound : wildcardType.getUpperBounds()) {
                    addClasses(bound, classes, visitedTypes);
                }
                for (Type bound : wildcardType.getLowerBounds()) {
                    addClasses(bound, classes, visitedTypes);
                }
            }
            case TypeVariable<?> typeVariable -> {
                for (Type bound : typeVariable.getBounds()) {
                    addClasses(bound, classes, visitedTypes);
                }
            }
            default -> {}
        }
    }

    /**
     * Collects the classes in the classpath directories that the generated code of one fxml file depends on.
     *
     * @param referencedClasses  the classes the processor referenced
     * @param lookedUpClassNames the class names the processor looked up, which are recorded as they are
     * @return the binary names of the classes the generated code depends on, or {@link #ANY_CLASS}
     */
    Set<String> collect(Collection<Class<?>> referencedClasses, Collection<String> lookedUpClassNames) {
        Set<String> dependencies = new HashSet<>(lookedUpClassNames);
        Set<Class<?>> visited = new HashSet<>();
        Deque<Class<?>> queue = new ArrayDeque<>(referencedClasses);
        try {
            while (!queue.isEmpty()) {
                Class<?> clazz = elementClass(queue.poll());
                if (clazz.isPrimitive() || !visited.add(clazz) || !isInClassDirectory(clazz)) {
                    continue;
                }

                dependencies.add(clazz.getName());
                queue.addAll(directDependencies(clazz));
            }
        } catch (LinkageError | RuntimeException exception) {
            logger.info("Unable to determine the class dependencies, assuming any class change affects the file",
                        exception);
            return Set.of(ANY_CLASS);
        }
        return dependencies;
    }

    private boolean isInClassDirectory(Class<?> clazz) {
        return inClassDirectoryCache.computeIfAbsent(clazz.getName(), className -> {
            String classFile = className.replace('.', '/') + ".class";
            return classDirectories.stream().anyMatch(directory -> Files.isRegularFile(directory.resolve(classFile)));
        });
    }

    private Set<Class<?>> directDependencies(Class<?> clazz) {
        Set<Class<?>> cached = directDependencyCache.get(clazz);
        if (cached != null) {
            return cached;
        }

        Set<Type> types = new HashSet<>();
        types.add(clazz.getGenericSuperclass());
        types.addAll(List.of(clazz.getGenericInterfaces()));
        types.addAll(List.of(clazz.getTypeParameters()));
        for (Field field : clazz.getDeclaredFields()) {
            types.add(field.getGenericType());
        }
        for (Method method : clazz.getDeclaredMethods()) {
            types.add(method.getGenericReturnType());
            types.addAll(List.of(method.getGenericParameterTypes()));
            types.addAll(List.of(method.getTypeParameters()));
        }
        for (Constructor<?> constructor : clazz.getDeclaredConstructors()) {
            types.addAll(List.of(constructor.getGenericParameterTypes()));
        }

        Set<Class<?>> classes = new HashSet<>();
        Set<Type> visitedTypes = new HashSet<>();
        types.forEach(type -> addClasses(type, classes, visitedTypes));
        directDependencyCache.put(clazz, classes);
        return classes;
    }
}
