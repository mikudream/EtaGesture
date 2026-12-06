package io.github.mangi.etagesture;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * 手势条双击 → 唤出 Eta 助手浮窗（system_server 侧）。
 *
 * HyperOS 4 的手势条触摸由桌面原生手势运行时与 system_server 的手势监视器共同处理：
 * `dumpsys input` 里 `[Gesture Monitor] swipe-up` 属于 `com.miui.home`，
 * `[Gesture Monitor] miui-gesture` / `vibrator-input` 属于 system_server，均为覆盖全屏的
 * SPY 监视器。这里只挂钩框架的 `InputEventReceiver.dispatchInputEvent`，旁路观察
 * system_server 自己那几个常驻监视器的输入，不创建监听、不消费事件。
 *
 * 同一物理触摸会同时投递给多个 receiver，而桌面的手势识别可能只向其中一个流发送 CANCEL。
 * 因此每个 receiver 维护独立的手势状态，任一干净事件流识别出双击即可；触发后做短时冷却，
 * 避免多个流重复唤起。
 */
public final class GestureBarHook {
    private GestureBarHook() {
    }

    public static void install(XposedModule module, ClassLoader classLoader) throws Exception {
        Class<?> receiverClass = Class.forName("android.view.InputEventReceiver", false, classLoader);
        Method dispatch = receiverClass.getDeclaredMethod(
                "dispatchInputEvent", int.class, InputEvent.class);
        dispatch.setAccessible(true);

        SharedPreferences preferences = null;
        try {
            preferences = module.getRemotePreferences(Constants.PREFS_GROUP);
        } catch (Throwable t) {
            log(module, "RemotePreferences 不可用，使用默认开关", t);
        }
        Monitor.install(module, preferences);

        module.hook(dispatch)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .setId("eta.gesture-bar-input")
                .intercept(chain -> {
                    Object argument = chain.getArg(1);
                    if (argument instanceof MotionEvent) {
                        Monitor.onInput((MotionEvent) argument, chain.getThisObject());
                    }
                    return chain.proceed();
                });
        log(module, "已挂钩 InputEventReceiver.dispatchInputEvent", null);

        installDisplayPolicyProbe(module, classLoader);
        installDisplayContentProbe(module, classLoader);
    }

    /** 捕获默认显示的 DisplayContent，用它的实时 mDisplayPolicy 兜底。 */
    private static void installDisplayContentProbe(XposedModule module, ClassLoader classLoader) {
        try {
            Class<?> type = Class.forName("com.android.server.wm.DisplayContent", false, classLoader);
            int index = 0;
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                try {
                    constructor.setAccessible(true);
                    int id = index++;
                    module.hook(constructor)
                            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                            .setId("eta.display-content-" + id)
                            .intercept(chain -> {
                                Object result = chain.proceed();
                                Object content = chain.getThisObject();
                                if (Monitor.displayIdOf(content) == 0
                                        && Monitor.captureDisplayContent(content)) {
                                    log(module, "已捕获显示 0 的 DisplayContent", null);
                                }
                                return result;
                            });
                } catch (Throwable ignored) {
                    // 单个构造器不可 Hook 时继续尝试其它构造器。
                }
            }
            log(module, "已挂钩 DisplayContent 构造器", null);
        } catch (Throwable t) {
            log(module, "DisplayContent 探测不可用", t);
        }
    }

    /**
     * 捕获 DisplayPolicy，用于判断导航条窗口是否真的可见。
     *
     * 全屏/沉浸式下导航条会被系统隐藏，但输入监视器仍然收到底部触摸；只看坐标会在
     * 手势条已隐藏时误触发。DisplayPolicy 的 mNavigationBar 就是导航条窗口本身，
     * 它的可见性比 WindowInsets 更直接。
     */
    private static void installDisplayPolicyProbe(XposedModule module, ClassLoader classLoader) {
        try {
            Class<?> type = Class.forName("com.android.server.wm.DisplayPolicy", false, classLoader);
            int index = 0;
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                try {
                    constructor.setAccessible(true);
                    int id = index++;
                    module.hook(constructor)
                            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                            .setId("eta.display-policy-" + id)
                            .intercept(chain -> {
                                Object result = chain.proceed();
                                // 只认默认显示（display 0）的策略；Eta 等模块可能创建虚拟屏，
                                // 若把虚拟屏的 DisplayPolicy 存下来，默认屏的导航条状态就永远读不到。
                                Object displayContent = chain.getArg(1);
                                if (Monitor.displayIdOf(displayContent) == 0) {
                                    Object policy = chain.getThisObject();
                                    if (Monitor.captureDisplayPolicy(policy)) {
                                        log(module, "已捕获显示 0 的 DisplayPolicy", null);
                                    }
                                }
                                return result;
                            });
                } catch (Throwable ignored) {
                    // 单个构造器不可 Hook 时继续尝试其它构造器。
                }
            }
            log(module, "已挂钩 DisplayPolicy 构造器（全屏手势条隐藏判定）", null);
        } catch (Throwable t) {
            log(module, "DisplayPolicy 探测不可用，改用 WindowInsets 判定", t);
        }
    }

    private static void log(XposedModule module, String message, Throwable throwable) {
        if (module == null) {
            return;
        }
        try {
            if (throwable == null) {
                module.log(Log.INFO, Constants.TAG, message);
            } else {
                module.log(Log.WARN, Constants.TAG, message + ": " + throwable);
            }
        } catch (Throwable ignored) {
            // 日志失败不能影响输入链路。
        }
    }

    /** 手势条区域内的双击观察者；每个 receiver 一个独立事件流状态。 */
    private static final class Monitor {
        private static final Object LOCK = new Object();
        private static final Handler MAIN = new Handler(Looper.getMainLooper());

        private static final long TRIGGER_COOLDOWN_MS = 500L;
        private static final float MIN_GESTURE_BAR_DP = 24f;

        private static XposedModule module;
        private static SharedPreferences preferences;
        private static Context context;
        private static Geometry geometry;
        private static Boolean gestureNavigation;
        private static final WeakHashMap<Object, StreamState> streams = new WeakHashMap<>();
        private static long lastTriggerUptime;
        private static boolean loggedFirstTouch;
        private static boolean loggedMissingContext;
        private static volatile Object displayPolicy;
        private static volatile Object defaultDisplayContent;
        private static volatile Field immersiveModeField;
        private static volatile Field navigationBarField;
        private static volatile Field displayContentPolicyField;
        private static Boolean lastBarHidden;
        private static boolean loggedPolicyMissing;
        private static boolean loggedProbeFailure;

        private Monitor() {
        }

        static void install(XposedModule xposedModule, SharedPreferences remotePreferences) {
            synchronized (LOCK) {
                module = xposedModule;
                preferences = remotePreferences;
            }
        }

        static boolean captureDisplayPolicy(Object policy) {
            if (policy == null) {
                return false;
            }
            boolean changed = displayPolicy != policy;
            displayPolicy = policy;
            return changed;
        }

        static boolean captureDisplayContent(Object content) {
            if (content == null) {
                return false;
            }
            boolean changed = defaultDisplayContent != content;
            defaultDisplayContent = content;
            return changed;
        }

        static int displayIdOf(Object displayContent) {
            if (displayContent == null) {
                return -1;
            }
            try {
                Method getter = displayContent.getClass().getMethod("getDisplayId");
                getter.setAccessible(true);
                Object value = getter.invoke(displayContent);
                if (value instanceof Integer) {
                    return (Integer) value;
                }
            } catch (Throwable ignored) {
                // 继续尝试字段。
            }
            try {
                Field field = displayContent.getClass().getDeclaredField("mDisplayId");
                field.setAccessible(true);
                Object value = field.get(displayContent);
                if (value instanceof Integer) {
                    return (Integer) value;
                }
            } catch (Throwable ignored) {
                // 无法解析显示 ID。
            }
            return -1;
        }

        static void onInput(MotionEvent event, Object receiver) {
            if (!event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) {
                return;
            }
            int action = event.getActionMasked();
            if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_MOVE
                    && action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL
                    && action != MotionEvent.ACTION_POINTER_DOWN
                    && action != MotionEvent.ACTION_POINTER_UP) {
                return;
            }

            synchronized (LOCK) {
                // 输入事件是全系统最热的路径：先用手势条几何做一次廉价过滤，非底部触摸直接返回。
                Context current = context;
                if (current == null) {
                    current = resolveContext();
                    if (current == null) {
                        if (!loggedMissingContext) {
                            loggedMissingContext = true;
                            log(module, "缺少 system_server Context，无法读取手势区域", null);
                        }
                        return;
                    }
                    context = current;
                }
                Geometry area = gestureBarArea(current);
                if (area == null || event.getRawY() < area.top) {
                    return;
                }
                if (preferences != null
                        && !preferences.getBoolean(Constants.KEY_ENABLED, true)) {
                    return;
                }
                if (!isGestureNavigation(current) || isKeyguardLocked(current)) {
                    return;
                }
                Boolean barHidden = systemBarHidden(current);
                if (barHidden != null) {
                    if (!barHidden.equals(lastBarHidden)) {
                        lastBarHidden = barHidden;
                        log(module, barHidden
                                ? "手势条当前隐藏，忽略双击"
                                : "手势条当前可见", null);
                    }
                    if (barHidden) {
                        return;
                    }
                }
                if (!loggedFirstTouch) {
                    loggedFirstTouch = true;
                    log(module, "手势条输入监听已生效", null);
                }
                StreamState state = streams.get(receiver);
                if (state == null) {
                    state = new StreamState(createDetector(current));
                    streams.put(receiver, state);
                }
                if (state.isDuplicate(event)) {
                    return;
                }
                boolean triggered = state.detector.onEvent(
                        action,
                        event.getEventTime(),
                        event.getRawX(),
                        event.getRawY(),
                        event.getPointerCount(),
                        true);
                if (!triggered) {
                    return;
                }
                long now = SystemClock.uptimeMillis();
                if (now - lastTriggerUptime < TRIGGER_COOLDOWN_MS) {
                    return;
                }
                lastTriggerUptime = now;
                log(module, "手势条双击，唤出 Eta 助手浮窗", null);
                Context launchContext = current;
                boolean vibrate = preferences == null
                        || preferences.getBoolean(Constants.KEY_VIBRATE, true);
                MAIN.post(() -> EtaWake.launch(launchContext, module, vibrate));
            }
        }

        private static Context resolveContext() {
            try {
                Class<?> activityThread = Class.forName("android.app.ActivityThread");
                Method currentThread = activityThread.getDeclaredMethod("currentActivityThread");
                currentThread.setAccessible(true);
                Object thread = currentThread.invoke(null);
                if (thread == null) {
                    return null;
                }
                Method systemContext = activityThread.getDeclaredMethod("getSystemContext");
                systemContext.setAccessible(true);
                Object value = systemContext.invoke(thread);
                return value instanceof Context ? (Context) value : null;
            } catch (Throwable t) {
                return null;
            }
        }

        private static boolean isGestureNavigation(Context current) {
            Boolean cached = gestureNavigation;
            if (cached != null) {
                return cached;
            }
            boolean result = true;
            try {
                // HyperOS 4 的桌面原生手势运行时以 Settings.Secure.navigation_mode 为准：
                // 0 = 三键导航，1 = 双键导航，2 = 手势导航。
                int mode = android.provider.Settings.Secure.getInt(
                        current.getContentResolver(), "navigation_mode", -1);
                if (mode < 0) {
                    Resources resources = current.getResources();
                    int id = resources.getIdentifier(
                            "config_navBarInteractionMode", "integer", "android");
                    mode = id == 0 ? -1 : resources.getInteger(id);
                }
                result = mode != 0 && mode != 1;
            } catch (Throwable ignored) {
                // 读不到时按手势导航处理，避免新 ROM 直接失效。
            }
            gestureNavigation = result;
            return result;
        }

        /**
         * 手势条是否被系统隐藏（全屏/沉浸式）。
         *
         * 返回 null 表示无法判断（此时保持原行为，避免误伤正常模式）。
         * 优先看 DisplayPolicy 里导航条窗口的可见性：手势条隐藏后触摸监视器仍能收到点击，
         * 只看坐标会误触发；导航条窗口不可见时直接跳过。窗口对象缺失时退回沉浸式标志。
         * 不使用 WindowInsets 兜底：system 上下文的 insets 在部分 ROM 上不反映可见性，
         * 可能导致正常模式被误判为隐藏。
         */
        private static Boolean systemBarHidden(Context current) {
            Object policy = resolveDisplayPolicy();
            if (policy == null) {
                if (!loggedPolicyMissing) {
                    loggedPolicyMissing = true;
                    log(module, "DisplayPolicy 尚未捕获，无法判断全屏", null);
                }
                return null;
            }
            try {
                Field navField = navigationBarField;
                if (navField == null) {
                    navField = policy.getClass().getDeclaredField("mNavigationBar");
                    navField.setAccessible(true);
                    navigationBarField = navField;
                }
                Object navBar = navField.get(policy);
                if (navBar != null) {
                    Method visible = navBar.getClass().getDeclaredMethod("isVisible");
                    visible.setAccessible(true);
                    return !((Boolean) visible.invoke(navBar));
                }
                Field immersive = immersiveModeField;
                if (immersive == null) {
                    immersive = policy.getClass().getDeclaredField("mIsImmersiveMode");
                    immersive.setAccessible(true);
                    immersiveModeField = immersive;
                }
                return immersive.getBoolean(policy);
            } catch (Throwable throwable) {
                if (!loggedProbeFailure) {
                    loggedProbeFailure = true;
                    log(module, "读取导航条可见性失败: " + throwable, null);
                }
                return null;
            }
        }

        /** 默认显示的实时 DisplayPolicy；优先从 DisplayContent 读取，避免持有过期实例。 */
        private static Object resolveDisplayPolicy() {
            Object content = defaultDisplayContent;
            if (content != null) {
                try {
                    Field field = displayContentPolicyField;
                    if (field == null) {
                        field = content.getClass().getDeclaredField("mDisplayPolicy");
                        field.setAccessible(true);
                        displayContentPolicyField = field;
                    }
                    Object policy = field.get(content);
                    if (policy != null) {
                        return policy;
                    }
                } catch (Throwable ignored) {
                    // 字段缺失时退回构造器捕获的实例。
                }
            }
            return displayPolicy;
        }

        private static boolean isKeyguardLocked(Context current) {
            try {
                Object keyguard = current.getSystemService(Context.KEYGUARD_SERVICE);
                if (keyguard == null) {
                    return false;
                }
                Method locked = keyguard.getClass().getMethod("isKeyguardLocked");
                return Boolean.TRUE.equals(locked.invoke(keyguard));
            } catch (Throwable t) {
                return false;
            }
        }

        private static Geometry gestureBarArea(Context current) {
            WindowManager windowManager =
                    (WindowManager) current.getSystemService(Context.WINDOW_SERVICE);
            if (windowManager == null) {
                return null;
            }
            WindowMetrics metrics = windowManager.getCurrentWindowMetrics();
            int height = metrics.getBounds().height();
            Geometry cached = geometry;
            if (cached != null && cached.height == height) {
                return cached;
            }
            WindowInsets insets = metrics.getWindowInsets();
            float density = current.getResources().getDisplayMetrics().density;
            int bottom = Math.max(
                    Math.max(
                            insets.getInsetsIgnoringVisibility(
                                    WindowInsets.Type.mandatorySystemGestures()).bottom,
                            insets.getInsetsIgnoringVisibility(
                                    WindowInsets.Type.navigationBars()).bottom),
                    (int) (MIN_GESTURE_BAR_DP * density));
            if (bottom <= 0 || bottom > height / 4) {
                return null;
            }
            Geometry result = new Geometry(height, height - bottom);
            geometry = result;
            return result;
        }

        private static DoubleTapDetector createDetector(Context current) {
            ViewConfiguration configuration = ViewConfiguration.get(current);
            return new DoubleTapDetector(
                    configuration.getScaledTouchSlop(),
                    configuration.getScaledDoubleTapSlop(),
                    ViewConfiguration.getDoubleTapTimeout(),
                    ViewConfiguration.getLongPressTimeout());
        }

        private static final class Geometry {
            final int height;
            final float top;

            Geometry(int height, float top) {
                this.height = height;
                this.top = top;
            }
        }

        /** 单个接收通道的去重水位线与双击识别器。 */
        private static final class StreamState {
            private static final int RECENT_EVENTS = 12;

            final DoubleTapDetector detector;
            private long lastEventTime = Long.MIN_VALUE;
            private final long[] recentTimes = new long[RECENT_EVENTS];
            private final int[] recentActions = new int[RECENT_EVENTS];
            private final int[] recentXBits = new int[RECENT_EVENTS];
            private final int[] recentYBits = new int[RECENT_EVENTS];
            private int recentIndex;
            private int recentCount;

            StreamState(DoubleTapDetector detector) {
                this.detector = detector;
                java.util.Arrays.fill(recentTimes, Long.MIN_VALUE);
            }

            boolean isDuplicate(MotionEvent event) {
                long time = event.getEventTime();
                int action = event.getActionMasked();
                int xBits = Float.floatToRawIntBits(event.getRawX());
                int yBits = Float.floatToRawIntBits(event.getRawY());
                if (time < lastEventTime) {
                    return true;
                }
                for (int i = 0; i < recentCount; i++) {
                    if (recentTimes[i] == time && recentActions[i] == action
                            && recentXBits[i] == xBits && recentYBits[i] == yBits) {
                        return true;
                    }
                }
                recentTimes[recentIndex] = time;
                recentActions[recentIndex] = action;
                recentXBits[recentIndex] = xBits;
                recentYBits[recentIndex] = yBits;
                recentIndex = (recentIndex + 1) % RECENT_EVENTS;
                if (recentCount < RECENT_EVENTS) {
                    recentCount++;
                }
                lastEventTime = time;
                return false;
            }
        }
    }
}
