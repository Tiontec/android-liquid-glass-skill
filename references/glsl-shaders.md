# GLSL Shaders（可直接用）

> 两套完整 GLSL 折射 shader。基于原 App 的 `GlassEglManager` 源码整理，GLES 2.0 语法，ES2/ES3 上下文皆可编译。

## 1. 顶点 shader（两套共用）

```glsl
attribute vec2 a_position;
attribute vec2 a_texCoord;
varying vec2 v_texCoord;

void main() {
    gl_Position = vec4(a_position, 0.0, 1.0);
    v_texCoord = a_texCoord;
}
```

## 2. 圆角矩形片元 shader（卡片 / 方形按钮）

```glsl
precision mediump float;
varying vec2 v_texCoord;

uniform sampler2D content;      // 玻璃背后的内容纹理（整页镜像）
uniform vec2 texSize;           // 纹理像素尺寸
uniform vec2 cropSize;          // 采样窗口(全镜像)尺寸
uniform vec2 cropOffset;        // 本表面在镜像中的窗口偏移
uniform vec2 sdfSize;           // 玻璃表面尺寸
uniform vec4 btnRect;           // (left, top, right, bottom) 表面矩形
uniform vec4 cornerRadii;       // 四角圆角半径
uniform float refractionHeight; // 折射带宽度
uniform float refractionAmount; // 折射位移强度
uniform float depthEffect;      // 深度(立体)项
uniform float flipY;            // 1.0 = 翻转行序

// —— 材质分层 uniform（见 material-layering.md）——
uniform float glassFaceOn;
uniform float glassFillOn;
uniform vec4  glassMaterialFace; // x=black,y=white,z=sat,w=fillAlpha
uniform float faceRollOff;       // (1 - maxLuma) * t
uniform vec3  glassFillWeights;  // x=darken,y=lighten,z=normal

float radiusAt(vec2 coord, vec4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y; else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x; else return radii.w;
    }
}

float sdRoundedRect(vec2 coord, vec2 halfSize, float radius) {
    vec2 cornerCoord = abs(coord) - (halfSize - vec2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside  = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

vec2 gradSdRoundedRect(vec2 coord, vec2 halfSize, float radius) {
    vec2 cornerCoord = abs(coord) - (halfSize - vec2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * vec2(gradX, 1.0 - gradX);
    }
}

float circleMap(float x) { return 1.0 - sqrt(1.0 - x*x); }

// 把采样坐标 clamp 到有效区域，防 POT 零填充漏色
vec2 clampCrop(vec2 p, vec2 cropSize) {
    return clamp(p, vec2(0.0), cropSize - vec2(1.0));
}

float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

vec3 glassFaceTransform(vec3 c) {
    float L = luma(c);
    float gain = clamp(1.0 - L * faceRollOff, 0.0, 1.0);
    float k = 1.0 + 0.3 * (1.0 - gain);
    c = mix(vec3(L*gain), c*gain, k);
    L = luma(c);
    c = glassMaterialFace.x + L*(glassMaterialFace.y - glassMaterialFace.x)
        + (c - L)*glassMaterialFace.z;
    return mix(c, vec3(1.0), glassMaterialFace.w);
}

vec3 glassFillMix(vec3 refracted, vec3 direct) {
    vec3 b = glassFillWeights.x * min(refracted, direct)
           + glassFillWeights.y * max(refracted, direct)
           + (1.0 - glassFillWeights.x - glassFillWeights.y) * refracted;
    return mix(b, direct, glassFillWeights.z);
}

void main() {
    vec2 tc = vec2(v_texCoord.x, mix(v_texCoord.y, 1.0 - v_texCoord.y, flipY));
    vec2 cropPx = tc * cropSize;
    vec2 fx = (cropPx - btnRect.xy) * sdfSize / (btnRect.zw - btnRect.xy);
    vec2 halfSize = sdfSize * 0.5;
    vec2 centeredCoord = fx - halfSize;

    // 单一圆角半径（与 CPU 参考一致，避免四角不等时折射带偏移）
    float radius = min(max(max(cornerRadii.x, cornerRadii.y), max(cornerRadii.z, cornerRadii.w)),
                       min(halfSize.x, halfSize.y));

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);

    // 远离区域 = 原样（identity）
    if (-sd >= refractionHeight || sd > refractionHeight) {
        vec4 raw = texture2D(content, (clampCrop(cropPx, cropSize) + cropOffset + vec2(0.5)) / texSize);
        vec3 result = raw.rgb;
        if (glassFaceOn > 0.5) result = glassFaceTransform(result);
        gl_FragColor = vec4(result, raw.a);
        return;
    }
    sd = min(sd, 0.0);

    float t = clamp(1.0 - -sd / refractionHeight, 0.0, 1.0);
    float d = circleMap(t) * refractionAmount;
    vec2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, radius)
                         + depthEffect * normalize(centeredCoord));

    vec2 refractedFx = fx + d * grad;
    vec2 sampleCropPx = btnRect.xy + refractedFx * (btnRect.zw - btnRect.xy) / sdfSize;
    vec4 refractedSample = texture2D(content,
        (clampCrop(sampleCropPx, cropSize) + cropOffset + vec2(0.5)) / texSize);
    vec3 result = refractedSample.rgb;
    if (glassFillOn > 0.5) {
        vec2 uvO = (clampCrop(cropPx, cropSize) + cropOffset + vec2(0.5)) / texSize;
        result = glassFillMix(result, texture2D(content, uvO).rgb);
    }
    if (glassFaceOn > 0.5) result = glassFaceTransform(result);
    gl_FragColor = vec4(result, refractedSample.a);
}
```

## 3. 圆弧胶囊片元 shader（圆形 FAB）

与圆角矩形几乎同构，只换 SDF 为"到圆弧最近点距离"：

```glsl
precision mediump float;
varying vec2 v_texCoord;

uniform sampler2D content;
uniform vec2 texSize;
uniform vec2 cropSize;
uniform vec2 cropOffset;
uniform vec2 sdfSize;
uniform vec4 btnRect;
uniform vec2 arcCenter;
uniform float arcRadius;      // 圆弧半径
uniform float halfThick;      // 胶囊半厚度（圆形 FAB 时 = 半径）
uniform float startRad;       // 圆弧起始角
uniform float endRad;         // 圆弧结束角
uniform float refractionHeight;
uniform float refractionAmount;
uniform float flipY;

uniform float glassFaceOn;
uniform float glassFillOn;
uniform vec4  glassMaterialFace;
uniform float faceRollOff;
uniform vec3  glassFillWeights;

vec2 nearestOnArc(vec2 q, float r, float a0, float a1) {
    float ang = atan(q.y, q.x);
    float a = clamp(ang, a0, a1);
    return vec2(cos(a), sin(a)) * r;
}

vec2 clampCrop(vec2 p, vec2 cropSize) {
    return clamp(p, vec2(0.0), cropSize - vec2(1.0));
}

float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }
vec3 glassFaceTransform(vec3 c) { /* 同上，见 rounded-rect 版 */ }
vec3 glassFillMix(vec3 refracted, vec3 direct) { /* 同上 */ }

void main() {
    vec2 tc = vec2(v_texCoord.x, mix(v_texCoord.y, 1.0 - v_texCoord.y, flipY));
    vec2 cropPx = tc * cropSize;
    vec2 fx = (cropPx - btnRect.xy) * sdfSize / (btnRect.zw - btnRect.xy);
    vec2 q = fx - arcCenter;
    vec2 n = nearestOnArc(q, arcRadius, startRad, endRad);
    float sd = distance(q, n) - halfThick;

    if (-sd >= refractionHeight || sd > refractionHeight) {
        vec4 raw = texture2D(content, (clampCrop(cropPx, cropSize) + cropOffset + vec2(0.5)) / texSize);
        vec3 result = raw.rgb;
        if (glassFaceOn > 0.5) result = glassFaceTransform(result);
        gl_FragColor = vec4(result, raw.a);
        return;
    }
    sd = min(sd, 0.0);

    float t = clamp(1.0 - -sd / refractionHeight, 0.0, 1.0);
    float d = (1.0 - sqrt(1.0 - t*t)) * refractionAmount;
    vec2 delta = q - n;
    float len = length(delta);
    vec2 grad = len > 1e-4 ? delta / len : normalize(n);

    vec2 refractedFx = fx + d * grad;
    vec2 sampleCropPx = btnRect.xy + refractedFx * (btnRect.zw - btnRect.xy) / sdfSize;
    vec4 refractedSample = texture2D(content,
        (clampCrop(sampleCropPx, cropSize) + cropOffset + vec2(0.5)) / texSize);
    vec3 result = refractedSample.rgb;
    if (glassFillOn > 0.5) {
        vec2 uvO = (clampCrop(cropPx, cropSize) + cropOffset + vec2(0.5)) / texSize;
        result = glassFillMix(result, texture2D(content, uvO).rgb);
    }
    if (glassFaceOn > 0.5) result = glassFaceTransform(result);
    gl_FragColor = vec4(result, refractedSample.a);
}
```

## 4. 关键约定（务必照做，否则画面错位/颠倒）

1. **单圆角半径**：rounded-rect 用 `cornerRadii` 的最大值当单一半径，不要用四角各自半径（早期 port 曾因此折射带偏移 ~1px）。
2. **clampCrop 别省**：POT 纹理零填充 + `GL_LINEAR` 会在右侧/下侧漏出暗边。
3. **远离区域 identity**：`sd > refractionHeight` 必须返回原样，否则玻璃轮廓外出现错位折射带。
4. **`+ vec2(0.5)`**：采样坐标用"像素中心"约定，与 CPU 双线性一致；去掉会整体偏移半像素。
5. **flipY 与 texcoord 取向**：决定权在 host 侧，但 shader 一侧必须与之匹配（见 android-gles-recipe.md 第 4 节）。
