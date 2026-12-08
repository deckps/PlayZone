package com.playzone.app;

import org.json.JSONObject;
import org.json.JSONArray;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Experimental, local-network-only installation of authorized PS4 homebrew.
 * Protocol reference: Loopayeh/pkg-sender, Ps4Installer.cs, and
 * marcussacana/DirectPackageInstaller (GoldHEN/BGFT).
 * The external DPI payload is obtained from the pinned upstream revision,
 * verified against its Git blob identifier, and not redistributed in the APK.
 */
final class HomebrewInstall {
    interface Status { void report(String message, boolean busy); }
    private static final long LIMIT=268435456L;
    private static final String PAYLOAD="https://raw.githubusercontent.com/Loopayeh/pkg-sender/dd41438b4912298dd467cbbf5c9cb282045da53d/LoopDPI.Core/ps4_dpi_payload.bin";
    private static final String PAYLOAD_BLOB="990e14b152b0a6edb0bfa8db9dd947b5ac6e375f";
    private final AtomicBoolean busy=new AtomicBoolean(false);
    private volatile boolean closed;
    private volatile ServerSocket server,callback;
    private volatile Socket active;
    void start(File cache,String host,String url,String title,Status status){
        if(closed||!busy.compareAndSet(false,true)){status.report("Já existe um envio direto ativo. Aguarde no Decks.",false);return;}
        new Thread(()->run(cache,host,url,title,status),"Decks-Homebrew").start();
    }
    void close(){closed=true;quiet(server);quiet(callback);quiet(active);}
    private static void quiet(Closeable c){if(c!=null)try{c.close();}catch(Exception ignored){}}
    private static String hex(byte[] a){StringBuilder s=new StringBuilder();for(byte b:a)s.append(String.format(Locale.ROOT,"%02X",b&255));return s.toString();}
    private static HttpURLConnection https(String raw,boolean payload)throws Exception{
        URL u=new URL(raw);for(int i=0;i<8;i++){
            String host=u.getHost().toLowerCase(Locale.ROOT);
            boolean allowed=payload?host.equals("raw.githubusercontent.com"):host.equals("github.com")||host.equals("release-assets.githubusercontent.com")||host.equals("objects.githubusercontent.com")||host.equals("github-releases.githubusercontent.com");
            if(!u.getProtocol().equals("https")||!allowed||u.getUserInfo()!=null||u.getPort()!=-1&&u.getPort()!=443)throw new IOException("Origem HTTPS não autorizada.");
            HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setRequestProperty("Accept-Encoding","identity");int code=c.getResponseCode();
            if(code>=300&&code<400){String next=c.getHeaderField("Location");c.disconnect();if(next==null)throw new IOException("Redirecionamento inválido.");u=new URL(u,next);continue;}
            if(code!=200){c.disconnect();throw new IOException("Download HTTP "+code);}
            return c;
        }throw new IOException("Redirecionamentos em excesso.");
    }
    private byte[] getPayload()throws Exception{
        HttpURLConnection c=https(PAYLOAD,true);ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(InputStream in=c.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>131072)throw new IOException("Payload inválido.");out.write(b,0,n);}}finally{c.disconnect();}
        byte[] bytes=out.toByteArray();MessageDigest sha=MessageDigest.getInstance("SHA-1");sha.update(("blob "+bytes.length+"\0").getBytes(StandardCharsets.UTF_8));sha.update(bytes);
        if(!hex(sha.digest()).equalsIgnoreCase(PAYLOAD_BLOB))throw new IOException("A verificação do instalador falhou.");
        return bytes;
    }
    private void download(String url,File file,Status status)throws Exception{
        HttpURLConnection c=https(url,false);long length=c.getContentLengthLong(),total=0,last=0;
        try{if(length>LIMIT||length>=0&&length<4096)throw new IOException("Tamanho do PKG não aceito.");
            try(InputStream in=c.getInputStream();OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if(closed)throw new IOException("Envio interrompido.");total+=n;if(total>LIMIT)throw new IOException("PKG maior que 256 MiB.");out.write(b,0,n);long now=System.currentTimeMillis();if(now-last>1000){last=now;status.report("Preparando PKG no celular: "+(total/1048576)+" MB",true);}}}
            if(length>=0&&length!=total||total<4096)throw new IOException("Arquivo incompleto.");
        }finally{c.disconnect();}
    }
    private static void word(OutputStream o,int n)throws IOException{o.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array());}
    private static void blob(OutputStream o,String s)throws IOException{byte[] b=s.getBytes(StandardCharsets.UTF_8);word(o,b.length);o.write(b);}
    private static void respond(Socket s,String code,String type,long length,String extra)throws IOException{
        String h="HTTP/1.1 "+code+"\r\nContent-Type: "+type+"\r\nContent-Length: "+length+"\r\nConnection: close\r\nAccept-Ranges: bytes\r\n"+extra+"\r\n";
        s.getOutputStream().write(h.getBytes(StandardCharsets.US_ASCII));
    }
    private static String line(InputStream in)throws IOException{ByteArrayOutputStream o=new ByteArrayOutputStream();for(int i=0;i<8192;i++){int c=in.read();if(c==-1||c==10)return o.toString("US-ASCII").replace("\r","");o.write(c);}throw new IOException("Cabeçalho longo.");}
    private static boolean serve(Socket s,File f,byte[] manifest,String path)throws Exception{
        s.setSoTimeout(15000);InputStream in=s.getInputStream();String[] req=line(in).split(" ");if(req.length<3)return false;String range="";for(int i=0;i<50;i++){String h=line(in);if(h.isEmpty())break;if(h.toLowerCase(Locale.ROOT).startsWith("range:"))range=h.substring(6).trim();}
        boolean head=req[0].equals("HEAD");if(!head&&!req[0].equals("GET")){respond(s,"405 Method Not Allowed","text/plain",0,"");return false;}
        if(req[1].equals(path+"/manifest.json")){respond(s,"200 OK","application/json",manifest.length,"");if(!head)s.getOutputStream().write(manifest);return true;}
        if(!req[1].equals(path+"/file.pkg")){respond(s,"404 Not Found","text/plain",0,"");return false;}
        long size=f.length(),start=0,end=size-1;
        if(!range.isEmpty()){
            try{if(!range.startsWith("bytes=")||range.contains(","))throw new Exception();String[] parts=range.substring(6).split("-",2);if(parts.length!=2)throw new Exception();if(parts[0].isEmpty()){long suffix=Long.parseLong(parts[1]);if(suffix<=0)throw new Exception();start=Math.max(0,size-suffix);}else{start=Long.parseLong(parts[0]);if(!parts[1].isEmpty())end=Math.min(end,Long.parseLong(parts[1]));}if(start<0||start>=size||end<start)throw new Exception();}
            catch(Exception e){respond(s,"416 Range Not Satisfiable","text/plain",0,"Content-Range: bytes */"+size+"\r\n");return false;}
        }
        long len=end-start+1;respond(s,range.isEmpty()?"200 OK":"206 Partial Content","application/octet-stream",len,range.isEmpty()?"":"Content-Range: bytes "+start+"-"+end+"/"+size+"\r\n");
        if(!head)try(RandomAccessFile file=new RandomAccessFile(f,"r")){file.seek(start);byte[] buf=new byte[65536];OutputStream out=s.getOutputStream();while(len>0){int n=file.read(buf,0,(int)Math.min(len,buf.length));if(n<0)throw new EOFException();out.write(buf,0,n);len-=n;}out.flush();}
        return true;
    }
    private void run(File cache,String host,String url,String title,Status status){
        File file=null;Thread http=null;boolean sent=false;
        try{
            InetAddress ps=InetAddress.getByName(host);if(!ps.isSiteLocalAddress()||!(ps instanceof Inet4Address))throw new IOException("Use o IP local do seu PS4.");
            URI uri=new URI(url);if(!"https".equals(uri.getScheme())||!"github.com".equalsIgnoreCase(uri.getHost())||uri.getUserInfo()!=null||uri.getPort()!=-1||!uri.getPath().matches("/deckps/PlayZone/releases/download/homebrew-[0-9a-fA-F-]+/homebrew\\.pkg"))throw new IOException("Arquivo não pertence ao cadastro autorizado do AdminDK.");
            InetAddress local;try(DatagramSocket route=new DatagramSocket()){route.connect(ps,9090);local=route.getLocalAddress();}if(local.isAnyLocalAddress()||!local.isSiteLocalAddress())throw new IOException("Não foi possível localizar o celular na rede.");
            status.report("Preparando o homebrew. Mantenha o Decks aberto.",true);
            file=File.createTempFile("decks-homebrew-", ".pkg",cache);download(url,file,status);
            byte[] hdr=new byte[4096];try(DataInputStream in=new DataInputStream(new FileInputStream(file))){in.readFully(hdr);}
            if(hdr[0]!=127||hdr[1]!=67||hdr[2]!=78||hdr[3]!=84)throw new IOException("PKG PS4 inválido.");
            String id=new String(hdr,64,48,StandardCharsets.US_ASCII).split("\0",2)[0].trim();
            if(!id.matches("[A-Z]{2}[0-9]{4}-[A-Z0-9]{9}_[0-9]{2}-[A-Z0-9_]{16}"))throw new IOException("Content ID inválido.");
            String digest=hex(java.util.Arrays.copyOfRange(hdr,4064,4096));if(digest.matches("0+"))throw new IOException("Digest inválido.");
            byte[] payload=getPayload();int marker=-1;for(int i=0;i<payload.length-5;i++){boolean match=true;for(int k=0;k<6;k++)if(payload[i+k]!=(byte)0xB4)match=false;if(match){marker=i;break;}}if(marker<0)throw new IOException("Instalador incompatível.");
            server=new ServerSocket();server.bind(new InetSocketAddress(local,0));server.setSoTimeout(1000);
            callback=new ServerSocket();callback.bind(new InetSocketAddress(local,0));callback.setSoTimeout(15000);
            String path="/"+java.util.UUID.randomUUID(),root="http://"+local.getHostAddress()+":"+server.getLocalPort()+path;
            JSONObject piece=new JSONObject().put("url",root+"/file.pkg").put("fileOffset",0).put("fileSize",file.length()).put("hashValue","0000000000000000000000000000000000000000");
            byte[] manifest=new JSONObject().put("originalFileSize",file.length()).put("packageDigest",digest).put("numberOfSplitFiles",1).put("pieces",new JSONArray().put(piece)).toString().getBytes(StandardCharsets.UTF_8);
            final File shared=file;final ServerSocket listener=server;final long[] last={System.currentTimeMillis()};
            http=new Thread(()->{while(!closed&&!listener.isClosed()&&System.currentTimeMillis()-last[0]<180000){try(Socket s=listener.accept()){if(!s.getInetAddress().equals(ps))continue;active=s;if(serve(s,shared,manifest,path))last[0]=System.currentTimeMillis();}catch(SocketTimeoutException ignored){}catch(Exception ignored){}finally{active=null;}}quiet(listener);},"Decks-Homebrew-HTTP");http.start();
            System.arraycopy(local.getAddress(),0,payload,marker,4);int port=callback.getLocalPort();payload[marker+4]=(byte)(port>>>8);payload[marker+5]=(byte)port;
            Socket psSocket=null;for(int p:new int[]{9090,9021,9020}){Socket s=new Socket();try{s.connect(new InetSocketAddress(ps,p),2500);psSocket=s;break;}catch(IOException e){quiet(s);}}
            if(psSocket==null)throw new IOException("Ative o Payload Server do GoldHEN.");
            status.report("Solicitando instalação ao GoldHEN...",true);
            try(Socket s=psSocket){s.getOutputStream().write(payload);s.getOutputStream().flush();s.shutdownOutput();}
            try(Socket cb=callback.accept()){if(!cb.getInetAddress().equals(ps))throw new IOException("Resposta de outro dispositivo.");OutputStream out=cb.getOutputStream();word(out,1);blob(out,root+"/manifest.json");blob(out,title==null||title.trim().isEmpty()?id:title);blob(out,id);blob(out,"PS4GD");out.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(file.length()).array());word(out,0);out.flush();cb.shutdownOutput();}
            quiet(callback);sent=true;status.report("Solicitação enviada. Confira o download no PS4 e mantenha o Decks aberto até terminar.",true);
            while(http.isAlive()&&!closed)http.join(1000);
            status.report("Sessão de envio encerrada. Confira se o PS4 concluiu a instalação.",false);
        }catch(Exception e){status.report((sent?"Envio interrompido: ":"Não foi possível iniciar: ")+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage())+". Confira o console antes de tentar novamente.",false);}
        finally{quiet(callback);quiet(server);quiet(active);if(http!=null)try{http.join(1000);}catch(InterruptedException ignored){}if(file!=null)file.delete();callback=null;server=null;active=null;busy.set(false);}
    }
}
