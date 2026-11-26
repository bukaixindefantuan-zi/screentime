# 屏幕时间 · ScreenTime

> 一个 50 KB 的 Android 小工具：**在别的应用上面，按你设定的间隔提醒「这个应用今天用了多久」**。

不是又一个屏幕时间统计面板——统计面板已经够多了。这个项目只做「提醒」这一层：读系统用量，挑一个你设的节奏（比如每 10 分钟、每 45 分钟），用顶部悬浮条告诉你当前应用今天的累计时长。

## 它和同类项目的区别

| | 看用量 | 周期提醒 | 悬浮条 |
|---|---|---|---|
| 系统「健康使用设备」 | ✅ | ❌ | ❌ |
| F-Droid「屏幕时间」(Atharok) | ✅ | ❌ | ❌ |
| StayFree | ✅ | 阈值提醒（通知） | ❌ |
| AppBlock | ✅ | 到额度阻断 | ❌ |
| Appreciate | ❌ | ✅ | ✅ |
| **本项目** | ✅ | ✅ | ✅ |

## 功能

- **周期提醒**：当前应用「今日累计」每到提醒间隔的整数倍（5、10、20…可自定义 1–240 分钟），在屏幕顶部弹一次
- **悬浮岛**：显示 `微信 今日 1 小时 20 分`，停留时长可设（1–60 秒），点一下能打开 App
- **熄屏/锁屏/桌面不计时、不提醒**
- **忽略名单**：选中的应用不提醒（仍然计入统计）
- **暂停**：15 分钟 / 1 小时 / 到今晚
- **今日面板**：总时长、应用排行（图标 + 占比条）、24 小时分时图
- **深色模式**、无广告、无网络权限、无遥测

## 权限

| 权限 | 用途 | 不给会怎样 |
|---|---|---|
| `PACKAGE_USAGE_STATS`（使用情况访问） | 读系统用量统计，和「健康使用设备」同一份数据 | 面板为空、不会提醒 |
| `SYSTEM_ALERT_WINDOW`（悬浮窗） | 画顶部的悬浮岛 | 提醒只剩通知栏 |
| `FOREGROUND_SERVICE` | 前台服务计时 | 无法后台计时 |
| `POST_NOTIFICATIONS` | 提醒/常驻通知 | 看不到通知 |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 请求加入电池白名单 | 厂商可能冻结后台，提醒不准 |

应用**没有联网权限**，所有数据只在本机 `SharedPreferences` 里。

## 已知限制

- **统计口径**：本项目按「可见时长」算（进前台开始，真正退到后台或熄屏结束）。不同 ROM 的用量统计口径不完全一致，和「健康使用设备」的数字可能有差，属正常现象。
- **厂商保活**：vivo / 小米 / 华为等会冻结前台服务。需要手动把本应用加入自启动 / 后台白名单。看门狗每 15 分钟自检一次，但不能保证被系统拦截的启动一定成功。
- **无障碍方案不可用**：曾尝试用无障碍读「健康使用设备」页面拿它的数字，Android 13+ 对侧载应用封锁了该权限（`允许受限制的设置` 在部分 ROM 上无法开启），已移除。
- 只支持 Android 8.0+（`minSdk 26`），targetSdk 33。

## 构建

不需要 Gradle / Android Studio，用 `javac + d8 + aapt + apksigner` 就能出包，见 [docs/BUILDING.md](docs/BUILDING.md)。

```bash
ANDROID_JAR=/path/to/android.jar D8_JAR=/path/to/d8.jar \
KEYSTORE=~/my.jks bash tools/build.sh
```

## 截图

主界面（今日总时长、应用排行、分时图）：

![主界面](docs/screenshots/main.jpg)

设置页与悬浮岛（顶部那条「微信 今日 3 小时 19 分」就是提醒）：

![设置页与悬浮岛](docs/screenshots/settings.jpg)

## 许可证

[MIT](LICENSE)。注意：如果你要把其他 GPL 项目的代码并进来（比如 F-Droid「屏幕时间」或 Appreciate），必须把本项目也改成 GPL。

## English

A ~50 KB Android utility that reads **system usage stats** and, at a user-defined interval (every 5/10/20/45… minutes of *today's* usage of the app you're in), shows a **floating pill** on top of other apps with that app's daily total. No network permission, no ads, no telemetry. Android 8+ only. Build without Gradle: see [docs/BUILDING.md](docs/BUILDING.md).
