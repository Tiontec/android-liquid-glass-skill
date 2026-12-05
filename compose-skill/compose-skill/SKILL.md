---
name: liquid-glass-compose
description: 源码级复刻 Compose Multiplatform「液态玻璃 / Liquid Glass」。包含 AndroidLiquidGlass（Backdrop 折射透镜核心）、Haze（毛玻璃/材质，含 haze-glass 液态玻璃模块）、Shapes（平滑圆角形状）三个 Apache-2.0 开源库的完整源码，即音乐播放器 Kanade 所用的玻璃效果组合。用于「复刻 Kanade 的液态玻璃」「Compose 里做液态玻璃/毛玻璃」「把玻璃效果源码拿来改」。
whenToUse: The user wants to replicate the Compose/Kanade liquid-glass effect, build glass UI in Jetpack Compose / Compose Multiplatform, or study/vendor the actual liquid glass shader sources.
---

# 液态玻璃 · Compose 源码包（AndroidLiquidGlass + Haze + Shapes）

本包内含**三个 Apache-2.0 开源库的完整 Kotlin 源码**（`source/` 目录），这是第三方网易云客户端 **Kanade** 液态玻璃效果的同款组合。AI 拿到后不需要联网查 API——所有实现、shader、示例组件都在包内，读完源码即可直接复用或改造。

## 一、三条实现路线（按场景选）

| 路线 | 做法 | 何时选 |
|---|---|---|
| **A. Maven 依赖**（最稳） | gradle 引 `io.github.kyant0:backdrop` + `dev.chrisbanes.haze:haze(-materials)` + `io.github.kyant0:shapes` | 正常开发，直接可用 |
| **B. 源码并入** | 把 `source/` 对应模块拷进自己工程 | 要改 shader / 定制折射观感 / 离线构建 |
| **C. 只抄思路** | 读 `Lens.kt` + `Shaders.kt` 的 AGSL 折射公式，移植到别的平台 | 非 Compose 平台（配 `liquid-glass` 技能包的 GLES/WebGL 版） |

路线 A 依赖坐标（`source/*/` 下各 `build.gradle.kts` 有精确写法）：

```kotlin
implementation("io.github.kyant0:backdrop:<latest>")     // 液态玻璃核心，仓库 Kyant0/AndroidLiquidGlass
implementation("dev.chrisbanes.haze:haze:<latest>")       // 毛玻璃
implementation("dev.chrisbanes.haze:haze-materials:<latest>")
implementation("io.github.kyant0:shapes:<latest>")        // 平滑圆角形状
```

**版本对照（复刻 Kanade 观感用精确版本）**：Kanade 2.3 用的是 `backdrop 1.0.6`、`haze 1.7.2`、`shapes 1.2.0`；本包源码是各仓库 main 快照（commit 见 README.md），API 可能比 1.0.6 新。要逐像素对齐 Kanade 就锁旧版本依赖，要最佳效果就用 main。

## 二、源码地图（AI 按图找代码）

```
source/AndroidLiquidGlass/          ← 液态玻璃核心（KMP）
  backdrop/src/commonMain/.../com/kyant/backdrop/
    Backdrop.kt                     背景容器：Backdrop { content() }
    backdrops/LayerBackdrop.kt      内容层→纹理（"背后内容"的来源）
    backdrops/CanvasBackdrop.kt     自绘背景
    effects/Lens.kt                 ★ 折射透镜（液态玻璃的灵魂）
    effects/Blur.kt / ColorFilter.kt 模糊 / 颜色滤镜
    highlight/Highlight.kt          ★ 边缘高光（rim）
    DrawBackdropModifier.kt         Modifier 入口：Modifier.drawBackdrop { ... }
    internal/Shaders.kt             ★ AGSL shader 本体
  app/…/catalog/components/         现成玻璃组件：LiquidButton / LiquidToggle /
                                    LiquidSlider / LiquidBottomTabs（直接抄）
  androidApp/                       Android 演示工程；iosApp/ 为 iOS 壳

source/haze/                        ← 毛玻璃与材质（KMP）
  haze/src/…/HazeEffectNode.kt      核心节点（RenderEffect 链）
  haze-materials/src/…              HazeMaterials.thin/regular/thick …（iOS 材质档）
  haze-glass/src/…/glass/           ★ 新一代液态玻璃 API：
    GlassShaders.kt（AGSL 源码）+ RuntimeShaderGlassDelegate.kt

source/Shapes/                      ← 平滑大圆角（玻璃形状）
  shapes/src/…/                     RoundedPolygon 平滑角；demo 在 androidApp/
```

## 三、最小用法（backdrop 路线）

```kotlin
// 1) 背景：把可滚动内容包进 Backdrop
Backdrop {
    LayerBackdrop {           // 记录内容为"背后纹理"
        LazyColumn { … }      // 页面内容
    }
    // 2) 玻璃浮层：折射 + 高光
    Box(Modifier.drawBackdrop {
        shape = SmoothRoundedCornerShape(28.dp)          // Shapes
        backdrop {                                       // BackdropEffectScope
            lens(28.dp, refraction = 0.12f)              // 折射透镜
            blur(10.dp)                                  // 可选：毛玻璃
            onDrawWithContent { }                        // 可选叠加
        }
        highlight(HighlightStyle.Default)                // 边缘高光
    })
}
```

> 上面是**骨架示意**；确切签名以源码为准：`effects/Lens.kt`（lens 参数：深度/折射率/边缘宽度）、`highlight/HighlightStyle.kt`、`Shapes` 的 shape 工厂。示例组件 `LiquidButton.kt` 是最完整的组装范本，**先读它**。

## 四、复刻 Kanade 的配方（要点）

1. 玻璃面形状：`Shapes` 平滑圆角（不是普通 RoundedCornerShape，圆角曲率连续才像 iOS 26）。
2. 折射：backdrop `lens()`，边缘变形强度是观感关键（参考 LiquidButton 参数）。
3. 材质：haze-materials 的 `HazeMaterials.ultraThin/regular/thick()` 做"实心玻璃"档位；纯 blur 就是毛玻璃，不折射就不是液态玻璃。
4. 边缘高光：`highlight()`，顶部亮底部弱（与 `liquid-glass` 技能包的 rim/topBias 同源概念）。
5. 动效：玻璃形状/位置变化时折射实时重算（backdrop 层记录机制自动处理，详见 `LayerRecorder.kt`）。

## 五、平台与坑

- **Android**：折射依赖 `RenderEffect` / `RuntimeShader`(AGSL) → 需 **API 33+**（旧设备降级为 blur/无折射，看 `Platform.kt` 的能力判断）。
- **KMP**：`backdrop` 默认分支即 `kmp`，iOS 可用；桌面（JVM）在 haze-glass 测试里有覆盖。
- **性能**：玻璃层数越多越贵；背景内容用 `LayerBackdrop` 记录一次而不是每帧截图；避免把整页塞进折射区。
- **透明度**：玻璃面输出是 premultiplied 链路，别在中间手动拆 alpha。
- **AGSL 里除法/normalize(0)**：shader 里已用 safeNormalize 处理，改 shader 时别删。

## 六、验收自检

- [ ] 玻璃边缘能看到背后内容被**放大/弯曲**（放一条亮线穿过边缘验证）。
- [ ] 玻璃中心保持通透（identity 带），不是整块糊掉。
- [ ] 边缘高光**顶部亮、底部弱**。
- [ ] 圆角是平滑曲率（Shapes），直边→圆角过渡无拐点。
- [ ] API 33 真机折射生效；API < 33 降级不崩溃。
- [ ] 滚动背景时折射实时更新、无撕裂。

## 七、许可与合规（必须做）

- 三个库均 **Apache-2.0**（`LICENSES/` 有原文）：可商用、可闭源，但需在你的工程里**保留版权与许可声明**（把 LICENSES/ 三份拷进你分发物的 NOTICE 或 about 页）。
- **Kanade App 本体没有 LICENSE 且已归档**：不要复制它的源码；本包三个库的代码不受此限制。

## 八、与其他玻璃技能包的关系

- `liquid-glass`（Android GLES/AGSL 算法规）——想理解折射数学时读。
- `liquid-glass-web`（WebGL/CSS 网页版）——网页端用。
- 本包 —— **Compose/KMP 生产级实现**，源码最全，优先用。
