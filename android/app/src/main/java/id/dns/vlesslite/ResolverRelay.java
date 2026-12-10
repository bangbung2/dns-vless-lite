package id.dns.vlesslite;
import android.net.Network;
import android.net.VpnService;
import java.net.*;
import java.io.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
/**
 * UDP relay between the native core (multiple dnstt sessions, each on its own
 * loopback socket) and the upstream DNS resolver on the VPS.
 *
 * Each core session opens its own UDP socket to 127.0.0.1:relayPort. To route
 * DNS responses back to the correct core socket, we track the 16-bit DNS
 * transaction ID of each query and map it to the sender's SocketAddress.
 * Responses are matched by ID and delivered to the originating local socket.
 */
final class ResolverRelay implements Closeable {
 private final DatagramSocket local;private volatile boolean closed;
 final AtomicLong sent=new AtomicLong(),received=new AtomicLong();
 private final DatagramSocket upstream;
 // DNS transaction ID -> sender SocketAddress (local core socket that sent the query)
 private final ConcurrentHashMap<Integer,SocketAddress> idMap=new ConcurrentHashMap<>();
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
 private static int dnsId(DatagramPacket p){
  byte[] d=p.getData();int off=p.getOffset();
  if(off+1>=d.length)return -1;
  return ((d[off]&0xff)<<8)|(d[off+1]&0xff);
 }
 void start(){
  new Thread(()->{byte[] b=new byte[65535];while(!closed)try{DatagramPacket p=new DatagramPacket(b,b.length);local.receive(p);if(!p.getAddress().isLoopbackAddress())continue;int id=dnsId(p);if(id<0)continue;SocketAddress sender=p.getSocketAddress();idMap.put(id,sender);upstream.send(new DatagramPacket(p.getData(),p.getLength()));sent.incrementAndGet();}catch(IOException e){if(!closed)close();}},"dns-uplink").start();
  new Thread(()->{byte[] b=new byte[65535];while(!closed)try{DatagramPacket p=new DatagramPacket(b,b.length);upstream.receive(p);int id=dnsId(p);if(id<0)continue;SocketAddress dest=idMap.remove(id);if(dest!=null){local.send(new DatagramPacket(p.getData(),p.getLength(),dest));received.incrementAndGet();}}catch(IOException e){if(!closed)close();}},"dns-downlink").start();
 }
 public void close(){closed=true;local.close();if(upstream!=null)upstream.close();}
}
