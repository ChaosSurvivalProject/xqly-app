package cn.xqly.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import cn.xqly.app.core.RefractionOptics;

/**
 * 液态折射镜片 —— 借鉴 yinzige/liquid-glass（0BSD）的「跟手镜片」视觉，
 * 用本项目自研 RefractionOptics 纯数学内核实现：边缘放大、RGB 色散、
 * 唇边轨道高光、日间/夜间双调光。
 *
 * 隐私边界：镜片只采样底栏「自身绘制」的图标与文字（离屏 Canvas），
 * 不读取 WebView、其他应用或系统界面。所有运算为普通 Canvas 位图操作，
 * API28 起即可运行；与 GlassFactory 的真实背景模糊叠加后即为满血效果。
 */
public final class RefractionLens {

    /** 由宿主提供底栏内容的离屏绘制（图标 + 文字）。 */
    public interface SourcePainter {
        void paint(Canvas c);
    }

    private RefractionOptics.Field field;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RefractionOptics.Pose pose = new RefractionOptics.Pose();

    private Bitmap sourceBmp, lensBmp;
    private Canvas sourceCanvas;
    private int[] sourcePixels, lensPixels;
    private int srcW, srcH;
    private float sampleScale, lensWpx, lensHpx;
    private SourcePainter painter;
    private boolean ready;

    public void setSourcePainter(SourcePainter p) { painter = p; }

    /** 依据底栏尺寸创建采样位图与光学场。tabCount 用于估算单个镜片宽度。 */
    public void layout(int w, int h, float density, int tabCount) {
        if (w <= 0 || h <= 0) return;
        sampleScale = Math.min(2f, Math.max(1f, density));
        srcW = Math.max(2, Math.round(w * sampleScale));
        srcH = Math.max(2, Math.round(h * sampleScale));
        if (sourceBmp == null || sourceBmp.getWidth() != srcW || sourceBmp.getHeight() != srcH) {
            sourceBmp = Bitmap.createBitmap(srcW, srcH, Bitmap.Config.ARGB_8888);
            sourceCanvas = new Canvas(sourceBmp);
            sourcePixels = new int[srcW * srcH];
        }
        float tabW = w / (float) Math.max(1, tabCount);
        lensWpx = Math.min(srcW - 4, tabW * 1.72f * sampleScale);
        lensHpx = Math.max(2, srcH - 4);
        field = new RefractionOptics.Field(lensWpx, lensHpx, 1f);
        lensPixels = new int[field.width * field.height];
        lensBmp = Bitmap.createBitmap(field.width, field.height, Bitmap.Config.ARGB_8888);
        ready = false;
    }

    /** 重新捕获底栏内容作为采样源（选中项变化 / 尺寸变化后调用）。 */
    public void capture() {
        if (sourceBmp == null || painter == null) { ready = sourceBmp != null; return; }
        sourceBmp.eraseColor(0);
        sourceCanvas.save();
        sourceCanvas.scale(sampleScale, sampleScale);
        painter.paint(sourceCanvas);
        sourceCanvas.restore();
        sourceBmp.getPixels(sourcePixels, 0, srcW, 0, 0, srcW, srcH);
        ready = true;
    }

    /**
     * 设置镜片位姿。centerX / dockW / dockH 均为 dp（底栏坐标系）；
     * 托盘取整个底栏，镜片相对托盘滑动时唇边高光随之移动。
     */
    public void setPose(float centerX, float dockW, float dockH, float power, boolean day) {
        pose.x = centerX * sampleScale;
        pose.y = dockH * .5f * sampleScale;
        pose.sx = 1f;
        pose.sy = 1f;
        pose.power = Math.max(0f, Math.min(1f, power));
        pose.day = day;
        pose.textureX = pose.x - lensWpx * .5f;
        pose.textureY = pose.y - lensHpx * .5f;
        pose.textureScale = 1f;
        pose.trayX = dockW * .5f * sampleScale;
        pose.trayY = dockH * .5f * sampleScale;
        pose.trayHalfWidth = dockW * .5f * sampleScale;
        pose.trayHalfHeight = dockH * .5f * sampleScale;
    }

    /** 把镜片画到底栏 Canvas；alpha 用于整体淡入 / 连续淡退。 */
    public void draw(Canvas c, float alpha) {
        if (field == null || !ready || alpha <= .001f) return;
        field.render(sourcePixels, srcW, srcH, pose, lensPixels);
        lensBmp.setPixels(lensPixels, 0, field.width, 0, 0, field.width, field.height);
        float dx = (pose.x - lensWpx * .5f) / sampleScale;
        float dy = (pose.y - lensHpx * .5f) / sampleScale;
        float dw = lensWpx / sampleScale, dh = lensHpx / sampleScale;
        RectF dst = new RectF(dx, dy, dx + dw, dy + dh);
        paint.setAlpha(Math.round(255 * Math.max(0f, Math.min(1f, alpha))));
        c.drawBitmap(lensBmp, null, dst, paint);
        paint.setAlpha(255);
    }

    /** 释放位图，供 onDetachedFromWindow 调用。 */
    public void recycle() {
        if (sourceBmp != null) sourceBmp.recycle();
        if (lensBmp != null) lensBmp.recycle();
        sourceBmp = null; lensBmp = null; field = null; ready = false;
    }
}
