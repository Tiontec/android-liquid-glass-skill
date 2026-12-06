# liquid-glass-android · Android 液态玻璃演示源码技能包 v2.0.0

用户实测确认可用的液态玻璃 Android 演示 App 的**完整源码包**：AGSL shader 逐字取自 AndroidLiquidGlass（backdrop）库，纯 Java、无 Gradle 流水线，手机本地可重打 APK。

## v2.0.0 变更（全玻璃 UI）

- **所有 UI 都是玻璃**：控制面板、滑杆轨道与滑块、开关、按钮全部用同一套原版折射 shader 渲染——滑块是一颗会折射背景的玻璃珠，开关旋钮是滑动的玻璃圆。
- `MainActivity` 缩为 17 行（全屏 + 一个 View）；`GlassDemoView` 扩到 ~485 行，内置面板布局/命中测试/滑杆-开关-按钮交互与旋钮缓动动画。
- 新增设计决策 §12「全玻璃 UI 设计」（控件玻璃化套路 + 已知限制：UI 玻璃采样的是背景位图，不含其下层 UI——生产用 backdrop 的 LayerBackdrop 分层）。
- 已知行为：旋转屏幕会重置参数（控件状态在 View 内，重建布局即重置）。

## 快速索引

- **SKILL.md** —— 入口：复用三姿势（嵌现有 App / 重打 demo / 改观感）、参数观感表、验收清单
- **references/design-decisions.md** —— ★ 全部设计决策：坐标契约（offset/负值约定）、shader 生命周期、交互、背景、降级、许可
- **references/build-no-gradle.md** —— 六步构建流水线 + 依赖镜像实录（哪些 URL 通、robolectric 为何不能喂 aapt2）
- **app/** —— 可构建工程（`bash build.sh` 即出 APK；keystore 口令 android/android）
- **shaders/*.agsl** —— 原版 shader 可读版（SDF / 折射 / 色散 / 高光）

## 来源与版本

| 项 | 值 |
|---|---|
| shader 来源 | AndroidLiquidGlass (backdrop) `internal/Shaders.kt`，快照 commit `e09a0cb`（2026-12-02），Apache-2.0 (c) 2025 Kyant |
| 参数默认值 | 库内 LiquidButton：`blur + lens(12dp, 24dp)`、HighlightStyle.Default（白 50%, 45°, falloff 1） |
| demo 构建 | minSdk 28 / target 34 / Java 11 字节码 / D8 desugar；APK ~37KB |
| 实测 | 用户 Android 真机确认：卡片与圆形玻璃折射正常，拖拽实时（v2 修复 offset 契约 bug） |

## 与其他玻璃技能包

- `liquid-glass`：折射算法规（SDF + circleMap 数学）
- `liquid-glass-web`：WebGL / CSS 网页版
- `liquid-glass-compose`：Compose/KMP 全量库源码（本包 shader 的出处）
- **本包**：Android 原生 RuntimeShader 路线，轻量可嵌（无 Compose 依赖）
