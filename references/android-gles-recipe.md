# Android OpenGL ES 实现步骤

> Android GLES recipe — from zero to a running liquid-glass button

本技能的主目标平台。用 `GLSurfaceView` + `android.opengl.GLES20`，**纯 Java**，无需 NDK / C++ / JNI。原 App 虽有一个 `libglass_egl.so`，但它只做 EGLImage 零拷贝纹理导入这一项优化；核心 shader 编译与渲染 Java 就能完成。

## 1. 最小工程骨架

```
LiquidGlass/
  AndroidManifest.xml
  src/com/example/glass/
    MainActivity.java
    GlassGLView.java      // GLSurfaceView 宿主 + 触摸拖动
    GlassRenderer.java    // GLES 核心（对应原 App 的 GlassEglManager）
    GlassShaders.java     // GLSL 字符串常量
    BackdropPainter.java  // 画"背后内容"的 bitmap
  res/mipmap-*/ic_launcher.png
```

Manifest 关键项：

```xml
<uses-sdk android:minSdkVersion="21" android:targetSdkVersion="23" />
<uses-feature android:glEsVersion="0x00020000" android:required="true" />
<activity android:name=".MainActivity"
    android:exported="true"
    android:configChanges="orientation|screenSize|keyboardHidden">
  <intent-filter>
    <action android:name="android.intent.action.MAIN" />
    <category android:name="android.intent.category.LAUNCHER" />
  </intent-filter>
</activity>
```

## 2. 渲染器骨架（GlassRenderer）

```java
public void init(Bitmap backdrop) {
    roundProgram = buildProgram(VERTEX, ROUNDED_RECT_FRAG);
    arcProgram   = buildProgram(VERTEX, ARC_FRAG);
    // 逐 uniform 绑定 glGetUniformLocation（名与 shader 声明一一对应）
    // ...
    // 上传 backdrop 为 content 纹理
    GLES20.glGenTextures(1, ids, 0); contentTex = ids[0];
    GLES20.glBindTexture(GL_TEXTURE_2D, contentTex);
    GLES20.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    GLES20.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    GLES20.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    GLES20.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    GLUtils.texImage2D(GL_TEXTURE_2D, 0, backdrop, 0);
}
```

编译 shader（带回退：ES3 先试，失败退回 ES2 语义）：

```java
private static int buildProgram(String vs, String fs) {
    int v = compileShader(GLES20.GL_VERTEX_SHADER, vs);
    int f = compileShader(GLES20.GL_FRAGMENT_SHADER, fs);
    int p = GLES20.glCreateProgram();
    GLES20.glAttachShader(p, v);
    GLES20.glAttachShader(p, f);
    GLES20.glLinkProgram(p);
    int[] ok = new int[1];
    GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
    if (ok[0] == 0) throw new RuntimeException(GLES20.glGetProgramInfoLog(p));
    GLES20.glDeleteShader(v); GLES20.glDeleteShader(f);
    return p;
}
```

## 3. 每帧绘制顺序

```java
// onDrawFrame:
GLES20.glClear(...);
renderer.drawBackdrop();               // 1) 背后内容（简单纹理 blit）
renderer.drawSurface(..., false);      // 2) 可选：圆角矩形卡片
renderer.drawSurface(..., true);       // 3) 圆形 FAB
```

画一个玻璃面时，用**全屏 quad + scissor** 裁到表面矩形：

```java
// quad texcoord：v=0 在顶部（配合 bit 图自顶向下行序）
float[] QUAD = { -1,1, 0,0,   1,1, 1,0,   -1,-1, 0,1,   1,-1, 1,1 };

GLES20.glEnable(GL_SCISSOR_TEST);
GLES20.glScissor((int)left, vh - (int)bottom, (int)(right-left), (int)(bottom-top));
GLES20.glUseProgram(arcProgram);
// … 设置全部 uniform …
GLES20.glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
GLES20.glDisable(GL_SCISSOR_TEST);
```

## 4. 坐标系与 flipY（最容易出错）

`GLUtils.texImage2D` 上传统 bit 图是**自顶向下**（row 0 = 顶部）。而 GL 的纹理坐标 `v=0` 默认对应**底部**。两种自洽做法，选其一并保持一致：

**做法 A（推荐本技能）**：quad 的 texcoord `v` 轴反过来，`v=0` 在屏幕顶部，shader 里 `flipY=0`。

```java
float[] QUAD = { -1,1, 0,0,   1,1, 1,0,   -1,-1, 0,1,   1,-1, 1,1 };
// 顶点 y=+1 是顶部，texcoord v=0 也在顶部 → 直采即可
```

**做法 B**：常规 texcoord，shader 里 `flipY=1` 翻转。

> 务必让 host 的 quad 取向、bitmap 行序、`flipY` 三者一致，否则上下颠倒或折射方向镜像。

## 5. uniform 赋值清单（圆形 FAB，参考值）

```java
GLES20.glUniform1i(content, 0);                       // 纹理单元 0
GLES20.glUniform2f(texSize, W, H);                    // 纹理像素尺寸
GLES20.glUniform2f(cropSize, W, H);                   // 全镜像采样窗口
GLES20.glUniform2f(cropOffset, 0, 0);                 // 单表面，无偏移
GLES20.glUniform2f(sdfSize, w, h);                    // 表面尺寸
GLES20.glUniform4f(btnRect, left, top, right, bottom);// 表面矩形
GLES20.glUniform2f(arcCenter, w*0.5f, h*0.5f);        // 圆心
GLES20.glUniform1f(arcRadius, r*0.5f);
GLES20.glUniform1f(halfThick, r*0.5f);
GLES20.glUniform1f(startRad, 0f);
GLES20.glUniform1f(endRad, (float)(Math.PI*2));
GLES20.glUniform1f(refractionHeight, 24f);
GLES20.glUniform1f(refractionAmount, 38f);
GLES20.glUniform1f(flipY, 0f);                        // 配合做法 A
GLES20.glUniform1f(glassFaceOn, 1f);
GLES20.glUniform1f(glassFillOn, 1f);
GLES20.glUniform4f(glassMaterialFace, 0f, 1f, 1.05f, 0.18f);
GLES20.glUniform1f(faceRollOff, 0.8f);
GLES20.glUniform3f(glassFillWeights, 0.15f, 0.15f, 0.45f);
```

## 6. 背后内容（BackdropPainter）

折射要"看见"背后内容。没有官方取景通道时，把背后内容画进一张 bitmap，就是"内容纹理"：

```java
Bitmap bmp = Bitmap.createBitmap(w, h, ARGB_8888);
Canvas c = new Canvas(bmp);
// 画渐变背景 / 色块 / 文字 / 亮线 —— 任何你想让玻璃"折射"的东西
```

> 性能要点：原 App 在低版本 Android 每帧重录整页为软件镜像，成本随页面复杂度上升。**卡片越多的页面越卡，单卡片几乎无感**。做演示时用一张静态 bitmap 即可，不要每帧重画。

## 7. 触摸拖动 FAB（可选但推荐）

在 `GlassGLView.onTouchEvent` 里维护 FAB 归一化中心 `(cx, cy)`，拖拽时更新，每帧重绘。这样能让用户直观看到"玻璃折射的是它当前位置背后的内容"。

## 8. 双后端（GPU/CPU）提示

原 App 提供 GPU（GLES，API 26+）与 CPU（逐像素软件折射 `drawPerPixel` + `buildLut`）两个后端，并保证两者**逐像素一致**。做技能演示时只做 GPU 即可；若目标设备图形环境不可用（如模拟器），需实现 CPU 后端：同一条 SDF 折射公式，逐像素循环 + 双线性采样，`buildLut` 预构建 `circleMap` 查找表。

## 9. 验收自检

- [ ] 装到真机（Android 8 与 Android 13 各一次）能启动、能显示玻璃按钮。
- [ ] 玻璃边缘能看到背景被"掰弯"（尤其放一条穿过按钮的亮线，线在边缘应明显弯曲）。
- [ ] 边缘有一圈**顶部亮、底部弱**的内发光（不是均匀描边）。
- [ ] 无上下颠倒、无右侧/下侧暗边（`clampCrop` 生效）。
- [ ] 拖动按钮，折射实时更新。
