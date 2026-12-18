package com.html2app.html2appstudiouniversalhtml;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final String APP_NAME = "HTML2App Studio — Universal HTML";
    private static final int BG_COLOR = Color.parseColor("#0b0f19");
    private static final int THEME_COLOR = Color.parseColor("#6366f1");
    private static final boolean IS_FULLSCREEN = true;
    private static final boolean LIGHT_STATUS_ICONS = true;
    private static final boolean KEEP_SCREEN_ON = true;
    private static final boolean NOTCH_CUTOUT = true;
    private static final int TARGET_ORIENTATION = ActivityInfo.SCREEN_ORIENTATION_SENSOR;

    private static final boolean HAS_SPLASH_VIDEO = false;
    private static final boolean HAS_SPLASH_AUDIO = false;
    private static final boolean VIDEO_COVER = true;
    private static final boolean MUTE_VIDEO = false;
    private static final boolean KEEP_AUDIO_IN_APP = false;
    private static final boolean LOOP_AUDIO = false;
    private static final boolean FIXED_DURATION = false;
    private static final long MAX_SPLASH_MS = 6000L;
    private static final long ICON_SPLASH_MS = 2000L;
    private static final boolean SHOW_SKIP = true;
    private static final long SKIP_DELAY_MS = 1000L;
    private static final boolean FADE_OUT = true;
    private static final boolean SHOW_SPLASH_BRAND = true;

    private static final boolean ALLOW_ZOOM = false;
    private static final boolean ALLOW_TEXT_SELECT = false;
    private static final boolean DOM_STORAGE = true;
    private static final boolean OPEN_EXTERNAL_BROWSER = false;
    private static final int BACK_MODE = 0;
    private static final String DARK_MODE = "system";

    private static final int REQ_FILE_CHOOSER = 1001;
    private static final int REQ_PERMISSIONS = 1002;

    private FrameLayout rootLayout;
    private WebView webView;
    private WebChromeClient chromeClient;
    private FrameLayout splashContainer;
    private VideoView splashVideoView;
    private MediaPlayer splashAudioPlayer;
    private Button skipButton;
    private FrameLayout customViewContainer;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;

    private ValueCallback<Uri[]> filePathCallback;
    private PermissionRequest pendingWebPermission;
    private String pendingGeoOrigin;
    private GeolocationPermissions.Callback pendingGeoCallback;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable finishSplashRunnable = this::finishSplash;
    private final Runnable rehideSystemUiRunnable = this::applySystemUi;
    private boolean splashActive = false;
    private boolean audioWasPaused = false;
    private int savedVideoPos = 0;
    private long lastBackPressMs = 0L;

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (IS_FULLSCREEN && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            getWindow().setFlags(
                    WindowManager.LayoutParams.FLAG_FULLSCREEN,
                    WindowManager.LayoutParams.FLAG_FULLSCREEN
            );
        }
        super.onCreate(savedInstanceState);

        if (getActionBar() != null) {
            getActionBar().hide();
        }

        setRequestedOrientation(TARGET_ORIENTATION);

        if (KEEP_SCREEN_ON) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }

        if (IS_FULLSCREEN) {
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                getWindow().setStatusBarContrastEnforced(false);
                getWindow().setNavigationBarContrastEnforced(false);
            }
            if (NOTCH_CUTOUT && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                        ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                getWindow().setAttributes(lp);
            }
        }

        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(BG_COLOR);
        setContentView(rootLayout);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(!IS_FULLSCREEN);
            rootLayout.setOnApplyWindowInsetsListener((v, insets) -> {
                if (IS_FULLSCREEN) {
                    int imeBottom = insets.getInsets(WindowInsets.Type.ime()).bottom;
                    v.setPadding(0, 0, 0, imeBottom);
                    if (imeBottom == 0 && (insets.isVisible(WindowInsets.Type.statusBars())
                            || insets.isVisible(WindowInsets.Type.navigationBars()))) {
                        handler.removeCallbacks(rehideSystemUiRunnable);
                        handler.postDelayed(rehideSystemUiRunnable, 200);
                    }
                    return WindowInsets.CONSUMED;
                } else {
                    Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars()
                                    | WindowInsets.Type.displayCutout()
                                    | WindowInsets.Type.ime()
                    );
                    v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                    return WindowInsets.CONSUMED;
                }
            });
        } else if (IS_FULLSCREEN) {
            setupLegacySystemUiListener();
        }

        webView = new WebView(this);
        webView.setBackgroundColor(BG_COLOR);
        rootLayout.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        if (!ALLOW_ZOOM) {
            webView.setOnTouchListener((v, event) -> event.getPointerCount() > 1);
        }

        if (!ALLOW_TEXT_SELECT) {
            webView.setOnLongClickListener(v -> true);
            webView.setLongClickable(false);
            webView.setHapticFeedbackEnabled(false);
        }

        configureWebView();
        webView.loadUrl("file:///android_asset/index.html");

        customViewContainer = new FrameLayout(this);
        customViewContainer.setBackgroundColor(Color.BLACK);
        customViewContainer.setVisibility(View.GONE);
        rootLayout.addView(customViewContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        setupSplashScreen();
        applySystemUi();
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        applySystemUi();
        if (rootLayout != null) {
            rootLayout.post(rehideSystemUiRunnable);
            rootLayout.postDelayed(rehideSystemUiRunnable, 150);
        }
    }

    private void applySystemUi() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = getWindow().getDecorView().getWindowInsetsController();
            if (controller == null) {
                controller = getWindow().getInsetsController();
            }
            if (controller != null) {
                if (IS_FULLSCREEN) {
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    controller.hide(WindowInsets.Type.systemBars());
                } else {
                    controller.show(WindowInsets.Type.systemBars());
                    int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
                    controller.setSystemBarsAppearance(LIGHT_STATUS_ICONS ? 0 : mask, mask);
                }
            }
        } else {
            applyLegacySystemUi();
        }
        if (!IS_FULLSCREEN) {
            getWindow().setStatusBarColor(THEME_COLOR);
        }
    }

    @SuppressWarnings("deprecation")
    private void applyLegacySystemUi() {
        View decor = getWindow().getDecorView();
        if (IS_FULLSCREEN) {
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
            );
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
            if (!LIGHT_STATUS_ICONS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    @SuppressWarnings("deprecation")
    private void setupLegacySystemUiListener() {
        getWindow().getDecorView().setOnSystemUiVisibilityChangeListener(visibility -> {
            if ((visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0
                    || (visibility & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) == 0) {
                handler.removeCallbacks(rehideSystemUiRunnable);
                handler.postDelayed(rehideSystemUiRunnable, 200);
            }
        });
    }

    @SuppressLint("SetJavaScriptEnabled")
    @SuppressWarnings("deprecation")
    private void configureWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(DOM_STORAGE);
        s.setDatabaseEnabled(DOM_STORAGE);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setTextZoom(100);
        s.setBuiltInZoomControls(ALLOW_ZOOM);
        s.setDisplayZoomControls(false);
        s.setSupportZoom(ALLOW_ZOOM);
        s.setGeolocationEnabled(false);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            s.setAlgorithmicDarkeningAllowed("dark".equals(DARK_MODE) || "system".equals(DARK_MODE));
        }

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (IS_FULLSCREEN) {
                    applySystemUi();
                }
                if (!ALLOW_ZOOM) {
                    view.evaluateJavascript(
                            "(function(){" +
                            "var m=document.querySelector('meta[name=viewport]');" +
                            "if(!m){m=document.createElement('meta');m.name='viewport';document.head.appendChild(m);}" +
                            "m.setAttribute('content','width=device-width, initial-scale=1.0, maximum-scale=1.0, minimum-scale=1.0, user-scalable=no');" +
                            "var st=document.getElementById('__h2a_nozoom');" +
                            "if(!st){st=document.createElement('style');st.id='__h2a_nozoom';" +
                            "st.textContent='html,body{touch-action:pan-x pan-y !important;-webkit-text-size-adjust:100% !important;}';" +
                            "document.head.appendChild(st);}" +
                            "})();",
                            null
                    );
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) return false;
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
                if ("file".equals(scheme) || "data".equals(scheme) || "blob".equals(scheme) || "about".equals(scheme)) {
                    return false;
                }
                if (("http".equals(scheme) || "https".equals(scheme)) && !OPEN_EXTERNAL_BROWSER) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                } catch (ActivityNotFoundException ignored) {
                    return false;
                }
            }
        });

        chromeClient = new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView wv, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = cb;
                try {
                    startActivityForResult(params.createIntent(), REQ_FILE_CHOOSER);
                    return true;
                } catch (ActivityNotFoundException e) {
                    filePathCallback = null;
                    return false;
                }
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                List<String> needed = new ArrayList<>();
                for (String res : request.getResources()) {
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(res)
                            && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                        needed.add(Manifest.permission.CAMERA);
                    }
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res)
                            && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        needed.add(Manifest.permission.RECORD_AUDIO);
                    }
                }
                if (needed.isEmpty()) request.grant(request.getResources());
                else {
                    pendingWebPermission = request;
                    requestPermissions(needed.toArray(new String[0]), REQ_PERMISSIONS);
                }
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    callback.invoke(origin, true, false);
                } else {
                    pendingGeoOrigin = origin;
                    pendingGeoCallback = callback;
                    requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_PERMISSIONS);
                }
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) { callback.onCustomViewHidden(); return; }
                customView = view;
                customViewCallback = callback;
                customViewContainer.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                customViewContainer.setVisibility(View.VISIBLE);
                webView.setVisibility(View.GONE);
            }

            @Override
            public void onHideCustomView() {
                if (customView == null) return;
                customViewContainer.removeView(customView);
                customViewContainer.setVisibility(View.GONE);
                customView = null;
                if (customViewCallback != null) { customViewCallback.onCustomViewHidden(); customViewCallback = null; }
                webView.setVisibility(View.VISIBLE);
            }
        };
        webView.setWebChromeClient(chromeClient);

        if (true) {
            webView.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
                if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                    try {
                        DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                        req.setMimeType(mimetype);
                        req.addRequestHeader("User-Agent", userAgent);
                        String filename = URLUtil.guessFileName(url, contentDisposition, mimetype);
                        req.setTitle(filename);
                        req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                        req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename);
                        DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                        if (dm != null) {
                            dm.enqueue(req);
                            Toast.makeText(MainActivity.this, "Downloading " + filename, Toast.LENGTH_SHORT).show();
                        }
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "Download failed", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }
    }

    private void setupSplashScreen() {
        int videoResId = HAS_SPLASH_VIDEO ? getResources().getIdentifier("splash_video", "raw", getPackageName()) : 0;
        int audioResId = HAS_SPLASH_AUDIO ? getResources().getIdentifier("splash_audio", "raw", getPackageName()) : 0;
        boolean playVideo = HAS_SPLASH_VIDEO && videoResId != 0;
        boolean playAudio = HAS_SPLASH_AUDIO && audioResId != 0;

        if (!playVideo && !playAudio && ICON_SPLASH_MS <= 0) return;

        splashActive = true;
        splashContainer = new FrameLayout(this);
        splashContainer.setBackgroundColor(BG_COLOR);
        rootLayout.addView(splashContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (SHOW_SPLASH_BRAND || !playVideo) {
            LinearLayout brandBox = new LinearLayout(this);
            brandBox.setOrientation(LinearLayout.VERTICAL);
            brandBox.setGravity(Gravity.CENTER);
            ImageView iconView = new ImageView(this);
            iconView.setImageResource(R.mipmap.ic_launcher);
            int iconSize = (int) (96 * getResources().getDisplayMetrics().density);
            brandBox.addView(iconView, new LinearLayout.LayoutParams(iconSize, iconSize));

            TextView title = new TextView(this);
            title.setText(APP_NAME);
            title.setTextColor(Color.WHITE);
            title.setTextSize(19f);
            title.setPadding(0, (int) (14 * getResources().getDisplayMetrics().density), 0, 0);
            title.setGravity(Gravity.CENTER);
            brandBox.addView(title);

            splashContainer.addView(brandBox, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        }

        if (playAudio) {
            try {
                splashAudioPlayer = MediaPlayer.create(this, audioResId);
                if (splashAudioPlayer != null) {
                    splashAudioPlayer.setLooping(LOOP_AUDIO);
                    splashAudioPlayer.setOnErrorListener((mp, what, extra) -> true);
                    if (!playVideo && !FIXED_DURATION && !LOOP_AUDIO) {
                        splashAudioPlayer.setOnCompletionListener(mp -> finishSplash());
                    }
                    splashAudioPlayer.start();
                }
            } catch (Exception ignored) {}
        }

        if (playVideo) {
            splashVideoView = new VideoView(this);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && (MUTE_VIDEO || playAudio)) {
                splashVideoView.setAudioFocusRequest(AudioManager.AUDIOFOCUS_NONE);
            }
            splashContainer.addView(splashVideoView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
            splashVideoView.setVideoURI(Uri.parse("android.resource://" + getPackageName() + "/" + videoResId));
            splashVideoView.setOnPreparedListener(mp -> {
                mp.setVolume(MUTE_VIDEO ? 0f : 1f, MUTE_VIDEO ? 0f : 1f);
                if (VIDEO_COVER) {
                    splashVideoView.post(() -> {
                        int pw = splashContainer.getWidth(), ph = splashContainer.getHeight();
                        int vw = splashVideoView.getWidth(), vh = splashVideoView.getHeight();
                        if (pw > 0 && ph > 0 && vw > 0 && vh > 0) {
                            float scale = Math.max((float) pw / vw, (float) ph / vh);
                            splashVideoView.setScaleX(scale);
                            splashVideoView.setScaleY(scale);
                        }
                    });
                }
                splashVideoView.start();
            });
            splashVideoView.setOnCompletionListener(mp -> { if (!FIXED_DURATION) finishSplash(); });
            splashVideoView.setOnErrorListener((mp, what, extra) -> { finishSplash(); return true; });
            handler.postDelayed(finishSplashRunnable, FIXED_DURATION ? MAX_SPLASH_MS : Math.max(MAX_SPLASH_MS, 45000L));
        } else if (playAudio) {
            handler.postDelayed(finishSplashRunnable, (FIXED_DURATION || LOOP_AUDIO) ? MAX_SPLASH_MS : Math.max(MAX_SPLASH_MS, 45000L));
        } else {
            handler.postDelayed(finishSplashRunnable, ICON_SPLASH_MS);
        }

        if (SHOW_SKIP) {
            skipButton = new Button(this);
            skipButton.setText("Skip");
            skipButton.setAllCaps(false);
            skipButton.setTextColor(Color.WHITE);
            skipButton.setTextSize(13f);
            float d = getResources().getDisplayMetrics().density;
            skipButton.setPadding((int) (16 * d), (int) (6 * d), (int) (16 * d), (int) (6 * d));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xAA000000);
            bg.setCornerRadius(999f);
            bg.setStroke((int) d, 0x55FFFFFF);
            skipButton.setBackground(bg);

            FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
            sp.topMargin = (int) (24 * d);
            sp.rightMargin = (int) (18 * d);
            skipButton.setVisibility(SKIP_DELAY_MS <= 0 ? View.VISIBLE : View.GONE);
            skipButton.setOnClickListener(v -> finishSplash());
            splashContainer.addView(skipButton, sp);

            if (SKIP_DELAY_MS > 0) {
                handler.postDelayed(() -> {
                    if (splashActive && skipButton != null) skipButton.setVisibility(View.VISIBLE);
                }, SKIP_DELAY_MS);
            }
        }
    }

    private void finishSplash() {
        if (!splashActive) return;
        splashActive = false;
        handler.removeCallbacksAndMessages(null);
        if (!KEEP_AUDIO_IN_APP && splashAudioPlayer != null) {
            try { splashAudioPlayer.stop(); splashAudioPlayer.release(); } catch (Exception ignored) {}
            splashAudioPlayer = null;
        }
        Runnable cleanup = () -> {
            if (splashVideoView != null) try { splashVideoView.stopPlayback(); } catch (Exception ignored) {}
            if (splashContainer != null) {
                splashContainer.setVisibility(View.GONE);
                rootLayout.removeView(splashContainer);
                splashContainer = null;
            }
        };
        if (FADE_OUT && splashContainer != null) {
            splashContainer.animate().alpha(0f).setDuration(350).withEndAction(cleanup).start();
        } else {
            cleanup.run();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER && filePathCallback != null) {
            filePathCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            filePathCallback = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMISSIONS) {
            if (pendingWebPermission != null) {
                boolean ok = true;
                for (int r : grantResults) if (r != PackageManager.PERMISSION_GRANTED) ok = false;
                if (ok) pendingWebPermission.grant(pendingWebPermission.getResources());
                else pendingWebPermission.deny();
                pendingWebPermission = null;
            }
            if (pendingGeoCallback != null) {
                boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
                pendingGeoCallback.invoke(pendingGeoOrigin, ok, false);
                pendingGeoCallback = null;
                pendingGeoOrigin = null;
            }
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applySystemUi();
            if (IS_FULLSCREEN && rootLayout != null) {
                rootLayout.postDelayed(rehideSystemUiRunnable, 120);
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (webView != null) webView.onPause();
        if (splashAudioPlayer != null) {
            try { if (splashAudioPlayer.isPlaying()) { splashAudioPlayer.pause(); audioWasPaused = true; } } catch (Exception ignored) {}
        }
        if (splashActive && splashVideoView != null) {
            try { savedVideoPos = splashVideoView.getCurrentPosition(); splashVideoView.pause(); } catch (Exception ignored) {}
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySystemUi();
        if (webView != null) webView.onResume();
        if (audioWasPaused && splashAudioPlayer != null) {
            try { splashAudioPlayer.start(); audioWasPaused = false; } catch (Exception ignored) {}
        }
        if (splashActive && splashVideoView != null && savedVideoPos > 0) {
            try { splashVideoView.seekTo(savedVideoPos); splashVideoView.start(); } catch (Exception ignored) {}
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (customView != null && chromeClient != null) { chromeClient.onHideCustomView(); return; }
        if (splashActive) { if (SHOW_SKIP) finishSplash(); return; }
        if (BACK_MODE == 2) { finish(); return; }
        if (webView != null && webView.canGoBack()) { webView.goBack(); return; }
        if (BACK_MODE == 1) {
            new AlertDialog.Builder(this).setTitle(APP_NAME).setMessage("Do you want to exit?")
                    .setPositiveButton("Exit", (d, w) -> finish()).setNegativeButton("Cancel", null).show();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastBackPressMs < 2000L) finish();
        else { lastBackPressMs = now; Toast.makeText(this, "Press back again to exit", Toast.LENGTH_SHORT).show(); }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (splashAudioPlayer != null) {
            try { splashAudioPlayer.stop(); splashAudioPlayer.release(); } catch (Exception ignored) {}
            splashAudioPlayer = null;
        }
        if (splashVideoView != null) try { splashVideoView.stopPlayback(); } catch (Exception ignored) {}
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}
