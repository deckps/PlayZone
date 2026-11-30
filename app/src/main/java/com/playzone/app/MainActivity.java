
package com.playzone.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.content.Intent;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.widget.Toast;
import android.app.AlertDialog;

import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPReply;
import org.apache.commons.net.ftp.FTP;
import org.json.JSONObject;
import org.json.JSONArray;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;
import java.net.URL;
import java.net.HttpURLConnection;

public class MainActivity extends Activity {

    private WebView webView;
    private volatile String consoleIp = "";
    private volatile int consolePort = 2121;
    private volatile boolean cancelled = false;
    private volatile boolean transferring = false;
    private boolean errorShown = false;

    private static final int PICK_PKG = 100;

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

        webView.setWebChromeClient(new WebChromeClient() {

            @Override
            public boolean onConsoleMessage(ConsoleMessage message) {

                android.util.Log.d(
                    "PlayZoneJS",
                    message.message()
                );

                if (message.messageLevel() ==
                    ConsoleMessage.MessageLevel.ERROR) {

                    showError(
                        message.message()
                        + "\nLinha: "
                        + message.lineNumber()
                    );
                }

                return true;
            }
        });

        webView.setWebViewClient(new WebViewClient() {

            @Override
            public boolean shouldOverrideUrlLoading(
                WebView view, String url
            ) {
                return true;
            }

            @Override
            public void onPageFinished(
                WebView view, String url
            ) {
                super.onPageFinished(view, url);

                view.evaluateJavascript(
                    "(function(){"
                    + "return JSON.stringify({"
                    + "navigation:typeof showPage,"
                    + "connection:typeof connectPS4,"
                    + "bridge:typeof PlayZone"
                    + "});"
                    + "})()",

                    result -> {

                        Toast.makeText(
                            MainActivity.this,
                            "Diagnostico: " + result,
                            Toast.LENGTH_LONG
                        ).show();

                        if (result != null &&
                            result.contains("undefined")) {

                            showError(
                                "Funcoes JavaScript ausentes:\n"
                                + result
                            );
                        }
                    }
                );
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

    private void showError(String message) {

        runOnUiThread(() -> {

            if (errorShown || isFinishing()) return;

            errorShown = true;

            new AlertDialog.Builder(this)
                .setTitle("PlayZone - Diagnostico")
                .setMessage(message)
                .setPositiveButton("OK", (dialog, which) -> {
                    errorShown = false;
                })
                .setOnCancelListener(dialog -> {
                    errorShown = false;
                })
                .show();
        });
    }

    public class ConsoleBridge {

        @JavascriptInterface
        public String getGames() {

            try (
                InputStream input =
                    getAssets().open("games.json");

                ByteArrayOutputStream output =
                    new ByteArrayOutputStream()
            ) {

                byte[] buffer = new byte[4096];
                int count;

                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }

                return output.toString("UTF-8");

            } catch (Exception e) {

                android.util.Log.e(
                    "PlayZone",
                    "Erro ao carregar catalogo",
                    e
                );

                return "[]";
            }
        }

        @JavascriptInterface
        public void connect(String ip, String port) {

            new Thread(() -> {

                FTPClient ftp = new FTPClient();

                try {

                    int p = Integer.parseInt(port);

                    ftp.setConnectTimeout(5000);
                    ftp.setDefaultTimeout(5000);

                    ftp.connect(ip.trim(), p);

                    if (!FTPReply.isPositiveCompletion(
                        ftp.getReplyCode()
                    )) {
                        throw new Exception(
                            "Conexao recusada."
                        );
                    }

                    if (!ftp.login("anonymous", "")) {
                        throw new Exception(
                            "Falha na autenticacao."
                        );
                    }

                    consoleIp = ip.trim();
                    consolePort = p;

                    updateStatus(
                        "PS4 conectado com sucesso!"
                    );

                } catch (Exception e) {

                    consoleIp = "";

                    updateStatus(
                        "Erro: " + e.getMessage()
                    );

                } finally {
                    disconnect(ftp);
                }

            }).start();
        }

        @JavascriptInterface
        public void selectPkg() {

            runOnUiThread(() -> {

                if (consoleIp.isEmpty()) {

                    updateStatus(
                        "Conecte ao PS4 primeiro."
                    );

                    return;
                }

                if (transferring) return;

                Intent intent = new Intent(
                    Intent.ACTION_OPEN_DOCUMENT
                );

                intent.setType("*/*");

                intent.addCategory(
                    Intent.CATEGORY_OPENABLE
                );

                startActivityForResult(
                    intent, PICK_PKG
                );
            });
        }

        @JavascriptInterface
        public void cancelTransfer() {
            cancelled = true;
        }

        @JavascriptInterface
        public void installRemote(String ip, String pkgUrl) {

            new Thread(() -> {

                HttpURLConnection conn = null;

                try {

                    String host = ip.trim();

                    if (!host.matches(
                        "[0-9]{1,3}(\\.[0-9]{1,3}){3}"
                    )) {
                        throw new Exception(
                            "Informe o IP do PS4."
                        );
                    }

                    for (String part : host.split("\\.")) {
                        if (Integer.parseInt(part) > 255) {
                            throw new Exception("IP invalido.");
                        }
                    }

                    URL source = new URL(pkgUrl.trim());

                    if (!"http".equalsIgnoreCase(
                        source.getProtocol()
                    ) || source.getHost().isEmpty()
                      || source.getUserInfo() != null) {

                        throw new Exception(
                            "Use um link HTTP direto compativel."
                        );
                    }

                    updateRemoteStatus(
                        "Enviando solicitacao ao PS4..."
                    );

                    URL endpoint = new URL(
                        "http", host, 12800, "/api/install"
                    );

                    conn = (HttpURLConnection)
                        endpoint.openConnection();

                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(30000);
                    conn.setInstanceFollowRedirects(false);
                    conn.setDoOutput(true);

                    conn.setRequestProperty(
                        "Content-Type", "application/json"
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

                    InputStream response = code >= 400
                        ? conn.getErrorStream()
                        : conn.getInputStream();

                    if (response == null) {
                        throw new Exception(
                            "PS4 sem resposta."
                        );
                    }

                    ByteArrayOutputStream result =
                        new ByteArrayOutputStream();

                    try (InputStream input = response) {

                        byte[] buffer = new byte[4096];
                        int count;

                        while (
                            (count = input.read(buffer)) != -1
                        ) {
                            result.write(buffer, 0, count);

                            if (result.size() > 65536) {
                                throw new Exception(
                                    "Resposta RPI muito grande."
                                );
                            }
                        }
                    }

                    JSONObject json = new JSONObject(
                        result.toString("UTF-8")
                    );

                    if (code >= 200 && code < 300 &&
                        "success".equalsIgnoreCase(
                            json.optString("status")
                        )) {

                        updateRemoteStatus(
                            "Solicitacao aceita pelo PS4!"
                        );

                    } else {

                        updateRemoteStatus(
                            "RPI: " + json.optString(
                                "error", json.toString()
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

    @Override
    protected void onActivityResult(
        int requestCode,
        int resultCode,
        Intent data
    ) {

        super.onActivityResult(
            requestCode, resultCode, data
        );

        if (requestCode == PICK_PKG
            && resultCode == RESULT_OK
            && data != null
            && data.getData() != null
            && !transferring) {

            Uri uri = data.getData();

            cancelled = false;
            transferring = true;

            new Thread(() ->
                uploadPkg(uri)
            ).start();
        }
    }

    private void uploadPkg(Uri uri) {

        FTPClient ftp = new FTPClient();

        String name = "";
        String remote = null;

        long total = -1;
        boolean success = false;

        try {

            try (Cursor cursor =
                getContentResolver().query(
                    uri, null, null, null, null
                )) {

                if (cursor != null
                    && cursor.moveToFirst()) {

                    int nameIndex = cursor.getColumnIndex(
                        OpenableColumns.DISPLAY_NAME
                    );

                    int sizeIndex = cursor.getColumnIndex(
                        OpenableColumns.SIZE
                    );

                    if (nameIndex >= 0) {
                        name = cursor.getString(nameIndex);
                    }

                    if (sizeIndex >= 0
                        && !cursor.isNull(sizeIndex)) {

                        total = cursor.getLong(sizeIndex);
                    }
                }
            }

            if (name == null
                || !name.toLowerCase(
                    java.util.Locale.ROOT
                ).endsWith(".pkg")) {

                throw new Exception(
                    "Selecione um arquivo PKG."
                );
            }

            name = name.replaceAll(
                "[^a-zA-Z0-9._-]", "_"
            );

            ftp.setConnectTimeout(10000);
            ftp.setDefaultTimeout(10000);

            ftp.connect(consoleIp, consolePort);

            if (!FTPReply.isPositiveCompletion(
                ftp.getReplyCode()
            ) || !ftp.login("anonymous", "")) {

                throw new Exception("Falha no FTP.");
            }

            ftp.enterLocalPassiveMode();

            ftp.setFileType(
                FTP.BINARY_FILE_TYPE
            );

            if (!ftp.changeWorkingDirectory("/data")) {

                throw new Exception(
                    "Pasta /data indisponivel."
                );
            }

            ftp.makeDirectory("PlayZone");

            if (!ftp.changeWorkingDirectory("PlayZone")) {

                throw new Exception(
                    "Nao foi possivel acessar a pasta."
                );
            }

            String finalName =
                System.currentTimeMillis() + "_" + name;

            remote = finalName + ".part";

            updateStatus("Enviando: " + name);

            long sent = 0;
            long start = System.currentTimeMillis();
            long lastUpdate = 0;

            try (InputStream input =
                getContentResolver().openInputStream(uri)) {

                if (input == null) {

                    throw new Exception(
                        "Arquivo indisponivel."
                    );
                }

                try (OutputStream output =
                    ftp.storeFileStream(remote)) {

                    if (output == null) {

                        throw new Exception(
                            "PS4 recusou o arquivo."
                        );
                    }

                    byte[] buffer = new byte[65536];
                    int count;

                    while ((count = input.read(buffer)) != -1) {

                        if (cancelled) break;

                        output.write(buffer, 0, count);

                        sent += count;

                        long now =
                            System.currentTimeMillis();

                        if (now - lastUpdate >= 500) {

                            double seconds = Math.max(
                                0.001,
                                (now - start) / 1000.0
                            );

                            double speed =
                                sent / seconds / 1048576.0;

                            int percent = total > 0
                                ? (int) Math.min(
                                    100,
                                    sent * 100.0 / total
                                )
                                : -1;

                            updateProgress(percent, speed);

                            lastUpdate = now;
                        }
                    }
                }
            }

            boolean completed =
                ftp.completePendingCommand();

            if (cancelled) {

                updateStatus(
                    "Transferencia cancelada."
                );

                return;
            }

            if (!completed
                || (total >= 0 && sent != total)) {

                throw new Exception(
                    "Transferencia incompleta."
                );
            }

            if (!ftp.rename(remote, finalName)) {

                throw new Exception(
                    "Falha ao finalizar arquivo."
                );
            }

            success = true;

            updateProgress(100, 0);

            updateStatus(
                "Arquivo enviado para /data/PlayZone/"
                + finalName
            );

        } catch (Exception e) {

            updateStatus(
                "Erro: " + e.getMessage()
            );

        } finally {

            if (!success && remote != null) {

                try {
                    ftp.deleteFile(remote);
                } catch (Exception ignored) {}
            }

            disconnect(ftp);

            transferring = false;
        }
    }

    private void disconnect(FTPClient ftp) {

        try {

            if (ftp.isConnected()) {
                ftp.disconnect();
            }

        } catch (Exception ignored) {}
    }

    private void updateStatus(String message) {

        runOnUiThread(() ->

            webView.evaluateJavascript(

                "(function(){"
                + "var s=document.getElementById('status');"
                + "if(s)s.textContent="
                + JSONObject.quote(message)
                + ";})()",

                null
            )
        );
    }

    private void updateRemoteStatus(String message) {

        runOnUiThread(() ->

            webView.evaluateJavascript(

                "(function(){"
                + "if(typeof onRemoteStatus==='function'){"
                + "onRemoteStatus("
                + JSONObject.quote(message)
                + ");}else{"
                + "var s=document.getElementById('transferStatus');"
                + "if(s)s.textContent="
                + JSONObject.quote(message)
                + ";}})()",

                null
            )
        );
    }

    private void updateProgress(
        int percent, double speed
    ) {

        runOnUiThread(() ->

            webView.evaluateJavascript(

                "if(typeof updateProgress === 'function') {"
                + "updateProgress("
                + percent + "," + speed + ");}",

                null
            )
        );
    }
                    }
