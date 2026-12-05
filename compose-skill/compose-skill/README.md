# liquid-glass-compose · Compose 液态玻璃源码技能包 v1.0.0

把「液态玻璃」效果用到的三个开源库的**完整源码**打包，AI 可直接读源码复用/改造，无需联网。
用法入口：**SKILL.md**（本包是源码包，SKILL.md 是地图）。

## 来源（快照信息）

| 库 | 仓库 | 快照 commit | 许可证 | Kanade 2.3 所用版本 |
|---|---|---|---|---|
| AndroidLiquidGlass (backdrop) | github.com/Kyant0/AndroidLiquidGlass | `e09a0cb` 2026-12-02 | Apache-2.0 | 1.0.6 |
| Haze (+haze-materials, haze-glass) | github.com/chrisbanes/haze | `6c4c137` 2026-12-03 | Apache-2.0 | 1.7.2 |
| Shapes | github.com/Kyant0/Shapes | `032af02` 2026-08-26 | Apache-2.0 | 1.2.0 |

背景：音乐播放器 **Kanade**（`com.rcmiku.kanade`）的液态玻璃即此三库组合（证据：APK 内 `assets/app/cash/licensee/artifacts.json`）。Kanade 本体仓库已归档且无 LICENSE，**不要**复制其源码；三库代码 Apache-2.0，可商用闭源，分发时保留 `LICENSES/` 内三份声明即可。

## 目录结构

```
SKILL.md                    AI 入口：路线选择 / 源码地图 / 用法 / 验收 / 合规
LICENSES/                   Apache-2.0 原文 ×3（分发时必须保留）
source/
  AndroidLiquidGlass/       backdrop 库 + KMP demo(app/iosApp) + Android demo + 根构建文件
  haze/                     haze / haze-materials / haze-glass 三模块源码 + README/CHANGELOG
  Shapes/                   shapes 库 + androidApp demo + 构建文件
```

已剔除：`.git/`、构建产物（`release/*.apk`、`api/` 兼容性校验文件、baseline profiles、截图素材、 artworks）。包内 Kotlin 源文件约 375 个。

## 直接可跑

`source/AndroidLiquidGlass/` 保留了完整的 Gradle 工程骨架（settings/build/gradle wrapper），`androidApp/`（Android 演示）与 `app/`（KMP catalog，含 LiquidButton 等组件）可直接构建运行；`source/Shapes/androidApp/` 同理。haze 模块需要放回 haze 工程结构或单独建壳工程使用。

## 与其他技能包

- `liquid-glass`：Android GLES/AGSL 算法规（理解折射数学）。
- `liquid-glass-web`：WebGL / CSS 网页版。
- 本包：**Compose/KMP 源码级**，生产实现优先。
