package com.vanmypq.laze;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.ArrayList;

/** Lớp phủ toàn màn hình: chấm laze (giữ ngón tay) + vẽ chú thích. */
public class OverlayView extends View {

    public interface Host {
        /** Chế độ Laze: thao tác nhanh (chạm/vuốt) được phát lại xuống ứng dụng bên dưới. */
        void onReplay(ArrayList<float[]> pts, long durationMs);
    }

    public static final int PASS = 0, LASER = 1, PEN = 2, HILITE = 3, ERASER = 4;

    private static class Stroke {
        final Path path = new Path();
        final ArrayList<float[]> pts = new ArrayList<>();
        int color;
        float width;
        boolean hl;

        void add(float x, float y) {
            if (pts.isEmpty()) {
                path.moveTo(x, y);
            } else {
                float[] l = pts.get(pts.size() - 1);
                path.quadTo(l[0], l[1], (x + l[0]) / 2f, (y + l[1]) / 2f);
            }
            pts.add(new float[]{x, y});
        }
    }

    private static final long LONG_PRESS_MS = 350;
    private static final long LASER_HIDE_MS = 700;

    public Host host;
    private int mode = PASS;
    public int color = 0xFFE53935;
    public float width;

    private final ArrayList<Stroke> strokes = new ArrayList<>();
    private Stroke cur;

    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint laserPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final int slop;

    // laser
    private boolean laserOn = false;
    private float lx, ly;
    private final ArrayList<float[]> replayPts = new ArrayList<>();
    private long downTime;
    private boolean moved;
    private float downX, downY;

    private final Runnable longPress = new Runnable() {
        @Override public void run() {
            laserOn = true;
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            invalidate();
        }
    };
    private final Runnable hideLaser = new Runnable() {
        @Override public void run() {
            laserOn = false;
            invalidate();
        }
    };

    public OverlayView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        width = 6 * density;
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        dotPaint.setStyle(Paint.Style.FILL);
        laserPaint.setStyle(Paint.Style.FILL);
        float r = 26 * density;
        laserPaint.setShader(new RadialGradient(0, 0, r,
                new int[]{0xFFFFFFFF, 0xFFFF1010, 0x00FF0000},
                new float[]{0f, 0.38f, 1f}, Shader.TileMode.CLAMP));
    }

    public int getMode() { return mode; }

    public void setMode(int m) {
        mode = m;
        removeCallbacks(longPress);
        removeCallbacks(hideLaser);
        laserOn = false;
        cur = null;
        invalidate();
    }

    public void undo() {
        if (!strokes.isEmpty()) {
            strokes.remove(strokes.size() - 1);
            invalidate();
        }
    }

    public void clearAll() {
        strokes.clear();
        cur = null;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        for (Stroke s : strokes) drawStroke(c, s);
        if (cur != null) drawStroke(c, cur);
        if (laserOn) {
            c.save();
            c.translate(lx, ly);
            c.drawCircle(0, 0, 26 * density, laserPaint);
            c.restore();
        }
    }

    private void drawStroke(Canvas c, Stroke s) {
        float w = s.hl ? s.width * 3f : s.width;
        int a = s.hl ? 100 : 255;
        if (s.pts.size() == 1) {
            dotPaint.setColor(s.color);
            dotPaint.setAlpha(a);
            float[] p = s.pts.get(0);
            c.drawCircle(p[0], p[1], w / 2f, dotPaint);
        } else {
            strokePaint.setColor(s.color);
            strokePaint.setAlpha(a);
            strokePaint.setStrokeWidth(w);
            c.drawPath(s.path, strokePaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (mode) {
            case LASER: return touchLaser(e, x, y);
            case PEN:
            case HILITE: return touchDraw(e, x, y);
            case ERASER: return touchErase(e, x, y);
            default: return false;
        }
    }

    private boolean touchLaser(MotionEvent e, float x, float y) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                removeCallbacks(hideLaser);
                laserOn = false;
                lx = downX = x;
                ly = downY = y;
                downTime = e.getEventTime();
                moved = false;
                replayPts.clear();
                replayPts.add(new float[]{x, y});
                postDelayed(longPress, LONG_PRESS_MS);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (laserOn) {
                    lx = x;
                    ly = y;
                    invalidate();
                } else {
                    replayPts.add(new float[]{x, y});
                    if (!moved && Math.hypot(x - downX, y - downY) > slop) {
                        moved = true;
                        removeCallbacks(longPress);
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
                removeCallbacks(longPress);
                if (laserOn) {
                    postDelayed(hideLaser, LASER_HIDE_MS);
                } else if (host != null) {
                    replayPts.add(new float[]{x, y});
                    host.onReplay(new ArrayList<>(replayPts), e.getEventTime() - downTime);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPress);
                postDelayed(hideLaser, 100);
                return true;
        }
        return true;
    }

    private boolean touchDraw(MotionEvent e, float x, float y) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                cur = new Stroke();
                cur.color = color;
                cur.width = width;
                cur.hl = (mode == HILITE);
                cur.add(x, y);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (cur != null) {
                    for (int i = 0; i < e.getHistorySize(); i++) {
                        cur.add(e.getHistoricalX(i), e.getHistoricalY(i));
                    }
                    cur.add(x, y);
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (cur != null) {
                    strokes.add(cur);
                    cur = null;
                    invalidate();
                }
                return true;
        }
        return true;
    }

    private boolean touchErase(MotionEvent e, float x, float y) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE) {
            float r = 20 * density;
            boolean changed = false;
            for (int i = strokes.size() - 1; i >= 0; i--) {
                Stroke s = strokes.get(i);
                float rr = r + (s.hl ? s.width * 1.5f : s.width / 2f);
                for (float[] p : s.pts) {
                    if (Math.hypot(p[0] - x, p[1] - y) <= rr) {
                        strokes.remove(i);
                        changed = true;
                        break;
                    }
                }
            }
            if (changed) invalidate();
        }
        return true;
    }
}
