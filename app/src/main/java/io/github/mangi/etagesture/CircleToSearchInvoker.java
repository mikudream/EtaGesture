package io.github.mangi.etagesture;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.IBinder;

import java.lang.reflect.Method;

/**
 * 直接调用系统 `contextual_search` 服务的入口（Circle to Search）。
 *
 * 走与系统识屏一致的 Binder，而不是再发一个普通 Intent：
 * 系统识屏服务会把 Google App 拉起来并进入「一圈即搜」界面。
 * 反射句柄首次解析后缓存，避免每次长按都做方法查找。
 */
final class CircleToSearchInvoker {
    private static final String STUB_CLASS =
            "android.app.contextualsearch.IContextualSearchManager$Stub";
    private static final String INTERFACE_CLASS =
            "android.app.contextualsearch.IContextualSearchManager";
    private static final String CONFIG_CLASS =
            "android.app.contextualsearch.ContextualSearchConfig";

    private static volatile Method getServiceMethod;
    private static volatile Method asInterfaceMethod;
    private static volatile Method startMethod;
    private static volatile boolean startNeedsConfig;

    private CircleToSearchInvoker() {
    }

    /** Google App 已安装、暴露识屏入口、且系统识屏服务存活时才可用。 */
    static boolean isAvailable(Context context) {
        try {
            context.getPackageManager().getPackageInfo(Constants.GOOGLE_PACKAGE, 0);
        } catch (PackageManager.NameNotFoundException | SecurityException e) {
            DebugLog.write("isAvailable: google package missing: " + e);
            return false;
        }
        try {
            Intent intent = new Intent(Constants.CONTEXTUAL_SEARCH_ACTION)
                    .setPackage(Constants.GOOGLE_PACKAGE);
            if (context.getPackageManager().resolveActivity(intent, 0) == null) {
                DebugLog.write("isAvailable: CS action unresolved");
                return false;
            }
        } catch (Throwable t) {
            DebugLog.write("isAvailable: resolve failed: " + t);
            return false;
        }
        IBinder binder = serviceBinder();
        if (binder == null || !binder.isBinderAlive()) {
            DebugLog.write("isAvailable: contextual_search binder missing");
            return false;
        }
        return true;
    }

    /** 返回 true 表示系统识屏已经接过请求。 */
    static boolean trigger() {
        try {
            IBinder binder = serviceBinder();
            if (binder == null) {
                return false;
            }
            Method asInterface = asInterfaceMethod();
            if (asInterface == null) {
                return false;
            }
            Object service = asInterface.invoke(null, binder);
            if (service == null) {
                return false;
            }
            Method start = startMethod(service);
            if (start == null) {
                DebugLog.write("trigger: startContextualSearch not found");
                return false;
            }
            if (startNeedsConfig) {
                start.invoke(service, Constants.CONTEXTUAL_SEARCH_ENTRYPOINT, null);
            } else {
                start.invoke(service, Constants.CONTEXTUAL_SEARCH_ENTRYPOINT);
            }
            DebugLog.write("trigger: ok entry=" + Constants.CONTEXTUAL_SEARCH_ENTRYPOINT
                    + " config=" + startNeedsConfig);
            return true;
        } catch (Throwable t) {
            DebugLog.write("trigger failed: " + t);
            return false;
        }
    }

    private static IBinder serviceBinder() {
        try {
            Method getService = getServiceMethod;
            if (getService == null) {
                getService = Reflect.findMethod(
                        Class.forName("android.os.ServiceManager"), "getService", String.class);
                getServiceMethod = getService;
            }
            if (getService == null) {
                return null;
            }
            Object value = getService.invoke(null, Constants.CONTEXTUAL_SEARCH_SERVICE);
            return value instanceof IBinder ? (IBinder) value : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Method asInterfaceMethod() {
        Method cached = asInterfaceMethod;
        if (cached != null) {
            return cached;
        }
        Class<?> stub = Reflect.findClass(null, STUB_CLASS);
        if (stub == null) {
            return null;
        }
        Method method = Reflect.findMethod(stub, "asInterface", IBinder.class);
        asInterfaceMethod = method;
        return method;
    }

    /** `startContextualSearch(int)` 或 `startContextualSearch(int, ContextualSearchConfig)`。 */
    private static Method startMethod(Object service) {
        Method cached = startMethod;
        if (cached != null) {
            return cached;
        }
        Class<?> iface = Reflect.findClass(null, INTERFACE_CLASS);
        if (iface == null) {
            iface = service.getClass();
        }
        Class<?> config = Reflect.findClass(null, CONFIG_CLASS);
        if (config != null) {
            Method withConfig = Reflect.findMethod(
                    iface, "startContextualSearch", int.class, config);
            if (withConfig != null) {
                startNeedsConfig = true;
                startMethod = withConfig;
                return withConfig;
            }
        }
        Method plain = Reflect.findMethod(iface, "startContextualSearch", int.class);
        if (plain != null) {
            startNeedsConfig = false;
            startMethod = plain;
        }
        return plain;
    }
}
