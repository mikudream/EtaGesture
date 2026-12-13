package io.github.mangi.etagesture;

import android.os.SystemClock;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

/**
 * 诊断日志：写到 /data/system/etagesture-debug.log。
 *
 * 仅用于排查「长按识屏」链路（本机 logcat 缓冲区被清空、LSPosed 模块日志不可用时）。
 * 只在长按与识屏调用时写入，不参与输入热路径；可通过删除文件随时清理。
 */
final class DebugLog {
    private static final String PATH = "/data/system/etagesture-debug.log";
    private static final long MAX_BYTES = 256 * 1024L;

    private DebugLog() {
    }

    static void write(String message) {
        try {
            File file = new File(PATH);
            if (file.length() > MAX_BYTES) {
                // 简单截断：保留最近一次运行即可。
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
            Writer writer = new OutputStreamWriter(
                    new FileOutputStream(file, true), StandardCharsets.UTF_8);
            try {
                writer.write(SystemClock.uptimeMillis() + " pid=" + android.os.Process.myPid()
                        + " " + message + "\n");
            } finally {
                writer.close();
            }
        } catch (Throwable ignored) {
            // 诊断日志失败不影响功能。
        }
    }
}
