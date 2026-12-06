# 安卓 App 用的液态玻璃（Liquid Glass）实现技能包

> 📦 **全部打包下载**：见右侧 [Releases（出版）](https://github.com/Tiontec/android-liquid-glass-skill/releases/tag/v2.0.0)——源码 zip、演示 APK、演示视频都在那里。

一套给 **AI 助手 / 开发者** 用的可复用技能包（Skill Pack）：在**安卓 App** 里实现 Apple 风格的「液态玻璃」效果——**边缘折射 + 内发光 + 轻度模糊**的玻璃质感按钮、卡片、FAB、浮窗。

> 它不是简单的毛玻璃（高斯模糊）。核心是**基于有向距离场（SDF）的折射采样**：玻璃边缘把背后的内容放大、弯曲，形成透镜感；`circleMap(t) = 1 - sqrt(1 - t²)` 是那道标志性的圆形滚降曲线。

## 两种方案（按需选）

| | 方案一：自研 SDF 折射（本仓库原有） | 方案二：Compose 源码包（[compose-skill/](compose-skill/)） |
|---|---|---|
| 做法 | 从零写 GLSL：SDF 折射 + circleMap + 材质分层，落在 OpenGL ES | 用三个成熟开源库拼装：**backdrop（折射透镜核心）+ haze（毛玻璃/材质）+ Shapes（平滑圆角）** |
| 技术栈 | `GLSurfaceView` + GLES，纯 Java，无依赖 | Jetpack Compose / Compose Multiplatform（Kotlin） |
| 适合 | 想完全掌控算法、任何 View 体系都能挂 | Compose 项目；想复刻网易云第三方客户端 **Kanade** 的液态玻璃观感 |
| 授权 | 自研算法（参考实现） | 三库均 Apache-2.0（可商用闭源，分发保留 LICENSES） |

同源技能：[web-liquid-glass-skill](https://github.com/Tiontec/web-liquid-glass-skill)（网页版）、[lucida-wave-skill](https://github.com/Tiontec/lucida-wave-skill)（波浪转场）。

原始 zip 直接下载：[liquid-glass-多种方案-skill-.zip](liquid-glass-多种方案-skill-.zip)（方案二 · Compose 源码包）· [liquid-glass-skill.zip](liquid-glass-skill.zip)（方案一 · 自研 GLES）——点开按 Download 即可。

原始 zip 直接下载：[liquid-glass-多种方案-skill-.zip](liquid-glass-多种方案-skill-.zip)（方案二 · Compose 源码包）· [liquid-glass-skill.zip](liquid-glass-skill.zip)（方案一 · 自研 GLES）· [liquid-glass-android-skill-2.0.0.zip](liquid-glass-android-skill-2.0.0.zip)（演示 App 源码包）——点开按 Download 即可。

## 文件结构

```
.
├── README.md
├── SKILL.md                              # 方案一技能入口：概念、决策表、TL;DR、自检清单
├── references/                           # 方案一参考（4 篇）
│   ├── sdf-refraction.md                 # 核心：SDF 折射数学、circleMap 滚降、折射方向与强度
│   ├── glsl-shaders.md                   # 两套可直接用的 GLSL shader（圆角矩形 + 圆弧胶囊），逐行注释
│   ├── material-layering.md              # 材质分层：face / fill / rim 的合成顺序与公式
│   └── android-gles-recipe.md            # 安卓 OpenGL ES 完整落地步骤（GLSurfaceView，纯 Java，无 NDK）
└── compose-skill/                        # 方案二：Compose 源码包（Kanade 同款三库组合）
    ├── SKILL.md                          # 入口：三条实现路线、源码地图、用法、验收、合规
    ├── README.md                         # 快照信息（三库 commit 与 Kanade 所用版本对照）
    ├── LICENSES/                         # Apache-2.0 原文 ×3（分发时必须保留）
    └── source/
        ├── AndroidLiquidGlass/           # backdrop 库：折射透镜核心 + KMP demo
        ├── haze/                         # haze / haze-materials / haze-glass：毛玻璃与材质
        └── Shapes/                       # 平滑圆角形状库
```

## 可直接运行的演示 App（v2.0.0 · 全玻璃 UI）

一个**已经构建好、真机验证过**的安卓液态玻璃演示（shader 逐字取自 backdrop 库，AGSL/RuntimeShader，纯 Java）。**v2.0.0：全部 UI 都是液态玻璃**——底部控制面板、滑杆（玻璃轨道 + 玻璃珠）、开关（玻璃旋钮）、重置按钮，与演示卡片共用同一套折射 shader。

**看效果**：▶️ [无声演示视频](videos/液态玻璃-2.0.0-演示.mp4)（GitHub 点开即播）

**直接安装**：[com.kyant.demo.liquidglass.apk](com.kyant.demo.liquidglass.apk)（debug 签名，允许未知来源后直接装）

**整包下载**：[liquid-glass-android-skill-2.0.0.zip](liquid-glass-android-skill-2.0.0.zip) · 源码在 [android-skill-2.0.0/](android-skill-2.0.0/)

包里有什么：

| 路径 | 内容 |
|---|---|
| `app/` | 完整可构建工程：4 个 Java 源码 + Manifest + res + `build.sh` + debug.keystore（密码 android/android） |
| `app/…/GlassShaders.java` | AGSL 字符串常量（原版 shader：SDF、折射、色散、高光） |
| `app/…/GlassDemoView.java` | 渲染 + 全玻璃 UI（面板/滑杆/开关/按钮、命中测试、交互） |
| `app/…/BackdropPainter.java` | 背景画师：渐变/条纹/棋盘/彩色圆/亮线/大字 |
| `shaders/*.agsl` | 4 个 AGSL shader 纯文本（可读版） |
| `references/design-decisions.md` | ★ 全部设计决策：坐标契约、负值约定、shader 生命周期、降级策略 |
| `references/build-no-gradle.md` | 无 Gradle 构建流水线（aapt2 → javac → D8 → zipalign → apksigner）+ 依赖镜像实录 |

三种用法：**A. 嵌进现有 App**（只需 `GlassShaders.java` + 玻璃绘制逻辑，要求 Android 13+，低版本自动降级半透明）；**B. 重打 APK**（`cd app && bash build.sh`，手机本地就能编）；**C. 改观感**（参数集中在 `GlassDemoView` 与面板，默认值 = 库内 `LiquidButton` 的 `lens(12dp, 24dp)`）。

## 使用方法

### 方案一（自研 GLES）

把 `SKILL.md` 和 `references/` 放进工具的技能目录（Minis：`/var/minis/skills/liquid-glass/`；Claude Code：`~/.claude/skills/liquid-glass/`），或直接把文件投喂给 AI；人也可以直接当文档读。

### 方案二（Compose 源码包）

进 [compose-skill/](compose-skill/) 读 `SKILL.md`，按三条路线选：

1. **Maven 依赖（最稳）**：gradle 引 `io.github.kyant0:backdrop` + `dev.chrisbanes.haze:haze(-materials)` + `io.github.kyant0:shapes`，直接可用。
2. **源码并入**：把 `source/` 里对应模块拷进自己工程，可改 shader、定制折射观感。
3. **只抄思路**：读 `Lens.kt` + `Shaders.kt` 的 AGSL 折射公式，移植到非 Compose 平台（可与方案一的 GLES/WebGL 版配合）。

要逐像素对齐 Kanade 2.3 的观感就锁旧版本（backdrop 1.0.6 / haze 1.7.2 / shapes 1.2.0，对照表见 compose-skill/README.md）；要最佳效果就用源码快照。

## 任务示例（直接这样说）

- 「给安卓 App 做一个液态玻璃的圆形 FAB 按钮，用 OpenGL ES，纯 Java。」→ 方案一
- 「我在写 Compose 应用，要复刻 Kanade 那种液态玻璃底部播放条。」→ 方案二
- 「写一个 WebGL 版的液态玻璃卡片，折射参数可调。」→ 见网页版仓库
- 「液态玻璃和毛玻璃到底差在哪？用一句话 + 公式讲清楚。」

## 核心结论（TL;DR）

- **折射只发生在玻璃边缘**：用 SDF 求像素到玻璃边界的带符号距离 `sd`，在 `[-refractionHeight, 0]` 窄带内按圆滚降曲线把采样点沿 SDF 梯度**向外偏移**，形成透镜效果。
- **`circleMap(t) = 1 - sqrt(1 - t²)`**：边缘折射最强、向内平滑衰减——Apple 观感的关键。
- **材质合成顺序固定**：先 `fill`（折射像 ↔ 直射像的透亮混合），再 `face`（颜色矩阵：黑白提升 + 饱和度重映射）。
- **边缘光（rim）单独绘制**，不塞进折射 shader，保证 GPU/CPU 双后端看到同样的"顶部更亮"高光。
- **性能瓶颈在"取景"**：折射需要看见玻璃背后的内容；低版本 Android 要每帧快照背后页面成纹理，成本随页面复杂度上升。

## 来源与免责

- 方案一：算法逆向自一款真实上架的 Android 手表客户端（HiWear For Watch，`com.hiwear.watchclient`），其 `GlassEglManager` 与 shader 源码保留了完整公式和中英双语注释；本技能将其整理成规范。
- 方案二：三个开源库均为 **Apache-2.0**（AndroidLiquidGlass © Kyant0、haze © Chris Banes、Shapes © Kyant0，快照 commit 见 compose-skill/README.md）；Kanade 本体仓库已归档且无 LICENSE，**不要**复制其源码，只复现三库组合。
- 本仓库输出的是**参考实现**。请只复现算法本身，不要照抄任何闭源 App 的资源、图形或商标；用于自己的产品时请自行做性能与合规评估。
