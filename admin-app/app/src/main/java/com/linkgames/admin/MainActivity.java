package com.linkgames.admin;
import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import androidx.webkit.WebViewAssetLoader;
public class MainActivity extends Activity {
 @Override public void onCreate(Bundle b) {
 super.onCreate(b);
 getWindow().setFlags(8192,8192);
 WebView w=new WebView(this); setContentView(w);
 WebSettings s=w.getSettings(); s.setJavaScriptEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setSaveFormData(false); s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
 WebViewAssetLoader loader=new WebViewAssetLoader.Builder().addPathHandler("/assets/",new WebViewAssetLoader.AssetsPathHandler(this)).build();
 w.setWebViewClient(new WebViewClient(){
 @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){return loader.shouldInterceptRequest(r.getUrl());}
 @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
 });
 w.setWebChromeClient(new WebChromeClient());
 w.loadUrl("https://appassets.androidplatform.net/assets/index.html");
 }
}
