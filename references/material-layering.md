# 材质分层：face / fill / rim

> Material layering — the finished look on top of raw refraction

折射 shader 只产出"被弯曲的背景颜色"。要得到真正的"液态玻璃"质感，还需要三层材质处理。合成顺序**固定**，不能乱：

```
折射采样 (refracted R)
   └─ fill 透亮混合   glassFillMix(R, O)          O = 直射像(未偏移采样)
        └─ face 颜色矩阵 glassFaceTransform(...)
               └─ 边缘光 rim（在 shader 之外单独绘制）
```

## 1. 材质面 `glassFaceTransform`（face）

作用：给玻璃一个"有厚度的通透感"——黑色压暗、白色提亮、饱和度重映射、再掺入白色填充。

```glsl
vec3 glassFaceTransform(vec3 c) {
    float L = luma(c);                          // Rec.709 亮度
    float gain = clamp(1.0 - L * faceRollOff, 0.0, 1.0);   // 亮度滚降
    float k = 1.0 + 0.3 * (1.0 - gain);         // 压缩处补偿饱和度
    c = mix(vec3(L*gain), c*gain, k);
    L = luma(c);
    // 黑白提升 + 饱和度重映射
    c = glassMaterialFace.x + L*(glassMaterialFace.y - glassMaterialFace.x)
        + (c - L)*glassMaterialFace.z;
    // 白色填充
    return mix(c, vec3(1.0), glassMaterialFace.w);
}
```

参数 `glassMaterialFace`（vec4）：
- `x` = black 黑位（压缩暗部到该值）
- `y` = white 白位（拉伸亮部到该值）
- `z` = sat 饱和度倍率
- `w` = fillAlpha 白色填充量（已按 t 插值）

`faceRollOff`：`(1 - maxLuma) * t`，让高亮区域更透、低亮区域更"实"。

## 2. 填充混合 `glassFillMix`（fill）

作用：把"折射像 R"和"直射像 O"按明暗关系混合，制造厚玻璃的色散/通透。

```glsl
vec3 glassFillMix(vec3 refracted, vec3 direct) {
    // B = D·min(R,O) + L·max(R,O) + (1-D-L)·R ，再 mix(B, O, N)
    vec3 b = glassFillWeights.x * min(refracted, direct)
           + glassFillWeights.y * max(refracted, direct)
           + (1.0 - glassFillWeights.x - glassFillWeights.y) * refracted;
    return mix(b, direct, glassFillWeights.z);
}
```

参数 `glassFillWeights`（vec3）：
- `x` = D（darken，暗部压向 min）
- `y` = L（lighten，亮部拉向 max）
- `z` = N（normal，向直射像回混的比例）

## 3. 透镜边缘光 `drawLiquidRim`（rim）

> ★ 这是"液态玻璃"和"经典细线边框"的分水岭，原 App 里叫 `GlassSurfaceModifier.drawLiquidRim()`。

**要点**：
- **不放折射 shader 内**，而是在玻璃轮廓上**单独叠加一层内发光**，保证 GPU/CPU 双后端看到同一套几何。
- 特性是**上下不对称**：顶部更亮、底部渐弱——这是 Apple 液态玻璃的标志性"环境光从上方打下来"感。
- 用 SDF 的 `sd` 在边缘做 `smoothstep`，得到一圈**柔和的、向内衰减**的白色内描边。

参考实现（可放回片元里，也可在 host 层做一层叠加绘制）：

```glsl
// 放在折射采样之后、输出之前
float rim = smoothstep(refractionHeight, refractionHeight * 0.15, -sd);
float topBias = 1.0 - 0.45 * smoothstep(-1.0, 1.0, -normalize(q).y);  // 顶部提亮
result += vec3(0.9) * rim * topBias;
```

> 参数可调：`topBias` 的 0.45 控制上下不对称强度；`vec3(0.9)` 是边缘光强度。若只要均匀描边（经典细线），把 `topBias` 恒为 1。

## 4. 三种"边框风格"对照（原 App 设置项）

| 设置项 | 效果 |
|---|---|
| `glass_border_style_liquid` | 柔和内光，Apple 式边缘（本层 rim） |
| `glass_border_style_classic` | 经典细线（均匀描边） |
| `glass_border_style_none` | 无边框 |

## 5. 毛玻璃（frosted）是什么

`glass_material_frosted` = **零折射、纯模糊**：`refractionAmount=0`，只对背后做高斯/box 模糊，默认无边框。它是液态玻璃的一个退化档，不是液态玻璃本身。

## 自检清单

- 顺序必须 `fill → face → rim`，颠倒会得到错误的明暗/色彩。
- `faceRollOff`、`fillWeights`、`materialFace` 都是"观感参数"，没有唯一正确值；先给默认，再按效果微调。
- 边缘光若做成均匀描边，就是"经典细线"，不是"液态玻璃"——检查 `topBias` 是否存在。
