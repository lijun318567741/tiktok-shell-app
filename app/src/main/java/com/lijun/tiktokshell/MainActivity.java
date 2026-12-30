package com.lijun.tiktokshell;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final String HOME_URL = "https://www.tiktok.com/foryou";
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private WebView webView;
    private ProgressBar progressBar;
    private ValueCallback<Uri[]> filePathCallback;
    private PermissionRequest pendingPermission;
    private long lastBackAt = 0L;
    private TextView backButton;
    private final android.os.Handler uiHandler = new android.os.Handler();
    private final Runnable fadeBack = new Runnable() {
        @Override public void run() {
            if (backButton != null) backButton.animate().alpha(0.30f).setDuration(400).start();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        FrameLayout.LayoutParams progressLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(3));
        progressLp.gravity = Gravity.TOP;
        root.addView(progressBar, progressLp);

        // Visible back button: tap = back, long-press = small menu.
        TextView back = new TextView(this);
        backButton = back;
        back.setText("\u2039");
        back.setTextColor(Color.WHITE);
        back.setTextSize(30);
        back.setGravity(Gravity.CENTER);
        back.setPadding(0, 0, 0, dp(4));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.argb(110, 0, 0, 0));
        back.setBackground(bg);
        FrameLayout.LayoutParams backLp = new FrameLayout.LayoutParams(dp(46), dp(46));
        backLp.gravity = Gravity.TOP | Gravity.START;
        backLp.setMargins(dp(12), dp(14), 0, 0);
        root.addView(back, backLp);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { goBackOrHome(); }
        });
        back.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { showMenu(); return true; }
        });
        wakeBackButton();
        webView.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, android.view.MotionEvent event) {
                wakeBackButton();
                return false;
            }
        });

        setContentView(root);
        setupWebView();

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(HOME_URL);
        }
        hideSystemUi();
    }

    private void wakeBackButton() {
        if (backButton != null) backButton.animate().alpha(1f).setDuration(150).start();
        uiHandler.removeCallbacks(fadeBack);
        uiHandler.postDelayed(fadeBack, 3000);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void hideSystemUi() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    private void setupWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadsImagesAutomatically(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setUserAgentString(DESKTOP_UA);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(webView, true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
                if (scheme.equals("http") || scheme.equals("https")) {
                    String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
                    if (host.endsWith("tiktok.com") || host.endsWith("tiktokv.com")
                            || host.contains("google.") || host.endsWith("facebook.com")
                            || host.endsWith("apple.com") || host.endsWith("twitter.com")
                            || host.endsWith("x.com") || host.endsWith("instagram.com")
                            || host.endsWith("line.me") || host.endsWith("kakao.com")) {
                        return false;
                    }
                    // Other web links: open outside instead of trapping the shell.
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Exception ignored) { }
                    return true;
                }
                // Block app-store / deep-link jumps (market://, intent://, tiktok:// ...)
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                progressBar.setVisibility(View.GONE);
                CookieManager.getInstance().flush();
                injectCleanup(view);
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                Toast.makeText(MainActivity.this, "页面进程重启中…",
                        Toast.LENGTH_SHORT).show();
                recreate();
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request,
                                        WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request.isForMainFrame()) {
                    String failed = request.getUrl().toString().replace("'", "%27");
                    String html = "<html><head><meta name='viewport' "
                            + "content='width=device-width,initial-scale=1'></head>"
                            + "<body style='background:#000;color:#fff;font-family:sans-serif;"
                            + "display:flex;flex-direction:column;align-items:center;"
                            + "justify-content:center;height:100vh;margin:0;text-align:center'>"
                            + "<div style='font-size:20px;margin:16px'>打不开 TikTok 网页版</div>"
                            + "<div style='color:#bbb;margin:0 28px 24px;line-height:1.6'>"
                            + "先确认境外节点已开启，且 IP 在支持地区，<br>然后点重试。</div>"
                            + "<button onclick=\"location.href='" + failed + "'\" "
                            + "style='background:#fe2c55;color:#fff;border:0;border-radius:8px;"
                            + "padding:12px 36px;font-size:16px'>重试</button>"
                            + "</body></html>";
                    view.loadDataWithBaseURL("https://www.tiktok.com/", html,
                            "text/html", "utf-8", null);
                }
            }
        });

        // (renderer-crash recovery is handled in the client above via recreate)
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
                if (newProgress > 60) injectCleanup(view);
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = callback;
                Intent intent = params.createIntent();
                try {
                    startActivityForResult(intent, 1001);
                    return true;
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
            }

            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                    boolean cam = checkSelfPermission(android.Manifest.permission.CAMERA)
                            == PackageManager.PERMISSION_GRANTED;
                    boolean mic = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                            == PackageManager.PERMISSION_GRANTED;
                    if (cam && mic) {
                        request.grant(request.getResources());
                    } else {
                        pendingPermission = request;
                        requestPermissions(new String[]{
                                android.Manifest.permission.CAMERA,
                                android.Manifest.permission.RECORD_AUDIO}, 1002);
                    }
                    }
                });
            }
        });

        webView.setDownloadListener(new android.webkit.DownloadListener() {
            @Override public void onDownloadStart(String url, String userAgent,
                    String contentDisposition, String mimeType, long contentLength) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) {
                    Toast.makeText(MainActivity.this, "无法下载该文件",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    /** Hide app-download / open-in-app prompts and, on feed pages, site chrome. */
    private void injectCleanup(WebView view) {
        String js = "(function(){"
            + "if(window.__ttShell)return;window.__ttShell=1;"
            + "var css=document.createElement('style');"
            + "css.textContent="
            + "'html,body{background:#000!important;margin:0!important;}'"
            + "+'body{overflow-x:hidden!important;}'"
            // Feed pages: full-screen video, hide top bar and left sidebar.
            + "+'body.tt-feed header,body.tt-feed [data-e2e=\"top-nav\"],'"
            + "+'body.tt-feed aside,body.tt-feed [data-e2e=\"side-nav\"],'"
            + "+'body.tt-feed [class*=\"DivSideNav\"],body.tt-feed [class*=\"DivHeader\"]'"
            + "+'{display:none!important;}'"
            + "+'body.tt-feed main,body.tt-feed [class*=\"DivMainContainer\"]'"
            + "+'{width:100vw!important;max-width:100vw!important;margin:0!important;padding:0!important;}'"
            + "+'video{max-height:100dvh!important;}'"
            // App download banners / QR prompts anywhere.
            + "+'a[href*=\"apps.apple.com\"],a[href*=\"play.google.com\"],'"
            + "+'[data-e2e*=\"download\"],[data-e2e*=\"open-app\"],'"
            + "+'[class*=\"DownloadApp\"],[class*=\"download-app\"],'"
            + "+'[class*=\"AppDownload\"],[class*=\"QRCode\"]{display:none!important;}';"
            + "document.head.appendChild(css);"
            + "var bad=['open app','get the app','download app','open tiktok',"
            + "'打开应用','获取应用','下载应用','在应用中打开','打开 tiktok','立即下载'];"
            + "function clean(){"
            + "var p=location.pathname;"
            + "var feed=(p==='/'||p.indexOf('/foryou')===0||p.indexOf('/following')===0"
            + "||p.indexOf('/live')===0||p.indexOf('/video/')>0);"
            + "document.body&&document.body.classList.toggle('tt-feed',feed);"
            + "document.querySelectorAll('a,button,div[role=\"button\"]').forEach(function(el){"
            + "var t=(el.innerText||'').trim().toLowerCase();"
            + "if(t&&t.length<40&&bad.some(function(b){return t.indexOf(b)>=0;})){"
            + "var box=el.closest('div');"
            + "el.style.display='none';"
            + "if(box&&box.innerText&&box.innerText.trim().length<80)box.style.display='none';"
            + "}});}"
            + "clean();"
            + "new MutationObserver(function(){clean();})"
            + ".observe(document.documentElement,{childList:true,subtree:true});"
            + "setInterval(clean,1500);"
            + "})();";
        view.evaluateJavascript(js, null);
    }

    private void goBackOrHome() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else if (!HOME_URL.equals(webView.getUrl())) {
            webView.loadUrl(HOME_URL);
        } else {
            Toast.makeText(this, "已经在首页了，长按左上角 ‹ 打开菜单", Toast.LENGTH_SHORT).show();
        }
    }

    private void showMenu() {
        String[] items = {"首页推荐", "搜索", "登录", "刷新", "复制当前链接", "分享当前链接", "静音/取消静音", "清除登录状态"};
        new AlertDialog.Builder(this)
                .setTitle("TikTok 壳")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                    switch (which) {
                        case 0: webView.loadUrl(HOME_URL); break;
                        case 1: webView.loadUrl("https://www.tiktok.com/search"); break;
                        case 2: webView.loadUrl("https://www.tiktok.com/login"); break;
                        case 3: webView.reload(); break;
                        case 4: {
                            ClipboardManager cm = (ClipboardManager)
                                    getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) {
                                cm.setPrimaryClip(ClipData.newPlainText(
                                        "TikTok", webView.getUrl()));
                                Toast.makeText(MainActivity.this, "链接已复制",
                                        Toast.LENGTH_SHORT).show();
                            }
                            break;
                        }
                        case 5: {
                            Intent share = new Intent(Intent.ACTION_SEND);
                            share.setType("text/plain");
                            share.putExtra(Intent.EXTRA_TEXT, webView.getUrl());
                            startActivity(Intent.createChooser(share, "分享链接"));
                            break;
                        }
                        case 6:
                            webView.evaluateJavascript(
                                    "document.querySelectorAll('video').forEach(function(v){"
                                    + "v.muted=!v.muted;});", null);
                            break;
                        case 7:
                            CookieManager.getInstance().removeAllCookies(null);
                            CookieManager.getInstance().flush();
                            WebStorage.getInstance().deleteAllData();
                            webView.clearCache(true);
                            webView.loadUrl(HOME_URL);
                            Toast.makeText(MainActivity.this, "已清除登录状态",
                                    Toast.LENGTH_SHORT).show();
                            break;
                    }
                    }
                })
                .show();
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastBackAt < 2000) {
            super.onBackPressed();
        } else {
            lastBackAt = now;
            Toast.makeText(this, "再按一次返回退出", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1001 && filePathCallback != null) {
            filePathCallback.onReceiveValue(
                    WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            filePathCallback = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1002 && pendingPermission != null) {
            boolean ok = grantResults.length > 0;
            for (int r : grantResults) ok = ok && r == PackageManager.PERMISSION_GRANTED;
            if (ok) pendingPermission.grant(pendingPermission.getResources());
            else pendingPermission.deny();
            pendingPermission = null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        webView.saveState(outState);
    }

    @Override
    protected void onPause() {
        super.onPause();
        webView.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        webView.onResume();
        hideSystemUi();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}
