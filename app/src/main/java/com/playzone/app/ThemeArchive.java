package com.playzone.app;

import com.github.junrar.Archive;
import com.github.junrar.ArchiveOptions;
import com.github.junrar.rarfile.FileHeader;
import java.io.*;
import java.net.*;
import java.util.*;
import org.jsoup.Jsoup;

final class ThemeArchive {
    private static final long LIMIT=512L*1024*1024;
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
    interface DownloadProgress { void update(long bytes,long total)throws IOException; }
    static void download(String raw,File out,DownloadProgress progress)throws Exception{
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
            long total=android.os.Build.VERSION.SDK_INT>=24?c.getContentLengthLong():c.getContentLength();
            if(total>LIMIT)throw new IOException("RAR acima de 512 MB.");
            try(InputStream in=c.getInputStream();OutputStream file=new FileOutputStream(out)){
                byte[] buf=new byte[65536];long done=0,last=0;int n;
                progress.update(0,total);
                while((n=in.read(buf))!=-1){
                    done+=n;if(done>LIMIT)throw new IOException("Limite de tamanho excedido.");
                    file.write(buf,0,n);
                    long now=android.os.SystemClock.elapsedRealtime();
                    if(now-last>=250){progress.update(done,total);last=now;}
                }
                progress.update(done,total);
            }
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
    static List<File> extract(File input,File work)throws Exception{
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
        if(pkgs.size()>1){
            TreeMap<Integer,File> ordered=new TreeMap<>();
            for(File f:pkgs){
                java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)[_ -]([0-9]{1,3})\\.pkg$").matcher(f.getName());
                if(!m.find()||ordered.put(Integer.parseInt(m.group(1)),f)!=null)throw new IOException("Ordem dos PKGs não identificada. Use o envio manual.");
            }
            int expected=1;for(int n:ordered.keySet())if(n!=expected++)throw new IOException("Sequência dos PKGs incompleta.");
            pkgs=new ArrayList<>(ordered.values());
        }
        return pkgs;
    }
}
