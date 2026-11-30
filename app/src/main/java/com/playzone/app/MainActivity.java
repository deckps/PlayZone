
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

        webView.setWebChromeClient(new WebChromeClient());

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
            throw new Exception("Resposta indisponivel.");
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

    public class ConsoleBridge {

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
            String ip, String pkgUrl
        ) {

            new Thread(() -> {

                HttpURLConnection conn = null;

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

                    String protocol = source.getProtocol();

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

                    URL endpoint = new URL(
                        "http",
                        host,
                        RPI_PORT,
                        "/api/install"
                    );

                    conn = (HttpURLConnection)
                        endpoint.openConnection();

                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(30000);
                    conn.setInstanceFollowRedirects(false);
                    conn.setDoOutput(true);

                    conn.setRequestProperty(
                        "Content-Type",
                        "application/json"
                    );

                    JSONObject body = new JSONObject();

                    body.put("type", "direct");

                    JSONArray packages = new JSONArray();

                    packages.put(source.toExternalForm());

                    body.put("packages", packages);

                    try (
                        OutputStream output =
                            conn.getOutputStream()
                    ) {

                        output.write(
                            body.toString().getBytes("UTF-8")
                        );
                    }

                    int code = conn.getResponseCode();

                    String response = readStream(
                        code >= 400
                            ? conn.getErrorStream()
                            : conn.getInputStream()
                    );

                    JSONObject result =
                        new JSONObject(response);

                    if (
                        code >= 200 && code < 300
                        && "success".equalsIgnoreCase(
                            result.optString("status")
                        )
                    ) {

                        updateRemoteStatus(
                            "Solicitacao aceita pelo PS4!"
                        );

                    } else {

                        updateRemoteStatus(
                            "Erro RPI: "
                            + result.optString(
                                "error", response
                            )
                        );
                    }

                } catch (Exception e) {

                    updateRemoteStatus(
                        "Erro RPI: " + e.getMessage()
                    );

                } finally {

                    if (conn != null) {
                        conn.disconnect();
                    }
                }

            }).start();
        }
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
