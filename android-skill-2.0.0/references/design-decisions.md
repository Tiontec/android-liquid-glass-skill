# 设计决策全集（源码里每一处"为什么")

> 本文档把 demo 源码涉及的所有设计类型/决策写成契约。AI 改代码前**必读**——每一条都是踩过坑换来的，违反就会出用户可见的 bug（例如"双重折射叠加"）。

## 1. 总体架构类型：单 Activity + 自定义 View + 编程式 UI

- **无 XML 布局、无 androidx、无 Compose**：`MainActivity` 用代码拼 `LinearLayout`（5 个 SeekBar + 3 个 CheckBox + Button）。决策原因：① 无 Gradle 流水线下依赖越少越稳；② 演示核心是渲染不是 UI 框架。复用到真实 App 时可换成 XML/Compose，渲染核心不变。
- **渲染分层**：`BackdropPainter`（一次性画背景位图）→ `GlassDemoView.onDraw`（位图 + N 个玻璃形状）。玻璃与背景是**同一张位图**的两个消费路径：背景直接 drawBitmap，玻璃经 shader 折射采样。

## 2. 坐标契约（★ 最重要，错一寸就"双重叠加"）

同一块屏幕上有三个坐标空间，demo 的选择与库保持一致：

| 空间 | 定义 | 用在哪 |
|---|---|---|
| **视图坐标** | View 全屏，(0,0) 左上 | 背景位图、玻璃 path、**折射 shader 的 coord**、content 采样 |
| **表面局部坐标** | 玻璃形状自己，(0,0) 在玻璃左上，尺寸 = size | **SDF 计算**（shader 内部）、高光 shader 的 coord |
| **形状局部坐标** | 中心为原点，半宽半高 | SDF 内部再做一步 `centeredCoord = (coord+offset)-halfSize` |

### 2.1 折射 shader 的 offset 契约

shader 原文假设 `coord` 是**表面局部坐标**（从玻璃左上角开始），而我们直接在视图坐标作画（path 放在 `sh.left/top`）。库内的解法就是 `offset` uniform（`Lens.kt`：`setFloatUniform("offset", -padding, -padding)`）。demo 的等价写法：

```java
refractionShader.setFloatUniform("offset", -sh.left, -sh.top);   // 把 SDF 中心平移回玻璃真实位置
```

⚠️ **反面教材**：v1 曾传 `(0,0)`，SDF 以为玻璃在屏幕左上角 → 折射带出现在错误位置、与正确内容叠加 → 用户看到"双重叠加"。玻璃被拖到哪，offset 就必须是 `-(left, top)`，**每帧绘制前都要设**。

### 2.2 content 采样用原始视图坐标

shader 里 `content.eval(refractedCoord)` 的 `coord` 是**视图坐标**（未被 offset 影响——shader 只把 offset 用在 SDF 上）。对应地，content 输入是"整张全屏背景的 BitmapShader、恒等矩阵"。这条契约成立的前提：content 纹理覆盖整个视图且与视图坐标 1:1。若你的 content 不是全屏（比如带 padding 的裁剪图），要给 BitmapShader 设 `setLocalMatrix` 平移补偿（backdrop 的 AGSL 参考文档叫"边距必须 8dp+"）。

### 2.3 高光 shader 无 offset uniform → 用 canvas 平移

`DefaultHighlightShaderString` 里没有 offset（`centeredCoord = coord - halfSize`），coord 必须天生局部。所以高光的画法是：

```java
canvas.save(); canvas.translate(sh.left, sh.top);   // 平移坐标系，而不是传 uniform
canvas.drawPath(局部path, strokePaint); canvas.restore();
```

## 3. 符号与单位契约（照抄库，别"修正"它）

- **`refractionAmount` 传负值**：`Lens.kt` 里是 `setFloatUniform("refractionAmount", -refractionAmount)`。物理含义：采样点向内（中心方向）偏移 = 边缘把外侧内容放大拉入。demo 端 `float amountPx = -refractionAmountDp * d`。**传正值会把折射方向反过来**（边缘显示玻璃外的远处内容）。
- **`cornerRadii` 是 float4 四角半径**，shader 的 `radiusAt` 按 `x<0/y<=0 → radii.x`（左上）等四象限取值。demo 全部传同一个 R；**圆形 FAB = 圆角拉满 `min(w,h)/2`**，不需要单独的圆 shader（`sdRoundedRect` 在 R=w/2 时退化为圆）。
- **单位**：所有以像素计的 uniform（size/offset/refractionHeight/refractionAmount/cornerRadius）在 Java 侧一律 `dp × density` 换算后传入；shader 内部无 dpi 概念。
- **角度**：高光 `angle` 传**弧度**（库内 HighlightStyle.Default 存 45°，draw 时 `toRadians`）。

## 4. Shader 实例生命周期（★ 状态污染坑）

一个 `RuntimeShader` 实例 = 一个 AGSL 程序 + 一组当前 uniform 值。demo 的契约：

| 事件 | 动作 |
|---|---|
| 形状结构变化（换色散/无色散版 shader 字符串） | **重建实例**（`rebuildRefractionShader`）+ 重设 `content` 输入 |
| 视图尺寸变化 | 重建背景位图、BitmapShader、两个 shader、重置全局高光参数 |
| 每次绘制每个形状 | **逐形状重设全部形状相关 uniform**（size/offset/cornerRadii/refraction*），然后立刻 drawPath |
| 全局参数（高光 color/angle/falloff） | 只设一次（`highlightGlobalsSet` 标记） |

⚠️ **反面教材**：v1 曾在刷新时把卡片、圆钮的 uniform 先后设到**同一个 shader 实例**上再统一绘制 → 绘制卡片时生效的是圆钮的参数（实例只有一个当前值）。**规则：设一形状的 uniform → 画一个形状 → 再设下一个。** 另一含义：不能并发用同一实例。

## 5. 改 shader 的守则（AGSL/RuntimeShader）

1. 语法 = GLSL ES 3.0 子集：入口 `half4 main(float2 coord)`，采样用 `content.eval(coord)`。
2. **别动 `circleMap` 与 SDF**——那是苹果液态玻璃观感的数学核心（1/4 圆弧滚降 + 有向距离场），参数语义见 `liquid-glass` 技能包。
3. **`normalize(0)` 产生 NaN**：库内 `gradSdRoundedRect` 在中心点会得到零向量，demo 靠 `depthEffect * safeNormalize` 分支规避；如果你新增向量运算，沿用"safeNormalize + 长度阈值"写法。
4. 色散版比普通版**贵 7 倍采样**（7 个 content.eval）：默认关、用户开关打开，实例重建而非双 shader 常驻。
5. 高光原版用 `layout(color) uniform half4`；RuntimeShader Java 侧没有对应的 color setter，demo 统一改 `uniform float4 color` + `setFloatUniform("color", r,g,b,a)`（已注明，别改回去）。
6. shader 编译失败不抛异常到 Java（绘制时静默黑块）：改完 shader **必须真机跑一遍**，有异常看 logcat `RuntimeShader` 报错。

## 6. 交互设计（拖拽）

- **命中判定放宽 12dp**：玻璃边缘薄，严格按 path 命中会"点不中"；卡片用矩形±pad，圆钮用中心距±pad。圆钮优先（视觉在上层）。
- **拖拽范围 clamp**：`left ∈ [-0.4w, W-0.6w]`——允许拖出一小截（贴边玻璃才测得出 clamp 采样拉丝），但不允许完全拖丢。
- **事件契约**：`ACTION_DOWN` 命中才消费（返回 true 拿到后续事件流），`MOVE` 更新位置 + `invalidate()`，`UP/CANCEL` 清引用。折射 uniform 在**绘制时**才设置，所以拖动路径里不需要碰 shader。
- 触摸反馈：`LAYER_TYPE_HARDWARE` 必须开（RuntimeShader 只跑在硬件渲染管线）。

## 7. 背景设计（BackdropPainter）

- **静态位图，一次生成**（尺寸变化才重画）：折射的"背后内容"不需要每帧重录，这也是库文档的告诫（每帧重录整页 = 低端机卡顿来源）。
- **必须包含的元素**：① 高对比亮线（横线穿过玻璃中心）——它是"边缘掰弯"的验收物；② 彩色圆——色散效果的观测物；③ 高频纹理（条纹/棋盘）——让折射位移肉眼可见；④ 大字——辨识度。
- 尺寸 = 物理像素（view 宽高），密度感用 `w/420` 比例系数，不依赖 context。

## 8. 降级策略（API 33 分水岭）

- `RuntimeShader`/AGSL 需要 **Android 13 (API 33)+**。demo：`shaderSupported = SDK >= 33`。
- 降级视觉 = 半透明白面板（形状仍对、无折射），首次显示 Toast 说明。**不崩溃是底线**。
- `isRuntimeShaderSupported()` 的同类判断在库内也有（`Platform.kt`）；真实 App 建议同时关闭"折射"开关入口而非只降级渲染。

## 9. 参数面板设计

- 滑杆全部 **min..max 整数 + 取值即时回显**，映射到 dp/百分比；默认值即库内 LiquidButton 观感（12dp/24dp/28dp/色散50%）。
- 面板放底部独立 `LinearLayout`，玻璃 View 占剩余空间（weight=1）：滑杆调整不遮挡玻璃主体。

## 10. 构建设计（无 Gradle 流水线）

见 [`build-no-gradle.md`](build-no-gradle.md)。要点：aapt2 compile/link（需**真 SDK** android.jar，robolectric 的 jar 不行）→ javac `--release 11` → D8 `--min-api 28` → python 打包 classes.dex → zipalign → apksigner。keystore：debug 口令 android/android，随包附带（只用于演示）。

## 11. 许可与 attribution

- `GlassShaders.java` / `shaders/*.agsl`：AndroidLiquidGlass (backdrop) 库原文（Apache-2.0, (c) 2025 Kyant），头部声明保留。
- 分发 APK：`LICENSES/` 三选一随包（至少 backdrop 的），或在"关于"页声明。

## 12. 全玻璃 UI 设计（v2.0.0 新增）

把控件全部玻璃化的套路——所有 UI 与演示形状共用同一对 shader（plainRS 折射 + 高光描边）：

| 控件 | 玻璃化做法 | 参数 |
|---|---|---|
| 控制面板 | 玻璃圆角矩形 + **色罩叠加**（白 7%，对应库内 LiquidButton 的 `surfaceColor`）+ 高光描边 | h=10dp, amount=18dp, r=24dp |
| 滑杆轨道 | 8dp 高的细玻璃胶囊（折射带 clamp 到 ≤ 高度一半，整条都在折射） | h=4dp, amount=6dp |
| **滑杆滑块** | 22dp 玻璃珠（圆 = cornerRadii 拉满），折射背景亮线，拖起来"透光" | h=6dp, amount=10dp |
| 开关轨道 | 22dp 高玻璃胶囊，on 时色罩换强调色（0x809CFF 90%） | h=4dp, amount=8dp |
| 开关旋钮 | 玻璃圆珠沿轨道滑动，进度 `anim` 指数缓动（每帧 `+= (target-anim)*0.35`，`postInvalidateOnAnimation`） | 同上 |
| 按钮 | 胶囊玻璃 + 白 12% 色罩 + 文字居中 | h=6dp, amount=12dp |

实现契约：

1. **命中优先级**：滑杆 > 开关/按钮 > 演示形状（UI 在上层）。滑杆整格命中（不是只命中滑珠），按下即跳值。
2. **滑杆值→uniform**：滑块中心 `cx = trackL + thumbR + travel*norm`，norm 即值归一化；拖动只改 value 字段，折射 uniform 在**绘制时**逐控件设置（沿用 §4 契约：设一个画一个）。
3. **refractionHeight 自动 clamp**：玻璃元素比折射带矮时（轨道 8dp < 带宽 12dp），demo 在 `drawGlassRect` 里把带宽 clamp 到 `min(w,h)/2`——否则 SDF 全域折射、圆角失效。这层 clamp 是 UI 玻璃化的关键细节，库内对应机制是 padding 收缩（`lens()` 里 `padding = (padding - refractionHeight).coerceAtLeast(0)`）。
4. **已知限制（诚实声明）**：UI 玻璃折射采样的是**背景位图**，不含它下面压着的其他 UI 层（比如面板玻璃上滑块的珠子折射不到面板文字）。真·层叠折射需要把下层 UI 也录进 content 纹理——backdrop 库的 `LayerBackdrop` 就是干这个的，生产实现用它。
5. **旋转行为**：控件状态（滑杆值/开关）都在 View 内，尺寸变化重建布局即重置为默认——demo 可接受；真实 App 把状态放 ViewModel/Activity。
6. 文字不是玻璃：标签/数值用普通 `Paint` 文本画在玻璃上（白 85% / 强调色）——玻璃化文字可读性差，刻意不做。

