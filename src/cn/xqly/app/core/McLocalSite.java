package cn.xqly.app.core;

import java.net.URI;
import java.util.Locale;

/**
 * 内置离线 Minecraft 网页客户端的本地安全站点路由。
 *
 * 客户端资源完全打包在 APK 的 assets/mc/ 下，通过虚拟安全来源
 * {@code https://mc.local/mc/...} 由宿主 WebView 直接拦截供流，
 * 因此不需要本机端口、不依赖外部服务器、不需要网络即可运行，
 * 同时满足 WebAssembly / Shader / localStorage / IndexedDB 对「安全上下文」的要求。
 *
 * 纯 Java 零 Android 依赖，供 JVM 单测与宿主共用。
 */
public final class McLocalSite {
    public static final String HOST = "mc.local";
    public static final String ORIGIN = "https://" + HOST;
    /** assets 内的站点根目录（相对路径）。 */
    public static final String ROOT = "mc/";
    /** 默认入口地址。 */
    public static final String ENTRY = ORIGIN + "/" + ROOT + "index.html";

    private McLocalSite() {}

    /**
     * 严格判定请求是否属于本地 MC 站点，并返回 assets 相对路径；
     * 非本站或存在穿越/非规范端口/用户信息一律返回 null（默认拒绝）。
     */
    public static String assetPath(String raw) {
        if (raw == null || raw.isEmpty() || raw.length() > 2048) return null;
        final URI u;
        try { u = new URI(raw); }
        catch (Exception e) { return null; }
        if (!"https".equalsIgnoreCase(u.getScheme())) return null;
        if (!HOST.equalsIgnoreCase(u.getHost())) return null;
        if (u.getPort() != -1 || u.getUserInfo() != null) return null;
        String path = u.getPath();
        if (path == null) return null;
        if (path.contains("..") || path.contains("\\") || path.contains("\0")) return null;
        String lower = path.toLowerCase(Locale.US);
        if (lower.contains("%2e") || lower.contains("%5c")) return null;
        if (path.equals("/mc") || path.equals("/mc/")) return ROOT + "index.html";
        if (!path.startsWith("/" + ROOT)) return null;
        String rel = path.substring(1);   // 去掉开头 '/'
        if (rel.length() <= ROOT.length()) return ROOT + "index.html";
        if (rel.endsWith("/")) return rel + "index.html";
        return rel;
    }

    /** 是否允许在入口 URL 上携带的启动参数（白名单，避免任意查询注入）。 */
    public static boolean allowedOption(String key, String value) {
        if (key == null || value == null) return false;
        if ("engine".equals(key)) return "auto".equals(value) || "wasm".equals(value) || "js".equals(value);
        if ("perf".equals(key)) return "auto".equals(value) || "low".equals(value)
                || "balanced".equals(value) || "high".equals(value);
        if ("compact".equals(key)) return "1".equals(value) || "0".equals(value);
        if ("control".equals(key)) return "auto".equals(value) || "on".equals(value) || "off".equals(value);
        return false;
    }

    /** 构造带已校验参数的入口地址；参数非法时回退到默认入口。 */
    public static String entryWith(String engine, String perf, boolean compact, String control) {
        StringBuilder sb = new StringBuilder(ENTRY);
        String[] keys = {"engine", "perf", "compact", "control"};
        String[] vals = {engine, perf, compact ? "1" : "0", control};
        boolean first = true;
        for (int i = 0; i < keys.length; i++) {
            if (vals[i] == null) continue;
            if (!allowedOption(keys[i], vals[i])) return ENTRY;   // 任一非法 → 整体回退
            sb.append(first ? '?' : '&').append(keys[i]).append('=').append(vals[i]);
            first = false;
        }
        return sb.toString();
    }

    /** 严格 MIME 映射：JS 必须为 text/javascript，否则 Chromium 拒绝执行脚本。 */
    public static String mimeFor(String assetPath) {
        String p = assetPath == null ? "" : assetPath.toLowerCase(Locale.US);
        int dot = p.lastIndexOf('.');
        String ext = dot < 0 ? "" : p.substring(dot + 1);
        switch (ext) {
            case "html": case "htm": return "text/html";
            case "js": case "mjs": return "text/javascript";
            case "css": return "text/css";
            case "json": return "application/json";
            case "wasm": return "application/wasm";
            case "svg": return "image/svg+xml";
            case "png": return "image/png";
            case "jpg": case "jpeg": return "image/jpeg";
            case "gif": return "image/gif";
            case "webp": return "image/webp";
            case "ico": return "image/x-icon";
            case "txt": case "md": return "text/plain";
            case "woff": return "font/woff";
            case "woff2": return "font/woff2";
            case "ogg": return "audio/ogg";
            case "mp3": return "audio/mpeg";
            case "wav": return "audio/wav";
            // 引擎包 / 资源包 / 配置模板统一按二进制流提供
            default: return "application/octet-stream";
        }
    }

    /** 文本类型返回 UTF-8 编码名，二进制返回 null。 */
    public static String charsetFor(String mime) {
        if (mime == null) return null;
        return mime.startsWith("text/") || "application/json".equals(mime) ? "UTF-8" : null;
    }

    /** 是否允许被 WebView 作为顶层页面导航的地址。 */
    public static boolean isLocalUrl(String raw) {
        return assetPath(raw) != null;
    }
}
