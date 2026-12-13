package io.github.mangi.etagesture;

import android.os.Build;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * Google App（com.google.android.googlequicksearchbox）进程：让一圈即搜认为本机有资格。
 *
 * Google 用一组机型/特性判定决定是否显示 Circle to Search 的浮层。这里把进程内的
 * Build 字段伪装成 Samsung S24 Ultra、补上 `ro.opa.eligible_device`、并让
 * `hasSystemFeature` 认可 GOOGLE_BUILD / GOOGLE_EXPERIENCE。
 *
 * 这些改动只发生在 Google App 进程内，不影响系统与其它应用；
 * 需要用户打开「长按手势条唤出 Google 识屏」开关（默认开启）。
 */
final class GoogleSpoofHook {
    private static final String PROP_OPA_ELIGIBLE_DEVICE = "ro.opa.eligible_device";

    private static final Set<String> GOOGLE_FEATURES = new HashSet<>(Arrays.asList(
            "com.google.android.feature.GOOGLE_BUILD",
            "com.google.android.feature.GOOGLE_EXPERIENCE"));

    private GoogleSpoofHook() {
    }

    static void install(XposedModule module, ClassLoader classLoader) {
        if (Prefs.screenSearchEnabled()) {
            spoofBuild(module);
        }
        hookSystemProperties(module);
        hookPackageManagerFeatures(module, classLoader);
        Logs.info(module, "Google App 资格补齐已安装");
    }

    private static void spoofBuild(XposedModule module) {
        setBuildField(module, "MANUFACTURER", Constants.SPOOF_MANUFACTURER);
        setBuildField(module, "BRAND", Constants.SPOOF_BRAND);
        setBuildField(module, "MODEL", Constants.SPOOF_MODEL);
        setBuildField(module, "PRODUCT", Constants.SPOOF_PRODUCT);
        setBuildField(module, "DEVICE", Constants.SPOOF_DEVICE);
    }

    private static void setBuildField(XposedModule module, String fieldName, String value) {
        Field field = Reflect.findField(Build.class, fieldName);
        if (field == null) {
            Logs.warn(module, "找不到 Build." + fieldName, null);
            return;
        }
        try {
            try {
                field.set(null, value);
            } catch (IllegalAccessException e) {
                // Android 17 禁止反射写入静态 final 字段，走内部 Unsafe。
                writeWithUnsafe(field, value);
            }
            if (!value.equals(field.get(null))) {
                Logs.warn(module, "Build." + fieldName + " 未生效", null);
            }
        } catch (Throwable t) {
            Logs.warn(module, "修改 Build." + fieldName + " 失败", t);
        }
    }

    private static void writeWithUnsafe(Field field, Object value) throws Exception {
        Class<?> unsafeClass;
        try {
            unsafeClass = Class.forName("jdk.internal.misc.Unsafe");
        } catch (ClassNotFoundException e) {
            unsafeClass = Class.forName("sun.misc.Unsafe");
        }
        Field theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        Object unsafe = theUnsafe.get(null);
        Method staticFieldBase = Reflect.findMethod(unsafeClass, "staticFieldBase", Field.class);
        Method staticFieldOffset = Reflect.findMethod(unsafeClass, "staticFieldOffset", Field.class);
        Method putReferenceVolatile = Reflect.findMethod(
                unsafeClass, "putReferenceVolatile", Object.class, long.class, Object.class);
        if (staticFieldBase == null || staticFieldOffset == null || putReferenceVolatile == null) {
            throw new NoSuchMethodException("Unsafe 静态字段写入方法缺失");
        }
        Object base = staticFieldBase.invoke(unsafe, field);
        Object offset = staticFieldOffset.invoke(unsafe, field);
        putReferenceVolatile.invoke(unsafe, base, offset, value);
    }

    private static void hookSystemProperties(XposedModule module) {
        Class<?> properties = Reflect.findClass(null, "android.os.SystemProperties");
        if (properties == null) {
            Logs.warn(module, "未找到 SystemProperties，跳过资格伪装", null);
            return;
        }
        hookProperty(module, properties, "get", "eta.google-prop-get", String.class);
        hookProperty(module, properties, "get", "eta.google-prop-get-default",
                String.class, String.class);
        Method getBoolean = Reflect.findMethod(
                properties, "getBoolean", String.class, boolean.class);
        if (getBoolean != null) {
            try {
                module.hook(getBoolean)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .setId("eta.google-prop-get-boolean")
                        .intercept(chain -> {
                            if (PROP_OPA_ELIGIBLE_DEVICE.equals(chain.getArg(0))
                                    && Prefs.screenSearchEnabled()) {
                                return true;
                            }
                            return chain.proceed();
                        });
            } catch (Throwable t) {
                Logs.warn(module, "安装 SystemProperties.getBoolean Hook 失败", t);
            }
        }
    }

    private static void hookProperty(
            XposedModule module,
            Class<?> properties,
            String methodName,
            String id,
            Class<?>... parameterTypes) {
        Method method = Reflect.findMethod(properties, methodName, parameterTypes);
        if (method == null) {
            return;
        }
        try {
            module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .setId(id)
                    .intercept(chain -> {
                        if (PROP_OPA_ELIGIBLE_DEVICE.equals(chain.getArg(0))
                                && Prefs.screenSearchEnabled()) {
                            return "true";
                        }
                        return chain.proceed();
                    });
        } catch (Throwable t) {
            Logs.warn(module, "安装 SystemProperties Hook 失败: " + id, t);
        }
    }

    private static void hookPackageManagerFeatures(
            XposedModule module, ClassLoader classLoader) {
        Class<?> manager = Reflect.findClass(classLoader, "android.app.ApplicationPackageManager");
        if (manager == null) {
            return;
        }
        int index = 0;
        for (Method method : manager.getDeclaredMethods()) {
            if (!"hasSystemFeature".equals(method.getName())
                    || method.getReturnType() != boolean.class
                    || method.getParameterTypes().length == 0
                    || method.getParameterTypes()[0] != String.class) {
                continue;
            }
            try {
                method.setAccessible(true);
                int id = index++;
                module.hook(method)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .setId("eta.google-feature-" + id)
                        .intercept(chain -> {
                            Object feature = chain.getArg(0);
                            if (feature instanceof String
                                    && GOOGLE_FEATURES.contains((String) feature)
                                    && Prefs.screenSearchEnabled()) {
                                return true;
                            }
                            return chain.proceed();
                        });
            } catch (Throwable t) {
                Logs.warn(module, "安装 hasSystemFeature Hook 失败", t);
            }
        }
    }
}
