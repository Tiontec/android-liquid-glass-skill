package com.kyant.demo.liquidglass;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;

/**
 * 液态玻璃演示 View v2.0.0 —— 全玻璃 UI。
 * 演示形状（卡片/圆钮）、控制面板、滑杆轨道与滑块、开关、按钮全部用同一套
 * 原版 AGSL shader（AndroidLiquidGlass/backdrop, Apache-2.0）渲染。
 * 契约见技能包 references/design-decisions.md：
 *  - 折射 shader 的 coord 是视图坐标，SDF 靠 offset=-(left,top) 归位；
 *  - refractionAmount 传负值；cornerRadii=float4；
 *  - 一个 shader 实例被多个玻璃共用 → 每次绘制前逐形状设 uniform。
 */
public class GlassDemoView extends View {

    // ---------- 演示玻璃形状 ----------
    private static class Shape {
        float left, top, width, height, cornerRadius;
    }

    // ---------- 玻璃 UI 控件 ----------
    private class Slider {
        float x, y, w;            // 单元格左上角与宽（dp 已乘 density 后为 px）
        String label, unit;
        int min, max;
        float value;              // 当前值（min..max 的实数）
        float cx() { return x + thumbTravel() * ((value - min) / (float) (max - min)) + thumbR(); }
        float thumbR() { return 11f * den; }
        float trackL() { return x + 8f * den; }
        float trackR() { return x + w - 8f * den; }
        float thumbTravel() { return (trackR() - trackL()) - 2f * thumbR(); }
        float norm() { return (value - min) / (float) (max - min); }
    }

    private class Toggle {
        float x, y, w, h;         // 轨道胶囊
        String label;
        boolean on;
        float anim;               // 0..1 旋钮动画进度
    }

    private class GButton {
        float x, y, w, h;
        String label;
    }

    private final Shape card = new Shape();
    private final Shape fab = new Shape();
    private boolean placed;

    // 观感参数（dp / 0..1）
    private float refractionHeightDp = 12f;
    private float refractionAmountDp = 24f;
    private float cornerRadiusDp = 28f;
    private float dispersion = 0.5f;
    private boolean depthEffect = false;
    private boolean highlightOn = true;

    // 玻璃 UI 控件
    private Slider sHeight, sAmount, sRadius, sDisp;
    private Toggle tDisp, tDepth, tHigh;
    private GButton bReset;
    private float panelX, panelY, panelW, panelH;
    private final float PANEL_RADIUS_DP = 24f;

    private Bitmap backdrop;
    private BitmapShader contentShader;
    private RuntimeShader plainRS;       // 无色散（UI + 形状默认）
    private RuntimeShader dispersionRS;  // 色散版（仅演示形状，开关打开时）
    private RuntimeShader highShader;    // 高光描边
    private boolean highlightGlobalsSet;

    private final Paint glassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint groovePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    private boolean shaderSupported;
    private boolean toastShown;

    private static final int M_NONE = 0, M_SHAPE = 1, M_SLIDER = 2;
    private int touchMode = M_NONE;
    private Shape draggingShape;
    private Slider activeSlider;
    private float dragDx, dragDy;

    private float den = 2f;

    public GlassDemoView(Context context) {
        super(context);
        den = context.getResources().getDisplayMetrics().density;
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(2f * den);
        fallbackPaint.setColor(0x3DFFFFFF);
        groovePaint.setColor(0x2EFFFFFF);
        labelPaint.setColor(0xD8FFFFFF);
        labelPaint.setTextSize(11f * den);
        valuePaint.setColor(0xFF9FB2FF);
        valuePaint.setTextSize(11f * den);
        shaderSupported = Build.VERSION.SDK_INT >= 33;
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    // ---------- 尺寸/布局 ----------

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (w <= 0 || h <= 0) return;
        backdrop = BackdropPainter.paint(w, h);
        contentShader = new BitmapShader(backdrop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        placeShapes();
        layoutPanel(w, h);
        rebuildShaders();
        resetAll(false);
    }

    private void placeShapes() {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (!placed) {
            card.width = 240f * den;
            card.height = 130f * den;
            card.left = w * 0.5f - card.width / 2f;
            card.top = (h - panelH()) * 0.44f - card.height / 2f;
            float r = 56f * den;
            fab.width = fab.height = 2f * r;
            fab.left = w * 0.74f - r;
            fab.top = (h - panelH()) * 0.68f - r;
            placed = true;
        }
        card.cornerRadius = Math.min(cornerRadiusDp * den, Math.min(card.width, card.height) / 2f);
        fab.cornerRadius = Math.min(fab.width, fab.height) / 2f;
    }

    private float panelH() { return 122f * den; }

    private void layoutPanel(int w, int h) {
        panelW = w - 24f * den;
        panelH = panelH();
        panelX = 12f * den;
        panelY = h - panelH - 12f * den;
        float pad = 14f * den;
        float cellW = (panelW - 2 * pad - 12f * den) / 2f;
        sHeight = new Slider(); sHeight.label = "折射带宽"; sHeight.unit = "dp";
        sHeight.min = 4; sHeight.max = 48; sHeight.value = 12;
        sHeight.x = panelX + pad; sHeight.y = panelY + 10f * den; sHeight.w = cellW;
        sAmount = new Slider(); sAmount.label = "折射强度"; sAmount.unit = "dp";
        sAmount.min = 0; sAmount.max = 60; sAmount.value = 24;
        sAmount.x = sHeight.x + cellW + 12f * den; sAmount.y = sHeight.y; sAmount.w = cellW;
        sRadius = new Slider(); sRadius.label = "圆角"; sRadius.unit = "dp";
        sRadius.min = 0; sRadius.max = 60; sRadius.value = 28;
        sRadius.x = sHeight.x; sRadius.y = sHeight.y + 36f * den; sRadius.w = cellW;
        sDisp = new Slider(); sDisp.label = "色散"; sDisp.unit = "%";
        sDisp.min = 0; sDisp.max = 100; sDisp.value = 50;
        sDisp.x = sAmount.x; sDisp.y = sRadius.y; sDisp.w = cellW;

        float ty = panelY + 84f * den, th = 22f * den;
        tDisp = new Toggle(); tDisp.label = "色散"; tDisp.w = 34f * den; tDisp.h = th;
        tDisp.x = panelX + pad; tDisp.y = ty; tDisp.on = false; tDisp.anim = 0f;
        tDepth = new Toggle(); tDepth.label = "深度"; tDepth.w = 34f * den; tDepth.h = th;
        tDepth.x = tDisp.x + 62f * den; tDepth.y = ty; tDepth.on = false; tDepth.anim = 0f;
        tHigh = new Toggle(); tHigh.label = "高光"; tHigh.w = 34f * den; tHigh.h = th;
        tHigh.x = tDepth.x + 62f * den; tHigh.y = ty; tHigh.on = true; tHigh.anim = 1f;
        bReset = new GButton(); bReset.label = "重置";
        bReset.w = 70f * den; bReset.h = 30f * den;
        bReset.x = panelX + panelW - pad - bReset.w;
        bReset.y = ty - 4f * den;
    }

    private void rebuildShaders() {
        if (!shaderSupported) return;
        plainRS = new RuntimeShader(GlassShaders.ROUNDED_RECT_REFRACTION);
        plainRS.setInputShader("content", contentShader);
        dispersionRS = new RuntimeShader(GlassShaders.ROUNDED_RECT_REFRACTION_DISPERSION);
        dispersionRS.setInputShader("content", contentShader);
        highShader = new RuntimeShader(GlassShaders.DEFAULT_HIGHLIGHT);
        highlightGlobalsSet = false;
    }

    public void resetAll(boolean shapesToo) {
        refractionHeightDp = 12f; refractionAmountDp = 24f; cornerRadiusDp = 28f; dispersion = 0.5f;
        depthEffect = false; highlightOn = true;
        sHeight.value = 12; sAmount.value = 24; sRadius.value = 28; sDisp.value = 50;
        tDisp.on = false; tDepth.on = false; tHigh.on = true;
        if (shapesToo) { placed = false; placeShapes(); }
        invalidate();
    }

    // ---------- 玻璃绘制原语 ----------

    private void setRefractionUniforms(RuntimeShader rs, float l, float t, float w, float h, float r,
                                       float heightPx, float amountPx, float depth, float aberr) {
        rs.setFloatUniform("size", w, h);
        rs.setFloatUniform("offset", -l, -t);
        rs.setFloatUniform("cornerRadii", r, r, r, r);
        rs.setFloatUniform("refractionHeight", heightPx);
        rs.setFloatUniform("refractionAmount", amountPx);
        rs.setFloatUniform("depthEffect", depth);
        if (aberr >= 0f) rs.setFloatUniform("chromaticAberration", aberr);
    }

    private void setHighlightUniforms(float w, float h, float r) {
        if (highShader == null) return;
        if (!highlightGlobalsSet) {
            // HighlightStyle.Default: White 50%, angle 45°, falloff 1（全局参数只设一次）
            highShader.setFloatUniform("color", 1f, 1f, 1f, 0.5f);
            highShader.setFloatUniform("angle", (float) Math.toRadians(45));
            highShader.setFloatUniform("falloff", 1f);
            highlightGlobalsSet = true;
        }
        highShader.setFloatUniform("size", w, h);
        highShader.setFloatUniform("cornerRadii", r, r, r, r);
    }

    /** 画一块玻璃矩形：折射填充 + 可选色罩 + 高光描边。返回前 path 即该矩形。 */
    private void drawGlassRect(Canvas c, float l, float t, float w, float h, float r,
                               RuntimeShader rs, float heightDp, float amountDp,
                               float depth, float aberr, Integer tintColor) {
        float heightPx = Math.min(heightDp, Math.min(w, h) / 2f / den) * den;
        setRefractionUniforms(rs, l, t, w, h, r, heightPx, -amountDp * den, depth, aberr);
        glassPaint.setShader(rs);
        path.reset();
        path.addRoundRect(l, t, l + w, t + h, r, r, Path.Direction.CW);
        c.drawPath(path, glassPaint);
        if (tintColor != null) {
            tintPaint.setColor(tintColor);
            c.drawPath(path, tintPaint);
        }
        if (highlightOn) {
            setHighlightUniforms(w, h, r);
            strokePaint.setShader(highShader);
            c.drawPath(path, strokePaint);
            strokePaint.setShader(null);
        }
    }

    private void drawGlassShape(Canvas c, Shape sh, boolean useDispersion) {
        RuntimeShader rs = useDispersion && dispersionOn() ? dispersionRS : plainRS;
        drawGlassRect(c, sh.left, sh.top, sh.width, sh.height, sh.cornerRadius, rs,
                refractionHeightDp, refractionAmountDp, depthEffect ? 1f : 0f,
                useDispersion && dispersionOn() ? dispersion : -1f, null);
    }

    private boolean dispersionOn() { return tDisp != null && tDisp.on; }

    // ---------- 绘制 ----------

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (backdrop == null) return;
        canvas.drawBitmap(backdrop, 0, 0, null);

        // 提示文字
        labelPaint.setAlpha(150);
        canvas.drawText("液态玻璃 · 全玻璃 UI v2.0 —— 拖动玻璃与滑块", 14f * den, 26f * den, labelPaint);
        labelPaint.setAlpha(216);

        if (!shaderSupported) {
            if (!toastShown) {
                toastShown = true;
                android.widget.Toast.makeText(getContext(),
                        "系统低于 Android 13，折射 shader 不可用，显示降级效果",
                        android.widget.Toast.LENGTH_LONG).show();
            }
            path.reset(); path.addRoundRect(panelX, panelY, panelX + panelW, panelY + panelH,
                    PANEL_RADIUS_DP * den, PANEL_RADIUS_DP * den, Path.Direction.CW);
            canvas.drawPath(path, fallbackPaint);
            drawWidgetsFallback(canvas);
            return;
        }

        // 演示玻璃
        drawGlassShape(canvas, card, true);
        drawGlassShape(canvas, fab, true);

        // 控制面板玻璃
        drawGlassRect(canvas, panelX, panelY, panelW, panelH, PANEL_RADIUS_DP * den,
                plainRS, 10f, 18f, 0f, -1f, 0x12FFFFFF);

        drawSliders(canvas);
        drawToggles(canvas);
        drawButton(canvas);
        animateToggles();
    }

    private void drawSliders(Canvas c) {
        for (Slider s : new Slider[]{sHeight, sAmount, sRadius, sDisp}) {
            c.drawText(s.label, s.x, s.y + 11f * den, labelPaint);
            String v = String.valueOf((int) s.value) + s.unit;
            c.drawText(v, s.x + s.w - valuePaint.measureText(v), s.y + 11f * den, valuePaint);
            // 轨道：细玻璃条
            float gy = s.y + 24f * den;
            float gh = 8f * den, gr = gh / 2f;
            float gRadius = Math.min(gr, gh / 2f);
            drawGlassRect(c, s.trackL(), gy - gh / 2f, s.trackR() - s.trackL(), gh, gRadius,
                    plainRS, 4f, 6f, 0f, -1f, 0x1AFFFFFF);
            // 填充段
            fillPaint.setColor(0xCC8EA6FF);
            float fx1 = s.trackL() + gRadius;
            float fx2 = Math.max(fx1, s.cx());
            path.reset();
            path.addRoundRect(fx1, gy - gh / 2f + 1f * den, fx2, gy + gh / 2f - 1f * den,
                    (gh - 2f * den) / 2f, (gh - 2f * den) / 2f, Path.Direction.CW);
            c.drawPath(path, fillPaint);
            // 滑块：玻璃珠
            drawGlassRect(c, s.cx() - s.thumbR(), gy - s.thumbR(), 2 * s.thumbR(), 2 * s.thumbR(),
                    s.thumbR(), plainRS, 6f, 10f, 0f, -1f, 0x22FFFFFF);
        }
    }

    private void drawToggles(Canvas c) {
        for (Toggle t : new Toggle[]{tDisp, tDepth, tHigh}) {
            // 轨道玻璃胶囊
            drawGlassRect(c, t.x, t.y, t.w, t.h, t.h / 2f, plainRS, 4f, 8f, 0f, -1f,
                    t.on ? 0xE6809CFF : 0x24FFFFFF);
            // 旋钮玻璃珠
            float kr = t.h / 2f - 2f * den;
            float kx = t.x + kr + 2f * den + t.anim * (t.w - 2f * kr - 4f * den);
            drawGlassRect(c, kx - kr, t.y + t.h / 2f - kr, 2 * kr, 2 * kr, kr,
                    plainRS, 4f, 8f, 0f, -1f, null);
            // 标签
            c.drawText(t.label, t.x + t.w + 4f * den, t.y + t.h / 2f + 4f * den, labelPaint);
        }
    }

    private void drawButton(Canvas c) {
        drawGlassRect(c, bReset.x, bReset.y, bReset.w, bReset.h, bReset.h / 2f,
                plainRS, 6f, 12f, 0f, -1f, 0x1FFFFFFF);
        float tw = labelPaint.measureText(bReset.label);
        c.drawText(bReset.label, bReset.x + bReset.w / 2f - tw / 2f,
                bReset.y + bReset.h / 2f + 4f * den, labelPaint);
    }

    private void drawWidgetsFallback(Canvas c) {
        for (Slider s : new Slider[]{sHeight, sAmount, sRadius, sDisp}) {
            c.drawText(s.label, s.x, s.y + 11f * den, labelPaint);
            groovePaint.setAlpha(60);
            c.drawRoundRect(s.trackL(), s.y + 22f * den, s.trackR(), s.y + 30f * den,
                    4f * den, 4f * den, groovePaint);
            c.drawCircle(s.cx(), s.y + 26f * den, 10f * den, fallbackPaint);
        }
        for (Toggle t : new Toggle[]{tDisp, tDepth, tHigh}) {
            c.drawRoundRect(t.x, t.y, t.x + t.w, t.y + t.h, t.h / 2f, t.h / 2f, fallbackPaint);
            c.drawCircle(t.x + (t.on ? t.w - t.h / 2f : t.h / 2f), t.y + t.h / 2f, t.h / 2f - 2f * den, groovePaint);
            c.drawText(t.label, t.x + t.w + 4f * den, t.y + t.h / 2f + 4f * den, labelPaint);
        }
        c.drawRoundRect(bReset.x, bReset.y, bReset.x + bReset.w, bReset.y + bReset.h,
                bReset.h / 2f, bReset.h / 2f, fallbackPaint);
        float tw = labelPaint.measureText(bReset.label);
        c.drawText(bReset.label, bReset.x + bReset.w / 2f - tw / 2f,
                bReset.y + bReset.h / 2f + 4f * den, labelPaint);
    }

    private void animateToggles() {
        boolean moving = false;
        for (Toggle t : new Toggle[]{tDisp, tDepth, tHigh}) {
            float target = t.on ? 1f : 0f;
            float d = target - t.anim;
            if (Math.abs(d) > 0.01f) {
                t.anim += d * 0.35f;
                moving = true;
            } else {
                t.anim = target;
            }
        }
        if (moving) postInvalidateOnAnimation();
    }

    // ---------- 交互 ----------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                Slider s = hitSlider(x, y);
                if (s != null) {
                    touchMode = M_SLIDER;
                    activeSlider = s;
                    updateSlider(s, x);
                    return true;
                }
                Toggle t = hitToggle(x, y);
                if (t != null) { t.on = !t.on; invalidate(); return true; }
                if (hitButton(x, y)) { resetAll(true); return true; }
                Shape sh = hitShape(x, y);
                if (sh != null) {
                    touchMode = M_SHAPE;
                    draggingShape = sh;
                    dragDx = x - sh.left;
                    dragDy = y - sh.top;
                    return true;
                }
                return false;
            }
            case MotionEvent.ACTION_MOVE: {
                if (touchMode == M_SLIDER && activeSlider != null) {
                    updateSlider(activeSlider, x);
                    return true;
                }
                if (touchMode == M_SHAPE && draggingShape != null) {
                    draggingShape.left = clamp(x - dragDx, -draggingShape.width * 0.4f,
                            getWidth() - draggingShape.width * 0.6f);
                    draggingShape.top = clamp(y - dragDy, -draggingShape.height * 0.4f,
                            getHeight() - draggingShape.height * 0.6f);
                    invalidate();
                    return true;
                }
                return false;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                touchMode = M_NONE;
                activeSlider = null;
                draggingShape = null;
                return true;
        }
        return false;
    }

    private void updateSlider(Slider s, float x) {
        float n = clamp((x - s.trackL() - s.thumbR()) / s.thumbTravel(), 0f, 1f);
        s.value = s.min + n * (s.max - s.min);
        applySlider(s);
        invalidate();
    }

    private void applySlider(Slider s) {
        if (s == sHeight) refractionHeightDp = s.value;
        else if (s == sAmount) refractionAmountDp = s.value;
        else if (s == sRadius) { cornerRadiusDp = s.value; placeShapes(); }
        else if (s == sDisp) dispersion = s.value / 100f;
    }

    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : (v > hi ? hi : v); }

    private Slider hitSlider(float x, float y) {
        float pad = 16f * den;
        for (Slider s : new Slider[]{sHeight, sAmount, sRadius, sDisp}) {
            float ty = s.y + 26f * den;
            if (x >= s.x - pad && x <= s.x + s.w + pad && y >= s.y - pad && y <= ty + pad) return s;
        }
        return null;
    }

    private Toggle hitToggle(float x, float y) {
        float pad = 10f * den;
        for (Toggle t : new Toggle[]{tDisp, tDepth, tHigh}) {
            if (x >= t.x - pad && x <= t.x + t.w + 30f * den && y >= t.y - pad && y <= t.y + t.h + pad) return t;
        }
        return null;
    }

    private boolean hitButton(float x, float y) {
        float pad = 8f * den;
        return x >= bReset.x - pad && x <= bReset.x + bReset.w + pad
                && y >= bReset.y - pad && y <= bReset.y + bReset.h + pad;
    }

    private Shape hitShape(float x, float y) {
        float pad = 12f * den;
        if (Math.abs(x - (fab.left + fab.width / 2f)) <= fab.width / 2f + pad
                && Math.abs(y - (fab.top + fab.height / 2f)) <= fab.height / 2f + pad) return fab;
        if (x >= card.left - pad && x <= card.left + card.width + pad
                && y >= card.top - pad && y <= card.top + card.height + pad) return card;
        return null;
    }
}
