package com.playzone.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.JavascriptInterface;
import android.content.Intent;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;

import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPReply;
import org.apache.commons.net.ftp.FTP;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;

public class MainActivity extends Activity {

    private WebView webView;
    private String consoleIp = "";
    private int consolePort = 2121;

    private volatile boolean cancelled = false;
    private volatile boolean transferring = false;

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

        webView.setBackgroundColor(
            Color.parseColor("#101014")
        );

        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);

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

    public class ConsoleBridge {

        // CARREGAMENTO DO CATALOGO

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

        // CONEXAO FTP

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

                    updateStatus(
                        "Erro: " + e.getMessage()
                    );

                } finally {

                    disconnect(ftp);
                }

            }).start();
        }

        // SELECIONAR ARQUIVO PKG

        @JavascriptInterface
        public void selectPkg() {

            runOnUiThread(() -> {

                if (consoleIp.isEmpty()) {

                    updateStatus(
                        "Conecte ao PS4 primeiro."
                    );

                    return;
                }

                if (transferring) {
                    return;
                }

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

    // TRANSFERENCIA PARA O PS4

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

                        name = cursor.getString(
                            nameIndex
                        );
                    }

                    if (sizeIndex >= 0
                        && !cursor.isNull(sizeIndex)) {

                        total = cursor.getLong(
                            sizeIndex
                        );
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

                throw new Exception(
                    "Falha no FTP."
                );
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

                        if (cancelled) {
                            break;
                        }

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

                            updateProgress(
                                percent, speed
                            );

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

                "document.getElementById('status').textContent = "
                + JSONObject.quote(message) + ";",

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
