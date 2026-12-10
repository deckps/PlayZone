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
    private static final long LIMIT=5000000000L;
    private static final long PART_SIZE=1073741824L;
    private static final String PAYLOAD="https://raw.githubusercontent.com/Loopayeh/pkg-sender/dd41438b4912298dd467cbbf5c9cb282045da53d/LoopDPI.Core/ps4_dpi_payload.bin";
    private static final String PAYLOAD_BLOB="990e14b152b0a6edb0bfa8db9dd947b5ac6e375f";
    private final AtomicBoolean busy=new AtomicBoolean(false);
    private volatile boolean closed, cancelled;
    private volatile InputStream localInput;
    private final java.util.Set<Socket> clients=java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<Socket,Boolean>());
    private volatile HttpURLConnection downloading;
    private volatile Socket sendingSocket;
    private volatile ServerSocket server,callback;
    private volatile Socket active;
    synchronized void start(File cache,String host,String url,String title,Status status){
        if(closed||!busy.compareAndSet(false,true)){status.report("Já existe um envio direto ativo. Aguarde no Decks.",false);return;}
        cancelled=false;
        new Thread(()->run(cache,host,url,title,null,-1,status),"Decks-Homebrew").start();
    }
    synchronized void startLocal(File cache,String host,String title,InputStream input,long length,Status status){
        if(closed||!busy.compareAndSet(false,true)){quiet(input);status.report("Já existe um envio ativo. Cancele ou aguarde.",false);return;}
        cancelled=false;localInput=input;
        new Thread(()->run(cache,host,null,title,input,length,status),"Decks-Local-PKG").start();
    }
    synchronized void startTheme(File cache,String host,String url,Status status){
        if(closed||!busy.compareAndSet(false,true)){status.report("Já existe um envio ativo.",false);return;}
        cancelled=false;
        new Thread(()->{
            File work=null;String result="Tema não enviado.";
            try{
                InetAddress ps=InetAddress.getByName(host);if(!(ps instanceof Inet4Address)||!ps.isSiteLocalAddress())throw new IOException("Use o IP local do PS4.");
                work=new File(cache,"decks-theme-"+java.util.UUID.randomUUID());
                if(!work.mkdir())throw new IOException("Não foi possível criar pasta temporária.");
                status.report("Baixando tema…",true);
                File archive=new File(work,"source.rar");
                ThemeArchive.download(url,archive,(bytes,total)->{
                    checkCancelled();
                    String progress=total>0?Math.min(100,bytes*100/total)+"%":String.format(java.util.Locale.ROOT,"%.1f MB",bytes/1048576.0);
                    status.report("Baixando tema… "+progress,true);
                });checkCancelled();
                status.report("Extraindo e validando PKGs…",true);
                java.util.List<File> files=ThemeArchive.extract(archive,work);checkCancelled();
                archive.delete();
                for(int i=0;i<files.size();i++){
                    checkCancelled();File pkg=files.get(i);String label="PKG "+(i+1)+"/"+files.size()+" • ";
                    localInput=new FileInputStream(pkg);
                    String message=runTransfer(cache,host,null,pkg.getName(),localInput,pkg.length(),(m,b)->status.report(label+m,true),true);
                    if(!message.startsWith("Transferência concluída."))throw new IOException(label+message);
                    pkg.delete();
                }
                result="Transferência concluída. Confira a instalação de todos os PKGs no PS4.";
            }catch(Exception e){result=cancelled?"Envio cancelado. Confira as tarefas já enviadas ao PS4.":"Falha no tema: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}
            catch(OutOfMemoryError e){result="Memória insuficiente para preparar o tema.";}
            finally{quiet(localInput);localInput=null;if(work!=null){File[] files=work.listFiles();if(files!=null)for(File f:files)f.delete();work.delete();}busy.set(false);status.report(result,false);}
        },"Decks-Theme").start();
    }
    boolean isBusy(){return busy.get();}
    void cancel(){cancelled=true;quiet(server);quiet(callback);quiet(active);quiet(sendingSocket);quiet(localInput);HttpURLConnection d=downloading;if(d!=null)d.disconnect();for(Socket s:clients)quiet(s);}
    void close(){closed=true;cancel();}
    private boolean stopped(){return closed||cancelled;}
    private void checkCancelled()throws IOException{if(stopped())throw new IOException("Envio cancelado");}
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
    private static final String OFFICIAL_INSTALLER = "https://github.com/deckps/PKG-Installer-/releases/download/decks-installer-minimal-5/PKG-Installer.pkg";
    private static boolean officialInstaller(URI uri){
        return OFFICIAL_INSTALLER.equals(uri.toASCIIString());
    }
    private static boolean authorized(URI uri){
        if(officialInstaller(uri))return true;
        return "https".equals(uri.getScheme())&&"github.com".equalsIgnoreCase(uri.getHost())&&uri.getUserInfo()==null&&uri.getPort()==-1&&uri.getRawQuery()==null&&uri.getPath().matches("/deckps/PlayZone/releases/download/homebrew-[0-9a-fA-F-]+/homebrew(?:\\.part01)?\\.pkg");
    }
    private void download(String url,File file,Status status)throws Exception{
        URI uri=new URI(url);if(!authorized(uri))throw new IOException("Arquivo não pertence ao cadastro autorizado do AdminDK.");
        String fragment=uri.getFragment(),base=uri.getScheme()+"://"+uri.getHost()+uri.getPath();int parts=1;long expected=-1;
        if(fragment!=null){if(!uri.getPath().endsWith("homebrew.part01.pkg")||!fragment.matches("dkparts=[2-5]&size=[0-9]{1,10}"))throw new IOException("Partes inválidas.");String[] fields=fragment.split("&");parts=Integer.parseInt(fields[0].substring(8));expected=Long.parseLong(fields[1].substring(5));if(expected>LIMIT||expected<=PART_SIZE||(expected+PART_SIZE-1)/PART_SIZE!=parts)throw new IOException("Tamanho das partes inválido.");}
        else if(!officialInstaller(uri)&&!uri.getPath().endsWith("/homebrew.pkg"))throw new IOException("Cadastro de partes incompleto.");
        long space=file.getUsableSpace()-16777216L;if(expected>space)throw new IOException("Espaço insuficiente no celular para preparar o PKG.");
        long total=0,last=0;
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){
            for(int i=1;i<=parts;i++){
                checkCancelled();String part=parts==1?base:base.replace("homebrew.part01.pkg",String.format(Locale.ROOT,"homebrew.part%02d.pkg",i));long want=parts==1?-1:Math.min(PART_SIZE,expected-total);
                HttpURLConnection c=https(part,false);downloading=c;long length=c.getContentLengthLong(),received=0;
                try{if(length>LIMIT||length>=0&&length>space-total||want>=0&&length>=0&&length!=want)throw new IOException("Tamanho da parte não aceito ou espaço insuficiente.");
                    try(InputStream in=c.getInputStream()){byte[] b=new byte[262144];int n;while((n=in.read(b))!=-1){checkCancelled();total+=n;received+=n;if(total>LIMIT||total>space||want>=0&&received>want)throw new IOException("Limite de 5 GB ou espaço disponível excedido.");out.write(b,0,n);long now=System.currentTimeMillis();if(now-last>1000){last=now;status.report("Preparando PKG: "+((expected>0||length>0)?Math.min(100,total*100/Math.max(1,expected>0?expected:length))+"% — ":"")+(total/1048576)+" MB",true);}}}
                    if(length>=0&&length!=received||want>=0&&want!=received||received==0)throw new IOException("Parte incompleta.");
                }finally{c.disconnect();downloading=null;}
            }
        }
        if(total<4096||expected>=0&&total!=expected)throw new IOException("Arquivo incompleto.");
    }
    private void copyLocal(InputStream input,File file,long expected,Status status)throws Exception{
        long total=0,last=0;if(expected>=0&&expected>file.getUsableSpace()-16777216L)throw new IOException("Espaço insuficiente para preparar o PKG local.");
        try(InputStream in=input;OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){byte[] b=new byte[262144];int n;while((n=in.read(b))!=-1){checkCancelled();out.write(b,0,n);total+=n;long now=System.currentTimeMillis();if(now-last>1000){last=now;status.report("Preparando PKG local: "+(total/1048576)+" MB",true);}}}
        if(total<4096||expected>=0&&expected!=total)throw new IOException("PKG incompleto.");
    }
    private static String category(File pkg)throws Exception{
        try(RandomAccessFile f=new RandomAccessFile(pkg,"r")){
            f.seek(16);long count=Integer.toUnsignedLong(f.readInt());f.seek(24);long offset=Integer.toUnsignedLong(f.readInt());if(count<1||count>65536||offset+count*32>f.length())return "PS4GD";
            for(int i=0;i<count;i++){f.seek(offset+i*32);int id=f.readInt();f.readInt();int flags=f.readInt();f.readInt();long off=Integer.toUnsignedLong(f.readInt()),len=Integer.toUnsignedLong(f.readInt());if(id!=0x1000||(flags&0x80000000)!=0||len<20||len>1048576||off+len>f.length())continue;byte[] s=new byte[(int)len];f.seek(off);f.readFully(s);ByteBuffer v=ByteBuffer.wrap(s).order(ByteOrder.LITTLE_ENDIAN);if(v.getInt(0)!=0x46535000)continue;int k=v.getInt(8),d=v.getInt(12),n=v.getInt(16);if(k<0||d<0||n<0||n>512)continue;for(int j=0;j<n&&20+j*16+16<=s.length;j++){int p=20+j*16;long ks=(long)k+Short.toUnsignedInt(v.getShort(p)),ds=(long)d+v.getInt(p+12);int l=v.getInt(p+4);if(ks<0||ks>=s.length||ds<0||l<1||ds+l>s.length)continue;int end=(int)ks;while(end<s.length&&s[end]!=0)end++;if(!new String(s,(int)ks,end-(int)ks,StandardCharsets.UTF_8).equals("CATEGORY"))continue;String cat=new String(s,(int)ds,l,StandardCharsets.UTF_8).replace("\0","").trim().toUpperCase(Locale.ROOT);if(cat.matches("[A-Z0-9]{2}"))return "PS4"+cat;}}}
        return "PS4GD";
    }
    private static void word(OutputStream o,int n)throws IOException{o.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array());}
    private static void blob(OutputStream o,String s)throws IOException{byte[] b=s.getBytes(StandardCharsets.UTF_8);word(o,b.length);o.write(b);}
    private static void respond(Socket s,String code,String type,long length,String extra,boolean keep)throws IOException{
        String h="HTTP/1.1 "+code+"\r\nContent-Type: "+type+"\r\nContent-Length: "+length+"\r\nConnection: "+(keep?"keep-alive":"close")+"\r\nAccept-Ranges: bytes\r\n"+extra+"\r\n";
        s.getOutputStream().write(h.getBytes(StandardCharsets.US_ASCII));
    }
    private static String line(InputStream in)throws IOException{ByteArrayOutputStream o=new ByteArrayOutputStream();for(int i=0;i<8192;i++){int c=in.read();if(c==-1)return o.size()==0?null:o.toString("US-ASCII").replace("\r","");if(c==10)return o.toString("US-ASCII").replace("\r","");o.write(c);}throw new IOException("Cabeçalho longo.");}
    private static final class Trace {
        final java.util.concurrent.atomic.AtomicLong last=new java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis()), served=new java.util.concurrent.atomic.AtomicLong();
        final java.util.concurrent.atomic.AtomicInteger manifests=new java.util.concurrent.atomic.AtomicInteger(), requests=new java.util.concurrent.atomic.AtomicInteger(), errors=new java.util.concurrent.atomic.AtomicInteger();
        volatile String latest="Aguardando PS4";
        final java.util.TreeMap<Long,Long> ranges=new java.util.TreeMap<>();
        synchronized void record(long from,long to){
            java.util.Map.Entry<Long,Long> p=ranges.floorEntry(from);
            if(p!=null&&p.getValue()>=from){from=p.getKey();to=Math.max(to,p.getValue());served.addAndGet(-(p.getValue()-p.getKey()));ranges.remove(p.getKey());}
            p=ranges.ceilingEntry(from);
            while(p!=null&&p.getKey()<=to){to=Math.max(to,p.getValue());served.addAndGet(-(p.getValue()-p.getKey()));ranges.remove(p.getKey());p=ranges.ceilingEntry(from);}
            ranges.put(from,to);served.addAndGet(to-from);last.set(System.currentTimeMillis());
        }
        synchronized void mark(String text){latest=text;last.set(System.currentTimeMillis());}
        String summary(long total){return "Manifesto: "+manifests.get()+" | PKG: "+requests.get()+" | "+(served.get()/1048576)+"/"+(total/1048576)+" MB enviados | Erros HTTP: "+errors.get()+"\n"+latest;}
    }
    private void serve(Socket s,File f,byte[] manifest,String manifestPath,String pkgPath,Trace trace)throws Exception{
        s.setSoTimeout(15000);InputStream in=new BufferedInputStream(s.getInputStream());OutputStream out=s.getOutputStream();
        for(int round=0;round<512&&!stopped();round++){
            String first=line(in);if(first==null||first.isEmpty())return;String[] req=first.split(" +");if(req.length<3)return;
            String range="",connection="";for(int i=0;i<50;i++){String header=line(in);if(header==null)return;if(header.isEmpty())break;String lower=header.toLowerCase(Locale.ROOT);if(lower.startsWith("range:"))range=header.substring(6).trim();if(lower.startsWith("connection:"))connection=header.substring(11).trim();}
            String method=req[0].toUpperCase(Locale.ROOT),target=req[1].split("\\?",2)[0];boolean head=method.equals("HEAD");boolean keep=!connection.equalsIgnoreCase("close")&&(req[2].equalsIgnoreCase("HTTP/1.1")||connection.equalsIgnoreCase("keep-alive"));
            if(!head&&!method.equals("GET")){trace.errors.incrementAndGet();trace.mark(method+" HTTP 405");respond(s,"405 Method Not Allowed","text/plain",0,"",false);return;}
            if(target.equals(manifestPath)){trace.manifests.incrementAndGet();trace.mark(method+" manifesto HTTP 200");respond(s,"200 OK","application/json",manifest.length,"",false);if(!head)out.write(manifest);out.flush();return;}
            if(!target.equals(pkgPath)){trace.errors.incrementAndGet();trace.mark(method+" endereço desconhecido HTTP 404");respond(s,"404 Not Found","text/plain",0,"",false);return;}
            long size=f.length(),start=0,end=size-1;boolean partial=!range.isEmpty();
            if(partial){try{if(!range.toLowerCase(Locale.ROOT).startsWith("bytes=")||range.contains(","))throw new Exception();String[] parts=range.substring(6).trim().split("-",2);if(parts.length!=2)throw new Exception();if(parts[0].isEmpty()){long suffix=Long.parseLong(parts[1]);if(suffix<=0)throw new Exception();start=Math.max(0,size-suffix);}else{start=Long.parseLong(parts[0]);if(!parts[1].isEmpty())end=Math.min(end,Long.parseLong(parts[1]));}if(start<0||start>=size||end<start)throw new Exception();}
                catch(Exception e){trace.errors.incrementAndGet();trace.mark(method+" PKG HTTP 416");respond(s,"416 Range Not Satisfiable","text/plain",0,"Content-Range: bytes */"+size+"\r\n",false);return;}}
            long len=end-start+1;trace.requests.incrementAndGet();trace.mark(method+" PKG HTTP "+(partial?"206":"200")+" ("+start+"-"+end+")");respond(s,partial?"206 Partial Content":"200 OK","application/octet-stream",len,partial?"Content-Range: bytes "+start+"-"+end+"/"+size+"\r\n":"",keep&&!head);
            if(head)return;
            try(RandomAccessFile file=new RandomAccessFile(f,"r")){file.seek(start);byte[] buf=new byte[262144];while(len>0&&!stopped()){int n=file.read(buf,0,(int)Math.min(len,buf.length));if(n<0)throw new EOFException();out.write(buf,0,n);len-=n;trace.record(end-len-n+1,end-len+1);}out.flush();}
            if(!keep)return;
        }
    }
    private void run(File cache,String host,String url,String title,InputStream input,long localSize,Status status){
        runTransfer(cache,host,url,title,input,localSize,status,false);
    }
    private String runTransfer(File cache,String host,String url,String title,InputStream input,long localSize,Status status,boolean batch){
        File file=null;Thread http=null;boolean sent=false;Trace trace=new Trace();java.util.concurrent.ExecutorService workers=java.util.concurrent.Executors.newFixedThreadPool(8);String finalMessage="Sessão encerrada.";
        try{
            InetAddress ps=InetAddress.getByName(host);if(!ps.isSiteLocalAddress()||!(ps instanceof Inet4Address))throw new IOException("Use o IP local do seu PS4.");
            if(input==null&&!authorized(new URI(url)))throw new IOException("Arquivo não pertence ao cadastro autorizado do AdminDK.");checkCancelled();
            InetAddress local;try(DatagramSocket route=new DatagramSocket()){route.connect(ps,9090);local=route.getLocalAddress();}if(local.isAnyLocalAddress()||!local.isSiteLocalAddress())throw new IOException("Não foi possível localizar o celular na rede.");
            status.report("Preparando o homebrew. Mantenha o Decks aberto.",true);
            file=File.createTempFile("decks-homebrew-", ".pkg",cache);if(input==null)download(url,file,status);else copyLocal(input,file,localSize,status);checkCancelled();
            byte[] hdr=new byte[4096];try(DataInputStream in=new DataInputStream(new FileInputStream(file))){in.readFully(hdr);}
            if(hdr[0]!=127||hdr[1]!=67||hdr[2]!=78||hdr[3]!=84)throw new IOException("PKG PS4 inválido.");
            String id=new String(hdr,64,48,StandardCharsets.US_ASCII).split("\0",2)[0].trim();
            if(!id.matches("[A-Z]{2}[0-9]{4}-[A-Z0-9]{9}_[0-9]{2}-[A-Z0-9_]{16}"))throw new IOException("Content ID inválido.");
            String digest=hex(java.util.Arrays.copyOfRange(hdr,4064,4096));if(digest.matches("0+"))throw new IOException("Digest inválido.");
            String pkgCategory=category(file);byte[] payload=getPayload();checkCancelled();int marker=-1;for(int i=0;i<payload.length-5;i++){boolean match=true;for(int k=0;k<6;k++)if(payload[i+k]!=(byte)0xB4)match=false;if(match){marker=i;break;}}if(marker<0)throw new IOException("Instalador incompatível.");
            server=new ServerSocket();server.setReuseAddress(true);server.bind(new InetSocketAddress(local,9898),32);server.setSoTimeout(1000);
            callback=new ServerSocket();callback.bind(new InetSocketAddress(local,0));callback.setSoTimeout(15000);
            String token=java.util.UUID.randomUUID().toString(),manifestPath="/json/"+token+".json",pkgPath="/pkg/"+token,root="http://"+local.getHostAddress()+":"+server.getLocalPort();
            JSONObject piece=new JSONObject().put("url",root+pkgPath).put("fileOffset",0).put("fileSize",file.length()).put("hashValue","0000000000000000000000000000000000000000");
            byte[] manifest=new JSONObject().put("originalFileSize",file.length()).put("packageDigest",digest).put("numberOfSplitFiles",1).put("pieces",new JSONArray().put(piece)).toString().getBytes(StandardCharsets.UTF_8);
            final File shared=file;final ServerSocket listener=server;
            http=new Thread(()->{while(!stopped()&&!listener.isClosed()){try{Socket s=listener.accept();if(!s.getInetAddress().equals(ps)||clients.size()>=16){quiet(s);continue;}clients.add(s);workers.execute(()->{try(Socket client=s){serve(client,shared,manifest,manifestPath,pkgPath,trace);}catch(SocketTimeoutException ignored){}catch(Exception e){if(!stopped()){trace.errors.incrementAndGet();trace.mark("HTTP: "+e.getClass().getSimpleName());}}finally{clients.remove(s);}});}catch(SocketTimeoutException ignored){}catch(Exception e){if(!stopped())trace.mark("Servidor HTTP encerrado: "+e.getClass().getSimpleName());break;}}},"Decks-PKG-HTTP");http.start();
            System.arraycopy(local.getAddress(),0,payload,marker,4);int port=callback.getLocalPort();payload[marker+4]=(byte)(port>>>8);payload[marker+5]=(byte)port;
            Socket psSocket=null;for(int p:new int[]{9090,9021,9020}){checkCancelled();Socket s=new Socket();sendingSocket=s;try{s.connect(new InetSocketAddress(ps,p),2500);psSocket=s;break;}catch(IOException e){quiet(s);}}
            if(psSocket==null)throw new IOException("Ative o Payload Server do GoldHEN.");
            status.report("Solicitando instalação ao GoldHEN...",true);
            checkCancelled();try(Socket s=psSocket){s.getOutputStream().write(payload);s.getOutputStream().flush();s.shutdownOutput();}
            sendingSocket=null;try(Socket cb=callback.accept()){sendingSocket=cb;checkCancelled();if(!cb.getInetAddress().equals(ps))throw new IOException("Resposta de outro dispositivo.");OutputStream out=cb.getOutputStream();word(out,1);blob(out,root+manifestPath);blob(out,title==null||title.trim().isEmpty()?id:title);blob(out,id);blob(out,pkgCategory);out.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(file.length()).array());word(out,0);out.flush();cb.shutdownOutput();}
            sendingSocket=null;quiet(callback);sent=true;trace.last.set(System.currentTimeMillis());
            status.report("Solicitação enviada ("+pkgCategory+"). Aguardando o PS4.",true);
            long size=file.length();while(!stopped()&&http.isAlive()){
                Thread.sleep(1000);long idle=System.currentTimeMillis()-trace.last.get();
                status.report("Enviando ao PS4: "+Math.min(100,trace.served.get()*100/Math.max(1,size))+"%",true);
                if(idle>60000&&trace.served.get()==0){finalMessage="O PS4 não iniciou o download. "+trace.summary(size);break;}
                if(idle>30000&&trace.served.get()>=size){finalMessage="Transferência concluída. Confira a instalação no PS4.";break;}
                if(idle>120000){finalMessage="Transferência sem atividade. "+trace.summary(size);break;}
            }
            if(cancelled)finalMessage="Envio cancelado no Decks. Cancele também a tarefa no PS4, se existir.";
        }catch(Exception e){finalMessage=cancelled?"Envio cancelado no Decks.":(sent?"Envio interrompido: ":"Não foi possível iniciar: ")+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}
        finally{quiet(callback);quiet(server);quiet(active);quiet(sendingSocket);quiet(localInput);for(Socket c:clients)quiet(c);workers.shutdownNow();try{workers.awaitTermination(3,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException ignored){}if(http!=null)try{http.join(1500);}catch(InterruptedException ignored){}if(file!=null)file.delete();callback=null;server=null;active=null;localInput=null;sendingSocket=null;clients.clear();if(!batch){busy.set(false);status.report(finalMessage,false);}}
        return finalMessage;
    }
}
