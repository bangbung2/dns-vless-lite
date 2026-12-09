package id.dns.vlesslite;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.*;
import android.os.*;
import hev.htproxy.TProxyService;
import org.json.JSONObject;
import java.io.*;
import java.lang.Process;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.concurrent.*;

public final class TunnelService extends VpnService {
 public static volatile String status="Terputus",diagnostics="Belum ada trafik";
 public static volatile boolean busy,active;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Handler handler=new Handler(Looper.getMainLooper());
 private volatile boolean cancelled;private volatile boolean restarting;private volatile ParcelFileDescriptor tun;private volatile long connectStartMs;private volatile Process process;private volatile ResolverRelay relay;
 private volatile PathDiagnostics pathDiagnostics;
 private volatile KeepAliveWorker keepAlive;
 private PowerManager.WakeLock cpuLock;private long cpuRenewed;
 public static volatile String keepaliveStatus="Keepalive DNS: nonaktif",cpuStatus="CPU keepalive: nonaktif";
 public static volatile String resolverUsed="belum ada";
 private static volatile PathDiagnostics shownDiagnostics;
 public static volatile String adapterStats="";
 public static String diagnosticText(){PathDiagnostics d=shownDiagnostics;return diagnostics+"\n"+(d==null?"Resolver aktif: "+resolverUsed:d.summary())+"\n"+keepaliveStatus+"\n"+cpuStatus+"\nAdaptor: paket biasa, offload OFF"+adapterStats;}
 public static String homeSummary(){
  if(diagnostics==null||diagnostics.isEmpty())return "Belum ada koneksi aktif. Sambungkan VPN untuk melihat trafik.";
  StringBuilder b=new StringBuilder();
  for(String line:diagnostics.split("\n")){
   if(line.startsWith("Koneksi:")||line.startsWith("TX/RX:")||line.startsWith("UDP TX/RX:")){
    if(b.length()>0)b.append("\n");b.append(line);
   }
  }
  return b.length()==0?"Belum ada koneksi aktif. Sambungkan VPN untuk melihat trafik.":b.toString();
 }
 private TProxyService adapter;private ConnectivityManager connectivity;private ConnectivityManager.NetworkCallback callback;
 @Override public void onCreate(){super.onCreate();connectivity=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);}
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  if(intent==null||"stop".equals(intent.getAction())){requestStop("Terputus");return START_NOT_STICKY;}
  if(busy||active)return START_NOT_STICKY;busy=true;cancelled=false;status="Menyiapkan VPN uji…";diagnostics="Memulai inti DNS/VLESS…";keepaliveStatus="Keepalive DNS: menunggu VPN aktif";cpuStatus="CPU keepalive: menunggu VPN aktif";
  try{foreground();}catch(Exception e){busy=false;status="Gagal memulai notifikasi VPN";stopSelf();return START_NOT_STICKY;}
  startTunnel();return START_NOT_STICKY;}
  private void startTunnel(){worker.execute(()->{try{
   Settings cfg=Settings.load(this);resolverUsed=cfg.resolver;shownDiagnostics=null;adapterStats="";Network network=connectivity.getActiveNetwork();NetworkCapabilities caps=network==null?null:connectivity.getNetworkCapabilities(network);
   if(caps==null||caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))throw new IOException("Matikan VPN lain dahulu");
   relay=new ResolverRelay(this,network,cfg.resolver,cfg.performance);relay.start();checkCancelled();
   byte[] random=new byte[20];new SecureRandom().nextBytes(random);StringBuilder p=new StringBuilder();for(byte b:random)p.append(String.format(java.util.Locale.ROOT,"%02x",b&255));String password=p.toString();
   CountDownLatch ready=new CountDownLatch(1);final int[] port={0};
   File executable=new File(getApplicationInfo().nativeLibraryDir,"libdnsvless.so");
   process=new ProcessBuilder(executable.getAbsolutePath()).redirectErrorStream(true).start();Process running=process;
   Thread output=new Thread(()->{try(BufferedReader reader=new BufferedReader(new InputStreamReader(running.getInputStream(),StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null){if(line.length()>8192)continue;try{
    JSONObject event=new JSONObject(line);String kind=event.optString("event");
    if(kind.equals("ready")){port[0]=event.optInt("port");ready.countDown();}
    else if(kind.equals("stats")){JSONObject s=event.getJSONObject("stats");long ct=connectStartMs;String dur=(ct>0)?fmtDur(System.currentTimeMillis()-ct):"-";diagnostics="Koneksi: "+(ct>0?""+dur+" ·":"belum aktif")+"\nTX/RX: "+s.optLong("tx")+" / "+s.optLong("rx")+" B\nUDP TX/RX: "+s.optLong("udpTX")+" / "+s.optLong("udpRX")+" B\nQTYPE: "+cfg.qtype+" · Mode "+cfg.smux+" · KCP "+(cfg.performance?16384:256)+"\nUDP · IPv4 · Handshake: "+(s.optLong("sessionConfirmed")==1?"OK":"belum")+"\nDNS kirim/terima: "+s.optLong("dnsSent")+" / "+s.optLong("dnsReceived")+" · RCODE: "+s.optLong("lastRcode")+"\nPaket tunnel: "+s.optLong("dnsPayloads")+" · Respons VLESS: "+s.optLong("vlessResponses")+"\nDNS kompatibilitas: "+s.optLong("dnsFiltered")+" · IPv6 ditolak: "+s.optLong("ipv6Rejected")+"\nTCP aplikasi: "+s.optLong("tcp")+" · DNS HP: "+s.optLong("dnsOK")+" · Gagal: "+s.optLong("fail")+"\nUDP kirim/terima: "+s.optLong("udpSent")+" / "+s.optLong("udpReceived")+" · Flow aktif: "+s.optLong("udpActive")+"\nUDP gagal: "+s.optLong("udpFail")+" · Timeout: "+s.optLong("udpTimeout")+" · Dibuang: "+s.optLong("udpDrop");}
    else if(kind.equals("probe")){status=event.optBoolean("verifiedHTTPS")?"Core HTTPS berhasil · cek tes jalur VPN di bawah":"VPN uji aktif · tes core HTTPS belum berhasil";}
   }catch(Exception ignored){}}}catch(IOException ignored){}finally{ready.countDown();if(!cancelled)handler.post(()->requestStop("Inti DNS berhenti"));}},"dns-core-output");output.start();
   JSONObject j=new JSONObject();j.put("uuid",cfg.profile.uuid);j.put("domain",cfg.profile.domain);j.put("resolver","127.0.0.1:"+relay.port());j.put("qtype",cfg.qtype);j.put("smuxVersion",cfg.smux);j.put("performance",cfg.performance);j.put("listen","socks");j.put("password",password);
   try(OutputStream input=running.getOutputStream()){input.write((j.toString()+"\n").getBytes(StandardCharsets.UTF_8));}
   if(!ready.await(12,TimeUnit.SECONDS)||port[0]<1)throw new IOException("Inti DNS gagal dimulai");checkCancelled();
   File config=new File(getFilesDir(),"tunnel.yml");String yaml=TunnelConfig.create(port[0],password,cfg.performance);
   try(FileOutputStream out=new FileOutputStream(config)){out.write(yaml.getBytes(StandardCharsets.UTF_8));}
   Builder b=new Builder().setSession("DNS VLESS Lite · "+cfg.qtype).setMtu(1280).addAddress("198.18.0.1",30).addAddress("fd00:646e:7300::1",126).addRoute("0.0.0.0",0).addRoute("::",0).addDnsServer("198.18.0.2").setUnderlyingNetworks(new Network[]{network});b.setBlocking(false);if(Build.VERSION.SDK_INT>=29)b.setMetered(true);
   checkCancelled();tun=b.establish();if(tun==null)throw new IOException("Izin VPN belum diberikan");checkCancelled();adapter=new TProxyService();if(!adapter.TProxyStartService(config.getAbsolutePath(),tun.getFd()))throw new IOException("Adapter VPN gagal dimulai");Thread.sleep(150);if(!adapter.TProxyIsRunning())throw new IOException("Adapter VPN berhenti");checkCancelled();
   callback=new ConnectivityManager.NetworkCallback(){@Override public void onLost(Network lost){if(lost.equals(network))requestStop("Jaringan berubah. Sambungkan ulang.");}};
   connectivity.registerNetworkCallback(new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(),callback);
   pathDiagnostics=new PathDiagnostics(cfg.resolver);shownDiagnostics=pathDiagnostics;pathDiagnostics.start(port[0],password);
   DnsCheck.protector=socket->{try{protect(socket);}catch(Exception e){throw new RuntimeException(e);}};
   active=true;connectStartMs=System.currentTimeMillis();busy=false;refreshCpuLock();keepAlive=new KeepAliveWorker(new KeepAliveWorker.Listener(){public void update(String t){keepaliveStatus=t;}public void restart(){restartTunnel();}});keepAlive.start();if(status.startsWith("Menyiapkan"))status="VPN uji aktif · "+cfg.qtype+" · memeriksa HTTPS…";handler.post(this::monitor);
  }catch(Throwable e){String reason=cancelled?"Terputus":safe(e);cleanup();status=reason;handler.post(()->{stopForeground(true);stopSelf();});}});
 }
 private synchronized void refreshCpuLock(){
  if(cancelled||!active)return;
  try{long now=SystemClock.elapsedRealtime();if(cpuLock!=null&&cpuLock.isHeld()&&now-cpuRenewed<300000)return;
   if(cpuLock==null){PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);if(pm==null){cpuStatus="CPU keepalive: tidak tersedia";return;}cpuLock=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"DNSVLESSLite:VPNKeepAlive");cpuLock.setReferenceCounted(false);}
   if(cpuLock.isHeld())cpuLock.release();cpuLock.acquire(600000L);cpuRenewed=now;cpuStatus="CPU keepalive: aktif (selama VPN)";
  }catch(RuntimeException e){cpuStatus="CPU keepalive: gagal; periksa pengaturan baterai";}
 }
 private synchronized void restartTunnel(){
  if(!active||busy||cancelled||restarting)return;
  restarting=true;
  status="Memulai ulang tunnel…";
  cancelled=true;
  stopKeepAlive();closeTun();
  ResolverRelay r=relay;relay=null;if(r!=null)r.close();
  Process p=process;process=null;if(p!=null){p.destroy();try{if(!p.waitFor(1,TimeUnit.SECONDS))p.destroyForcibly();}catch(InterruptedException e){Thread.currentThread().interrupt();}}
  if(adapter!=null){adapter.TProxyStopService();adapter=null;}
  if(callback!=null){try{connectivity.unregisterNetworkCallback(callback);}catch(Exception ignored){}callback=null;}
  new File(getFilesDir(),"tunnel.yml").delete();
  active=false;busy=false;connectStartMs=0;
  cancelled=false;busy=true;status="Menyiapkan VPN uji…";diagnostics="Memulai inti DNS/VLESS…";keepaliveStatus="Keepalive DNS: menunggu VPN aktif";cpuStatus="CPU keepalive: menunggu VPN aktif";
  restarting=false;
  startTunnel();
 }
 private synchronized void stopKeepAlive(){KeepAliveWorker k=keepAlive;keepAlive=null;if(k!=null)k.close();DnsCheck.protector=null;keepaliveStatus="Keepalive DNS: nonaktif";if(cpuLock!=null){try{if(cpuLock.isHeld())cpuLock.release();}catch(RuntimeException ignored){}cpuLock=null;}cpuStatus="CPU keepalive: nonaktif";}
 private void checkCancelled()throws IOException{if(cancelled)throw new IOException("Dibatalkan");}
 private static String safe(Throwable e){if(e instanceof IOException){String m=e.getMessage();if(m!=null&&(m.startsWith("Izin VPN")||m.startsWith("Inti DNS")||m.startsWith("Adapter VPN")||m.startsWith("Matikan VPN")||m.startsWith("Proteksi soket")))return m;}return "Gagal memulai VPN. Periksa profil, resolver, dan izin VPN.";}
 private void foreground(){NotificationManager m=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);m.createNotificationChannel(new NotificationChannel("vpn","VPN uji",NotificationManager.IMPORTANCE_LOW));PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,TunnelService.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);Notification n=new Notification.Builder(this,"vpn").setSmallIcon(R.drawable.ic_vpn_status).setContentTitle("DNS VLESS Lite").setContentText("DNS UDP · Ping seperlunya").setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null,"Putuskan",stop).build()).build();if(Build.VERSION.SDK_INT>=34)startForeground(1,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED);else startForeground(1,n);}
 private void monitor(){if(!active||restarting)return;refreshCpuLock();try{long[] s=adapter==null?null:adapter.TProxyGetStats();if(s!=null&&s.length==4){adapterStats="\nTUN paket TX/RX: "+s[0]+" / "+s[2]+" · byte: "+s[1]+" / "+s[3];KeepAliveWorker k=keepAlive;if(k!=null)k.traffic(s[3]);}}catch(Exception ignored){}Process p=process;if(p==null||!p.isAlive()||adapter==null||!adapter.TProxyIsRunning()){requestStop("Inti VPN berhenti");return;}handler.postDelayed(this::monitor,2000);}
 private void closeTun(){ParcelFileDescriptor fd=tun;tun=null;if(fd!=null)try{fd.close();}catch(IOException ignored){}}
  private static String fmtDur(long ms){long s=ms/1000;long h=s/3600;long m=(s%3600)/60;long sec=s%60;if(h>0)return h+"j "+m+"m "+sec+"d";if(m>0)return m+"m "+sec+"d";return sec+"d";}
 private synchronized void requestStop(String reason){if(cancelled&&!active&&!busy)return;cancelled=true;active=false;busy=true;status="Memutuskan…";stopKeepAlive();closeTun();ResolverRelay r=relay;if(r!=null)r.close();Process p=process;if(p!=null)p.destroy();handler.removeCallbacksAndMessages(null);if(!worker.isShutdown())worker.execute(()->{cleanup();status=reason;handler.post(()->{stopForeground(true);stopSelf();});});}
 private void cleanup(){cancelled=true;stopKeepAlive();PathDiagnostics checker=pathDiagnostics;pathDiagnostics=null;if(checker!=null)checker.close();closeTun();ResolverRelay r=relay;relay=null;if(r!=null)r.close();Process p=process;process=null;if(p!=null){p.destroy();try{if(!p.waitFor(1,TimeUnit.SECONDS))p.destroyForcibly();}catch(InterruptedException e){p.destroyForcibly();Thread.currentThread().interrupt();}}if(adapter!=null){adapter.TProxyStopService();adapter=null;}if(callback!=null){try{connectivity.unregisterNetworkCallback(callback);}catch(Exception ignored){}callback=null;}new File(getFilesDir(),"tunnel.yml").delete();active=false;busy=false;connectStartMs=0;}
 @Override public void onRevoke(){requestStop("Izin VPN dicabut");super.onRevoke();}
 @Override public void onDestroy(){cancelled=true;stopKeepAlive();closeTun();Process p=process;if(p!=null)p.destroy();handler.removeCallbacksAndMessages(null);if(!worker.isShutdown()){worker.execute(this::cleanup);worker.shutdown();}super.onDestroy();}
}
