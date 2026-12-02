# 安卓 App 用的液态玻璃（Liquid Glass）实现技能包

一套给 **AI 助手 / 开发者** 用的可复用技能包（Skill Pack）：在**安卓 App** 里实现 Apple 风格的「液态玻璃」效果——**边缘折射 + 内发光 + 轻度模糊**的玻璃质感按钮、卡片、FAB、浮窗。主目标平台是 Android（OpenGL ES / `GLSurfaceView`，纯 Java，无需 NDK）；同一套算法也可移植到 WebGL、Skia/SkSL、Compose。

> 它不是简单的毛玻璃（高斯模糊）。核心是**基于有向距离场（SDF）的折射采样**：玻璃边缘把背后的内容放大、弯曲，形成透镜感；`circleMap(t) = 1 - sqrt(1 - t²)` 是那道标志性的圆形滚降曲线。

## 这是什么 / 不是什么

- ✅ 是：一份**结构化的实现规范**（`SKILL.md` + 4 篇参考），AI 读完就能写出可用的液态玻璃效果；人也可以直接当文档读。
- ✅ 算法平台中立：Android GLES（主）、WebGL、Skia/SkSL、Compose 都能落。
- ❌ 不是：开箱即用的组件库 / SDK，不含可安装的 app 或 demo 工程。

## 文件结构

```
.
├── SKILL.md                              # 技能入口：概念、决策表、TL;DR、自检清单
└── references/
    ├── sdf-refraction.md                 # 核心：SDF 折射数学、circleMap 滚降、折射方向与强度
    ├── glsl-shaders.md                   # 两套可直接用的 GLSL shader（圆角矩形 + 圆弧胶囊），逐行注释
    ├── material-layering.md              # 材质分层：face / fill / rim 的合成顺序与公式
    └── android-gles-recipe.md            # 安卓 OpenGL ES 完整落地步骤（GLSurfaceView，纯 Java，无 NDK）
```

## 使用方法

### 方式一：给支持 Skills 的 AI 助手用（推荐）

把整个 `liquid-glass/` 目录放进工具的技能目录：

| 工具 | 放置位置 |
|---|---|
| Minis（本技能的原始格式） | `/var/minis/skills/liquid-glass/` |
| Claude Code | `~/.claude/skills/liquid-glass/` |
| 其他支持 SKILL.md 的 agent | 参照该工具的 skills 目录约定 |

放好后，AI 在遇到相关任务时会自动加载；也可以直接对它说一句：

> 读一下 liquid-glass 这个技能，然后照它做。

### 方式二：任意 AI 对话直接投喂

把 `SKILL.md` 和 `references/` 里的文件作为附件发给 AI，并附一句：

> 这些是实现液态玻璃的规范，先读完 SKILL.md，再按需读 references，然后完成我下面的任务。

### 方式三：人当文档读

从 `SKILL.md` 开始（有「快速决策」表和 TL;DR），需要公式和代码时再进对应的 `references/*.md`。

## 任务示例（直接这样说）

- 「给安卓 App 做一个液态玻璃的圆形 FAB 按钮，用 OpenGL ES，纯 Java。」
- 「写一个 WebGL 版的液态玻璃卡片，折射参数可调。」
- 「液态玻璃和毛玻璃到底差在哪？用一句话 + 公式讲清楚。」
- 「这个按钮的边缘光看起来像均匀描边，不像 Apple 的液态玻璃，帮我按 rim 的规则改。」

## 核心结论（TL;DR）

- **折射只发生在玻璃边缘**：用 SDF 求像素到玻璃边界的带符号距离 `sd`，在 `[-refractionHeight, 0]` 窄带内按圆滚降曲线把采样点沿 SDF 梯度**向外偏移**，形成透镜效果。
- **`circleMap(t) = 1 - sqrt(1 - t²)`**：边缘折射最强、向内平滑衰减——Apple 观感的关键。
- **材质合成顺序固定**：先 `fill`（折射像 ↔ 直射像的透亮混合），再 `face`（颜色矩阵：黑白提升 + 饱和度重映射）。
- **边缘光（rim）单独绘制**，不塞进折射 shader，保证 GPU/CPU 双后端看到同样的"顶部更亮"高光。
- **性能瓶颈在"取景"**：折射需要看见玻璃背后的内容；低版本 Android 要每帧快照背后页面成纹理，成本随页面复杂度上升。

## 来源与免责

- 算法逆向自一款真实上架的 Android 手表客户端（HiWear For Watch，`com.hiwear.watchclient`），其 `GlassEglManager` 与 shader 源码保留了完整公式和中英双语注释；本技能将其整理成规范。
- 本仓库输出的是**参考实现**。请只复现算法本身，不要照抄任何闭源 App 的资源、图形或商标；用于自己的产品时请自行做性能与合规评估。
