package io.github.mangi.etagesture;

import android.util.Log;

import io.github.libxposed.api.XposedModule;

/** 跨进程统一的日志输出；日志失败不得影响业务链路。 */
final class Logs {
    private Logs() {
    }

    static void info(XposedModule module, String message) {
        write(module, Log.INFO, message);
    }

    static void warn(XposedModule module, String message, Throwable throwable) {
        write(module, Log.WARN, throwable == null ? message : message + ": " + throwable);
    }

    private static void write(XposedModule module, int priority, String message) {
        if (module == null) {
            return;
        }
        try {
            module.log(priority, Constants.TAG, message);
        } catch (Throwable ignored) {
            // 忽略日志失败。
        }
    }
}
