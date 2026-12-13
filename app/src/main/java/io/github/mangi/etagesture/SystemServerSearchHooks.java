package io.github.mangi.etagesture;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Binder;
import android.os.IBinder;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * system_server 侧：让系统识屏服务认 Google App，并允许超级小爱代为触发。
 *
 * 需要三件事同时成立，长按手势条的请求才能落到 Google 的一圈即搜：
 * 1. `ContextualSearchManagerService.getContextualSearchPackageName()` 返回 Google App
 *    （HyperOS 默认指向小爱或空）；
 * 2. `enforcePermission("startContextualSearch")` 放行超级小爱/桌面的 UID
 *    （否则跨进程调用会被拒绝）；
 * 3. `SystemServer.deviceHasConfigString(config_defaultContextualSearchPackageName)`
 *    返回 true，让服务在启动期按「有识屏包」初始化。
 */
final class SystemServerSearchHooks {
    private SystemServerSearchHooks() {
    }

    static void install(XposedModule module, ClassLoader classLoader) {
        Class<?> serviceClass = Reflect.findClass(classLoader, Constants.CONTEXTUAL_SEARCH_CLASS);
        if (serviceClass == null) {
            Logs.warn(module, "未找到 ContextualSearchManagerService，跳过识屏服务 Hook", null);
            return;
        }
        installPackageNameHook(module, serviceClass);
        installPermissionHook(module, serviceClass);
        installConfigHook(module, classLoader);
        installBootstrapHook(module, classLoader, serviceClass);
        Logs.info(module, "系统识屏服务 Hook 已安装");
    }

    /**
     * 部分 ROM 会按资源条件跳过 ContextualSearchManagerService 的启动；
     * 在 system_server 启动收尾时再检查一次，缺失就补启动。
     */
    private static void installBootstrapHook(
            XposedModule module, ClassLoader classLoader, Class<?> serviceClass) {
        Class<?> systemServer = Reflect.findClass(classLoader, "com.android.server.SystemServer");
        Class<?> timings = Reflect.findClass(
                classLoader, "com.android.server.utils.TimingsTraceAndSlog");
        if (systemServer == null || timings == null) {
            return;
        }
        Method startOtherServices = Reflect.findDeclaredMethod(
                systemServer, "startOtherServices", timings);
        if (startOtherServices == null) {
            Logs.warn(module, "未找到 SystemServer.startOtherServices，跳过识屏服务补启动", null);
            return;
        }
        try {
            module.hook(startOtherServices)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .setId("eta.contextual-search-bootstrap")
                    .intercept(chain -> {
                        Object result = chain.proceed();
                        ensureService(module, chain.getThisObject(), serviceClass);
                        return result;
                    });
        } catch (Throwable t) {
            Logs.warn(module, "安装识屏服务补启动 Hook 失败", t);
        }
    }

    private static void ensureService(
            XposedModule module, Object systemServer, Class<?> serviceClass) {
        if (isServiceAlive()) {
            return;
        }
        try {
            Field field = Reflect.findField(systemServer.getClass(), "mSystemServiceManager");
            if (field == null) {
                Logs.warn(module, "未找到 mSystemServiceManager，无法补启动识屏服务", null);
                return;
            }
            Object manager = field.get(systemServer);
            if (manager == null) {
                return;
            }
            Method startService = Reflect.findMethod(manager.getClass(), "startService", Class.class);
            if (startService == null) {
                Logs.warn(module, "未找到 SystemServiceManager.startService(Class)", null);
                return;
            }
            startService.invoke(manager, serviceClass);
            if (isServiceAlive()) {
                Logs.info(module, "已补启动 ContextualSearchManagerService");
            } else {
                Logs.warn(module, "已调用 startService，但 contextual_search 仍不可用", null);
            }
        } catch (Throwable t) {
            Logs.warn(module, "补启动 ContextualSearchManagerService 失败", t);
        }
    }

    private static boolean isServiceAlive() {
        try {
            Class<?> serviceManager = Class.forName("android.os.ServiceManager");
            Method getService = Reflect.findMethod(serviceManager, "getService", String.class);
            if (getService == null) {
                return false;
            }
            Object binder = getService.invoke(null, Constants.CONTEXTUAL_SEARCH_SERVICE);
            return binder instanceof IBinder && ((IBinder) binder).isBinderAlive();
        } catch (Throwable t) {
            return false;
        }
    }

    /** 识屏服务应该拉起哪个包。 */
    private static void installPackageNameHook(XposedModule module, Class<?> serviceClass) {
        Method method = Reflect.findDeclaredMethod(serviceClass, "getContextualSearchPackageName");
        if (method == null || method.getReturnType() != String.class) {
            Logs.warn(module, "未找到 getContextualSearchPackageName，保留系统默认识屏包", null);
            return;
        }
        try {
            module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .setId("eta.contextual-search-package")
                    .intercept(chain -> Prefs.screenSearchEnabled()
                            ? Constants.GOOGLE_PACKAGE
                            : chain.proceed());
        } catch (Throwable t) {
            Logs.warn(module, "安装识屏包名 Hook 失败", t);
        }
    }

    /** 放行超级小爱/桌面的 startContextualSearch 调用。 */
    private static void installPermissionHook(XposedModule module, Class<?> serviceClass) {
        Method method = Reflect.findDeclaredMethod(serviceClass, "enforcePermission", String.class);
        if (method == null) {
            Logs.warn(module, "未找到 enforcePermission，跨进程识屏调用可能被拒", null);
            return;
        }
        try {
            module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .setId("eta.contextual-search-permission")
                    .intercept(chain -> {
                        if ("startContextualSearch".equals(chain.getArg(0))
                                && allowedCaller(chain.getThisObject())) {
                            // 放行：跳过权限检查。
                            return null;
                        }
                        return chain.proceed();
                    });
        } catch (Throwable t) {
            Logs.warn(module, "安装识屏权限 Hook 失败", t);
        }
    }

    /** 让系统在启动期认为存在识屏包。 */
    private static void installConfigHook(XposedModule module, ClassLoader classLoader) {
        Class<?> resourceStrings = Reflect.findClass(classLoader, "com.android.internal.R$string");
        Integer resourceId = resourceStrings == null
                ? null
                : Reflect.getStaticInt(resourceStrings, "config_defaultContextualSearchPackageName");
        if (resourceId == null || resourceId == 0) {
            return;
        }
        Class<?> systemServer = Reflect.findClass(classLoader, "com.android.server.SystemServer");
        Method method = systemServer == null
                ? null
                : Reflect.findDeclaredMethod(
                        systemServer, "deviceHasConfigString", Context.class, int.class);
        if (method == null || method.getReturnType() != boolean.class) {
            return;
        }
        try {
            module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .setId("eta.contextual-search-config")
                    .intercept(chain -> {
                        Object value = chain.getArg(1);
                        if (value instanceof Integer && (Integer) value == resourceId) {
                            return true;
                        }
                        return chain.proceed();
                    });
        } catch (Throwable t) {
            Logs.warn(module, "安装识屏资源条件 Hook 失败", t);
        }
    }

    /** 只放行系统进程、超级小爱与小米桌面。 */
    private static boolean allowedCaller(Object service) {
        if (!Prefs.screenSearchEnabled()) {
            return false;
        }
        try {
            int callingUid = Binder.getCallingUid();
            if (callingUid == android.os.Process.SYSTEM_UID) {
                // 模块自己从 system_server 触发识屏时走这条路径。
                return true;
            }
            Context context = contextOf(service);
            if (context == null) {
                return false;
            }
            String[] candidates = {
                    Constants.VOICEASSIST_PACKAGE,
                    Constants.XIAOMI_LAUNCHER_PACKAGE,
                    Constants.XIAOMI_GLOBAL_LAUNCHER_PACKAGE,
            };
            for (String packageName : candidates) {
                ApplicationInfo info;
                try {
                    info = context.getPackageManager().getApplicationInfo(packageName, 0);
                } catch (Throwable ignored) {
                    continue;
                }
                if (info.uid != callingUid) {
                    continue;
                }
                int systemFlags = ApplicationInfo.FLAG_SYSTEM
                        | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
                if ((info.flags & systemFlags) != 0) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // 判定失败时按拒绝处理，保持系统默认安全策略。
        }
        return false;
    }

    private static Context contextOf(Object service) {
        Object value = null;
        try {
            Method getContext = Reflect.findMethod(service.getClass(), "getContext");
            if (getContext != null) {
                value = getContext.invoke(service);
            }
        } catch (Throwable ignored) {
            // 继续尝试字段。
        }
        if (value instanceof Context) {
            return (Context) value;
        }
        Field field = Reflect.findField(service.getClass(), "mContext");
        if (field != null) {
            try {
                Object fieldValue = field.get(service);
                if (fieldValue instanceof Context) {
                    return (Context) fieldValue;
                }
            } catch (Throwable ignored) {
                // 无法取得上下文。
            }
        }
        return null;
    }
}
