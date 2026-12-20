# 远望 · Yuanwang

[![MITNC-1.0](https://img.shields.io/badge/License-MITNC--1.0-red.svg)](LICENSE)

[English guide](README.en.md) · Android 8.0 及以上 · 中文界面

**每用手机 20 分钟，休息 5 分钟，抬头看看 6 米以外的物体。** 远望按亮屏且解锁的时间累计。例如，阅读 12 分钟后锁屏，再解锁使用 8 分钟，才会触发一次休息。

## 安装与使用

1. 打开本仓库的 **Releases**，在最新正式版的 **Assets** 中下载 [**Yuanwang.apk**](https://github.com/AndromedaObserver/Yuanwang/releases/latest/download/Yuanwang.apk)。已安装旧版时直接覆盖安装，保留原有设置。
2. 打开远望，允许通知，点 **开始护眼**。计时在后台继续，通知栏显示剩余时间。
3. 点 **立即远眺 5 分钟** 可以先试一次。倒计时结束后自动开始下一轮。

| 模式 | 到时间会发生什么 | 所需设置 |
| --- | --- | --- |
| 温和提醒（默认） | 发出通知，可继续使用当前应用 | 允许通知 |
| 强制休息 | 在普通应用上方显示 5 分钟全屏倒计时 | 允许远望显示在其他应用上层。未授权时改用通知 |

息屏、锁屏或检测到通话时暂停，解锁并结束通话后继续。远望通过系统音频模式识别通话，部分语音应用可能无法识别。手机重启前若正在计时，重启后会开始新一轮。手动暂停或结束后不会自动开启。若后台提醒中断，请检查手机的自启动和电池管理设置。

## 更新与隐私

从 1.5.0.0 起，首次打开远望后会自动检查 GitHub Releases，通常每 24 小时一次。后台检查需要联网，可能因系统省电策略而延迟。重新打开应用时会补查。允许通知后，后台发现新版会发送提醒。也可以点 **检查更新**。检查时会下载最新正式版 APK，核对包名、签名和版本号。只有版本更高且签名匹配时才提示安装。安装需要你确认，首次更新可能需要允许远望安装应用。

计时和今日完成次数保存在本机，断网也能使用。更新请求会连接 GitHub 及其下载服务，不上传计时记录或通话内容。无需登录，无广告或分析 SDK。

## 从源码构建

Windows PowerShell，JDK 17（设置 JAVA_HOME），Android SDK Platform 35 和 Build Tools 35。将平台的 android.jar 放到 .tools/android-35/，将构建工具目录内容放到 .tools/android-15/。用自己的签名文件运行以下命令，按提示输入密码。

~~~powershell
./build.ps1 -Repository owner/Yuanwang -KeyStore C:\keys\my-release.jks
~~~

将 owner/Yuanwang 换成发布仓库名。构建会运行测试并生成 build/Yuanwang.apk。后续版本需沿用同一签名、使用四段数字版本号（例如 1.5.0.0 → 1.5.0.1）、递增 versionCode，并把 Yuanwang.apk 上传为最新正式版附件。不要提交签名密钥。

## 许可证

远望采用 [MIT + NO CLAUDE（MITNC-1.0）](LICENSE) 源码可用许可证。除第 2 条列出的 Anthropic 及相关方外，其他人可按条款使用、修改、分发和销售本项目。再分发时请保留版权声明、许可声明和第 2 条的排除条款。独立用户可为自己的用途选择开发工具，具体范围见第 2(c) 条。
