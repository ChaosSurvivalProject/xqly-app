package cn.xqly.app.core;

/**
 * 「星穹玻璃」渲染档位选择器（纯 Java，零 Android 依赖，可 JVM 测试）。
 *
 * 双框架策略：
 * - COMPAT（兼容框架）：API < 34。使用 GlassDrawable 的纯 Canvas 叠加绘制
 *   （半透明玻璃体 + 折射光斑 + 流动高光 + 描边 + 阴影），
 *   不依赖 RenderEffect，覆盖 API 28~33（Android 9~13）。
 * - FULL（满血框架）：API >= 34（Android 14+）。使用 GlassDrawableFull，
 *   启用 View.setRenderEffect 的真实背景模糊 + 饱和度 + 色散折射高光，
 *   达成接近 iOS Liquid Glass 的通透质感。
 *
 * 该决策在运行时按 Build.VERSION.SDK_INT 做出；本类只负责「给定 sdk 应选哪一档」
 * 的纯逻辑，便于单元测试覆盖边界（33/34）与降级（无效 sdk）。
 *
 * 参考思路来源（仅借鉴视觉参数，未引入任何代码/依赖）：
 * - Kyant0/AndroidLiquidGlass（MIT，折射/色散/高光参数）
 * - AndroidLiquidGlass 社区实现（背景模糊 + 饱和度分层）
 * 本客户端运行时不链接、不内置上述任何第三方库。
 */
public final class GlassTier {
    public enum Tier {
        COMPAT, FULL
    }

    /** 满血框架要求的最低 API：34 = Android 14 (Upside Down Cake) */
    public static final int FULL_MIN_SDK = 34;
    /** 兼容框架支持的最低 API：28 = Android 9 (Pie) */
    public static final int COMPAT_MIN_SDK = 28;

    private GlassTier() {}

    /**
     * 按运行时 SDK 选择渲染档位。
     * 任何低于兼容基线的 sdk 一律回落到 COMPAT（保证不崩溃），
     * >= FULL_MIN_SDK 且用户未强制降级时启用 FULL。
     */
    public static Tier forSdk(int sdk) {
        return sdk >= FULL_MIN_SDK ? Tier.FULL : Tier.COMPAT;
    }

    /** 用户可在设置里强制使用兼容框架（省电/低性能设备）。 */
    public static Tier forSdk(int sdk, boolean forceCompat) {
        if (forceCompat) return Tier.COMPAT;
        return forSdk(sdk);
    }

    /** 该 sdk 是否具备满血框架所需的原生能力（RenderEffect 背景模糊）。 */
    public static boolean supportsFull(int sdk) {
        return sdk >= FULL_MIN_SDK;
    }

    /** sdk 是否达到本应用最低要求。 */
    public static boolean supported(int sdk) {
        return sdk >= COMPAT_MIN_SDK;
    }

    /** 档位中文名，供设置页与自检展示。 */
    public static String label(Tier tier) {
        if (tier == null) return "未知";
        return tier == Tier.FULL ? "满血液态玻璃 (Android 14+)" : "兼容星穹玻璃";
    }
}
