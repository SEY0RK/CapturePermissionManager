package com.seyork.capturemanager;

import android.content.pm.PackageManager;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;

import rikka.shizuku.Shizuku;

/**
 * 以高权限执行 shell 命令，两条通道按优先级自动选择：
 *  1) Shizuku（推荐，无需 root）
 *  2) root / su（兜底）
 * 两条都没有时返回失败，调用方据此提示用户走 ADB 命令。
 */
public final class ShellExecutor {

    public interface Callback {
        void onResult(boolean ok, String output);
    }

    private ShellExecutor() {}

    /** Shizuku 是否可用（服务运行中 + 已授权） */
    public static boolean shizukuReady() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 设备是否有 root */
    public static boolean rootAvailable() {
        Process p = null;
        try {
            p = Runtime.getRuntime().exec("su");
            DataOutputStream os = new DataOutputStream(p.getOutputStream());
            os.writeBytes("id\nexit\n");
            os.flush();
            os.close();
            String out = readAll(p);
            p.waitFor();
            return out.contains("uid=0");
        } catch (Throwable t) {
            return false;
        } finally {
            if (p != null) p.destroy();
        }
    }

    /** 异步执行命令，自动选通道 */
    public static void exec(final String command, final Callback callback) {
        if (shizukuReady()) {
            execViaShizuku(command, callback);
        } else if (rootAvailable()) {
            execViaRoot(command, callback);
        } else {
            callback.onResult(false, "NO_PRIVILEGE");
        }
    }

    private static void execViaShizuku(final String command, final Callback callback) {
        new Thread(() -> {
            Process p = null;
            try {
                p = Shizuku.newProcess(new String[]{"sh"}, null, null);
                OutputStream os = p.getOutputStream();
                os.write((command + "\nexit\n").getBytes("UTF-8"));
                os.flush();
                os.close();
                String out = readAll(p);
                int code = p.waitFor();
                callback.onResult(code == 0, out);
            } catch (Throwable t) {
                callback.onResult(false, String.valueOf(t.getMessage()));
            } finally {
                if (p != null) p.destroy();
            }
        }, "shell-shizuku").start();
    }

    private static void execViaRoot(final String command, final Callback callback) {
        new Thread(() -> {
            Process p = null;
            try {
                p = Runtime.getRuntime().exec("su");
                DataOutputStream os = new DataOutputStream(p.getOutputStream());
                os.writeBytes(command + "\nexit\n");
                os.flush();
                os.close();
                String out = readAll(p);
                int code = p.waitFor();
                callback.onResult(code == 0, out);
            } catch (Throwable t) {
                callback.onResult(false, String.valueOf(t.getMessage()));
            } finally {
                if (p != null) p.destroy();
            }
        }, "shell-root").start();
    }

    private static String readAll(Process p) {
        StringBuilder sb = new StringBuilder();
        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            // 合并错误流，便于排错
            BufferedReader err = new BufferedReader(new InputStreamReader(p.getErrorStream()));
            while ((line = err.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } catch (IOException ignored) {
        }
        return sb.toString();
    }
}
