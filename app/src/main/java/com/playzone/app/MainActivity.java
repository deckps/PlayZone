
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
    private static final int RPI_PORT = 12800;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        getWindow().setStatusBarColor(
            Color.parseColor("#101014")
        );

        getWindow().setNavigationBarColor(
            Color.parseColor("#101014")
        );

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);

        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);

        webView.setWebChromeClient(
            new WebChromeClient()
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

    private boolean isAdvertisingHost(String url) {
        String host = android.net.Uri.parse(url).getHost();
        if (host == null) return false;
        host = host.toLowerCase(java.util.Locale.ROOT);
        String[] domains = {"doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adnxs.com", "adform.net", "popads.net", "popcash.net", "propellerads.com",
            "adsterra.com", "exoclick.com", "trafficjunky.net", "adservice.google.com"};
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
                WebView browser = new WebView(this);
                browser.getSettings().setJavaScriptEnabled(true);
                browser.getSettings().setDomStorageEnabled(true);
                browser.getSettings().setAllowFileAccess(false);
                browser.getSettings().setAllowContentAccess(false);
                android.webkit.CookieManager.getInstance().setAcceptCookie(true);
                final java.util.concurrent.atomic.AtomicBoolean shield = new java.util.concurrent.atomic.AtomicBoolean(true);
                browser.getSettings().setSupportMultipleWindows(true);
                browser.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
                browser.setWebChromeClient(new WebChromeClient() {
                    @Override public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, android.os.Message resultMsg) {
                        if (shield.get() && !isUserGesture) return false;
                        WebView popup = new WebView(MainActivity.this);
                        popup.getSettings().setJavaScriptEnabled(true);
                        popup.getSettings().setAllowFileAccess(false);
                        popup.getSettings().setAllowContentAccess(false);
                        android.app.Dialog tab = new android.app.Dialog(MainActivity.this);
                        android.widget.LinearLayout panel = new android.widget.LinearLayout(MainActivity.this);
                        panel.setOrientation(android.widget.LinearLayout.VERTICAL);
                        android.widget.Button closeTab = new android.widget.Button(MainActivity.this);
                        closeTab.setText("Fechar aba");
                        closeTab.setOnClickListener(v -> tab.dismiss());
                        panel.addView(closeTab);
                        panel.addView(popup, new android.widget.LinearLayout.LayoutParams(-1,0,1));
                        popup.setWebViewClient(new WebViewClient() {
                            @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v, android.webkit.WebResourceRequest request) {
                            if (shield.get() && isAdvertisingHost(request.getUrl().toString()))
                                return new android.webkit.WebResourceResponse("text/plain", "UTF-8", new java.io.ByteArrayInputStream(new byte[0]));
                            return super.shouldInterceptRequest(v, request);
                        }
                        @Override public boolean shouldOverrideUrlLoading(WebView v, String u) {
                                return !"https".equalsIgnoreCase(android.net.Uri.parse(u).getScheme())
                                    || (shield.get() && isAdvertisingHost(u));
                            }
                        });
                        tab.setContentView(panel);
                        tab.setOnDismissListener(v -> { popup.stopLoading(); popup.destroy(); });
                        tab.show();
                        tab.getWindow().setLayout(-1,-1);
                        ((WebView.WebViewTransport) resultMsg.obj).setWebView(popup);
                        resultMsg.sendToTarget();
                        return true;
                    }
                });
                browser.setWebViewClient(new WebViewClient() {
                    @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v, android.webkit.WebResourceRequest request) {
                            if (shield.get() && isAdvertisingHost(request.getUrl().toString()))
                                return new android.webkit.WebResourceResponse("text/plain", "UTF-8", new java.io.ByteArrayInputStream(new byte[0]));
                            return super.shouldInterceptRequest(v, request);
                        }
                        @Override public boolean shouldOverrideUrlLoading(WebView v, String u) {
                        return !"https".equalsIgnoreCase(android.net.Uri.parse(u).getScheme())
                                    || (shield.get() && isAdvertisingHost(u));
                    }
                });
                android.app.Dialog dialog = new android.app.Dialog(this);
                android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
                layout.setOrientation(android.widget.LinearLayout.VERTICAL);
                android.widget.Button close = new android.widget.Button(this);
                close.setText("Voltar para Dark Store");
                close.setOnClickListener(v -> dialog.dismiss());
                layout.addView(close);
                android.widget.LinearLayout toolbar = new android.widget.LinearLayout(this);
                android.widget.Button back = new android.widget.Button(this);
                back.setText("Voltar");
                back.setOnClickListener(v -> { if (browser.canGoBack()) browser.goBack(); });
                toolbar.addView(back, new android.widget.LinearLayout.LayoutParams(0,-2,1));
                android.widget.Button toggle = new android.widget.Button(this);
                toggle.setText("Shield ON");
                toggle.setOnClickListener(v -> {
                    shield.set(!shield.get());
                    toggle.setText(shield.get() ? "Shield ON" : "Shield OFF");
                });
                toolbar.addView(toggle, new android.widget.LinearLayout.LayoutParams(0,-2,1));
                layout.addView(toolbar);
                dialog.setOnKeyListener((browserDialog,key,event) -> {
                    if (key != android.view.KeyEvent.KEYCODE_BACK) return false;
                    if (event.getAction() == android.view.KeyEvent.ACTION_UP && browser.canGoBack()) browser.goBack();
                    return true;
                });
                layout.addView(browser, new android.widget.LinearLayout.LayoutParams(-1,0,1));
                browser.setDownloadListener((url,agent,disposition,mime,length) -> runOnUiThread(() ->
                    new android.app.AlertDialog.Builder(this).setTitle("Download identificado")
                    .setMessage("O navegador detectou uma solicitacao de download. Nenhum arquivo foi salvo. Envio ao PS4 ainda indisponivel.")
                    .setPositiveButton("OK",null).show()));
                dialog.setContentView(layout);
                dialog.setOnDismissListener(v -> { browser.stopLoading(); browser.destroy(); });
                dialog.show();
                dialog.getWindow().setLayout(-1,-1);
                browser.loadUrl(uri.toString());
            }).show();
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
    private JSONObject requestInstaller(String host, String endpoint, String method) throws Exception {
        if (!validIp(host)) throw new Exception("IP invalido");
        HttpURLConnection conn = (HttpURLConnection) new URL("http", host, RPI_PORT, endpoint).openConnection();
        try {
            conn.setRequestMethod(method);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(10000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("X-PlayZone-Token", pairingToken);
            int code = conn.getResponseCode();
            String raw = readStream(code >= 400 ? conn.getErrorStream() : conn.getInputStream());
            if (code < 200 || code >= 300) throw new Exception(raw);
            return new JSONObject(raw);
        } finally { conn.disconnect(); }
    }

    public class ConsoleBridge {
        @JavascriptInterface public void testBrowser() { runOnUiThread(() -> browserTest()); }
        @JavascriptInterface public void setPairingToken(String token) { pairingToken = token == null ? "" : token.trim(); }

        @JavascriptInterface
        public void syncCatalog() {
            new Thread(() -> {
                HttpURLConnection conn = null;
                try {
                    URL url = new URL(
                        "https://raw.githubusercontent.com/nicolasantosps-dev/PlayZone/main/app/src/main/assets/games.json?t="
                        + System.currentTimeMillis()
                    );
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(15000);
                    conn.setUseCaches(false);
                    if (conn.getResponseCode() != 200) return;
                    JSONArray catalog = new JSONArray(
                        readStream(conn.getInputStream())
                    );
                    JSONObject event = new JSONObject();
                    event.put("games", catalog);
                    emit("onCatalogSynced", event);
                } catch (Exception e) {
                    android.util.Log.e("PlayZone", "Catalog sync", e);
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }).start();
        }


        @JavascriptInterface
        public String getGames() {

            try {

                return readStream(
                    getAssets().open("games.json")
                );

            } catch (Exception e) {
                return "[]";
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

                    JSONObject hello = requestInstaller(host, "/", "GET");
                    if (!"Dark PKG Installer".equals(hello.optString("name")))
                        throw new Exception("Dark PKG Installer necessario");
                    pairingToken = "";
                    consoleIp = host;

                    updateStatus(
                        "PS4 conectado com sucesso!"
                    );

                } catch (Exception e) {

                    consoleIp = "";

                    updateStatus(
                        "Erro ao conectar. Abra o Dark PKG Installer e confira o IP e a rede."
                    );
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

                    URL source = new URL(pkgUrl.trim());
                    String file = source.getPath();
                    boolean externalTest = "https://fsn1-speed.hetzner.com/100MB.bin".equals(pkgUrl.trim());
                    if (externalTest) file = "/test-100mb.bin";
                    if ("https://fsn1-speed.hetzner.com/1GB.bin".equals(pkgUrl.trim())) { externalTest = true; file = "/test-1gb.bin"; }
                    if (!externalTest && (!"https".equals(source.getProtocol()) || !"playzonestore.pages.dev".equals(source.getHost()) ||
                        !("/test.txt".equals(file) || "/test-8mb.bin".equals(file))))
                        throw new Exception("Somente arquivos de teste autorizados nesta versao.");
                    JSONObject capabilities = requestInstaller(host, "/", "GET");
                    if (!capabilities.optBoolean("downloads", false)) throw new Exception("Downloads ainda nao disponiveis no Dark PKG Installer.");
                    JSONObject current = requestInstaller(host, "/progress", "GET");
                    String state = current.optString("state");
                    if ("downloading".equals(state) || "paused".equals(state) || "cancelling".equals(state))
                        throw new Exception("Aguarde o download atual.");
                    updateRemoteStatus("Enviando solicitacao ao PS4...");
                    JSONObject result = requestInstaller(host, "/download?file=" + file.substring(1), "POST");
                    if (!"success".equals(result.optString("status"))) throw new Exception(result.toString());
                    int taskId = 1;
                    String title = file.substring(1);

                    JSONObject task = new JSONObject();

                    task.put("task_id", taskId);
                    task.put("title", title);
                    task.put("ip", host);

                    emit("onRemoteTask", task);

                    updateRemoteStatus(
                        "Solicitacao aceita pelo PS4!"
                    );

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
                    JSONObject result = requestInstaller(ip, "/" + action, "POST");
                    event.put("ok", "success".equals(result.optString("status")));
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

                    JSONObject progress = requestInstaller(host, "/progress", "GET");
                    event.put("available", true);
                    event.put("total", progress.optLong("total", 0));
                    event.put("downloaded", progress.optLong("downloaded", 0));
                    event.put("percent", progress.optInt("progress", -1));
                    event.put("remaining", progress.optDouble("eta_seconds", -1));
                    event.put("speed", progress.optDouble("speed", 0));
                    event.put("state", progress.optString("state"));
                    event.put("verified", progress.optBoolean("verified"));
                    event.put("installing", -1);
                    event.put("error", progress.optLong("error", 0));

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
