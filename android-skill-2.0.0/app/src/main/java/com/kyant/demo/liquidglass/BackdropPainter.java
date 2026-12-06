package com.kyant.demo.liquidglass;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;

/** 背景画师：渐变 + 斜条纹 + 棋盘 + 彩色圆 + 亮线 + 大字。折射要有东西可"掰弯"。 */
public final class BackdropPainter {
    private BackdropPainter() {}

    public static Bitmap paint(int w, int h) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float d = w / 420f; // 简易密度感（以 ~420px 宽为基准缩放）

        // 对角渐变 #667eea -> #764ba2
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, w, h, 0xFF667EEA, 0xFF764BA2, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);

        // 斜条纹
        p.setShader(null);
        p.setColor(0x12FFFFFF);
        p.setStrokeWidth(10 * d);
        c.save();
        c.rotate(45, w / 2f, h / 2f);
        float span = (w + h);
        for (float i = -span; i < span; i += 44 * d) {
            c.drawLine(i, -span, i, span, p);
        }
        c.restore();

        // 棋盘
        p.setColor(0x0DFFFFFF);
        float cell = 24 * d;
        for (float y = 0; y < h; y += cell)
            for (float x = ((int) (y / cell) % 2) * cell; x < w; x += cell * 2)
                c.drawRect(x, y, Math.min(x + cell, w), Math.min(y + cell, h), p);

        // 彩色圆（看色散）
        circle(c, w * 0.16f, h * 0.74f, 30 * d, 0xFFFFAA50);
        circle(c, w * 0.86f, h * 0.80f, 26 * d, 0xFF50DCFF);
        circle(c, w * 0.52f, h * 0.90f, 22 * d, 0xFF78FF96);

        // 亮线：横一条（穿过玻璃中心）+ 竖一条
        p.setColor(0xF2FFFFFF);
        c.drawRect(0, h * 0.42f - 1.5f * d, w, h * 0.42f + 1.5f * d, p);
        p.setColor(0xCCFFFFFF);
        c.drawRect(w * 0.5f - 1f * d, 0, w * 0.5f + 1f * d, h, p);

        // 大字
        p.setColor(0xE6FFFFFF);
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setTextSize(Math.min(46 * d, w * 0.09f));
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText("液态玻璃 Liquid Glass", w / 2f, h * 0.18f, p);
        p.setColor(0x99FFFFFF);
        p.setTextSize(13 * d);
        p.setTypeface(Typeface.DEFAULT);
        c.drawText("原版 AGSL shader · lens(12dp, 24dp) · 拖动玻璃试试", w / 2f, h * 0.18f + 22 * d, p);
        return bmp;
    }

    private static void circle(Canvas c, float cx, float cy, float r, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        c.drawCircle(cx, cy, r, p);
    }
}
