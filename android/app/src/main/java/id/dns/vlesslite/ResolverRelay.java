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
 ResolverRelay(VpnService service,Network network,String resolver,boolean fast)throws IOException{
  this.service=service;this.network=network;
  String r=resolver.trim();
  if(r.startsWith("https://")){
   doh=true;dohUrl=r;
  }else{
   doh=false;dohUrl=null;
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
 private byte[] dohQuery(byte[] query,int len)throws IOException{
  try{
   SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(null,null,new java.security.SecureRandom());
   SSLSocketFactory base=ctx.getSocketFactory();
   SSLSocketFactory factory=new SSLSocketFactory(){
    private SSLSocket protect(SSLSocket s)throws IOException{network.bindSocket(s);service.protect(s);return s;}
    @Override public SSLSocket createSocket(Socket s,String host,int port,boolean autoClose)throws IOException{return protect((SSLSocket)base.createSocket(s,host,port,autoClose));}
    @Override public SSLSocket createSocket(String host,int port)throws IOException{return protect((SSLSocket)base.createSocket(host,port));}
    @Override public SSLSocket createSocket(String host,int port,InetAddress localHost,int localPort)throws IOException{return protect((SSLSocket)base.createSocket(host,port,localHost,localPort));}
    @Override public SSLSocket createSocket(InetAddress host,int port)throws IOException{return protect((SSLSocket)base.createSocket(host,port));}
    @Override public SSLSocket createSocket(InetAddress address,int port,InetAddress localAddress,int localPort)throws IOException{return protect((SSLSocket)base.createSocket(address,port,localAddress,localPort));}
    @Override public String[] getDefaultCipherSuites(){return base.getDefaultCipherSuites();}
    @Override public String[] getSupportedCipherSuites(){return base.getSupportedCipherSuites();}
   };
   HttpsURLConnection conn=(HttpsURLConnection)new URL(dohUrl).openConnection();
   conn.setSSLSocketFactory(factory);
   conn.setRequestMethod("POST");
   conn.setRequestProperty("Content-Type","application/dns-message");
   conn.setConnectTimeout(8000);conn.setReadTimeout(8000);conn.setDoOutput(true);
   conn.getOutputStream().write(query,0,len);conn.getOutputStream().flush();
   int code=conn.getResponseCode();
   InputStream in=code>=200&&code<300?conn.getInputStream():conn.getErrorStream();
   if(in==null)return null;
   ByteArrayOutputStream bos=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=in.read(buf))>0)bos.write(buf,0,n);in.close();conn.disconnect();
   return bos.toByteArray();
  }catch(Exception e){return null;}
 }
 public void close(){closed=true;local.close();if(upstream!=null)upstream.close();}
}
