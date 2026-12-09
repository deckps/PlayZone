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
    private EditText address;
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
        final android.app.Dialog popup=new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar);
        final WebView child=new WebView(this);
        child.getSettings().setJavaScriptEnabled(true);
        child.getSettings().setDomStorageEnabled(true);
        child.getSettings().setAllowFileAccess(false);
        child.getSettings().setAllowContentAccess(false);
        child.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        child.getSettings().setSupportMultipleWindows(true);
        child.getSettings().setJavaScriptCanOpenWindowsAutomatically(false);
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
        panel.addView(child,new LinearLayout.LayoutParams(-1,0,1));
        child.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){return !valid(req.getUrl().toString());}
            @Override public void onPageFinished(WebView v,String url){describePage(v,info,url);}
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
        child.setDownloadListener((url,ua,disposition,mime,length)->info.setText("Solicitação de arquivo detectada. Nenhum download iniciado."));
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
        TextView guide=new TextView(this);guide.setText("Compare o mesmo endereço no navegador interno e no Brave. A aba personalizada usa o Brave instalado; o laboratório não controla seus cookies, verificações ou downloads.");guide.setTextColor(0xffcccccc);guide.setTextSize(12);root.addView(guide);
        address=new EditText(this);address.setSingleLine(true);address.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);address.setHint("https://…");address.setTextColor(Color.WHITE);root.addView(address);
        LinearLayout buttons=new LinearLayout(this);
        Button open=button("Abrir endereço"),back=button("Voltar"),reset=button("Limpar sessão");
        for(Button b:new Button[]{open,back,reset})buttons.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));root.addView(buttons);
        LinearLayout braveButtons=new LinearLayout(this);
        Button braveTab=button("Brave integrado"),braveApp=button("Brave externo");
        for(Button b:new Button[]{braveTab,braveApp})braveButtons.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));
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
                navigationEvents++;
                trace("Navegação iniciada.");
                status.setText("Navegando: "+Uri.parse(url).getHost());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){
                boolean blocked=!valid(req.getUrl().toString());
                if(req.isForMainFrame())trace(blocked?"Endereço recusado pela regra HTTPS.":"Navegação principal permitida.");
                return blocked;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest req){return localOriginTest(req);}
            @Override public void onPageFinished(WebView view,String url){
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
        web.setDownloadListener((url,ua,disposition,mime,length)->{
            String host=valid(url)?Uri.parse(url).getHost():"endereço não HTTPS";
            status.setText("Solicitação de arquivo detectada · "+host);
            new AlertDialog.Builder(this).setTitle("Solicitação detectada").setMessage("Origem: "+host+"\nTamanho informado: "+(length>=0?length+" bytes":"desconhecido")+"\n\nEste laboratório não baixa arquivos nem envia ao PS4.").setPositiveButton("OK",null).show();
        });
        root.addView(web,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));
        open.setOnClickListener(v->{String value=address.getText().toString().trim();if(!valid(value)){status.setText("Informe um endereço HTTPS válido.");return;}status.setText("Abrindo endereço…");web.loadUrl(value);});
        back.setOnClickListener(v->{if(web.canGoBack())web.goBack();});
        reset.setOnClickListener(v->{web.stopLoading();web.loadUrl("about:blank");web.clearCache(true);web.clearHistory();WebStorage.getInstance().deleteAllData();open.setEnabled(false);CookieManager.getInstance().removeAllCookies(done->{CookieManager.getInstance().flush();web.clearHistory();status.setText("Sessão da WebView limpa. A sessão do Brave não foi alterada.");open.setEnabled(true);});});
        setContentView(root);
    }
    @Override public void onDestroy(){if(childWindow!=null)childWindow.dismiss();if(web!=null)web.destroy();super.onDestroy();}
}