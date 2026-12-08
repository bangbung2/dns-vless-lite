package id.dns.vlesslite;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import javax.net.ssl.*;

/**
 * DNS query check through the active VPN, not ICMP.
 * Probes are skipped while TUN receive bytes are changing so active transfers
 * are not slowed (DNS query is the most accurate health check for a DNS tunnel); a probe runs
 * only after RX has been quiet for the stall window — idle or no connection.
 */
final class KeepAliveWorker implements Closeable {
 static final class Result {final long millis;final int code;Result(long ms,int c){millis=ms;code=c;}}
 interface Probe extends Closeable {Result run()throws Exception;}
 interface Listener {void update(String text);void restart();}
 private final ScheduledExecutorService scheduler=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"vpn-keepalive");t.setDaemon(true);return t;});
 private final Probe probe;private final Listener listener;private final long initial,delay,stallNanos;
 private boolean started,closed;private long ok,failed,lastRx,lastRxChange;private int failStreak;private long lastRestartNanos;
 KeepAliveWorker(Listener listener){this(new DnsProbe(),listener,10000,60000,120000);}
 KeepAliveWorker(Probe probe,Listener listener,long initial,long delay){this(probe,listener,initial,delay,0);}
 KeepAliveWorker(Probe probe,Listener listener,long initial,long delay,long stall){
  if(delay<1||initial<0||stall<0)throw new IllegalArgumentException();
  this.probe=probe;this.listener=listener;this.initial=initial;this.delay=delay;this.stallNanos=TimeUnit.MILLISECONDS.toNanos(stall);
  lastRxChange=System.nanoTime()-stallNanos;
 }
 synchronized void start(){if(closed||started)return;started=true;publish("Keepalive DNS: menunggu tes pertama");scheduler.scheduleWithFixedDelay(this::tick,initial,delay,TimeUnit.MILLISECONDS);}
 /** Feed current TUN receive bytes; only changes count as traffic. */
 synchronized void traffic(long rxBytes){
  if(closed)return;
  if(rxBytes!=lastRx){lastRx=rxBytes;lastRxChange=System.nanoTime();}
 }
 private void tick(){
  synchronized(this){
   if(closed)return;
   if(stallNanos>0&&System.nanoTime()-lastRxChange<stallNanos){publish("Keepalive DNS: dilewati · trafik berjalan");return;}
  }
  String text;boolean restart=false;
  try{Result r=probe.run();synchronized(this){if(closed)return;if(r.code>=200&&r.code<400){ok++;failStreak=0;text="Keepalive DNS: OK · "+r.millis+" ms · berhasil "+ok+" / gagal "+failed;}else{failed++;failStreak++;text="Keepalive DNS: HTTP "+r.code+" · berhasil "+ok+" / gagal "+failed;}}}
  catch(Exception e){synchronized(this){if(closed)return;failed++;failStreak++;String reason=e instanceof java.net.SocketTimeoutException?"timeout":(e instanceof java.io.IOException?"DNS gagal":"probe gagal");text="Keepalive DNS: "+reason+" · berhasil "+ok+" / gagal "+failed;restart=failStreak>=3&&System.nanoTime()-lastRestartNanos>=TimeUnit.SECONDS.toNanos(60);if(restart)lastRestartNanos=System.nanoTime();}}
  synchronized(this){if(!closed){publish(text);if(restart)try{listener.restart();}catch(RuntimeException ignored){}}}
 }
 private void publish(String text){try{listener.update(text);}catch(RuntimeException ignored){}}
 @Override public synchronized void close(){if(closed)return;closed=true;scheduler.shutdownNow();try{probe.close();}catch(IOException ignored){}}

 static final class DnsProbe implements Probe {
  private DatagramSocket current;private boolean closed;
  private synchronized DatagramSocket track(DatagramSocket socket)throws IOException{if(closed){socket.close();throw new IOException("closed");}current=socket;return socket;}
  @Override public Result run()throws Exception{
   long start=System.nanoTime();DatagramSocket u=track(new DatagramSocket());
   try{
    // DNS query through the tunnel: the DNS relay only forwards upstream when the
    // VLESS tunnel is alive, so a successful DNS answer proves the tunnel is healthy.
    // Far lighter than a TLS/TCP probe and does not cut in-flight app connections.
    u.setSoTimeout(6000);int id=new java.security.SecureRandom().nextInt(65536);
    byte[] q=new byte[]{(byte)(id>>8),(byte)id,1,0,0,1,0,0,0,0,0,0,7,'e','x','a','m','p','l','e',3,'c','o','m',0,0,1,0,1};
    u.connect(InetAddress.getByAddress(new byte[]{(byte)198,18,0,2}),53);
    u.send(new DatagramPacket(q,q.length));
    byte[] b=new byte[4096];DatagramPacket p=new DatagramPacket(b,b.length);u.receive(p);
    int size=p.getLength();
    if(size<12||(b[0]&255)!=(id>>8)||(b[1]&255)!=(id&255)||(b[2]&128)==0)throw new IOException("bad DNS response");
    int rcode=b[3]&15;int answers=((b[6]&255)<<8)|(b[7]&255);
    if(rcode!=0||answers<1)throw new IOException("DNS rcode "+rcode);
    return new Result(Math.max(0,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)),200);
   }finally{try{u.close();}catch(Exception ignored){}synchronized(this){if(current==u)current=null;}}
  }
  @Override public synchronized void close()throws IOException{closed=true;if(current!=null){try{current.close();}catch(Exception ignored){}}current=null;}
 }
}
