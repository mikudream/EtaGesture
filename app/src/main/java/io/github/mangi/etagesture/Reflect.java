package io.github.mangi.etagesture;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** 轻量反射工具；只在安装期与低频路径使用。 */
final class Reflect {
    private Reflect() {
    }

    static Class<?> findClass(ClassLoader loader, String name) {
        try {
            return Class.forName(name, false, loader);
        } catch (ClassNotFoundException | LinkageError | SecurityException e) {
            return null;
        }
    }

    /** 只在类自身声明的方法中查找，避免误钩父类的通用实现。 */
    static Method findDeclaredMethod(Class<?> clazz, String name, Class<?>... parameterTypes) {
        try {
            Method method = clazz.getDeclaredMethod(name, parameterTypes);
            method.setAccessible(true);
            return method;
        } catch (NoSuchMethodException | SecurityException | LinkageError e) {
            return null;
        }
    }

    static Method findMethod(Class<?> clazz, String name, Class<?>... parameterTypes) {
        Class<?> current = clazz;
        while (current != null) {
            try {
                Method method = current.getDeclaredMethod(name, parameterTypes);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // 继续查找接口与父类。
            } catch (SecurityException | LinkageError ignored) {
                return null;
            }
            Method fromInterface = findMethodInInterfaces(current, name, parameterTypes);
            if (fromInterface != null) {
                return fromInterface;
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private static Method findMethodInInterfaces(
            Class<?> type, String name, Class<?>... parameterTypes) {
        for (Class<?> iface : type.getInterfaces()) {
            try {
                Method method = iface.getDeclaredMethod(name, parameterTypes);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // 继续查找父接口。
            } catch (SecurityException | LinkageError ignored) {
                return null;
            }
            Method nested = findMethodInInterfaces(iface, name, parameterTypes);
            if (nested != null) {
                return nested;
            }
        }
        return null;
    }

    static Field findField(Class<?> clazz, String name) {
        Class<?> current = clazz;
        while (current != null) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // 继续查找父类。
            } catch (SecurityException | LinkageError ignored) {
                return null;
            }
            current = current.getSuperclass();
        }
        return null;
    }

    /** 读取 int 静态字段（用于 com.android.internal.R 资源 id）。 */
    static Integer getStaticInt(Class<?> clazz, String name) {
        Field field = findField(clazz, name);
        if (field == null) {
            return null;
        }
        try {
            return field.getInt(null);
        } catch (Throwable t) {
            return null;
        }
    }
}
