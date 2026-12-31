package cn.xqly.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;

/**
 * 「星穹玻璃」底部 Dock 导航栏（自有设计语言）
 *  - 统一的玻璃药丸容器，与侧边药丸共用同一套材质
 *  - 邻近放大：靠近指针的图标平滑放大并向上溢出；触摸设备仅作增强，
 *    明确选中态才是主要入口指示
 *  - 选中项内嵌磨砂玻璃药丸，与侧边药丸同材质
 *  - 统一光源方向的顶部受光高光、同心圆角，跟随内容折射
 *  - 内容滚动时收拢、停止/上滚时展开（默认关闭，由功能开关控制）
 */
public class GlassDock extends LinearLayout {

    public interface OnDockClick { void onClick(int index, String path); }

    private static final String[][] ITEMS = {
            {"/", "首页"}, {"/faction-beta", "阵营"}, {"/forum", "社区"},
            {"/team", "团队"}, {"__ARCHIVE__", "档案"}, {"__DEV_PORTAL__", "开发"},
            {"__WORKBENCH__", "工作台"}, {"__MC__", "MC"}
    };
    private static final int DAWN = 0xFFFFCE86;
    private static final int DUSK = 0xFFA87CFF;
    private static final int SKY  = 0xFF6FA8FF;
    private static final float MAG_GAIN = 0.85f;    // 最大放大增量
    private static final float SIGMA = 0.55f;   // 受影响半径系数（以单格宽度计）

    private final DockItem[] items = new DockItem[ITEMS.length];
    private final GlassDrawable glass;
    private final RefractionLens lens = new RefractionLens();   // 液态折射镜片（借鉴 liquid-glass 光学内核）
    private OnDockClick listener;
    private int active = 0;
    private float scale = 1f;
    private boolean dayMode = false;         // 日间/夜间调光，随主题切换
    private boolean lensEnabled = true;      // 可在 ECO / 低性能设备关闭

    // 镜片跟手滑动与抬起淡退状态
    private float lensX = -1f, lensPower = 0f;
    private ValueAnimator lensAnim;

    // 邻近放大插值状态
    private final float[] mag = new float[ITEMS.length];
    private final float[] magTarget = new float[ITEMS.length];
    private ValueAnimator magnify;
    private float touchX = -1f, touchY = -1f;
    private boolean touching = false;

    // 全局液态涟漪（叠在最上层）
    private float ripple = 0f, rippleX = 0f, rippleY = 0f;
    private ValueAnimator rippleAnim;
    private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public GlassDock(Context ctx) {
        super(ctx);
        setOrientation(HORIZONTAL);
        float density = ctx.getResources().getDisplayMetrics().density;
        int pad = (int) (8 * density);
        setPadding(pad, pad, pad, pad);
        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);

        // 容器：完整药丸（半径 > 高度一半即被 GlassDrawable 钳为半圆端）
        glass = GlassFactory.create(46 * density, DUSK, true);
        glass.attach(this);

        for (int i = 0; i < ITEMS.length; i++) {
            DockItem it = new DockItem(ctx, i, ITEMS[i][1]);
            LayoutParams lp = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
            it.setLayoutParams(lp);
            items[i] = it;
            addView(it);
        }
        for (int i = 0; i < mag.length; i++) mag[i] = 1f;
        // 镜片采样源：只重绘底栏自身的图标与文字，不触碰 WebView / 其他界面
        lens.setSourcePainter(c -> {
            float w = getWidth(), h = getHeight();
            float cell = w / ITEMS.length;
            for (int i = 0; i < items.length; i++) {
                float cx = (i + 0.5f) * cell;
                items[i].paintLensGlyph(c, cx, h, density, scale);
            }
        });
        setActive(0);
        post(() -> { if (glass != null) glass.startFlow(); });
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        glass.setBounds(0, 0, w, h);
        if (w > 0) {
            lens.layout(w, h, getResources().getDisplayMetrics().density, ITEMS.length);
            lensX = itemCenter(active, w);
            lens.capture();
            if (!touching) { updateTargets(); startMagnify(); }
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        glass.setBounds(0, 0, getWidth(), getHeight());
        glass.draw(canvas);
        super.onDraw(canvas);              // 容器背景
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);        // 先画子项（含放大后的图标）
        // 液态折射镜片：叠在子项之上，按下时跟手滑动、抬起后连续淡退
        if (lensEnabled && lensPower > 0.001f && lensX >= 0) {
            lens.setPose(lensX, getWidth(), getHeight(), lensPower, dayMode);
            lens.draw(canvas, Math.min(1f, lensPower * 1.15f));
        }
        if (ripple > 0.001f && rippleX >= 0) {
            float maxR = getWidth() * 0.55f * (0.35f + ripple);
            ripplePaint.setShader(new android.graphics.RadialGradient(rippleX, rippleY, maxR,
                    Color.argb((int) (64 * (1f - ripple)), 255, 240, 210),
                    Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawCircle(rippleX, rippleY, maxR, ripplePaint);
            ripplePaint.setShader(null);
        }
    }

    public void setOnDockClick(OnDockClick l) { listener = l; }

    public void setActive(int index) {
        if (index < 0 || index >= items.length) return;
        active = index;
        for (int i = 0; i < items.length; i++) items[i].setActive(i == index);
        glass.setAccent(index == 1 ? DAWN : (index == 2 ? SKY : DUSK));
        updateTargets();
        startMagnify();
        // 折射镜片吸附到新选中项：先抬起满强度，再连续淡退
        lens.capture();
        playLens(index);
        invalidate();
    }

    public int getActive() { return active; }

    /** 按路由标识查找底栏项索引，未找到返回 -1。 */
    public static int indexOf(String path) {
        for (int i = 0; i < ITEMS.length; i++) if (ITEMS[i][0].equals(path)) return i;
        return -1;
    }

    /** 主题切换时同步镜片的日间/夜间调光。 */
    public void setDayMode(boolean day) {
        if (dayMode == day) return;
        dayMode = day;
        invalidate();
    }

    /** ECO / 低性能设备可关闭折射镜片，退回静态玻璃。 */
    public void setLensEnabled(boolean enabled) {
        if (lensEnabled == enabled) return;
        lensEnabled = enabled;
        if (!enabled) { lensPower = 0f; if (lensAnim != null) lensAnim.cancel(); }
        invalidate();
    }

    private float itemCenter(int index, float w) {
        return (index + 0.5f) * (w / (float) ITEMS.length);
    }

    /** 镜片抬起 → 吸附到目标 → 连续淡退（对应原 GlassScreen 的 lift/settle 时间线）。 */
    private void playLens(int index) {
        if (!lensEnabled || getWidth() <= 0) return;
        if (lensAnim != null) lensAnim.cancel();
        lensX = itemCenter(index, getWidth());
        lensAnim = ValueAnimator.ofFloat(0f, 1f);
        lensAnim.setDuration(430);
        lensAnim.setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f));
        lensAnim.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            // 前 35% 抬起到满折射，其后平滑淡退但不完全定格
            lensPower = t < 0.35f ? (t / 0.35f) : (1f - (t - 0.35f) / 0.65f) * 0.92f;
            invalidate();
        });
        lensAnim.start();
    }

    /** 大屏/横屏：切换为竖向导航栏（Navigation Rail），避免挤压正文。 */
    public void setVerticalRail(boolean vertical) {
        setRail(vertical);
        setOrientation(vertical ? VERTICAL : HORIZONTAL);
        for (int i = 0; i < items.length; i++) {
            LayoutParams lp = (LayoutParams) items[i].getLayoutParams();
            if (vertical) { lp.width = LayoutParams.MATCH_PARENT; lp.height = 0; lp.weight = 1f; }
            else { lp.width = 0; lp.height = LayoutParams.MATCH_PARENT; lp.weight = 1f; }
            items[i].setLayoutParams(lp);
        }
        requestLayout();
        invalidate();
    }

    /** 设置 UI 缩放系数（平板等大屏下放大图标与文字） */
    public void setScale(float s) { scale = s; invalidate(); }

    public void startFlow() { glass.startFlow(); }
    public void stopFlow() { glass.stopFlow(); }

    /** 内容滚动时收拢导航，停止/上滚时展开（默认关闭） */
    public void setCompact(boolean compact) {
        float s = compact ? 0.90f : 1f;
        float ty = compact ? (10 * getResources().getDisplayMetrics().density) : 0f;
        animate().scaleX(s).scaleY(s).translationY(ty).alpha(compact ? 0.92f : 1f)
                .setDuration(280)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f))
                .start();
    }

    // ------------------------------------------------------------------
    // 邻近放大逻辑：触摸设备仅作为增强，选中态才是主要入口指示
    private boolean rail = false;

    public void setRail(boolean r) { rail = r; }

    private void updateTargets() {
        int n = items.length;
        float span = rail ? getHeight() : getWidth();
        if (span <= 0) return;
        float cell = span / n;
        float pointer = rail ? touchY : touchX;
        for (int i = 0; i < n; i++) {
            float center = (i + 0.5f) * cell;
            float base = (i == active) ? 1.12f : 1.0f;
            if (touching && pointer >= 0) {
                float dist = Math.abs(pointer - center);
                float x = dist / (cell * SIGMA);
                float bump = (float) Math.exp(-x * x);          // 高斯衰减：越靠近指针放大越明显
                magTarget[i] = Math.max(base, 1f + MAG_GAIN * bump);
            } else {
                magTarget[i] = base;
            }
        }
    }

    private void startMagnify() {
        if (magnify != null && magnify.isRunning()) return;
        if (magnify == null) {
            magnify = ValueAnimator.ofFloat(0f, 1f);
            magnify.setDuration(160);
            magnify.setRepeatCount(ValueAnimator.INFINITE);
            magnify.setRepeatMode(ValueAnimator.RESTART);
        }
        magnify.removeAllUpdateListeners();
        magnify.addUpdateListener(a -> {
            float maxd = 0f;
            for (int i = 0; i < mag.length; i++) {
                mag[i] += (magTarget[i] - mag[i]) * 0.30f;
                float d = Math.abs(magTarget[i] - mag[i]);
                if (d > maxd) maxd = d;
            }
            if (maxd < 0.002f) {
                for (int i = 0; i < mag.length; i++) mag[i] = magTarget[i];
                if (magnify != null) magnify.cancel();
            }
            invalidate();
        });
        magnify.start();
    }

    private int indexFromX(float pos) {
        int n = items.length;
        float span = rail ? getHeight() : getWidth();
        int idx = span > 0 ? (int) (pos / (span / n)) : 0;
        if (idx < 0) idx = 0;
        if (idx >= n) idx = n - 1;
        return idx;
    }

    private void spawnRipple(float x, float y) {
        rippleX = x; rippleY = y;
        ripple = 1f;
        if (rippleAnim != null) rippleAnim.cancel();
        rippleAnim = ValueAnimator.ofFloat(1f, 0f);
        rippleAnim.setDuration(440);
        rippleAnim.addUpdateListener(a -> { ripple = (float) a.getAnimatedValue(); invalidate(); });
        rippleAnim.start();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touching = true; touchX = e.getX(); touchY = e.getY();
                updateTargets(); startMagnify();
                spawnRipple(e.getX(), e.getY());
                if (lensEnabled && !rail) {
                    if (lensAnim != null) lensAnim.cancel();
                    lensX = touchX;
                    lensPower = 1f;         // 按住即抬起满折射，镜片跟手
                    lens.capture();
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                touchX = e.getX(); touchY = e.getY();
                updateTargets();
                if (lensEnabled && !rail) { lensX = touchX; invalidate(); }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                int idx = indexFromX(rail ? (touchY < 0 ? e.getY() : touchY) : (touchX < 0 ? e.getX() : touchX));
                touching = false; touchX = -1f; touchY = -1f;
                updateTargets(); startMagnify();
                if (lensEnabled && !rail) {
                    // 松手吸附到落点并淡退（若随后 setActive 触发则以其为准）
                    lensX = itemCenter(idx, getWidth());
                    playLens(idx);
                }
                if (e.getActionMasked() == MotionEvent.ACTION_UP && listener != null) {
                    listener.onClick(idx, ITEMS[idx][0]);
                }
                return true;
            }
        }
        return super.onTouchEvent(e);
    }

    // ------------------------------------------------------------------
    private class DockItem extends View {
        final int index;
        final String label;
        boolean isActive;
        final GlassDrawable pill;       // 选中态内嵌磨砂玻璃药丸
        final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float density;

        DockItem(Context ctx, int index, String label) {
            super(ctx);
            this.index = index;
            this.label = label;
            density = ctx.getResources().getDisplayMetrics().density;
            pill = GlassFactory.create(18 * density, DAWN, false);
            pill.setSmoked(false);
            pill.attach(this);
            icon.setStyle(Paint.Style.STROKE);
            icon.setStrokeCap(Paint.Cap.ROUND);
            icon.setStrokeJoin(Paint.Join.ROUND);
            text.setTextAlign(Paint.Align.CENTER);
            text.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
            dot.setStyle(Paint.Style.FILL);
            setWillNotDraw(false);
        }

        void setActive(boolean b) { isActive = b; }

        /**
         * 在离屏 Canvas 上绘制本格图标与文字，作为折射镜片的采样源。
         * 坐标按 cx（格中心）/ h（栏高）给定，与真实子项绘制保持同一套矢量图标。
         */
        void paintLensGlyph(Canvas c, float cx, float h, float density, float scale) {
            float iconSize = 23 * density * scale;
            float iconCy = h * 0.42f;
            int col = isActive ? 0xFFFFE1A8 : Color.argb(210, 226, 234, 255);
            icon.setColor(col);
            icon.setStrokeWidth((isActive ? 2.0f : 1.7f) * density * scale);
            icon.setShader(null);
            drawIcon(c, index, cx, iconCy, iconSize, icon, col);
            icon.setShader(null);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float m = mag[index];
            float cx = w / 2f;

            c.save();
            // 以底部中心为轴放大：图标向上溢出，保持同心圆角连续
            c.scale(m, m, cx, h * 0.92f);

            // 选中态：内嵌磨砂玻璃药丸，明确指示当前入口
            if (isActive) {
                float pw = w * 0.84f, ph = h * 0.74f;
                RectF pr = new RectF(cx - pw / 2, (h - ph) / 2, cx + pw / 2, (h + ph) / 2);
                pill.setBounds((int) pr.left, (int) pr.top, (int) pr.right, (int) pr.bottom);
                pill.setIntensity(0.92f);
                pill.setAccent(index == 1 ? DAWN : (index == 2 ? SKY : DUSK));
                pill.draw(c);
            }

            float iconSize = 23 * density * scale;
            float iconCy = h * 0.42f;
            int col = isActive ? 0xFFFFE1A8 : Color.argb(176, 226, 234, 255);
            icon.setColor(col);
            icon.setStrokeWidth((isActive ? 2.0f : 1.7f) * density * scale);
            if (isActive) {
                icon.setShader(new LinearGradient(cx - iconSize / 2, iconCy - iconSize / 2,
                        cx + iconSize / 2, iconCy + iconSize / 2,
                        new int[]{0xFFFFD88F, 0xFFFFF4DC}, null, Shader.TileMode.CLAMP));
            } else {
                icon.setShader(null);
            }
            drawIcon(c, index, cx, iconCy, iconSize, icon, col);
            icon.setShader(null);

            text.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10.5f * scale, getResources().getDisplayMetrics()));
            text.setColor(isActive ? 0xFFFFE7BC : Color.argb(158, 220, 230, 255));
            Paint.FontMetrics fm = text.getFontMetrics();
            c.drawText(label, cx, h * 0.80f - (fm.ascent + fm.descent) / 2f, text);

            if (isActive) {
                float d = 9 * density * scale;
                dot.setShader(new LinearGradient(cx - d, 0, cx + d, 0,
                        new int[]{0xFFA87CFF, 0xFFFFCE86, 0xFFFFCE86, 0xFFA87CFF}, null, Shader.TileMode.CLAMP));
                c.drawRoundRect(new RectF(cx - d, h - 5.5f * density * scale, cx + d, h - 3.5f * density * scale),
                        2 * density * scale, 2 * density * scale, dot);
                dot.setShader(null);
            }
            c.restore();
        }

        private void drawIcon(Canvas c, int type, float cx, float cy, float size, Paint p, int col) {
            Path path = new Path();
            float s = size / 24f;
            switch (type) {
                case 0: // 首页
                    path.moveTo(3, 10.6f); path.lineTo(12, 3.2f); path.lineTo(21, 10.6f);
                    path.moveTo(5.6f, 9.2f); path.lineTo(5.6f, 20.5f);
                    path.lineTo(18.4f, 20.5f); path.lineTo(18.4f, 9.2f);
                    path.moveTo(9.7f, 20.5f); path.lineTo(9.7f, 14.2f);
                    path.lineTo(14.3f, 14.2f); path.lineTo(14.3f, 20.5f);
                    break;
                case 1: // 阵营：盾 + 星
                    path.moveTo(12, 2.4f); path.lineTo(20, 5.9f); path.lineTo(20, 12f);
                    path.quadTo(20, 17.4f, 12, 21.6f);
                    path.quadTo(4, 17.4f, 4, 12f);
                    path.lineTo(4, 5.9f); path.close();
                    path.moveTo(12, 8f); path.lineTo(12, 16f);
                    path.moveTo(8.6f, 12f); path.lineTo(15.4f, 12f);
                    break;
                case 2: // 社区：双气泡
                    path.moveTo(3.6f, 5.4f); path.lineTo(16.4f, 5.4f);
                    path.quadTo(18, 5.4f, 18, 7f);
                    path.lineTo(18, 13.4f); path.quadTo(18, 15, 16.4f, 15);
                    path.lineTo(9.6f, 15); path.lineTo(5.6f, 18.4f);
                    path.lineTo(5.6f, 15); path.lineTo(3.6f, 15);
                    path.quadTo(2, 15, 2, 13.4f);
                    path.lineTo(2, 7f); path.quadTo(2, 5.4f, 3.6f, 5.4f); path.close();
                    path.moveTo(20.2f, 8.6f); path.lineTo(21.2f, 8.6f);
                    path.quadTo(22, 8.6f, 22, 9.4f); path.lineTo(22, 16.6f);
                    path.quadTo(22, 17.4f, 21.2f, 17.4f); path.lineTo(20.2f, 17.4f);
                    path.lineTo(20.2f, 20f); path.lineTo(17.6f, 17.4f);
                    break;
                case 3: // 团队
                    path.addCircle(12, 7.4f, 3.1f, Path.Direction.CW);
                    path.moveTo(5.6f, 19.4f); path.quadTo(5.6f, 13.8f, 12, 13.8f);
                    path.quadTo(18.4f, 13.8f, 18.4f, 19.4f);
                    path.moveTo(4.2f, 9.2f); path.quadTo(4.2f, 6.8f, 6.4f, 6.8f);
                    path.moveTo(19.8f, 9.2f); path.quadTo(19.8f, 6.8f, 17.6f, 6.8f);
                    break;
                default: // 档案：书页
                    path.moveTo(4.5f, 3.6f); path.lineTo(10.5f, 3.6f);
                    path.quadTo(12, 3.6f, 12, 5.2f); path.lineTo(12, 20.2f);
                    path.quadTo(12, 18.6f, 10.5f, 18.6f); path.lineTo(4.5f, 18.6f); path.close();
                    path.moveTo(19.5f, 3.6f); path.lineTo(13.5f, 3.6f);
                    path.quadTo(12, 3.6f, 12, 5.2f); path.lineTo(12, 20.2f);
                    path.quadTo(12, 18.6f, 13.5f, 18.6f); path.lineTo(19.5f, 18.6f); path.close();
                    path.moveTo(6.4f, 8f); path.lineTo(9.6f, 8f);
                    path.moveTo(14.4f, 8f); path.lineTo(17.6f, 8f);
                    break;
            }
            Matrix mm = new Matrix();
            mm.setScale(s, s);
            mm.postTranslate(cx - size / 2f, cy - size / 2f);
            path.transform(mm);
            p.setStyle(Paint.Style.STROKE);
            c.drawPath(path, p);
            if (type == 3) {
                Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
                fill.setColor(col);
                fill.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - 4.6f * s, 1.0f * s, fill);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) { return false; } // 点击由 Dock 统一处理
    }
}
