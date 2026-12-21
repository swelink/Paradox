package cc.swelink.scripting;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Reflection {
    private static final Map<String, Field> FIELDS = new ConcurrentHashMap<>();
    private static final Map<String, List<Method>> METHODS = new ConcurrentHashMap<>();

    private Reflection() {
    }

    public static Object get(Object target, String name) throws IllegalAccessException {
        Field field = field(target, name);
        return field.get(instance(target, field));
    }

    public static void set(Object target, String name, Object value) throws IllegalAccessException {
        Field field = field(target, name);
        field.set(instance(target, field), coerce(field.getType(), value));
    }

    public static Object call(Object target, String name, Object... args) throws IllegalAccessException, InvocationTargetException {
        Class<?> type = owner(target);
        for (Method method : methods(type, name)) {
            if (method.getParameterCount() != args.length || Modifier.isStatic(method.getModifiers()) != (target instanceof Class<?>)) {
                continue;
            }
            Object[] converted = convert(method.getParameterTypes(), args);
            if (converted != null) return method.invoke(instance(target, method.getModifiers()), converted);
        }
        throw new IllegalArgumentException("No method " + name + " with " + args.length + " arguments on " + type.getName());
    }

    private static Field field(Object target, String name) {
        Class<?> type = owner(target);
        return FIELDS.computeIfAbsent(type.getName() + "#" + name, key -> {
            for (Class<?> current = type; current != null; current = current.getSuperclass()) {
                for (Field field : current.getDeclaredFields()) {
                    if (field.getName().equals(name)) {
                        field.setAccessible(true);
                        return field;
                    }
                }
            }
            throw new IllegalArgumentException("No field " + name + " on " + type.getName());
        });
    }

    private static List<Method> methods(Class<?> type, String name) {
        return METHODS.computeIfAbsent(type.getName() + "#" + name, key -> {
            List<Method> found = new ArrayList<>();
            for (Class<?> current = type; current != null; current = current.getSuperclass()) {
                for (Method method : current.getDeclaredMethods()) {
                    if (method.getName().equals(name)) {
                        method.setAccessible(true);
                        found.add(method);
                    }
                }
            }
            return List.copyOf(found);
        });
    }

    private static Class<?> owner(Object target) {
        return target instanceof Class<?> type ? type : target.getClass();
    }

    private static Object instance(Object target, Field field) {
        return instance(target, field.getModifiers());
    }

    private static Object instance(Object target, int modifiers) {
        return Modifier.isStatic(modifiers) ? null : target;
    }

    private static Object[] convert(Class<?>[] types, Object[] args) {
        Object[] converted = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            Object value = coerce(types[i], args[i]);
            if (value == null ? types[i].isPrimitive() : !wrap(types[i]).isInstance(value)) return null;
            converted[i] = value;
        }
        return converted;
    }

    private static Object coerce(Class<?> type, Object value) {
        if (!(value instanceof Number number)) return value;
        Class<?> wrapped = wrap(type);
        if (wrapped == Integer.class) return number.intValue();
        if (wrapped == Long.class) return number.longValue();
        if (wrapped == Float.class) return number.floatValue();
        if (wrapped == Double.class) return number.doubleValue();
        if (wrapped == Short.class) return number.shortValue();
        if (wrapped == Byte.class) return number.byteValue();
        return value;
    }

    private static Class<?> wrap(Class<?> type) {
        if (!type.isPrimitive()) return type;
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == float.class) return Float.class;
        if (type == double.class) return Double.class;
        if (type == boolean.class) return Boolean.class;
        if (type == char.class) return Character.class;
        if (type == short.class) return Short.class;
        if (type == byte.class) return Byte.class;
        return Void.class;
    }
}
