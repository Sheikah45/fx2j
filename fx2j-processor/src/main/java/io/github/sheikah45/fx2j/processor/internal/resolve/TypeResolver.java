package io.github.sheikah45.fx2j.processor.internal.resolve;

import io.github.sheikah45.fx2j.processor.internal.utils.StringUtils;
import org.jspecify.annotations.Nullable;

import java.lang.invoke.MethodType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@SuppressWarnings("unchecked")
public class TypeResolver {

    private final ClassLoader classLoader;

    private final Set<String> importPrefixes = new HashSet<>();
    private final Map<String, Class<?>> resolvedClassesMap = new HashMap<>();
    private final Map<Type, Class<?>> resolvedClassMap = new HashMap<>();
    private final Set<String> lookedUpClassNames = new LinkedHashSet<>();

    TypeResolver(Set<String> imports, ClassLoader classLoader) {
        this.classLoader = classLoader;
        resolveImports(imports);
    }

    private void resolveImports(Set<String> imports) {
        imports.forEach(importString -> {
            if (importString.endsWith(".*")) {
                importPrefixes.add(importString.substring(0, importString.length() - 2));
            } else {
                Class<?> type = resolve(importString);
                String simpleName = StringUtils.substringAfterLast(importString, ".");
                Class<?> previousType = resolvedClassesMap.put(simpleName, type);
                if (previousType != null) {
                    throw new IllegalArgumentException(
                            "Name collision between imports %s and %s".formatted(previousType, type));
                }
            }
        });
    }

    public <T> Class<T> resolve(String typeName) {
        Class<T> clazz = (Class<T>) resolvedClassesMap.computeIfAbsent(typeName, this::resolveWithoutCache);
        if (clazz == null) {
            throw new IllegalArgumentException("Unable to find class for %s".formatted(typeName));
        }

        return clazz;
    }

    private @Nullable Class<?> resolveWithoutCache(String typeName) {
        Class<?> clazz = findClass(typeName);
        if (clazz != null) {
            return clazz;
        }

        for (String importPrefix : importPrefixes) {
            clazz = findClass(importPrefix + "." + typeName);
            if (clazz != null) {
                return clazz;
            }
        }

        String subclassName = typeName;
        while (clazz == null && subclassName.contains(".")) {
            subclassName = StringUtils.replaceLast(subclassName, ".", "$");
            clazz = resolveWithoutCache(subclassName);
        }

        return clazz;
    }

    private @Nullable Class<?> findClass(String className) {
        lookedUpClassNames.add(className);
        try {
            return Class.forName(className, false, classLoader);
        } catch (ClassNotFoundException ignored) {
            return null;
        }
    }

    public Class<?> unwrapType(Type type) {
        return MethodType.methodType(resolveClassFromType(type)).unwrap().returnType();
    }

    public Type[] resolveUpperBoundTypeArguments(Type type) {
        if (type instanceof ParameterizedType parameterizedType) {
            return parameterizedType.getActualTypeArguments();
        } else {
            return new Type[0];
        }
    }

    public Class<?> resolveTypeUpperBound(Type type) {
        return switch (type) {
            case Class<?> clazz -> clazz;
            case ParameterizedType parameterizedType -> resolveTypeUpperBound(parameterizedType.getRawType());
            case WildcardType wildcardType -> {
                Type[] upperBounds = wildcardType.getUpperBounds();
                if (upperBounds.length != 1) {
                    throw new IllegalArgumentException("Type does not have exactly one upper bound");
                }
                yield resolveTypeUpperBound(upperBounds[0]);
            }
            case null, default ->
                    throw new UnsupportedOperationException("Cannot resolve upper bound of type %s".formatted(type));
        };
    }

    public Class<?>[] resolveLowerBoundTypeArguments(Type type) {
        if (type instanceof ParameterizedType parameterizedType) {
            return Arrays.stream(parameterizedType.getActualTypeArguments())
                         .map(this::resolveTypeLowerBound)
                         .toArray(Class[]::new);
        } else {
            return new Class<?>[0];
        }
    }

    public Class<?> resolveTypeLowerBound(Type type) {
        return switch (type) {
            case Class<?> clazz -> clazz;
            case ParameterizedType parameterizedType -> resolveTypeLowerBound(parameterizedType.getRawType());
            case WildcardType wildcardType -> {
                Type[] lowerBounds = wildcardType.getLowerBounds();
                if (lowerBounds.length != 1) {
                    throw new IllegalArgumentException("Type does not have exactly one lower bound");
                }
                yield resolveTypeUpperBound(lowerBounds[0]);
            }
            case null, default ->
                    throw new UnsupportedOperationException("Cannot resolve lower bound of type %s".formatted(type));
        };
    }

    public boolean typeArgumentsMeetBounds(Type type, Type[] boundTypeArguments) {
        if (!(type instanceof ParameterizedType parameterizedType)) {
            return true;
        }

        Type[] actualTypeArguments = parameterizedType.getActualTypeArguments();
        if (actualTypeArguments.length != boundTypeArguments.length) {
            return false;
        }

        for (int i = 0; i < actualTypeArguments.length; i++) {
            Type typeArgument = actualTypeArguments[i];
            Type wildcardBound = boundTypeArguments[i];
            if (typeArgument instanceof ParameterizedType parameterizedTypeArgument &&
                hasNonMatchingWildcardUpperBounds(parameterizedTypeArgument, wildcardBound)) {
                return false;
            }
        }

        return true;
    }

    public boolean hasNonMatchingWildcardUpperBounds(ParameterizedType parameterizedType, Type desiredUpperBound) {
        Type actualTypeArgument = parameterizedType.getActualTypeArguments()[0];
        if (!(actualTypeArgument instanceof WildcardType wildcardType)) {
            return true;
        }

        Type[] upperBounds = wildcardType.getUpperBounds();
        if (upperBounds.length != 1) {
            return true;
        }

        Type upperBound = upperBounds[0];
        return !Objects.equals(upperBound, desiredUpperBound);
    }

    public ClassLoader getClassLoader() {
        return classLoader;
    }

    /**
     * Returns every class that was resolved, either by name or from a reflected type.
     *
     * @return the resolved classes
     */
    public Set<Class<?>> getResolvedClasses() {
        Set<Class<?>> classes = new HashSet<>(resolvedClassesMap.values());
        classes.addAll(resolvedClassMap.values());
        return classes;
    }

    /**
     * Returns every class name that was looked up while resolving names, including the ones that were not found.
     * Adding or removing a class with one of these names can change what a name resolves to.
     *
     * @return the binary names of the looked up classes
     */
    public Set<String> getLookedUpClassNames() {
        return Set.copyOf(lookedUpClassNames);
    }

    public Set<String> getResolvedModules() {
        return resolvedClassesMap.values()
                                 .stream()
                                 .map(Class::getModule)
                                 .filter(Objects::nonNull)
                                 .map(Module::getName)
                                 .filter(Objects::nonNull)
                                 .collect(Collectors.toSet());
    }

    public boolean isArray(Type type) {
        Class<?> clazz = resolveClassFromType(type);
        return clazz.isArray();
    }

    public Type getComponentType(Type type) {
        return resolveClassFromType(type).getComponentType();
    }

    public boolean isPrimitive(Type type) {
        Class<?> clazz = resolveClassFromType(type);
        return clazz.isPrimitive() || MethodType.methodType(clazz).hasWrappers();
    }

    public Class<?> wrapType(Type type) {
        return MethodType.methodType(resolveClassFromType(type)).wrap().returnType();
    }

    public Class<?> resolveClassFromType(Type type) {
        return resolvedClassMap.computeIfAbsent(type, this::resolveTypeUpperBound);
    }

    public boolean isAssignableFrom(Type baseType, Type checkedType) {
        Class<?> baseClass = resolveClassFromType(baseType);
        Class<?> checkedClass = resolveClassFromType(checkedType);
        return baseClass.isAssignableFrom(checkedClass) || baseClass.isAssignableFrom(wrapType(checkedClass));
    }
}
