package io.github.mangi.etagesture;

import android.app.Service;
import android.content.Intent;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * 超级小爱（com.miui.voiceassist）进程：把「长按手势条识屏」转交给 Google 识屏。
 *
 * HyperOS 的导航长按会被系统包装成一次对超级小爱 VoiceService 的启动请求。
 * 这里在 onStartCommand 里识别出「导航长按 + 识屏」这一类请求，
 * 改为直接调系统 contextual_search 服务唤起 Google 的一圈即搜；
 * 任何一步失败都回退原逻辑，保证小爱识屏仍然可用。
 */
final class ScreenSearchHook {
    private static final String VOICE_SERVICE_CLASS = "com.xiaomi.voiceassistant.VoiceService";

    private ScreenSearchHook() {
    }

    static void install(XposedModule module, ClassLoader classLoader) {
        Class<?> serviceClass = Reflect.findClass(classLoader, VOICE_SERVICE_CLASS);
        if (serviceClass == null || !Service.class.isAssignableFrom(serviceClass)) {
            Logs.warn(module, "未找到小爱 VoiceService，跳过长按识屏 Hook", null);
            return;
        }
        Method method = Reflect.findDeclaredMethod(
                serviceClass, "onStartCommand", Intent.class, int.class, int.class);
        if (method == null || method.getReturnType() != int.class) {
            Logs.warn(module, "小爱 VoiceService.onStartCommand 签名不匹配，跳过长按识屏 Hook", null);
            return;
        }
        try {
            module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .setId("eta.screen-search-on-start")
                    .intercept(chain -> {
                        if (!Prefs.screenSearchEnabled()) {
                            return chain.proceed();
                        }
                        Object argument = chain.getArg(0);
                        Intent intent = argument instanceof Intent ? (Intent) argument : null;
                        if (!ScreenSearchRequest.matches(intent)) {
                            return chain.proceed();
                        }
                        Object self = chain.getThisObject();
                        if (!(self instanceof Service)) {
                            return chain.proceed();
                        }
                        Service service = (Service) self;
                        if (!CircleToSearchInvoker.isAvailable(service)) {
                            Logs.warn(module, "Google 识屏不可用，保留小爱识屏", null);
                            return chain.proceed();
                        }
                        if (!CircleToSearchInvoker.trigger()) {
                            Logs.warn(module, "触发 Google 识屏失败，回退小爱识屏", null);
                            return chain.proceed();
                        }
                        finishStart(service, chain.getArg(2));
                        Logs.info(module, "长按手势条识屏已交给 Google（Circle to Search）");
                        return Service.START_NOT_STICKY;
                    });
            Logs.info(module, "已挂钩 VoiceService.onStartCommand（长按识屏）");
        } catch (Throwable t) {
            Logs.warn(module, "安装长按识屏 Hook 失败", t);
        }
    }

    /**
     * 搜索已发出，清理这次服务启动；只在仍是最新一次启动时才清理，
     * 避免吞掉随后到达的其它请求。
     */
    private static void finishStart(Service service, Object startIdArg) {
        try {
            int startId = startIdArg instanceof Integer ? (Integer) startIdArg : -1;
            if (startId >= 0 && service.stopSelfResult(startId)) {
                service.stopForeground(Service.STOP_FOREGROUND_REMOVE);
            }
        } catch (Throwable ignored) {
            // 清理失败也不能再执行原识屏入口，否则会双重唤起。
        }
    }
}
