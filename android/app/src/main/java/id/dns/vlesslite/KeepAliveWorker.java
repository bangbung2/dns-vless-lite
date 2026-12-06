package id.dns.vlesslite;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import javax.net.ssl.*;

/** Periodic application-level HTTPS traffic through the active VPN, not ICMP. */
final class KeepAliveWorker implements Closeable {
 static final class Result {final long millis;final int code;Result(long ms,int c){millis=ms;code=c;}}
 interface Probe extends Closeable {Result run()throws Exception;}
 interface Listener {void update(String text);}
 private final ScheduledExecutorService scheduler=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"vpn-keepalive");t.setDaemon(true);return t;});
 private final Probe probe;private final Listener listener;private final long initial,delay;
 private boolean started,closed;private long ok,failed;
 KeepAliveWorker(Listener listener){this(new HttpsProbe(),listener,5000,30000);}
 KeepAliveWorker(Probe probe,Listener listener,long initial,long delay){if(delay<1||initial<0)throw new IllegalArgumentException();this.probe=probe;this.listener=listener;this.initial=initial;this.delay=delay;}
 synchronized void start(){if(closed||started)return;started=true;publish("Keepalive HTTPS: menunggu tes pertama");scheduler.scheduleWithFixedDelay(this::tick,initial,delay,TimeUnit.MILLISECONDS);}
 private void tick(){
  synchronized(this){if(closed)return;}
  String text;
  try{Result r=probe.run();synchronized(this){if(closed)return;if(r.code>=200&&r.code<400)ok++;else failed++;text="Keepalive HTTPS: HTTP "+r.code+" (TLS valid) · "+r.millis+" ms · berhasil "+ok+" / gagal "+failed;}}
  catch(Exception e){synchronized(this){if(closed)return;failed++;String reason=e instanceof SocketTimeoutException?"timeout":e instanceof SSLException?"TLS gagal":"koneksi gagal";text="Keepalive HTTPS: "+reason+" · berhasil "+ok+" / gagal "+failed;}}
  synchronized(this){if(!closed)publish(text);}
 }
 private void publish(String text){try{listener.update(text);}catch(RuntimeException ignored){}}
 @Override public synchronized void close(){if(closed)return;closed=true;scheduler.shutdownNow();try{probe.close();}catch(IOException ignored){}}

 static final class HttpsProbe implements Probe {
  private Socket current,transport;private boolean closed;
  private synchronized <T extends Socket>T track(T socket)throws IOException{if(closed){socket.close();throw new IOException("closed");}current=socket;if(!(socket instanceof SSLSocket))transport=socket;return socket;}
  @Override public Result run()throws Exception{
   long start=System.nanoTime();Socket raw=track(new Socket());SSLSocket tls=null;
   try{
    // Ordinary sockets remain inside VpnService routes. No protect(), binding to
    // the underlying network, or direct-network fallback is used here.
    InetAddress chosen=null;for(InetAddress address:InetAddress.getAllByName("example.com"))if(address instanceof Inet4Address){chosen=address;break;}
    if(chosen==null)throw new IOException("no IPv4");
    raw.connect(new InetSocketAddress(chosen,443),8000);raw.setSoTimeout(8000);
    tls=track((SSLSocket)((SSLSocketFactory)SSLSocketFactory.getDefault()).createSocket(raw,"example.com",443,true));tls.setSoTimeout(8000);
    SSLParameters params=tls.getSSLParameters();params.setEndpointIdentificationAlgorithm("HTTPS");tls.setSSLParameters(params);tls.startHandshake();
    tls.getOutputStream().write("GET / HTTP/1.1\r\nHost: example.com\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));tls.getOutputStream().flush();
    ByteArrayOutputStream line=new ByteArrayOutputStream();InputStream in=tls.getInputStream();for(int n=0;n<160;n++){int c=in.read();if(c<0||c=='\n')break;line.write(c);}
    String response=line.toString("US-ASCII");if(!response.startsWith("HTTP/1."))throw new IOException("bad response");String[] fields=response.split(" ");if(fields.length<2||!fields[1].matches("[0-9]{3}"))throw new IOException("bad status");
    return new Result(Math.max(0,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)),Integer.parseInt(fields[1]));
   }finally{
    if(tls!=null)try{tls.close();}catch(IOException ignored){}try{raw.close();}catch(IOException ignored){}
    synchronized(this){if(current==tls||current==raw)current=null;if(transport==raw)transport=null;}
   }
  }
  @Override public synchronized void close()throws IOException{closed=true;Socket raw=transport!=null?transport:current;current=null;transport=null;if(raw!=null)raw.close();}
 }
}
