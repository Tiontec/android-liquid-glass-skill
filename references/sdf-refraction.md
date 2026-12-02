# SDF 折射：液态玻璃的核心算法

> SDF Refraction — the core of liquid glass

## 1. 为什么是 SDF，而不是模糊

毛玻璃（frosted glass）只做一件事：**把背后内容模糊**。它没有"厚度/曲率"的概念。

液态玻璃（liquid glass）的观感来自**折射**：玻璃像一个有曲率的透镜，边缘处把背后内容放大、拉伸、弯曲。要做出这种"随位置变化"的采样偏移，需要一个能回答"这个像素离玻璃边缘有多远、往哪个方向折射"的几何描述——这就是**有向距离场（Signed Distance Field, SDF）**。

对玻璃面的每一点，SDF 给出：
- `sd`：带符号距离。负数 = 内部，正数 = 外部，0 = 边界。
- `∇sd`：梯度方向 = 离边界最近的方向 = 折射偏移的方向。

## 2. 折射公式（完整推导）

玻璃面形状 → SDF 函数 `sd(p)`。

在片元 shader 里，对像素坐标 `p`：

```glsl
// 1) 算出到边界的带符号距离
float sd = sdRoundedRect(p, halfSize, radius);   // 或 distance 到圆弧

// 2) 远离边界的内部区域：直接取原内容（玻璃中间是"透"的）
if (-sd >= refractionHeight) {
    return content(p);          // 不加偏移
}
// 远在外的区域：也是原样（被表面轮廓剪掉，实际不可见）
if (sd > refractionHeight) { return content(p); }

// 3) 把 sd 归一化到 [0,1]：t=0 在边缘最外，t=1 在折射带最内
sd = min(sd, 0.0);
float t = clamp(1.0 - (-sd) / refractionHeight, 0.0, 1.0);

// 4) 圆形滚降 → 折射位移量 d
float d = circleMap(t) * refractionAmount;

// 5) 折射方向 = SDF 梯度（+ 可选的深度项）
vec2 grad = normalize(gradSd(p) + depthEffect * normalize(p - center));

// 6) 沿梯度偏移采样 = 折射
vec4 c = content(p + d * grad);
```

**关键理解**：折射其实只是"采样点被偏移了"。边缘越近（`t` 越小），`d` 越大，采样点偏移越远，于是边缘处的背景被"拉"进玻璃里，形成透镜放大感。

## 3. `circleMap` 圆形滚降（Apple 的标志）

```glsl
float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);   // x ∈ [0,1]
}
```

这是 **1/4 圆弧**。 `x=0`（边缘）→ `d=0`？ 不对，注意代入方向：

- `x = t = 0`（最靠近外缘）→ `circleMap(0) = 0` → 折射量最小
- `x = t = 1`（折射带最内侧）→ `circleMap(1) = 1` → 折射量最大

等一下——这和直觉相反。**正确理解**：`t` 是"从边缘向内的进度"。但折射量 `d` 随 `t` 增大而增大，意味着**越靠内侧，偏移越大**。这不矛盾：折射带的**外侧**（刚靠近玻璃边界那一圈）偏移小、是"平滑过渡区"；**内侧**偏移大、是"主折射区"。`circleMap` 的曲率让偏移量沿径向呈弧线分布，而非线性——这正是 Apple 玻璃边缘那种"柔和的弧面卷曲"的来源。

> 圆弧胶囊版用等价写法：`d = (1.0 - sqrt(1.0 - t*t)) * refractionAmount`，与 `circleMap(t)*refractionAmount` 完全一致。

## 4. 两种几何的 SDF

### 4.1 圆角矩形 `sdRoundedRect`（卡片/方形按钮）

```glsl
float sdRoundedRect(vec2 p, vec2 halfSize, float radius) {
    vec2 q = abs(p) - (halfSize - vec2(radius));
    float outside = length(max(q, 0.0)) - radius;      // 圆角外侧距离
    float inside  = min(max(q.x, q.y), 0.0);           // 内部负距离
    return outside + inside;
}
```

梯度（折射方向）：
```glsl
vec2 gradSdRoundedRect(vec2 p, vec2 halfSize, float radius) {
    vec2 q = abs(p) - (halfSize - vec2(radius));
    if (q.x >= 0.0 || q.y >= 0.0) {
        return sign(p) * normalize(max(q, 0.0));       // 在圆角区：向外
    } else {
        float gx = step(q.y, q.x);                     // 在直边内侧：横向/纵向
        return sign(p) * vec2(gx, 1.0 - gx);
    }
}
```

### 4.2 圆弧胶囊 `nearestOnArc`（圆形 FAB）

圆形按钮其实是"全圆弧、厚度=半径"的胶囊。用"到圆弧最近点"做距离：

```glsl
vec2 nearestOnArc(vec2 q, float r, float a0, float a1) {
    float ang = atan(q.y, q.x);
    float a = clamp(ang, a0, a1);          // 限制在圆弧角度范围内
    return vec2(cos(a), sin(a)) * r;       // 圆弧上离 q 最近的点
}
// 距离：distance(q, nearest) - halfThick
```

圆形 FAB 取 `a0=0, a1=2π`，`halfThick = radius`，得到实心圆盘。

## 5. 参数速查表

| 参数 | 含义 | 影响 | 典型值(px) |
|---|---|---|---|
| `refractionHeight` | 折射带**宽度**（离边缘多远开始折射） | 越大折射带越宽 | 20~30 |
| `refractionAmount` | 折射**位移强度** | 越大边缘弯得越厉害 | 30~40 |
| `depthEffect` | 深度项：叠加向中心/离心的向量 | 模拟"立体凸/凹"感 | 0.2~0.5 |
| `cornerRadii` | 四角圆角半径 vec4(xyzw 对应四角) | 只对 rounded-rect 有意义 | ~0.24*min(w,h) |
| `arcCenter/arcRadius` | 圆弧中心/半径 | 只对 arc 有意义 | — |
| `halfThick` | 胶囊半厚度 | 圆形=半径 | — |

## 6. 坐标系与采样边界（经验坑）

- **flipY**：`GLUtils.texImage2D` 上传统 bit 图时行序是自顶向下，而 GL 纹理坐标原点在左下。要用 `flipY` 或把 texcoord 的 v 轴反过来（v=0 在上），否则画面上下颠倒。
- **clampCrop**：纹理若是 POT 尺寸且有零填充，`GL_LINEAR` 会把填充的零色混进边缘采样，导致右侧/下侧发暗。采样前把坐标 clamp 到 `[0, cropSize-1]`。
- **远离区域是 identity（不偏移）**：`sd > refractionHeight` 时直接返回原内容，避免在玻璃轮廓外产生错位的折射带（与 CPU 参考实现逐像素一致）。

## 7. 一句话记忆

> 液态玻璃 = 用 SDF 找"离边缘多近"，用 circleMap 把"近的程度"变成"偏移的量"，沿 SDF 梯度把背后内容拉进玻璃边缘。
