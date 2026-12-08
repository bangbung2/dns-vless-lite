package id.dns.vlesslite;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import javax.net.ssl.*;

/**
 * Lightweight TCP connect check through the active VPN, not ICMP.
 * Probes are skipped while TUN receive bytes are changing so active transfers
 * are not slowed (TCP-only probe is far lighter than a full TLS handshake); a probe runs
 * only after RX has been quiet for the stall window — idle or no connection.
 */
final class KeepAliveWorker implements Closeable {
 static final class Result {final long millis;final int code;Result(long ms,int c){millis=ms;code=c;}}
 interface Probe extends Closeable {Result run()throws Exception;}
 interface Listener {void update(String text);void restart();}
 private final ScheduledExecutorService scheduler=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"vpn-keepalive");t.setDaemon(true);return t;});
 private final Probe probe;private final Listener listener;private final long initial,delay,stallNanos;
 private boolean started,closed;private long ok,failed,lastRx,lastRxChange;private int failStreak;
 KeepAliveWorker(Listener listener){this(new TcpProbe(),listener,10000,60000,120000);}
 KeepAliveWorker(Probe probe,Listener listener,long initial,long delay){this(probe,listener,initial,delay,0);}
 KeepAliveWorker(Probe probe,Listener listener,long initial,long delay,long stall){
  if(delay<1||initial<0||stall<0)throw new IllegalArgumentException();
  this.probe=probe;this.listener=listener;this.initial=initial;this.delay=delay;this.stallNanos=TimeUnit.MILLISECONDS.toNanos(stall);
  lastRxChange=System.nanoTime()-stallNanos;
 }
 synchronized void start(){if(closed||started)return;started=true;publish("Keepalive TCP: menunggu tes pertama");scheduler.scheduleWithFixedDelay(this::tick,initial,delay,TimeUnit.MILLISECONDS);}
 /** Feed current TUN receive bytes; only changes count as traffic. */
 synchronized void traffic(long rxBytes){
  if(closed)return;
  if(rxBytes!=lastRx){lastRx=rxBytes;lastRxChange=System.nanoTime();}
 }
 private void tick(){
  synchronized(this){
   if(closed)return;
   if(stallNanos>0&&System.nanoTime()-lastRxChange<stallNanos){publish("Keepalive TCP: dilewati · trafik berjalan");return;}
  }
  String text;boolean restart=false;
  try{Result r=probe.run();synchronized(this){if(closed)return;if(r.code>=200&&r.code<400){ok++;failStreak=0;text="Keepalive TCP: OK · "+r.millis+" ms · berhasil "+ok+" / gagal "+failed;}else{failed++;failStreak++;text="Keepalive TCP: HTTP "+r.code+" · berhasil "+ok+" / gagal "+failed;}}}
  catch(Exception e){synchronized(this){if(closed)return;failed++;failStreak++;String reason=e instanceof SocketTimeoutException?"timeout":(e instanceof java.net.ConnectException?"koneksi ditolak":"koneksi gagal");text="Keepalive TCP: "+reason+" · berhasil "+ok+" / gagal "+failed;restart=failStreak>=2;}}
  synchronized(this){if(!closed){publish(text);if(restart)try{listener.restart();}catch(RuntimeException ignored){}}}
 }
 private void publish(String text){try{listener.update(text);}catch(RuntimeException ignored){}}
 @Override public synchronized void close(){if(closed)return;closed=true;scheduler.shutdownNow();try{probe.close();}catch(IOException ignored){}}

 static final class TcpProbe implements Probe {
  private Socket current;private boolean closed;
  private synchronized Socket track(Socket socket)throws IOException{if(closed){socket.close();throw new IOException("closed");}current=socket;return socket;}
  @Override public Result run()throws Exception{
   long start=System.nanoTime();Socket raw=track(new Socket());
   try{
    // Lightweight TCP connect only — no TLS, no HTTP. Just verifies the tunnel is alive.
    InetAddress chosen=null;for(InetAddress address:InetAddress.getAllByName("example.com"))if(address instanceof Inet4Address){chosen=address;break;}
    if(chosen==null)throw new IOException("no IPv4");
    raw.connect(new InetSocketAddress(chosen,443),5000);raw.setSoTimeout(5000);
    // Read one byte to confirm the connection is open (server may send TLS alert or data)
    try{raw.getInputStream().read();}catch(SocketTimeoutException ignored){}
    return new Result(Math.max(0,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)),200);
   }finally{try{raw.close();}catch(IOException ignored){}synchronized(this){if(current==raw)current=null;}}
  }
  @Override public synchronized void close()throws IOException{closed=true;if(current!=null){try{current.close();}catch(IOException ignored){}}current=null;}
 }
}
