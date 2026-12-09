package com.seyork.capturemanager;

import java.util.HashMap;
import java.util.Map;

/**
 * 封装 appops 命令：查询/授予/撤销某个应用的 PROJECT_MEDIA（屏幕捕获）权限。
 *
 * 关键点（来自 AOSP MediaProjectionManagerService 源码）：
 * 系统弹窗 MediaProjectionPermissionActivity 在启动前会检查
 * AppOpsManager.OP_PROJECT_MEDIA 是否已是 MODE_ALLOWED。
 * 如果是 allow，系统直接返回 RESULT_OK，不再弹「允许录制/截取屏幕」对话框。
 * 这就把「每次手动点一下」变成「一次授权、长期免弹窗」，而且精确到单个包名。
 */
public final class AppOps {

    public static final String MODE_ALLOWED = "allow";
    public static final String MODE_DEFAULT = "default";
    public static final String MODE_IGNORE = "ignore";
    public static final String MODE_UNKNOWN = "unknown";

    private AppOps() {}

    /** 一次性查询本机所有应用的 PROJECT_MEDIA 状态（只启动一个 shell 进程） */
    public static String queryAllCmd() {
        return "cmd appops get";
    }

    public static String grantCmd(String pkg) {
        return "cmd appops set " + pkg + " PROJECT_MEDIA " + MODE_ALLOWED;
    }

    public static String revokeCmd(String pkg) {
        return "cmd appops set " + pkg + " PROJECT_MEDIA " + MODE_DEFAULT;
    }

    /** 从 `cmd appops get` 的输出里解析出每个包的 PROJECT_MEDIA 模式 */
    public static Map<String, String> parseAll(String output) {
        Map<String, String> result = new HashMap<>();
        if (output == null || output.isEmpty()) return result;

        String currentPkg = null;
        String[] lines = output.split("\\r?\\n");
        for (String raw : lines) {
            String line = raw.trim();
            // 包名行，例如：com.example.app:
            if (line.endsWith(":") && !line.contains(" ") && line.matches("^[A-Za-z0-9_.]+:$")) {
                currentPkg = line.substring(0, line.length() - 1);
                continue;
            }
            // 权限行，例如：PROJECT_MEDIA: allow; time=+5m1s
            if (line.startsWith("PROJECT_MEDIA:") && currentPkg != null) {
                String rest = line.substring("PROJECT_MEDIA:".length()).trim();
                String mode = rest.split(";")[0].trim().split("\\s+")[0];
                result.put(currentPkg, mode);
                currentPkg = null;
            }
        }
        return result;
    }

    /** 单包查询命令，用于刷新单个应用状态 */
    public static String queryOneCmd(String pkg) {
        return "cmd appops get " + pkg + " PROJECT_MEDIA";
    }

    /** 从单包查询输出里解析模式 */
    public static String parseOne(String output) {
        if (output == null || output.isEmpty()) return MODE_UNKNOWN;
        for (String raw : output.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.startsWith("PROJECT_MEDIA:")) {
                String rest = line.substring("PROJECT_MEDIA:".length()).trim();
                return rest.split(";")[0].trim().split("\\s+")[0];
            }
        }
        // 没有任何输出行，通常意味着「未设置」（default）
        if (output.contains("No operations") || output.trim().isEmpty()) return MODE_DEFAULT;
        return MODE_UNKNOWN;
    }
}
