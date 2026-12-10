package com.linkgames.admin;

import android.app.Activity;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.webkit.WebView;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import com.github.junrar.Archive;
import com.github.junrar.ArchiveOptions;
import com.github.junrar.rarfile.FileHeader;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;
import org.jsoup.Jsoup;

final class ThemeArchive {
    private static final long LIMIT=512L*1024*1024;
    private static final String ORIGIN="https://appassets.androidplatform.net";
    private final Activity activity;
    private final AtomicBoolean running=new AtomicBoolean();
    ThemeArchive(Activity activity){this.activity=activity;}
    void attach(WebView view){
        if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER))return;
        WebViewCompat.addWebMessageListener(view,"DKThemeArchive",Collections.singleton(ORIGIN),
            (v,message,origin,main,reply)->{
                if(!main||!"https".equals(origin.getScheme())||!"appassets.androidplatform.net".equals(origin.getHost()))return;
                try{
                    JSONObject req=new JSONObject(message.getData());
                    if(!req.optBoolean("authorized"))throw new IOException("Confirme a autorização.");
                    String raw=req.getString("url");
                    if(raw.length()>2048)throw new IOException("URL muito longa.");
                    String name=req.optString("name","Tema");
                    if(!running.compareAndSet(false,true))throw new IOException("Já existe uma extração em andamento.");
                    new Thread(()->{
                        File work=null;
                        try{
                            work=new File(activity.getCacheDir(),"theme-"+UUID.randomUUID());
                            if(!work.mkdir())throw new IOException("Não foi possível criar pasta temporária.");
                            send(view,reply,"progress","Baixando RAR…",null);
                            File archive=new File(work,"source.rar");
                            download(raw,archive);
                            send(view,reply,"progress","Extraindo e validando PKGs…",null);
                            JSONArray result=extract(archive,work);
                            send(view,reply,"done","PKGs preparados. Nenhum arquivo foi publicado.",result);
                        }catch(Exception e){send(view,reply,"error",safeError(e),null);}
                        catch(OutOfMemoryError e){send(view,reply,"error","Memória insuficiente para este RAR.",null);}
                        finally{if(work!=null){File[] files=work.listFiles();if(files!=null)for(File f:files)f.delete();work.delete();}running.set(false);}
                    },"dk-theme-extract").start();
                }catch(Exception e){send(view,reply,"error",safeError(e),null);}
            });
    }
    private static String safeError(Throwable e){
        String s=e.getMessage();
        if(s==null||s.isEmpty())s=e.getClass().getSimpleName();
        s=s.replaceAll("https?://[^\\s]+","[URL omitida]");
        return s.substring(0,Math.min(240,s.length()));
    }
    private void send(WebView view,androidx.webkit.JavaScriptReplyProxy reply,String state,String message,JSONArray files){
        JSONObject o=new JSONObject();
        try{o.put("state",state).put("message",message);if(files!=null)o.put("files",files);}catch(JSONException ignored){}
        activity.runOnUiThread(()->{try{reply.postMessage(o.toString());}catch(Exception ignored){}});
    }
    private static boolean allowed(URL u){
        String h=u.getHost().toLowerCase(Locale.ROOT);
        return "https".equals(u.getProtocol())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)
            &&(h.equals("mediafire.com")||h.equals("www.mediafire.com")||h.matches("download[0-9]*\\.mediafire\\.com"));
    }
    private static HttpURLConnection open(URL u)throws Exception{
        for(int n=0;n<6;n++){
            if(!allowed(u))throw new IOException("Servidor de download não permitido.");
            HttpURLConnection c=(HttpURLConnection)u.openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent","Mozilla/5.0");c.setRequestProperty("Accept-Encoding","identity");
            int code=c.getResponseCode();
            if(code>=300&&code<400){String next=c.getHeaderField("Location");c.disconnect();if(next==null)throw new IOException("Redirecionamento inválido.");u=new URL(u,next);continue;}
            if(code!=200){c.disconnect();throw new IOException("MediaFire HTTP "+code);}
            return c;
        }
        throw new IOException("Redirecionamentos demais.");
    }
    private static void download(String raw,File out)throws Exception{
        URL u=new URL(raw);if(!allowed(u))throw new IOException("Use uma URL HTTPS pública do MediaFire.");
        HttpURLConnection c=open(u);
        try{
            String type=c.getContentType();
            if(type!=null&&type.toLowerCase(Locale.ROOT).contains("text/html")){
                String html;
                try(InputStream in=c.getInputStream();ByteArrayOutputStream buffer=new ByteArrayOutputStream()){
                    copy(in,buffer,2L*1024*1024);html=buffer.toString("UTF-8");
                }
                org.jsoup.nodes.Element link=Jsoup.parse(html,c.getURL().toString()).selectFirst("a#downloadButton[href]");
                if(link==null)throw new IOException("Link público indisponível. Verifique a página do MediaFire.");
                URL direct=new URL(link.absUrl("href"));
                if(!direct.getHost().matches("(?i)download[0-9]*\\.mediafire\\.com"))throw new IOException("O MediaFire não ofereceu um download direto.");
                c.disconnect();c=open(direct);
            }
            if(c.getContentLengthLong()>LIMIT)throw new IOException("RAR acima de 512 MB.");
            try(InputStream in=c.getInputStream();OutputStream file=new FileOutputStream(out)){copy(in,file,LIMIT);}
            try(InputStream in=new FileInputStream(out)){
                byte[] sig=new byte[7];new DataInputStream(in).readFully(sig);
                if(!Arrays.equals(Arrays.copyOf(sig,6),new byte[]{82,97,114,33,26,7})||(sig[6]!=0&&sig[6]!=1))throw new IOException("O servidor não retornou um RAR válido.");
            }
        }finally{c.disconnect();}
    }
    private static void copy(InputStream in,OutputStream out,long limit)throws IOException{
        byte[] buf=new byte[65536];long total=0;int n;
        while((n=in.read(buf))!=-1){total+=n;if(total>limit)throw new IOException("Limite de tamanho excedido.");out.write(buf,0,n);}
    }
    private static String fileName(String raw)throws IOException{
        String n=raw.replace('\\','/');n=n.substring(n.lastIndexOf('/')+1);
        n=n.replaceAll("[\\p{Cntrl}<>:\"/\\\\|?*]","_");
        if(n.length()<5||n.length()>180||!n.toLowerCase(Locale.ROOT).endsWith(".pkg"))throw new IOException("Nome PKG inválido.");
        return n;
    }
    private JSONArray extract(File input,File work)throws Exception{
        if(Build.VERSION.SDK_INT<29)throw new IOException("A exportação para Downloads exige Android 10 ou superior.");
        ArrayList<File> pkgs=new ArrayList<>();Set<String> names=new HashSet<>();long remaining=LIMIT;
        try(Archive a=new Archive(input,ArchiveOptions.builder().maxDictionarySize(64L*1024*1024).build())){
            if(a.isEncrypted()||a.hasBrokenHeaders())throw new IOException("RAR protegido ou danificado.");
            List<FileHeader> headers=a.getFileHeaders();if(headers.size()>1000)throw new IOException("RAR contém itens demais.");
            for(FileHeader h:headers){
                if(h.isDirectory()||!h.getFileName().toLowerCase(Locale.ROOT).endsWith(".pkg"))continue;
                if(h.isEncrypted()||h.isSplitAfter()||h.isSplitBefore()||h.getRedirection()!=null)throw new IOException("PKG protegido, dividido ou redirecionado.");
                if(pkgs.size()>=16)throw new IOException("Limite de 16 PKGs por teste.");
                String name=fileName(h.getFileName());if(!names.add(name.toLowerCase(Locale.ROOT)))throw new IOException("Nomes PKG duplicados.");
                long expected=h.getFullUnpackSize();
                if(expected<4||expected>remaining)throw new IOException("Tamanho PKG inválido ou acima do limite.");
                File file=new File(work,name);
                final long budget=remaining;
                try(OutputStream raw=new FileOutputStream(file);OutputStream limited=new FilterOutputStream(raw){
                    long count=0;
                    @Override public void write(int b)throws IOException{if(++count>budget)throw new IOException("Limite de extração excedido.");out.write(b);}
                    @Override public void write(byte[] b,int off,int len)throws IOException{count+=len;if(count>budget)throw new IOException("Limite de extração excedido.");out.write(b,off,len);}
                }){a.extractFile(h,limited);}
                if(file.length()!=expected)throw new IOException("PKG incompleto.");
                try(DataInputStream in=new DataInputStream(new FileInputStream(file))){if(in.readInt()!=0x7f434e54)throw new IOException("Arquivo sem assinatura PS4 PKG: "+name);}
                remaining-=file.length();pkgs.add(file);
            }
        }
        if(pkgs.isEmpty())throw new IOException("Nenhum PKG encontrado.");
        ArrayList<Uri> created=new ArrayList<>();JSONArray results=new JSONArray();
        String folder="Download/AdminDK/Temas/"+UUID.randomUUID().toString().substring(0,8)+"/";
        try{
            for(File file:pkgs){
                ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,file.getName());
                v.put(MediaStore.MediaColumns.MIME_TYPE,"application/octet-stream");v.put(MediaStore.MediaColumns.RELATIVE_PATH,folder);v.put(MediaStore.MediaColumns.IS_PENDING,1);
                Uri uri=activity.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
                if(uri==null)throw new IOException("Falha ao criar arquivo em Downloads.");
                created.add(uri);
                try(InputStream in=new FileInputStream(file);OutputStream out=activity.getContentResolver().openOutputStream(uri)){
                    if(out==null)throw new IOException("Falha ao abrir arquivo de destino.");copy(in,out,LIMIT);
                }
                results.put(new JSONObject().put("name",file.getName()).put("bytes",file.length()).put("folder",folder));
            }
            for(Uri uri:created){ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.IS_PENDING,0);if(activity.getContentResolver().update(uri,v,null,null)!=1)throw new IOException("Falha ao concluir exportação.");}
            return results;
        }catch(Exception e){for(Uri uri:created)try{activity.getContentResolver().delete(uri,null,null);}catch(Exception ignored){}throw e;}
    }
}
