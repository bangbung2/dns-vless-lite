package id.dns.vlesslite;
import android.net.Network;
import android.net.VpnService;
import java.net.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicLong;
import javax.net.ssl.*;
final class ResolverRelay implements Closeable {
 private final DatagramSocket local;private volatile boolean closed;private volatile SocketAddress peer;
 final AtomicLong sent=new AtomicLong(),received=new AtomicLong();
 private final boolean doh;private final String dohUrl;private final Network network;private final VpnService service;
 private final SSLSocketFactory dohFactory;private HttpsURLConnection dohConn;
 ResolverRelay(VpnService service,Network network,String resolver,boolean fast)throws IOException{
  this.service=service;this.network=network;
  String r=resolver.trim();
  if(r.startsWith("https://")){
   doh=true;dohUrl=r;
   // Cache SSLContext + factory ONCE — jangan per query (biar cepat).
   try{
    SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(null,null,new java.security.SecureRandom());
    SSLSocketFactory base=ctx.getSocketFactory();
    this.dohFactory=new SSLSocketFactory(){
     private SSLSocket protect(SSLSocket s)throws IOException{network.bindSocket(s);service.protect(s);return s;}
     @Override public SSLSocket createSocket(Socket s,String host,int port,boolean autoClose)throws IOException{return protect((SSLSocket)base.createSocket(s,host,port,autoClose));}
     @Override public SSLSocket createSocket(String host,int port)throws IOException{return protect((SSLSocket)base.createSocket(host,port));}
     @Override public SSLSocket createSocket(String host,int port,InetAddress localHost,int localPort)throws IOException{return protect((SSLSocket)base.createSocket(host,port,localHost,localPort));}
     @Override public SSLSocket createSocket(InetAddress host,int port)throws IOException{return protect((SSLSocket)base.createSocket(host,port));}
     @Override public SSLSocket createSocket(InetAddress address,int port,InetAddress localAddress,int localPort)throws IOException{return protect((SSLSocket)base.createSocket(address,port,localAddress,localPort));}
     @Override public String[] getDefaultCipherSuites(){return base.getDefaultCipherSuites();}
     @Override public String[] getSupportedCipherSuites(){return base.getSupportedCipherSuites();}
    };
   }catch(Exception e){throw new IOException("Inisialisasi DoH gagal: "+e.getMessage(),e);}
  }else{
   doh=false;dohUrl=null;dohFactory=null;
   int i=r.lastIndexOf(':');String host=r.substring(0,i);if(host.startsWith("[")&&host.endsWith("]"))host=host.substring(1,host.length()-1);int port=Integer.parseInt(r.substring(i+1));
   InetAddress[] resolved=network.getAllByName(host);if(resolved.length==0)throw new IOException("Resolver tidak ditemukan");
   DatagramSocket upstream=new DatagramSocket(null);try{
    if(!service.protect(upstream))throw new IOException("Proteksi soket DNS gagal");network.bindSocket(upstream);if(fast){upstream.setReceiveBufferSize(1024*1024);upstream.setSendBufferSize(256*1024);}upstream.connect(new InetSocketAddress(resolved[0],port));
    this.upstream=upstream;
   }catch(IOException|RuntimeException e){upstream.close();throw e;}
  }
  local=new DatagramSocket(new InetSocketAddress("127.0.0.1",0));if(fast){local.setReceiveBufferSize(1024*1024);local.setSendBufferSize(256*1024);}
 }
 private DatagramSocket upstream;
 int port(){return local.getLocalPort();}
 void start(){
  if(doh){
   new Thread(()->{byte[] b=new byte[65535];while(!closed)try{DatagramPacket p=new DatagramPacket(b,b.length);local.receive(p);if(!p.getAddress().isLoopbackAddress())continue;if(peer==null)peer=p.getSocketAddress();if(!peer.equals(p.getSocketAddress()))continue;byte[] resp=dohQuery(p.getData(),p.getLength());if(resp!=null){local.send(new DatagramPacket(resp,resp.length,peer));received.incrementAndGet();}}catch(IOException e){if(!closed)close();}},"dns-doh").start();
   return;
  }
  new Thread(()->{byte[] b=new byte[65535];while(!closed)try{DatagramPacket p=new DatagramPacket(b,b.length);local.receive(p);if(!p.getAddress().isLoopbackAddress())continue;if(peer==null)peer=p.getSocketAddress();if(!peer.equals(p.getSocketAddress()))continue;upstream.send(new DatagramPacket(p.getData(),p.getLength()));sent.incrementAndGet();}catch(IOException e){if(!closed)close();}},"dns-uplink").start();
  new Thread(()->{byte[] b=new byte[65535];while(!closed)try{DatagramPacket p=new DatagramPacket(b,b.length);upstream.receive(p);SocketAddress dest=peer;if(dest!=null){local.send(new DatagramPacket(p.getData(),p.getLength(),dest));received.incrementAndGet();}}catch(IOException e){if(!closed)close();}},"dns-downlink").start();
 }
 private HttpsURLConnection openDoh()throws IOException{
  HttpsURLConnection c=(HttpsURLConnection)new URL(dohUrl).openConnection();
  c.setSSLSocketFactory(dohFactory);
  c.setRequestMethod("POST");
  c.setRequestProperty("Content-Type","application/dns-message");
  c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setDoOutput(true);
  return c;
 }
 // Reuse keep-alive connection: TLS handshake sekali, query berikutnya langsung pakai koneksi yang sama.
 private byte[] dohQuery(byte[] query,int len)throws IOException{
  try{
   HttpsURLConnection c=dohConn;
   if(c==null){c=openDoh();dohConn=c;}
   OutputStream os=c.getOutputStream();os.write(query,0,len);os.flush();
   int code=c.getResponseCode();
   InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();
   if(in==null)return null;
   ByteArrayOutputStream bos=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=in.read(buf))>0)bos.write(buf,0,n);in.close();
   // Jangan disconnect — biarkan keep-alive untuk query berikutnya.
   return bos.toByteArray();
  }catch(Exception e){
   if(dohConn!=null){try{dohConn.disconnect();}catch(Exception ignored){}dohConn=null;}
   return null;
  }
 }
 public void close(){closed=true;local.close();if(upstream!=null)upstream.close();if(dohConn!=null){try{dohConn.disconnect();}catch(Exception ignored){}}}
}
