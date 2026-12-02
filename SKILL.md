---
name: liquid-glass
description: 实现「液态玻璃 / Liquid Glass」视觉效果（Apple 风格的 SDF 折射玻璃按钮、卡片、浮窗）。基于真实逆向自一款 Android 手表客户端（HiWear）的完整算法：有向距离场(SDF)折射 + circleMap 圆形滚降 + 材质分层(face/fill/rim) + GPU(OpenGL ES)/CPU 双后端。Use when the user asks for a liquid-glass / frosted-glass / Apple-glass button, card, FAB, or surface. 当用户要「液态玻璃」「毛玻璃」「Apple 玻璃」按钮/卡片/FAB/浮窗效果时使用。
whenToUse: The user wants a "liquid glass", "frosted glass", "Apple glass", or refraction-based glass UI element (button, FAB, card, surface) — most commonly in Android (GLES), but the SDF-refraction algorithm is platform-neutral and can be ported to WebGL, Compose, Flutter, or Skia.
---

# 液态玻璃（Liquid Glass）实现技能

本技能教你复现 Apple 的「液态玻璃」观感——一种**边缘折射 + 内发光 + 轻度模糊**的玻璃质感。它不是简单的毛玻璃（高斯模糊），核心是**基于有向距离场（SDF）的折射采样**。

> 算法来源：从一款真实上架 Android 应用（HiWear For Watch，`com.hiwear.watchclient`）逆向得到。其 `GlassEglManager` / shader 源码里保留了完整公式和中英双语注释。本技能把结论整理成可直接照做的规范。

## 读完本技能后，你应当能做到

1. 说出液态玻璃与毛玻璃的本质区别（折射 vs 纯模糊）。
2. 用 SDF 描述"圆角矩形"和"圆形/胶囊"两种玻璃面的形状，并据此做折射。
3. 完整写出 GLSL / SkSL 折射 shader，并说出每个 uniform 的含义。
4. 把同一套算法落到 Android OpenGL ES 上（本技能的主目标平台）。

## 必读参考（按顺序）

1. [`references/sdf-refraction.md`](references/sdf-refraction.md) —— 核心：SDF 折射的数学、`circleMap` 圆形滚降、折射方向与强度。**先读这个**。
2. [`references/glsl-shaders.md`](references/glsl-shaders.md) —— 两套可直接用的 GLSL shader（圆角矩形 + 圆弧胶囊），带逐行注释。
3. [`references/material-layering.md`](references/material-layering.md) —— 材质分层：材质面(face)、填充(fill)、透镜边缘光(rim)的合成顺序与公式。
4. [`references/android-gles-recipe.md`](references/android-gles-recipe.md) —— 落到 Android OpenGL ES 的完整步骤（上下文、纹理、uniform 绑定、双后端）。

## 快速决策

| 要的效果 | 用哪套 shader | 关键参数 |
|---|---|---|
| 方形/卡片按钮 | rounded-rect SDF | `cornerRadii`, `depthEffect` |
| 圆形 FAB / 胶囊 | arc-capsule SDF | `arcCenter`, `arcRadius`, `halfThick` |
| 只要"模糊、不折射" | frosted（纯 backdrop blur） | 折射量=0，只做高斯/box 模糊 |
| 要真正"液态" | 折射 + `drawLiquidRim` 边缘光 | `refractionAmount`, rim 高光 |

## 核心结论（TL;DR）

- **折射发生在玻璃边缘**：用 SDF 算出像素到玻璃边界的带符号距离 `sd`，在 `[-refractionHeight, 0]` 这个窄带内，按圆形映射曲线把采样点沿 SDF 梯度方向**向外偏移**，形成"边缘把背景放大/弯曲"的透镜效果。
- **`circleMap(t) = 1 - sqrt(1 - t²)`** 是 Apple 液态玻璃的标志性滚降曲线，让折射量在边缘最强、向内平滑衰减。
- **材质合成顺序固定**：`fill 透亮混合 → face 颜色矩阵`，即先在"折射像"和"直射像"之间做填充混合，再套材质面（黑白提升+饱和度重映射）的颜色变换。
- **透镜边缘光(rim) 单独绘制**，不放折射 shader 里，以保证 GPU/CPU 双后端看到同样的上下不对称高光（顶部更亮，Apple 式）。
- **性能瓶颈在"取景"**：折射需要看见玻璃背后的内容。低版本 Android 没有官方取景通道，只能每帧把背后页面快照成纹理再喂给 GPU，成本随页面复杂度上升。

## 平台落地提示

- **Android（主）**：见 `android-gles-recipe.md`。用 `GLSurfaceView` + `android.opengl.GLES20`，纯 Java 即可，无需 NDK。
- **WebGL / Skia / Compose**：SDF 折射公式与 shader 完全通用，把 `texture2D` 换成对应采样函数、`uniform sampler2D content` 换成 `uniform shader content`（SkSL/RuntimeShader 语法）即可。
- **免责**：本技能输出的是"参考实现"；用户若要求高性能或精确复刻某款闭源 App，注意不要照抄其资源/商标，只复现算法本身。

## 输出时记得自检

- shader 里每个 `uniform` 都能在 host 代码中找到对应的 `glUniform*` 赋值，反之亦然。
- 折射窄带 `refractionHeight` 与外偏移量 `refractionAmount` 分开设置（前者是带宽度，后者是位移强度），不要混成同一个量。
- 双线性采样边界要 clamp，避免 POT 纹理的零填充像素漏进折射结果（见 shader 的 `clampCrop`）。
- 边缘光只看"顶部亮、底部弱"是否符合 Apple 观感；若做成均匀描边，那是"经典细线"而非"液态玻璃"。

---

## CLAUDE.md 同款意图澄清（避免再次跑偏）

如果用户的请求含糊，先问清**目标平台**和**元素类型**再动手：是 Android 按钮（FAB/卡片）？还是网页按钮/卡片？是"要能运行的成品"还是"只要算法/代码片段"？一次问清，别默认。
