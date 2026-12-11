
package com.linkgames.admin;

import android.app.Activity;
import android.app.Dialog;
import android.os.Bundle;
import android.net.Uri;
import android.webkit.*;
import androidx.webkit.WebViewAssetLoader;

public class MainActivity extends Activity {


    // Credentials remain in app-private preferences encrypted by Android Keystore.
    private static final String DK_KEY_ALIAS = "admindk.credentials.v1";
    private javax.crypto.SecretKey dkCredentialKey() throws Exception {
        java.security.KeyStore store = java.security.KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        java.security.Key key = store.getKey(DK_KEY_ALIAS, null);
        if (key instanceof javax.crypto.SecretKey) return (javax.crypto.SecretKey) key;
        javax.crypto.KeyGenerator generator = javax.crypto.KeyGenerator.getInstance("AES", "AndroidKeyStore");
        generator.init(new android.security.keystore.KeyGenParameterSpec.Builder(DK_KEY_ALIAS,
            android.security.keystore.KeyProperties.PURPOSE_ENCRYPT | android.security.keystore.KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    private String dkReadCredential(String name) throws Exception {
        String raw = getSharedPreferences("dk_credentials", MODE_PRIVATE).getString(name, "");
        if (raw.isEmpty()) return "";
        String[] parts = raw.split(":", -1);
        if (parts.length != 2) throw new java.io.IOException("Invalid credential");
        javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE, dkCredentialKey(),
            new javax.crypto.spec.GCMParameterSpec(128, android.util.Base64.decode(parts[0], android.util.Base64.NO_WRAP)));
        cipher.updateAAD(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new String(cipher.doFinal(android.util.Base64.decode(parts[1], android.util.Base64.NO_WRAP)),
            java.nio.charset.StandardCharsets.UTF_8);
    }
    private void dkWriteCredential(String name, String value) throws Exception {
        android.content.SharedPreferences.Editor editor = getSharedPreferences("dk_credentials", MODE_PRIVATE).edit();
        if (value.isEmpty()) editor.remove(name);
        else {
            if (value.length() > 4096) throw new java.io.IOException("Invalid credential length");
            javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, dkCredentialKey());
            cipher.updateAAD(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] encrypted = cipher.doFinal(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            editor.putString(name, android.util.Base64.encodeToString(cipher.getIV(), android.util.Base64.NO_WRAP)
                + ":" + android.util.Base64.encodeToString(encrypted, android.util.Base64.NO_WRAP));
        }
        if (!editor.commit()) throw new java.io.IOException("Credential storage failed");
    }
    private void dkInstallCredentials(WebView w) {
        if (!androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.WEB_MESSAGE_LISTENER)) return;
        androidx.webkit.WebViewCompat.addWebMessageListener(w, "DKCredentials",
            java.util.Collections.singleton("https://appassets.androidplatform.net"),
            (view, message, origin, isMainFrame, reply) -> {
                if (!isMainFrame || !"https".equals(origin.getScheme())
                    || !"appassets.androidplatform.net".equals(origin.getHost())) return;
                org.json.JSONObject response = new org.json.JSONObject();
                try {
                    org.json.JSONObject request = new org.json.JSONObject(message.getData());
                    response.put("id", request.optInt("id"));
                    String name = request.optString("name");
                    if (!"github".equals(name) && !"steamgrid".equals(name)) throw new IllegalArgumentException();
                    String op = request.optString("op");
                    if ("read".equals(op)) response.put("value", dkReadCredential(name));
                    else if ("write".equals(op)) dkWriteCredential(name, request.getString("value"));
                    else throw new IllegalArgumentException();
                    response.put("ok", true);
                } catch (Exception e) {
                    try { response.put("ok", false); } catch (Exception ignored) {}
                }
                reply.postMessage(response.toString());
            });
    }
    private ValueCallback<Uri[]> picker;
    private HomebrewUpload homebrewUpload;
    private WebView adminWeb;
    @Override public void onBackPressed() {
        if (adminWeb == null) { super.onBackPressed(); return; }
        adminWeb.evaluateJavascript("typeof window.dkAdminBack === 'function' && window.dkAdminBack()", value -> { if (!"true".equals(value)) MainActivity.super.onBackPressed(); });
    }

    private interface BrowserNavigate {void accept(String raw);}
    // Independent browsing session: never expose the administration JavaScript bridges.
    private static final String DK_COSMETIC_SCRIPT="(function(){\nif(window.__dkCosmetic){window.__dkCosmetic.scan();return}\nconst sels=[\n'ins.adsbygoogle','[data-ad-slot]','[data-ad-unit]','[data-ad-format]','[data-google-query-id]',\n'[id^=\"google_ads_iframe\"]','[id^=\"div-gpt-ad\"]','[id^=\"taboola-\"]','[class~=\"taboola\"]',\n'[class~=\"ad-container\"]','[class~=\"ads-container\"]','[class~=\"ad-banner\"]','[class~=\"ad-overlay\"]','[class~=\"ad-popup\"]','[class~=\"ads-popup\"]','[class~=\"sticky-ad\"]','[class~=\"floating-ad\"]','[class~=\"push-ad\"]','[class~=\"inpage-push\"]','[class~=\"in-page-push\"]','[class~=\"advertisement\"]','[class~=\"advertising-banner\"]','[class~=\"sponsored-ad\"]','[class~=\"ad-wrapper\"]','[class~=\"ad-unit\"]','[class~=\"popunder-ad\"]','[class~=\"ad-interstitial\"]','[class~=\"ad-sticky\"]','[class~=\"ad-notification\"]','[data-ad-network]','[data-ad-placement]',\n'iframe[title=\"Advertisement\" i]','iframe[title=\"Publicidade\" i]','iframe[title=\"Anúncio\" i]','iframe[src*=\"doubleclick.net/\"]','iframe[src*=\"googlesyndication.com/\"]','iframe[src*=\"monetag.com/\"]','iframe[src*=\"adsterra.com/\"]'\n].join(',');\nlet pending=false; const hidden=new WeakSet();\nfunction protectedNode(e){\n if(!e||!e.matches||e===document.body||e===document.documentElement||e.matches('main,article,form,nav,header,footer'))return true;\n const security='[data-sitekey],input[type=\"password\"],iframe[src*=\"captcha\" i],iframe[src*=\"challenges.cloudflare.com\" i],iframe[src*=\"turnstile\" i],[id*=\"captcha\" i],[class*=\"captcha\" i]';\n return !!e.closest('form,'+security)||!!e.querySelector(security)||/^(?:verify|verification|verificação|login|sign in|consent|cookies|download file)$/i.test((e.getAttribute('aria-label')||'').trim());\n}\nfunction hide(e){if(protectedNode(e))return false; e.style.setProperty('display','none','important');e.setAttribute('data-dk-ad-hidden','1');hidden.add(e);return true}\nfunction viewport(){const v=window.visualViewport;return {w:v?v.width:innerWidth,h:v?v.height:innerHeight,x:v?v.offsetLeft:0,y:v?v.offsetTop:0}}\nfunction floating(e){\n const s=getComputedStyle(e),r=e.getBoundingClientRect(),v=viewport();\n return (s.position==='fixed'||s.position==='sticky')&&r.width>=110&&r.height>=30&&r.height<=Math.max(v.h,innerHeight)*.95&&r.bottom>v.y&&r.top<v.y+v.h;\n}\nfunction commercial(e){\n const t=(e.innerText||'').trim().slice(0,900);\n const cta=/(?:^|\\n)\\s*(?:open|shop now|buy now|learn more|comprar|saiba mais|ver oferta|abrir)\\s*(?:[→›»]|$)/im.test(t);\n const storeLink=!!e.querySelector('a[href*=\"shopee.com\" i],a[href*=\"shp.ee/\" i],a[href*=\"tiktok.com\" i],a[href*=\"temu.com\" i],a[href*=\"aliexpress.com\" i]');\n const product=storeLink||/\\b(?:headset|bluetooth|frete|desconto|oferta|promoção|compre|produto|shopping|shop|sale)\\b|R\\$\\s*\\d/i.test(t);\n const close=!!e.querySelector('[aria-label*=\"close\" i],[aria-label*=\"fechar\" i],[title*=\"close\" i],[title*=\"fechar\" i]')||[...e.querySelectorAll('button,[role=\"button\"],span')].some(n=>/^[×✕✖x]$/i.test((n.textContent||'').trim()));\n return t.length<=850&&((storeLink&&close)||(t.length>=20&&cta&&product&&(close||!!e.querySelector('img'))));\n}\nfunction manualAt(x,y){\n const v=viewport(),px=v.x+x*v.w,py=v.y+y*v.h;\n let e=document.elementFromPoint(px,py);if(!e)return false;\n let fallback=null,commercialCard=null;\n for(let n=e,i=0;n&&i<12;n=n.parentElement,i++){\n  if(protectedNode(n))break;\n  const r=n.getBoundingClientRect();\n  if(r.width<70||r.height<25||r.width>v.w*1.15||r.height>Math.max(v.h,innerHeight)*.95)continue;\n  if(commercial(n))commercialCard=n;\n  if(floating(n)&&!fallback)fallback=n;\n  if(!fallback&&n.matches('iframe'))fallback=n;\n }\n return hide(commercialCard||fallback);\n}\nfunction scan(){pending=false; if(!document.documentElement)return;\n document.querySelectorAll(sels).forEach(e=>{if(!hidden.has(e)||getComputedStyle(e).display!=='none')hide(e)});\n // A floating commercial card explicitly labelled as an advertisement can be hidden\n // without treating ordinary page dialogs or game content as ads.\n for(const e of document.querySelectorAll('div,aside,section,iframe')){\n  if(e.closest('[data-dk-ad-hidden]')&&getComputedStyle(e).display==='none')continue;\n  const s=e.style,cls=String(e.className||''),id=e.id||'';\n  if(!s.position&&!/(ad|push|float|sticky|banner|promo|sponsor)/i.test(cls+' '+id)&&!floating(e)&&!commercial(e))continue;\n  if(protectedNode(e))continue;\n  const floatParent=(()=>{for(let n=e,i=0;n&&i<8;n=n.parentElement,i++){if(protectedNode(n))break;if(floating(n))return n}return null})();\n  if(!floatParent)continue;\n  if(commercial(e)){hide(commercial(floatParent)?floatParent:e);continue;}\n  if(!floating(e))continue;\n  const label=[e.getAttribute('aria-label'),e.getAttribute('title'),e.getAttribute('data-label')].filter(Boolean).join(' ');\n  const text=(e.innerText||'').trim().slice(0,450);\n  if(/^(advertisement|publicidade|anúncio|sponsored|patrocinado)$/i.test(label.trim())||/^(Publicidade|Anúncio|Sponsored|Patrocinado|Advertisement)(\\s|$)/i.test(text)||/(?:^|[-_\\s])(inpage[-_]?push|in[-_]page[-_]push|push[-_]ad|floating[-_]ad|ad[-_]overlay|ad[-_]popup)(?:$|[-_\\s])/i.test(cls+' '+id))hide(e);\n }\n}\nfunction schedule(){if(!pending){pending=true;setTimeout(scan,180)}}\nwindow.__dkCosmetic={scan:schedule,pickAt:manualAt};\nnew MutationObserver(schedule).observe(document.documentElement,{childList:true,subtree:true,attributes:true,attributeFilter:['class','id','style','aria-label','title','src','href']});window.addEventListener('resize',schedule,{passive:true});window.addEventListener('scroll',schedule,{passive:true});schedule();\n})();";
    private static final String[] DK_AD_DOMAINS={
        "doubleclick.net","googlesyndication.com","googleadservices.com",
        "adservice.google.com","adnxs.com","adsrvr.org","advertising.com",
        "taboola.com","outbrain.com","popads.net","popcash.net","propellerads.com",
        "adsterra.com","exoclick.com","adform.net","criteo.com","criteo.net",
        "pubmatic.com","rubiconproject.com","openx.net","smartadserver.com",
        "revcontent.com","adroll.com","trafficjunky.net",
        "monetag.com","ad-maven.com","ad-maven.net","mgid.com","hilltopads.net",
        "pushground.com","richads.com","zeropark.com","adnium.com","bidvertiser.com"
    };
    private boolean dkAdDomain(String host){
        if(host==null)return false;
        host=host.toLowerCase(java.util.Locale.ROOT);
        if(host.endsWith("."))host=host.substring(0,host.length()-1);
        for(String domain:DK_AD_DOMAINS)if(host.equals(domain)||host.endsWith("."+domain))return true;
        return false;
    }
    private boolean dkBrowserUrl(String raw){
        try{
            java.net.URI u=new java.net.URI(raw);
            String host=u.getHost();
            return "https".equalsIgnoreCase(u.getScheme())&&host!=null&&u.getUserInfo()==null
                &&!host.equalsIgnoreCase("appassets.androidplatform.net")
                &&!host.equalsIgnoreCase("appassets.androidplatform.net.");
        }catch(Exception e){return false;}
    }
    private boolean dkSourcePage(String raw){
        try{
            java.net.URI u=new java.net.URI(raw);String host=u.getHost(),path=u.getPath();
            return dkBrowserUrl(raw)&&("superpsx.com".equalsIgnoreCase(host)||"www.superpsx.com".equalsIgnoreCase(host))
                &&(u.getPort()==-1||u.getPort()==443)&&u.getRawQuery()==null&&path!=null&&!path.isEmpty()&&!path.equals("/")
                &&!path.toLowerCase(java.util.Locale.ROOT).matches("^/(?:wp-.*|(?:category|tag|author|page)(?:/.*)?)$");
        }catch(Exception e){return false;}
    }
    private boolean dkCommercialRedirect(String host){
        if(host==null)return false;
        host=host.toLowerCase(java.util.Locale.ROOT).replaceFirst("\\.$","");
        String[] domains={"shopee.com.br","shopee.com","shopee.sg","shp.ee","shope.ee","tiktok.com","tiktokv.com","tiktokshop.com","tiktokglobalshop.com","temu.com","temu.to","aliexpress.com","aliexpress.us","shein.com","kwai.com"};
        for(String d:domains)if(host.equals(d)||host.endsWith("."+d))return true;
        return false;
    }
    private boolean dkPackageTrustedHost(String host){
        if(host==null)return false;
        host=host.toLowerCase(java.util.Locale.ROOT);
        return host.equals("superpsx.com")||host.equals("www.superpsx.com")||host.equals("mocha.my")||host.equals("www.mocha.my");
    }
    private int dkBrowserDp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private android.widget.Button dkBrowserButton(String title){
        android.widget.Button b=new android.widget.Button(this);
        b.setText(title);b.setAllCaps(false);b.setTextColor(0xfff5efff);b.setTextSize(12);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(dkBrowserDp(40));b.setMinimumHeight(dkBrowserDp(40));
        b.setPadding(dkBrowserDp(4),0,dkBrowserDp(4),0);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xff302341);bg.setCornerRadius(dkBrowserDp(9));bg.setStroke(dkBrowserDp(1),0xff644b83);
        b.setBackground(bg);return b;
    }
    private void dkBrowserCopy(String url){
        if(!dkBrowserUrl(url)){
            android.widget.Toast.makeText(this,"Nenhum endereço HTTPS válido para copiar.",android.widget.Toast.LENGTH_SHORT).show();return;
        }
        android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if(clipboard!=null){clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Link",url));android.widget.Toast.makeText(this,"Link copiado.",android.widget.Toast.LENGTH_SHORT).show();}
    }
    private void dkDesktopSettings(WebView view,boolean desktop,String mobileAgent){
        WebSettings settings=view.getSettings();
        settings.setUserAgentString(desktop
            ? "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            : mobileAgent);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setSupportZoom(true);
        view.setInitialScale(0);
    }
    private void dkOpenBrowser(){ dkOpenBrowser(null); }
    private void dkOpenBrowser(String initialUrl){ dkOpenBrowser(initialUrl,0); }
    private void dkOpenBrowser(String initialUrl,int artTicket){ dkOpenBrowser(initialUrl,artTicket,0); }
    private boolean dkHostedShare(String raw){
        try{
            java.net.URI u=new java.net.URI(raw);
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getUserInfo()!=null||u.getPort()!=-1||u.getHost()==null)return false;
            String h=u.getHost().toLowerCase(java.util.Locale.ROOT),p=u.getRawPath();
            if(p==null)return false;
            if(h.equals("mocha.my"))return p.matches("/share/[A-Za-z0-9_-]+/?");
            if(h.equals("mediafire.com")||h.equals("www.mediafire.com"))return p.matches("(?i)/file/[A-Za-z0-9_-]+/[^/]+\\.(pkg|rar|zip)(/file)?/?");
            if(h.equals("1fichier.com")||h.equals("www.1fichier.com"))return p.equals("/")&&u.getRawQuery()!=null&&u.getRawQuery().matches("[A-Za-z0-9]+");
            return false;
        }catch(Exception e){return false;}
    }

    private boolean dkPsDescriptionPage(String raw){
        try{
            java.net.URI u=new java.net.URI(raw);String p=u.getPath();
            return "https".equalsIgnoreCase(u.getScheme())&&"store.playstation.com".equalsIgnoreCase(u.getHost())
                &&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)&&p!=null&&p.matches("/pt-br/(?:product|concept)/[^/]+/?");
        }catch(Exception e){return false;}
    }
    private static final String DK_PS_DESCRIPTION_SCRIPT="(function(){\n const clean=s=>String(s||'').replace(/\\r/g,'').replace(/[ \\t]+/g,' ').replace(/\\n{3,}/g,'\\n\\n').trim();\n const valid=s=>s.length>=30&&s.length<=12000;\n const selected=clean(window.getSelection&&window.getSelection().toString());if(valid(selected))return selected;\n const sels=['[data-qa=\"gameInfo#description\"]','[data-qa$=\"#description\"]','[data-qa*=\"gameInfo#description\"]','[data-testid=\"game-description\"]','[itemprop=\"description\"]'];\n for(const selector of sels){for(const e of document.querySelectorAll(selector)){const text=clean(e.innerText);if(valid(text))return text}}\n for(const h of document.querySelectorAll('h2,h3,h4')){\n  if(!/^informações do jogo e jurídicas$/i.test(clean(h.innerText)))continue;\n  let n=h.nextElementSibling;\n  for(let i=0;n&&i<4;i++,n=n.nextElementSibling){\n   if(n.matches('dl,table,h2,h3,h4')||/^(Plataforma|Lançamento|Distribuidora|Gêneros):/i.test(clean(n.innerText)))break;\n   const candidate=clean(n.innerText);if(valid(candidate)&&!/(?:^|\\n)\\s*(?:Plataforma|Lançamento|Distribuidora|Gêneros):/i.test(candidate))return candidate;\n  }\n }\n return '';\n})()";
    private void dkOpenBrowser(String initialUrl,int artTicket,int packageTicket){dkOpenBrowser(initialUrl,artTicket,packageTicket,0);}
    private boolean dkThemeShare(String raw){
        try{
            java.net.URI u=new java.net.URI(raw);
            String host=u.getHost(),path=u.getRawPath(),key=u.getRawFragment();
            if(!"https".equalsIgnoreCase(u.getScheme())||host==null||u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443)||u.getRawQuery()!=null||key==null)return false;
            host=host.toLowerCase(java.util.Locale.ROOT);
            if(!java.util.Arrays.asList("mega.nz","www.mega.nz","mega.co.nz","www.mega.co.nz","mega.io","www.mega.io").contains(host))return false;
            return (path!=null&&path.matches("/file/[A-Za-z0-9_-]{8}/?")&&key.matches("[A-Za-z0-9_-]{43}"))||("/".equals(path)&&key.matches("![A-Za-z0-9_-]{8}![A-Za-z0-9_-]{43}"));
        }catch(Exception e){return false;}
    }
    private void dkOpenBrowser(String initialUrl,int artTicket,int packageTicket,int descriptionTicket){dkOpenBrowser(initialUrl,artTicket,packageTicket,descriptionTicket,0);}
    private void dkOpenBrowser(String initialUrl,int artTicket,int packageTicket,int descriptionTicket,int themeTicket){
        final Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
        android.widget.LinearLayout root=new android.widget.LinearLayout(this);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);root.setBackgroundColor(0xff100d17);
        android.widget.LinearLayout top=new android.widget.LinearLayout(this);top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        top.setPadding(dkBrowserDp(9),dkBrowserDp(8),dkBrowserDp(9),dkBrowserDp(5));
        android.widget.TextView title=new android.widget.TextView(this);title.setText("Navegador AdminDK");title.setTextColor(0xfff5efff);title.setTextSize(17);title.setTypeface(null,android.graphics.Typeface.BOLD);
        top.addView(title,new android.widget.LinearLayout.LayoutParams(0,-2,1));
        android.widget.Button desktopMode=dkBrowserButton("PC");desktopMode.setContentDescription("Alternar modo computador ou celular");
        android.widget.LinearLayout.LayoutParams modeLp=new android.widget.LinearLayout.LayoutParams(dkBrowserDp(46),dkBrowserDp(40));modeLp.rightMargin=dkBrowserDp(6);top.addView(desktopMode,modeLp);
        android.widget.Button close=dkBrowserButton("Fechar");top.addView(close,new android.widget.LinearLayout.LayoutParams(dkBrowserDp(66),dkBrowserDp(40)));close.setOnClickListener(v->dialog.dismiss());
        root.addView(top,new android.widget.LinearLayout.LayoutParams(-1,-2));

        android.widget.LinearLayout location=new android.widget.LinearLayout(this);
        location.setGravity(android.view.Gravity.CENTER_VERTICAL);location.setPadding(dkBrowserDp(9),0,dkBrowserDp(9),dkBrowserDp(5));
        android.widget.EditText address=new android.widget.EditText(this);
        address.setSingleLine(true);address.setTextSize(13);address.setTextColor(0xfff5efff);address.setHintTextColor(0xffc6b4d8);
        address.setHint("URL HTTPS ou pesquisa");address.setSelectAllOnFocus(true);
        address.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        android.graphics.drawable.GradientDrawable field=new android.graphics.drawable.GradientDrawable();
        field.setColor(0xff20182d);field.setCornerRadius(dkBrowserDp(10));field.setStroke(dkBrowserDp(1),0xff644b83);
        address.setBackground(field);address.setPadding(dkBrowserDp(10),0,dkBrowserDp(10),0);
        location.addView(address,new android.widget.LinearLayout.LayoutParams(0,dkBrowserDp(45),1));
        android.widget.Button go=dkBrowserButton("Ir");android.widget.LinearLayout.LayoutParams goLp=new android.widget.LinearLayout.LayoutParams(dkBrowserDp(48),dkBrowserDp(45));goLp.leftMargin=dkBrowserDp(6);location.addView(go,goLp);
        root.addView(location,new android.widget.LinearLayout.LayoutParams(-1,-2));

        android.widget.LinearLayout controls=new android.widget.LinearLayout(this);
        controls.setPadding(dkBrowserDp(6),0,dkBrowserDp(6),dkBrowserDp(5));
        android.widget.Button back=dkBrowserButton("‹"),next=dkBrowserButton("›"),reload=dkBrowserButton("Recarregar"),ads=dkBrowserButton("Anúncios: OFF"),copy=dkBrowserButton("Copiar URL");
        back.setContentDescription("Voltar");next.setContentDescription("Avançar");
        for(android.widget.Button b:new android.widget.Button[]{back,next,reload,ads,copy}){
            android.widget.LinearLayout.LayoutParams lp=new android.widget.LinearLayout.LayoutParams(0,dkBrowserDp(40),(b==back||b==next) ? .55f : b==ads ? 1.65f : 1.25f);
            lp.setMargins(dkBrowserDp(2),0,dkBrowserDp(2),0);controls.addView(b,lp);
        }
        root.addView(controls,new android.widget.LinearLayout.LayoutParams(-1,-2));
        android.widget.ProgressBar progress=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffa66af0));progress.setVisibility(android.view.View.GONE);root.addView(progress,new android.widget.LinearLayout.LayoutParams(-1,dkBrowserDp(3)));
        android.widget.TextView info=new android.widget.TextView(this);info.setTextSize(11);info.setTextColor(0xffcbb8de);info.setPadding(dkBrowserDp(10),dkBrowserDp(5),dkBrowserDp(10),dkBrowserDp(5));info.setText("Bloqueio ativo. Segure um link para copiá-lo.");
        android.widget.LinearLayout filterRow=new android.widget.LinearLayout(this);filterRow.setGravity(android.view.Gravity.CENTER_VERTICAL);filterRow.setPadding(dkBrowserDp(6),0,dkBrowserDp(6),dkBrowserDp(4));
        filterRow.addView(info,new android.widget.LinearLayout.LayoutParams(0,-2,1));android.widget.Button hideAd=dkBrowserButton("Ocultar anúncio");filterRow.addView(hideAd,new android.widget.LinearLayout.LayoutParams(dkBrowserDp(112),dkBrowserDp(36)));root.addView(filterRow,new android.widget.LinearLayout.LayoutParams(-1,-2));
        final WebView page=new WebView(this);
        page.setBackgroundColor(0xff100d17);
        root.addView(page,new android.widget.LinearLayout.LayoutParams(-1,0,1));
        if(packageTicket>0){
            title.setText("Selecionar link");
            android.widget.Button use=dkBrowserButton("Usar este link");
            android.widget.LinearLayout.LayoutParams useLp=new android.widget.LinearLayout.LayoutParams(-1,dkBrowserDp(48));
            useLp.setMargins(dkBrowserDp(9),dkBrowserDp(5),dkBrowserDp(9),dkBrowserDp(8));
            root.addView(use,useLp);
            use.setOnClickListener(v->{
                String selected=page.getUrl();
                if(!dkHostedShare(selected)){android.widget.Toast.makeText(this,"Abra o link final do Mocha, MediaFire ou 1Fichier.",android.widget.Toast.LENGTH_SHORT).show();return;}
                if(adminWeb==null||isFinishing()||isDestroyed())return;
                String call="window.dkApplyHostedLink&&window.dkApplyHostedLink("+packageTicket+","+org.json.JSONObject.quote(selected)+")";
                dialog.dismiss();adminWeb.evaluateJavascript(call,null);
            });
        }
        final BrowserNavigate selectTheme=selected->{
            if(!dkThemeShare(selected)){info.setText("Abra o arquivo público do MEGA (versão MP4 9:16), com a chave completa.");return;}
            if(!dialog.isShowing()||adminWeb==null||isFinishing()||isDestroyed())return;
            String call="window.dkApplyThemeLink&&window.dkApplyThemeLink("+themeTicket+","+org.json.JSONObject.quote(selected)+")";
            dialog.dismiss();adminWeb.evaluateJavascript(call,null);
        };
        if(themeTicket>0){
            title.setText("Buscar tema animado");
            android.widget.Button useTheme=dkBrowserButton("Usar este link");
            android.widget.LinearLayout.LayoutParams lp=new android.widget.LinearLayout.LayoutParams(-1,dkBrowserDp(48));
            lp.setMargins(dkBrowserDp(9),dkBrowserDp(5),dkBrowserDp(9),dkBrowserDp(8));
            root.addView(useTheme,lp);
            useTheme.setOnClickListener(v->selectTheme.accept(page.getUrl()));
        }
        if(descriptionTicket>0){
            title.setText("Descrição · PlayStation Store BR");
            android.widget.Button useDescription=dkBrowserButton("Selecionar descrição");
            android.widget.LinearLayout.LayoutParams lp=new android.widget.LinearLayout.LayoutParams(-1,dkBrowserDp(48));
            lp.setMargins(dkBrowserDp(9),dkBrowserDp(5),dkBrowserDp(9),dkBrowserDp(8));root.addView(useDescription,lp);
            useDescription.setOnClickListener(v->{
                final String source=page.getUrl();
                if(!dkPsDescriptionPage(source)){info.setText("Abra a página do jogo correto na loja brasileira.");return;}
                page.evaluateJavascript(DK_PS_DESCRIPTION_SCRIPT,result->{
                    if(!dialog.isShowing()||!java.util.Objects.equals(source,page.getUrl()))return;
                    String description="";
                    try{Object value=new org.json.JSONTokener(result==null?"null":result).nextValue();if(value instanceof String)description=((String)value).trim();}catch(Exception ignored){}
                    final android.widget.EditText review=new android.widget.EditText(MainActivity.this);
                    review.setText(description);review.setHint("Cole aqui o texto da descrição em português.");review.setMinLines(4);review.setMaxLines(10);review.setGravity(android.view.Gravity.TOP);
                    android.widget.LinearLayout reviewBox=new android.widget.LinearLayout(MainActivity.this);reviewBox.setOrientation(android.widget.LinearLayout.VERTICAL);reviewBox.setPadding(dkBrowserDp(16),0,dkBrowserDp(16),0);
                    android.widget.TextView hint=new android.widget.TextView(MainActivity.this);
                    hint.setText("Confira o jogo, o idioma e o texto. A loja brasileira pode exibir alguns jogos em inglês. Utilize somente descrições que você tem autorização para reutilizar.");
                    reviewBox.addView(hint);reviewBox.addView(review,new android.widget.LinearLayout.LayoutParams(-1,-2));
                    android.app.AlertDialog confirm=new android.app.AlertDialog.Builder(MainActivity.this).setTitle("Revisar descrição").setView(reviewBox).setNegativeButton("Cancelar",null).setPositiveButton("Usar descrição",null).create();
                    confirm.setOnShowListener(d->confirm.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{
                        String text=review.getText().toString().trim();
                        if(text.length()<30||text.length()>12000){review.setError("Informe uma descrição entre 30 e 12000 caracteres.");return;}
                        if(adminWeb==null||isFinishing()||isDestroyed())return;
                        String call="window.dkApplyPlayStationDescription&&window.dkApplyPlayStationDescription("+descriptionTicket+","+org.json.JSONObject.quote(text)+")";
                        confirm.dismiss();dialog.dismiss();adminWeb.evaluateJavascript(call,null);
                    }));
                    confirm.show();
                });
            });
        }
        WebSettings s=page.getSettings();
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSupportMultipleWindows(true);s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setGeolocationEnabled(false);s.setMediaPlaybackRequiresUserGesture(true);
        s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);s.setSupportZoom(true);
        s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);s.setSaveFormData(false);
        final String mobileAgent=s.getUserAgentString();
        final boolean[] desktop={themeTicket<=0};
        dkDesktopSettings(page,desktop[0],mobileAgent);
        desktopMode.setText(desktop[0]?"PC":"CEL");
        desktopMode.setOnClickListener(v->{desktop[0]=!desktop[0];dkDesktopSettings(page,desktop[0],mobileAgent);desktopMode.setText(desktop[0]?"PC":"CEL");if(dkBrowserUrl(page.getUrl()))page.reload();});
        if(android.os.Build.VERSION.SDK_INT>=26)s.setSafeBrowsingEnabled(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(page,false);
        final java.util.concurrent.atomic.AtomicBoolean block=new java.util.concurrent.atomic.AtomicBoolean(true);
        final java.util.concurrent.atomic.AtomicInteger count=new java.util.concurrent.atomic.AtomicInteger(0);
        final java.util.concurrent.atomic.AtomicBoolean closed=new java.util.concurrent.atomic.AtomicBoolean(false);
        Runnable update=()->{
            if(closed.get())return;
            back.setEnabled(page.canGoBack());next.setEnabled(page.canGoForward());
            back.setAlpha(back.isEnabled()?1f:.45f);next.setAlpha(next.isEnabled()?1f:.45f);
            ads.setText(block.get()?"Bloqueio ON":"Bloqueio OFF");hideAd.setEnabled(block.get());
            info.setText(block.get()?"Filtro visual ativo • "+count.get()+" requisições bloqueadas.":"Bloqueio desativado nesta sessão.");
        };
        BrowserNavigate navigate=raw->{
            String input=raw==null?"":raw.trim();if(input.isEmpty())return;
            if(!input.contains("://")){
                if(input.matches("(?i)^[a-z0-9.-]+\\.[a-z]{2,}(:[0-9]+)?([/?#].*)?$"))input="https://"+input;
                else input="https://duckduckgo.com/?q="+Uri.encode(input);
            }
            if(!dkBrowserUrl(input)){info.setText("Somente páginas HTTPS públicas são aceitas.");return;}
            if(block.get()&&(dkAdDomain(Uri.parse(input).getHost())||(packageTicket>0&&dkCommercialRedirect(Uri.parse(input).getHost())))){info.setText("Domínio de publicidade bloqueado.");return;}
            address.clearFocus();android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);if(keyboard!=null)keyboard.hideSoftInputFromWindow(address.getWindowToken(),0);
            page.loadUrl(input);
        };
        page.setWebViewClient(new WebViewClient(){
            private boolean deny(String url){
                return !dkBrowserUrl(url)||(block.get()&&(dkAdDomain(Uri.parse(url).getHost())||(packageTicket>0&&dkCommercialRedirect(Uri.parse(url).getHost()))));
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request){
                if(deny(request.getUrl().toString())){if(request.isForMainFrame())info.setText("Navegação bloqueada: publicidade ou endereço não permitido.");return true;}
                return false;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,String url){return deny(url);}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest request){
                String url=request.getUrl().toString();
                if(url.startsWith("data:")||url.startsWith("blob:"))return null;
                if(!dkBrowserUrl(url)||(block.get()&&(dkAdDomain(request.getUrl().getHost())||(packageTicket>0&&dkCommercialRedirect(request.getUrl().getHost()))))){
                    if(block.get()&&(dkAdDomain(request.getUrl().getHost())||(packageTicket>0&&dkCommercialRedirect(request.getUrl().getHost())))){int n=count.incrementAndGet();if(n<=5||n%5==0)runOnUiThread(update);}
                    return new WebResourceResponse("text/plain","UTF-8",204,"No Content",java.util.Collections.emptyMap(),new java.io.ByteArrayInputStream(new byte[0]));
                }
                return null;
            }
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap favicon){
                if(dkBrowserUrl(url)&&!address.hasFocus())address.setText(url);
                count.set(0);progress.setVisibility(android.view.View.VISIBLE);update.run();
            }
            @Override public void onPageCommitVisible(WebView v,String url){if(block.get()&&dkBrowserUrl(url)&&!closed.get())v.evaluateJavascript(DK_COSMETIC_SCRIPT,null);}
            @Override public void onPageFinished(WebView v,String url){
                if(block.get()&&dkBrowserUrl(url)&&!closed.get())v.evaluateJavascript(DK_COSMETIC_SCRIPT,null);
                if(dkBrowserUrl(url)&&!address.hasFocus())address.setText(url);progress.setVisibility(android.view.View.GONE);update.run();
            }
            @Override public void onReceivedSslError(WebView v,SslErrorHandler handler,android.net.http.SslError error){handler.cancel();info.setText("Certificado HTTPS inválido. A navegação foi interrompida.");}
            @Override public void onReceivedError(WebView v,WebResourceRequest request,WebResourceError error){if(request.isForMainFrame()){progress.setVisibility(android.view.View.GONE);info.setText("Não foi possível carregar a página. Confira a URL ou tente novamente.");}}
        });
        final android.os.Handler popupHandler=new android.os.Handler(android.os.Looper.getMainLooper());
        final WebView[] pendingPopup={null};
        final boolean[] popupPrompt={false};
        page.setWebChromeClient(new WebChromeClient(){
            @Override public void onProgressChanged(WebView v,int p){progress.setProgress(p);progress.setVisibility(p>=100?android.view.View.GONE:android.view.View.VISIBLE);}
            @Override public boolean onCreateWindow(WebView v,boolean isDialog,boolean gesture,android.os.Message result){
                // Only consider an explicit user gesture. Never allow background pop-ups.
                if(closed.get()||!gesture||pendingPopup[0]!=null||popupPrompt[0]){
                    info.setText("Janela automática bloqueada.");return false;
                }
                if(result==null||!(result.obj instanceof WebView.WebViewTransport))return false;
                final String origin=page.getUrl();
                final WebView probe=new WebView(MainActivity.this);
                pendingPopup[0]=probe;
                WebSettings ps=probe.getSettings();
                ps.setJavaScriptEnabled(false);ps.setDomStorageEnabled(false);
                ps.setAllowFileAccess(false);ps.setAllowContentAccess(false);
                ps.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
                ps.setSupportMultipleWindows(false);ps.setJavaScriptCanOpenWindowsAutomatically(false);
                ps.setBlockNetworkLoads(true);
                if(android.os.Build.VERSION.SDK_INT>=26)ps.setSafeBrowsingEnabled(true);
                final java.util.concurrent.atomic.AtomicBoolean resolved=new java.util.concurrent.atomic.AtomicBoolean(false);
                final Runnable dispose=()->{
                    if(pendingPopup[0]==probe){pendingPopup[0]=null;probe.stopLoading();probe.destroy();}
                };
                final BrowserNavigate offer=target->{
                    if(target==null||target.isEmpty()||"about:blank".equals(target))return;
                    if(!resolved.compareAndSet(false,true))return;
                    popupHandler.post(()->{
                        if(closed.get()||pendingPopup[0]!=probe)return;
                        dispose.run();
                        if(!java.util.Objects.equals(origin,page.getUrl()))return;
                        if(!dkBrowserUrl(target)||(block.get()&&(dkAdDomain(Uri.parse(target).getHost())||(packageTicket>0&&dkCommercialRedirect(Uri.parse(target).getHost()))))){
                            info.setText("Nova janela bloqueada: publicidade ou endereço não permitido.");return;
                        }
                        if(themeTicket>0&&dkThemeShare(target)){navigate.accept(target);return;}
                        if(packageTicket>0&&block.get()&&dkPackageTrustedHost(Uri.parse(target).getHost())){navigate.accept(target);return;}
                        if(packageTicket>0&&block.get()){
                            info.setText("Nova aba externa bloqueada. Desative o filtro apenas se precisar abrir um destino legítimo.");return;
                        }
                        popupPrompt[0]=true;
                        android.app.AlertDialog prompt=new android.app.AlertDialog.Builder(MainActivity.this)
                            .setTitle("Abrir nova página?")
                            .setMessage("Confira o endereço de destino antes de continuar:\n\n"+target)
                            .setPositiveButton("Abrir nesta aba",(d,k)->{
                                if(!closed.get()&&java.util.Objects.equals(origin,page.getUrl()))navigate.accept(target);
                            })
                            .setNegativeButton("Cancelar",null).create();
                        prompt.setOnDismissListener(d->popupPrompt[0]=false);
                        prompt.show();
                    });
                };
                probe.setWebViewClient(new WebViewClient(){
                    @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){
                        if(r.isForMainFrame()){
                            if("GET".equalsIgnoreCase(r.getMethod()))offer.accept(r.getUrl().toString());
                            else offer.accept("blocked:unsupported-method");
                        }
                        return true;
                    }
                    @Override public boolean shouldOverrideUrlLoading(WebView w,String u){offer.accept(u);return true;}
                    @Override public void onPageStarted(WebView w,String u,android.graphics.Bitmap icon){offer.accept(u);}
                    @Override public void onReceivedError(WebView w,WebResourceRequest r,WebResourceError e){
                        if(r.isForMainFrame()&&"GET".equalsIgnoreCase(r.getMethod()))offer.accept(r.getUrl().toString());
                    }
                    @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
                        if(r.isForMainFrame()&&"GET".equalsIgnoreCase(r.getMethod()))offer.accept(r.getUrl().toString());
                        return new WebResourceResponse("text/plain","UTF-8",204,"No Content",java.util.Collections.emptyMap(),new java.io.ByteArrayInputStream(new byte[0]));
                    }
                    @Override public void onReceivedSslError(WebView w,SslErrorHandler h,android.net.http.SslError e){h.cancel();}
                });
                probe.setWebChromeClient(new WebChromeClient(){
                    @Override public void onCloseWindow(WebView w){popupHandler.post(dispose);}
                    @Override public void onPermissionRequest(PermissionRequest r){r.deny();}
                });
                try{
                    ((WebView.WebViewTransport)result.obj).setWebView(probe);
                    result.sendToTarget();
                }catch(Exception e){dispose.run();return false;}
                popupHandler.postDelayed(()->{
                    if(pendingPopup[0]==probe){resolved.set(true);dispose.run();if(!closed.get())info.setText("Não foi possível identificar um endereço HTTPS para a nova janela.");}
                },6000);
                return true;
            }
            @Override public void onPermissionRequest(PermissionRequest request){request.deny();}
            @Override public void onGeolocationPermissionsShowPrompt(String origin,GeolocationPermissions.Callback callback){callback.invoke(origin,false,false);}
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams params){cb.onReceiveValue(null);return true;}
        });
        java.util.function.Consumer<String> imageMenu=source->{
            if(closed.get()||!dialog.isShowing())return;
            if(!dkBrowserUrl(source)||source.length()>8192){
                android.widget.Toast.makeText(this,"Não foi possível obter o endereço direto da imagem.",android.widget.Toast.LENGTH_SHORT).show();return;
            }
            if(artTicket<0){
                new android.app.AlertDialog.Builder(this).setTitle("Captura de tela").setMessage("Usar esta imagem oficial como captura do jogo selecionado?").setPositiveButton("Adicionar",(d,x)->{if(adminWeb==null||isFinishing()||isDestroyed())return;String call="window.dkApplyPlayStationCapture&&window.dkApplyPlayStationCapture("+(-artTicket)+","+org.json.JSONObject.quote(source)+")";dialog.dismiss();adminWeb.evaluateJavascript(call,null);}).setNegativeButton("Cancelar",null).show();return;
            }
            if(artTicket==0){
                new android.app.AlertDialog.Builder(this).setTitle("Endereço da imagem").setMessage(source).setPositiveButton("Copiar endereço da imagem",(d,x)->dkBrowserCopy(source)).setNegativeButton("Cancelar",null).show();return;
            }
            String[] options={"Usar como capa de destaque","Usar como capa do catálogo","Usar como logo transparente","Copiar endereço da imagem"};
            new android.app.AlertDialog.Builder(this).setTitle("Imagem selecionada").setItems(options,(d,which)->{
                if(which==3){dkBrowserCopy(source);return;}
                if(which<0||which>2||adminWeb==null||isFinishing()||isDestroyed())return;
                String[] kinds={"home","catalog","logo"};
                String call="window.dkApplyPlayStationArt&&window.dkApplyPlayStationArt("+artTicket+","+org.json.JSONObject.quote(kinds[which])+","+org.json.JSONObject.quote(source)+")";
                dialog.dismiss();adminWeb.evaluateJavascript(call,null);
            }).setNegativeButton("Cancelar",null).show();
        };
        page.setOnLongClickListener(v->{
            WebView.HitTestResult hit=page.getHitTestResult();if(hit==null)return false;
            int type=hit.getType();String link=hit.getExtra();
            if(type==WebView.HitTestResult.IMAGE_TYPE||type==WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE){
                android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper(),msg->{
                    if(closed.get())return true;
                    String src=msg.getData().getString("src");
                    if(dkBrowserUrl(src)){imageMenu.accept(src);return true;}
                    android.os.Handler fallback=new android.os.Handler(android.os.Looper.getMainLooper(),im->{
                        if(!closed.get())imageMenu.accept(im.getData().getString("url"));return true;
                    });
                    page.requestImageRef(fallback.obtainMessage());return true;
                });
                page.requestFocusNodeHref(handler.obtainMessage());return true;
            }
            if(type!=WebView.HitTestResult.SRC_ANCHOR_TYPE||!dkBrowserUrl(link))return false;
            if(themeTicket>0&&dkThemeShare(link)){
                new android.app.AlertDialog.Builder(this).setTitle("Selecionar link do MEGA")
                    .setMessage("Confira se este é o vídeo vertical autorizado que deseja usar.")
                    .setPositiveButton("Usar este link",(d,k)->selectTheme.accept(link))
                    .setNegativeButton("Cancelar",null).show();return true;
            }
            new android.app.AlertDialog.Builder(this).setTitle("Link da página (não é uma imagem)").setMessage(link)
                .setPositiveButton("Copiar link",(d,k)->dkBrowserCopy(link)).setNegativeButton("Cancelar",null).show();return true;
        });
        page.setDownloadListener((url,userAgent,disposition,mime,length)->{
            if(!dkBrowserUrl(url))return;
            new android.app.AlertDialog.Builder(this).setTitle("Link de arquivo")
                .setMessage("Copiar o endereço disponibilizado pelo site? Alguns links expiram ou precisam da sessão autenticada.")
                .setPositiveButton("Copiar link",(d,k)->dkBrowserCopy(url)).setNegativeButton("Cancelar",null).show();
        });
        go.setOnClickListener(v->navigate.accept(address.getText().toString()));
        address.setOnEditorActionListener((v,action,event)->{if(action==android.view.inputmethod.EditorInfo.IME_ACTION_GO){navigate.accept(address.getText().toString());return true;}return false;});
        back.setOnClickListener(v->{if(page.canGoBack())page.goBack();});next.setOnClickListener(v->{if(page.canGoForward())page.goForward();});
        reload.setOnClickListener(v->{if(dkBrowserUrl(page.getUrl()))page.reload();else navigate.accept(address.getText().toString());});
        ads.setOnClickListener(v->{block.set(!block.get());count.set(0);update.run();if(dkBrowserUrl(page.getUrl()))page.reload();});
        copy.setOnClickListener(v->dkBrowserCopy(page.getUrl()));
        final long[] pickUntil={0};
        final boolean[] consumePick={false};
        hideAd.setOnClickListener(v->{
            if(!block.get()||!dkBrowserUrl(page.getUrl()))return;
            pickUntil[0]=android.os.SystemClock.uptimeMillis()+15000;
            page.evaluateJavascript(DK_COSMETIC_SCRIPT,null);
            android.widget.Toast.makeText(this,"Toque no anúncio em até 15 segundos. Recarregue para restaurar.",android.widget.Toast.LENGTH_LONG).show();
        });
        page.setOnTouchListener((v,event)->{
            int action=event.getActionMasked();
            if(action==android.view.MotionEvent.ACTION_DOWN)consumePick[0]=block.get()&&dkBrowserUrl(page.getUrl())&&android.os.SystemClock.uptimeMillis()<pickUntil[0];
            if(!consumePick[0])return false;
            if(action==android.view.MotionEvent.ACTION_UP){
                consumePick[0]=false;pickUntil[0]=0;
                double x=event.getX()/Math.max(1.0,page.getWidth()),y=event.getY()/Math.max(1.0,page.getHeight());
                String call=DK_COSMETIC_SCRIPT+";window.__dkCosmetic&&window.__dkCosmetic.pickAt("+x+","+y+");";
                page.evaluateJavascript(call,result->{
                    if(!closed.get())android.widget.Toast.makeText(this,"true".equals(result)?"Anúncio ocultado.":"Não foi possível identificar o anúncio. Tente tocar no centro.",android.widget.Toast.LENGTH_SHORT).show();
                });
            }else if(action==android.view.MotionEvent.ACTION_CANCEL){consumePick[0]=false;pickUntil[0]=0;}
            return true;
        });
        dialog.setContentView(root);
        dialog.setOnKeyListener((d,key,event)->{if(key==android.view.KeyEvent.KEYCODE_BACK&&event.getAction()==android.view.KeyEvent.ACTION_UP&&page.canGoBack()){page.goBack();return true;}return false;});
        dialog.setOnDismissListener(d->{closed.set(true);popupHandler.removeCallbacksAndMessages(null);if(pendingPopup[0]!=null){WebView p=pendingPopup[0];pendingPopup[0]=null;p.stopLoading();p.destroy();}page.stopLoading();root.removeView(page);page.destroy();});
        dialog.show();
        if(dialog.getWindow()!=null){dialog.getWindow().setLayout(-1,-1);dialog.getWindow().setStatusBarColor(0xff100d17);dialog.getWindow().setNavigationBarColor(0xff100d17);dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}
        root.setFocusableInTouchMode(true);root.requestFocus();update.run();
        // Start with a local page; no browsing request until the user chooses an address.
        if(dkBrowserUrl(initialUrl)){navigate.accept(initialUrl);return;}
        page.loadDataWithBaseURL(null,"<html><meta name='viewport' content='width=device-width, initial-scale=1'><body style='background:#100d17;color:#e5d7f4;font:16px sans-serif;padding:24px'><h2>Navegue com o AdminDK</h2><p>Digite um endereço ou pesquise na barra acima.</p><p>Use Copiar URL ou pressione um link para copiar. Utilize apenas arquivos que voc&ecirc; tem autoriza&ccedil;&atilde;o para acessar.</p></body></html>","text/html","UTF-8",null);
    }


    @Override
    protected void onActivityResult(int request, int result,
            android.content.Intent data) {
        super.onActivityResult(request, result, data);

        if (request == 42 && picker != null) {
            ValueCallback<Uri[]> cb = picker;
            picker = null;
            Uri[] chosen=WebChromeClient.FileChooserParams.parseResult(result,data);
            if(homebrewUpload!=null&&chosen!=null&&chosen.length==1)homebrewUpload.rememberSelection(chosen[0]);
            cb.onReceiveValue(chosen);
        }
    }

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);

        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);

        WebView w = new WebView(this);
        adminWeb = w;
        setContentView(w);

        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true); // Catalog drafts use localStorage.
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
            @JavascriptInterface public void search(String query,int ticket) {
                if (query == null || query.trim().isEmpty() || query.length() > 200 || ticket<=0) return;
                String url = "https://store.playstation.com/pt-br/search/" + Uri.encode(query.trim());
                runOnUiThread(() -> dkOpenBrowser(url,ticket));
            }
            @JavascriptInterface public void description(String query,int ticket){
                if(query==null||query.trim().isEmpty()||query.length()>200||ticket<=0)return;
                String url="https://store.playstation.com/pt-br/search/"+Uri.encode(query.trim());
                runOnUiThread(()->dkOpenBrowser(url,0,0,ticket));
            }
            @JavascriptInterface public void media(String query,int ticket){
                if(query==null||query.trim().isEmpty()||query.length()>200||ticket<=0)return;
                String url="https://store.playstation.com/pt-br/search/"+Uri.encode(query.trim());
                runOnUiThread(()->dkOpenBrowser(url,-ticket));
            }
            @JavascriptInterface public void youtube(String query){
                if(query==null||query.trim().isEmpty()||query.length()>200)return;
                String url="https://www.youtube.com/results?search_query="+Uri.encode(query.trim()+" trailer oficial");
                runOnUiThread(()->dkOpenBrowser(url));
            }
        }, "DKPlayStationStore");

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
                    page.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
                    final String mobileAgent=page.getSettings().getUserAgentString();
                    final boolean[] desktop={true};dkDesktopSettings(page,true,mobileAgent);
                    page.setWebViewClient(new WebViewClient(){
                        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req){
                            return !"https".equals(req.getUrl().getScheme()) || !u.getHost().equals(req.getUrl().getHost());
                        }
                    });
                    android.widget.LinearLayout layout=new android.widget.LinearLayout(MainActivity.this);
                    layout.setOrientation(1);
                    android.widget.Button read=new android.widget.Button(MainActivity.this);
                    read.setText("Ler edição visível");
                    android.widget.LinearLayout bar=new android.widget.LinearLayout(MainActivity.this);
                    android.widget.Button mode=dkBrowserButton("PC"),close=dkBrowserButton("Fechar");
                    mode.setOnClickListener(v->{desktop[0]=!desktop[0];dkDesktopSettings(page,desktop[0],mobileAgent);mode.setText(desktop[0]?"PC":"CEL");page.reload();});
                    close.setOnClickListener(v->d.dismiss());
                    bar.addView(read,new android.widget.LinearLayout.LayoutParams(0,-2,1));
                    bar.addView(mode,new android.widget.LinearLayout.LayoutParams(dkBrowserDp(48),-2));
                    bar.addView(close,new android.widget.LinearLayout.LayoutParams(dkBrowserDp(70),-2));
                    layout.addView(bar);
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
                    else if("home".equals(kind))path="grids/game/"+id+"?dimensions=512x512,1024x1024&styles=alternate,blurred,white_logo,material&types=static&nsfw=false&humor=false";
                    else if("catalog".equals(kind))path="grids/game/"+id+"?dimensions=512x512,1024x1024&styles=alternate,blurred,white_logo,material&types=static&nsfw=false&humor=false";
                    else if("detail".equals(kind))path="grids/game/"+id+"?dimensions=512x512,1024x1024&styles=no_logo&types=static&nsfw=false&humor=false";
                    else if("background".equals(kind))path="heroes/game/"+id+"?types=static&nsfw=false&humor=false";
                    else if("background_grid".equals(kind))path="grids/game/"+id+"?styles=no_logo&types=static&nsfw=false&humor=false";
                    else return "[]";
                    org.json.JSONArray rows=request(key,path),out=new org.json.JSONArray();
                    boolean alternative=false;
                    for(int i=0;i<Math.min(kind.startsWith("background")?180:40,rows.length());i++){org.json.JSONObject g=rows.optJSONObject(i);if(g==null)continue;int width=g.optInt("width"),height=g.optInt("height");if(kind.startsWith("background")&&(width<512||height<320))continue;if("detail".equals(kind)&&!(width==height&&(width==512||width==1024)))continue;String u=g.optString("url"),thumb=g.optString("thumb");if(!u.startsWith("https://"))continue;out.put(new org.json.JSONObject().put("url",u).put("thumb",thumb.startsWith("https://")?thumb:u).put("width",g.optInt("width")).put("height",g.optInt("height")).put("alternative",alternative));}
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
                backgroundPool.execute(()->{try{org.json.JSONArray out=new org.json.JSONArray(art(key,id,"background"));try{org.json.JSONArray grids=new org.json.JSONArray(art(key,id,"background_grid"));for(int i=0;i<grids.length();i++)out.put(grids.get(i));}catch(Exception ignored){}sendBackground(ticket,"art",out.toString());}catch(Exception e){sendBackground(ticket,"art",art(key,id,"background_grid"));}});
            }
            private final java.util.concurrent.ExecutorService squarePool=java.util.concurrent.Executors.newSingleThreadExecutor();
            @JavascriptInterface public void squareBatchQuery(String key,String value,String phase,int ticket){
                if(!"search".equals(phase)&&!"art".equals(phase))return;
                squarePool.execute(()->{
                    String result="search".equals(phase)?search(key,value):art(key,value,"catalog");
                    String call="window.dkSquareBatchResult&&window.dkSquareBatchResult("+ticket+","+org.json.JSONObject.quote(result)+")";
                    runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())w.evaluateJavascript(call,null);});
                });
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
                        org.json.JSONArray movies=data.optJSONArray("movies"),trailers=new org.json.JSONArray();
                        if(movies!=null)for(int i=0;i<Math.min(movies.length(),30);i++){
                            org.json.JSONObject m=movies.optJSONObject(i);if(m==null)continue;
                            String source=m.optString("hls_h264"),poster=m.optString("thumbnail");org.json.JSONObject mp4=m.optJSONObject("mp4");
                            if(!https(source)&&mp4!=null){source=mp4.optString("max");if(!https(source))source=mp4.optString("480");}
                            if(!https(source))continue;
                            java.net.URI media=new java.net.URI(source);String host=media.getHost().toLowerCase(java.util.Locale.ROOT),p=media.getPath().toLowerCase(java.util.Locale.ROOT);
                            if(!(host.endsWith(".steamstatic.com")||host.equals("steamstatic.com")||host.endsWith(".steamcontent.com"))||!(p.endsWith(".m3u8")||p.endsWith(".mp4"))||p.contains("microtrailer"))continue;
                            trailers.put(new org.json.JSONObject().put("name",m.optString("name","Trailer")).put("url",source).put("cover",https(poster)?poster:""));
                        }
                        send(ticket,"details",new org.json.JSONObject().put("name",data.optString("name")).put("description",desc).put("language",language).put("screenshots",out).put("trailers",trailers));
                    }catch(Exception e){fail(ticket,"details",e);}
                });
            }
        },"DKSteamMetadata");

        w.addJavascriptInterface(new Object(){
            @JavascriptInterface public void open(){runOnUiThread(()->dkOpenBrowser());}
            @JavascriptInterface public void openPkgZone(String titleId){
                String url=titleId!=null&&titleId.matches("[A-Z0-9]{9}")?"https://pkg-zone.com/details/"+titleId:"https://pkg-zone.com/";
                runOnUiThread(()->dkOpenBrowser(url));
            }
            @JavascriptInterface public void openPackage(String title,int ticket){
                if(ticket<=0||title==null||title.length()>200)return;
                openPackageAt(title,"",ticket);
            }
            @JavascriptInterface public void openPackageAt(String title,String source,int ticket){
                if(ticket<=0||title==null||title.length()>200)return;
                String start=source!=null&&source.length()<=2048&&dkSourcePage(source)?source:
                    "https://www.superpsx.com/?s="+Uri.encode(title);
                runOnUiThread(()->dkOpenBrowser(start,0,ticket));
            }
            @JavascriptInterface public void openTheme(String title,int ticket){
                if(ticket<=0||title==null||title.trim().isEmpty()||title.length()>200)return;
                final String start="https://www.google.com/search?q="+Uri.encode("site:wallpapers.video "+title.trim()+" live wallpaper");
                runOnUiThread(()->dkOpenBrowser(start,0,0,0,ticket));
            }
        },"DKIntegratedBrowser");

        homebrewUpload=new HomebrewUpload(this,w);
        w.addJavascriptInterface(homebrewUpload,"DKHomebrewUpload");

        dkInstallCredentials(w);
        w.loadUrl(
            "https://appassets.androidplatform.net/assets/index.html"
        );
    }
}
