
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

        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);

        WebView w = new WebView(this);
        setContentView(w);

        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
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

                String[] types = params.getAcceptTypes();
                String type = types != null && types.length == 1 && types[0] != null && types[0].contains("/") ? types[0] : "*/*";
                intent.setType(type);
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

                    android.widget.LinearLayout layout = new android.widget.LinearLayout(MainActivity.this);
                    layout.setOrientation(android.widget.LinearLayout.VERTICAL);
                    android.widget.Button inspect = new android.widget.Button(MainActivity.this);
                    inspect.setText("Ler informações da página");
                    layout.addView(inspect);
                    layout.addView(browser, new android.widget.LinearLayout.LayoutParams(-1, 0, 1));
                    inspect.setOnClickListener(v -> {
                        Uri currentUrl = Uri.parse(browser.getUrl() == null ? "" : browser.getUrl());
                        if (!"https".equals(currentUrl.getScheme()) || !"mocha.my".equals(currentUrl.getHost())) return;
                        browser.evaluateJavascript("(function(){var out=[];function scan(root){if(!root)return;var t=root.innerText||root.textContent||'';if(t.trim())out.push(t.trim());root.querySelectorAll('*').forEach(function(e){if(e.shadowRoot)scan(e.shadowRoot);if(e.tagName==='IFRAME'){try{scan(e.contentDocument.body)}catch(x){}};['title','aria-label','data-filename','download','alt'].forEach(function(a){var v=e.getAttribute(a);if(v&&v.trim())out.push(a+': '+v);});});}scan(document.body);return Array.from(new Set(out)).join('\\n').slice(0,30000);})()", result -> {
                            String body;
                            try { body = new org.json.JSONArray("[" + result + "]").optString(0, ""); }
                            catch (Exception e) { body = ""; }
                            if (body.trim().isEmpty()) {
                                android.widget.Toast.makeText(MainActivity.this, "Página ainda não carregada", android.widget.Toast.LENGTH_SHORT).show();
                                return;
                            }
                            android.widget.EditText preview = new android.widget.EditText(MainActivity.this);
                            preview.setText(body);
                            preview.setTextIsSelectable(true);
                            preview.setMaxLines(15);
                            new android.app.AlertDialog.Builder(MainActivity.this)
                                .setTitle("Informações visíveis da coleção")
                                .setView(preview)
                                .setNegativeButton("Fechar", null)
                                .setPositiveButton("Importar arquivos", (d, which) -> {
                                    String payload = org.json.JSONObject.quote(preview.getText().toString());
                                    w.evaluateJavascript("(function(t){var lines=t.split(/\\r?\\n/).map(function(s){return s.trim()});var names=Array.from(new Set(lines.filter(function(s){return /\\.pkg$/i.test(s)})));var i=lines.indexOf('SIZE');var size=i>=0?lines.slice(i+1).find(function(s){return s.length>0}):'';var f=document.getElementById('colFiles'),z=document.getElementById('colSize'),n=document.getElementById('colName');if(!names.length||!f||!z||!n)return 'Importacao falhou: '+names.length+' arquivos';f.value=names.join('\\n');z.value=size||'';if(!n.value)n.value='Coleção de DLCs';f.scrollIntoView({block:'center'});return 'Importados '+names.length+' arquivos';})("+payload+")", resultText -> android.widget.Toast.makeText(MainActivity.this, resultText, android.widget.Toast.LENGTH_LONG).show());
                                    dialog.dismiss();
                                })
                                .show();
                        });
                    });
                    dialog.setContentView(layout);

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

        w.addJavascriptInterface(new Object() {
            @JavascriptInterface public void open(String url) {
                Uri u = Uri.parse(url);
                if (!"https".equals(u.getScheme()) || !"orbispatches.com".equals(u.getHost())) return;
                runOnUiThread(() -> { try { startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, u)); } catch (android.content.ActivityNotFoundException e) { android.widget.Toast.makeText(MainActivity.this, "Navegador indisponível", android.widget.Toast.LENGTH_SHORT).show(); } });
            }
        }, "OrbisBrowser");

        w.addJavascriptInterface(new Object() {
            @JavascriptInterface public String search(String title) {
                org.json.JSONArray out = new org.json.JSONArray();
                if (title == null || title.trim().isEmpty() || title.length() > 200) return out.toString();
                java.net.HttpURLConnection c = null;
                try {
                    c = (java.net.HttpURLConnection) new java.net.URL("https://store.steampowered.com/api/storesearch/?term=" + java.net.URLEncoder.encode(title, "UTF-8") + "&l=english&cc=US").openConnection();
                    c.setConnectTimeout(8000); c.setReadTimeout(8000);
                    try (java.io.InputStream in = c.getInputStream(); java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream()) {
                        byte[] buf = new byte[4096]; int n;
                        while ((n = in.read(buf)) != -1) { b.write(buf,0,n); if(b.size()>1000000) throw new java.io.IOException("Response too large"); }
                        org.json.JSONArray items = new org.json.JSONObject(b.toString("UTF-8")).optJSONArray("items");
                        if(items != null) for(int i=0;i<Math.min(10,items.length());i++){
                            org.json.JSONObject item=items.getJSONObject(i); long id=item.optLong("id",0);
                            if(id>0) out.put(new org.json.JSONObject().put("name",item.optString("name")).put("url","https://cdn.cloudflare.steamstatic.com/steam/apps/"+id+"/library_600x900.jpg"));
                        }
                    }
                } catch(Exception e) { return "{\"error\":\"Falha na consulta Steam\"}"; }
                finally { if(c!=null)c.disconnect(); }
                return out.toString();
            }
        }, "SteamCover");

        w.addJavascriptInterface(new Object() {
            @JavascriptInterface public String search(String cusa) {
                if (cusa == null) return "";
                cusa = cusa.trim().toUpperCase(java.util.Locale.ROOT);
                if (!cusa.matches("CUSA[0-9]{5}")) return "";
                java.net.HttpURLConnection c = null;
                try {
                    c = (java.net.HttpURLConnection) new java.net.URL("https://orbispatches.com/" + cusa).openConnection();
                    c.setConnectTimeout(10000); c.setReadTimeout(10000);
                    c.setRequestProperty("User-Agent", "Mozilla/5.0");
                    try (java.io.InputStream in = c.getInputStream(); java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream()) {
                        byte[] buf = new byte[4096]; int n;
                        while ((n = in.read(buf)) != -1) {
                            b.write(buf, 0, n);
                            if (b.size() > 2000000) return "";
                        }
                        java.util.regex.Matcher m = java.util.regex.Pattern.compile("https://cdn\\.orbispatches\\.com/titles/" + cusa + "_[a-fA-F0-9]{64}/").matcher(b.toString("UTF-8"));
                        if (m.find()) return m.group() + "icon0.webp";
                    }
                } catch (Exception e) { return ""; }
                finally { if (c != null) c.disconnect(); }
                return "";
            }
        
            @JavascriptInterface public String findCodes(String name) {
                org.json.JSONArray out = new org.json.JSONArray();
                if (name == null || name.trim().isEmpty()) return out.toString();
                java.net.HttpURLConnection c = null;
                try {
                    c = (java.net.HttpURLConnection) new java.net.URL("https://orbispatches.com/search?q="+java.net.URLEncoder.encode(name.trim(),"UTF-8")+"&p=1").openConnection();
                    c.setConnectTimeout(10000); c.setReadTimeout(10000);
                    c.setRequestProperty("User-Agent","Mozilla/5.0");
                    try (java.io.InputStream in=c.getInputStream(); java.io.ByteArrayOutputStream b=new java.io.ByteArrayOutputStream()) {
                        byte[] buf=new byte[4096]; int n;
                        while((n=in.read(buf))!=-1){b.write(buf,0,n);if(b.size()>2000000)return out.toString();}
                        java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)(?:href\\s*=\\s*[\"'](?:https://orbispatches\\.com)?/)(CUSA[0-9]{5})(?:[/?#\"'])").matcher(b.toString("UTF-8"));
                        java.util.Set<String> seen=new java.util.LinkedHashSet<>();
                        while(m.find() && seen.size()<10)seen.add(m.group(1).toUpperCase(java.util.Locale.ROOT));
                        for(String code:seen)out.put(code);
                    }
                }catch(Exception e){}finally{if(c!=null)c.disconnect();}
                return out.toString();
            }
}, "OrbisCover");


        w.addJavascriptInterface(new Object() {
            @JavascriptInterface public void open(String url) {
                Uri u=Uri.parse(url);
                if(!"https".equals(u.getScheme()) || u.getHost()==null) return;
                runOnUiThread(()->{
                    Dialog d=new Dialog(MainActivity.this);
                    WebView page=new WebView(MainActivity.this);
                    page.getSettings().setJavaScriptEnabled(true);
                    page.getSettings().setDomStorageEnabled(true);
                    page.getSettings().setAllowFileAccess(false);
                    page.getSettings().setAllowContentAccess(false);
                    page.setWebViewClient(new WebViewClient(){
                        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req){
                            return !"https".equals(req.getUrl().getScheme()) || !u.getHost().equals(req.getUrl().getHost());
                        }
                    });
                    android.widget.LinearLayout layout=new android.widget.LinearLayout(MainActivity.this);
                    layout.setOrientation(1);
                    android.widget.Button read=new android.widget.Button(MainActivity.this);
                    read.setText("Ler informações da página");
                    layout.addView(read);
                    layout.addView(page,new android.widget.LinearLayout.LayoutParams(-1,0,1));
                    read.setOnClickListener(v->page.evaluateJavascript("document.body ? document.body.innerText.slice(0,50000) : ''", result->{
                        try {
                            String body=new org.json.JSONArray("["+result+"]").optString(0,"");
                            if(body.trim().isEmpty())return;
                            w.evaluateJavascript("window.receiveMetadata("+org.json.JSONObject.quote(body)+")",null);
                            d.dismiss();
                        } catch(Exception e){android.widget.Toast.makeText(MainActivity.this,"Falha na leitura",0).show();}
                    }));
                    d.setContentView(layout);d.setOnDismissListener(x->{page.stopLoading();page.destroy();});d.show();if(d.getWindow()!=null)d.getWindow().setLayout(-1,-1);page.loadUrl(url);
                });
            }
        }, "MetadataBrowser");


        w.addJavascriptInterface(new Object() {
            private org.json.JSONArray request(String key,String path) throws Exception {
                if(key==null||!key.matches("[A-Za-z0-9_-]{8,256}"))throw new Exception("Chave SteamGridDB inválida.");
                java.net.HttpURLConnection c=null;
                try{
                    c=(java.net.HttpURLConnection)new java.net.URL("https://www.steamgriddb.com/api/v2/"+path).openConnection();
                    c.setInstanceFollowRedirects(false);c.setConnectTimeout(9000);c.setReadTimeout(12000);
                    c.setRequestProperty("Authorization","Bearer "+key);c.setRequestProperty("Accept","application/json");
                    int code=c.getResponseCode();
                    if(code==401||code==403)throw new Exception("Chave SteamGridDB recusada.");
                    if(code==429)throw new Exception("Limite de consultas atingido.");
                    if(code!=200)throw new Exception("SteamGridDB HTTP "+code);
                    try(java.io.InputStream in=c.getInputStream();java.io.ByteArrayOutputStream b=new java.io.ByteArrayOutputStream()){
                        byte[] buf=new byte[4096];int count;while((count=in.read(buf))!=-1){b.write(buf,0,count);if(b.size()>3000000)throw new Exception("Resposta muito grande.");}
                        org.json.JSONArray data=new org.json.JSONObject(b.toString("UTF-8")).optJSONArray("data");return data==null?new org.json.JSONArray():data;
                    }
                }finally{if(c!=null)c.disconnect();}
            }
            private String error(Exception e){try{return new org.json.JSONObject().put("error",e.getMessage()==null?"Falha na consulta SteamGridDB":e.getMessage()).toString();}catch(Exception ignored){return "{\"error\":\"Falha na consulta\"}";}}
            @JavascriptInterface public String search(String key,String name){
                try{
                    if(name==null||name.trim().isEmpty()||name.length()>200)return "[]";
                    org.json.JSONArray rows=request(key,"search/autocomplete/"+java.net.URLEncoder.encode(name.trim(),"UTF-8").replace("+","%20")),out=new org.json.JSONArray();
                    for(int i=0;i<Math.min(20,rows.length());i++){org.json.JSONObject g=rows.optJSONObject(i);if(g!=null&&g.optLong("id")>0)out.put(new org.json.JSONObject().put("id",g.optLong("id")).put("name",g.optString("name")));}
                    return out.toString();
                }catch(Exception e){return error(e);}
            }
            @JavascriptInterface public String art(String key,String id,String kind){
                try{
                    if(id==null||!id.matches("[0-9]{1,12}"))return "[]";String path;
                    if("logo".equals(kind))path="logos/game/"+id+"?types=static&mimes=image%2Fpng&nsfw=false&humor=false";
                    else if("home".equals(kind))path="grids/game/"+id+"?dimensions=600x900&styles=alternate,blurred,white_logo,material&types=static&nsfw=false&humor=false";
                    else if("catalog".equals(kind))path="grids/game/"+id+"?dimensions=512x512,1024x1024&styles=alternate,blurred,white_logo,material&types=static&nsfw=false&humor=false";
                    else if("detail".equals(kind))path="grids/game/"+id+"?dimensions=600x900&styles=no_logo&types=static&nsfw=false&humor=false";
                    else if("background".equals(kind))path="grids/game/"+id+"?dimensions=600x900&styles=no_logo&types=static&nsfw=false&humor=false";
                    else return "[]";
                    org.json.JSONArray rows=request(key,path),out=new org.json.JSONArray();
                    boolean alternative=false;
                    for(int i=0;i<Math.min(40,rows.length());i++){org.json.JSONObject g=rows.optJSONObject(i);if(g==null)continue;if("background".equals(kind)&&(g.optInt("width")!=600||g.optInt("height")!=900))continue;String u=g.optString("url"),thumb=g.optString("thumb");if(!u.startsWith("https://"))continue;out.put(new org.json.JSONObject().put("url",u).put("thumb",thumb.startsWith("https://")?thumb:u).put("width",g.optInt("width")).put("height",g.optInt("height")).put("alternative",alternative));}
                    return out.toString();
                }catch(Exception e){return error(e);}
            }

            private final java.util.concurrent.ExecutorService backgroundPool=java.util.concurrent.Executors.newSingleThreadExecutor();
            private void sendBackground(int ticket,String phase,String result){
                String call="window.dkBackgroundResults&&window.dkBackgroundResults("+ticket+","+org.json.JSONObject.quote(phase)+","+org.json.JSONObject.quote(result)+")";
                runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())w.evaluateJavascript(call,null);});
            }
            @JavascriptInterface public void backgroundSearch(String key,String name,int ticket){
                backgroundPool.execute(()->sendBackground(ticket,"games",search(key,name)));
            }
            @JavascriptInterface public void backgroundArt(String key,String id,int ticket){
                backgroundPool.execute(()->sendBackground(ticket,"art",art(key,id,"background")));
            }
        }, "SteamGridArt");


        w.addJavascriptInterface(new Object() {
            private final java.util.concurrent.ExecutorService pool =
                java.util.concurrent.Executors.newFixedThreadPool(2);

            private org.json.JSONObject getJson(String address) throws Exception {
                java.net.HttpURLConnection c=null;
                try {
                    c=(java.net.HttpURLConnection)new java.net.URL(address).openConnection();
                    c.setInstanceFollowRedirects(false);
                    c.setConnectTimeout(8000);c.setReadTimeout(10000);
                    c.setRequestProperty("Accept","application/json");
                    c.setRequestProperty("User-Agent","AdminDK/1.0 (soundtrack search)");
                    int code=c.getResponseCode();
                    if(code!=200)throw new java.io.IOException("HTTP "+code);
                    try(java.io.InputStream in=c.getInputStream();java.io.ByteArrayOutputStream b=new java.io.ByteArrayOutputStream()){
                        byte[] buf=new byte[4096];int count;
                        while((count=in.read(buf))!=-1){b.write(buf,0,count);if(b.size()>2000000)throw new java.io.IOException("Resposta muito grande");}
                        return new org.json.JSONObject(b.toString("UTF-8"));
                    }
                }finally{if(c!=null)c.disconnect();}
            }
            private boolean https(String u) {
                try{java.net.URI x=new java.net.URI(u);return "https".equalsIgnoreCase(x.getScheme())&&x.getHost()!=null&&x.getUserInfo()==null;}catch(Exception e){return false;}
            }
            private void emit(int request,String provider,org.json.JSONArray rows,String error) {
                try {
                    String json=new org.json.JSONObject().put("items",rows).put("error",error).toString();
                    String code="window.dkMusicResults&&window.dkMusicResults("+request+","+org.json.JSONObject.quote(provider)+","+org.json.JSONObject.quote(json)+")";
                    runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())w.evaluateJavascript(code,null);});
                }catch(Exception ignored){}
            }
            @JavascriptInterface public void search(String query,int request) {
                if(query==null||query.trim().isEmpty()||query.length()>180)return;
                final String q=query.trim();
                pool.execute(()->{
                    org.json.JSONArray out=new org.json.JSONArray();String err="";
                    try {
                        String term=java.net.URLEncoder.encode(q,"UTF-8");
                        org.json.JSONArray a=getJson("https://api.openverse.org/v1/audio/?q="+term+"&category=music&license=cc0,pdm&page_size=20").optJSONArray("results");
                        if(a!=null)for(int i=0;i<Math.min(a.length(),20);i++){
                            org.json.JSONObject x=a.optJSONObject(i);if(x==null)continue;
                            String license=x.optString("license"),url=x.optString("url"),page=x.optString("foreign_landing_url");
                            if(!("cc0".equals(license)||"pdm".equals(license))||!https(url)||!https(page)||x.optBoolean("mature",false))continue;
                            out.put(new org.json.JSONObject().put("title",x.optString("title","Sem título")).put("creator",x.optString("creator","")).put("url",url).put("page",page).put("license",license).put("source",x.optString("source","Openverse")));
                        }
                    }catch(Exception e){err="Openverse indisponível: "+(e.getMessage()==null?"falha de conexão":e.getMessage());}
                    emit(request,"open",out,err);
                });
                pool.execute(()->{
                    org.json.JSONArray out=new org.json.JSONArray();String err="";
                    try {
                        String term=java.net.URLEncoder.encode(q,"UTF-8");
                        org.json.JSONArray a=getJson("https://ostdb.net/api/v1/soundtracks?q="+term+"&limit=10").optJSONArray("data");
                        if(a!=null)for(int i=0;i<Math.min(a.length(),10);i++){
                            org.json.JSONObject x=a.optJSONObject(i);if(x==null)continue;
                            String url=x.optString("album_link_url","");
                            if(!https(url))url=x.optString("spotify_url","");
                            if(!https(url))url=x.optString("apple_music_url","");
                            if(!https(url))continue;
                            out.put(new org.json.JSONObject().put("title",x.optString("album_name","Trilha oficial")).put("page",url));
                        }
                    }catch(Exception e){err="OSTDB indisponível: "+(e.getMessage()==null?"falha de conexão":e.getMessage());}
                    emit(request,"official",out,err);
                });
            }
            @JavascriptInterface public void openSource(String url) {
                if(!https(url))return;
                runOnUiThread(()->{
                    try {startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,Uri.parse(url)));}
                    catch(Exception e){android.widget.Toast.makeText(MainActivity.this,"Não foi possível abrir a fonte",0).show();}
                });
            }
        }, "DKMusicSearch");


        w.addJavascriptInterface(new Object(){
            private final java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newSingleThreadExecutor();
            private org.json.JSONObject get(String path)throws Exception{
                java.net.HttpURLConnection c=null;
                try{
                    c=(java.net.HttpURLConnection)new java.net.URL("https://store.steampowered.com/api/"+path).openConnection();
                    c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(12000);c.setRequestProperty("Accept","application/json");
                    int code=c.getResponseCode();
                    if(code!=200)throw new java.io.IOException("Steam HTTP "+code);
                    try(java.io.InputStream in=c.getInputStream();java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
                        byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>4000000)throw new java.io.IOException("Resposta muito grande");}
                        return new org.json.JSONObject(out.toString("UTF-8"));
                    }
                }finally{if(c!=null)c.disconnect();}
            }
            private void send(int id,String kind,org.json.JSONObject data){
                String call="window.dkSteamMetaResult&&window.dkSteamMetaResult("+id+","+org.json.JSONObject.quote(kind)+","+org.json.JSONObject.quote(data.toString())+")";
                runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())w.evaluateJavascript(call,null);});
            }
            private void fail(int id,String kind,Exception e){
                try{send(id,kind,new org.json.JSONObject().put("error",e.getMessage()==null?"Falha na consulta Steam":e.getMessage()));}catch(Exception ignored){}
            }
            private boolean https(String url){try{java.net.URI u=new java.net.URI(url);return "https".equals(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null;}catch(Exception e){return false;}}
            @JavascriptInterface public void search(String name,int ticket){
                if(name==null||name.trim().isEmpty()||name.length()>200)return;
                pool.execute(()->{
                    try{
                        org.json.JSONArray rows=get("storesearch/?term="+java.net.URLEncoder.encode(name.trim(),"UTF-8")+"&l=brazilian&cc=BR").optJSONArray("items"),out=new org.json.JSONArray();
                        if(rows!=null)for(int i=0;i<Math.min(rows.length(),20);i++){org.json.JSONObject row=rows.optJSONObject(i);if(row==null||row.optLong("id")<=0)continue;out.put(new org.json.JSONObject().put("id",row.optLong("id")).put("name",row.optString("name")));}
                        send(ticket,"search",new org.json.JSONObject().put("items",out));
                    }catch(Exception e){fail(ticket,"search",e);}
                });
            }
            @JavascriptInterface public void details(String appId,int ticket){
                if(appId==null||!appId.matches("[0-9]{1,10}"))return;
                pool.execute(()->{
                    try{
                        org.json.JSONObject wrapper=get("appdetails?appids="+appId+"&l=brazilian&cc=BR").optJSONObject(appId);
                        if(wrapper==null||!wrapper.optBoolean("success"))throw new Exception("Jogo indisponível na Steam.");
                        org.json.JSONObject data=wrapper.getJSONObject("data");
                        if(!"game".equals(data.optString("type")))throw new Exception("Selecione o jogo base, não DLC ou outro conteúdo.");
                        String desc=android.text.Html.fromHtml(data.optString("short_description"),android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim();
                        String language="PT-BR solicitado";
                        if(desc.isEmpty()){
                            org.json.JSONObject fallback=get("appdetails?appids="+appId+"&l=english&cc=BR").optJSONObject(appId);
                            if(fallback!=null&&fallback.optBoolean("success")){org.json.JSONObject d=fallback.optJSONObject("data");if(d!=null)desc=android.text.Html.fromHtml(d.optString("short_description"),android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim();}
                            language="Inglês (alternativa)";
                        }
                        org.json.JSONArray shots=data.optJSONArray("screenshots"),out=new org.json.JSONArray();
                        if(shots!=null)for(int i=0;i<Math.min(shots.length(),50);i++){org.json.JSONObject s=shots.optJSONObject(i);if(s==null)continue;String full=s.optString("path_full"),thumb=s.optString("path_thumbnail");if(https(full))out.put(new org.json.JSONObject().put("url",full).put("thumb",https(thumb)?thumb:full));}
                        send(ticket,"details",new org.json.JSONObject().put("name",data.optString("name")).put("description",desc).put("language",language).put("screenshots",out));
                    }catch(Exception e){fail(ticket,"details",e);}
                });
            }
        },"DKSteamMetadata");

        w.loadUrl(
            "https://appassets.androidplatform.net/assets/index.html"
        );
    }
}
