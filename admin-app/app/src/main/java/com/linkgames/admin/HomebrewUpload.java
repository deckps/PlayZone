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
    private android.net.Uri selectedPkg;
    private String selectedName="";
    private long selectedSize=-1;
    private static final long PART_SIZE=1073741824L,MAX_PKG=5000000000L;
    synchronized void rememberSelection(android.net.Uri uri){
        if(uri==null||!"content".equals(uri.getScheme()))return;
        try(android.database.Cursor c=activity.getContentResolver().query(uri,null,null,null,null)){
            if(c==null||!c.moveToFirst())return;
            int ni=c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME),si=c.getColumnIndex(android.provider.OpenableColumns.SIZE);
            if(ni<0||si<0||c.isNull(si))return;
            String n=c.getString(ni);long size=c.getLong(si);
            if(n!=null&&n.toLowerCase(java.util.Locale.ROOT).endsWith(".pkg")&&size>=4096&&size<=MAX_PKG){selectedPkg=uri;selectedName=n;selectedSize=size;}
        }catch(Exception ignored){}
    }
    @JavascriptInterface public synchronized boolean hasSelectedPkg(String name,long size){
        return selectedPkg!=null&&selectedName.equals(name)&&selectedSize==size;
    }
    private void progress(int id,long sent,long total){
        activity.runOnUiThread(()->{if(!activity.isDestroyed())web.evaluateJavascript("window.dkHomebrewUploadProgress&&window.dkHomebrewUploadProgress("+id+","+sent+","+total+")",null);});
    }
    private static void skipFully(InputStream in,long count)throws IOException{
        byte[] scratch=new byte[65536];
        while(count>0){long n=in.skip(count);if(n>0){count-=n;continue;}int r=in.read(scratch,0,(int)Math.min(count,scratch.length));if(r<0)throw new EOFException("Arquivo incompleto.");count-=r;}
    }
    private InputStream openSelected(android.net.Uri uri,long offset,String contentId,String digest)throws Exception{
        // Check the exact PKG header against the file selected by the registration form.
        try(InputStream in=activity.getContentResolver().openInputStream(uri)){
            if(in==null)throw new IOException("Selecione o PKG novamente.");
            byte[] hdr=new byte[4096];new DataInputStream(in).readFully(hdr);
            String cid=new String(hdr,64,48,StandardCharsets.US_ASCII).split("\u0000",2)[0].trim();
            StringBuilder hex=new StringBuilder();for(int i=4064;i<4096;i++)hex.append(String.format(java.util.Locale.ROOT,"%02X",hdr[i]&255));
            if(hdr[0]!=127||hdr[1]!=67||hdr[2]!=78||hdr[3]!=84||!cid.equals(contentId)||!hex.toString().equals(digest))throw new IOException("O PKG selecionado mudou. Selecione novamente.");
        }
        InputStream in=activity.getContentResolver().openInputStream(uri);
        if(in==null)throw new IOException("Selecione o PKG novamente.");
        try{skipFully(in,offset);return in;}catch(Exception e){in.close();throw e;}
    }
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
        start(id,action,release,token,json,null,0,0,"","");
    }
    @JavascriptInterface public synchronized void requestSelected(int id,String action,String release,String token,String name,long size,long offset,long length,String contentId,String digest){
        if(!hasSelectedPkg(name,size)||offset<0||length<=0||length>PART_SIZE||offset>size-length||!contentId.matches("[A-Z]{2}[0-9]{4}-[A-Z0-9]{9}_[0-9]{2}-[A-Z0-9_]{16}")||!digest.matches("[0-9A-F]{64}")){
            reply(id,0,error("Selecione novamente o PKG original."));return;
        }
        int parts=(int)((size+PART_SIZE-1)/PART_SIZE),part=(int)(offset/PART_SIZE)+1;
        String expectedAction=parts==1?"pkg":String.format(java.util.Locale.ROOT,"pkg-part%02d",part);
        if(!expectedAction.equals(action)||offset%PART_SIZE!=0||length!=Math.min(PART_SIZE,size-offset)){
            reply(id,0,error("Parte do PKG inválida."));return;
        }
        start(id,action,release,token,"{}",selectedPkg,offset,length,contentId,digest);
    }
    private synchronized void start(int id,String action,String release,String token,String json,android.net.Uri source,long offset,long length,String contentId,String digest){
        if(sending){reply(id,0,error("Outro envio em andamento."));return;}
        boolean part=action!=null&&action.matches("pkg-part0[1-5]");
        boolean asset="pkg".equals(action)||"icon".equals(action)||part;
        if(id<=0||token==null||token.isEmpty()||token.length()>512||token.contains("\n")||token.contains("\r")){reply(id,0,error("Token inválido."));return;}
        if(!"create".equals(action)&&!"delete".equals(action)&&!asset){reply(id,0,error("Operação inválida."));return;}
        if(!"create".equals(action)&&(release==null||!release.matches("[0-9]{1,20}"))){reply(id,0,error("Hospedagem inválida."));return;}
        if(asset&&source==null&&(staged==null||stageId!=id||written!=expected||("icon".equals(action)&&expected>4194304L))){clear();reply(id,0,error("Arquivo incompleto."));return;}
        final File data=asset&&source==null?staged:null;
        sending=true;
        activity.runOnUiThread(()->activity.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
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
                    if(asset){c.setRequestProperty("Content-Type","icon".equals(action)?"image/png":"application/octet-stream");long total=source!=null?length:data.length();c.setFixedLengthStreamingMode(total);
                        try(InputStream in=new BufferedInputStream(source!=null?openSelected(source,offset,contentId,digest):new FileInputStream(data),262144);OutputStream out=c.getOutputStream()){
                            byte[] buf=new byte[262144];long sent=0,last=0;
                            while(sent<total){int n=in.read(buf,0,(int)Math.min(buf.length,total-sent));if(n<0)throw new EOFException("Arquivo incompleto.");if(n==0)continue;out.write(buf,0,n);sent+=n;long now=android.os.SystemClock.elapsedRealtime();if(now-last>=500||sent==total){last=now;progress(id,sent,total);}}
                            out.flush();
                        }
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
            finally{if(c!=null)c.disconnect();synchronized(HomebrewUpload.this){if(asset)clear();sending=false;}activity.runOnUiThread(()->activity.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));}
            reply(id,code,response);
        },"AdminDK-HomebrewUpload").start();
    }
}
