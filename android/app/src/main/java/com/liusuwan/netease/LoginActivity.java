package com.liusuwan.netease;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ProgressBar;
import android.widget.Toast;

public class LoginActivity extends Activity {
    public static final String EXTRA_COOKIE = "com.liusuwan.netease.COOKIE";
    private static final String LOGIN_URL = "https://music.163.com/#/login";
    private static final String MUSIC_URL = "https://music.163.com/";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WebView webView;
    private ProgressBar progressBar;
    private boolean completed;

    private final Runnable loginChecker = new Runnable() {
        @Override
        public void run() {
            if (!completed && !checkLoginCookie()) {
                handler.postDelayed(this, 1000);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(Appearance.isDark(this, getSharedPreferences("settings", MODE_PRIVATE))
                ? R.style.AppTheme_Dark : R.style.AppTheme);
        super.onCreate(savedInstanceState);
        setTitle("网易云账号登录");
        setContentView(R.layout.activity_login);
        progressBar = (ProgressBar) findViewById(R.id.login_progress);
        webView = (WebView) findViewById(R.id.login_webview);
        findViewById(R.id.login_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSaveFormData(false);
        if (Build.VERSION.SDK_INT >= 21) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        }

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                checkLoginCookie();
            }
        });
        webView.loadUrl(LOGIN_URL);
        handler.postDelayed(loginChecker, 1000);
    }

    private boolean checkLoginCookie() {
        if (completed) {
            return true;
        }
        String cookie = LoginCookie.extractMusicU(
                CookieManager.getInstance().getCookie(MUSIC_URL));
        if (cookie.length() == 0) {
            return false;
        }
        completed = true;
        handler.removeCallbacks(loginChecker);
        Intent result = new Intent();
        result.putExtra(EXTRA_COOKIE, cookie);
        setResult(RESULT_OK, result);
        Toast.makeText(this, "登录成功", Toast.LENGTH_SHORT).show();
        finish();
        return true;
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        completed = true;
        handler.removeCallbacks(loginChecker);
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
