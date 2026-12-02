
package com.linkgames.admin;

import android.app.Activity;
import android.app.Dialog;
import android.os.Bundle;
import android.net.Uri;
import android.webkit.*;
import androidx.webkit.WebViewAssetLoader;

public class MainActivity extends Activity {

    private ValueCallback<Uri[]> picker;

    @Override
    protected void onActivityResult(int request, int result,
            android.content.Intent data) {
        super.onActivityResult(request, result, data);

        if (request == 42 && picker != null) {
            ValueCallback<Uri[]> cb = picker;
            picker = null;
            cb.onReceiveValue(
                WebChromeClient.FileChooserParams.parseResult(result, data)
            );
        }
    }

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);

        getWindow().setFlags(8192, 8192);

        WebView w = new WebView(this);
        setContentView(w);

        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSaveFormData(false);
        s.setMixedContentMode(
            WebSettings.MIXED_CONTENT_NEVER_ALLOW
        );

        WebViewAssetLoader loader =
            new WebViewAssetLoader.Builder()
                .addPathHandler(
                    "/assets/",
                    new WebViewAssetLoader.AssetsPathHandler(this)
                )
                .build();

        w.setWebViewClient(new WebViewClient() {

            @Override
            public WebResourceResponse shouldInterceptRequest(
                    WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(
                    WebView v, WebResourceRequest r) {
                return true;
            }
        });

        w.setWebChromeClient(new WebChromeClient() {

            @Override
            public boolean onShowFileChooser(
                    WebView view,
                    ValueCallback<Uri[]> callback,
                    FileChooserParams params) {

                if (picker != null) {
                    picker.onReceiveValue(null);
                }

                picker = callback;

                android.content.Intent intent =
                    new android.content.Intent(
                        android.content.Intent.ACTION_GET_CONTENT
                    );

                intent.setType("image/*");
                intent.addCategory(
                    android.content.Intent.CATEGORY_OPENABLE
                );

                try {
                    startActivityForResult(intent, 42);
                } catch (android.content.ActivityNotFoundException e) {
                    picker = null;
                    callback.onReceiveValue(null);
                }

                return true;
            }
        });

        w.addJavascriptInterface(new Object() {

            @JavascriptInterface
            public void openCollection(String url) {

                if (url == null) return;

                Uri uri = Uri.parse(url);

                if (!"https".equals(uri.getScheme())
                    || !"mocha.my".equals(uri.getHost())
                    || uri.getPath() == null
                    || !uri.getPath().matches(
                        "/share/[A-Za-z0-9_-]+/?"
                    )) {
                    return;
                }

                runOnUiThread(() -> {

                    WebView browser =
                        new WebView(MainActivity.this);

                    WebSettings bs = browser.getSettings();

                    bs.setJavaScriptEnabled(true);
                    bs.setDomStorageEnabled(true);
                    bs.setAllowFileAccess(false);
                    bs.setAllowContentAccess(false);
                    bs.setMixedContentMode(
                        WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    );

                    browser.setWebViewClient(new WebViewClient() {
                        @Override
                        public boolean shouldOverrideUrlLoading(
                                WebView v, WebResourceRequest r) {
                            Uri target = r.getUrl();
                            return !"https".equals(target.getScheme())
                                || !"mocha.my".equals(target.getHost());
                        }
                    });

                    Dialog dialog =
                        new Dialog(MainActivity.this);

                    dialog.setContentView(browser);

                    dialog.setOnDismissListener(d -> {
                        browser.stopLoading();
                        browser.destroy();
                    });

                    dialog.show();

                    if (dialog.getWindow() != null) {
                        dialog.getWindow().setLayout(-1, -1);
                    }

                    browser.loadUrl(url);
                });
            }

        }, "CollectionBrowser");

        w.loadUrl(
            "https://appassets.androidplatform.net/assets/index.html"
        );
    }
}
