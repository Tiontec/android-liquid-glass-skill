---
name: liquid-glass-android
description: 可直接构建运行的 Android 液态玻璃演示 App 完整源码（RuntimeShader + AGSL，shader 逐字取自 AndroidLiquidGlass/backdrop 库）。含全部设计决策文档：坐标契约、负值约定、shader 生命周期、降级策略、无 Gradle 构建流水线（aapt2+javac+D8+镜像依赖）。用于「在现有 Android App 里嵌液态玻璃」「复刻这个演示」「理解 RuntimeShader 玻璃渲染的工程细节」。
whenToUse: The user wants the runnable Android liquid-glass demo, to embed AGSL liquid-glass rendering into an Android app, or to rebuild/distribute this exact APK.
---

# 液态玻璃 · Android 演示 App 源码包（v2.0.0 · 全玻璃 UI）

这是验证可用的液态玻璃 Android 演示（用户已实测确认效果）的**完整源码技能包**。shader 逐字取自 `liquid-glass-compose` 技能包（AndroidLiquidGlass/backdrop 库，Apache-2.0），工程为**纯 Java + 无 Gradle 流水线**（aapt2 → javac → D8 → zipalign → apksigner），手机本地就能重打 APK。

**v2.0.0：全部 UI 都是液态玻璃**——底部控制面板、滑杆（轨道是玻璃细条、滑块是玻璃珠）、开关（玻璃旋钮滑动）、重置按钮，与演示卡片/圆钮共用同一套折射 shader。

## 包内容

| 路径 | 内容 |
|---|---|
| `app/` | **完整可构建工程**：4 个 Java 源码 + Manifest + res + `build.sh` + debug.keystore（密码 android/android） |
| `shaders/*.agsl` | 原版 AGSL shader 纯文本：SDF、折射、色散、高光（可读版，`GlassShaders.java` 的来源） |
| `references/design-decisions.md` | ★ **全部设计决策**：坐标契约、负值约定、shader 生命周期、交互/降级/背景设计 |
| `references/build-no-gradle.md` | 无 Gradle 构建流水线 + 依赖镜像获取实录（哪些通哪些不通） |
| `LICENSES/` | Apache-2.0 原文（分发必须保留） |

## 四个源码文件分工

| 文件 | 职责 | 行数约 |
|---|---|---|
| `GlassShaders.java` | AGSL 字符串常量（原版 shader + 适配说明） | 217 |
| `GlassDemoView.java` | 渲染 + **全玻璃 UI**：演示形状、玻璃面板/滑杆/开关/按钮、命中测试、交互 | ~485 |
| `BackdropPainter.java` | 背景画师：渐变/条纹/棋盘/彩色圆/亮线/大字 | ~73 |
| `MainActivity.java` | 全屏挂一个 View（面板已内置 View 内） | 17 |

## 快速复用（三种姿势）

### A. 嵌进现有 App（最常见）

只需两个类：`GlassShaders.java` + 把 `GlassDemoView` 里的玻璃绘制逻辑抽走（或直接用整个 View）。前置条件：

1. `Build.VERSION.SDK_INT >= 33`（`RuntimeShader`/AGSL），以下降级为半透明面板（代码已内置）。
2. 你要有一个"背后内容"：demo 用全屏 `Bitmap` → `BitmapShader`；接你自己的内容用 `View` 绘制缓存（`getDrawingCache` 思路）或 `PixelCopy`。
3. 玻璃绘制三步（详见 `design-decisions.md` §2-§4）：**path in view coords + `offset=-(left,top)` + `refractionAmount` 传负值**。

### B. 直接重打这个 demo

```bash
cd app && bash build.sh     # 依赖见 references/build-no-gradle.md（android.jar + r8.jar 各一次）
```

### C. 改观感

参数都集中在 `GlassDemoView` 字段与 `MainActivity` 面板，默认值 = 库内 `LiquidButton` 的 `lens(12dp, 24dp)`。改 shader 就编辑 `GlassShaders.java`（规则见 `design-decisions.md` §5）。

## 实测参数观感（已验证）

| 参数 | 默认 | 玩法 |
|---|---|---|
| 折射带宽 refractionHeight | 12dp | 拉到 30+ 变"厚镜片"，降到 4 近似薄边 |
| 折射强度 refractionAmount | 24dp | 0=纯透，40+ 边缘明显放大弯曲 |
| 圆角 cornerRadius | 28dp | 拉满 = 胶囊/圆（FAB 就是这么来的） |
| 色散 chromaticAberration | 0.5 | 彩虹边；0 = 无色散（shader 换成无色散版） |
| 深度 depthEffect | off | on 后边缘有凸透镜"鼓"感 |
| 高光 | on | 白 50%，45°，falloff 1（HighlightStyle.Default） |

## 验收自检（发布前过一遍）

- [ ] 玻璃**中心通透**（亮线笔直），**只有边缘一圈折射**把亮线掰弯——出现"双重折射环"= offset 契约被破坏（§2.2）。
- [ ] 拖动玻璃，折射内容实时跟随（不跟 = content 坐标映射错了）。
- [ ] 卡片与圆形 FAB 都正常（圆 = cornerRadii 拉满，同一 shader）。
- [ ] Android 13+ 真机折射生效；Android 12 及以下不崩溃、显示降级面板。
- [ ] 旋转/分屏后玻璃位置正确（View 尺寸变化会重建背景与 shader）。

## 许可

- shader 来源：AndroidLiquidGlass（backdrop）—— Apache-2.0，`(c) 2025 Kyant`。分发保留 `LICENSES/`。
- demo 其余代码：可自由使用修改。
- 相关技能包：`liquid-glass`（算法规）/ `liquid-glass-web`（网页版）/ `liquid-glass-compose`（Compose 全量源码）。
