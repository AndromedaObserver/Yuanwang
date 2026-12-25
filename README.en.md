# Yuanwang · 远望

[![MITNC-1.0](https://img.shields.io/badge/License-MITNC--1.0-red.svg)](LICENSE)

[中文说明](README.md) · Android 8.0 or later · Chinese interface

**By default, every 20 minutes, take a 5-minute break and look at something about 20 feet (6 metres) away.** Starting with 1.5.1.5, both timers continue in the background and while the screen is off or locked. Read for 12 minutes and lock your phone for 10 minutes, and you will have 3 minutes left in the break when you unlock.

From 1.5.1.20, open **设置 → 计时时长** (Settings → Timer durations). Enter 1–99 whole minutes each for focus and rest, then tap **保存** (Save). To restore 20 and 5 minutes, tap **恢复默认** and save. During a running or paused cycle, changes apply after the current break finishes. Existing clock alarms are unchanged. To switch immediately, end the cycle, cancel any old alarms in the phone clock and start again.

## Get started

1. Open **Releases** in this repository and download [**Yuanwang.apk**](https://github.com/AndromedaObserver/Yuanwang/releases/latest/download/Yuanwang.apk) from the latest stable release under **Assets**. Install it over an earlier version to keep your settings.
2. Allow notifications and tap **开始护眼** (Start). A persistent notification shows the remaining time while the timer runs in the background.
3. To try a break immediately, tap **立即远眺**. The next cycle starts automatically after the countdown.
4. Tap **设置** (Settings) in the top right to choose a break mode, adjust sound and vibration or check for updates. Open **高级设置** (Advanced) for notifications, screen-off compatibility and diagnostics.

| Mode | What happens | Permission |
| --- | --- | --- |
| 温和提醒 · Gentle (default) | A notification appears without blocking your current app. | Notifications |
| 强制休息 · Strict | A full-screen countdown covers ordinary apps for the configured break. | Display over other apps. Without it, Yuanwang falls back to notifications. |

From 1.5.1.6, sound and vibration settings also apply while locked. On unlock, the timer catches up using elapsed time and counts breaks completed today. Calls pause the timer until they end. Call detection uses Android audio mode and may miss some voice apps. After a reboot, a previously active timer starts a fresh cycle. A paused or stopped timer stays inactive. If reminders stop, check your device’s auto-start and battery settings.

## Sound and vibration

From 1.5.1.0, both modes play the system alarm tone for five seconds and vibrate twice when a break starts and when it finishes automatically. Tap **设置 → 铃声与振动** to choose an alarm tone, restore the system default, turn sound or vibration off, select 3, 5 or 10 seconds, or preview the alert. Playback stops when a call is detected. Alarm volume and Do Not Disturb settings may affect playback. The notification channel displays alerts. Manage sound and vibration separately in the app.

Allow exact scheduling in **设置 → 高级设置 → 闹钟和提醒** (Alarms & reminders). Android may show the next alarm time. Without this access, deep sleep can delay reminders. A brief CPU wake lock supports playback for up to 16 seconds. Pause the timer if you want a quiet night.

From 1.5.1.21, Android schedules break start and finish separately. An alarm receiver can start a dedicated foreground service for playback. Lock-screen tests use the same playback path. Under **设置 → 高级设置 → 锁屏测试与提醒记录**, check alarm volume, start a test and immediately lock the phone. The test runs after 15 seconds without changing the timer. The latest trigger and playback status stay on the device. A playback start does not confirm audible sound.

From 1.5.1.12, **设置 → 高级设置 → 熄屏兼容模式** is on by default on realme phones. An active timer requests a partial wake lock for up to about 25 minutes after screen-off, releasing it on screen-on, pause or call detection. This may increase battery use. Android may still restrict background execution. System alarms remain scheduled beyond the protection window. Expired reminders are skipped even after an entire missed cycle.

From 1.5.1.16, realme users with an active timer may be prompted once to allow an exemption from battery optimization. You can also use **设置 → 高级设置 → 熄屏兼容模式 → 允许后台**. Confirm in Android and check the status on return. If alerts are still late, allow background activity in the app battery settings and try the two-minute test under **锁屏测试与提醒记录**. Exemption may increase battery use and cannot guarantee delivery.

From 1.5.1.17, Yuanwang schedules a separate break-end alarm in advance when exact alarms are allowed. Under **设置 → 高级设置 → 系统时钟备用提醒**, optionally request a timer matching the break duration from a compatible clock app when tapping **立即远眺**. This is off by default and does not run for automatic cycles or silent mode. Both alerts may sound. The external timer continues during calls, pauses and early stops. Dismiss or cancel it in the clock app.

Background jobs also check both deadlines. Local alerts play at most once for the current phase. The timer catches up silently after a full missed cycle, a delay over 60 seconds or when less than 15 seconds remain. Android can delay both alarms and jobs. Diagnostics record when Yuanwang becomes visible or hidden and when timer callbacks run late, without identifying other apps.

## System clock mode (optional, 1.5.1.19)

Enable **设置 → 铃声与振动 → 系统闹钟模式**. Start a cycle and check the built-in clock for “远望 · 开始休息” and “远望 · 休息结束”. Times round up to the next whole minute. Immediate breaks request only the end alarm. The clock controls sound and duration and may require manual dismissal. This mode switches off the older backup timer.

Use 选择时钟应用 to select a clock app. From 1.5.1.22, multiple handlers in the same app count as one. Automatic selection only uses system apps, favoring the system default or a unique built-in clock that can both show and set alarms. When ambiguous, opening Yuanwang during an active timer prompts for a clock and saves the selection. If no clock can be selected, local alerts remain active. Yuanwang tries again each round. On Android 10 and later without overlay access, new background rounds use local alerts until you return. Silent mode skips new requests. Explicit failures and deadlines less than 15 seconds away retain local handling. A sent request suppresses the corresponding local alert. Android may silently block it, so “已请求” does not guarantee creation. If automatic diagnostics are enabled, a request also queues a report.

**Pausing, stopping, taking a call, muting or disabling this mode cannot cancel existing clock alarms.** Remove unwanted Yuanwang alarms in the clock to avoid duplicates after resuming or switching modes.

## realme System Cloner (experimental)

From 1.5.1.14, install Yuanwang only in the main space. Allow notifications, exact alarms and forwarding of main-space notifications to the clone in System Cloner. Start the repeating timer once. When Android reports the main user in the background and sound is enabled, Yuanwang also posts an alarm notification with the default alarm sound at both break boundaries and during tests. If both sounds play, disable the **系统分身闹钟** notification channel.

Start a test under **设置 → 高级设置 → 锁屏测试与提醒记录** and switch within 15 seconds. Delivery depends on background execution, audio policy and notification forwarding. With automatic reporting enabled, returning to the main space queues diagnostics including switch events and notification submission status.

## Updates and privacy

Since 1.5.1.11, **设置 → 高级设置 → 自动回传日志** is off by default and intended for the private repository owner. Create a fine-grained token for AndromedaObserver/Yuanwang-Diagnostics only with Issues read/write access. Paste and verify it in the app. The token stays in app-private storage and needs replacement on expiry. Android queues a report after verification, reminders, skipped late alerts and tests. When online, each upload adds the latest 120 events and system status to private issue #1 as a comment. Disabling removes the local token. Delete uploaded comments separately on GitHub.

**设置 → 高级设置 → 诊断日志** keeps the last 120 events on the device, including timestamps, screen and power states, alarm delays, timer pauses and playback progress. You can preview, copy, share or clear the report. Review it before sharing because timestamps can reveal usage patterns.

Starting with 1.5.1.3, Yuanwang rechecks the selected version and submits a separate Android installation session for your confirmation. If an older build reports that a higher version is installed, open the versioned APK from GitHub Releases to update in place.

Starting with 1.5.1.1, **当前版本** under the home screen title always shows the installed version. The installation prompt lists both the installed and downloaded versions. Reopen Yuanwang after installation to confirm the change.

Use four numeric components for releases (e.g. 1.5.0.0 → 1.5.0.1). Starting with 1.5.0.0, Yuanwang automatically checks GitHub Releases after first launch, normally once every 24 hours. Background checks require a connection and may be delayed by battery settings. Opening the app catches up on overdue checks. From 1.5.1.15, verified downloads prompt for installation on the home or settings screen. Background downloads trigger a notification if allowed and a prompt when you return. After choosing Later, tap the update action at the bottom of Settings to reopen the prompt. Tap **设置 → 检查更新** to check manually. Each check downloads the latest stable APK. Yuanwang verifies its package name and signing certificate and offers installation only for a higher version code. Android asks you to confirm installation. You may need to allow installs from this app first.

The timer works offline. Timer state and daily counts stay on the device. Update requests reach GitHub and its download infrastructure without sending timer records or call content. No account, ads or analytics SDKs are required.

## Build from source

Use Windows PowerShell, JDK 17 with JAVA_HOME set, Android SDK Platform 35 and Build Tools 35. Put android.jar in .tools/android-35/ and the contents of the Build Tools directory in .tools/android-15/. Supply your own keystore and enter the password when prompted.

~~~powershell
./build.ps1 -Repository owner/Yuanwang -KeyStore C:\keys\my-release.jks
~~~

Replace owner/Yuanwang with your release repository. The script runs tests and produces build/Yuanwang.apk. For each update, keep the same signing key, increment versionCode and attach Yuanwang.apk to the latest stable release. Keep the signing key private.

## License

Yuanwang uses the [MIT + NO CLAUDE (MITNC-1.0)](LICENSE) source-available license. You may use, modify, distribute and sell the project under its terms unless you are Anthropic or another party excluded by Section 2. Keep the copyright notice, permission notice and Section 2 exclusions when redistributing the work. Section 2(c) explains how independent users may choose their own tools.
