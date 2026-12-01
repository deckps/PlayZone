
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

    private JSONObject requestRpi(
        String host,
        String endpoint,
        JSONObject body,
        int timeout
    ) throws Exception {

        HttpURLConnection conn = null;

        try {

            URL url = new URL(
                "http",
                host,
                RPI_PORT,
                endpoint
            );

            conn = (HttpURLConnection)
                url.openConnection();

            conn.setRequestMethod("POST");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(timeout);
            conn.setInstanceFollowRedirects(false);
            conn.setDoOutput(true);

            conn.setRequestProperty(
                "Content-Type",
                "application/json"
            );

            byte[] payload = body.toString()
                .replace("\\/", "/")
                .getBytes("UTF-8");

            conn.setFixedLengthStreamingMode(
                payload.length
            );

            try (
                OutputStream output =
                    conn.getOutputStream()
            ) {

                output.write(payload);
                output.flush();
            }

            int code = conn.getResponseCode();

            String response = readStream(
                code >= 400
                    ? conn.getErrorStream()
                    : conn.getInputStream()
            );

            JSONObject result =
                parseRpiResponse(response);

            if (
                code < 200 || code >= 300 ||
                !"success".equalsIgnoreCase(
                    result.optString("status")
                )
            ) {

                throw new Exception(
                    result.optString(
                        "error",
                        result.optString(
                            "error_code",
                            response
                        )
                    )
                );
            }

            return result;

        } finally {

            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    public class ConsoleBridge {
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

                    try (Socket socket = new Socket()) {

                        socket.connect(
                            new InetSocketAddress(
                                host, RPI_PORT
                            ),
                            5000
                        );
                    }

                    consoleIp = host;

                    updateStatus(
                        "PS4 conectado com sucesso!"
                    );

                } catch (Exception e) {

                    consoleIp = "";

                    updateStatus(
                        "Erro ao conectar. Abra o RPI no PS4."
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

                    URL source = new URL(
                        pkgUrl.trim()
                    );

                    String protocol =
                        source.getProtocol();

                    if (
                        (!"http".equalsIgnoreCase(protocol)
                        && !"https".equalsIgnoreCase(protocol))
                        || source.getHost().isEmpty()
                        || source.getUserInfo() != null
                    ) {

                        throw new Exception(
                            "Endereco do pacote invalido."
                        );
                    }

                    updateRemoteStatus(
                        "Enviando solicitacao ao PS4..."
                    );

                    JSONObject body = new JSONObject();

                    body.put("type", "direct");

                    JSONArray packages = new JSONArray();

                    packages.put(
                        source.toExternalForm()
                    );

                    body.put("packages", packages);

                    JSONObject result = requestRpi(
                        host,
                        "/api/install",
                        body,
                        30000
                    );

                    int taskId = result.optInt(
                        "task_id", -1
                    );

                    String title = result.optString(
                        "title", ""
                    );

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
                        "Erro RPI: " + e.getMessage()
                    );
                }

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

                    JSONObject body =
                        new JSONObject();

                    body.put("task_id", taskId);

                    JSONObject progress = requestRpi(
                        host,
                        "/api/get_task_progress",
                        body,
                        8000
                    );

                    long total = progress.optLong(
                        "length_total", 0
                    );

                    long downloaded = progress.optLong(
                        "transferred_total", 0
                    );

                    if (total <= 0) {

                        total = progress.optLong(
                            "length", 0
                        );

                        downloaded = progress.optLong(
                            "transferred", 0
                        );
                    }

                    int percent = total > 0
                        ? (int) Math.min(
                            100,
                            Math.max(
                                0,
                                downloaded * 100.0 / total
                            )
                        )
                        : -1;

                    event.put("available", true);

                    event.put("total", total);
                    event.put("downloaded", downloaded);
                    event.put("percent", percent);

                    event.put(
                        "remaining",
                        progress.optLong(
                            "rest_sec_total",
                            progress.optLong("rest_sec", -1)
                        )
                    );

                    event.put(
                        "preparing",
                        progress.optInt(
                            "preparing_percent", -1
                        )
                    );

                    event.put(
                        "installing",
                        progress.optInt(
                            "local_copy_percent", -1
                        )
                    );

                    event.put(
                        "error",
                        progress.optLong("error", 0)
                    );

                    event.put(
                        "bits",
                        progress.optLong("bits", 0)
                    );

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
