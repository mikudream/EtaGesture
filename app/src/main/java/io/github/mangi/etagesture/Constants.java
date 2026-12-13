package io.github.mangi.etagesture;

/** 跨进程共享的固定标识。 */
public final class Constants {
    private Constants() {
    }

    public static final String TAG = "[EtaGesture]";

    /** libxposed RemotePreferences 组名；UI 写入与 Hook 读取必须一致。 */
    public static final String PREFS_GROUP = "eta_gesture";

    /** 双击手势条开关。 */
    public static final String KEY_ENABLED = "enabled";

    /** 唤醒成功后的震动反馈开关。 */
    public static final String KEY_VIBRATE = "vibrate";

    /** 长按手势条唤出 Google 识屏开关。 */
    public static final String KEY_SCREEN_SEARCH = "screen_search";

    public static final String SYSTEM_UI_PACKAGE = "com.android.systemui";

    public static final String ETA_PACKAGE = "io.github.mangi.eta";

    /** Eta 的系统助理桥接 Activity：与长按电源键唤起同一个助手浮窗。 */
    public static final String ETA_ASSIST_ACTIVITY =
            "io.github.mangi.eta.agent.voice.EtaVoiceAssistActivity";

    // ---- Google 识屏（Circle to Search）----

    public static final String GOOGLE_PACKAGE = "com.google.android.googlequicksearchbox";

    /** 长按手势条时 HyperOS 会把识屏请求投递给超级小爱的 VoiceService。 */
    public static final String VOICEASSIST_PACKAGE = "com.miui.voiceassist";

    public static final String XIAOMI_LAUNCHER_PACKAGE = "com.miui.home";

    public static final String XIAOMI_GLOBAL_LAUNCHER_PACKAGE = "com.mi.android.globallauncher";

    /** 系统识屏服务。 */
    public static final String CONTEXTUAL_SEARCH_SERVICE = "contextual_search";

    public static final String CONTEXTUAL_SEARCH_CLASS =
            "com.android.server.contextualsearch.ContextualSearchManagerService";

    /** Google App 暴露的识屏入口 Action。 */
    public static final String CONTEXTUAL_SEARCH_ACTION =
            "android.app.contextualsearch.action.LAUNCH_CONTEXTUAL_SEARCH";

    /** 导航识屏统一使用的 entry point（HyperOS 手势入口为 1）。 */
    public static final int CONTEXTUAL_SEARCH_ENTRYPOINT = 1;

    // ---- Google App 机型伪装（让 Google 认为设备具备一圈即搜资格）----

    public static final String SPOOF_MANUFACTURER = "samsung";
    public static final String SPOOF_BRAND = "samsung";
    public static final String SPOOF_MODEL = "SM-S928B";
    public static final String SPOOF_PRODUCT = "e3s";
    public static final String SPOOF_DEVICE = "e3s";
}
