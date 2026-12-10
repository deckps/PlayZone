
package com.playzone.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.JavascriptInterface;

import org.json.JSONObject;
import org.json.JSONArray;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;
import java.net.URL;
import java.net.HttpURLConnection;
import java.net.Socket;
import java.net.InetSocketAddress;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.math.BigInteger;

public class MainActivity extends Activity {

    private WebView webView;
    private volatile String consoleIp = "";
    private static final int RPI_PORT = 8080;
    private static final int ORIGINAL_RPI_PORT = 12801;
    private volatile int connectedPort = 0;
 
    private final java.util.concurrent.ScheduledExecutorService decksHeartbeat =
        java.util.concurrent.Executors.newSingleThreadScheduledExecutor();

    private void sendDecksHeartbeat() {
        String host = consoleIp;
        if (host.isEmpty() || connectedPort != RPI_PORT) return;
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("http", host, RPI_PORT, "/decks/heartbeat").openConnection();
            c.setConnectTimeout(1500);
            c.setReadTimeout(1500);
            c.setRequestMethod("GET");
            c.getResponseCode();
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.disconnect();
        }
    }

    @Override
    protected void onDestroy() {
        decksHeartbeat.shutdownNow();
        homebrewInstall.close();
        super.onDestroy();
    }


    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        decksHeartbeat.scheduleWithFixedDelay(this::sendDecksHeartbeat, 0, 5, java.util.concurrent.TimeUnit.SECONDS);

        getWindow().setStatusBarColor(
            Color.parseColor("#101010")
        );

        getWindow().setNavigationBarColor(
            Color.parseColor("#101010")
        );

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);

        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        // Allow Decks' local ambient soundtrack to start without a tap.
        webView.getSettings().setMediaPlaybackRequiresUserGesture(false);

        webView.setWebChromeClient(
            new WebChromeClient() {
                @Override public boolean onJsConfirm(WebView view,String url,String message,android.webkit.JsResult result){
                    new android.app.AlertDialog.Builder(MainActivity.this,R.style.DecksAlertTheme)
                        .setTitle("Decks").setMessage(message)
                        .setPositiveButton("Confirmar",(d,w)->result.confirm())
                        .setNegativeButton("Cancelar",(d,w)->result.cancel())
                        .setOnCancelListener(d->result.cancel()).show();return true;
                }
                @Override public boolean onJsAlert(WebView view,String url,String message,android.webkit.JsResult result){
                    new android.app.AlertDialog.Builder(MainActivity.this,R.style.DecksAlertTheme)
                        .setTitle("Decks").setMessage(message).setPositiveButton("OK",(d,w)->result.confirm())
                        .setOnCancelListener(d->result.confirm()).show();return true;
                }
            }
        );

        webView.setWebViewClient(new WebViewClient() {

            @Override
            public boolean shouldOverrideUrlLoading(
                WebView view, String url
            ) {
                return true;
            }
        });

        webView.addJavascriptInterface(
            new ConsoleBridge(), "PlayZone"
        );

        setContentView(webView);

        webView.loadUrl(
            "file:///android_asset/index.html"
        );
    }

    @Override
    public void onBackPressed() {
        if (webView == null) {
            super.onBackPressed();
            return;
        }
        webView.evaluateJavascript(
            "typeof window.dkHandleAndroidBack === 'function' && window.dkHandleAndroidBack()",
            handled -> {
                if (!"true".equals(handled) && !isFinishing()) {
                    MainActivity.super.onBackPressed();
                }
            }
        );
    }

    private boolean isAdvertisingHost(String url) {
        String host = android.net.Uri.parse(url).getHost();
        if (host == null) return false;
        host = host.toLowerCase(java.util.Locale.ROOT);
        String[] domains = {"doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adnxs.com", "adform.net", "popads.net", "popcash.net", "propellerads.com",
            "adsterra.com", "exoclick.com", "trafficjunky.net", "adservice.google.com", "adservice.google.com.br", "adroll.com", "adsrvr.org", "criteo.com", "criteo.net", "taboola.com", "outbrain.com", "rubiconproject.com", "pubmatic.com", "openx.net", "smartadserver.com", "hilltopads.net", "onclickads.net", "ad-maven.com", "ad-maven.net", "monetag.com", "adnxs-simple.com", "adservice.google.co.uk", "amazon-adsystem.com", "adcolony.com", "admarvel.com", "adzerk.net", "adkernel.com", "adnium.com", "adpushup.com", "adclick.g.doubleclick.net", "adtrafficquality.google", "pushground.com", "push.house", "richpush.com", "rollerads.com", "evadav.com", "clickadu.com", "adcash.com", "popunder.net", "popmyads.com", "realsrv.com", "juicyads.com", "trafficstars.com", "bidvertiser.com", "mgid.com", "revcontent.com", "infolinks.com", "adblade.com", "adskeeper.com", "admixer.net", "yieldmo.com", "adthrive.com", "xtake.space"};
        for (String domain : domains) {
            if (host.equals(domain) || host.endsWith("." + domain)) return true;
        }
        return false;
    }

    private void browserTest() {
        android.widget.EditText address = new android.widget.EditText(this);
        address.setSingleLine(true);
        address.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
        address.setHint("https://...");
        new android.app.AlertDialog.Builder(this).setTitle("Teste de hospedagem autorizada")
            .setView(address).setNegativeButton("Cancelar", null)
            .setPositiveButton("Abrir", (d,w) -> {
                android.net.Uri uri = android.net.Uri.parse(address.getText().toString().trim());
                if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null) return;
                openHostingBrowser(uri);
            }).show();
    }

    private int browserDp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private android.graphics.drawable.GradientDrawable browserShape(String top,String bottom,String stroke,int radius) {
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{Color.parseColor(top),Color.parseColor(bottom)});
        shape.setCornerRadius(browserDp(radius)); shape.setStroke(browserDp(1),Color.parseColor(stroke)); return shape;
    }
    private void styleBrowserButton(android.widget.Button button,String label,boolean purple) {
        button.setText(label); button.setAllCaps(false); button.setTextColor(Color.WHITE); button.setTextSize(14);
        button.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);
        button.setMinHeight(0); button.setMinimumHeight(0); button.setMinWidth(0); button.setMinimumWidth(0);
        button.setPadding(browserDp(6),0,browserDp(6),0);
        button.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),browserShape(purple?"#5f5f5f":"#3d3d3d",purple?"#2a2a2a":"#1f1f1f",purple?"#868686":"#5a5a5a",12),null));
        button.setElevation(browserDp(3));
        button.setEnabled(true); button.setClickable(true); button.setFocusable(true);
    }

    private String browserHostKey(String url) {
        if (url == null) return "";
        String host = android.net.Uri.parse(url).getHost();
        return host == null ? "" : host.toLowerCase(java.util.Locale.ROOT).replaceFirst("^www\\.", "");
    }

    // The wide mode changes presentation only, never browser identity or verification.
    private void applyBrowserPresentation(WebView browser) {
        int width = browser.getWidth();
        if (width <= 0) width = getResources().getDisplayMetrics().widthPixels - browserDp(20);
        float cssWidth = width / getResources().getDisplayMetrics().density;
        String scale = String.format(java.util.Locale.ROOT, "%.4f", Math.min(1.0f, cssWidth / 980.0f));
        String script = "(function(){try{var m=document.querySelector('meta[name=viewport]');" +
            "if(!m){m=document.createElement('meta');m.name='viewport';(document.head||document.documentElement).appendChild(m);}" +
            "m.content='width=980, initial-scale=" + scale + "';}catch(e){}})();";
        browser.evaluateJavascript(script, null);
    }

    private boolean isExternalDeliveryName(String host) {
        if (host == null || host.length() > 253) return false;
        String h = host.toLowerCase(java.util.Locale.ROOT);
        if (!h.matches("(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z][a-z0-9-]{1,62}")) return false;
        return !h.endsWith(".local") && !h.endsWith(".localhost") && !h.endsWith(".internal")
            && !h.endsWith(".lan") && !h.endsWith(".home") && !h.endsWith(".onion")
            && !h.endsWith(".test") && !h.endsWith(".invalid") && !h.endsWith(".example")
            && !h.endsWith(".arpa");
    }

    // This is a local DNS safety check, not proof of ownership or the remote console's DNS result.
    private boolean resolvesToPublicAddresses(String host) throws java.net.UnknownHostException {
        java.net.InetAddress[] addresses = java.net.InetAddress.getAllByName(host);
        if (addresses.length == 0) return false;
        for (java.net.InetAddress address : addresses) {
            if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                    || address.isSiteLocalAddress() || address.isMulticastAddress()) return false;
            byte[] bytes = address.getAddress();
            int a = bytes[0] & 255, b = bytes[1] & 255;
            if (bytes.length == 4) {
                if (a == 0 || a == 10 || a == 127 || a >= 224
                    || (a == 100 && b >= 64 && b <= 127)
                    || (a == 169 && b == 254) || (a == 172 && b >= 16 && b <= 31)
                    || (a == 192 && (b == 168 || b == 0)) || (a == 198 && (b == 18 || b == 19))) return false;
            } else if (bytes.length != 16 || (a & 0xe0) != 0x20) return false;
        }
        return true;
    }

    private interface BrowserDownloadAction {
        void handle(WebView source, android.view.Window window, String url, String agent,
                    String disposition, String mime, long length);
    }

    private boolean openBrowserChild(android.os.Message resultMsg, BrowserDownloadAction action,
                                     android.app.Dialog[] activeChild) {
        if (isFinishing() || activeChild[0] != null || resultMsg == null
                || !(resultMsg.obj instanceof WebView.WebViewTransport)) return false;
        final android.app.Dialog childDialog = new android.app.Dialog(this, android.R.style.Theme_Material_NoActionBar);
        final WebView child = new WebView(this);
        final boolean[] childVisible = {false};
        final int pendingFlags = android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        child.getSettings().setJavaScriptEnabled(true);
        child.getSettings().setDomStorageEnabled(true);
        child.getSettings().setUseWideViewPort(true);
        child.getSettings().setLoadWithOverviewMode(true);
        child.getSettings().setAllowFileAccess(false);
        child.getSettings().setAllowContentAccess(false);
        child.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        child.getSettings().setSupportMultipleWindows(true);
        child.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
        if (android.os.Build.VERSION.SDK_INT >= 26) child.getSettings().setSafeBrowsingEnabled(true);

        android.widget.LinearLayout panel = new android.widget.LinearLayout(this);
        panel.setOrientation(android.widget.LinearLayout.VERTICAL);
        panel.setPadding(browserDp(10),browserDp(8),browserDp(10),browserDp(8));
        panel.setBackgroundColor(Color.parseColor("#090909"));
        android.widget.TextView label = new android.widget.TextView(this);
        label.setText("Nova janela"); label.setTextColor(Color.WHITE); label.setTextSize(16);
        label.setSingleLine(true); label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        panel.addView(label);
        // Secondary windows keep their own browser history and controls.
        final boolean[] wide = {true};
        android.widget.LinearLayout controls = new android.widget.LinearLayout(this);
        android.widget.Button back = new android.widget.Button(this);
        android.widget.Button refresh = new android.widget.Button(this);
        android.widget.Button mode = new android.widget.Button(this);
        android.widget.Button close = new android.widget.Button(this);
        styleBrowserButton(back,"‹ Voltar",false);
        styleBrowserButton(refresh,"↻ Atualizar",false);
        styleBrowserButton(mode,"Amplo",false);
        styleBrowserButton(close,"× Fechar",true);
        back.setContentDescription("Voltar na janela atual");
        refresh.setContentDescription("Recarregar a página atual");
        mode.setContentDescription("Alternar visualização ampla ou móvel");
        close.setContentDescription("Fechar janela e retornar ao navegador principal");
        android.widget.Button[] buttons = {back,refresh,mode,close};
        for (int i=0;i<buttons.length;i++) {
            android.widget.LinearLayout.LayoutParams p = new android.widget.LinearLayout.LayoutParams(0,browserDp(44),1);
            if (i<buttons.length-1) p.rightMargin=browserDp(4);
            controls.addView(buttons[i],p);
        }
        android.widget.LinearLayout.LayoutParams controlsParams = new android.widget.LinearLayout.LayoutParams(-1,-2);
        controlsParams.topMargin=browserDp(6);
        controlsParams.bottomMargin=browserDp(6);
        panel.addView(controls,controlsParams);
        final Runnable goBack = () -> {
            if (child.canGoBack()) {
                child.stopLoading();
                child.goBack();
            } else {
                childDialog.dismiss();
            }
        };
        back.setOnClickListener(v -> goBack.run());
        refresh.setOnClickListener(v -> child.reload());
        mode.setOnClickListener(v -> new android.app.AlertDialog.Builder(MainActivity.this)
            .setTitle("Visualização da página")
            .setMessage("Alternar a visualização recarrega a página atual.")
            .setNegativeButton("Cancelar",null)
            .setPositiveButton("Alternar",(d,w) -> {
                wide[0] = !wide[0];
                child.getSettings().setUseWideViewPort(wide[0]);
                child.getSettings().setLoadWithOverviewMode(wide[0]);
                child.setInitialScale(0);
                mode.setText(wide[0] ? "Amplo" : "Móvel");
                child.reload();
            }).show());
        childDialog.setOnKeyListener((d,key,event) -> {
            if (key != android.view.KeyEvent.KEYCODE_BACK) return false;
            if (event.getAction() == android.view.KeyEvent.ACTION_UP) goBack.run();
            return true;
        });
        panel.addView(child,new android.widget.LinearLayout.LayoutParams(-1,0,1));

        child.setWebViewClient(new WebViewClient() {
            // Block only known advertising destinations in the top-level window.
            // Do not filter subresources, verification challenges, or change cookies.
            private boolean blockNavigation(String url) {
                if (!"https".equalsIgnoreCase(android.net.Uri.parse(url).getScheme())) return true;
                if (isAdvertisingHost(url)) {
                    child.post(() -> {
                        if (activeChild[0] != childDialog || !childDialog.isShowing()) return;
                        android.widget.Toast.makeText(MainActivity.this,"Anúncio bloqueado. Voltando à origem.",android.widget.Toast.LENGTH_SHORT).show();
                        childDialog.dismiss();
                    });
                    return true;
                }
                return false;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest req) {
                return req.isForMainFrame() && blockNavigation(req.getUrl().toString());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,String url) {
                // Legacy callback cannot distinguish main-frame from subframe.
                return blockNavigation(url);
            }
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap favicon) {
                super.onPageStarted(v,url,favicon);
                if (isAdvertisingHost(url)) {
                    v.stopLoading();
                    blockNavigation(url);
                }
            }
            @Override public void onPageCommitVisible(WebView v,String url) {
                if (isAdvertisingHost(url)) {
                    blockNavigation(url);
                    return;
                }
                String host = android.net.Uri.parse(url).getHost();
                if (host == null || !"https".equalsIgnoreCase(android.net.Uri.parse(url).getScheme())) return;
                label.setText("Nova janela · " + host);
                if (!childVisible[0] && activeChild[0] == childDialog && childDialog.isShowing()) {
                    childVisible[0] = true;
                    android.view.Window childWindow = childDialog.getWindow();
                    childWindow.getDecorView().setAlpha(1f);
                    childWindow.clearFlags(pendingFlags);
                }
            }
            @Override public void onReceivedError(WebView v,android.webkit.WebResourceRequest req,android.webkit.WebResourceError error) {
                super.onReceivedError(v,req,error);
                if (req.isForMainFrame()) label.setText("Falha ao carregar a nova janela");
            }
        });
        child.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onCreateWindow(WebView v,boolean isDialog,boolean gesture,android.os.Message msg) {
                return false;
            }
            @Override public void onCloseWindow(WebView v) { childDialog.dismiss(); }
        });
        child.setDownloadListener((url,agent,disposition,mime,length) -> {
            if (activeChild[0] != childDialog || !childDialog.isShowing() || isAdvertisingHost(url)) return;
            childVisible[0] = true;
            childDialog.getWindow().getDecorView().setAlpha(1f);
            childDialog.getWindow().clearFlags(pendingFlags);
            action.handle(child,childDialog.getWindow(),url,agent,disposition,mime,length);
        });
        close.setOnClickListener(v -> childDialog.dismiss());
        childDialog.setContentView(panel);
        childDialog.setOnDismissListener(v -> {
            activeChild[0]=null;
            child.stopLoading();
            child.setDownloadListener(null);
            panel.removeView(child);
            child.destroy();
        });
        activeChild[0]=childDialog;
        // Keep the parent interactive until an actual HTTPS page has committed.
        // A popup that only redirects to an ad must not steal focus from the form.
        android.view.Window childWindow = childDialog.getWindow();
        childWindow.addFlags(pendingFlags);
        childWindow.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        childWindow.getDecorView().setAlpha(0f);
        childDialog.show();
        childWindow.setLayout(-1,-1);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if (activeChild[0] == childDialog && !childVisible[0]) childDialog.dismiss();
        }, 12000L);
        WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
        transport.setWebView(child);
        resultMsg.sendToTarget();
        return true;
    }

    // Back within the main browser must never dismiss the hosting dialog.
    private void goBackInHostingBrowser(WebView browser) {
        android.webkit.WebBackForwardList history = browser.copyBackForwardList();
        int current = history.getCurrentIndex();
        for (int index = current - 1; index >= 0; index--) {
            android.webkit.WebHistoryItem item = history.getItemAtIndex(index);
            String target = item == null ? null : item.getUrl();
            if (target == null) continue;
            android.net.Uri previous = android.net.Uri.parse(target);
            if (!"https".equalsIgnoreCase(previous.getScheme()) || previous.getHost()==null || isAdvertisingHost(target)) continue;
            browser.stopLoading();
            browser.goBackOrForward(index - current);
            return;
        }
        android.widget.Toast.makeText(this,"Você já está na primeira página. Use Fechar para sair.",android.widget.Toast.LENGTH_SHORT).show();
    }

    private void openHostingBrowser(android.net.Uri uri) {
        openHostingBrowser(uri, false);
    }

    // Browser navigation accepts ordinary public HTTPS addresses in any path/query format.
    // Opening a page does not grant permission to send a download to the console.
    private android.net.Uri hostingTestPage(String raw) {
        try {
            String input = raw == null ? "" : raw.trim();
            if (input.isEmpty()) return null;
            if (!input.matches("(?i)^[a-z][a-z0-9+.-]*:.*")) input = "https://" + input;
            java.net.URI page = new java.net.URI(input.replace(" ", "%20"));
            String host = page.getHost();
            if (!"https".equalsIgnoreCase(page.getScheme()) || host == null
                    || page.getUserInfo() != null || (page.getPort() != -1 && page.getPort() != 443)
                    || !isExternalDeliveryName(host) || isAdvertisingHost(page.toASCIIString())) return null;
            return android.net.Uri.parse(page.toASCIIString());
        } catch (Exception e) { return null; }
    }

    private void openHostingBrowser(android.net.Uri uri, boolean explicitHostingTest) {
                final boolean navigationOnly = explicitHostingTest || ("https".equalsIgnoreCase(uri.getScheme()) && ("superpsx.com".equalsIgnoreCase(uri.getHost()) || "www.superpsx.com".equalsIgnoreCase(uri.getHost())));
                final android.widget.TextView domain = new android.widget.TextView(this);
                WebView browser = new WebView(this);
                final java.util.Map<String, Boolean> wideModes = new java.util.HashMap<>();
                wideModes.put(browserHostKey(uri.toString()), true);
                final android.widget.Button viewMode = new android.widget.Button(this);
                browser.getSettings().setJavaScriptEnabled(true);
                browser.getSettings().setDomStorageEnabled(true);
                // Wide desktop-style layout, with overview fitting the page to the screen.
                browser.getSettings().setUseWideViewPort(true);
                browser.getSettings().setLoadWithOverviewMode(true);
                browser.getSettings().setTextZoom(100);
                browser.getSettings().setLayoutAlgorithm(android.webkit.WebSettings.LayoutAlgorithm.NORMAL);
                // Keep the original Android WebView user agent on every origin.
                browser.getSettings().setAllowFileAccess(false);
                browser.getSettings().setAllowContentAccess(false);
                browser.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
                if (android.os.Build.VERSION.SDK_INT >= 26) browser.getSettings().setSafeBrowsingEnabled(true);
                android.webkit.CookieManager.getInstance().setAcceptCookie(true);
                // Separate user-initiated windows from the main page.
                browser.getSettings().setSupportMultipleWindows(true);
                browser.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
                final android.app.Dialog[] activeChild = {null};
                browser.setWebViewClient(new WebViewClient() {
                    private void updatePresentation(WebView view, String url) {
                        if (url == null || !url.equals(view.getUrl())) return;
                        String currentHost = android.net.Uri.parse(url).getHost();
                        domain.setText(currentHost == null ? "Navegação" : "🔒  " + currentHost);
                        boolean wide = Boolean.TRUE.equals(wideModes.get(browserHostKey(url)));
                        viewMode.setText(wide ? "Amplo" : "Móvel");
                        if (wide && "https".equalsIgnoreCase(android.net.Uri.parse(url).getScheme())) applyBrowserPresentation(view);
                    }
                    @Override public void onPageCommitVisible(WebView view, String url) {
                        super.onPageCommitVisible(view, url);
                        updatePresentation(view, url);
                    }
                    @Override public void onPageFinished(WebView view, String url) {
                        super.onPageFinished(view, url);
                        if (android.os.Build.VERSION.SDK_INT < 23) updatePresentation(view, url);
                    }
                    @Override public void onReceivedError(WebView view, android.webkit.WebResourceRequest request, android.webkit.WebResourceError error) {
                        super.onReceivedError(view, request, error);
                        if (request.isForMainFrame()) {
                            String host = request.getUrl().getHost();
                            domain.setText("Falha ao carregar: " + (host == null ? "página" : host));
                        }
                    }
                    @Override public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest request) {
                        return request.isForMainFrame() && (!"https".equalsIgnoreCase(request.getUrl().getScheme()) || isAdvertisingHost(request.getUrl().toString()));
                    }
                    @Override public boolean shouldOverrideUrlLoading(WebView v, String u) {
                        return !"https".equalsIgnoreCase(android.net.Uri.parse(u).getScheme()) || isAdvertisingHost(u);
                    }
                });
                android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_Material_NoActionBar);
                android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
                layout.setOrientation(android.widget.LinearLayout.VERTICAL);
                layout.setBackgroundColor(Color.parseColor("#090909"));
                layout.setPadding(0,0,0,0);
                layout.setPadding(browserDp(10),browserDp(8),browserDp(10),browserDp(8));
                android.widget.LinearLayout header = new android.widget.LinearLayout(this);
                header.setGravity(android.view.Gravity.CENTER_VERTICAL);
                android.widget.TextView heading = new android.widget.TextView(this);
                heading.setText("DECK'S"); heading.setTextColor(Color.parseColor("#919191")); heading.setTextSize(24);
                heading.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD_ITALIC);
                header.addView(heading,new android.widget.LinearLayout.LayoutParams(0,-2,1));
                boolean connected = validIp(consoleIp) && connectedPort != 0;
                android.widget.TextView connection = new android.widget.TextView(this);
                connection.setText(connected ? "● PS4 Conectado" : "● PS4 Desconectado");
                connection.setTextColor(Color.parseColor(connected ? "#4ade80" : "#aeaeae"));
                connection.setTextSize(12);
                connection.setPadding(browserDp(10),browserDp(8),browserDp(10),browserDp(8));
                connection.setBackground(browserShape("#191919","#121212","#2b2b2b",12));
                header.addView(connection); layout.addView(header);
                domain.setText("🔒  " + uri.getHost()); domain.setTextColor(Color.WHITE); domain.setTextSize(14);
                domain.setSingleLine(true); domain.setEllipsize(android.text.TextUtils.TruncateAt.END);
                domain.setPadding(browserDp(14),browserDp(9),browserDp(14),browserDp(9));
                domain.setBackground(browserShape("#1b1b1b","#121212","#4e4e4e",18));
                android.widget.LinearLayout.LayoutParams addressParams = new android.widget.LinearLayout.LayoutParams(-1,-2);
                addressParams.setMargins(0,browserDp(8),0,browserDp(8)); layout.addView(domain,addressParams);
                android.widget.LinearLayout toolbar = new android.widget.LinearLayout(this);
                android.widget.Button back = new android.widget.Button(this);
                styleBrowserButton(back,"‹  Voltar",false);
                back.setOnClickListener(v -> goBackInHostingBrowser(browser));
                android.widget.LinearLayout.LayoutParams backParams = new android.widget.LinearLayout.LayoutParams(0,browserDp(44),1);
                backParams.setMargins(0,0,browserDp(8),0); toolbar.addView(back,backParams);
                android.widget.Button close = new android.widget.Button(this);
                styleBrowserButton(close,"×  Fechar",true);
                close.setOnClickListener(v -> { browser.stopLoading(); dialog.dismiss(); });
                styleBrowserButton(viewMode,"Amplo",false);
                viewMode.setContentDescription("Alternar entre a visualização ampla e móvel");
                viewMode.setOnClickListener(v -> {
                    new android.app.AlertDialog.Builder(this)
                        .setTitle("Visualização da página")
                        .setMessage("Alternar a visualização recarrega a página atual.")
                        .setNegativeButton("Cancelar",null)
                        .setPositiveButton("Alternar",(d,w) -> {
                            String host = browserHostKey(browser.getUrl());
                            if (host.isEmpty()) return;
                            boolean wide = !Boolean.TRUE.equals(wideModes.get(host));
                            wideModes.put(host, wide);
                            browser.setInitialScale(0);
                            viewMode.setText(wide ? "Amplo" : "Móvel");
                            browser.reload();
                        }).show();
                });
                android.widget.LinearLayout.LayoutParams modeParams = new android.widget.LinearLayout.LayoutParams(0,browserDp(44),0.8f);
                modeParams.setMargins(0,0,browserDp(8),0); toolbar.addView(viewMode,modeParams);
                toolbar.addView(close,new android.widget.LinearLayout.LayoutParams(0,browserDp(44),1));
                android.widget.LinearLayout.LayoutParams toolbarParams = new android.widget.LinearLayout.LayoutParams(-1,-2);
                toolbarParams.bottomMargin=browserDp(6); layout.addView(toolbar,toolbarParams);
                android.widget.Button external = new android.widget.Button(this);
                styleBrowserButton(external,"Abrir página no navegador externo",false);
                external.setOnClickListener(v -> {
                    String current = browser.getUrl();
                    android.net.Uri target = android.net.Uri.parse(current == null ? uri.toString() : current);
                    if (!"https".equalsIgnoreCase(target.getScheme()) || target.getHost()==null || isAdvertisingHost(target.toString())) return;
                    try {
                        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_VIEW,target);
                        intent.addCategory(android.content.Intent.CATEGORY_BROWSABLE);
                        startActivity(intent);
                    } catch (android.content.ActivityNotFoundException e) {
                        android.widget.Toast.makeText(MainActivity.this,"Nenhum navegador disponível.",android.widget.Toast.LENGTH_SHORT).show();
                    }
                });
                android.widget.LinearLayout.LayoutParams externalParams = new android.widget.LinearLayout.LayoutParams(-1,browserDp(38));
                externalParams.bottomMargin=browserDp(6);
                layout.addView(external,externalParams);
                dialog.setOnKeyListener((browserDialog,key,event) -> {
                    if (key != android.view.KeyEvent.KEYCODE_BACK) return false;
                    if (event.getAction() == android.view.KeyEvent.ACTION_UP) goBackInHostingBrowser(browser);
                    return true;
                });
                layout.addView(browser, new android.widget.LinearLayout.LayoutParams(-1,0,1));
                toolbar.setElevation(browserDp(12));
                browser.setElevation(0);
                android.widget.TextView hint = new android.widget.TextView(this); hint.setText(navigationOnly ? "Teste experimental: confirme o envio de um PKG autorizado ao PS4. A hospedagem pode recusar o acesso." : "Conclua a verificação e toque em Download na hospedagem. Acompanhe o progresso pelo PS4."); hint.setTextColor(Color.parseColor("#c2c2c2")); hint.setTextSize(12); hint.setPadding(browserDp(12),browserDp(10),browserDp(12),browserDp(10)); hint.setBackground(browserShape("#191919","#121212","#303030",12)); android.widget.LinearLayout.LayoutParams hintParams=new android.widget.LinearLayout.LayoutParams(-1,-2); hintParams.topMargin=browserDp(8); layout.addView(hint,hintParams);
                BrowserDownloadAction downloadAction = (source,window,url,agent,disposition,mime,length) -> runOnUiThread(() -> {
                    // Use the actual page shown in the browser, without forging origin or session headers.
                    android.net.Uri sharePage = navigationOnly ? android.net.Uri.parse(source.getUrl() == null ? "" : source.getUrl()) : uri;
                    android.net.Uri download = android.net.Uri.parse(url == null ? "" : url);
                    String server = download.getHost();
                    boolean approvedShare = "https".equalsIgnoreCase(sharePage.getScheme()) && "mocha.my".equalsIgnoreCase(sharePage.getHost()) && sharePage.getUserInfo()==null && sharePage.getPort()==-1 && sharePage.getPath()!=null && sharePage.getPath().matches("/share/[A-Za-z0-9_-]+/?");
                    String fileName = android.webkit.URLUtil.guessFileName(url, disposition, mime);
                    String diagnostics = "\n\nDiagnóstico:\nDomínio do compartilhamento: " + String.valueOf(sharePage.getHost()) + "\nDomínio do download: " + String.valueOf(server) + "\nProtocolo: " + String.valueOf(download.getScheme()) + "\nArquivo: " + fileName + "\nTamanho (bytes): " + length;
                    boolean ownTestShare = "https".equalsIgnoreCase(uri.getScheme())
                        && ("vikingfile.com".equalsIgnoreCase(uri.getHost()) || "vik1ngf1le.online".equalsIgnoreCase(uri.getHost()))
                        && "/f/fUtG2I3SKg".equals(uri.getPath())
                        && "https".equalsIgnoreCase(download.getScheme())
                        && "charming-glaser.s3.bhs.io.cloud.ovh.net".equalsIgnoreCase(server)
                        && "UP9000-ORBT00003_00-PKGINSTALLER0001.pkg".equalsIgnoreCase(fileName)
                        && length == 110690304L;
                    boolean approvedMocha = approvedShare && "https".equalsIgnoreCase(download.getScheme()) && server != null && server.toLowerCase(java.util.Locale.ROOT).endsWith(".mochaprox.li");
                    // Experimental delivery host: exact HTTPS host, only from a valid Mocha share.
                    // Ownership is not verified; require explicit user confirmation before sending.
                    boolean experimentalDelivery = navigationOnly && approvedShare
                        && "https".equalsIgnoreCase(download.getScheme())
                        && ("stor3.zeppla.online".equalsIgnoreCase(server) || "stor12.zeppla.online".equalsIgnoreCase(server))
                        && download.getUserInfo()==null && download.getPort()==-1
                        && length > 0 && fileName.toLowerCase(java.util.Locale.ROOT).endsWith(".pkg");
                    // AkiraBox compatibility: require an actual HTTPS sharing page and the observed
                    // delivery domain family. Treat delivery as unverified and request consent.
                    boolean akiraShare = "https".equalsIgnoreCase(sharePage.getScheme())
                        && ("akirabox.to".equalsIgnoreCase(sharePage.getHost()) || "www.akirabox.to".equalsIgnoreCase(sharePage.getHost()))
                        && sharePage.getUserInfo()==null && sharePage.getPort()==-1
                        && sharePage.getPath()!=null && sharePage.getPath().length()>1;
                    boolean akiraDelivery = akiraShare && server != null
                        && server.toLowerCase(java.util.Locale.ROOT).endsWith(".akirabox.com");
                    // 1fichier: only a real sharing page and HTTPS delivery on its own domain.
                    // Preserve the normal host verification and never forward browser credentials.
                    boolean fichierShare = "https".equalsIgnoreCase(sharePage.getScheme())
                        && ("1fichier.com".equalsIgnoreCase(sharePage.getHost()) || "www.1fichier.com".equalsIgnoreCase(sharePage.getHost()))
                        && sharePage.getUserInfo()==null && sharePage.getPort()==-1
                        && "/".equals(sharePage.getPath()) && sharePage.getEncodedQuery()!=null
                        && sharePage.getEncodedQuery().matches("[A-Za-z0-9_-]+(?:&[^#]*)?");
                    boolean fichierDelivery = fichierShare && server != null
                        && ("1fichier.com".equalsIgnoreCase(server) || server.toLowerCase(java.util.Locale.ROOT).endsWith(".1fichier.com"));
                    // No automatic trust, persistent approval, referrer spoofing, or bypass of site checks.
                    boolean newDelivery = navigationOnly && (approvedShare || akiraDelivery || fichierDelivery) && !approvedMocha && !experimentalDelivery
                        && "https".equalsIgnoreCase(download.getScheme())
                        && download.getUserInfo()==null && download.getPort()==-1
                        && length > 0 && fileName.toLowerCase(java.util.Locale.ROOT).endsWith(".pkg")
                        && isExternalDeliveryName(server) && !isAdvertisingHost(url);
                    if (!approvedMocha && !ownTestShare && !experimentalDelivery && !newDelivery) {
                        new android.app.AlertDialog.Builder(this).setTitle("Download identificado")
                            .setMessage("Servidor de entrega não verificado. Por segurança, este arquivo não foi enviado ao PS4." + diagnostics)
                            .setPositiveButton("OK",null).show();
                        return;
                    }
                    if (navigationOnly && (!fileName.toLowerCase(java.util.Locale.ROOT).endsWith(".pkg") || download.getUserInfo()!=null || download.getPort()!=-1 || !validIp(consoleIp) || connectedPort==0)) {
                        new android.app.AlertDialog.Builder(this).setTitle("Envio experimental")
                            .setMessage("Conecte o PS4 e selecione um PKG autorizado com endereço HTTPS válido.")
                            .setPositiveButton("OK",null).show();
                        return;
                    }
                    showDownloadConfirmation(window,navigationOnly ? fileName + "\nApenas arquivos autorizados." + (experimentalDelivery ? "\nEntrega não verificada: " + server + "." : "") : fileName,length,newDelivery ? server : null,()->{
                    final String host = consoleIp.trim();
                            new Thread(() -> {
                                String stage = "Validação da conexão";
                                try {
                                    if (!validIp(host) || !host.equals(consoleIp)) throw new Exception("Conecte seu PS4 primeiro.");
                                    if (newDelivery) {
                                        stage = "Verificação de endereço público";
                                        if (!resolvesToPublicAddresses(server)) throw new Exception("O servidor não possui apenas endereços públicos válidos.");
                                    }
                                    if (connectedPort == ORIGINAL_RPI_PORT) {
                                        JSONObject request = new JSONObject();
                                        request.put("type", "direct");
                                        request.put("packages", new JSONArray().put(url));
                                        stage = "RPI /api/install";
                                        JSONObject registered = rpiRequest(host, "/api/install", request);
                                        int id = registered.getInt("task_id");
                                        if (id < 0) throw new Exception("Pacote ja instalado ou tarefa indisponivel.");
                                        stage = "RPI /api/start_task";
                                        rpiRequest(host, "/api/start_task", new JSONObject().put("task_id", id));
                                    } else if (connectedPort == RPI_PORT) {
                                    JSONObject payload = new JSONObject();
                                    payload.put("url",url);
                                    payload.put("enable_rpi",true);
                                    payload.put("use_disk_cache",false);
                                    payload.put("use_alldebrid",false);
                                    payload.put("use_realdebrid",false);
                                    stage = "EZ Remote :8080 /__local__/install_url";
                                    HttpURLConnection c = (HttpURLConnection)new URL("http",host,8080,"/__local__/install_url").openConnection();
                                    try {
                                        c.setConnectTimeout(5000);
                                        c.setReadTimeout(60000);
                                        c.setInstanceFollowRedirects(false);
                                        c.setRequestMethod("POST");
                                        c.setDoOutput(true);
                                        c.setRequestProperty("Content-Type","application/json");
                                        try(OutputStream out=c.getOutputStream()){out.write(payload.toString().getBytes("UTF-8"));}
                                        int code=c.getResponseCode();
                                        String raw=readStream(code>=400?c.getErrorStream():c.getInputStream());
                                        stage += " | HTTP local " + code;
                                        if(code!=200) throw new Exception("Resposta HTTP do PS4: "+code);
                                        JSONObject result=new JSONObject(raw).getJSONObject("result");
                                        stage += " | resposta JSON recebida";
                                        if(!result.optBoolean("success")) throw new Exception(result.optString("error","Instalação recusada"));
                                    } finally {c.disconnect();}
                                    } else {
                                        throw new Exception("Reconecte o PS4 primeiro.");
                                    }
                                    runOnUiThread(() -> decksNotice(window,"Comando aceito","Confira as notificações e o progresso no PS4.",false));
                                } catch (Exception e) {
                                    final String failure = "Etapa: " + stage + "\nPorta: " + connectedPort + "\nErro: " + String.valueOf(e.getMessage()).replaceAll("https?://[^\\s]+", "[URL omitida]") + "\nServidor do arquivo: " + server;
                                    runOnUiThread(() -> decksNotice(window,"Falha ao enviar ao PS4",failure,true));
                                }
                            }).start();
                    });
                });
                browser.setDownloadListener((url,agent,disposition,mime,length) ->
                    downloadAction.handle(browser,dialog.getWindow(),url,agent,disposition,mime,length));
                browser.setWebChromeClient(new WebChromeClient() {
                    @Override public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, android.os.Message resultMsg) {
                        return isUserGesture && openBrowserChild(resultMsg,downloadAction,activeChild);
                    }
                });
                dialog.setContentView(layout);
                dialog.setOnDismissListener(v -> {
                    if (activeChild[0] != null) activeChild[0].dismiss();
                    browser.stopLoading(); browser.destroy();
                });
                dialog.show();
                dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.parseColor("#090909")));
                dialog.getWindow().setLayout(-1,-1);
                browser.loadUrl(uri.toString());
    }

    private void styleNoticeButton(android.widget.Button button,String label,String color) {
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(Color.parseColor(color));bg.setCornerRadius(browserDp(12));
        button.setBackgroundTintList(null);button.setBackground(bg);
        button.setText(label);button.setTextColor(Color.WHITE);button.setTextSize(14);
        button.setAllCaps(false);button.setElevation(0);button.setStateListAnimator(null);
        button.setPadding(browserDp(8),0,browserDp(8),0);
    }

    private void showDownloadConfirmation(android.view.Window window,String name,long length,String newServer,Runnable send) {
        android.widget.LinearLayout card=new android.widget.LinearLayout(this);
        card.setOrientation(android.widget.LinearLayout.VERTICAL);
        card.setPadding(browserDp(20),browserDp(20),browserDp(20),browserDp(16));
        card.setBackground(browserShape("#202020","#161616","#686868",18));
        android.widget.TextView title=new android.widget.TextView(this);
        title.setText(newServer == null ? "Download identificado" : "Novo servidor identificado");title.setTextColor(Color.parseColor(newServer == null ? "#b2b2b2" : "#f2c65b"));title.setTextSize(20);title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);card.addView(title);
        android.widget.TextView body=new android.widget.TextView(this);
        body.setText(name+"\n"+(length>0?android.text.format.Formatter.formatFileSize(this,length)+"\n":"")+
            (newServer == null ? "\nDeseja enviar o download ao PS4?" :
                "\nServidor: " + newServer + "\nEntrega não verificada. Confira a origem."));
        body.setTextColor(Color.WHITE);body.setTextSize(14);body.setPadding(0,browserDp(14),0,browserDp(14));card.addView(body);
        final android.widget.CheckBox acceptRisk = new android.widget.CheckBox(this);
        if (newServer != null) {
            acceptRisk.setText("Entendo os riscos e desejo continuar por minha conta e risco.");
            acceptRisk.setTextColor(Color.WHITE);
            acceptRisk.setTextSize(14);
            acceptRisk.setChecked(false);
            card.addView(acceptRisk);
        }
        android.widget.PopupWindow popup=new android.widget.PopupWindow(card,getResources().getDisplayMetrics().widthPixels-browserDp(32),-2,true);
        popup.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));popup.setElevation(browserDp(12));popup.setOutsideTouchable(false);
        android.widget.LinearLayout buttons=new android.widget.LinearLayout(this);
        android.widget.Button cancel=new android.widget.Button(this), confirm=new android.widget.Button(this);
        styleNoticeButton(cancel,"Cancelar","#353535");styleNoticeButton(confirm,"Enviar ao PS4","#515151");
        android.widget.LinearLayout.LayoutParams left=new android.widget.LinearLayout.LayoutParams(0,browserDp(48),1);left.rightMargin=browserDp(8);
        buttons.addView(cancel,left);buttons.addView(confirm,new android.widget.LinearLayout.LayoutParams(0,browserDp(48),1));card.addView(buttons);
        if (newServer != null) {
            confirm.setEnabled(false);
            confirm.setAlpha(0.45f);
            acceptRisk.setOnCheckedChangeListener((button,checked)->{
                confirm.setEnabled(checked);
                confirm.setAlpha(checked ? 1f : 0.45f);
            });
        }
        cancel.setOnClickListener(v->popup.dismiss());confirm.setOnClickListener(v->{
            if (newServer != null && !acceptRisk.isChecked()) return;
            confirm.setEnabled(false);popup.dismiss();send.run();
        });
        android.view.View anchor=window.getDecorView();if(anchor.isAttachedToWindow())popup.showAtLocation(anchor,android.view.Gravity.CENTER,0,0);
    }

    private void decksNotice(android.view.Window window, String title, String message, boolean error) {
        android.widget.LinearLayout card = new android.widget.LinearLayout(this);
        card.setOrientation(android.widget.LinearLayout.VERTICAL);
        card.setPadding(browserDp(16),browserDp(14),browserDp(16),browserDp(12));
        card.setBackground(browserShape("#202020","#161616","#565656",16));
        android.widget.TextView heading = new android.widget.TextView(this);
        heading.setText((error?"✕  ":"✓  ")+title);
        heading.setTextColor(Color.parseColor(error?"#ff7777":"#52e5a0"));
        heading.setTextSize(17); heading.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);card.addView(heading);
        android.widget.TextView body = new android.widget.TextView(this);
        body.setText(error?"Não foi possível enviar o arquivo.":message);
        body.setTextColor(Color.WHITE);body.setTextSize(14);card.addView(body);
        android.widget.PopupWindow popup = new android.widget.PopupWindow(card,getResources().getDisplayMetrics().widthPixels-browserDp(32),-2,true);
        popup.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(browserDp(10));popup.setOutsideTouchable(true);
        if(error){
            android.widget.TextView details = new android.widget.TextView(this);
            details.setText(message);details.setTextColor(Color.parseColor("#c6c6c6"));details.setTextSize(12);
            android.widget.ScrollView scroll = new android.widget.ScrollView(this);
            scroll.addView(details);scroll.setVisibility(android.view.View.GONE);
            android.widget.Button expand = new android.widget.Button(this);
            styleNoticeButton(expand,"Ver detalhes","#353535");
            expand.setOnClickListener(v->{boolean open=scroll.getVisibility()!=android.view.View.VISIBLE;scroll.setVisibility(open?android.view.View.VISIBLE:android.view.View.GONE);expand.setText(open?"Ocultar detalhes":"Ver detalhes");});
            card.addView(expand);card.addView(scroll,new android.widget.LinearLayout.LayoutParams(-1,browserDp(160)));
        }
        android.widget.Button close = new android.widget.Button(this);
        styleNoticeButton(close,"Fechar",error?"#a52e46":"#18794e");close.setOnClickListener(v->popup.dismiss());card.addView(close,new android.widget.LinearLayout.LayoutParams(-1,browserDp(48)));
        android.view.View anchor=window.getDecorView();
        if(!anchor.isAttachedToWindow())return;
        popup.showAtLocation(anchor,android.view.Gravity.CENTER,0,0);
        if(!error)new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{if(popup.isShowing())popup.dismiss();},4500);
    }

    private boolean validIp(String ip) {

        if (ip == null || !ip.matches(
            "[0-9]{1,3}(\\.[0-9]{1,3}){3}"
        )) {
            return false;
        }

        try {

            for (String part : ip.split("\\.")) {

                int number = Integer.parseInt(part);

                if (number < 0 || number > 255) {
                    return false;
                }
            }

            return true;

        } catch (Exception e) {
            return false;
        }
    }

    private String readStream(InputStream input)
        throws Exception {

        if (input == null) {
            throw new Exception(
                "Resposta indisponivel."
            );
        }

        try (
            InputStream stream = input;
            ByteArrayOutputStream output =
                new ByteArrayOutputStream()
        ) {

            byte[] buffer = new byte[4096];

            int count;

            while ((count = stream.read(buffer)) != -1) {

                output.write(buffer, 0, count);

                if (output.size() > 4194304) {
                    throw new Exception(
                        "Resposta muito grande."
                    );
                }
            }

            return output.toString("UTF-8");
        }
    }

    private JSONObject parseRpiResponse(String raw)
        throws Exception {

        Pattern pattern = Pattern.compile(
            "(:\\s*)0[xX]([0-9a-fA-F]+)"
        );

        Matcher matcher = pattern.matcher(raw);

        StringBuffer result = new StringBuffer();

        while (matcher.find()) {

            String decimal = new BigInteger(
                matcher.group(2), 16
            ).toString();

            matcher.appendReplacement(
                result,
                Matcher.quoteReplacement(
                    matcher.group(1) + decimal
                )
            );
        }

        matcher.appendTail(result);

        return new JSONObject(result.toString());
    }

    private volatile String pairingToken = "";
    private String api(String host, String endpoint, String body) throws Exception {
        if (!validIp(host)) throw new Exception("IP invalido");
        HttpURLConnection c=(HttpURLConnection)new URL("http",host,RPI_PORT,endpoint).openConnection();
        try {
            c.setConnectTimeout(5000); c.setReadTimeout(10000); c.setInstanceFollowRedirects(false);
            if(body!=null){ c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("Content-Type","application/x-www-form-urlencoded"); try(OutputStream out=c.getOutputStream()){out.write(body.getBytes("UTF-8"));} }
            int code=c.getResponseCode();
            String raw=readStream(code>=400?c.getErrorStream():c.getInputStream());
            if(code!=200) throw new Exception("HTTP "+code+": "+raw);
            return raw;
        } finally {c.disconnect();}
    }
    private String enc(String s) throws Exception {return java.net.URLEncoder.encode(s,"UTF-8");}
    private JSONArray jobs(String host) throws Exception {return new JSONArray(api(host,"/api/jobs",null));}
    private JSONObject requestInstaller(String host,String endpoint,String method) throws Exception {
        return new JSONObject(api(host,endpoint,null));
    }
    private volatile int activeJob=-1;
    private JSONObject rpiRequest(String host,String endpoint,JSONObject payload) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL("http",host,ORIGINAL_RPI_PORT,endpoint).openConnection();
        try {
            c.setConnectTimeout(5000); c.setReadTimeout(60000);
            c.setInstanceFollowRedirects(false); c.setRequestMethod("POST"); c.setDoOutput(true);
            c.setRequestProperty("Content-Type","application/json");
            try(OutputStream out=c.getOutputStream()){out.write(payload.toString().getBytes("UTF-8"));}
            int code=c.getResponseCode();
            String raw=readStream(code>=400?c.getErrorStream():c.getInputStream());
            if(code!=200) throw new Exception("RPI HTTP "+code+": "+raw);
            JSONObject result=new JSONObject(raw);
            if(!"success".equals(result.optString("status"))) throw new Exception("RPI: "+raw);
            return result;
        } finally {c.disconnect();}
    }
    private synchronized void queueTest(String host,String url) throws Exception {
        if(!host.equals(consoleIp)||!validIp(host)) throw new Exception("Conecte seu PS4 primeiro.");
        boolean apollo = "https://github.com/bucanero/apollo-ps4/releases/latest/download/IV0000-APOL00004_00-APOLLO0000000PS4.pkg".equals(url);
        if(!apollo && !"https://playzonestore.pages.dev/test-8mb.bin".equals(url)) throw new Exception("Use o arquivo autorizado de teste.");
        if(connectedPort == ORIGINAL_RPI_PORT) {
            if(!apollo) throw new Exception("Use o PKG Apollo para testar o RPI.");
            JSONObject request=new JSONObject();
            request.put("type","direct");
            request.put("packages",new JSONArray().put(url));
            JSONObject registered=rpiRequest(host,"/api/install",request);
            int id=registered.getInt("task_id");
            if(id<0) throw new Exception("Pacote ja instalado ou tarefa indisponivel.");
            JSONObject start=new JSONObject().put("task_id",id);
            rpiRequest(host,"/api/start_task",start);
            activeJob=-1;
            updateRemoteStatus("Download iniciado pelo RPI. Confira o progresso no PS4.");
            return;
        }
        JSONObject payload = new JSONObject();
        payload.put("url",url);
        payload.put("enable_rpi",true);
        payload.put("use_disk_cache",false);
        payload.put("use_alldebrid",false);
        payload.put("use_realdebrid",false);
        HttpURLConnection c=(HttpURLConnection)new URL("http",host,RPI_PORT,"/__local__/install_url").openConnection();
        try {
            c.setConnectTimeout(5000);
            c.setReadTimeout(60000);
            c.setInstanceFollowRedirects(false);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type","application/json");
            try(OutputStream out=c.getOutputStream()){out.write(payload.toString().getBytes("UTF-8"));}
            int code=c.getResponseCode();
            String raw=readStream(code>=400?c.getErrorStream():c.getInputStream());
            if(code!=200) throw new Exception("HTTP "+code);
            JSONObject result=new JSONObject(raw).getJSONObject("result");
            if(!result.optBoolean("success")) throw new Exception(result.optString("error","Instalacao recusada"));
            activeJob=-1;
            updateRemoteStatus("Solicitacao aceita. Confira o progresso no PS4.");
        } finally {c.disconnect();}
    }


    private static final int FTP_PICK = 7341;
    private static final int DIRECT_PKG_PICK=7342;
    private String directPkgHost;
    private int directPkgRequest;
    private String ftpHost;
    private int ftpPort;
    private boolean ftpBusy;
    private void chooseFtp() {
        if (ftpBusy) return;
        android.widget.LinearLayout fields = new android.widget.LinearLayout(this);
        fields.setOrientation(1); fields.setPadding(24,8,24,8);
        android.widget.EditText ip = new android.widget.EditText(this);
        ip.setSingleLine(true); ip.setHint("IP do PS4"); ip.setText(consoleIp);
        android.widget.EditText port = new android.widget.EditText(this);
        port.setInputType(2); port.setText("2121"); port.setHint("Porta FTP");
        fields.addView(ip); fields.addView(port);
        new android.app.AlertDialog.Builder(this).setTitle("Transferência FTP")
            .setMessage("Ative o FTP no PS4. Envio anônimo, sem criptografia, pela rede local.")
            .setView(fields).setNegativeButton("Cancelar",null).setPositiveButton("Selecionar PKG",(d,w)->{
                try {
                    String h=ip.getText().toString().trim(); int p=Integer.parseInt(port.getText().toString());
                    if(!validIp(h)||p<1||p>65535) throw new Exception("IP ou porta inválidos");
                    ftpHost=h; ftpPort=p;
                    android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
                    intent.setType("*/*"); intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                    startActivityForResult(intent,FTP_PICK);
                } catch(Exception e) { new android.app.AlertDialog.Builder(this).setMessage(e.getMessage()).setPositiveButton("OK",null).show(); }
            }).show();
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent data) {
        super.onActivityResult(request,result,data);
        if(request==DIRECT_PKG_PICK){handleDirectPkg(result,data);return;}
        if(request!=FTP_PICK||result!=RESULT_OK||data==null||data.getData()==null||ftpBusy)return;
        final android.net.Uri file=data.getData();
        String name=null; long size=-1;
        try(android.database.Cursor c=getContentResolver().query(file,null,null,null,null)) {
            if(c!=null&&c.moveToFirst()){
                int n=c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME), z=c.getColumnIndex(android.provider.OpenableColumns.SIZE);
                if(n>=0)name=c.getString(n); if(z>=0&&!c.isNull(z))size=c.getLong(z);
            }
        } catch(Exception ignored){}
        if(name==null||!name.toLowerCase(java.util.Locale.ROOT).endsWith(".pkg")||name.contains("/")||name.contains("\\")||name.matches(".*[\\p{Cntrl}].*")){
            new android.app.AlertDialog.Builder(this).setMessage("Selecione um arquivo .pkg válido.").setPositiveButton("OK",null).show();return;
        }
        final String filename=name, host=ftpHost; final int port=ftpPort; final long total=size;
        new android.app.AlertDialog.Builder(this).setTitle("Enviar PKG autorizado?")
            .setMessage(filename+"\nDestino: /data/pkg/\nMantenha o aplicativo aberto. Instalação manual.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Enviar",(d,w)->uploadFtp(file,filename,total,host,port)).show();
    }
    private void uploadFtp(android.net.Uri file,String filename,long total,String host,int port) {
        if(ftpBusy)return; ftpBusy=true;
        android.app.Dialog progress=new android.app.Dialog(this,R.style.DecksAlertTheme);
        progress.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        android.widget.LinearLayout card=new android.widget.LinearLayout(this);
        card.setOrientation(android.widget.LinearLayout.VERTICAL);
        card.setPadding(browserDp(20),browserDp(20),browserDp(20),browserDp(18));
        card.setBackground(browserShape("#212121","#181818","#4e4e4e",16));
        android.widget.TextView heading=new android.widget.TextView(this);
        heading.setText("Transferência FTP");heading.setTextSize(19);heading.setTextColor(Color.WHITE);
        heading.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);card.addView(heading);
        android.widget.TextView status=new android.widget.TextView(this);
        status.setText("Conectando...");status.setTextSize(14);status.setTextColor(Color.parseColor("#c5c5c5"));
        status.setPadding(0,browserDp(12),0,browserDp(12));card.addView(status);
        android.widget.ProgressBar bar=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);bar.setIndeterminate(total<=0);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#8f8f8f")));
        bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#8f8f8f")));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#434343")));
        card.addView(bar,new android.widget.LinearLayout.LayoutParams(-1,browserDp(12)));
        android.widget.TextView percent=new android.widget.TextView(this);
        percent.setText(total>0?"0%":"Transferindo...");percent.setTextColor(Color.WHITE);percent.setTextSize(14);
        percent.setPadding(0,browserDp(8),0,0);card.addView(percent);
        progress.setContentView(card);progress.setCancelable(false);progress.show();
        if(progress.getWindow()!=null){
            progress.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            progress.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels-browserDp(32),browserDp(440)),-2);
        }
        new Thread(()->{
            org.apache.commons.net.ftp.FTPClient ftp=new org.apache.commons.net.ftp.FTPClient();
            String temp="decks-"+java.util.UUID.randomUUID()+".part"; boolean stored=false; String error=null;
            try {
                ftp.setConnectTimeout(5000);ftp.setDefaultTimeout(30000);ftp.setDataTimeout(java.time.Duration.ofSeconds(30));
                ftp.setControlEncoding("UTF-8");ftp.connect(host,port);ftp.setSoTimeout(30000);
                if(!org.apache.commons.net.ftp.FTPReply.isPositiveCompletion(ftp.getReplyCode())||!ftp.login("anonymous","anonymous@"))throw new Exception("Conexão FTP recusada");
                ftp.enterLocalPassiveMode();ftp.setIpAddressFromPasvResponse(false);
                if(!ftp.setFileType(org.apache.commons.net.ftp.FTP.BINARY_FILE_TYPE))throw new Exception("Modo binário recusado");
                if(!ftp.changeWorkingDirectory("/data/pkg")){
                    if(!ftp.changeWorkingDirectory("/data")||!ftp.makeDirectory("pkg")||!ftp.changeWorkingDirectory("pkg"))throw new Exception("Pasta /data/pkg indisponível");
                }
                if(ftp.listFiles(filename).length>0)throw new Exception("Já existe um arquivo com esse nome");
                try(InputStream input=getContentResolver().openInputStream(file)){
                    if(input==null)throw new Exception("Arquivo indisponível");
                    OutputStream stream=ftp.storeFileStream(temp);if(stream==null)throw new Exception("Envio recusado");
                    long sent=0,start=android.os.SystemClock.elapsedRealtime(),last=0;
                    try(OutputStream out=stream){
                        byte[] buffer=new byte[65536];int n;
                        while((n=input.read(buffer))!=-1){
                            out.write(buffer,0,n);sent+=n;long now=android.os.SystemClock.elapsedRealtime();
                            if(now-last>=500){last=now;final long bytes=sent;final double speed=bytes/1048576.0/Math.max(0.001,(now-start)/1000.0);
                                runOnUiThread(()->{if(total>0){int value=(int)Math.min(100,bytes*100.0/total);bar.setProgress(value);percent.setText(value+"%");}status.setText(String.format(java.util.Locale.US,"%.1f MB • %.2f MB/s",bytes/1048576.0,speed));});}
                        }
                    }
                    if(!ftp.completePendingCommand()||(total>=0&&sent!=total))throw new Exception("Transferência incompleta");
                }
                if(ftp.listFiles(filename).length>0||!ftp.rename(temp,filename))throw new Exception("Não foi possível finalizar o arquivo");
                stored=true;
            }catch(Exception e){error=String.valueOf(e.getMessage());}
            finally{if(ftp.isConnected()){if(!stored)try{ftp.deleteFile(temp);}catch(Exception ignored){}try{ftp.disconnect();}catch(Exception ignored){}}}
            final String message=stored?"Arquivo enviado para /data/pkg/. Instale manualmente no PS4.":"Falha FTP: "+error;
            final boolean success=stored;
            runOnUiThread(()->{ftpBusy=false;progress.dismiss();new android.app.AlertDialog.Builder(this).setTitle(success?"Transferência concluída":"Falha na transferência").setMessage(message).setPositiveButton("OK",null).show();});
        }).start();
    }

    private void handleDirectPkg(int result,android.content.Intent data){
        final int req=directPkgRequest;final String host=directPkgHost;
        if(result!=RESULT_OK||data==null||data.getData()==null){homebrewStatus(req,"Seleção cancelada.",false);return;}
        final android.net.Uri uri=data.getData();String name=null;long size=-1;
        try(android.database.Cursor c=getContentResolver().query(uri,null,null,null,null)){if(c!=null&&c.moveToFirst()){int n=c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME),z=c.getColumnIndex(android.provider.OpenableColumns.SIZE);if(n>=0)name=c.getString(n);if(z>=0&&!c.isNull(z))size=c.getLong(z);}}catch(Exception ignored){}
        if(name==null||!name.toLowerCase(java.util.Locale.ROOT).endsWith(".pkg")){homebrewStatus(req,"Selecione um arquivo .pkg válido.",false);return;}
        final String filename=name;final long total=size;
        new android.app.AlertDialog.Builder(this).setTitle("Instalar PKG no PS4?")
          .setMessage(filename+"\nConfirme que possui autorização para instalar este pacote. Mantenha o Decks aberto durante o envio.")
          .setNegativeButton("Cancelar",(d,w)->homebrewStatus(req,"Seleção cancelada.",false))
          .setOnCancelListener(d->homebrewStatus(req,"Seleção cancelada.",false))
          .setPositiveButton("Instalar",(d,w)->{
              try{InputStream in=getContentResolver().openInputStream(uri);if(in==null)throw new java.io.IOException("Arquivo indisponível.");homebrewInstall.startLocal(getCacheDir(),host,filename,in,total,(m,b)->homebrewStatus(req,m,b));}
              catch(Exception e){homebrewStatus(req,"Não foi possível abrir o PKG.",false);}
          }).show();
    }
    private final HomebrewInstall homebrewInstall = new HomebrewInstall();
    private void homebrewStatus(int request,String message,boolean busy){
        runOnUiThread(()->{
            if(isDestroyed()||webView==null)return;
            if(busy)getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            webView.evaluateJavascript("window.dkToolInstallStatus && window.dkToolInstallStatus("+request+","+JSONObject.quote(message)+","+busy+")",null);
        });
    }
    public class ConsoleBridge {
        @JavascriptInterface public void cancelDirectPkg(){homebrewInstall.cancel();}
        @JavascriptInterface public boolean directPkgBusy(){return homebrewInstall.isBusy();}
        @JavascriptInterface public void selectDirectPkg(String host,int request){runOnUiThread(()->{if(!validIp(host)){homebrewStatus(request,"IP inválido.",false);return;}if(homebrewInstall.isBusy()){homebrewStatus(request,"Já existe um envio ativo.",false);return;}directPkgHost=host;directPkgRequest=request;android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);intent.setType("*/*");intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);try{startActivityForResult(intent,DIRECT_PKG_PICK);}catch(Exception e){homebrewStatus(request,"Não foi possível abrir o seletor de arquivos.",false);}});}
        @JavascriptInterface public void installHomebrewGoldHen(String host,String url,String title,int request){
            if(!validIp(host)){homebrewStatus(request,"IP do PS4 inválido.",false);return;}
            homebrewInstall.start(getCacheDir(),host,url,title,(message,busy)->homebrewStatus(request,message,busy));
        }
        @JavascriptInterface public void openFtp() { runOnUiThread(() -> chooseFtp()); }
        @JavascriptInterface public void checkFtp(String host,int port,int request) {
            new Thread(()->{
                boolean ok=false;
                org.apache.commons.net.ftp.FTPClient ftp=new org.apache.commons.net.ftp.FTPClient();
                try {
                    if(validIp(host)&&port>0&&port<=65535){
                        ftp.setConnectTimeout(4000);ftp.setDefaultTimeout(4000);
                        ftp.connect(host,port);ftp.setSoTimeout(4000);
                        ok=org.apache.commons.net.ftp.FTPReply.isPositiveCompletion(ftp.getReplyCode())&&ftp.login("anonymous","anonymous@");
                        if(ok)ftp.logout();
                    }
                }catch(Exception ignored){}finally{if(ftp.isConnected())try{ftp.disconnect();}catch(Exception ignored){}}
                final boolean result=ok;
                runOnUiThread(()->webView.evaluateJavascript("window.dkFtpResult && window.dkFtpResult("+request+","+result+")",null));
            }).start();
        }
        @JavascriptInterface public void selectFtpFile(String host,int port){
            runOnUiThread(()->{
                if(ftpBusy||!validIp(host)||port<1||port>65535)return;
                ftpHost=host;ftpPort=port;
                android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
                intent.setType("*/*");intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                startActivityForResult(intent,FTP_PICK);
            });
        }

        @JavascriptInterface public void openYoutubeTrailer(String id) {
            if(id==null || !id.matches("[A-Za-z0-9_-]{11}")) return;
            runOnUiThread(() -> {
                android.app.Dialog dialog=new android.app.Dialog(MainActivity.this);
                android.widget.LinearLayout layout=new android.widget.LinearLayout(MainActivity.this);
                layout.setOrientation(android.widget.LinearLayout.VERTICAL);
                layout.setBackgroundColor(Color.BLACK);
                android.widget.Button close=new android.widget.Button(MainActivity.this);
                close.setText("Fechar trailer");
                close.setOnClickListener(v -> dialog.dismiss());
                WebView player=new WebView(MainActivity.this);
                player.setBackgroundColor(Color.BLACK);
                player.getSettings().setJavaScriptEnabled(true);
                player.getSettings().setDomStorageEnabled(true);
                player.getSettings().setAllowFileAccess(false);
                player.getSettings().setAllowContentAccess(false);
                player.setWebChromeClient(new WebChromeClient());
                player.setWebViewClient(new WebViewClient(){
                    @Override public boolean shouldOverrideUrlLoading(WebView view,String url){return true;}
                });
                layout.addView(close);
                layout.addView(player,new android.widget.LinearLayout.LayoutParams(-1,0,1));
                dialog.setContentView(layout);
                dialog.setOnDismissListener(d -> {player.stopLoading();player.destroy();webView.evaluateJavascript("if(window.dkTrailerClosed){window.dkTrailerClosed();window.dkTrailerClosed=null;}",null);});
                dialog.show();
                if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,-1);
                String origin="https://"+getPackageName();
                String html="<html><head><meta name='viewport' content='width=device-width,initial-scale=1'><meta name='referrer' content='strict-origin-when-cross-origin'></head><body style='margin:0;background:black;display:grid;place-items:center;height:100vh'><iframe title='YouTube trailer' style='width:100%;aspect-ratio:16/9;border:0' src='https://www.youtube.com/embed/"+id+"?playsinline=1' allow='autoplay; encrypted-media; picture-in-picture' allowfullscreen></iframe></body></html>";
                player.loadDataWithBaseURL(origin,html,"text/html","UTF-8",null);
            });
        }

        @JavascriptInterface public String getAppVersion() { try { return getPackageManager().getPackageInfo(getPackageName(),0).versionName; } catch(Exception e) { return ""; } }


        @JavascriptInterface public void copyRemoteLink(String raw) {
            if(raw==null||raw.length()>2048)return;
            android.net.Uri u=android.net.Uri.parse(raw);
            String host=u.getHost();
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getUserInfo()!=null||u.getPort()!=-1||host==null||!(host.equalsIgnoreCase("mocha.my")||host.equalsIgnoreCase("www.mocha.my")||host.equalsIgnoreCase("mediafire.com")||host.equalsIgnoreCase("www.mediafire.com")||host.equalsIgnoreCase("1fichier.com")))return;
            runOnUiThread(()->{android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(android.content.Context.CLIPBOARD_SERVICE);if(clipboard!=null){clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Decks",raw));android.widget.Toast.makeText(MainActivity.this,"Link copiado",android.widget.Toast.LENGTH_SHORT).show();}});
        }
        @JavascriptInterface public void sendFichier(String raw,boolean archive) {
            final String host=consoleIp;
            new Thread(()->{
                try {
                    if(!validIp(host)||!host.equals(consoleIp)||connectedPort!=RPI_PORT)throw new Exception("Conecte ao PKG Installer na porta 8080.");
                    if(raw==null||!raw.matches("https://1fichier\\.com/\\?[A-Za-z0-9_-]+"))throw new Exception("Link 1Fichier inválido.");
                    String destination="/data/decks-"+java.util.UUID.randomUUID().toString()+".rar";
                    JSONObject payload=new JSONObject().put("url",raw).put("use_alldebrid",false).put("use_realdebrid",false);
                    if(archive)payload.put("dest",destination);
                    else payload.put("enable_rpi",true).put("use_disk_cache",false);
                    HttpURLConnection c=(HttpURLConnection)new URL("http",host,RPI_PORT,archive?"/__local__/download_url":"/__local__/install_url").openConnection();
                    try {
                        c.setConnectTimeout(5000);c.setReadTimeout(90000);c.setInstanceFollowRedirects(false);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
                        try(OutputStream out=c.getOutputStream()){out.write(payload.toString().getBytes("UTF-8"));}
                        int code=c.getResponseCode();if(code!=200)throw new Exception("HTTP "+code);
                        JSONObject result=new JSONObject(readStream(c.getInputStream())).getJSONObject("result");
                        if(!result.optBoolean("success"))throw new Exception(result.optString("error","Solicitação recusada"));
                    }finally{c.disconnect();}
                    final String message=archive?"RAR na fila do PS4. Confira "+destination+" na interface web do PKG Installer após concluir. Extração e instalação manuais.":"Solicitação aceita. Confira o progresso no PS4.";
                    runOnUiThread(()->new android.app.AlertDialog.Builder(MainActivity.this).setTitle("1Fichier — experimental").setMessage(message).setPositiveButton("OK",null).show());
                }catch(Exception e){final String message=String.valueOf(e.getMessage()).replaceAll("https?://[^\\s]+","[URL omitida]");runOnUiThread(()->new android.app.AlertDialog.Builder(MainActivity.this).setTitle("1Fichier — erro").setMessage(message).setPositiveButton("OK",null).show());}
            }).start();
        }
        @JavascriptInterface public void sendMediaFire(String raw) {
            final String host=consoleIp;
            new Thread(()->{
                try {
                    if(!validIp(host)||!host.equals(consoleIp)||connectedPort!=RPI_PORT)throw new Exception("Conecte ao PKG Installer na porta 8080.");
                    android.net.Uri u=android.net.Uri.parse(raw==null?"":raw.trim());
                    String path=u.getEncodedPath();
                    if(!"https".equalsIgnoreCase(u.getScheme())||!("www.mediafire.com".equalsIgnoreCase(u.getHost())||"mediafire.com".equalsIgnoreCase(u.getHost()))||u.getUserInfo()!=null||u.getPort()!=-1||path==null||!path.matches("/file/[A-Za-z0-9_-]+/[^/]+(?i:\\.(?:pkg|rar|zip))(?:/file)?/?"))throw new Exception("Link MediaFire inválido. Use um arquivo PKG, RAR ou ZIP.");
                    path=path.replaceAll("/+$","").replaceFirst("/file$","");
                    String normalized="https://www.mediafire.com"+path+"/file";
                    boolean archive=path.toLowerCase(java.util.Locale.ROOT).endsWith(".rar");
                    String destination="/data/decks-"+java.util.UUID.randomUUID().toString()+".rar";
                    JSONObject payload=new JSONObject().put("url",normalized).put("use_alldebrid",false).put("use_realdebrid",false);
                    if(archive)payload.put("dest",destination);
                    else payload.put("enable_rpi",true).put("use_disk_cache",false);
                    HttpURLConnection c=(HttpURLConnection)new URL("http",host,RPI_PORT,archive?"/__local__/download_url":"/__local__/install_url").openConnection();
                    try {
                        c.setConnectTimeout(5000);c.setReadTimeout(60000);c.setInstanceFollowRedirects(false);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
                        try(OutputStream out=c.getOutputStream()){out.write(payload.toString().getBytes("UTF-8"));}
                        int code=c.getResponseCode();
                        if(code!=200)throw new Exception("HTTP "+code);
                        JSONObject result=new JSONObject(readStream(c.getInputStream())).getJSONObject("result");
                        if(!result.optBoolean("success"))throw new Exception(result.optString("error","Solicitação recusada"));
                    }finally{c.disconnect();}
                    final String message=archive?"RAR na fila do PS4. Aguarde a conclusão e confira o arquivo "+destination+" na interface web do PKG Installer. Extração e instalação ainda são manuais.":"Solicitação de instalação aceita. Confira o progresso no PS4.";
                    runOnUiThread(()->new android.app.AlertDialog.Builder(MainActivity.this).setTitle("MediaFire").setMessage(message).setPositiveButton("OK",null).show());
                }catch(Exception e){
                    final String message=String.valueOf(e.getMessage()).replaceAll("https?://[^\\s]+","[URL omitida]");
                    runOnUiThread(()->new android.app.AlertDialog.Builder(MainActivity.this).setTitle("MediaFire — erro").setMessage(message).setPositiveButton("OK",null).show());
                }
            }).start();
        }
        @JavascriptInterface public void testMochaNavigation() { runOnUiThread(() -> openHostingBrowser(android.net.Uri.parse("https://superpsx.com/"))); }
        @JavascriptInterface public void testHostingNavigation(String raw) {
            runOnUiThread(() -> {
                android.net.Uri page = hostingTestPage(raw);
                if (page == null) {
                    new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("Endereço não aceito")
                        .setMessage("Digite ou cole um endereço público HTTPS válido. Caminhos, nomes de arquivos, parâmetros e âncoras são aceitos. O envio ao PS4 continua sujeito à confirmação e às verificações de segurança.")
                        .setPositiveButton("OK",null).show();
                    return;
                }
                openHostingBrowser(page, true);
            });
        }
        @JavascriptInterface public void openHosting(String url) { runOnUiThread(() -> { android.net.Uri uri=android.net.Uri.parse(url==null?"":url); if("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost()!=null && validIp(consoleIp)) openHostingBrowser(uri); else new android.app.AlertDialog.Builder(MainActivity.this).setMessage("Conecte o PS4 e use um endereço HTTPS válido.").setPositiveButton("OK",null).show(); }); }
        @JavascriptInterface public void resolveToolAccent(String raw,int request) {
            if(raw==null||raw.length()>1024)return;
            new Thread(()->{
                HttpURLConnection connection=null;
                android.graphics.Bitmap bitmap=null,scaled=null;
                try{
                    URL u=new URL(raw);
                    if(!"https".equals(u.getProtocol())||!"github.com".equalsIgnoreCase(u.getHost())||u.getUserInfo()!=null||u.getPort()!=-1||u.getQuery()!=null||!u.getPath().matches("/deckps/PlayZone/releases/download/homebrew-[0-9a-fA-F-]{36}/icon0\\.png"))return;
                    for(int i=0;i<5;i++){
                        connection=(HttpURLConnection)u.openConnection();connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(5000);connection.setReadTimeout(8000);
                        int code=connection.getResponseCode();
                        if(code==200)break;
                        String next=connection.getHeaderField("Location");connection.disconnect();connection=null;
                        if(code<300||code>=400||next==null)return;
                        u=new URL(u,next);String host=u.getHost().toLowerCase(java.util.Locale.ROOT);
                        if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443)||!(host.equals("release-assets.githubusercontent.com")||host.equals("objects.githubusercontent.com")||host.equals("github-releases.githubusercontent.com")))return;
                    }
                    if(connection==null||connection.getResponseCode()!=200)return;
                    ByteArrayOutputStream out=new ByteArrayOutputStream();
                    try(InputStream in=connection.getInputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>4194304)return;out.write(buf,0,n);}}
                    byte[] bytes=out.toByteArray();android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();opts.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
                    if(opts.outWidth<=0||opts.outHeight<=0||opts.outWidth>8192||opts.outHeight>8192)return;
                    opts.inJustDecodeBounds=false;opts.inSampleSize=1;while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>128)opts.inSampleSize*=2;
                    bitmap=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);if(bitmap==null)return;scaled=android.graphics.Bitmap.createScaledBitmap(bitmap,32,32,true);
                    double[][] bins=new double[12][4];float[] hsv=new float[3];
                    for(int y=0;y<32;y++)for(int x=0;x<32;x++){int c=scaled.getPixel(x,y),r=Color.red(c),g=Color.green(c),b=Color.blue(c);int max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b)),delta=max-min;if(Color.alpha(c)<180||max<45||delta<28)continue;Color.colorToHSV(c,hsv);int idx=Math.min(11,(int)(hsv[0]/30));double w=delta*delta;bins[idx][0]+=w;bins[idx][1]+=r*w;bins[idx][2]+=g*w;bins[idx][3]+=b*w;}
                    double[] best=bins[0];for(double[] bin:bins)if(bin[0]>best[0])best=bin;if(best[0]<=0)return;
                    double peak=Math.max(best[1],Math.max(best[2],best[3]));String rgb=Math.round(35+best[1]/peak*195)+","+Math.round(35+best[2]/peak*195)+","+Math.round(35+best[3]/peak*195);
                    runOnUiThread(()->{if(!isDestroyed()&&webView!=null)webView.evaluateJavascript("window.dkToolAccent&&window.dkToolAccent("+request+","+JSONObject.quote(rgb)+")",null);});
                }catch(Exception ignored){}finally{if(connection!=null)connection.disconnect();if(scaled!=null&&scaled!=bitmap)scaled.recycle();if(bitmap!=null)bitmap.recycle();}
            },"Decks-IconAccent").start();
        }
        @JavascriptInterface public void openOfficialLink(String url) {
            runOnUiThread(() -> { try {
                android.net.Uri uri = android.net.Uri.parse(url);
                if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null) return;
                startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, uri));
            } catch (Exception e) { android.widget.Toast.makeText(MainActivity.this,"Não foi possível abrir o link.",android.widget.Toast.LENGTH_SHORT).show(); } });
        }
        @JavascriptInterface public void testBrowser() { runOnUiThread(() -> new android.app.AlertDialog.Builder(MainActivity.this).setTitle("Teste de download").setItems(new String[]{"Abrir navegador","Baixar Apollo no PS4"},(d,i)->{if(i==0) browserTest(); else new Thread(()->{try{queueTest(consoleIp,"https://github.com/bucanero/apollo-ps4/releases/latest/download/IV0000-APOL00004_00-APOLLO0000000PS4.pkg");}catch(Exception e){runOnUiThread(()->new android.app.AlertDialog.Builder(MainActivity.this).setMessage(e.getMessage()).setPositiveButton("OK",null).show());}}).start();}).show()); }
        @JavascriptInterface public void setPairingToken(String token) { pairingToken = token == null ? "" : token.trim(); }

        // Persist the last valid online catalog independently of the bundled APK.
        private final android.util.AtomicFile catalogCache = new android.util.AtomicFile(
            new java.io.File(MainActivity.this.getFilesDir(), "decks-catalog.json"));
        private long lastCatalogApiAttempt = -75000L;
        private String currentCatalogFingerprint = "";
        private final java.util.LinkedHashSet<String> oldCatalogFingerprints = new java.util.LinkedHashSet<>();

        private String catalogFingerprint(JSONArray catalog) throws Exception {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(
                catalog.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP);
        }

        private void rememberCatalog(JSONArray catalog, String fingerprint) {
            if (!currentCatalogFingerprint.isEmpty() && !currentCatalogFingerprint.equals(fingerprint)) {
                oldCatalogFingerprints.add(currentCatalogFingerprint);
                while (oldCatalogFingerprints.size() > 24) {
                    java.util.Iterator<String> it = oldCatalogFingerprints.iterator();
                    it.next(); it.remove();
                }
            }
            oldCatalogFingerprints.remove(fingerprint);
            currentCatalogFingerprint = fingerprint;
            cacheCatalog(catalog);
        }

        @JavascriptInterface
        public void syncCatalog() { syncCatalogInternal(false); }

        @JavascriptInterface
        public void syncCatalogFresh() { syncCatalogInternal(true); }

        private JSONArray fetchCatalog(String address, boolean api) throws Exception {
            HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
            try {
                conn.setConnectTimeout(7000);
                conn.setReadTimeout(10000);
                conn.setUseCaches(false);
                conn.setRequestProperty("Cache-Control", "no-cache");
                conn.setRequestProperty("Pragma", "no-cache");
                conn.setRequestProperty("User-Agent", "Decks-Android");
                if (api) conn.setRequestProperty("Accept", "application/vnd.github.raw+json");
                if (conn.getResponseCode() != 200) throw new java.io.IOException("Catalog HTTP " + conn.getResponseCode());
                try (java.io.InputStream in = conn.getInputStream()) {
                    String body = readStream(in);
                    JSONArray result;
                    if (api && body.trim().startsWith("{")) {
                        JSONObject envelope = new JSONObject(body);
                        if (!"base64".equals(envelope.optString("encoding"))) throw new java.io.IOException("Invalid catalog encoding");
                        result = new JSONArray(new String(android.util.Base64.decode(envelope.getString("content"), android.util.Base64.DEFAULT), java.nio.charset.StandardCharsets.UTF_8));
                    } else {
                        result = new JSONArray(body);
                    }
                    for (int i = 0; i < result.length(); i++) {
                        JSONObject game = result.getJSONObject(i);
                        if (game.optString("name", game.optString("title", "")).trim().isEmpty())
                            throw new java.io.IOException("Invalid catalog entry");
                    }
                    return result;
                }
            } finally { conn.disconnect(); }
        }

        private void cacheCatalog(JSONArray catalog) {
            java.io.FileOutputStream out = null;
            try {
                out = catalogCache.startWrite();
                out.write(catalog.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                catalogCache.finishWrite(out);
            } catch (Exception e) {
                if (out != null) catalogCache.failWrite(out);
                android.util.Log.w("PlayZone", "Catalog cache write", e);
            }
        }

        private void syncCatalogInternal(boolean fresh) {
            new Thread(() -> {
                JSONObject event = new JSONObject();
                synchronized (catalogCache) {
                    try {
                        long now = android.os.SystemClock.elapsedRealtime();
                        JSONArray catalog = null;
                        boolean authoritative = false;
                        if (currentCatalogFingerprint.isEmpty()) {
                            try {
                                currentCatalogFingerprint = catalogFingerprint(
                                    new JSONArray(readStream(catalogCache.openRead())));
                            } catch (Exception ignored) {}
                        }
                        // Keep API requests within the anonymous rate limit. Between them,
                        // check the public raw catalog instead of reporting a skipped poll.
                        if (now - lastCatalogApiAttempt >= 75000L) {
                            lastCatalogApiAttempt = now;
                            try {
                                catalog = fetchCatalog("https://api.github.com/repos/deckps/PlayZone/contents/app/src/main/assets/games.json?ref=main&t=" + System.currentTimeMillis(), true);
                                authoritative = true;
                            } catch (Exception e) {
                                android.util.Log.w("PlayZone", "Direct catalog unavailable; using raw", e);
                            }
                        }
                        if (catalog == null) catalog = fetchCatalog("https://raw.githubusercontent.com/deckps/PlayZone/main/app/src/main/assets/games.json?t=" + System.currentTimeMillis(), false);
                        String fingerprint = catalogFingerprint(catalog);
                        if (fingerprint.equals(currentCatalogFingerprint)) {
                            event.put("unchanged", true);
                        } else if (!authoritative && oldCatalogFingerprints.contains(fingerprint)) {
                            // Ignore a previously seen stale CDN snapshot. An authoritative
                            // API response can still accept an intentional catalog rollback.
                            event.put("unchanged", true);
                        } else {
                            rememberCatalog(catalog, fingerprint);
                            event.put("games", catalog);
                        }
                    } catch (Exception e) {
                        android.util.Log.e("PlayZone", "Catalog sync", e);
                    }
                }
                emit("onCatalogSynced", event);
            }).start();
        }

        @JavascriptInterface
        public String getGames() {
            synchronized (catalogCache) {
                try {
                    return new JSONArray(readStream(catalogCache.openRead())).toString();
                } catch (Exception ignored) {
                    try {
                        return readStream(getAssets().open("games.json"));
                    } catch (Exception e) {
                        return "[]";
                    }
                }
            }
        }

        @JavascriptInterface
        public void connect(String ip, String port) {

            new Thread(() -> {

                consoleIp = "";

                try {

                    String host = ip.trim();

                    if (!validIp(host)) {

                        throw new Exception(
                            "Endereco IP invalido."
                        );
                    }

                    updateStatus(
                        "Conectando ao PS4..."
                    );

                    connectedPort = 0;
                    for (int candidate : new int[]{RPI_PORT, ORIGINAL_RPI_PORT}) {
                        try (Socket socket = new Socket()) {
                            socket.connect(new InetSocketAddress(host, candidate), 2500);
                            connectedPort = candidate;
                            break;
                        } catch (java.io.IOException ignored) {}
                    }
                    if (connectedPort == 0) throw new Exception("Nenhum instalador encontrado nas portas 8080 e 12801.");
                    pairingToken = "";
                    consoleIp = host;

                    updateStatus(
                        "PS4 conectado (porta " + connectedPort + ")."
                    );

                } catch (Exception e) {

                    consoleIp = "";

                    updateStatus("Erro ao conectar: " + e.getMessage());
                }

            }).start();
        }

        @JavascriptInterface
        public void disconnect() {

            consoleIp = "";

            updateStatus("Desconectado");
        }

        @JavascriptInterface
        public void installRemote(
            String ip,
            String pkgUrl
        ) {

            new Thread(() -> {

                try {

                    String host = ip.trim();

                    if (!validIp(host)) {

                        throw new Exception(
                            "Endereco IP invalido."
                        );
                    }

                    if (!host.equals(consoleIp)) {

                        throw new Exception(
                            "Conecte seu PS4 primeiro."
                        );
                    }

                    queueTest(host,pkgUrl.trim());

                } catch (Exception e) {

                    updateRemoteStatus(
                        "Erro PlayZone: " + e.getMessage()
                    );
                }

            }).start();
        }

        @JavascriptInterface
        public void controlDownload(String ip, String action) {
            new Thread(() -> {
                JSONObject event = new JSONObject();
                try {
                    event.put("action", action);
                    event.put("ip", ip);
                    if (!ip.equals(consoleIp) || !validIp(ip)) throw new Exception("Console desconectado");
                    if (!"pause".equals(action) && !"resume".equals(action) && !"cancel".equals(action))
                        throw new Exception("Comando invalido");
                    if(activeJob<0) throw new Exception("Nenhuma tarefa ativa");
                    if("cancel".equals(action)) throw new Exception("Remova a tarefa pelo console.");
                    api(ip,"/api/job","id="+activeJob+"&op="+enc(action));
                    event.put("ok",true);
                } catch (Exception e) {
                    try { event.put("ok", false); event.put("message", e.getMessage()); } catch (Exception ignored) {}
                }
                emit("onDownloadControl", event);
            }).start();
        }

        @JavascriptInterface
        public void getTaskProgress(
            String ip,
            int taskId
        ) {

            new Thread(() -> {

                JSONObject event = new JSONObject();

                try {

                    String host = ip.trim();

                    event.put("task_id", taskId);
                    event.put("ip", host);

                    if (!validIp(host)
                        || !host.equals(consoleIp)
                        || taskId < 0) {

                        throw new Exception(
                            "Console desconectado."
                        );
                    }

                    JSONArray list=jobs(host);
                    JSONObject progress=null;
                    for(int k=0;k<list.length();k++){JSONObject item=list.getJSONObject(k);if(item.optInt("id",-1)==taskId){progress=item;break;}}
                    if(progress==null) throw new Exception("Tarefa nao encontrada");
                    long total=progress.optLong("size"), done=progress.optLong("done"), speed=progress.optLong("speed");
                    event.put("available",true);
                    event.put("total",total);event.put("downloaded",done);
                    event.put("percent",total>0?(int)Math.min(100,100.0*done/total):0);
                    event.put("remaining",speed>0?Math.max(0,total-done)/speed:-1);
                    event.put("speed",speed);event.put("state",progress.optString("state").toLowerCase(java.util.Locale.ROOT));
                    event.put("verified",progress.optBoolean("complete"));event.put("installing",progress.optInt("ipct",-1));event.put("error",0);
                    event.put(
                        "timestamp",
                        System.currentTimeMillis()
                    );

                } catch (Exception e) {

                    try {

                        event.put("available", false);

                        event.put(
                            "message",
                            "Aguardando atualizacao do console."
                        );

                    } catch (Exception ignored) {}
                }

                emit("onTaskProgress", event);

            }).start();
        }
    }

    private void emit(
        String callback,
        JSONObject data
    ) {

        runOnUiThread(() -> {

            webView.evaluateJavascript(

                "(function(){"
                + "if(typeof " + callback
                + "==='function'){"
                + callback + "("
                + data.toString()
                + ");}})()",

                null
            );
        });
    }

    private void updateStatus(String message) {

        runOnUiThread(() -> {

            webView.evaluateJavascript(

                "(function(){"
                + "var s=document.getElementById('status');"
                + "if(s)s.textContent="
                + JSONObject.quote(message)
                + ";})()",

                null
            );
        });
    }

    private void updateRemoteStatus(String message) {

        runOnUiThread(() -> {

            webView.evaluateJavascript(

                "(function(){"
                + "if(typeof onRemoteStatus==='function'){"
                + "onRemoteStatus("
                + JSONObject.quote(message)
                + ");}})()",

                null
            );
        });
    }
                        }
