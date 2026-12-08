package com.linkgames.admin;

import android.app.Activity;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Native, restricted GitHub Release uploader for the AdminDK homebrew form. */
final class HomebrewUpload {
    private final Activity activity;
    private final WebView web;
    private File staged;
    private long expected, written;
    private int stageId;
    private boolean sending;
    HomebrewUpload(Activity activity,WebView web){this.activity=activity;this.web=web;}
    private void clear(){if(staged!=null)staged.delete();staged=null;expected=written=0;stageId=0;}
    @JavascriptInterface public synchronized String prepare(int id,long size){
        if(sending)return "Já existe um envio ativo.";
        clear();
        if(id<=0||size<=0||size>1073741824L)return "Tamanho de arquivo inválido.";
        try{staged=File.createTempFile("dk-homebrew-",".upload",activity.getCacheDir());stageId=id;expected=size;return "";}
        catch(Exception e){clear();return "Não foi possível preparar arquivo temporário.";}
    }
    @JavascriptInterface public synchronized String append(int id,String encoded){
        if(sending||staged==null||id!=stageId||encoded==null||encoded.length()>360000)return "Preparação do arquivo inválida.";
        try{byte[] bytes=Base64.decode(encoded,Base64.DEFAULT);if(bytes.length==0||bytes.length>262144||written+bytes.length>expected)throw new IOException("Tamanho inválido");
            try(OutputStream out=new FileOutputStream(staged,true)){out.write(bytes);}written+=bytes.length;return "";
        }catch(Exception e){clear();return "Não foi possível ler o arquivo selecionado.";}
    }
    @JavascriptInterface public synchronized void discard(int id){if(!sending&&stageId==id)clear();}
    private void reply(int id,int code,String body){
        activity.runOnUiThread(()->{if(!activity.isDestroyed())web.evaluateJavascript("window.dkHomebrewUploadReply&&window.dkHomebrewUploadReply("+id+","+code+","+JSONObject.quote(body)+")",null);});
    }
    private String error(String msg){try{return new JSONObject().put("message",msg).toString();}catch(Exception e){return "{}";}}
    @JavascriptInterface public synchronized void request(int id,String action,String release,String token,String json){
        if(sending){reply(id,0,error("Outro envio em andamento."));return;}
        boolean part=action!=null&&action.matches("pkg-part0[1-5]");
        boolean asset="pkg".equals(action)||"icon".equals(action)||part;
        if(id<=0||token==null||token.isEmpty()||token.length()>512||token.contains("\n")||token.contains("\r")){reply(id,0,error("Token inválido."));return;}
        if(!"create".equals(action)&&!"delete".equals(action)&&!asset){reply(id,0,error("Operação inválida."));return;}
        if(!"create".equals(action)&&(release==null||!release.matches("[0-9]{1,20}"))){reply(id,0,error("Hospedagem inválida."));return;}
        if(asset&&(staged==null||stageId!=id||written!=expected||("icon".equals(action)&&expected>4194304L))){clear();reply(id,0,error("Arquivo incompleto."));return;}
        final File data=asset?staged:null;
        sending=true;
        new Thread(()->{
            HttpURLConnection c=null;int code=0;String response;
            try{
                String root="https://api.github.com/repos/deckps/PlayZone/releases";
                String endpoint="create".equals(action)?root:"delete".equals(action)?root+"/"+release:"https://uploads.github.com/repos/deckps/PlayZone/releases/"+release+"/assets?name="+("pkg".equals(action)?"homebrew.pkg":part?"homebrew."+action.substring(4)+".pkg":"icon0.png");
                c=(HttpURLConnection)new URL(endpoint).openConnection();
                c.setInstanceFollowRedirects(false);c.setConnectTimeout(20000);c.setReadTimeout(180000);
                c.setRequestProperty("Authorization","Bearer "+token);
                c.setRequestProperty("Accept","application/vnd.github+json");
                c.setRequestProperty("User-Agent","AdminDK");
                c.setRequestProperty("X-GitHub-Api-Version","2022-11-28");
                c.setRequestMethod("delete".equals(action)?"DELETE":"POST");
                if(!"delete".equals(action)){
                    c.setDoOutput(true);
                    if(asset){c.setRequestProperty("Content-Type","icon".equals(action)?"image/png":"application/octet-stream");c.setFixedLengthStreamingMode(data.length());
                        try(InputStream in=new BufferedInputStream(new FileInputStream(data));OutputStream out=c.getOutputStream()){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}
                    }else{
                        JSONObject obj=new JSONObject(json);String tag=obj.optString("tag_name");if(!tag.matches("homebrew-[0-9a-fA-F-]{36}")||!"main".equals(obj.optString("target_commitish")))throw new IOException("Cadastro inválido.");
                        byte[] bytes=obj.toString().getBytes(StandardCharsets.UTF_8);if(bytes.length>8192)throw new IOException("Cadastro muito longo.");
                        c.setRequestProperty("Content-Type","application/json");c.setFixedLengthStreamingMode(bytes.length);try(OutputStream out=c.getOutputStream()){out.write(bytes);}
                    }
                }
                code=c.getResponseCode();
                InputStream in=code>=400?c.getErrorStream():c.getInputStream();
                try(InputStream input=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){if(input!=null){byte[] buf=new byte[4096];int n;while((n=input.read(buf))!=-1){if(out.size()+n>524288)throw new IOException("Resposta muito grande.");out.write(buf,0,n);}}response=out.toString("UTF-8");}
            }catch(Exception e){response=error(e.getClass().getSimpleName()+": "+(e.getMessage()==null?"Falha de rede":e.getMessage()));code=0;}
            finally{if(c!=null)c.disconnect();synchronized(HomebrewUpload.this){if(asset)clear();sending=false;}}
            reply(id,code,response);
        },"AdminDK-HomebrewUpload").start();
    }
}
