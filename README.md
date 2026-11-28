# 拾刻 SHIKE

面向 Android 的专注计时与习惯记录 App。首轮原生版本已打通五个页签和专注记录流程，并在 Android API 37 模拟器上完成锁屏续计、暂停和统计一致性验收。

| 目录 | 内容 |
| --- | --- |
| [android/](android/) | 原生 Android 源码和构建脚本 |
| [docs/](docs/) | 产品设计说明、界面与品牌素材、状态机、验收标准和证据 |
| [拾刻专注原型/](拾刻专注原型/) | 浏览器中的专注交互原型，打开 index.html 即可体验 |

[构建与模拟器复测](android/README.md) · [产品设计与验收文档索引](docs/README.md)

## 开发目录约定

| 路径 | 用途 |
| --- | --- |
| `android/src/main/java/cn/shike/focus/` | App 入口和原生源码。新增页面放在 `ui/`，页签和返回规则放在 `navigation/`，计时与打卡业务规则放在 `domain/`，本地持久化放在 `data/local/`。 |
| `android/src/main/res/` | 原生资源。`drawable/` 放图标和图形，`values/` 放字符串、颜色和主题。 |
| `android/src/test/` | JVM 单元测试，例如倒计时和统计口径。 |
| `android/src/androidTest/` | 设备或模拟器测试，例如切页、锁屏和记录恢复。 |
| `docs/architecture/decisions/` | 有取舍的技术决策及其背景。 |
| `docs/releases/` | 各版本的变更说明和发布记录。 |

空目录由 `.gitkeep` 保留。测试目录和资源目录为后续接入预留，当前本地构建入口见 Android 构建说明。
