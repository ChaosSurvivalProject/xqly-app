package cn.xqly.app.core;

/**
 * 「液态折射光学」内核 —— 纯 Java 数学，零 Android 依赖，可 JVM 单测。
 *
 * 借鉴来源：yinzige/liquid-glass 的 OpticalField（0BSD 许可，可自由商用/修改/再发布），
 * 本类仅重写其光学数学思想（不复制、不链接其代码、不引入任何依赖）：
 *  - 胶囊有符号深度场 capsuleDepth
 *  - 光线弯曲与单调采样射线映射（边缘放大、无重复采样）
 *  - RGB 通道色散（红蓝反向偏移，模拟透镜色差）
 *  - 轨道高光 rail（托盘唇边上的单一高光峰）
 *  - 日间 / 夜间两套调光曲线（daylight / night）
 *  - 两遍盒式模糊 blur（磨砂底）
 *
 * 设计取舍：数学与 Android 绘制彻底分离 —— 本类只处理 int ARGB 像素数组，
 * 上层 GlassLens 负责把结果画成 Bitmap。低版本设备即便只跑 COMPAT 玻璃，
 * 这些纯函数也永远可用、不会触发 VerifyError。
 */
public final class RefractionOptics {
    private RefractionOptics() {}

    /** 镜片的位姿与采样参数（对应原 OpticalField.Pose，纯数据）。 */
    public static final class Pose {
        public float x, y;              // 镜片中心（采样源坐标系）
        public float sx, sy;            // 镜片相对基准尺寸的缩放
        public float power;             // 折射强度 0..1（0=平坦，1=满折射）
        public boolean day;             // 日间/夜间调光
        public float textureX, textureY, textureScale;
        public float trayX, trayY, trayHalfWidth, trayHalfHeight; // 托盘几何（唇边高光用）
    }

    /** 预计算的单条胶囊光线场。给定镜片尺寸后构造一次，逐帧只做采样。 */
    public static final class Field {
        public final int width, height;
        private final float baseWidth, baseHeight;
        private final float[] x, y, inset, bendX, bendY, dispersionX, dispersionY,
                grazing, shoulderShade, cap;
        private final int[] coverage;

        public Field(float w, float h, float scale) {
            baseWidth = w; baseHeight = h;
            width = Math.max(2, (int) Math.ceil(w * scale));
            height = Math.max(2, (int) Math.ceil(h * scale));
            int n = width * height;
            x = new float[n]; y = new float[n]; inset = new float[n];
            bendX = new float[n]; bendY = new float[n];
            dispersionX = new float[n]; dispersionY = new float[n];
            grazing = new float[n]; shoulderShade = new float[n]; cap = new float[n];
            coverage = new int[n];
            float r = Math.min(w, h) * .5f - .40f;
            float core = Math.max(0, (w - h) * .5f);
            for (int j = 0; j < height; j++) {
                for (int i = 0; i < width; i++) {
                    int p = j * width + i;
                    float lx = ((i + .5f) / width - .5f) * w;
                    float ly = ((j + .5f) / height - .5f) * h;
                    float ax = Math.max(0, Math.abs(lx) - core);
                    float d = (float) Math.hypot(ax, ly);
                    float inward = r - d;
                    coverage[p] = Math.round(255 * smooth((inward + .55f) / 1.09f));
                    if (coverage[p] == 0) continue;
                    float nx = d > 0 ? Math.copySign(ax / d, lx) : 0;
                    float ny = d > 0 ? ly / d : 0;
                    float t = Math.min(1.017f, d / r);
                    float t2 = t * t, t3 = t2 * t, t5 = t3 * t2;
                    // 射线映射在每条横截面上单调：不会出现重复的采样边缘。
                    float rise = r * (.041f * t3 + .231f * t5 * t2);
                    float chroma = t5 * smooth((inward + .25f) / 2.55f);
                    x[p] = lx; y[p] = ly; inset[p] = inward;
                    bendX[p] = -.173f * lx + nx * rise;
                    bendY[p] = -.190f * ly + ny * rise;
                    dispersionX[p] = chroma * (2.15f * nx - 1.35f * ny * (1 - Math.abs(nx)));
                    dispersionY[p] = chroma * 1.45f * ny * nx * nx;
                    grazing[p] = curve((inward - .62f) / 1.49f);
                    shoulderShade[p] = curve((inward - 3.35f) / 2.38f);
                    cap[p] = smooth((Math.abs(lx) / (w * .5f) - .32f) / .56f) * (1 - .40f * Math.abs(nx));
                }
            }
        }

        /** 逐像素折射渲染：src(output 等长) 中的镜片区域写入 output。 */
        public void render(int[] src, int srcW, int srcH, Pose lens, int[] output) {
            float textureSX = lens.sx * lens.textureScale;
            float textureSY = lens.sy * lens.textureScale;
            float minScale = Math.min(lens.sx, lens.sy);
            float deltaX = lens.x - lens.trayX;
            float deltaY = lens.y - lens.trayY;
            for (int p = 0; p < output.length; p++) {
                int a = coverage[p];
                if (a == 0) { output[p] = 0; continue; }
                float u = lens.textureX + (x[p] + bendX[p] * lens.power) * textureSX;
                float v = lens.textureY + (y[p] + bendY[p] * lens.power) * textureSY;
                int c = sample(src, srcW, srcH, u, v);
                int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
                // 色散：仅边缘显著处才对红/蓝反向采样，制造透镜色差。
                if (Math.abs(dispersionX[p]) + Math.abs(dispersionY[p]) > .065f) {
                    float du = dispersionX[p] * textureSX * lens.power;
                    float dv = dispersionY[p] * textureSY * lens.power;
                    r = sample(src, srcW, srcH, u - du, v - dv) >> 16 & 255;
                    b = sample(src, srcW, srcH, u + du, v + dv) & 255;
                }
                float xx = deltaX + x[p] * lens.sx;
                float yy = deltaY + y[p] * lens.sy;
                float trayDepth = capsuleDepth(xx, yy, lens.trayHalfWidth, lens.trayHalfHeight);
                float lensDepth = inset[p] * minScale;
                float contact = smooth(lensDepth / 6.2f);
                float top = unit(.5f - yy / (lens.trayHalfHeight * 1.8f));
                float free = smooth((Math.abs(trayDepth - .59f) - 1.95f) / 5.6f);
                float crest = smooth((lensDepth + .53f) / 2.45f);
                float split = cap[p] * (.85f + .23f * top) * lens.power;
                float centerSpec = rail(trayDepth, lensDepth, lens.power);
                float warmSpec = split > .035f ? rail(trayDepth - split, lensDepth, lens.power) : centerSpec;
                float coolSpec = split > .035f ? rail(trayDepth + split, lensDepth, lens.power) : centerSpec;
                float bodyEdge = glazing(p, lens.day, top, free, contact);
                float rim = grazing[p] * free;
                float railR = (centerSpec * .72f + warmSpec * .28f) * crest;
                float railB = (centerSpec * .72f + coolSpec * .28f) * crest;
                float railG = centerSpec * crest;
                if (lens.day) {
                    float colored = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
                    float water = (1 - unit(colored / 66f)) * lens.power;
                    r = daylight(r, bodyEdge, railR, rim, water, lens.power);
                    g = daylight(g, bodyEdge, railG, rim, water, lens.power);
                    b = daylight(b, bodyEdge, railB, rim, water, lens.power);
                } else {
                    r = night(r, bodyEdge, railR, rim, lens.power);
                    g = night(g, bodyEdge, railG, rim, lens.power);
                    b = night(b, bodyEdge, railB, rim, lens.power);
                }
                output[p] = a << 24 | r << 16 | g << 8 | b;
            }
        }

        private float glazing(int p, boolean day, float top, float free, float contact) {
            if (day) return -shoulderShade[p] * (.18f + .82f * free) * (6.1f + 17.6f * top) + 3.1f * contact;
            return shoulderShade[p] * free * (2.3f + 2.0f * top) + 2.0f * contact;
        }

        /** 覆盖掩码（供上层与托盘做羽化接缝，避免硬边）。 */
        public int coverageAt(int p) { return coverage[p]; }
    }

    // ---------------------------------------------------------------- 数学工具

    public static float unit(float x) { return Math.max(0, Math.min(1, x)); }

    private static float smooth(float x) { float t = unit(x); return t * t * (3 - 2 * t); }

    private static float curve(float x) { float q = unit(1 - x * x); return q * q; }

    private static int clamp(int x) { return Math.max(0, Math.min(255, x)); }

    private static int lerpRgb(int a, int b, int t) {
        int q = 256 - t;
        int rb = (((a & 0xff00ff) * q + (b & 0xff00ff) * t) >>> 8) & 0xff00ff;
        int g = (((a & 0x00ff00) * q + (b & 0x00ff00) * t) >>> 8) & 0x00ff00;
        return rb | g;
    }

    private static int sample(int[] src, int w, int h, float x, float y) {
        int ix = Math.max(0, Math.min(w - 2, (int) x));
        int iy = Math.max(0, Math.min(h - 2, (int) y));
        int fx = Math.round(256 * unit(x - ix));
        int fy = Math.round(256 * unit(y - iy));
        int pos = iy * w + ix;
        int top = lerpRgb(src[pos], src[pos + 1], fx);
        int bottom = lerpRgb(src[pos + w], src[pos + w + 1], fx);
        return lerpRgb(top, bottom, fy);
    }

    /** 胶囊有符号深度：>0 在内部，0 为边界；端点为圆角。 */
    public static float capsuleDepth(float x, float y, float halfW, float halfH) {
        float r = Math.min(halfW, halfH);
        float outsideX = Math.max(0, Math.abs(x) - halfW + r);
        return outsideX == 0 ? r - Math.abs(y) : r - (float) Math.sqrt(outsideX * outsideX + y * y);
    }

    /** 托盘唇边上的高光峰：偏移随镜片深度单调，保证横截面只有一个峰。 */
    public static float rail(float trayDepth, float lensDepth, float power) {
        float shift = 4.65f * smooth(lensDepth / 9.1f) * power;
        float error = (trayDepth - .59f - shift) / 1.07f;
        float falloff = unit(1 - error * error / 2.35f);
        return falloff * falloff * falloff;
    }

    /** 夜间通道调光：暗底上叠加唇边高光，压暗肩部。 */
    public static int night(int c, float glaze, float rail, float rim, float power) {
        float base = c + glaze * power;
        float a = .38f * rim * power + .259f * rail * power;
        return clamp(Math.round(base + (217 - base) * a));
    }

    /** 日间通道调光：透明水感 + 冷白唇边 + 柔和表面反射。 */
    public static int daylight(int c, float glaze, float rail, float rim, float water, float power) {
        float base = c + glaze * water;
        float thinSurface = .12f * water;
        base += (250 - base) * thinSurface;
        base += (255 - base) * (.66f * rim * power);
        base += (222 - base) * (.475f * rail * water);
        return clamp(Math.round(base));
    }

    /** 两遍盒式模糊（水平 + 垂直），用于磨砂底；work/result 需与 source 等长。 */
    public static void blur(int[] source, int[] work, int[] result, int w, int h, int radius) {
        blurAxis(source, work, h, w, w, 1, radius);
        blurAxis(work, result, w, h, 1, w, radius);
    }

    private static void blurAxis(int[] source, int[] result, int lines, int size, int stride, int step, int radius) {
        int window = 2 * radius + 1;
        for (int row = 0; row < lines; row++) {
            int base = row * stride;
            int sr = 0, sg = 0, sb = 0;
            for (int k = -radius; k <= radius; k++) {
                int c = source[base + Math.min(size - 1, Math.max(0, k)) * step];
                sr += c >> 16 & 255; sg += c >> 8 & 255; sb += c & 255;
            }
            for (int k = 0; k < size; k++) {
                result[base + k * step] = 0xff000000 | sr / window << 16 | sg / window << 8 | sb / window;
                int add = source[base + Math.min(size - 1, k + radius + 1) * step];
                int remove = source[base + Math.max(0, k - radius) * step];
                sr += (add >> 16 & 255) - (remove >> 16 & 255);
                sg += (add >> 8 & 255) - (remove >> 8 & 255);
                sb += (add & 255) - (remove & 255);
            }
        }
    }
}
