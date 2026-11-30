package com.playzone.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.JavascriptInterface;

import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPReply;
import org.json.JSONObject;

public class MainActivity extends Activity {

    private WebView webView;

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
        webView.setBackgroundColor(
            Color.parseColor("#101014")
        );

        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.setWebViewClient(new WebViewClient());

        webView.addJavascriptInterface(
            new ConsoleBridge(), "PlayZone"
        );

        setContentView(webView);

        webView.loadUrl(
            "file:///android_asset/index.html"
        );
    }

    public class ConsoleBridge {

        @JavascriptInterface
        public void connect(String ip, String port) {

            new Thread(() -> {

                FTPClient ftp = new FTPClient();

                try {
                    ftp.setConnectTimeout(5000);
                    ftp.setDefaultTimeout(5000);

                    int ftpPort = Integer.parseInt(port);

                    ftp.connect(ip.trim(), ftpPort);

                    if (!FTPReply.isPositiveCompletion(
                        ftp.getReplyCode())) {
                        updateStatus("Console recusou a conexão.");
                        return;
                    }

                    if (!ftp.login("anonymous", "")) {
                        updateStatus("Falha na autenticação FTP.");
                        return;
                    }

                    ftp.enterLocalPassiveMode();

                    updateStatus("PS4 conectado com sucesso!");

                } catch (Exception e) {

                    updateStatus(
                        "Falha na conexão: " + e.getMessage()
                    );

                } finally {

                    try {
                        if (ftp.isConnected()) {
                            ftp.disconnect();
                        }
                    } catch (Exception ignored) {
                    }
                }

            }).start();
        }
    }

    private void updateStatus(String message) {

        runOnUiThread(() ->
            webView.evaluateJavascript(
                "document.getElementById('status').textContent = "
                + JSONObject.quote(message) + ";",
                null
            )
        );
    }
}
