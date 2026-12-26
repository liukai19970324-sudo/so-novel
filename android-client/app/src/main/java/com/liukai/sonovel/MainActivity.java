package com.liukai.sonovel;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebChromeClient.FileChooserParams;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * So Novel Android client.
 *
 * The So Novel backend is a Java 21 / Jetty / Javet-V8 application, so it cannot be
 * embedded in a normal Android APK. This client is a native Android shell for the
 * backend's Web UI: it remembers the server address, opens the full Web UI in a
 * WebView, and hands book downloads to Android's DownloadManager.
 */
public class MainActivity extends Activity {
    private static final String PREFS = "so_novel_client";
    private static final String KEY_SERVER = "server_url";
    private static final int REQUEST_FILE = 41;
    private static final int REQUEST_STORAGE = 42;
    private static final String DOWNLOAD_SUBDIR = "SoNovel";

    private static final int COLOR_PRIMARY = Color.parseColor("#5d5d81");
    private static final int COLOR_BG = Color.parseColor("#f4f4f8");
    private static final int COLOR_TEXT = Color.parseColor("#24243a");
    private static final int COLOR_MUTED = Color.parseColor("#747486");

    private SharedPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private WebView webView;
    private ProgressBar progressBar;
    private String serverUrl = "";
    private boolean showingWeb = false;
    private boolean connecting = false;
    private int setupToken = 0;

    private ValueCallback<Uri[]> filePathCallback;
    private PendingDownload pendingDownload;

    private static class PendingDownload {
        final String url;
        final String userAgent;
        final String contentDisposition;
        final String mimeType;

        PendingDownload(String url, String userAgent, String contentDisposition, String mimeType) {
            this.url = url;
            this.userAgent = userAgent;
            this.contentDisposition = contentDisposition;
            this.mimeType = mimeType;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(COLOR_PRIMARY);
            getWindow().setNavigationBarColor(Color.WHITE);
        }
        String saved = prefs.getString(KEY_SERVER, "");
        if (TextUtils.isEmpty(saved)) {
            showSetup("");
        } else {
            showWeb(saved);
        }
    }

    // ---------------------------------------------------------------------
    // Server setup screen
    // ---------------------------------------------------------------------

    private void showSetup(String initialError) {
        showingWeb = false;
        connecting = false;
        setupToken++;
        destroyWebView();

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(COLOR_BG);
        scroll.setFillViewport(true);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(38), dp(24), dp(28));

        TextView logo = new TextView(this);
        logo.setText("SO NOVEL");
        logo.setTextColor(COLOR_PRIMARY);
        logo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        logo.setTypeface(Typeface.create("serif", Typeface.BOLD));
        logo.setLetterSpacing(0.08f);
        content.addView(logo);

        TextView subtitle = new TextView(this);
        subtitle.setText("安卓客户端 · 连接你的 So Novel 服务");
        subtitle.setTextColor(COLOR_TEXT);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        subtitle.setPadding(0, dp(4), 0, dp(20));
        content.addView(subtitle);

        TextView desc = new TextView(this);
        desc.setText("So Novel 的下载引擎运行在 Java 后端。先在电脑或 NAS 上启动 Web 服务，再在下面填写它的地址。手机和电脑需要在同一个局域网。");
        desc.setTextColor(COLOR_MUTED);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        desc.setLineSpacing(dp(3), 1f);
        content.addView(desc);

        TextView label = new TextView(this);
        label.setText("服务器地址");
        label.setTextColor(COLOR_TEXT);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setPadding(0, dp(24), 0, dp(6));
        content.addView(label);

        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("http://192.168.1.100:7765");
        input.setText(prefs.getString(KEY_SERVER, ""));
        input.setSelectAllOnFocus(false);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        input.setTextColor(COLOR_TEXT);
        input.setHintTextColor(Color.parseColor("#9a9aaa"));
        input.setBackgroundColor(Color.WHITE);
        input.setPadding(dp(14), dp(14), dp(14), dp(14));
        content.addView(input);

        final TextView status = new TextView(this);
        status.setText(initialError);
        status.setTextColor(Color.parseColor("#c0392b"));
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        status.setPadding(0, dp(10), 0, dp(4));
        content.addView(status);

        final Button connect = new Button(this);
        connect.setText("连接并保存");
        connect.setAllCaps(false);
        connect.setTextColor(Color.WHITE);
        connect.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        connect.setBackgroundColor(COLOR_PRIMARY);
        connect.setPadding(dp(18), dp(12), dp(18), dp(12));
        content.addView(connect);

        connect.setOnClickListener(v -> attemptConnect(input.getText().toString(), status, connect));

        final String saved = prefs.getString(KEY_SERVER, "");
        if (!TextUtils.isEmpty(saved)) {
            TextView back = new TextView(this);
            back.setText("← 返回已保存的服务：" + saved);
            back.setTextColor(COLOR_PRIMARY);
            back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            back.setPadding(0, dp(16), 0, 0);
            back.setOnClickListener(v -> showWeb(saved));
            content.addView(back);
        }

        TextView helpTitle = new TextView(this);
        helpTitle.setText("电脑上怎么启动服务？");
        helpTitle.setTextColor(COLOR_TEXT);
        helpTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        helpTitle.setTypeface(Typeface.DEFAULT_BOLD);
        helpTitle.setPadding(0, dp(30), 0, dp(6));
        content.addView(helpTitle);

        TextView help = new TextView(this);
        help.setText("1. 下载 So Novel 服务端（freeok/so-novel 的 Release）并解压\n"
                + "2. 用记事本打开 config.ini，找到 [web]\n"
                + "3. 把 enabled = 0 改成 enabled = 1，保存\n"
                + "4. 运行 sonovel.exe，浏览器打开 http://电脑IP:7765 能看到页面即可\n"
                + "5. 电脑执行 ipconfig 查看 IPv4 地址；手机填 http://电脑IP:7765\n\n"
                + "Docker 用户：\n"
                + "docker run -d --name sonovel -p 7765:7765 \\\n"
                + "  -e JAVA_OPTS='-Dmode=web' ghcr.io/freeok/sonovel:latest\n\n"
                + "提示：Windows 防火墙可能拦截 7765 端口，需要允许局域网访问。\n"
                + "本客户端只负责界面和文件下载，搜索、解析、导出由你的 So Novel 服务完成。");
        help.setTextColor(COLOR_MUTED);
        help.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        help.setLineSpacing(dp(4), 1f);
        help.setTextIsSelectable(true);
        content.addView(help);

        scroll.addView(content);
        setContentView(scroll);
    }

    private void attemptConnect(String raw, TextView status, Button connect) {
        if (connecting) {
            return;
        }
        final String normalized = normalizeServer(raw);
        if (normalized == null) {
            status.setTextColor(Color.parseColor("#c0392b"));
            status.setText("地址格式不对，示例：http://192.168.1.100:7765");
            return;
        }
        connecting = true;
        final int token = setupToken;
        connect.setEnabled(false);
        status.setTextColor(COLOR_MUTED);
        status.setText("正在连接 " + normalized + " …");

        executor.execute(() -> {
            String error = null;
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(normalized + "/config").openConnection();
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(8000);
                connection.setRequestMethod("GET");
                connection.setRequestProperty("User-Agent", "SoNovelAndroidClient/1.0");
                int code = connection.getResponseCode();
                if (code < 200 || code >= 400) {
                    error = "服务器返回 HTTP " + code;
                } else {
                    drain(connection.getInputStream());
                }
            } catch (Exception e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }

            final String finalError = error;
            runOnUiThread(() -> {
                if (token != setupToken) {
                    return;
                }
                connecting = false;
                connect.setEnabled(true);
                if (finalError == null) {
                    prefs.edit().putString(KEY_SERVER, normalized).apply();
                    showWeb(normalized);
                } else {
                    status.setTextColor(Color.parseColor("#c0392b"));
                    status.setText("连接失败：" + finalError
                            + "\n请确认服务已启动、端口正确，并且手机和电脑在同一局域网。");
                }
            });
        });
    }

    private void drain(InputStream in) throws IOException {
        if (in == null) {
            return;
        }
        byte[] buffer = new byte[2048];
        try {
            while (in.read(buffer) != -1) {
                // discard
            }
        } finally {
            in.close();
        }
    }

    private String normalizeServer(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty() || value.contains(" ")) {
            return null;
        }
        if (!value.toLowerCase(Locale.ROOT).startsWith("http://")
                && !value.toLowerCase(Locale.ROOT).startsWith("https://")) {
            value = "http://" + value;
        }
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        try {
            URL url = new URL(value);
            if (TextUtils.isEmpty(url.getHost()) || url.getPath().length() > 1) {
                return null;
            }
            return value;
        } catch (Exception e) {
            return null;
        }
    }

    // ---------------------------------------------------------------------
    // WebView screen
    // ---------------------------------------------------------------------

    private void showWeb(String base) {
        showingWeb = true;
        setupToken++;
        destroyWebView();
        serverUrl = base;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(COLOR_BG);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(COLOR_PRIMARY);
        header.setPadding(dp(16), dp(6), dp(6), dp(6));

        TextView title = new TextView(this);
        title.setText("SO NOVEL");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        title.setTypeface(Typeface.create("serif", Typeface.BOLD));
        title.setLetterSpacing(0.08f);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(title);

        TextView menuButton = new TextView(this);
        menuButton.setText("⋯");
        menuButton.setTextColor(Color.WHITE);
        menuButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        menuButton.setPadding(dp(14), dp(2), dp(14), dp(6));
        menuButton.setOnClickListener(this::showMenu);
        header.addView(menuButton);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(COLOR_PRIMARY));
        progressBar.setBackgroundColor(Color.parseColor("#e3e3ee"));
        progressBar.setVisibility(View.GONE);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.WHITE);
        configureWebView(webView);

        root.addView(header);
        root.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));
        root.addView(webView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        webView.loadUrl(serverUrl + "/");
    }

    private void configureWebView(WebView view) {
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccess(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        settings.setUserAgentString(settings.getUserAgentString() + " SoNovelAndroidClient/1.0");

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(view, true);

        view.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                return handleUri(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return handleUri(Uri.parse(url));
            }

            @Override
            public void onPageStarted(WebView v, String url, android.graphics.Bitmap favicon) {
                if (progressBar != null) {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(0);
                }
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (progressBar != null) {
                    progressBar.setVisibility(View.GONE);
                }
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    String message = error.getDescription() == null
                            ? "加载失败" : error.getDescription().toString();
                    v.post(() -> {
                        if (showingWeb) {
                            showSetup("无法打开 " + serverUrl + "：" + message);
                        }
                    });
                }
            }

            @Override
            public void onReceivedSslError(WebView v, SslErrorHandler handler, SslError error) {
                handler.cancel();
                Toast.makeText(MainActivity.this,
                        "HTTPS 证书校验失败，已停止加载", Toast.LENGTH_LONG).show();
            }
        });

        view.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int newProgress) {
                if (progressBar != null) {
                    progressBar.setProgress(newProgress);
                    if (newProgress >= 100) {
                        progressBar.setVisibility(View.GONE);
                    }
                }
            }

            @Override
            public boolean onShowFileChooser(WebView v,
                                             ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (filePathCallback != null) {
                    filePathCallback.onReceiveValue(null);
                }
                filePathCallback = callback;
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                try {
                    startActivityForResult(Intent.createChooser(intent, "选择文件"), REQUEST_FILE);
                } catch (Exception e) {
                    filePathCallback = null;
                    callback.onReceiveValue(null);
                    Toast.makeText(MainActivity.this, "无法打开文件选择器", Toast.LENGTH_SHORT).show();
                }
                return true;
            }
        });

        view.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent,
                                        String contentDisposition, String mimetype,
                                        long contentLength) {
                PendingDownload download = new PendingDownload(
                        url, userAgent, contentDisposition, mimetype);
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                        && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
                    pendingDownload = download;
                    requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                            REQUEST_STORAGE);
                    return;
                }
                startDownload(download);
            }
        });
    }

    private boolean handleUri(Uri uri) {
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            } catch (Exception e) {
                Toast.makeText(this, "无法打开该链接", Toast.LENGTH_SHORT).show();
            }
            return true;
        }
        String host = uri.getHost();
        String serverHost = Uri.parse(serverUrl).getHost();
        if (host != null && host.equalsIgnoreCase(serverHost)) {
            return false;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (Exception e) {
            Toast.makeText(this, "无法打开该链接", Toast.LENGTH_SHORT).show();
        }
        return true;
    }

    private void showMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add("刷新页面");
        popup.getMenu().add("在浏览器中打开");
        popup.getMenu().add("切换服务器");
        popup.getMenu().add("使用说明");
        popup.setOnMenuItemClickListener(item -> {
            String title = item.getTitle().toString();
            if ("刷新页面".equals(title)) {
                if (webView != null) {
                    webView.reload();
                }
            } else if ("在浏览器中打开".equals(title)) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(serverUrl + "/")));
                } catch (Exception e) {
                    Toast.makeText(this, "没有可用的浏览器", Toast.LENGTH_SHORT).show();
                }
            } else if ("切换服务器".equals(title)) {
                showSetup("");
            } else if ("使用说明".equals(title)) {
                new AlertDialog.Builder(this)
                        .setTitle("So Novel 安卓客户端")
                        .setMessage("先在电脑上启动 So Novel Web 服务，手机连接同一个 Wi-Fi 后填写服务器地址。\n\n"
                                + "菜单说明：\n· 刷新页面：重新加载当前 Web 界面\n· 在浏览器中打开：用系统浏览器打开同一个地址\n· 切换服务器：换一个服务器地址\n\n"
                                + "下载的书会保存到手机「下载/SoNovel」文件夹。")
                        .setPositiveButton("知道了", null)
                        .show();
            }
            return true;
        });
        popup.show();
    }

    // ---------------------------------------------------------------------
    // Downloads
    // ---------------------------------------------------------------------

    private void startDownload(PendingDownload download) {
        try {
            Uri uri = Uri.parse(download.url);
            String fileName = null;
            try {
                fileName = uri.getQueryParameter("filename");
            } catch (Exception ignored) {
            }
            if (TextUtils.isEmpty(fileName)) {
                fileName = URLUtil.guessFileName(
                        download.url, download.contentDisposition, download.mimeType);
            }
            if (TextUtils.isEmpty(fileName)) {
                fileName = "sonovel_" + System.currentTimeMillis();
            }
            fileName = fileName.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_");
            if (fileName.trim().isEmpty()) {
                fileName = "sonovel_" + System.currentTimeMillis();
            }

            DownloadManager.Request request = new DownloadManager.Request(uri);
            request.setMimeType(TextUtils.isEmpty(download.mimeType)
                    ? "application/octet-stream" : download.mimeType);
            request.setTitle(fileName);
            request.setDescription("So Novel 下载");
            request.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                    DOWNLOAD_SUBDIR + "/" + fileName);
            if (!TextUtils.isEmpty(download.userAgent)) {
                request.addRequestHeader("User-Agent", download.userAgent);
            }
            request.setAllowedOverMetered(true);
            request.setAllowedOverRoaming(true);

            DownloadManager manager = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (manager == null) {
                Toast.makeText(this, "系统下载服务不可用", Toast.LENGTH_LONG).show();
                return;
            }
            manager.enqueue(request);
            Toast.makeText(this,
                    "开始下载：" + fileName + "\n保存到 下载/" + DOWNLOAD_SUBDIR,
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            Toast.makeText(this, "下载失败：" + message, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_STORAGE) {
            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED
                    && pendingDownload != null) {
                PendingDownload download = pendingDownload;
                pendingDownload = null;
                startDownload(download);
            } else {
                pendingDownload = null;
                Toast.makeText(this, "没有存储权限，无法保存书籍", Toast.LENGTH_LONG).show();
            }
        }
    }

    // ---------------------------------------------------------------------
    // File chooser / lifecycle
    // ---------------------------------------------------------------------

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_FILE) {
            if (filePathCallback != null) {
                Uri[] result = null;
                if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                    result = new Uri[]{data.getData()};
                }
                filePathCallback.onReceiveValue(result);
                filePathCallback = null;
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (showingWeb && webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        destroyWebView();
        executor.shutdownNow();
        super.onDestroy();
    }

    private void destroyWebView() {
        if (webView != null) {
            try {
                if (webView.getParent() instanceof ViewGroup) {
                    ((ViewGroup) webView.getParent()).removeView(webView);
                }
                webView.stopLoading();
                webView.setWebChromeClient(null);
                webView.setWebViewClient(null);
                webView.destroy();
            } catch (Exception ignored) {
            }
            webView = null;
        }
        progressBar = null;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
