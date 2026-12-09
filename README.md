# 截图权限管理器

一键管理「屏幕捕获」权限（Android AppOps 的 `PROJECT_MEDIA`），专门解决自动化脚本每天第一次运行都要手点截图授权弹窗的麻烦。

## 为什么需要它

AutoX.js 的 `requestScreenCapture()` 会触发系统的录制屏幕确认弹窗。这个权限本质是 AppOps 的 `PROJECT_MEDIA` 项，系统弹窗在启动前会检查它：

- 如果是 `allow` → 直接放行，**不再弹窗**
- 否则 → 每次都弹「允许截取/录制屏幕」，且不同系统强度不同

本应用把「手动点弹窗」变成「给指定包名写一次 `allow`」：

- **精确到单个应用**：只给 AutoX.js 授权，不给全部应用，更安全
- **一次授权长期有效**：重启、杀进程都不失效
- **免 root**：走 Shizuku，不需要完整 root

## 使用方法

1. 手机安装 [Shizuku](https://github.com/RikkaApps/Shizuku) 并按其说明激活（无线调试或 root 启动都行）。
2. 安装本应用，打开后点「申请 Shizuku 授权」。
3. 在列表里搜索 **AutoX.js**（已自动排在前面），点「授予截图权限」。
4. 之后脚本的 `requestScreenCapture()` 不再弹窗。

> 注意：真正需要截图权限的是调用截屏 API 的**自动化工具本身**（AutoX.js），不是起点读书。列表里已把常见自动化工具排到最前。

没有 Shizuku 也没 root？每个应用的详情弹窗里都有「复制 ADB 命令」，在电脑终端执行一次即可：

```
adb shell cmd appops set org.autojs.autojspro PROJECT_MEDIA allow
```

## 隐私与安全

- 无联网、无上传、无数据存储。
- 只通过 Shizuku/root 执行 `appops` 命令，权限精确到包名。
- 撤销权限、恢复默认都在界面上一键完成。

## 构建

代码在 GitHub Actions 云端构建。签名密钥存放于仓库 Secrets，取不到密钥时构建直接失败（不会生成新密钥，避免旧包无法升级）。构建后自动校验证书 SHA-256 指纹。

证书指纹：`1F:AE:34:5B:DD:69:90:B5:45:0C:22:3A:D2:E3:50:DF:0C:51:CE:55:D7:09:28:09:D5:C0:BD:50:F2:3F:BD:75`

（无冒号形式：`1fae345bdd6990b5450c223ad2e350df0c51ce55d7092809d5c0bd50f23fbd75`）
