package id.dns.vlesslite;
import android.net.Network;
import android.net.VpnService;
import java.net.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicLong;
final class ResolverRelay implements Closeable {
 private final DatagramSocket local;private volatile boolean closed;private volatile SocketAddress peer;
 final AtomicLong sent=new AtomicLong(),received=new AtomicLong();
 private final DatagramSocket upstream;
 ResolverRelay(VpnService service,Network network,String resolver,boolean fast)throws IOException{
  int i=resolver.lastIndexOf(':');String host=resolver.substring(0,i);if(host.startsWith("[")&&host.endsWith("]"))host=host.substring(1,host.length()-1);int port=Integer.parseInt(resolver.substring(i+1));
  InetAddress[] resolved=network.getAllByName(host);if(resolved.length==0)throw new IOException("Resolver tidak ditemukan");
  DatagramSocket up=new DatagramSocket(null);try{
   if(!service.protect(up))throw new IOException("Proteksi soket DNS gagal");network.bindSocket(up);if(fast){up.setReceiveBufferSize(1024*1024);up.setSendBufferSize(256*1024);}up.connect(new InetSocketAddress(resolved[0],port));
   this.upstream=up;
  }catch(IOException|RuntimeException e){up.close();throw e;}
  local=new DatagramSocket(new InetSocketAddress("127.0.0.1",0));if(fast){local.setReceiveBufferSize(1024*1024);local.setSendBufferSize(256*1024);}
 }
 int port(){return local.getLocalPort();}
 void start(){
  new Thread(()->{byte[] b=new byte[65535];while(!closed)try{DatagramPacket p=new DatagramPacket(b,b.length);local.receive(p);if(!p.getAddress().isLoopbackAddress())continue;if(peer==null)peer=p.getSocketAddress();if(!peer.equals(p.getSocketAddress()))continue;upstream.send(new DatagramPacket(p.getData(),p.getLength()));sent.incrementAndGet();}catch(IOException e){if(!closed)close();}},"dns-uplink").start();
  new Thread(()->{byte[] b=new byte[65535];while(!closed)try{DatagramPacket p=new DatagramPacket(b,b.length);upstream.receive(p);SocketAddress dest=peer;if(dest!=null){local.send(new DatagramPacket(p.getData(),p.getLength(),dest));received.incrementAndGet();}}catch(IOException e){if(!closed)close();}},"dns-downlink").start();
 }
 public void close(){closed=true;local.close();if(upstream!=null)upstream.close();}
}
