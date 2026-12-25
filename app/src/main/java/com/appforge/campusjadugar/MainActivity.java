package com.appforge.campusjadugar;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.AssetFileDescriptor;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final String APP_NAME = "Campus Jadugar";
    private static final String APP_HOST = "appassets.androidplatform.net";
    private static final String ENTRY_HTML = "index.html";
    private static final String START_URL = "https://tiuwb.campusjadugar.com/student/Dashboard";
    private static final boolean IS_REMOTE = true;
    private static final boolean USE_HTTPS_ASSETS = false;
    private static final boolean SPA_FALLBACK = true;
    private static final boolean OFFLINE_FALLBACK = true;
    private static final boolean DEBUG_WEBVIEW = false;
    private static final int TEXT_ZOOM = 100;
    private static final String CUSTOM_UA = "";

    private static final boolean HAS_BG_AUDIO = false;
    private static final boolean BG_AUDIO_AUTO = true;
    private static final float BG_AUDIO_VOL = 0.35f;

    private static final int SPLASH_BG_COLOR = Color.parseColor("#0a392c");
    private static final int APP_BG_COLOR = Color.parseColor("#f5f3ee");
    private static final int THEME_COLOR = Color.parseColor("#145349");
    private static final boolean IS_FULLSCREEN = true;
    private static final boolean LIGHT_STATUS_ICONS = true;
    private static final boolean KEEP_SCREEN_ON = false;
    private static final int TARGET_ORIENTATION = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;

    private static final boolean HAS_SPLASH_VIDEO = false;
    private static final boolean HAS_SPLASH_AUDIO = false;
    private static final boolean SHOW_ICON_SPLASH = false;
    private static final int VIDEO_FIT_MODE = 2;
    private static final boolean MUTE_VIDEO = false;
    private static final boolean KEEP_AUDIO_IN_APP = false;
    private static final boolean LOOP_AUDIO = false;
    private static final boolean FIXED_DURATION = true;
    private static final long MAX_SPLASH_MS = 3950L;
    private static final long ICON_SPLASH_MS = 0L;
    private static final String TRANSITION_MODE = "zoom";
    private static final long TRANSITION_MS = 460L;
    private static final float CIRCLE_CENTER_Y = 0.4050f;
    private static final boolean SHOW_SKIP = false;
    private static final long SKIP_DELAY_MS = 1000L;
    private static final boolean ALLOW_ZOOM = false;
    private static final boolean ALLOW_FILE_ACCESS = true;
    private static final boolean OPEN_EXTERNAL_BROWSER = false;
    private static final int BACK_MODE = 1;

    private static final int REQ_FILE_CHOOSER = 1001, REQ_PERMISSIONS = 1002, REQ_CREATE_DOC = 1003;

    private FrameLayout rootLayout, splashContainer, customViewContainer;
    private WebView webView;
    private WebChromeClient chromeClient;
    private TextureView splashTextureView;
    private Surface videoSurface;
    private MediaPlayer splashMediaPlayer, splashAudioPlayer, bgMusicPlayer;
    private Button skipButton;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private Object api33BackCallback;

    private ValueCallback<Uri[]> filePathCallback;
    private PermissionRequest pendingWebPermission;
    private String pendingGeoOrigin;
    private GeolocationPermissions.Callback pendingGeoCallback;
    private volatile byte[] pendingSaveBytes;
    private volatile String pendingSaveName;

    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable finishSplashRunnable = this::requestFinishSplash;
    private final Runnable forceFadeOutRunnable = this::performSplashFadeOut;
    private final Runnable showSkipRunnable = this::showSkipButton;
    private final Runnable pollVideoRunnable = this::pollVideoProgress;
    private final Runnable watchdogRunnable = this::requestFinishSplash;
    private final Runnable rehideSystemUiRunnable = this::applySystemUi;

    private int resolvedAppBgColor = APP_BG_COLOR, videoWidth = 0, videoHeight = 0, savedVideoPos = 0;
    private float bgVolume = BG_AUDIO_VOL;
    private boolean pageLoaded = false, splashActive = false, splashFinishRequested = false, splashFading = false;
    private boolean videoPrepared = false, videoFirstFrameShown = false, audioWasPaused = false, bgWasPaused = false, bgUserPaused = false;
    private long lastBackPressMs = 0L;

    private static class Api33BackHelper {
        static Object register(Activity activity, Runnable onBack) {
            OnBackInvokedCallback cb = onBack::run;
            activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
            return cb;
        }
        static void unregister(Activity activity, Object cb) {
            if (cb instanceof OnBackInvokedCallback) activity.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((OnBackInvokedCallback) cb);
        }
    }

    private static class BoundedInputStream extends FilterInputStream {
        private long remaining;
        private final AssetFileDescriptor afd;
        BoundedInputStream(InputStream in, long limit, AssetFileDescriptor afd) { super(in); this.remaining = limit; this.afd = afd; }
        @Override public int read() throws IOException {
            if (remaining <= 0) return -1;
            int r = super.read();
            if (r >= 0) remaining--;
            return r;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0) return -1;
            int r = super.read(b, off, (int) Math.min(len, remaining));
            if (r > 0) remaining -= r;
            return r;
        }
        @Override public void close() throws IOException {
            try { super.close(); } finally { if (afd != null) try { afd.close(); } catch (IOException ignored) {} }
        }
    }

    private int restingRootBg() { return IS_FULLSCREEN ? resolvedAppBgColor : THEME_COLOR; }

    private String cleanMime(String fn, String mime, boolean forShare) {
        String sm = (mime == null || mime.trim().isEmpty()) ? "application/octet-stream" : mime.trim();
        int sc = sm.indexOf(';');
        if (sc >= 0) sm = sm.substring(0, sc).trim();
        if (sm.isEmpty()) sm = "application/octet-stream";
        String lower = fn == null ? "" : fn.toLowerCase();
        if (lower.endsWith(".csv")) {
            if (!forShare && "text/csv".equalsIgnoreCase(sm)) return "text/comma-separated-values";
            if (forShare && "text/comma-separated-values".equalsIgnoreCase(sm)) return "text/csv";
        }
        return sm;
    }

    private String mimeFor(String path) {
        String p = path.toLowerCase();
        if (p.endsWith(".html") || p.endsWith(".htm")) return "text/html";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".js") || p.endsWith(".mjs") || p.endsWith(".cjs")) return "application/javascript";
        if (p.endsWith(".json") || p.endsWith(".map") || p.endsWith(".webmanifest")) return "application/json";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".gif")) return "image/gif";
        if (p.endsWith(".webp")) return "image/webp";
        if (p.endsWith(".ico")) return "image/x-icon";
        if (p.endsWith(".woff2")) return "font/woff2";
        if (p.endsWith(".woff")) return "font/woff";
        if (p.endsWith(".ttf")) return "font/ttf";
        if (p.endsWith(".otf")) return "font/otf";
        if (p.endsWith(".wasm")) return "application/wasm";
        if (p.endsWith(".mp3")) return "audio/mpeg";
        if (p.endsWith(".wav")) return "audio/wav";
        if (p.endsWith(".ogg")) return "audio/ogg";
        if (p.endsWith(".m4a")) return "audio/mp4";
        if (p.endsWith(".aac")) return "audio/aac";
        if (p.endsWith(".mp4")) return "video/mp4";
        if (p.endsWith(".webm")) return "video/webm";
        if (p.endsWith(".xml")) return "application/xml";
        if (p.endsWith(".txt")) return "text/plain";
        if (p.endsWith(".csv")) return "text/csv";
        if (p.endsWith(".pdf")) return "application/pdf";
        return "application/octet-stream";
    }
    private boolean isUtf8(String m) { return m.startsWith("text/") || m.contains("javascript") || m.contains("json") || m.contains("xml") || m.contains("svg"); }

    private String findRangeHeader(Map<String, String> headers) {
        if (headers == null) return null;
        for (Map.Entry<String, String> e : headers.entrySet()) {
            if ("range".equalsIgnoreCase(e.getKey())) return e.getValue();
        }
        return null;
    }

    private WebResourceResponse serveLocalAsset(WebResourceRequest req) {
        String rel = req.getUrl().getPath();
        if (rel == null) rel = "";
        while (rel.startsWith("/")) rel = rel.substring(1);
        if (rel.isEmpty() || rel.endsWith("/")) rel = rel + ENTRY_HTML;
        if (rel.contains("..") || rel.contains("\\")) return null;
        String mime = mimeFor(rel);
        String rangeHeader = findRangeHeader(req.getRequestHeaders());

        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            AssetFileDescriptor afd = null;
            try {
                afd = getAssets().openFd(rel);
                long total = afd.getLength();
                String spec = rangeHeader.substring(6).split(",")[0].trim();
                int dash = spec.indexOf('-');
                long start = 0L, end = total - 1;
                if (dash == 0 && spec.length() > 1) {
                    long suffix = Long.parseLong(spec.substring(1).trim());
                    start = Math.max(0L, total - suffix);
                } else {
                    if (dash > 0) start = Long.parseLong(spec.substring(0, dash).trim());
                    if (dash >= 0 && dash < spec.length() - 1) end = Long.parseLong(spec.substring(dash + 1).trim());
                }
                if (start < 0) start = 0;
                if (end >= total) end = total - 1;
                if (total > 0 && start <= end) {
                    long sliceLen = end - start + 1;
                    FileInputStream fis = afd.createInputStream();
                    long skipped = 0;
                    while (skipped < start) {
                        long n = fis.skip(start - skipped);
                        if (n <= 0) break;
                        skipped += n;
                    }
                    Map<String, String> h = new HashMap<>();
                    h.put("Access-Control-Allow-Origin", "*");
                    h.put("Accept-Ranges", "bytes");
                    h.put("Content-Range", "bytes " + start + "-" + end + "/" + total);
                    h.put("Content-Length", String.valueOf(sliceLen));
                    h.put("Cache-Control", "no-cache");
                    return new WebResourceResponse(mime, isUtf8(mime) ? "UTF-8" : null, 206, "Partial Content", h, new BoundedInputStream(fis, sliceLen, afd));
                }
                afd.close();
            } catch (Exception ignored) {
                if (afd != null) try { afd.close(); } catch (IOException ignored2) {}
            }
        }

        try {
            InputStream is = getAssets().open(rel);
            Map<String, String> h = new HashMap<>();
            h.put("Access-Control-Allow-Origin", "*");
            h.put("Accept-Ranges", "bytes");
            h.put("Cache-Control", "no-cache");
            return new WebResourceResponse(mime, isUtf8(mime) ? "UTF-8" : null, 200, "OK", h, is);
        } catch (IOException ex) {
            if (SPA_FALLBACK && !rel.contains(".")) {
                try {
                    InputStream is = getAssets().open(ENTRY_HTML);
                    Map<String, String> h = new HashMap<>();
                    h.put("Access-Control-Allow-Origin", "*");
                    h.put("Cache-Control", "no-cache");
                    return new WebResourceResponse("text/html", "UTF-8", 200, "OK", h, is);
                } catch (IOException ignored) {}
            }
            return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
        }
    }

    private void initBgMusic(boolean startNow) {
        if (!HAS_BG_AUDIO || bgMusicPlayer != null) return;
        int resId = getResources().getIdentifier("bg_audio", "raw", getPackageName());
        if (resId == 0) return;
        try {
            bgMusicPlayer = MediaPlayer.create(this, resId);
            if (bgMusicPlayer != null) {
                bgMusicPlayer.setLooping(true);
                bgMusicPlayer.setVolume(bgVolume, bgVolume);
                bgMusicPlayer.setOnErrorListener((mp, w, e) -> true);
                if (startNow && BG_AUDIO_AUTO && !bgUserPaused) bgMusicPlayer.start();
            }
        } catch (Exception ignored) {}
    }

    public class BgMediaBridge {
        @JavascriptInterface public void playBgAudio() {
            runOnUiThread(() -> {
                bgUserPaused = false;
                if (bgMusicPlayer == null) initBgMusic(true);
                try { if (bgMusicPlayer != null && !bgMusicPlayer.isPlaying()) bgMusicPlayer.start(); } catch (Exception ignored) {}
            });
        }
        @JavascriptInterface public void pauseBgAudio() {
            runOnUiThread(() -> {
                bgUserPaused = true;
                try { if (bgMusicPlayer != null && bgMusicPlayer.isPlaying()) bgMusicPlayer.pause(); } catch (Exception ignored) {}
            });
        }
        @JavascriptInterface public void toggleBgAudio() {
            runOnUiThread(() -> {
                if (bgMusicPlayer == null) { bgUserPaused = false; initBgMusic(true); return; }
                try {
                    if (bgMusicPlayer.isPlaying()) { bgUserPaused = true; bgMusicPlayer.pause(); }
                    else { bgUserPaused = false; bgMusicPlayer.start(); }
                } catch (Exception ignored) {}
            });
        }
        @JavascriptInterface public void setBgVolume(float v) {
            runOnUiThread(() -> {
                bgVolume = Math.max(0f, Math.min(1f, v));
                if (bgMusicPlayer != null) try { bgMusicPlayer.setVolume(bgVolume, bgVolume); } catch (Exception ignored) {}
            });
        }
        @JavascriptInterface public boolean isPlaying() {
            try { return bgMusicPlayer != null && bgMusicPlayer.isPlaying(); } catch (Exception e) { return false; }
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    @Override protected void onCreate(Bundle savedInstanceState) {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (IS_FULLSCREEN && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
        super.onCreate(savedInstanceState);

        final int videoResId = HAS_SPLASH_VIDEO ? getResources().getIdentifier("splash_video", "raw", getPackageName()) : 0;
        final int audioResId = HAS_SPLASH_AUDIO ? getResources().getIdentifier("splash_audio", "raw", getPackageName()) : 0;
        final boolean playVideo = HAS_SPLASH_VIDEO && videoResId != 0;
        final boolean playAudio = HAS_SPLASH_AUDIO && audioResId != 0;
        final boolean playIconOnly = !playVideo && !playAudio && SHOW_ICON_SPLASH && ICON_SPLASH_MS > 0;
        final boolean willShowSplash = playVideo || playAudio || playIconOnly;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSplashScreen().setOnExitAnimationListener(v -> {
                if (willShowSplash) v.remove();
                else v.animate().alpha(0f).setDuration(100L).withEndAction(v::remove).start();
            });
        }
        if (getActionBar() != null) getActionBar().hide();
        setRequestedOrientation(TARGET_ORIENTATION);
        if (KEEP_SCREEN_ON) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (IS_FULLSCREEN) {
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                getWindow().setStatusBarContrastEnforced(false);
                getWindow().setNavigationBarContrastEnforced(false);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                getWindow().setAttributes(lp);
            }
        }
        WebView.setWebContentsDebuggingEnabled(DEBUG_WEBVIEW);

        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(willShowSplash ? SPLASH_BG_COLOR : restingRootBg());
        setContentView(rootLayout);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(!IS_FULLSCREEN);
            rootLayout.setOnApplyWindowInsetsListener((v, insets) -> {
                if (IS_FULLSCREEN) {
                    int ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
                    v.setPadding(0, 0, 0, ime);
                    if (ime == 0 && (insets.isVisible(WindowInsets.Type.statusBars()) || insets.isVisible(WindowInsets.Type.navigationBars()))) {
                        handler.removeCallbacks(rehideSystemUiRunnable);
                        handler.postDelayed(rehideSystemUiRunnable, 180);
                    }
                    return WindowInsets.CONSUMED;
                }
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return WindowInsets.CONSUMED;
            });
        } else if (IS_FULLSCREEN) setupLegacySystemUiListener();

        webView = new WebView(this);
        webView.setBackgroundColor(APP_BG_COLOR);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        rootLayout.addView(webView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (!ALLOW_ZOOM) webView.setOnTouchListener((v, e) -> e.getPointerCount() > 1);

        configureWebView();
        webView.loadUrl(START_URL);
        if (willShowSplash) setupSplashScreen(playVideo, videoResId, playAudio, audioResId);
        else if (HAS_BG_AUDIO) initBgMusic(true);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            api33BackCallback = Api33BackHelper.register(this, this::handleBackPress);
        }
        applySystemUi();
    }

    @Override public void onAttachedToWindow() { super.onAttachedToWindow(); applySystemUi(); }
    private void applySystemUi() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController c = getWindow().getDecorView().getWindowInsetsController();
            if (c == null) c = getWindow().getInsetsController();
            if (c != null) {
                if (IS_FULLSCREEN) {
                    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    c.hide(WindowInsets.Type.systemBars());
                } else {
                    c.show(WindowInsets.Type.systemBars());
                    int m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
                    c.setSystemBarsAppearance(LIGHT_STATUS_ICONS ? 0 : m, m);
                }
            }
        } else applyLegacySystemUi();
        if (!IS_FULLSCREEN) getWindow().setStatusBarColor(THEME_COLOR);
    }
    @SuppressWarnings("deprecation") private void applyLegacySystemUi() {
        View d = getWindow().getDecorView();
        if (IS_FULLSCREEN) {
            d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN);
        } else {
            int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
            if (!LIGHT_STATUS_ICONS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            d.setSystemUiVisibility(f);
        }
    }
    @SuppressWarnings("deprecation") private void setupLegacySystemUiListener() {
        getWindow().getDecorView().setOnSystemUiVisibilityChangeListener(v -> {
            if ((v & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0 || (v & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) == 0) {
                handler.removeCallbacks(rehideSystemUiRunnable);
                handler.postDelayed(rehideSystemUiRunnable, 180);
            }
        });
    }

    private int parseCssColor(String raw) {
        if (raw == null) return 0;
        String s = raw.trim().replace(String.valueOf((char)34), "").replace("'", "").toLowerCase();
        if (s.isEmpty() || "null".equals(s) || "transparent".equals(s)) return 0;
        try {
            if (s.startsWith("#")) return Color.parseColor(s);
            if (s.startsWith("rgb(") || s.startsWith("rgba(")) {
                int o = s.indexOf('('), cl = s.indexOf(')');
                if (o < 0 || cl <= o) return 0;
                String[] p = s.substring(o + 1, cl).split(",");
                if (p.length < 3) return 0;
                if (p.length >= 4 && Float.parseFloat(p[3].trim()) <= 0f) return 0;
                return Color.rgb(Math.max(0, Math.min(255, Integer.parseInt(p[0].trim()))), Math.max(0, Math.min(255, Integer.parseInt(p[1].trim()))), Math.max(0, Math.min(255, Integer.parseInt(p[2].trim()))));
            }
        } catch (Exception ignored) {}
        return 0;
    }

    private void syncAppBg(WebView view) {
        view.evaluateJavascript("(function(){var b=document.body,h=document.documentElement;var c=b?getComputedStyle(b).backgroundColor:'';if(!c||c==='rgba(0, 0, 0, 0)'||c==='transparent')c=h?getComputedStyle(h).backgroundColor:'';return c||'';})()", v -> {
            int p = parseCssColor(v);
            if (p != 0) resolvedAppBgColor = p;
            if (webView != null) webView.setBackgroundColor(resolvedAppBgColor);
            if (!splashActive && IS_FULLSCREEN && rootLayout != null) rootLayout.setBackgroundColor(resolvedAppBgColor);
        });
    }

    private void notifyDl(boolean ok, String fn, String msg) {
        final String sn = fn == null ? "" : fn.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ").replace("\r", "");
        final String sm = msg == null ? "" : msg.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ").replace("\r", "");
        runOnUiThread(() -> {
            Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
            if (webView != null) webView.evaluateJavascript("if(typeof window.__onAppForgeDownloadResult==='function'){window.__onAppForgeDownloadResult(" + ok + ",'" + sn + "','" + sm + "');}", null);
        });
    }

    private Uri insertMediaStore(byte[] b, String n, String m) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null;
        Uri u = null;
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, n);
            if (m != null && !m.isEmpty()) v.put(MediaStore.Downloads.MIME_TYPE, m);
            v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            v.put(MediaStore.Downloads.IS_PENDING, 1);
            u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (u == null) return null;
            try (OutputStream os = getContentResolver().openOutputStream(u, "w")) {
                if (os == null) throw new Exception("null");
                os.write(b); os.flush();
            }
            ContentValues d = new ContentValues();
            d.put(MediaStore.Downloads.IS_PENDING, 0);
            getContentResolver().update(u, d, null, null);
            return u;
        } catch (Exception ignored) {
            if (u != null) try { getContentResolver().delete(u, null, null); } catch (Exception ignored2) {}
            return null;
        }
    }

    private void launchCreateDoc(byte[] b, String cn, String sm) {
        pendingSaveBytes = b; pendingSaveName = cn;
        runOnUiThread(() -> {
            try {
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType(sm);
                i.putExtra(Intent.EXTRA_TITLE, cn);
                startActivityForResult(i, REQ_CREATE_DOC);
            } catch (ActivityNotFoundException e) {
                try {
                    Intent fb = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    fb.addCategory(Intent.CATEGORY_OPENABLE);
                    fb.setType("*/*");
                    fb.putExtra(Intent.EXTRA_TITLE, cn);
                    startActivityForResult(fb, REQ_CREATE_DOC);
                } catch (Exception e2) {
                    pendingSaveBytes = null;
                    notifyDl(false, cn, "Could not save " + cn);
                }
            }
        });
    }

    private void saveBytes(byte[] b, String fn, String mime) {
        String cn = (fn == null || fn.trim().isEmpty()) ? "download.bin" : fn.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
        String sm = cleanMime(cn, mime, false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Uri u = insertMediaStore(b, cn, sm);
            if (u == null) u = insertMediaStore(b, cn, null);
            if (u == null) {
                int dot = cn.lastIndexOf('.');
                String un = (dot > 0 ? cn.substring(0, dot) : cn) + "_" + (System.currentTimeMillis() % 100000) + (dot > 0 ? cn.substring(dot) : "");
                u = insertMediaStore(b, un, null);
                if (u != null) cn = un;
            }
            if (u != null) { notifyDl(true, cn, "Saved to Downloads: " + cn); return; }
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
            try {
                File d = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!d.exists()) d.mkdirs();
                try (FileOutputStream fos = new FileOutputStream(new File(d, cn))) { fos.write(b); fos.flush(); }
                notifyDl(true, cn, "Saved to Downloads: " + cn);
                return;
            } catch (Exception ignored) {}
        }
        launchCreateDoc(b, cn, sm);
    }

    public class BlobDownloader {
        private byte[] dec(String d) {
            String s = d == null ? "" : d.trim();
            int c = s.indexOf(',');
            if (c >= 0) s = s.substring(c + 1);
            return Base64.decode(s.replaceAll("\\s+", ""), Base64.DEFAULT);
        }
        private String sn(String n) { return (n == null || n.trim().isEmpty()) ? "download.bin" : n.trim().replaceAll("[^a-zA-Z0-9._-]", "_"); }
        @JavascriptInterface public void setAppBg(String css) {
            final int p = parseCssColor(css);
            if (p == 0) return;
            runOnUiThread(() -> {
                resolvedAppBgColor = p;
                if (webView != null) webView.setBackgroundColor(p);
                if (!splashActive && IS_FULLSCREEN && rootLayout != null) rootLayout.setBackgroundColor(p);
            });
        }
        @JavascriptInterface public void saveText(String t, String fn, String m) {
            ioExecutor.execute(() -> { try { saveBytes((t == null ? "" : t).getBytes(StandardCharsets.UTF_8), fn, m); } catch (Exception e) { notifyDl(false, fn, "Export failed"); } });
        }
        @JavascriptInterface public void saveBase64(String u, String fn, String m) {
            ioExecutor.execute(() -> { try { saveBytes(dec(u), fn, m); } catch (Exception e) { notifyDl(false, fn, "Download failed"); } });
        }
        @JavascriptInterface public void shareBase64(String u, String fn, String m) {
            ioExecutor.execute(() -> {
                try {
                    byte[] b = dec(u);
                    String cn = sn(fn), mime = cleanMime(cn, m, true);
                    File dir = new File(getCacheDir(), "shared");
                    if (!dir.exists()) dir.mkdirs();
                    long cut = System.currentTimeMillis() - 86400000L;
                    File[] old = dir.listFiles();
                    if (old != null) for (File f : old) if (f.lastModified() < cut) f.delete();
                    try (FileOutputStream fos = new FileOutputStream(new File(dir, cn))) { fos.write(b); fos.flush(); }
                    Uri uri = Uri.parse("content://" + getPackageName() + ".share/" + Uri.encode(cn));
                    runOnUiThread(() -> {
                        try {
                            Intent sh = new Intent(Intent.ACTION_SEND);
                            sh.setType(mime);
                            sh.putExtra(Intent.EXTRA_STREAM, uri);
                            sh.putExtra(Intent.EXTRA_SUBJECT, cn);
                            sh.putExtra(Intent.EXTRA_TITLE, cn);
                            ClipData cl = ClipData.newUri(getContentResolver(), cn, uri);
                            sh.setClipData(cl);
                            sh.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            for (ResolveInfo ri : getPackageManager().queryIntentActivities(sh, PackageManager.MATCH_DEFAULT_ONLY)) {
                                try { grantUriPermission(ri.activityInfo.packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
                            }
                            Intent ch = Intent.createChooser(sh, "Share " + cn);
                            ch.setClipData(cl);
                            ch.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(ch);
                        } catch (Exception e) {
                            ioExecutor.execute(() -> saveBytes(b, cn, mime));
                        }
                    });
                } catch (Exception e) { notifyDl(false, fn, "Share failed"); }
            });
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @SuppressWarnings("deprecation")
    private void configureWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(!USE_HTTPS_ASSETS);
        s.setAllowUniversalAccessFromFileURLs(!USE_HTTPS_ASSETS);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSaveFormData(false);
        s.setTextZoom(TEXT_ZOOM);
        s.setBuiltInZoomControls(ALLOW_ZOOM);
        s.setDisplayZoomControls(false);
        s.setSupportZoom(ALLOW_ZOOM);
        s.setGeolocationEnabled(false);
        if (!CUSTOM_UA.isEmpty()) s.setUserAgentString(CUSTOM_UA);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        if (ALLOW_FILE_ACCESS) webView.addJavascriptInterface(new BlobDownloader(), "__AppForgeDownload");
        if (HAS_BG_AUDIO) webView.addJavascriptInterface(new BgMediaBridge(), "__AppForgeMedia");

        webView.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (USE_HTTPS_ASSETS && r != null && r.getUrl() != null && APP_HOST.equalsIgnoreCase(r.getUrl().getHost())) {
                    return serveLocalAsset(r);
                }
                return super.shouldInterceptRequest(v, r);
            }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                super.onReceivedError(v, r, e);
                if (IS_REMOTE && OFFLINE_FALLBACK && r != null && r.isForMainFrame()) {
                    String safeJsUrl = JSONObject.quote(START_URL).replace("</", "<\\/");
                    String html = "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>body{margin:0;min-height:100vh;display:grid;place-items:center;font-family:system-ui;background:#0f172a;color:#f1f5f9;text-align:center;padding:24px;}button{margin-top:16px;padding:10px 22px;border:none;border-radius:10px;background:#6366f1;color:#fff;font-weight:700;font-size:15px;cursor:pointer;}</style></head><body><div><h2>Unable to Connect</h2><p style='color:#94a3b8;'>Check your internet connection or server URL.</p><button onclick='afRetry()'>Retry</button></div><script>function afRetry(){location.href=" + safeJsUrl + ";}</script></body></html>";
                    v.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
                }
            }
            @Override public void onPageFinished(WebView v, String url) {
                super.onPageFinished(v, url);
                syncAppBg(v);
                if (IS_FULLSCREEN) applySystemUi();
                if (!ALLOW_ZOOM) {
                    v.evaluateJavascript("(function(){var m=document.querySelector('meta[name=viewport]');if(!m){m=document.createElement('meta');m.name='viewport';document.head.appendChild(m);}m.setAttribute('content','width=device-width, initial-scale=1.0, maximum-scale=1.0, minimum-scale=1.0, user-scalable=no');var st=document.getElementById('__af_nozoom');if(!st){st=document.createElement('style');st.id='__af_nozoom';st.textContent='html,body{touch-action:pan-x pan-y !important;-webkit-text-size-adjust:100% !important;}';document.head.appendChild(st);}})();", null);
                }
                if (ALLOW_FILE_ACCESS) {
                    v.evaluateJavascript("(function(){if(window.__afDlHook)return;window.__afDlHook=true;function sv(h,n){if(h.indexOf('data:')===0){var m=h.match(/^data:([^;,]+)/);window.__AppForgeDownload?.saveBase64(h,n||'download.bin',m?m[1]:'application/octet-stream');return;}var x=new XMLHttpRequest();x.open('GET',h,true);x.responseType='blob';x.onload=function(){if(x.status===200||x.status===0){var b=x.response,f=new FileReader();f.onloadend=function(){window.__AppForgeDownload?.saveBase64(String(f.result||''),n||'download.bin',b.type||'application/octet-stream');};f.readAsDataURL(b);}};x.send();}var oc=HTMLAnchorElement.prototype.click;HTMLAnchorElement.prototype.click=function(){var h=this.getAttribute('href')||this.href||'';if(this.hasAttribute('download')&&(h.indexOf('blob:')===0||h.indexOf('data:')===0)){sv(h,this.getAttribute('download'));return;}return oc.apply(this,arguments);};document.addEventListener('click',function(e){var a=e.target&&e.target.closest?e.target.closest('a[download]'):null;if(!a)return;var h=a.getAttribute('href')||a.href||'';if(h.indexOf('blob:')===0||h.indexOf('data:')===0){e.preventDefault();sv(h,a.getAttribute('download'));}},true);})();", null);
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    v.postVisualStateCallback(1L, new WebView.VisualStateCallback() {
                        @Override public void onComplete(long id) { MainActivity.this.markPageReady(); }
                    });
                    handler.postDelayed(MainActivity.this::markPageReady, 180L);
                } else MainActivity.this.markPageReady();
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (u == null) return false;
                String sc = u.getScheme() == null ? "" : u.getScheme().toLowerCase();
                String h = u.getHost() == null ? "" : u.getHost().toLowerCase();
                if ("file".equals(sc) || "data".equals(sc) || "blob".equals(sc) || "about".equals(sc)) return false;
                if (USE_HTTPS_ASSETS && APP_HOST.equals(h)) return false;
                if (IS_REMOTE) {
                    Uri su = Uri.parse(START_URL);
                    if (su.getHost() != null && su.getHost().equalsIgnoreCase(h)) return false;
                }
                if (("http".equals(sc) || "https".equals(sc)) && !OPEN_EXTERNAL_BROWSER) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); return true; }
                catch (ActivityNotFoundException ignored) { return false; }
            }
        });

        chromeClient = new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView wv, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = cb;
                String[] accept = params != null ? params.getAcceptTypes() : null;
                boolean allowAll = (accept == null || accept.length == 0);
                List<String> validMimes = new ArrayList<>();
                if (!allowAll) {
                    for (String raw : accept) {
                        if (raw == null) continue;
                        for (String part : raw.split(",")) {
                            String t = part.trim().toLowerCase();
                            if (t.isEmpty() || "*/*".equals(t) || ".json".equals(t) || "application/json".equals(t) || "text/plain".equals(t)) { allowAll = true; break; }
                            if (t.contains("/")) validMimes.add(t); else allowAll = true;
                        }
                        if (allowAll) break;
                    }
                }
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (allowAll || validMimes.isEmpty()) intent.setType("*/*");
                else if (validMimes.size() == 1) intent.setType(validMimes.get(0));
                else { intent.setType("*/*"); intent.putExtra(Intent.EXTRA_MIME_TYPES, validMimes.toArray(new String[0])); }
                if (params != null && params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try { startActivityForResult(intent, REQ_FILE_CHOOSER); return true; }
                catch (ActivityNotFoundException e) {
                    try {
                        Intent fb = new Intent(Intent.ACTION_GET_CONTENT);
                        fb.addCategory(Intent.CATEGORY_OPENABLE);
                        fb.setType("*/*");
                        startActivityForResult(Intent.createChooser(fb, "Select File"), REQ_FILE_CHOOSER);
                        return true;
                    } catch (Exception ex) { filePathCallback = null; return false; }
                }
            }
            @Override public void onPermissionRequest(PermissionRequest req) {
                List<String> need = new ArrayList<>();
                for (String res : req.getResources()) {
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(res) && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.CAMERA);
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res) && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.RECORD_AUDIO);
                }
                if (need.isEmpty()) req.grant(req.getResources());
                else { pendingWebPermission = req; requestPermissions(need.toArray(new String[0]), REQ_PERMISSIONS); }
            }
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) cb.invoke(origin, true, false);
                else { pendingGeoOrigin = origin; pendingGeoCallback = cb; requestPermissions(new String[]{ Manifest.permission.ACCESS_FINE_LOCATION }, REQ_PERMISSIONS); }
            }
            @Override public void onShowCustomView(View view, CustomViewCallback cb) {
                if (customView != null) { cb.onCustomViewHidden(); return; }
                if (customViewContainer == null) {
                    customViewContainer = new FrameLayout(MainActivity.this);
                    customViewContainer.setBackgroundColor(Color.BLACK);
                    rootLayout.addView(customViewContainer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                }
                customView = view; customViewCallback = cb;
                customViewContainer.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                customViewContainer.setVisibility(View.VISIBLE);
                webView.setVisibility(View.GONE);
            }
            @Override public void onHideCustomView() {
                if (customView == null) return;
                if (customViewContainer != null) { customViewContainer.removeView(customView); customViewContainer.setVisibility(View.GONE); }
                customView = null;
                if (customViewCallback != null) { customViewCallback.onCustomViewHidden(); customViewCallback = null; }
                webView.setVisibility(View.VISIBLE);
                applySystemUi();
            }
        };
        webView.setWebChromeClient(chromeClient);

        if (ALLOW_FILE_ACCESS) webView.setDownloadListener((url, ua, cd, mime, len) -> {
            if (url != null && url.startsWith("data:")) { new BlobDownloader().saveBase64(url, URLUtil.guessFileName(url, cd, mime), mime); return; }
            if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                try {
                    DownloadManager.Request q = new DownloadManager.Request(Uri.parse(url));
                    q.setMimeType(mime);
                    q.addRequestHeader("User-Agent", ua);
                    String fn = URLUtil.guessFileName(url, cd, mime);
                    q.setTitle(fn);
                    q.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    q.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fn);
                    DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    if (dm != null) { dm.enqueue(q); Toast.makeText(MainActivity.this, "Downloading " + fn, Toast.LENGTH_SHORT).show(); }
                } catch (Exception e) { Toast.makeText(MainActivity.this, "Download failed", Toast.LENGTH_SHORT).show(); }
            }
        });
    }

    private void onFirstVideoFrame() {
        if (videoFirstFrameShown) return;
        videoFirstFrameShown = true;
        if (splashTextureView != null) splashTextureView.setAlpha(1f);
        if (SHOW_SKIP && SKIP_DELAY_MS > 0 && splashActive && !splashFading) {
            handler.removeCallbacks(showSkipRunnable);
            handler.postDelayed(showSkipRunnable, SKIP_DELAY_MS);
        }
    }
    private void pollVideoProgress() {
        if (!splashActive || splashFinishRequested || splashFading) return;
        MediaPlayer mp = splashMediaPlayer;
        if (mp == null || !videoPrepared) return;
        try {
            int p = mp.getCurrentPosition();
            if (!videoFirstFrameShown && p > 0) onFirstVideoFrame();
            if (FIXED_DURATION) {
                long lead = Math.min(TRANSITION_MS, Math.max(0L, MAX_SPLASH_MS / 3L));
                if (p >= MAX_SPLASH_MS - lead) { requestFinishSplash(); return; }
                handler.postDelayed(pollVideoRunnable, (MAX_SPLASH_MS - lead - p) > 280L ? 48L : 16L);
            } else if (!videoFirstFrameShown) handler.postDelayed(pollVideoRunnable, 32L);
        } catch (Exception ignored) {}
    }
    private boolean shouldUseCover(int vw, int vh) {
        if (VIDEO_FIT_MODE == 0) return true;
        if (VIDEO_FIT_MODE == 1) return false;
        float r1 = (float) vw / vh, r2 = (float) videoWidth / videoHeight;
        return Math.max(r2 / r1, r1 / r2) <= 1.38f;
    }
    private float getDynCircleY(int w, int h) {
        if (w <= 0 || h <= 0 || videoWidth <= 0 || videoHeight <= 0) return CIRCLE_CENTER_Y;
        float r1 = (float) w / h, r2 = (float) videoWidth / videoHeight;
        float dh = shouldUseCover(w, h) ? (r2 > r1 ? h : w / r2) : (r2 > r1 ? w / r2 : h);
        return Math.max(0f, Math.min(1f, ((h - dh) / 2f + dh * CIRCLE_CENTER_Y) / h));
    }
    private void updateVideoTransform(int w, int h) {
        if (splashTextureView == null || w <= 0 || h <= 0 || videoWidth <= 0 || videoHeight <= 0) return;
        float r1 = (float) w / h, r2 = (float) videoWidth / videoHeight, sx = 1f, sy = 1f;
        if (shouldUseCover(w, h)) { if (r2 > r1) sx = r2 / r1; else sy = r1 / r2; }
        else { if (r2 > r1) sy = r1 / r2; else sx = r2 / r1; }
        Matrix m = new Matrix(); m.setScale(sx, sy, w / 2f, h / 2f);
        splashTextureView.setTransform(m);
    }
    private void startSplashVideo(SurfaceTexture st, int w, int h, int id, boolean playAud) {
        if (!splashActive || splashFading) return;
        releaseVideoPlayer(); videoFirstFrameShown = false;
        try {
            videoSurface = new Surface(st);
            MediaPlayer mp = new MediaPlayer(); splashMediaPlayer = mp;
            mp.setSurface(videoSurface);
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
            mp.setDataSource(this, Uri.parse("android.resource://" + getPackageName() + "/" + id));
            mp.setOnVideoSizeChangedListener((p, vw, vh) -> {
                if (vw > 0 && vh > 0) { videoWidth = vw; videoHeight = vh; if (splashTextureView != null) updateVideoTransform(splashTextureView.getWidth(), splashTextureView.getHeight()); }
            });
            mp.setOnInfoListener((p, what, ex) -> { if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) onFirstVideoFrame(); return false; });
            mp.setOnPreparedListener(p -> {
                if (!splashActive && !splashFading) { releaseVideoPlayer(); return; }
                videoPrepared = true; videoWidth = p.getVideoWidth(); videoHeight = p.getVideoHeight();
                updateVideoTransform(splashTextureView != null ? splashTextureView.getWidth() : w, splashTextureView != null ? splashTextureView.getHeight() : h);
                float v = (MUTE_VIDEO || playAud) ? 0f : 1f; p.setVolume(v, v);
                if (savedVideoPos > 0) p.seekTo(savedVideoPos);
                p.start(); handler.removeCallbacks(pollVideoRunnable); handler.postDelayed(pollVideoRunnable, 16L);
            });
            mp.setOnCompletionListener(p -> requestFinishSplash());
            mp.setOnErrorListener((p, what, ex) -> { requestFinishSplash(); return true; });
            mp.prepareAsync();
        } catch (Exception ignored) { requestFinishSplash(); }
    }
    private void setupSplashScreen(boolean pv, int vidId, boolean pa, int audId) {
        splashActive = true;
        splashContainer = new FrameLayout(this);
        splashContainer.setBackgroundColor(SPLASH_BG_COLOR);
        rootLayout.addView(splashContainer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (!pv && SHOW_ICON_SPLASH) {
            LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setGravity(Gravity.CENTER);
            ImageView iv = new ImageView(this); iv.setImageResource(R.mipmap.ic_launcher);
            int sz = (int)(96 * getResources().getDisplayMetrics().density);
            b.addView(iv, new LinearLayout.LayoutParams(sz, sz));
            TextView tv = new TextView(this); tv.setText(APP_NAME); tv.setTextColor(Color.WHITE); tv.setTextSize(19f);
            tv.setPadding(0, (int)(14 * getResources().getDisplayMetrics().density), 0, 0); tv.setGravity(Gravity.CENTER);
            b.addView(tv);
            splashContainer.addView(b, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        }
        if (pa) try {
            splashAudioPlayer = MediaPlayer.create(this, audId);
            if (splashAudioPlayer != null) {
                splashAudioPlayer.setLooping(LOOP_AUDIO);
                splashAudioPlayer.setOnErrorListener((mp, w, e) -> true);
                if (!pv && !FIXED_DURATION && !LOOP_AUDIO) splashAudioPlayer.setOnCompletionListener(mp -> requestFinishSplash());
                splashAudioPlayer.start();
            }
        } catch (Exception ignored) {}
        if (pv) {
            splashTextureView = new TextureView(this); splashTextureView.setAlpha(0f); splashTextureView.setOpaque(false);
            splashTextureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) { startSplashVideo(s, w, h, vidId, pa); }
                @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) { updateVideoTransform(w, h); }
                @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { handler.removeCallbacks(pollVideoRunnable); videoFirstFrameShown = false; releaseVideoPlayer(); return true; }
                @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { if (videoPrepared && !videoFirstFrameShown) onFirstVideoFrame(); }
            });
            splashContainer.addView(splashTextureView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            handler.postDelayed(watchdogRunnable, FIXED_DURATION ? Math.max(8000L, MAX_SPLASH_MS + 6000L) : Math.max(12000L, MAX_SPLASH_MS + 8000L));
        } else if (pa) handler.postDelayed(finishSplashRunnable, (FIXED_DURATION || LOOP_AUDIO) ? MAX_SPLASH_MS : Math.max(MAX_SPLASH_MS, 45000L));
        else handler.postDelayed(finishSplashRunnable, ICON_SPLASH_MS);
        if (SHOW_SKIP) {
            skipButton = new Button(this); skipButton.setText("Skip"); skipButton.setAllCaps(false); skipButton.setTextColor(Color.WHITE); skipButton.setTextSize(13f);
            float d = getResources().getDisplayMetrics().density;
            skipButton.setPadding((int)(16 * d), (int)(6 * d), (int)(16 * d), (int)(6 * d));
            GradientDrawable bg = new GradientDrawable(); bg.setColor(0xAA000000); bg.setCornerRadius(999f); bg.setStroke((int)d, 0x55FFFFFF);
            skipButton.setBackground(bg);
            FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
            sp.topMargin = (int)(24 * d); sp.rightMargin = (int)(18 * d);
            skipButton.setVisibility(SKIP_DELAY_MS <= 0 ? View.VISIBLE : View.GONE);
            skipButton.setOnClickListener(v -> requestFinishSplash());
            splashContainer.addView(skipButton, sp);
            if (!pv && SKIP_DELAY_MS > 0) handler.postDelayed(showSkipRunnable, SKIP_DELAY_MS);
        }
    }
    private void showSkipButton() { if (splashActive && !splashFading && skipButton != null) skipButton.setVisibility(View.VISIBLE); }
    private void markPageReady() { if (pageLoaded) return; pageLoaded = true; if (splashFinishRequested && !splashFading) performSplashFadeOut(); }
    private void requestFinishSplash() {
        if (!splashActive || splashFinishRequested) return;
        splashFinishRequested = true;
        handler.removeCallbacks(finishSplashRunnable); handler.removeCallbacks(pollVideoRunnable);
        handler.removeCallbacks(watchdogRunnable); handler.removeCallbacks(showSkipRunnable);
        if (pageLoaded) performSplashFadeOut();
        else {
            if (splashMediaPlayer != null && videoPrepared) try { if (splashMediaPlayer.isPlaying()) splashMediaPlayer.pause(); } catch (Exception ignored) {}
            handler.postDelayed(forceFadeOutRunnable, 1500L);
        }
    }
    private void cleanupSplash(FrameLayout ov) {
        releaseVideoPlayer();
        if (rootLayout != null && ov != null && ov.getParent() == rootLayout) rootLayout.removeView(ov);
        if (splashContainer == ov) { splashContainer = null; splashTextureView = null; skipButton = null; }
        if (HAS_BG_AUDIO) initBgMusic(true);
    }
    private void performSplashFadeOut() {
        if (splashFading) return;
        splashFading = true; splashActive = false;
        handler.removeCallbacks(forceFadeOutRunnable); handler.removeCallbacks(finishSplashRunnable);
        handler.removeCallbacks(pollVideoRunnable); handler.removeCallbacks(watchdogRunnable); handler.removeCallbacks(showSkipRunnable);
        if (rootLayout != null) rootLayout.setBackgroundColor(restingRootBg());
        if (skipButton != null) skipButton.setVisibility(View.GONE);
        if (!KEEP_AUDIO_IN_APP) releaseAudioPlayer();
        final FrameLayout ov = splashContainer;
        if (ov == null) { releaseVideoPlayer(); if (HAS_BG_AUDIO) initBgMusic(true); return; }
        final PathInterpolator ease = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
        if ("circle".equals(TRANSITION_MODE) && webView != null && webView.isAttachedToWindow() && webView.getWidth() > 0 && webView.getHeight() > 0) {
            try {
                int w = webView.getWidth(), h = webView.getHeight(), cx = w / 2, cy = (int)(h * getDynCircleY(w, h));
                float r = (float) Math.hypot(Math.max(cx, w - cx), Math.max(cy, h - cy)) + 2f;
                webView.setScaleX(1f); webView.setScaleY(1f); webView.bringToFront();
                Animator rev = ViewAnimationUtils.createCircularReveal(webView, cx, cy, 0f, r);
                rev.setDuration(TRANSITION_MS); rev.setInterpolator(ease);
                rev.addListener(new AnimatorListenerAdapter() { @Override public void onAnimationEnd(Animator a) { cleanupSplash(ov); } });
                ov.animate().scaleX(1.035f).scaleY(1.035f).setDuration(TRANSITION_MS).setInterpolator(ease).withLayer().start();
                rev.start();
                return;
            } catch (Exception ignored) {}
        }
        if ("zoom".equals(TRANSITION_MODE) && webView != null) {
            webView.setScaleX(0.988f); webView.setScaleY(0.988f);
            webView.animate().scaleX(1f).scaleY(1f).setDuration(TRANSITION_MS + 30L).setInterpolator(ease).withEndAction(() -> { if (webView != null) { webView.setScaleX(1f); webView.setScaleY(1f); } }).start();
            ov.animate().alpha(0f).scaleX(1.045f).scaleY(1.045f).setDuration(TRANSITION_MS).setInterpolator(ease).withLayer().withEndAction(() -> cleanupSplash(ov)).start();
            return;
        }
        ov.animate().alpha(0f).setDuration(TRANSITION_MS).setInterpolator(new DecelerateInterpolator()).withLayer().withEndAction(() -> cleanupSplash(ov)).start();
    }
    private void releaseVideoPlayer() {
        videoPrepared = false; MediaPlayer mp = splashMediaPlayer; splashMediaPlayer = null;
        if (mp != null) {
            try { mp.setOnPreparedListener(null); mp.setOnCompletionListener(null); mp.setOnErrorListener(null); mp.setOnInfoListener(null); mp.setOnVideoSizeChangedListener(null); } catch (Exception ignored) {}
            try { if (mp.isPlaying()) mp.stop(); } catch (Exception ignored) {}
            try { mp.reset(); } catch (Exception ignored) {}
            try { mp.release(); } catch (Exception ignored) {}
        }
        Surface sf = videoSurface; videoSurface = null;
        if (sf != null) try { sf.release(); } catch (Exception ignored) {}
    }
    private void releaseAudioPlayer() {
        MediaPlayer ap = splashAudioPlayer; splashAudioPlayer = null;
        if (ap != null) { try { if (ap.isPlaying()) ap.stop(); } catch (Exception ignored) {} try { ap.release(); } catch (Exception ignored) {} }
    }
    private void releaseBgMusic() {
        MediaPlayer bp = bgMusicPlayer; bgMusicPlayer = null;
        if (bp != null) { try { if (bp.isPlaying()) bp.stop(); } catch (Exception ignored) {} try { bp.release(); } catch (Exception ignored) {} }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_FILE_CHOOSER && filePathCallback != null) {
            Uri[] out = null;
            if (res == RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int c = data.getClipData().getItemCount(); out = new Uri[c];
                    for (int i = 0; i < c; i++) out[i] = data.getClipData().getItemAt(i).getUri();
                } else if (data.getData() != null) out = new Uri[]{ data.getData() };
                else out = WebChromeClient.FileChooserParams.parseResult(res, data);
            }
            filePathCallback.onReceiveValue(out); filePathCallback = null;
        } else if (req == REQ_CREATE_DOC) {
            final byte[] b = pendingSaveBytes; final String n = pendingSaveName != null ? pendingSaveName : "file";
            pendingSaveBytes = null; pendingSaveName = null;
            if (res == RESULT_OK && data != null && data.getData() != null && b != null) {
                final Uri u = data.getData();
                ioExecutor.execute(() -> {
                    try (OutputStream os = getContentResolver().openOutputStream(u, "w")) {
                        if (os != null) { os.write(b); os.flush(); notifyDl(true, n, "Saved: " + n); }
                        else notifyDl(false, n, "Save failed");
                    } catch (Exception e) { notifyDl(false, n, "Save failed"); }
                });
            }
        }
    }
    @Override public void onRequestPermissionsResult(int req, String[] perms, int[] grants) {
        super.onRequestPermissionsResult(req, perms, grants);
        if (req == REQ_PERMISSIONS) {
            if (pendingWebPermission != null) {
                List<String> granted = new ArrayList<>();
                for (String res : pendingWebPermission.getResources()) {
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(res) && checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) granted.add(res);
                    else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res) && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) granted.add(res);
                    else if (!PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(res) && !PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res)) granted.add(res);
                }
                if (!granted.isEmpty()) pendingWebPermission.grant(granted.toArray(new String[0]));
                else pendingWebPermission.deny();
                pendingWebPermission = null;
            }
            if (pendingGeoCallback != null) {
                pendingGeoCallback.invoke(pendingGeoOrigin, checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED, false);
                pendingGeoCallback = null; pendingGeoOrigin = null;
            }
        }
    }
    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) {
            applySystemUi();
            if (IS_FULLSCREEN && rootLayout != null) { handler.removeCallbacks(rehideSystemUiRunnable); handler.postDelayed(rehideSystemUiRunnable, 100); }
        }
    }
    @Override protected void onPause() {
        super.onPause();
        if (webView != null) webView.onPause();
        if (splashAudioPlayer != null) try { if (splashAudioPlayer.isPlaying()) { splashAudioPlayer.pause(); audioWasPaused = true; } } catch (Exception ignored) {}
        if (bgMusicPlayer != null) try { if (bgMusicPlayer.isPlaying()) { bgMusicPlayer.pause(); bgWasPaused = true; } } catch (Exception ignored) {}
        if (splashActive && splashMediaPlayer != null && videoPrepared) {
            handler.removeCallbacks(pollVideoRunnable); handler.removeCallbacks(watchdogRunnable); handler.removeCallbacks(showSkipRunnable);
            try { savedVideoPos = splashMediaPlayer.getCurrentPosition(); splashMediaPlayer.pause(); } catch (Exception ignored) {}
        }
    }
    @Override protected void onResume() {
        super.onResume();
        applySystemUi();
        if (webView != null) webView.onResume();
        if (audioWasPaused && splashAudioPlayer != null) try { splashAudioPlayer.start(); audioWasPaused = false; } catch (Exception ignored) {}
        if (bgWasPaused && !bgUserPaused && bgMusicPlayer != null) try { bgMusicPlayer.start(); bgWasPaused = false; } catch (Exception ignored) {}
        if (splashActive && !splashFinishRequested && !splashFading && splashMediaPlayer != null && videoPrepared) {
            try {
                if (savedVideoPos > 0) splashMediaPlayer.seekTo(savedVideoPos);
                splashMediaPlayer.start();
                handler.removeCallbacks(pollVideoRunnable); handler.postDelayed(pollVideoRunnable, 16L);
                handler.removeCallbacks(watchdogRunnable); handler.postDelayed(watchdogRunnable, FIXED_DURATION ? Math.max(8000L, MAX_SPLASH_MS + 6000L) : Math.max(12000L, MAX_SPLASH_MS + 8000L));
            } catch (Exception ignored) {}
        }
    }
    private void handleBackPress() {
        if (customView != null && chromeClient != null) { chromeClient.onHideCustomView(); return; }
        if (splashActive) { if (SHOW_SKIP) requestFinishSplash(); return; }
        if (BACK_MODE == 2) { finish(); return; }
        if (webView != null && webView.canGoBack()) { webView.goBack(); return; }
        if (BACK_MODE == 1) {
            new AlertDialog.Builder(this).setTitle(APP_NAME).setMessage("Do you want to exit?").setPositiveButton("Exit", (d, w) -> finish()).setNegativeButton("Cancel", null).show();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastBackPressMs < 2000L) finish();
        else { lastBackPressMs = now; Toast.makeText(this, "Press back again to exit", Toast.LENGTH_SHORT).show(); }
    }
    @SuppressWarnings("deprecation") @Override public void onBackPressed() { handleBackPress(); }
    @Override protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && api33BackCallback != null) {
            Api33BackHelper.unregister(this, api33BackCallback);
            api33BackCallback = null;
        }
        handler.removeCallbacksAndMessages(null);
        ioExecutor.shutdown();
        releaseBgMusic(); releaseAudioPlayer(); releaseVideoPlayer();
        if (webView != null) {
            webView.setWebChromeClient(null);
            if (rootLayout != null) rootLayout.removeView(webView);
            webView.destroy(); webView = null;
        }
        super.onDestroy();
    }
}
