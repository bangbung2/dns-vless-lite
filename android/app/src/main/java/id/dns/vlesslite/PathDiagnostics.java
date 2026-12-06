package id.dns.vlesslite;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

/** Bounded diagnostic requests only. Never logs accounts, URLs, or raw errors. */
final class PathDiagnostics implements Closeable {
 private final ExecutorService pool=Executors.newFixedThreadPool(2);
 private final Set<Closeable> sockets=Collections.synchronizedSet(new HashSet<>());
 private volatile boolean closed;
 private volatile String core="menunggu",dns="menunggu",vpn="menunggu";
 private final String resolver;
 private volatile String corePhase="SOCKS",vpnPhase="TCP connect";
 PathDiagnostics(String resolver){this.resolver=resolver;}
 String summary(){return "Resolver aktif: "+resolver+"\nTes core SOCKS: "+core+"\nTes DNS via VPN: "+dns+"\nTes HTTPS via VPN: "+vpn;}
 private <T extends Closeable>T track(T c)throws IOException{synchronized(sockets){if(closed){c.close();throw new IOException("closed");}sockets.add(c);}return c;}
 private void release(Closeable c){if(c!=null){try{c.close();}catch(IOException ignored){}sockets.remove(c);}}
 private static byte[] read(InputStream in,int n)throws IOException{byte[] b=new byte[n];int p=0;while(p<n){int k=in.read(b,p,n-p);if(k<0)throw new EOFException();p+=k;}return b;}
 private static String failure(Exception e){
  if(e instanceof SocketTimeoutException)return "timeout";
  if(e instanceof SSLHandshakeException)return "TLS handshake gagal";
  if(e instanceof SSLException)return "TLS gagal";
  if(e instanceof ConnectException)return "koneksi ditolak/gagal";
  if(e instanceof EOFException)return "koneksi ditutup";
  return "I/O gagal";
 }
 private String https(Socket raw,boolean throughVpn)throws IOException{
  SSLSocket tls=track((SSLSocket)((SSLSocketFactory)SSLSocketFactory.getDefault()).createSocket(raw,"example.com",443,true));
  try{
   tls.setSoTimeout(10000);SSLParameters params=tls.getSSLParameters();params.setEndpointIdentificationAlgorithm("HTTPS");tls.setSSLParameters(params);if(throughVpn)vpnPhase="TLS handshake";else corePhase="TLS handshake";tls.startHandshake();if(throughVpn)vpnPhase="HTTP response";else corePhase="HTTP response";
   tls.getOutputStream().write("GET / HTTP/1.1\r\nHost: example.com\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
   ByteArrayOutputStream b=new ByteArrayOutputStream();InputStream in=tls.getInputStream();for(int i=0;i<160;i++){int x=in.read();if(x<0||x=='\n')break;b.write(x);}
   String line=b.toString("US-ASCII");if(line.startsWith("HTTP/1.")){String[] p=line.split(" ");if(p.length>1&&p[1].matches("[0-9]{3}"))return "HTTP "+p[1]+" (TLS valid)";}
   return "respons HTTP tidak valid";
  }finally{release(tls);}
 }
 void start(int port,String password){
  pool.execute(()->{Socket c=null;String phase="SOCKS";try{
   core="memeriksa";c=track(new Socket());c.connect(new InetSocketAddress("127.0.0.1",port),5000);c.setSoTimeout(10000);
   OutputStream out=c.getOutputStream();InputStream in=c.getInputStream();out.write(new byte[]{5,1,2});if(!Arrays.equals(read(in,2),new byte[]{5,2}))throw new IOException();
   byte[] pw=password.getBytes(StandardCharsets.US_ASCII);out.write(new byte[]{1,3});out.write(new byte[]{'d','n','s'});out.write(pw.length);out.write(pw);if(!Arrays.equals(read(in,2),new byte[]{1,0}))throw new IOException();
   byte[] host="example.com".getBytes(StandardCharsets.US_ASCII);out.write(new byte[]{5,1,0,3,(byte)host.length});out.write(host);out.write(new byte[]{1,(byte)187});if(read(in,10)[1]!=0)throw new IOException();
   phase="HTTPS";core=https(c,false);
  }catch(Exception e){if(!closed)core=corePhase+": "+failure(e);}finally{release(c);}});
  pool.execute(()->{
   DatagramSocket u=null;Socket c=null;String ip=null;
   try{
    dns="memeriksa";u=track(new DatagramSocket());u.setSoTimeout(12000);int id=new SecureRandom().nextInt(65536);
    byte[] q=new byte[]{(byte)(id>>8),(byte)id,1,0,0,1,0,0,0,0,0,0,7,'e','x','a','m','p','l','e',3,'c','o','m',0,0,1,0,1};
    u.connect(InetAddress.getByAddress(new byte[]{(byte)198,18,0,2}),53);u.send(new DatagramPacket(q,q.length));byte[] b=new byte[4096];DatagramPacket p=new DatagramPacket(b,b.length);u.receive(p);int size=p.getLength();
    if(size<12||(b[0]&255)!=(id>>8)||(b[1]&255)!=(id&255)||(b[2]&128)==0)throw new IOException();
    int rcode=b[3]&15;int answers=((b[6]&255)<<8)|(b[7]&255);dns="RCODE "+rcode+", jawaban "+answers;
    int at=12;for(int i=0;i<(((b[4]&255)<<8)|(b[5]&255));i++)at=skip(b,at,size)+4;
    for(int i=0;i<answers;i++){
     at=skip(b,at,size);if(at+10>size)throw new IOException();int type=((b[at]&255)<<8)|(b[at+1]&255);int n=((b[at+8]&255)<<8)|(b[at+9]&255);at+=10;if(at+n>size)throw new IOException();
     if(type==1&&n==4&&ip==null)ip=InetAddress.getByAddress(Arrays.copyOfRange(b,at,at+4)).getHostAddress();at+=n;
    }
   }catch(Exception e){if(!closed)dns=failure(e);}finally{release(u);}
   if(closed)return;
   if(ip==null){vpn="belum diuji: DNS A gagal";return;}
   try{
    vpn="memeriksa";c=track(new Socket());c.connect(new InetSocketAddress(ip,443),12000);vpn=https(c,true);
   }catch(Exception e){if(!closed)vpn=vpnPhase+": "+failure(e);}finally{release(c);}
  });
 }
 private static int skip(byte[] b,int p,int size)throws IOException{
  for(int i=0;i<128;i++){if(p>=size)throw new IOException();int n=b[p++]&255;if(n==0)return p;if((n&192)==192){if(p>=size)throw new IOException();return p+1;}if(n>63||p+n>size)throw new IOException();p+=n;}throw new IOException();
 }
 public void close(){closed=true;synchronized(sockets){for(Closeable c:sockets)try{c.close();}catch(IOException ignored){}sockets.clear();}pool.shutdownNow();}
}
