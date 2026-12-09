package cn.xqly.app;

import android.os.Build;

import cn.xqly.app.core.GlassTier;

/**
 * 星穹玻璃工厂：按运行时 SDK 与用户设置，自动选择渲染框架。
 *
 * - API >= 34（Android 14+）且用户未强制降级 → GlassDrawableFull（满血：真实背景模糊 + 色散 + 透镜高光）
 * - 其余（含 API 28~33、强制兼容）→ GlassDrawable（兼容：纯 Canvas 叠加绘制）
 *
 * 这样一套 UI 在同一份代码里对低版本保持可运行，对 Android 14+ 自动开启满血效果。
 */
public final class GlassFactory {
    private GlassFactory() {}

    /** 由宿主注入的"强制兼容"开关读取器；默认 false。避免工厂直接依赖 Android Context。 */
    private static volatile ForceCompatProvider forceCompat = () -> false;

    public interface ForceCompatProvider {
        boolean isForceCompat();
    }

    public static void setForceCompatProvider(ForceCompatProvider p) {
        forceCompat = p == null ? () -> false : p;
    }

    /** 当前生效的档位（供设置页/自检展示）。 */
    public static GlassTier.Tier currentTier() {
        boolean forced;
        try { forced = forceCompat.isForceCompat(); } catch (Throwable t) { forced = false; }
        return GlassTier.forSdk(Build.VERSION.SDK_INT, forced);
    }

    /** 创建一个玻璃绘制层，自动适配档位。 */
    public static GlassDrawable create(float radiusDp, int accent, boolean flowing) {
        if (currentTier() == GlassTier.Tier.FULL) {
            return new GlassDrawableFull(radiusDp, accent, flowing);
        }
        return new GlassDrawable(radiusDp, accent, flowing);
    }
}
