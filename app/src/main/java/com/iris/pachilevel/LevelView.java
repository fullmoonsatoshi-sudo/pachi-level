package com.iris.pachilevel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * バブルレベル風の水平器表示。
 * 中央に丸い気泡管、下に横方向（X）、右に縦方向（Y）の棒状気泡管を描く。
 */
public class LevelView extends View {

    /** 「水平」とみなす角度（度） */
    public static final float LEVEL_THRESHOLD = 0.2f;
    /** 気泡の動き方（小さいほど敏感） */
    private static final float K = 8f;

    private float angleX = 0f, angleY = 0f;     // 表示用（なめらか）
    private boolean frozen = false;
    private long flashStart = 0;

    private final Paint liquid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thin = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint target = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bubble = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flash = new Paint();

    // レイアウト
    private float cx, cy, R, bubbleR;
    private final RectF hTube = new RectF();
    private final RectF vTube = new RectF();
    private float tubeT;
    private int lastW = -1, lastH = -1;

    private static final int LIQ_LIGHT = 0xFFD6F56A;
    private static final int LIQ_DARK = 0xFF7DAE14;
    private static final int LIQ_OK_LIGHT = 0xFF7CF7A0;
    private static final int LIQ_OK_DARK = 0xFF1E9E4A;

    public LevelView(Context c) {
        super(c);
        float d = getResources().getDisplayMetrics().density;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(4 * d);
        rim.setColor(0xFF2B2F33);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2 * d);
        line.setColor(0xAA203008);
        thin.setStyle(Paint.Style.STROKE);
        thin.setStrokeWidth(1 * d);
        thin.setColor(0x66203008);
        target.setStyle(Paint.Style.STROKE);
        target.setStrokeWidth(2.5f * d);
        shine.setStyle(Paint.Style.FILL);
        shine.setColor(0x88FFFFFF);
        label.setColor(0x99203008);
        label.setTextSize(10 * d);
        label.setTextAlign(Paint.Align.CENTER);
        flash.setColor(Color.WHITE);
        setBackgroundColor(0xFF15181B);
    }

    public void setAngles(float x, float y) {
        if (frozen) return;
        angleX = x;
        angleY = y;
        invalidate();
    }

    public void setFrozen(boolean f) {
        frozen = f;
        invalidate();
    }

    /** 撮影時のフラッシュ演出 */
    public void flash() {
        flashStart = SystemClock.uptimeMillis();
        invalidate();
    }

    private static float map(float a) {
        return a / (Math.abs(a) + K);
    }

    private void layout(int w, int h) {
        float d = getResources().getDisplayMetrics().density;
        float m = 16 * d;
        float gap = 14 * d;
        tubeT = Math.max(44 * d, Math.min(w, h) * 0.12f);
        float s = Math.min(w - 2 * m - gap - tubeT, h - 2 * m - gap - tubeT);
        float totalW = s + gap + tubeT;
        float totalH = s + gap + tubeT;
        float left = (w - totalW) / 2f;
        float top = (h - totalH) / 2f;
        R = s / 2f;
        cx = left + R;
        cy = top + R;
        bubbleR = R * 0.17f;
        hTube.set(left, top + s + gap, left + s, top + s + gap + tubeT);
        vTube.set(left + s + gap, top, left + s + gap + tubeT, top + s);
        lastW = w;
        lastH = h;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w != lastW || h != lastH) layout(w, h);

        boolean okX = Math.abs(angleX) <= LEVEL_THRESHOLD;
        boolean okY = Math.abs(angleY) <= LEVEL_THRESHOLD;

        drawCircle(c, okX && okY);
        drawHTube(c, okX);
        drawVTube(c, okY);

        // 撮影フラッシュ
        if (flashStart > 0) {
            long t = SystemClock.uptimeMillis() - flashStart;
            if (t < 350) {
                flash.setAlpha((int) (200 * (1f - t / 350f)));
                c.drawRect(0, 0, w, h, flash);
                postInvalidateOnAnimation();
            } else {
                flashStart = 0;
            }
        }
    }

    private void setLiquid(float x0, float y0, float x1, float y1, boolean ok) {
        liquid.setShader(new LinearGradient(x0, y0, x1, y1,
                ok ? LIQ_OK_LIGHT : LIQ_LIGHT, ok ? LIQ_OK_DARK : LIQ_DARK, Shader.TileMode.CLAMP));
    }

    private void drawBubble(Canvas c, float bx, float by, float r) {
        bubble.setShader(new RadialGradient(bx - r * 0.25f, by - r * 0.25f, r * 1.2f,
                new int[]{0xFFFFFFFF, 0xEEF4FFE0, 0x99D9F2A0},
                new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(bx, by, r, bubble);
        thin.setColor(0x55304010);
        c.drawCircle(bx, by, r, thin);
        c.drawCircle(bx - r * 0.35f, by - r * 0.4f, r * 0.22f, shine);
        thin.setColor(0x66203008);
    }

    private void drawCircle(Canvas c, boolean ok) {
        // 液体
        liquid.setShader(new RadialGradient(cx - R * 0.3f, cy - R * 0.3f, R * 1.5f,
                ok ? LIQ_OK_LIGHT : LIQ_LIGHT, ok ? LIQ_OK_DARK : LIQ_DARK, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, R, liquid);

        float max = R - bubbleR - rim.getStrokeWidth();

        // 目盛りの輪（1°, 5°, 15°）
        int[] marks = {1, 5, 15};
        for (int a : marks) {
            float rr = map(a) * max;
            c.drawCircle(cx, cy, rr, thin);
            c.drawText(a + "°", cx + rr * 0.7071f + 2, cy - rr * 0.7071f - 2, label);
        }
        // 十字線
        c.drawLine(cx - R, cy, cx + R, cy, thin);
        c.drawLine(cx, cy - R, cx, cy + R, thin);

        // 中央ターゲット
        target.setColor(ok ? 0xFF0B5E2A : 0xCC203008);
        c.drawCircle(cx, cy, bubbleR * 1.18f, target);

        // 気泡
        float fx = map(angleX);
        float fy = -map(angleY);
        float len = (float) Math.sqrt(fx * fx + fy * fy);
        if (len > 1f) {
            fx /= len;
            fy /= len;
        }
        drawBubble(c, cx + fx * max, cy + fy * max, bubbleR);

        c.drawCircle(cx, cy, R, rim);
    }

    private void drawHTube(Canvas c, boolean ok) {
        RectF r = hTube;
        float rad = r.height() / 2f;
        setLiquid(r.left, r.top, r.left, r.bottom, ok);
        c.drawRoundRect(r, rad, rad, liquid);

        float br = r.height() * 0.36f;
        float mid = r.centerX();
        float max = r.width() / 2f - rad;
        // 中央の2本線
        c.drawLine(mid - br * 1.15f, r.top + 4, mid - br * 1.15f, r.bottom - 4, line);
        c.drawLine(mid + br * 1.15f, r.top + 4, mid + br * 1.15f, r.bottom - 4, line);
        int[] marks = {5, 15};
        for (int a : marks) {
            float o = map(a) * max;
            c.drawLine(mid - o, r.top + r.height() * 0.3f, mid - o, r.bottom - r.height() * 0.3f, thin);
            c.drawLine(mid + o, r.top + r.height() * 0.3f, mid + o, r.bottom - r.height() * 0.3f, thin);
        }
        float bx = mid + map(angleX) * max;
        drawBubble(c, bx, r.centerY(), br);
        c.drawRoundRect(r, rad, rad, rim);
    }

    private void drawVTube(Canvas c, boolean ok) {
        RectF r = vTube;
        float rad = r.width() / 2f;
        setLiquid(r.left, r.top, r.right, r.top, ok);
        c.drawRoundRect(r, rad, rad, liquid);

        float br = r.width() * 0.36f;
        float mid = r.centerY();
        float max = r.height() / 2f - rad;
        c.drawLine(r.left + 4, mid - br * 1.15f, r.right - 4, mid - br * 1.15f, line);
        c.drawLine(r.left + 4, mid + br * 1.15f, r.right - 4, mid + br * 1.15f, line);
        int[] marks = {5, 15};
        for (int a : marks) {
            float o = map(a) * max;
            c.drawLine(r.left + r.width() * 0.3f, mid - o, r.right - r.width() * 0.3f, mid - o, thin);
            c.drawLine(r.left + r.width() * 0.3f, mid + o, r.right - r.width() * 0.3f, mid + o, thin);
        }
        float by = mid - map(angleY) * max;
        drawBubble(c, r.centerX(), by, br);
        c.drawRoundRect(r, rad, rad, rim);
    }
}
