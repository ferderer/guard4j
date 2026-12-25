package dev.guard4j.spring.internal.error;

import dev.guard4j.Guard4jError;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The JSON form of an error: the values of all its classification dimensions (ADR-008).
 *
 * <p>Every public no-argument method of the error's own interfaces becomes a field, so an
 * application dimension appears without extra code. {@code isTraced()} becomes {@code traced}.
 * {@code httpStatus} and {@code severity} are left out: the first is {@code status} of the response,
 * the second is the view of operations. {@code name}, {@code code} and {@code message} come
 * first, the other fields follow alphabetically. JDK interfaces such as {@code Comparable} are
 * ignored. The accessors are looked up once per error class.
 *
 * <p>Example for {@code CoreError.RESOURCE_NOT_FOUND}:
 * <pre>{@code
 * { "name": "RESOURCE_NOT_FOUND", "code": "resource-not-found", "message": "Resource not found",
 *   "category": "BUSINESS", "retryable": false }
 * }</pre>
 */
final class ErrorDimensions {

    private static final List<String> LEADING = List.of("name", "code", "message");
    private static final Set<String> NOT_FOR_CLIENTS = Set.of("httpStatus", "severity");

    private static final ClassValue<List<Accessor>> ACCESSORS = new ClassValue<>() {
        @Override
        protected List<Accessor> computeValue(Class<?> type) {
            return accessorsOf(type);
        }
    };

    private ErrorDimensions() {
    }

    static Map<String, Object> of(Guard4jError error) {
        var fields = new LinkedHashMap<String, Object>();
        for (var accessor : ACCESSORS.get(error.getClass())) {
            fields.put(accessor.field(), accessor.read(error));
        }
        return fields;
    }

    private record Accessor(String field, Method method) {

        Object read(Guard4jError error) {
            try {
                return method.invoke(error);
            } catch (InvocationTargetException e) {
                throw new IllegalStateException(error.name() + "." + method.getName() + "() failed", e.getCause());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static List<Accessor> accessorsOf(Class<?> type) {
        var byField = new TreeMap<String, Method>();
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (var iface : c.getInterfaces()) {
                for (var method : iface.getMethods()) {
                    if (isDimension(method)) {
                        byField.putIfAbsent(fieldName(method), method);
                    }
                }
            }
        }
        var accessors = new ArrayList<Accessor>();
        byField.forEach((field, method) -> accessors.add(new Accessor(field, method)));
        accessors.sort(Comparator.comparingInt(ErrorDimensions::leadingRank));
        return List.copyOf(accessors);
    }

    private static boolean isDimension(Method method) {
        if (Modifier.isStatic(method.getModifiers()) || method.getParameterCount() > 0
                || method.getReturnType() == void.class
                || method.getDeclaringClass().getName().startsWith("java.")
                || NOT_FOR_CLIENTS.contains(method.getName())) {
            return false;
        }
        return Modifier.isPublic(method.getDeclaringClass().getModifiers()) || method.trySetAccessible();
    }

    private static String fieldName(Method method) {
        var name = method.getName();
        var isBoolean = method.getReturnType() == boolean.class || method.getReturnType() == Boolean.class;
        if (isBoolean && name.length() > 2 && name.startsWith("is") && Character.isUpperCase(name.charAt(2))) {
            return Character.toLowerCase(name.charAt(2)) + name.substring(3);
        }
        return name;
    }

    /** Stable sort: the leading fields first, the rest keep their alphabetical order. */
    private static int leadingRank(Accessor accessor) {
        var index = LEADING.indexOf(accessor.field());
        return index >= 0 ? index : LEADING.size();
    }
}
