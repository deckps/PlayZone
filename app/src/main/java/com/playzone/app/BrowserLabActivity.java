package com.playzone.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.Color;
import android.net.Uri;
import android.webkit.*;
import android.widget.*;
import android.view.ViewGroup;

public final class BrowserLabActivity extends Activity {
    private static final String TEST_ORIGIN="https://origin.browserlab.test/";
    private static final String TEST_DEST="https://destination.browserlab.test/";
    private WebView web;
    private volatile String testRequestReferrer="";
    private TextView status;
    private android.app.Dialog childWindow;
    private int navigationEvents=0;
    private final java.util.ArrayDeque<String> diagnosticEvents=new java.util.ArrayDeque<>();
    private void trace(String event){
        while(diagnosticEvents.size()>=30)diagnosticEvents.removeFirst();
        diagnosticEvents.addLast(event);
    }
    private void showDiagnosticReport(){
        String report=diagnosticEvents.isEmpty()?"Nenhum evento registrado. Toque no link original e consulte novamente.":android.text.TextUtils.join("\n",diagnosticEvents);
        new AlertDialog.Builder(this).setTitle("Diagnóstico de navegação")
            .setMessage(report)
            .setNeutralButton("Limpar",(d,w)->diagnosticEvents.clear())
            .setPositiveButton("Fechar",null).show();
    }
    // Observe normal browser events without changing page handlers or link behavior.
    private void observePageClicks(WebView view){
        if(!valid(view.getUrl()))return;
        view.evaluateJavascript("(function(){if(window.__deckLabObserver)return;window.__deckLabObserver=true;"
            +"document.addEventListener('click',function(e){var a=e.target&&e.target.closest?e.target.closest('a[href]'):null;if(!a)return;"
            +"var trusted=e.isTrusted;setTimeout(function(){console.info('DECKLAB_CLICK:'+ (trusted?'real':'programatico')+':'+(e.defaultPrevented?'cancelado':'nao_cancelado'));},0);"
            +"},true);})()",null);
    }
    // Block observed unwanted gambling destinations, without altering hosting checks.
    private boolean unwantedHost(String host){
        if(host==null)return false;
        String h=host.toLowerCase(java.util.Locale.ROOT);
        if(h.endsWith("."))h=h.substring(0,h.length()-1);
        return h.matches("(?:[a-z0-9-]+\\.)*win126\\.[a-z0-9-]+");
    }
    private boolean unwantedUrl(String raw){
        try{return unwantedHost(Uri.parse(raw).getHost());}catch(Exception e){return false;}
    }
    private WebResourceResponse blockedResource(){
        return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",java.util.Collections.emptyMap(),new java.io.ByteArrayInputStream(new byte[0]));
    }
    private boolean rejectNavigation(String raw,TextView label){
        if(!unwantedUrl(raw))return !valid(raw);
        String h=Uri.parse(raw).getHost();
        trace("Redirecionamento indesejado bloqueado: "+h);
        label.setText("Publicidade bloqueada · "+h);
        return true;
    }
    private void recoverBlockedPage(WebView view,TextView label,String url){
        if(!unwantedUrl(url))return;
        view.stopLoading();
        rejectNavigation(url,label);
        view.post(()->{
            if(isFinishing()||isDestroyed()||!unwantedUrl(view.getUrl()))return;
            if(view.canGoBack())view.goBack();
            else view.loadUrl("about:blank");
        });
    }
    private EditText address;
    // Remember the address explicitly opened by the user, not redirect destinations.
    private String originalAddress="";
    private void returnToOriginal(){
        if(isFinishing()||isDestroyed()||web==null)return;
        if(childWindow!=null)childWindow.dismiss();
        String target=originalAddress;
        if(!valid(target)||unwantedUrl(target)){
            if(web.canGoBack()){
                web.stopLoading();web.goBack();
                status.setText("Voltando pelo histórico.");
            }else status.setText("Nenhum endereço original salvo. Use Abrir endereço.");
            return;
        }
        web.stopLoading();
        trace("Usuário solicitou retorno ao endereço original.");
        status.setText("Retornando à página original.");
        // Navigate normally, even if the advertisement replaced history or used an overlay.
        // Do not modify headers, cookies, site scripts or any hosting access controls.
        web.loadUrl(target);
    }
    private boolean sending=false;
    private String lastConsoleIp="";
    private boolean rootzShare(String raw){
        try{
            java.net.URI u=new java.net.URI(raw);
            return "https".equalsIgnoreCase(u.getScheme()) && u.getUserInfo()==null && u.getPort()==-1
                && ("rootz.so".equalsIgnoreCase(u.getHost())||"www.rootz.so".equalsIgnoreCase(u.getHost()))
                && u.getPath()!=null && u.getPath().matches("/d/[A-Za-z0-9_-]+/?");
        }catch(Exception e){return false;}
    }
    private boolean privateConsoleIp(String raw){
        if(raw==null||!raw.matches("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}"))return false;
        String[] parts=raw.split("\\.");int[] n=new int[4];
        for(int i=0;i<4;i++){n[i]=Integer.parseInt(parts[i]);if(n[i]>255||!parts[i].equals(Integer.toString(n[i])))return false;}
        return (n[0]==10||n[0]==172&&n[1]>=16&&n[1]<=31||n[0]==192&&n[1]==168)&&n[3]!=0&&n[3]!=255;
    }
    private String deliveryHost(String raw){
        try{
            java.net.URI u=new java.net.URI(raw);
            String host=u.getHost();
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getUserInfo()!=null||u.getPort()!=-1||u.getFragment()!=null||host==null||!host.matches("(?i)[a-z0-9](?:[a-z0-9.-]*[a-z0-9])?\\.[a-z]{2,63}")||host.contains(".."))return "";
            return host.toLowerCase(java.util.Locale.ROOT);
        }catch(Exception e){return "";}
    }
    private void checkPublicDns(String host)throws Exception{
        java.net.InetAddress[] answers=java.net.InetAddress.getAllByName(host);
        if(answers.length==0)throw new Exception("Servidor sem endereço público.");
        for(java.net.InetAddress ip:answers){
            byte[] b=ip.getAddress();
            boolean unsafe=ip.isAnyLocalAddress()||ip.isLoopbackAddress()||ip.isLinkLocalAddress()||ip.isSiteLocalAddress()||ip.isMulticastAddress();
            if(b.length==4){
                int x=b[0]&255,y=b[1]&255,z=b[2]&255;
                unsafe|=x==0||x==100&&y>=64&&y<=127||x==169&&y==254||x==192&&y==0||x==192&&y==168||x==198&&(y==18||y==19||y==51&&z==100)||x==203&&y==0&&z==113||x>=224;
            }else if(b.length==16){
                unsafe|=(b[0]&0xe0)!=0x20||((b[0]&255)==0x20&&(b[1]&255)==0x01&&(b[2]&255)==0x0d&&(b[3]&255)==0xb8);
            }else unsafe=true;
            if(unsafe)throw new Exception("Servidor resolveu para endereço não público.");
        }
    }
    private void rootzDownload(String source,String raw,String disposition,String mime,long length,TextView label){
        runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            final String host=deliveryHost(raw);
            final String file=android.webkit.URLUtil.guessFileName(raw,disposition,mime);
            final String size=length>0?android.text.format.Formatter.formatFileSize(this,length):"não informado";
            trace("Solicitação de arquivo detectada · "+(host.isEmpty()?"endereço recusado":host)+" · "+size);
            label.setText("Arquivo detectado · "+(host.isEmpty()?"endereço inválido":host));
            if(!rootzShare(source)||unwantedUrl(source)||host.isEmpty()||unwantedHost(host)||!file.toLowerCase(java.util.Locale.ROOT).endsWith(".pkg")||length<=0){
                new AlertDialog.Builder(this).setTitle("Download identificado")
                    .setMessage("Arquivo: "+file+"\nServidor: "+host+"\nTamanho: "+size+"\n\nEnvio não habilitado: use um compartilhamento Rootz HTTPS com PKG autorizado e tamanho informado.")
                    .setPositiveButton("OK",null).show();return;
            }
            if(sending){label.setText("Já existe um comando em andamento.");return;}
            LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(20),dp(8),dp(20),dp(8));
            TextView details=new TextView(this);
            details.setText("Arquivo: "+file+"\nTamanho: "+size+"\nEntrega: "+host+"\n\nServidor experimental. A vinculação do servidor de entrega e a integridade do arquivo não foram verificadas. Não enviaremos cookies ou credenciais. Use somente arquivos de origem conhecida e autorizada.");
            form.addView(details);
            EditText ip=new EditText(this);ip.setSingleLine(true);ip.setHint("IP local do PS4");ip.setInputType(android.text.InputType.TYPE_CLASS_PHONE);ip.setText(lastConsoleIp);form.addView(ip);
            CheckBox consent=new CheckBox(this);consent.setText("Confirmei a origem e tenho autorização para baixar e instalar este PKG.");form.addView(consent);
            AlertDialog confirm=new AlertDialog.Builder(this).setTitle("Testar Rootz no PS4").setView(form).setNegativeButton("Cancelar",null).setPositiveButton("Enviar ao PS4",null).create();
            confirm.setOnShowListener(d->{
                Button send=confirm.getButton(AlertDialog.BUTTON_POSITIVE);send.setEnabled(false);
                consent.setOnCheckedChangeListener((v,checked)->send.setEnabled(checked));
                send.setOnClickListener(v->{
                    String console=ip.getText().toString().trim();
                    if(!privateConsoleIp(console)){ip.setError("Informe um IPv4 privado válido do PS4.");return;}
                    if(!consent.isChecked()||sending)return;
                    lastConsoleIp=console;sending=true;confirm.dismiss();
                    label.setText("Validando servidor e enviando ao PS4:8080…");
                    new Thread(()->{
                        String stage="Validação DNS";String result;boolean ok=false;
                        java.net.HttpURLConnection c=null;
                        try{
                            checkPublicDns(host);
                            stage="EZ Remote · porta 8080";
                            c=(java.net.HttpURLConnection)new java.net.URL("http",console,8080,"/__local__/install_url").openConnection(java.net.Proxy.NO_PROXY);
                            c.setConnectTimeout(5000);c.setReadTimeout(60000);c.setInstanceFollowRedirects(false);c.setRequestMethod("POST");c.setDoOutput(true);
                            c.setRequestProperty("Content-Type","application/json; charset=UTF-8");
                            org.json.JSONObject payload=new org.json.JSONObject();
                            payload.put("url",raw);payload.put("enable_rpi",true);payload.put("use_disk_cache",false);payload.put("use_alldebrid",false);payload.put("use_realdebrid",false);
                            byte[] bytes=payload.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                            c.setFixedLengthStreamingMode(bytes.length);
                            try(java.io.OutputStream out=c.getOutputStream()){out.write(bytes);}
                            int code=c.getResponseCode();stage+=" · HTTP "+code;
                            if(code!=200)throw new Exception("Resposta HTTP diferente de 200.");
                            try(java.io.InputStream in=c.getInputStream();java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
                                byte[] buf=new byte[4096];int n;
                                while((n=in.read(buf))!=-1){if(out.size()+n>65536)throw new Exception("Resposta acima do limite.");out.write(buf,0,n);}
                                org.json.JSONObject response=new org.json.JSONObject(out.toString("UTF-8")).optJSONObject("result");
                                if(response==null||!response.optBoolean("success"))throw new Exception("Comando recusado pelo instalador.");
                            }
                            ok=true;result="Comando aceito pelo PS4. Confira o progresso nas notificações do console e se continua após fechar o Lab. Aceitação não confirma download concluído.";
                        }catch(Exception e){result=stage+"\n"+String.valueOf(e.getMessage()).replaceAll("https?://[^\\s]+","[URL omitida]");}
                        finally{if(c!=null)c.disconnect();}
                        final boolean accepted=ok;final String message=result;
                        runOnUiThread(()->{
                            sending=false;if(isFinishing()||isDestroyed())return;
                            trace(accepted?"PS4 aceitou o comando.":"Falha no envio · "+message);
                            status.setText(accepted?"Comando aceito. Confira o PS4.":"Falha no envio ao PS4.");
                            if(label!=status)label.setText(status.getText());
                            new AlertDialog.Builder(this).setTitle(accepted?"Comando aceito":"Falha no teste").setMessage(message).setPositiveButton("OK",null).show();
                        });
                    },"rootz-lab-transfer").start();
                });
            });
            confirm.show();
        });
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private boolean valid(String raw){
        try { Uri u=Uri.parse(raw); return "https".equalsIgnoreCase(u.getScheme()) && u.getHost()!=null && u.getUserInfo()==null && u.getPort()==-1; }
        catch(Exception e){return false;}
    }
    private Button button(String label){Button b=new Button(this);b.setText(label);b.setAllCaps(false);return b;}
    // Local synthetic pages, no external request or custom HTTP headers.
    private WebResourceResponse localOriginTest(WebResourceRequest request) {
        Uri u=request.getUrl();
        String host=u.getHost();
        if(!"origin.browserlab.test".equals(host) && !"destination.browserlab.test".equals(host)) return null;
        String html;
        if(TEST_ORIGIN.equals(u.toString())){
            html="<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head>"
                +"<body><h2>Origem de teste</h2><p>Esta página é simulada localmente pelo laboratório.</p>"
                +"<p><a id='test-link' href='"+TEST_DEST+"'>Abrir destino pelo link real</a></p></body></html>";
        }else if(TEST_DEST.equals(u.toString())){
            String ref="";
            for(java.util.Map.Entry<String,String> h:request.getRequestHeaders().entrySet())
                if("Referer".equalsIgnoreCase(h.getKey())) ref=h.getValue();
            testRequestReferrer=ref;
            html="<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head>"
                +"<body><h2>Destino de teste</h2><p>Origem informada pelo documento:</p><pre id='ref'></pre>"
                +"<script>document.getElementById('ref').textContent=document.referrer||'(nenhuma)';</script></body></html>";
        }else html="<!doctype html><html><body>Recurso de teste indisponível.</body></html>";
        return new WebResourceResponse("text/html","UTF-8",new java.io.ByteArrayInputStream(html.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
    private void originTestMenu(){
        String[] choices={"Abrir página de origem","Seguir link da página pelo botão","Abrir destino diretamente"};
        new AlertDialog.Builder(this).setTitle("Teste local de origem").setItems(choices,(d,which)->{
            if(which==0){testRequestReferrer="";web.loadUrl(TEST_ORIGIN);}
            else if(which==1){
                if(!TEST_ORIGIN.equals(web.getUrl())){status.setText("Abra primeiro a página de origem do teste.");return;}
                web.evaluateJavascript("(function(){var a=document.getElementById('test-link');if(a)a.click();})()",null);
            }else{testRequestReferrer="";web.loadUrl(TEST_DEST);}
        }).setNegativeButton("Fechar",null).show();
    }
    // General-purpose page navigation: list only rendered HTTPS anchors.
    // Follow the original anchor as authored; do not change its target, rel,
    // referrer policy, URL, cookies or request headers.
    private void pageLinksMenu(){
        final String page=web.getUrl();
        if(rootzShare(page)){status.setText("Para testar o Rootz, use o botão oficial diretamente na página.");return;}
        if(!valid(page)){status.setText("Abra uma página HTTPS primeiro.");return;}
        final String scan="(function(){return Array.from(document.querySelectorAll('a[href]')).map(function(a,i){"
            +"var s=getComputedStyle(a);if(!a.getClientRects().length||s.visibility!=='visible'||s.display==='none'||!a.href.startsWith('https:')||a.hasAttribute('download'))return null;"
            +"var label=(a.innerText||a.getAttribute('aria-label')||a.title||'Link').trim().slice(0,100);"
            +"return {index:i,label:label,href:a.href};}).filter(Boolean).slice(0,200);})()";
        web.evaluateJavascript(scan,result->{
            if(!page.equals(web.getUrl())||isFinishing())return;
            try{
                org.json.JSONArray links=new org.json.JSONArray(result);
                java.util.ArrayList<org.json.JSONObject> items=new java.util.ArrayList<>();
                java.util.ArrayList<String> labels=new java.util.ArrayList<>();
                for(int i=0;i<links.length();i++){
                    org.json.JSONObject item=links.getJSONObject(i);
                    String href=item.getString("href");
                    if(!valid(href))continue;
                    items.add(item);
                    labels.add(item.optString("label","Link")+" · "+Uri.parse(href).getHost());
                }
                if(items.isEmpty()){status.setText("Nenhum link HTTPS visível encontrado. Use os controles da própria página.");return;}
                new AlertDialog.Builder(this).setTitle("Links visíveis da página")
                    .setItems(labels.toArray(new String[0]),(d,which)->{
                        if(!page.equals(web.getUrl())){status.setText("A página mudou. Abra a lista novamente.");return;}
                        org.json.JSONObject item=items.get(which);
                        final String href=item.optString("href");
                        final int index=item.optInt("index",-1);
                        new AlertDialog.Builder(this).setTitle("Seguir link original?")
                            .setMessage(item.optString("label","Link")+"\nDestino: "+Uri.parse(href).getHost()+"\nO laboratório não baixa arquivos.")
                            .setNegativeButton("Cancelar",null)
                            .setPositiveButton("Abrir",(confirm,w)->{
                                if(!page.equals(web.getUrl())){status.setText("A página mudou. Abra a lista novamente.");return;}
                                String script="(function(){if(location.href!=="+org.json.JSONObject.quote(page)+")return false;"
                                    +"var a=document.querySelectorAll('a[href]')["+index+"];"
                                    +"if(!a||a.href!=="+org.json.JSONObject.quote(href)+"||a.hasAttribute('download')||!a.getClientRects().length||getComputedStyle(a).visibility!=='visible')return false;"
                                    +"a.click();return true;})()";
                                trace("Botão do laboratório: ação solicitada.");
                                final int before=navigationEvents;
                                status.setText("Solicitando navegação pelo link original...");
                                web.evaluateJavascript(script,value->{
                                    if("false".equals(value)){trace("Link mudou ou não está visível.");status.setText("O link mudou ou deixou de estar visível.");return;}
                                    if(!"true".equals(value)){status.setText("Não foi possível confirmar a ação na página.");return;}
                                    web.postDelayed(()->{
                                        if(!isFinishing()&&navigationEvents==before&&page.equals(web.getUrl())){
                                            trace("Nenhuma navegação observada após a ação.");
                                            status.setText("Nenhuma navegação observada. Consulte Diagnóstico.");
                                        }
                                    },2500);
                                });
                            }).show();
                    }).setNegativeButton("Fechar",null).show();
            }catch(Exception e){status.setText("Não foi possível listar os links da página.");}
        });
    }
    private void describePage(WebView view,TextView label,String url){
        if(!valid(url))return;
        label.setText("Página aberta: "+Uri.parse(url).getHost());
        view.evaluateJavascript("document.referrer",value->{
            if(!url.equals(view.getUrl())||isFinishing())return;
            try{
                Object parsed=new org.json.JSONTokener(value).nextValue();
                String origin=parsed instanceof String?Uri.parse((String)parsed).getHost():null;
                label.setText("Página aberta: "+Uri.parse(url).getHost()+"\nOrigem do documento: "+(origin==null?"nenhuma informada":origin));
            }catch(Exception ignored){}
        });
    }
    private boolean showChildWindow(android.os.Message message){
        if(isFinishing()||childWindow!=null||message==null||!(message.obj instanceof WebView.WebViewTransport))return false;
        final String parentPage=web.getUrl();
        final android.app.Dialog popup=new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar);
        final WebView child=new WebView(this);
        child.getSettings().setJavaScriptEnabled(true);
        child.getSettings().setDomStorageEnabled(true);
        child.getSettings().setAllowFileAccess(false);
        child.getSettings().setAllowContentAccess(false);
        child.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        child.getSettings().setSupportMultipleWindows(true);
        child.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
        if(android.os.Build.VERSION.SDK_INT>=26)child.getSettings().setSafeBrowsingEnabled(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(child,false);
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(0xff111111);
        TextView info=new TextView(this);
        info.setText("Nova janela solicitada pelo site");
        info.setTextColor(Color.WHITE);info.setPadding(dp(12),dp(8),dp(12),dp(8));
        panel.addView(info);
        Button close=button("Fechar janela e voltar");
        panel.addView(close,new LinearLayout.LayoutParams(-1,dp(48)));
        Button restore=button("Voltar à página original");
        panel.addView(restore,new LinearLayout.LayoutParams(-1,dp(48)));
        restore.setOnClickListener(v->returnToOriginal());
        panel.addView(child,new LinearLayout.LayoutParams(-1,0,1));
        child.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){return rejectNavigation(req.getUrl().toString(),info);}
            @Override public boolean shouldOverrideUrlLoading(WebView v,String url){return rejectNavigation(url,info);}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){return unwantedHost(req.getUrl().getHost())?blockedResource():null;}
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){recoverBlockedPage(v,info,url);}
            @Override public void onPageFinished(WebView v,String url){if(!unwantedUrl(url))describePage(v,info,url);else recoverBlockedPage(v,info,url);}
            @Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError error){
                if(req.isForMainFrame())info.setText("Falha: "+error.getDescription());
            }
            @Override public void onReceivedHttpError(WebView v,WebResourceRequest req,WebResourceResponse response){
                if(req.isForMainFrame())info.setText("HTTP "+response.getStatusCode());
            }
        });
        child.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onCreateWindow(WebView v,boolean dialog,boolean gesture,android.os.Message msg){
                info.setText("Outra janela solicitada; feche a atual primeiro.");return false;
            }
            @Override public void onCloseWindow(WebView v){popup.dismiss();}
        });
        child.setDownloadListener((url,ua,disposition,mime,length)->{String page=child.getUrl();rootzDownload(rootzShare(page)?page:((page==null||"about:blank".equals(page))?parentPage:page),url,disposition,mime,length,info);});
        close.setOnClickListener(v->popup.dismiss());
        popup.setContentView(panel);
        popup.setOnDismissListener(v->{childWindow=null;child.stopLoading();panel.removeView(child);child.destroy();});
        childWindow=popup;
        popup.show();popup.getWindow().setLayout(-1,-1);
        ((WebView.WebViewTransport)message.obj).setWebView(child);
        message.sendToTarget();
        return true;
    }
    private void openBrave(boolean customTab) {
        String raw=address.getText().toString().trim();
        if(!valid(raw)){status.setText("Informe um endereço HTTPS válido.");return;}
        android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_VIEW,Uri.parse(raw));
        intent.setPackage("com.brave.browser");
        if(customTab){
            Bundle options=new Bundle();
            options.putBinder("android.support.customtabs.extra.SESSION",null);
            options.putInt("android.support.customtabs.extra.TOOLBAR_COLOR",0xff141414);
            options.putInt("androidx.browser.customtabs.extra.COLOR_SCHEME",2);
            intent.putExtras(options);
            intent.putExtra("android.support.customtabs.extra.TITLE_VISIBILITY",1);
        }
        try{
            startActivity(intent);
            status.setText(customTab?"Solicitada aba personalizada do Brave. Feche a aba para retornar ao laboratório.":"Solicitada abertura no aplicativo Brave.");
        }catch(android.content.ActivityNotFoundException e){
            status.setText("Brave não encontrado. Instale o Brave estável (com.brave.browser).");
        }catch(SecurityException e){
            status.setText("O Android não permitiu abrir o Brave.");
        }
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xff111111);root.setPadding(dp(12),dp(8),dp(12),dp(8));
        TextView title=new TextView(this);title.setText("DECK’S · Browser Lab");title.setTextColor(0xffe9c12e);title.setTextSize(21);root.addView(title);
        TextView guide=new TextView(this);guide.setText("Teste de Rootz: abra um PKG autorizado, toque no botão original, confirme o arquivo e informe o IP do PS4. Compare também no Brave ou Firefox. Nenhuma sessão é compartilhada. Proteção contra redirecionamentos conhecidos ativa.");guide.setTextColor(0xffcccccc);guide.setTextSize(12);root.addView(guide);
        address=new EditText(this);address.setSingleLine(true);address.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);address.setHint("https://…");address.setTextColor(Color.WHITE);root.addView(address);
        LinearLayout buttons=new LinearLayout(this);
        Button open=button("Abrir endereço"),back=button("Voltar à origem"),reset=button("Limpar sessão");
        for(Button b:new Button[]{open,back,reset})buttons.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));root.addView(buttons);
        LinearLayout braveButtons=new LinearLayout(this);
        Button braveTab=button("Brave integrado"),braveApp=button("Brave externo"),firefox=button("Firefox");
        firefox.setOnClickListener(v->{String raw=address.getText().toString().trim();if(!valid(raw)){status.setText("Informe um endereço HTTPS válido.");return;}try{android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_VIEW,Uri.parse(raw));intent.setPackage("org.mozilla.firefox");startActivity(intent);}catch(Exception e){status.setText("Firefox não encontrado ou abertura indisponível.");}});
        for(Button b:new Button[]{braveTab,braveApp,firefox})braveButtons.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));
        root.addView(braveButtons);
        braveTab.setOnClickListener(v->openBrave(true));
        braveApp.setOnClickListener(v->openBrave(false));
        Button testOrigin=button("Teste local de origem");
        root.addView(testOrigin,new LinearLayout.LayoutParams(-1,dp(44)));
        testOrigin.setOnClickListener(v->originTestMenu());
        Button pageLinks=button("Links da página");
        root.addView(pageLinks,new LinearLayout.LayoutParams(-1,dp(44)));
        pageLinks.setOnClickListener(v->pageLinksMenu());
        Button diagnostic=button("Diagnóstico");
        root.addView(diagnostic,new LinearLayout.LayoutParams(-1,dp(44)));
        diagnostic.setOnClickListener(v->showDiagnosticReport());
        status=new TextView(this);status.setText("Nenhum endereço aberto.");status.setTextColor(0xffcccccc);status.setTextSize(12);root.addView(status);
        web=new WebView(this);web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);web.getSettings().setSupportMultipleWindows(true);web.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
        if(android.os.Build.VERSION.SDK_INT>=26)web.getSettings().setSafeBrowsingEnabled(true);
        CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onConsoleMessage(ConsoleMessage msg){
                String m=msg.message();
                if(m!=null&&m.matches("DECKLAB_CLICK:(real|programatico):(cancelado|nao_cancelado)")){
                    trace("Evento DOM: "+(m.contains(":real:")?"toque real":"clique programático")
                        + (m.endsWith(":cancelado")?" · ação padrão cancelada pelo código da página":" · ação padrão não cancelada"));
                    return true;
                }
                if(msg.messageLevel()==ConsoleMessage.MessageLevel.ERROR)trace("A página registrou um erro JavaScript.");
                return super.onConsoleMessage(msg);
            }
            @Override public boolean onCreateWindow(WebView v,boolean dialog,boolean gesture,android.os.Message message){
                navigationEvents++;
                trace("Nova janela solicitada · "+(gesture?"com gesto do usuário":"sem gesto do usuário"));
                if(!gesture){
                    trace("Janela sem gesto recusada pela política do navegador.");
                    status.setText("Nova janela sem toque direto: não aberta. Use o link na própria página.");
                    return false;
                }
                boolean opened=showChildWindow(message);
                trace(opened?"Nova janela aberta.":"Nova janela não aberta.");
                status.setText(opened?"Nova janela aberta. A página original foi preservada.":"Não foi possível abrir a nova janela.");
                return opened;
            }
        });
        web.setWebViewClient(new WebViewClient(){
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){
                if(unwantedUrl(url)){recoverBlockedPage(v,status,url);return;}
                navigationEvents++;
                trace("Navegação iniciada.");
                status.setText("Navegando: "+Uri.parse(url).getHost());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){
                boolean blocked=rejectNavigation(req.getUrl().toString(),status);
                if(req.isForMainFrame()&&!unwantedHost(req.getUrl().getHost()))trace(blocked?"Endereço recusado pela regra HTTPS.":"Navegação principal permitida.");
                return blocked;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view,String url){return rejectNavigation(url,status);}
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest req){return unwantedHost(req.getUrl().getHost())?blockedResource():localOriginTest(req);}
            @Override public void onPageFinished(WebView view,String url){
                if(unwantedUrl(url)){recoverBlockedPage(view,status,url);return;}
                if(valid(url)){trace("Página carregada.");observePageClicks(view);}
                if(TEST_DEST.equals(url)){
                    String header=testRequestReferrer;
                    view.evaluateJavascript("document.referrer",value->{
                        if(TEST_DEST.equals(view.getUrl())) status.setText("Origem do documento: "+value+"\\nReferer observado na WebView: "+(header.isEmpty()?"não exposto":header));
                    });
                }else if(valid(url)){
                    status.setText("Página aberta: "+Uri.parse(url).getHost());
                    view.evaluateJavascript("document.referrer",value->{
                        if(!url.equals(view.getUrl()))return;
                        try{
                            Object parsed=new org.json.JSONTokener(value).nextValue();
                            String origin=parsed instanceof String?Uri.parse((String)parsed).getHost():null;
                            status.setText("Página aberta: "+Uri.parse(url).getHost()+"\nOrigem do documento: "+(origin==null?"nenhuma informada":origin));
                        }catch(Exception ignored){}
                    });
                }
            }
            @Override public void onReceivedHttpError(WebView view,WebResourceRequest req,WebResourceResponse resp){if(req.isForMainFrame()){trace("Resposta HTTP "+resp.getStatusCode());status.setText("HTTP "+resp.getStatusCode()+" · "+req.getUrl().getHost());}}
            @Override public void onReceivedError(WebView view,WebResourceRequest req,WebResourceError error){if(req.isForMainFrame()){trace("Erro de navegação: código "+error.getErrorCode());status.setText("Erro: "+error.getDescription());}}
        });
        web.setDownloadListener((url,ua,disposition,mime,length)->rootzDownload(web.getUrl(),url,disposition,mime,length,status));
        root.addView(web,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));
        open.setOnClickListener(v->{String value=address.getText().toString().trim();if(!valid(value)){status.setText("Informe um endereço HTTPS válido.");return;}if(rejectNavigation(value,status))return;originalAddress=value;status.setText("Abrindo endereço…");web.loadUrl(value);});
        back.setOnClickListener(v->returnToOriginal());
        reset.setOnClickListener(v->{originalAddress="";web.stopLoading();web.loadUrl("about:blank");web.clearCache(true);web.clearHistory();WebStorage.getInstance().deleteAllData();open.setEnabled(false);CookieManager.getInstance().removeAllCookies(done->{CookieManager.getInstance().flush();web.clearHistory();status.setText("Sessão da WebView limpa. A sessão do Brave não foi alterada.");open.setEnabled(true);});});
        setContentView(root);
    }
    @Override public void onBackPressed(){if(childWindow!=null){childWindow.dismiss();return;}if(valid(originalAddress)&&!originalAddress.equals(web.getUrl())){returnToOriginal();return;}super.onBackPressed();}
    @Override public void onDestroy(){if(childWindow!=null)childWindow.dismiss();if(web!=null)web.destroy();super.onDestroy();}
}