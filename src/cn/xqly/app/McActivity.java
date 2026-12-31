package cn.xqly.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import cn.xqly.app.core.McLocalSite;

/**
 * 离线 Minecraft 网页客户端宿主（内置 assets/mc，零网络依赖）。
 *
 * 通过虚拟安全来源 https://mc.local/mc/... 由 shouldInterceptRequest 直接供出 APK 内资源，
 * 使 WebAssembly / Shader / localStorage / IndexedDB 正常工作，且全部流量不出设备。
 * 任何非本站请求一律拒绝，保持与客户端 UrlPolicy 一致的默认拒绝边界。
 */
public class McActivity extends Activity {
    public static final String EXTRA_ENGINE = "mc_engine";
    public static final String EXTRA_PERF = "mc_perf";
    public static final String EXTRA_COMPACT = "mc_compact";

    private WebView web;
    private FrameLayout fullscreenHolder;
    private WebChromeClient.CustomViewCallback customCallback;
    private View customView;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout toolbar;
    private TextView peek, statusText, engineBtn, perfBtn;
    private ProgressBar progress;
    private TextView errorBox;
    private String engine = "auto";
    private String perf = "auto";
    private boolean compact = true;
    private long lastBack = 0L;
    private final long createdAt = System.currentTimeMillis();
    private boolean audioKeyInjected = false;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        enterImmersive();

        Intent it = getIntent();
        if (it != null) {
            if (McLocalSite.allowedOption("engine", it.getStringExtra(EXTRA_ENGINE)))
                engine = it.getStringExtra(EXTRA_ENGINE);
            if (McLocalSite.allowedOption("perf", it.getStringExtra(EXTRA_PERF)))
                perf = it.getStringExtra(EXTRA_PERF);
            compact = it.getBooleanExtra(EXTRA_COMPACT, true);
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0B1020);
        setContentView(root);

        web = new WebView(this);
        web.setBackgroundColor(0xFF0B1020);
        configureWeb();
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(-1, dp(3), Gravity.TOP);
        root.addView(progress, pp);

        toolbar = buildToolbar();
        root.addView(toolbar, new FrameLayout.LayoutParams(-1, dp(44), Gravity.TOP));

        peek = btn("☰ 菜单", v -> setToolbarVisible(true));
        peek.setTextSize(12f);
        peek.setBackgroundColor(0xCC101828);
        FrameLayout.LayoutParams pk = new FrameLayout.LayoutParams(dp(84), dp(34), Gravity.TOP | Gravity.START);
        pk.topMargin = dp(4);
        pk.leftMargin = dp(4);
        peek.setLayoutParams(pk);
        peek.setVisibility(View.GONE);
        root.addView(peek);

        LinearLayout loading = new LinearLayout(this);
        loading.setOrientation(LinearLayout.VERTICAL);
        loading.setGravity(Gravity.CENTER);
        loading.setBackgroundColor(0xE60B1020);
        TextView lt = new TextView(this);
        lt.setText("星穹旅驿 · 我的世界（离线内置）");
        lt.setTextColor(0xFFF0F4FF);
        lt.setTextSize(16f);
        lt.setTypeface(Typeface.DEFAULT_BOLD);
        lt.setGravity(Gravity.CENTER);
        statusText = new TextView(this);
        statusText.setText("正在加载本地引擎…");
        statusText.setTextColor(0xFFAFC0E8);
        statusText.setTextSize(12f);
        statusText.setGravity(Gravity.CENTER);
        loading.addView(lt, new LinearLayout.LayoutParams(-2, -2));
        loading.addView(statusText, new LinearLayout.LayoutParams(-2, -2, 0));
        ((LinearLayout.LayoutParams) statusText.getLayoutParams()).topMargin = dp(10);
        root.addView(loading, new FrameLayout.LayoutParams(-1, -1));
        loading.setTag("loading");

        errorBox = new TextView(this);
        errorBox.setTextColor(0xFFFFB4B4);
        errorBox.setTextSize(13f);
        errorBox.setBackgroundColor(0xE6201018);
        errorBox.setPadding(dp(18), dp(18), dp(18), dp(18));
        errorBox.setGravity(Gravity.CENTER);
        errorBox.setVisibility(View.GONE);
        errorBox.setOnClickListener(v -> { errorBox.setVisibility(View.GONE); reload(); });
        root.addView(errorBox, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        fullscreenHolder = new FrameLayout(this);
        fullscreenHolder.setVisibility(View.GONE);
        root.addView(fullscreenHolder, new FrameLayout.LayoutParams(-1, -1));

        reload();
    }

    private LinearLayout buildToolbar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xD90C1326);
        bar.setPadding(dp(6), 0, dp(6), 0);

        addBtn(bar, "← 返回", v -> finish());
        TextView title = new TextView(this);
        title.setText("MC 离线版");
        title.setTextColor(0xFFE8EEFF);
        title.setTextSize(12f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(title, new LinearLayout.LayoutParams(-2, -2, 1f));
        title.setPadding(dp(6), 0, dp(6), 0);

        engineBtn = addBtn(bar, "引擎:" + labelEngine(), v -> chooseEngine());
        perfBtn = addBtn(bar, "画质:" + labelPerf(), v -> choosePerf());
        addBtn(bar, "重载", v -> reload());
        addBtn(bar, "收起", v -> setToolbarVisible(false));
        return bar;
    }

    private TextView addBtn(ViewGroup parent, String text, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xFFE8EEFF);
        t.setTextSize(11f);
        t.setBackgroundColor(0x332B3D63);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(7), dp(5), dp(7), dp(5));
        t.setOnClickListener(l);
        parent.addView(t, new LinearLayout.LayoutParams(-2, dp(28)));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).leftMargin = dp(2);
        ((LinearLayout.LayoutParams) t.getLayoutParams()).rightMargin = dp(2);
        return t;
    }

    private TextView btn(String text, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xFFE8EEFF);
        t.setTextSize(11f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(4), dp(6), dp(4));
        t.setOnClickListener(l);
        return t;
    }

    private String labelEngine() {
        return "auto".equals(engine) ? "自动" : ("wasm".equals(engine) ? "WASM" : "JS");
    }

    private String labelPerf() {
        return "auto".equals(perf) ? "自动" : ("low".equals(perf) ? "低配" : "高配");
    }

    private void setToolbarVisible(boolean show) {
        toolbar.setVisibility(show ? View.VISIBLE : View.GONE);
        peek.setVisibility(show ? View.GONE : View.VISIBLE);
        progress.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void chooseEngine() {
        String[] items = {"自动（推荐，按设备能力选择）", "WASM-GC 高性能（需 JSPI，中文）", "JavaScript 兼容（旧 WebView，英文）"};
        int checked = "wasm".equals(engine) ? 1 : ("js".equals(engine) ? 2 : 0);
        new AlertDialog.Builder(this)
                .setTitle("选择游戏引擎")
                .setSingleChoiceItems(items, checked, (d, i) -> {
                    engine = i == 1 ? "wasm" : (i == 2 ? "js" : "auto");
                    engineBtn.setText("引擎:" + labelEngine());
                    d.dismiss();
                    reload();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void choosePerf() {
        String[] items = {"自动（手机默认低配）", "低配优先（省电流畅）", "高画质（旗舰机）"};
        int checked = "low".equals(perf) ? 1 : ("high".equals(perf) ? 2 : 0);
        new AlertDialog.Builder(this)
                .setTitle("画质档位")
                .setSingleChoiceItems(items, checked, (d, i) -> {
                    perf = i == 1 ? "low" : (i == 2 ? "high" : "auto");
                    perfBtn.setText("画质:" + labelPerf());
                    d.dismiss();
                    reload();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void reload() {
        errorBox.setVisibility(View.GONE);
        View loading = rootView().findViewWithTag("loading");
        if (loading != null) loading.setVisibility(View.VISIBLE);
        statusText.setText("正在加载本地引擎（首次需校验约 80MB 资源）…");
        web.stopLoading();
        web.loadUrl(McLocalSite.entryWith(engine, perf, compact, null));
    }

    private View rootView() { return getWindow().getDecorView().findViewById(android.R.id.content); }

    private void configureWeb() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setGeolocationEnabled(false);
        s.setSaveFormData(false);
        s.setSavePassword(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setDefaultTextEncodingName("UTF-8");

        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return serveLocal(request.getUrl().toString());
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, String url) {
                return serveLocal(url);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !McLocalSite.isLocalUrl(request.getUrl().toString());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !McLocalSite.isLocalUrl(url);
            }
            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                ui.post(() -> statusText.setText("正在启动本地游戏引擎…"));
            }
            @Override public void onPageFinished(WebView view, String url) {
                ui.post(() -> {
                    View loading = rootView().findViewWithTag("loading");
                    if (loading != null) loading.setVisibility(View.GONE);
                    statusText.setText("本地离线 · " + labelEngine());
                });
            }
            @Override public void onReceivedError(WebView view, WebResourceRequest request, android.webkit.WebResourceError error) {
                if (request.isForMainFrame()) showError("本地页面加载失败：" + error.getDescription());
            }
            @Override public void onReceivedError(WebView view, int code, String description, String failingUrl) {
                showError("本地页面加载失败：" + description);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view, int p) {
                progress.setProgress(p);
                if (p >= 95) progress.setVisibility(View.GONE);
            }
            @Override public boolean onConsoleMessage(ConsoleMessage msg) {
                if (msg.messageLevel() == ConsoleMessage.MessageLevel.ERROR)
                    android.util.Log.w("XQLY-MC", msg.message());
                return true;
            }
            @Override public void onShowCustomView(View view, CustomViewCallback cb) {
                if (customView != null) { cb.onCustomViewHidden(); return; }
                customView = view;
                customCallback = cb;
                fullscreenHolder.addView(view, new FrameLayout.LayoutParams(-1, -1));
                fullscreenHolder.setVisibility(View.VISIBLE);
                View decor = getWindow().getDecorView();
                decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
            }
            @Override public void onHideCustomView() {
                if (customView == null) return;
                fullscreenHolder.removeView(customView);
                fullscreenHolder.setVisibility(View.GONE);
                customView = null;
                if (customCallback != null) customCallback.onCustomViewHidden();
                customCallback = null;
                enterImmersive();
            }
        });
    }

    /** 从 APK assets 供出本地 MC 资源；任何非本站路径一律 404，杜绝外网访问。 */
    private WebResourceResponse serveLocal(String url) {
        String path = McLocalSite.assetPath(url);
        if (path == null) return notFound();
        try {
            InputStream in = getAssets().open(path);
            String mime = McLocalSite.mimeFor(path);
            WebResourceResponse r = new WebResourceResponse(mime, McLocalSite.charsetFor(mime), in);
            // store + 页对齐的大引擎包可通过 openFd 得到精确长度，让启动页进度条真实反映加载进度
            java.util.Map<String, String> headers = new java.util.HashMap<String, String>();
            headers.put("Cache-Control", "no-store");
            try {
                android.content.res.AssetFileDescriptor afd = getAssets().openFd(path);
                long len = afd.getLength();
                afd.close();
                if (len > 0) headers.put("Content-Length", String.valueOf(len));
            } catch (Exception ignored) { }
            r.setResponseHeaders(headers);
            return r;
        } catch (IOException e) {
            return notFound();
        }
    }

    private static WebResourceResponse notFound() {
        return new WebResourceResponse("text/plain", "UTF-8",
                new ByteArrayInputStream("404 Not Found (offline bundle)".getBytes()));
    }

    private void showError(String msg) {
        ui.post(() -> {
            errorBox.setText(msg + "\n（点击重试，可在工具栏切换引擎）");
            errorBox.setVisibility(View.VISIBLE);
            View loading = rootView().findViewWithTag("loading");
            if (loading != null) loading.setVisibility(View.GONE);
        });
    }

    /**
     * 纯触屏音频解锁兜底：内核等待一次可信按键初始化 AudioContext。
     * 启动 8~30 秒内首次触摸画面时，向 WebView 注入一次可信 Enter 按键；
     * 与 index.html 的 JS 补丁互为补充，不依赖合成事件的 isTrusted 判定。
     */
    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        long age = System.currentTimeMillis() - createdAt;
        if (!audioKeyInjected && ev.getActionMasked() == MotionEvent.ACTION_DOWN
                && age > 8000 && age < 30000 && web != null) {
            audioKeyInjected = true;
            web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
            web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        }
        return super.dispatchTouchEvent(ev);
    }

    private void enterImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override public void onBackPressed() {
        if (customView != null && customCallback != null) { customCallback.onCustomViewHidden(); return; }
        // MC 单页应用无站内多级导航；统一采用双击返回退出，避免误触直接丢失存档
        long now = System.currentTimeMillis();
        if (now - lastBack < 2200) {
            super.onBackPressed();
        } else {
            lastBack = now;
            Toast.makeText(this, "再按一次返回星穹旅驿", Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onPause() {
        super.onPause();
        if (web != null) web.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        enterImmersive();
        if (web != null) web.onResume();
    }

    @Override protected void onDestroy() {
        if (web != null) {
            web.stopLoading();
            web.removeAllViews();
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
