package com.seyork.capturemanager;

import android.graphics.drawable.Drawable;

/** 列表里一个应用的数据 */
public class AppInfo {
    public String label;
    public String pkg;
    public Drawable icon;
    public String mode = AppOps.MODE_UNKNOWN;

    // 已知会自动调用截屏的自动化工具，优先排在前面
    public static final String[] KNOWN_CAPTURE_APPS = {
            "org.autojs.autojs",          // AutoX.js 开源版
            "org.autojs.autojspro",       // AutoX.js 专业版
            "com.stardust.autojs",        // 旧版 Auto.js
    };

    public AppInfo(String label, String pkg, Drawable icon) {
        this.label = label;
        this.pkg = pkg;
        this.icon = icon;
    }

    public boolean isKnownCaptureApp() {
        for (String k : KNOWN_CAPTURE_APPS) {
            if (k.equals(pkg)) return true;
        }
        // 模糊匹配，覆盖各种改包名版本
        String lower = pkg.toLowerCase();
        return lower.contains("autojs") || lower.contains("auto.js") || lower.contains("autox");
    }
}
