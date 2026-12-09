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
    private WebView web;
    private TextView status;
    private EditText address;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private boolean valid(String raw){
        try { Uri u=Uri.parse(raw); return "https".equalsIgnoreCase(u.getScheme()) && u.getHost()!=null && u.getUserInfo()==null && u.getPort()==-1; }
        catch(Exception e){return false;}
    }
    private Button button(String label){Button b=new Button(this);b.setText(label);b.setAllCaps(false);return b;}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xff111111);root.setPadding(dp(12),dp(8),dp(12),dp(8));
        TextView title=new TextView(this);title.setText("DECK’S · Browser Lab");title.setTextColor(0xffe9c12e);title.setTextSize(21);root.addView(title);
        TextView guide=new TextView(this);guide.setText("Teste de navegação em páginas e arquivos próprios ou autorizados. Abra a origem visível e siga os links reais, ou compare com uma abertura direta em sessão limpa.");guide.setTextColor(0xffcccccc);guide.setTextSize(12);root.addView(guide);
        address=new EditText(this);address.setSingleLine(true);address.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);address.setHint("https://…");address.setTextColor(Color.WHITE);root.addView(address);
        LinearLayout buttons=new LinearLayout(this);
        Button open=button("Abrir endereço"),back=button("Voltar"),reset=button("Limpar sessão");
        for(Button b:new Button[]{open,back,reset})buttons.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));root.addView(buttons);
        status=new TextView(this);status.setText("Nenhum endereço aberto.");status.setTextColor(0xffcccccc);status.setTextSize(12);root.addView(status);
        web=new WebView(this);web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);web.getSettings().setSupportMultipleWindows(false);
        CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){return !valid(req.getUrl().toString());}
            @Override public void onPageFinished(WebView view,String url){if(valid(url))status.setText("Página aberta: "+Uri.parse(url).getHost());}
            @Override public void onReceivedHttpError(WebView view,WebResourceRequest req,WebResourceResponse resp){if(req.isForMainFrame())status.setText("HTTP "+resp.getStatusCode()+" · "+req.getUrl().getHost());}
            @Override public void onReceivedError(WebView view,WebResourceRequest req,WebResourceError error){if(req.isForMainFrame())status.setText("Erro: "+error.getDescription());}
        });
        web.setDownloadListener((url,ua,disposition,mime,length)->{
            String host=valid(url)?Uri.parse(url).getHost():"endereço não HTTPS";
            status.setText("Solicitação de arquivo detectada · "+host);
            new AlertDialog.Builder(this).setTitle("Solicitação detectada").setMessage("Origem: "+host+"\nTamanho informado: "+(length>=0?length+" bytes":"desconhecido")+"\n\nEste laboratório não baixa arquivos nem envia ao PS4.").setPositiveButton("OK",null).show();
        });
        root.addView(web,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));
        open.setOnClickListener(v->{String value=address.getText().toString().trim();if(!valid(value)){status.setText("Informe um endereço HTTPS válido.");return;}status.setText("Abrindo endereço…");web.loadUrl(value);});
        back.setOnClickListener(v->{if(web.canGoBack())web.goBack();});
        reset.setOnClickListener(v->{web.stopLoading();web.loadUrl("about:blank");web.clearCache(true);web.clearHistory();WebStorage.getInstance().deleteAllData();open.setEnabled(false);CookieManager.getInstance().removeAllCookies(done->{CookieManager.getInstance().flush();web.clearHistory();status.setText("Sessão limpa. Abra o endereço para novo teste.");open.setEnabled(true);});});
        setContentView(root);
    }
    @Override public void onDestroy(){if(web!=null)web.destroy();super.onDestroy();}
}