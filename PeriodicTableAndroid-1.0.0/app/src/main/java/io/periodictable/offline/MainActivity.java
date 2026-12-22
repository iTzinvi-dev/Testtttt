package io.periodictable.offline;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.WindowInsets;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLConnection;

public class MainActivity extends Activity {
    private static final String ASSET_ROOT = "site/";
    private static final String HOME_URL = "file:///android_asset/site/index.html";
    private WebView webView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window window = getWindow();
        window.setStatusBarColor(Color.rgb(0, 120, 215));
        window.setNavigationBarColor(Color.rgb(0, 60, 108));
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(0, 60, 108));
        root.setSystemUiVisibility(0);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                view.setPadding(0, bars.top, 0, bars.bottom);
                return insets;
            }
            view.setPadding(0, insets.getSystemWindowInsetTop(), 0,
                    insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(0, 60, 108));
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleNavigation(view, request.getUrl());
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleNavigation(view, Uri.parse(url));
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view,
                                                               WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (!isSiteHost(uri.getHost())) {
                    return null;
                }
                return localAssetResponse(uri.getPath());
            }

            private boolean handleNavigation(WebView view, Uri uri) {
                String scheme = uri.getScheme();
                if (scheme == null || "file".equalsIgnoreCase(scheme)
                        || "data".equalsIgnoreCase(scheme) || "about".equalsIgnoreCase(scheme)) {
                    return false;
                }
                if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                    return true;
                }
                if (!isSiteHost(uri.getHost())) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (ActivityNotFoundException ignored) {
                        // No external browser can handle this link.
                    }
                    return true;
                }

                String path = safeAssetPath(uri.getPath());
                if (path == null) {
                    return true;
                }
                if (path.isEmpty()) {
                    path = "index.html";
                } else if (!path.contains(".")) {
                    path += ".html";
                }
                if (!assetExists(path)) {
                    return true;
                }

                Uri.Builder localUrl = Uri.parse("file:///android_asset/" + ASSET_ROOT + path)
                        .buildUpon();
                if (uri.getEncodedQuery() != null) {
                    localUrl.encodedQuery(uri.getEncodedQuery());
                }
                if (uri.getEncodedFragment() != null) {
                    localUrl.encodedFragment(uri.getEncodedFragment());
                }
                view.loadUrl(localUrl.build().toString());
                return true;
            }

            private WebResourceResponse localAssetResponse(String urlPath) {
                String path = safeAssetPath(urlPath);
                if (path == null || path.isEmpty()) {
                    return null;
                }
                try {
                    InputStream stream = getAssets().open(ASSET_ROOT + path);
                    String mimeType = URLConnection.guessContentTypeFromName(path);
                    if (mimeType == null) {
                        mimeType = mimeTypeFor(path);
                    }
                    return new WebResourceResponse(mimeType, "UTF-8", stream);
                } catch (IOException ignored) {
                    return null;
                }
            }
        });

        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        boolean restored = savedInstanceState != null
            && webView.restoreState(savedInstanceState) != null;
        if (!restored) {
            webView.loadUrl(HOME_URL);
        }
    }

    private boolean isSiteHost(String host) {
        return host != null && ("periodic-table.io".equalsIgnoreCase(host)
                || host.toLowerCase().endsWith(".periodic-table.io"));
    }

    private String safeAssetPath(String path) {
        if (path == null) {
            return null;
        }
        String normalized = path.startsWith("/") ? path.substring(1) : path;
        if (normalized.contains("\\")) {
            return null;
        }
        for (String segment : normalized.split("/")) {
            if ("..".equals(segment) || ".".equals(segment)) {
                return null;
            }
        }
        return normalized;
    }

    private boolean assetExists(String path) {
        try (InputStream ignored = getAssets().open(ASSET_ROOT + path)) {
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    private String mimeTypeFor(String path) {
        String lowerPath = path.toLowerCase();
        if (lowerPath.endsWith(".js")) return "application/javascript";
        if (lowerPath.endsWith(".css")) return "text/css";
        if (lowerPath.endsWith(".svg")) return "image/svg+xml";
        if (lowerPath.endsWith(".woff2")) return "font/woff2";
        if (lowerPath.endsWith(".json")) return "application/json";
        if (lowerPath.endsWith(".html")) return "text/html";
        return "application/octet-stream";
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) {
            webView.saveState(outState);
        }
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
