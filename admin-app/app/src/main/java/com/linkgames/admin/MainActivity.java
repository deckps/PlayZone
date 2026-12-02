package com.linkgames.admin;
import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import androidx.webkit.WebViewAssetLoader;
public class MainActivity extends Activity {
 private ValueCallback<android.net.Uri[]> picker;
 @Override protected void onActivityResult(int request,int result,android.content.Intent data){
 super.onActivityResult(request,result,data);
 if(request==42 && picker!=null){ValueCallback<android.net.Uri[]> cb=picker;picker=null;cb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));}
 }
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
 w.setWebChromeClient(new WebChromeClient(){
 @Override public boolean onShowFileChooser(WebView view,ValueCallback<android.net.Uri[]> callback,FileChooserParams params){
 if(picker!=null)picker.onReceiveValue(null);
 picker=callback;
 android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT);
 intent.setType("image/*");intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
 try{startActivityForResult(intent,42);}catch(android.content.ActivityNotFoundException e){picker=null;callback.onReceiveValue(null);}
 return true;
 }
 });
 w.loadUrl("https://appassets.androidplatform.net/assets/index.html");
 }
}
