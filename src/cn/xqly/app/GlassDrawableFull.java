package cn.xqly.app;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

/**
 * 「满血液态玻璃」绘制层 —— 仅 API 34+（Android 14+）启用。
 *
 * 与兼容框架 GlassDrawable 的差异：
 * 1) 通过 View.setRenderEffect 施加真实背景模糊 + 饱和度增强（RenderEffect，API 31+），
 *    玻璃体背后的网页内容会被真实模糊，而非用半透明色模拟；
 * 2) 叠加色散折射：把 accent 拆成 R/B 双通道偏移光斑（参考 Liquid Glass 思路）；
 * 3) 更锐利的双段边缘高光与顶部受光，制造"液态透镜"厚度感。
 *
 * 本类只被 GlassFactory 在 GlassTier.FULL 时实例化；兼容设备上不会加载其渲染路径。
 * 所有 RenderEffect 相关调用走反射，确保即使在低版本被误加载也不会 VerifyError。
 */
public final class GlassDrawableFull extends GlassDrawable {

    private View host;
    private boolean effectApplied;
    private int lastW = -1, lastH = -1;
    private final Paint dispersion = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensRim = new Paint(Paint.ANTI_ALIAS_FLAG);

    public GlassDrawableFull(float radiusDp, int accent, boolean flowing) {
        super(radiusDp, accent, flowing);
        lensRim.setStyle(Paint.Style.STROKE);
    }

    @Override
    public void attach(View host) {
        this.host = host;
        super.attach(host);
        applyBackdropEffect();
    }

    /**
     * 施加真实背景模糊 + 饱和度（满血核心）。
     * 使用反射调用 android.graphics.RenderEffect，避免低版本类验证失败。
     */
    private void applyBackdropEffect() {
        if (host == null || Build.VERSION.SDK_INT < 34) return;
        try {
            // RenderEffect.createBlurEffect(rx, ry, TileMode.CLAMP)
            Class<?> re = Class.forName("android.graphics.RenderEffect");
            java.lang.reflect.Method blur = re.getMethod("createBlurEffect", float.class, float.class, Shader.TileMode.class);
            Object blurEffect = blur.invoke(null, 18f, 18f, Shader.TileMode.CLAMP);

            // 饱和度滤镜：ColorMatrix setSaturation(1.35f) → ColorMatrixColorFilter → createColorFilterEffect
            ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(1.35f);
            ColorMatrixColorFilter cf = new ColorMatrixColorFilter(cm);
            Class<?> cef = Class.forName("android.graphics.ColorFilter");
            java.lang.reflect.Method colorEffect = re.getMethod("createColorFilterEffect", cef, re);
            Object combined = colorEffect.invoke(null, cf, blurEffect);

            java.lang.reflect.Method setRE = View.class.getMethod("setRenderEffect", re);
            setRE.invoke(host, combined);
            effectApplied = true;
        } catch (Throwable ignored) {
            // 任何反射失败 → 静默降级为兼容绘制，绝不让玻璃层崩溃
            effectApplied = false;
        }
    }

    /** 后台/前景切换时由宿主调用，移除模糊以释放 GPU 资源。 */
    public void clearBackdropEffect() {
        if (host == null || !effectApplied) return;
        try {
            Class<?> re = Class.forName("android.graphics.RenderEffect");
            View.class.getMethod("setRenderEffect", re).invoke(host, new Object[]{null});
        } catch (Throwable ignored) { }
        effectApplied = false;
    }

    @Override
    protected void onBoundsChange(android.graphics.Rect bounds) {
        super.onBoundsChange(bounds);
        int w = bounds.width(), h = bounds.height();
        if (w != lastW || h != lastH) {
            lastW = w; lastH = h;
            if (host != null) host.post(this::applyBackdropEffect);
        }
    }

    @Override
    public void draw(Canvas c) {
        // 先画兼容层作为玻璃"底"，再叠加满血特有的色散/透镜高光
        super.draw(c);
        float w = getBounds().width(), h = getBounds().height();
        if (w <= 0 || h <= 0) return;
        RectF rect = new RectF(getBounds());
        float r = Math.min(999f, h / 2f);
        int accent = getAccentColor();
        int ar = Color.red(accent), ag = Color.green(accent), ab = Color.blue(accent);

        // 色散：左上 accent 红移、右下 accent 蓝移，模拟背景透过透镜的 RGB 分离
        dispersion.setShader(new RadialGradient(rect.left + w * 0.14f, rect.top + h * 0.08f, w * 0.5f,
                Color.argb(26, ar, (int)(ag * 0.6f), (int)(ab * 0.4f)), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, r, r, dispersion);
        dispersion.setShader(new RadialGradient(rect.right - w * 0.10f, rect.bottom - h * 0.05f, w * 0.46f,
                Color.argb(22, (int)(ar * 0.4f), (int)(ag * 0.7f), ab), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, r, r, dispersion);

        // 透镜边缘：双段高光（上缘强、下缘冷），比兼容框架更锐利
        lensRim.setStrokeWidth(Math.max(1.6f, h * 0.02f));
        lensRim.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                new int[]{Color.argb(224, 255, 255, 255),
                        Color.argb(30, 255, 255, 255),
                        Color.argb(12, 190, 210, 255),
                        Color.argb(150, 168, 124, 255)},
                new float[]{0f, 0.28f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, r, r, lensRim);
    }

    /** 供自检/设置页查询满血效果是否真正生效。 */
    public boolean isFullEffectActive() {
        return Build.VERSION.SDK_INT >= 34 && effectApplied;
    }
}
