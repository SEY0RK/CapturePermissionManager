package com.seyork.capturemanager;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {

    private static final int REQ_SHIZUKU = 1001;

    private TextView tvStatus, tvFooter;
    private Button btnShizuku;
    private EditText etSearch;
    private ListView listView;

    private final List<AppInfo> allApps = new ArrayList<>();
    private final List<AppInfo> shownApps = new ArrayList<>();
    private AppAdapter adapter;

    private final Shizuku.OnRequestPermissionResultListener permListener =
            (requestCode, grantResult) -> {
                if (requestCode == REQ_SHIZUKU) {
                    runOnUiThread(() -> {
                        if (grantResult == PackageManager.PERMISSION_GRANTED) {
                            Toast.makeText(this, "Shizuku 授权成功", Toast.LENGTH_SHORT).show();
                            updateShizukuStatus();
                            loadModes();
                        } else {
                            Toast.makeText(this, "Shizuku 授权被拒绝", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tv_status);
        tvFooter = findViewById(R.id.tv_footer);
        btnShizuku = findViewById(R.id.btn_shizuku);
        etSearch = findViewById(R.id.et_search);
        listView = findViewById(R.id.list_apps);

        adapter = new AppAdapter();
        listView.setAdapter(adapter);

        try {
            Shizuku.addRequestPermissionResultListener(permListener);
        } catch (Throwable ignored) {
        }

        btnShizuku.setOnClickListener(v -> handleShizukuButton());
        findViewById(R.id.btn_refresh).setOnClickListener(v -> {
            loadModes();
            Toast.makeText(this, "已刷新", Toast.LENGTH_SHORT).show();
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { applyFilter(); }
        });

        listView.setOnItemClickListener((parent, view, position, id) -> {
            AppInfo app = shownApps.get(position);
            showAppDialog(app);
        });

        updateShizukuStatus();
        loadApps();
    }

    @Override
    protected void onDestroy() {
        try {
            Shizuku.removeRequestPermissionResultListener(permListener);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    /** 根据 Shizuku / root 状态更新顶部提示和主按钮行为 */
    private void updateShizukuStatus() {
        if (Shizuku.pingBinder()) {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                tvStatus.setText("✓ 已就绪：可以管理截图权限");
                tvStatus.setTextColor(0xFF2E7D32);
                btnShizuku.setVisibility(View.GONE);
                tvFooter.setText("通道：Shizuku（无需 root）");
                loadModes();
                return;
            } else {
                tvStatus.setText("! 需要授权 Shizuku");
                tvStatus.setTextColor(0xFF9C6B00);
                btnShizuku.setText("申请 Shizuku 授权");
                btnShizuku.setVisibility(View.VISIBLE);
            }
        } else if (ShellExecutor.rootAvailable()) {
            tvStatus.setText("✓ 已就绪：使用 root 通道");
            tvStatus.setTextColor(0xFF2E7D32);
            btnShizuku.setVisibility(View.GONE);
            tvFooter.setText("通道：root");
            loadModes();
            return;
        } else {
            tvStatus.setText("! 未安装/未运行 Shizuku");
            tvStatus.setTextColor(0xFFB3261E);
            btnShizuku.setText("打开 Shizuku 或应用市场");
            btnShizuku.setVisibility(View.VISIBLE);
        }
    }

    private void handleShizukuButton() {
        if (Shizuku.pingBinder()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Shizuku.requestPermission(REQ_SHIZUKU);
            }
        } else {
            // 尝试跳转 Shizuku，失败则打开应用市场搜索页
            Intent intent = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
            if (intent == null) {
                intent = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/RikkaApps/Shizuku/releases"));
            }
            try {
                startActivity(intent);
            } catch (Throwable t) {
                Toast.makeText(this, "请先安装 Shizuku", Toast.LENGTH_SHORT).show();
            }
        }
    }

    /** 读取所有已安装应用，自动化脚本类排最前 */
    private void loadApps() {
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            List<AppInfo> tmp = new ArrayList<>();
            List<PackageInfo> packages = pm.getInstalledPackages(0);
            for (PackageInfo pi : packages) {
                ApplicationInfo ai = pi.applicationInfo;
                if (ai == null) continue;
                // 过滤掉没有启动入口的纯框架/系统进程
                if (ai.loadLabel(pm) == null) continue;
                String label = ai.loadLabel(pm).toString();
                Drawable icon = ai.loadIcon(pm);
                tmp.add(new AppInfo(label, pi.packageName, icon));
            }
            Collections.sort(tmp, (a, b) -> {
                boolean ka = a.isKnownCaptureApp(), kb = b.isKnownCaptureApp();
                if (ka && !kb) return -1;
                if (!ka && kb) return 1;
                return a.label.compareToIgnoreCase(b.label);
            });

            runOnUiThread(() -> {
                allApps.clear();
                allApps.addAll(tmp);
                applyFilter();
                loadModes();
            });
        }, "load-apps").start();
    }

    /** 用一条命令查询所有应用的 PROJECT_MEDIA 状态 */
    private void loadModes() {
        ShellExecutor.exec(AppOps.queryAllCmd(), (ok, output) -> {
            if (!ok && "NO_PRIVILEGE".equals(output)) {
                runOnUiThread(() -> Toast.makeText(this,
                        "无可用权限：请授权 Shizuku 或复制 ADB 命令", Toast.LENGTH_LONG).show());
                return;
            }
            Map<String, String> modes = AppOps.parseAll(output);
            runOnUiThread(() -> {
                for (AppInfo app : allApps) {
                    String m = modes.get(app.pkg);
                    app.mode = (m == null) ? AppOps.MODE_DEFAULT : m;
                }
                adapter.notifyDataSetChanged();
            });
        });
    }

    private void applyFilter() {
        String q = etSearch.getText().toString().trim().toLowerCase();
        shownApps.clear();
        for (AppInfo app : allApps) {
            if (q.isEmpty() || app.label.toLowerCase().contains(q) || app.pkg.toLowerCase().contains(q)) {
                shownApps.add(app);
            }
        }
        adapter.notifyDataSetChanged();
    }

    private void showAppDialog(AppInfo app) {
        String cur;
        if (AppOps.MODE_ALLOWED.equals(app.mode)) cur = getString(R.string.status_allowed);
        else if (AppOps.MODE_IGNORE.equals(app.mode)) cur = getString(R.string.status_denied);
        else cur = getString(R.string.status_ask);

        String extra = "";
        if (ShellExecutor.shizukuReady()) {
            extra = "\n\nADB 备用命令（电脑执行）：\nadb shell " + AppOps.grantCmd(app.pkg);
        } else {
            extra = "\n\n当前无 Shizuku/root，请复制下面命令在电脑执行：\nadb shell " + AppOps.grantCmd(app.pkg);
        }

        new AlertDialog.Builder(this)
                .setTitle(app.label)
                .setMessage("包名：" + app.pkg + "\n当前状态：" + cur + extra)
                .setPositiveButton(R.string.btn_grant, (d, w) -> runCommand(AppOps.grantCmd(app.pkg), app))
                .setNeutralButton(R.string.btn_revoke, (d, w) -> runCommand(AppOps.revokeCmd(app.pkg), app))
                .setNegativeButton("复制 ADB 命令", (d, w) -> copyAdb(app))
                .show();
    }

    private void copyAdb(AppInfo app) {
        String cmd = "adb shell " + AppOps.grantCmd(app.pkg);
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("adb", cmd));
        Toast.makeText(this, "已复制，可在电脑终端粘贴执行", Toast.LENGTH_SHORT).show();
    }

    private void runCommand(String cmd, AppInfo app) {
        ShellExecutor.exec(cmd, (ok, output) -> runOnUiThread(() -> {
            if (ok) {
                Toast.makeText(this, getString(R.string.done), Toast.LENGTH_SHORT).show();
                app.mode = cmd.contains("allow") ? AppOps.MODE_ALLOWED : AppOps.MODE_DEFAULT;
                adapter.notifyDataSetChanged();
            } else {
                Toast.makeText(this, getString(R.string.failed) + "：" + output, Toast.LENGTH_LONG).show();
            }
        }));
    }

    private class AppAdapter extends BaseAdapter {
        @Override public int getCount() { return shownApps.size(); }
        @Override public Object getItem(int i) { return shownApps.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int i, View convertView, ViewGroup parent) {
            View v = convertView;
            ViewHolder h;
            if (v == null) {
                v = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_app, parent, false);
                h = new ViewHolder();
                h.icon = v.findViewById(R.id.app_icon);
                h.label = v.findViewById(R.id.app_label);
                h.pkg = v.findViewById(R.id.app_pkg);
                h.mode = v.findViewById(R.id.app_mode);
                h.toggle = v.findViewById(R.id.btn_toggle);
                v.setTag(h);
            } else {
                h = (ViewHolder) v.getTag();
            }

            AppInfo app = shownApps.get(i);
            h.icon.setImageDrawable(app.icon);
            h.label.setText(app.label);
            h.pkg.setText(app.pkg);

            if (AppOps.MODE_ALLOWED.equals(app.mode)) {
                h.mode.setText(R.string.status_allowed);
                h.mode.setTextColor(0xFF2E7D32);
                h.toggle.setText(R.string.btn_revoke);
            } else if (AppOps.MODE_IGNORE.equals(app.mode)) {
                h.mode.setText(R.string.status_denied);
                h.mode.setTextColor(0xFFB3261E);
                h.toggle.setText(R.string.btn_grant);
            } else {
                h.mode.setText(R.string.status_ask);
                h.mode.setTextColor(0xFF9C6B00);
                h.toggle.setText(R.string.btn_grant);
            }

            final AppInfo target = app;
            h.toggle.setOnClickListener(vw -> {
                String cmd = AppOps.MODE_ALLOWED.equals(target.mode)
                        ? AppOps.revokeCmd(target.pkg) : AppOps.grantCmd(target.pkg);
                runCommand(cmd, target);
            });
            return v;
        }
    }

    static class ViewHolder {
        ImageView icon;
        TextView label, pkg, mode;
        Button toggle;
    }
}
