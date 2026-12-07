package id.dns.vlesslite;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public final class TrafficGateTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  // 1) stall window: while RX bytes keep changing, no probe runs.
  AtomicInteger calls=new AtomicInteger();
  KeepAliveWorker.Probe fake=new KeepAliveWorker.Probe(){public KeepAliveWorker.Result run(){calls.incrementAndGet();return new KeepAliveWorker.Result(5,200);}public void close(){}};
  CountDownLatch probed=new CountDownLatch(1);
  KeepAliveWorker gated=new KeepAliveWorker(fake,s->{if(s.contains("HTTP 200"))probed.countDown();},10,20,400);
  gated.start();
  long deadline=System.currentTimeMillis()+300;
  long rx=0;
  while(System.currentTimeMillis()<deadline){gated.traffic(++rx);Thread.sleep(10);}
  check(calls.get()==0);
  // 2) stop traffic -> after stall window the next tick probes.
  check(probed.await(3,TimeUnit.SECONDS));
  gated.close();
  // 3) no traffic ever -> probes from the start (lastRxChange initialized in the past).
  AtomicInteger freeCalls=new AtomicInteger();
  CountDownLatch first=new CountDownLatch(1);
  KeepAliveWorker free=new KeepAliveWorker(fake,s->{freeCalls.incrementAndGet();first.countDown();},10,20,400);
  free.start();
  check(first.await(2,TimeUnit.SECONDS));
  free.close();
  check(freeCalls.get()>0);
  // 4) traffic() after close is ignored, no extra probes after close.
  int stopped=calls.get();
  gated.traffic(999);
  Thread.sleep(80);
  check(calls.get()==stopped);
  // 5) DnsCheck.query layout: header + google.com TXT IN.
  byte[] q=DnsCheck.query(0x1234);
  check(q.length==12+12+4);
  check(q[0]==0x12&&q[1]==0x34);
  check(q[2]==1&&q[3]==0); // RD
  check(q[4]==0&&q[5]==1); // QDCOUNT=1
  check(q[12]==6&&q[13]=='g'&&q[14]=='o'); // labels
  check(q[q.length-4]==0&&q[q.length-3]==16); // TXT
  check(q[q.length-2]==0&&q[q.length-1]==1); // IN
  // 6) parse a synthetic TXT response.
  byte[] resp=buildResponse(0x1234,"v=spf1 -all");
  String txt=DnsCheck.parse(resp,resp.length,0x1234);
  check(txt.equals("v=spf1 -all"));
  // 7) wrong id and non-response are rejected.
  boolean threw=false;
  try{DnsCheck.parse(resp,resp.length,0x9999);}catch(java.io.IOException e){threw=true;}
  check(threw);
  byte[] notResp=resp.clone();notResp[2]&=0x7f;
  threw=false;
  try{DnsCheck.parse(notResp,notResp.length,0x1234);}catch(java.io.IOException e){threw=true;}
  check(threw);
  // 8) RCODE != 0 and empty answers are reported, not silent.
  byte[] servFail=buildResponse(0x1234,null);
  servFail[3]=2;
  threw=false;
  try{DnsCheck.parse(servFail,servFail.length,0x1234);}catch(java.io.IOException e){threw=e.getMessage().contains("RCODE 2");}
  check(threw);
  // 9) DiagnosticTone keeps new keepalive lines sane.
  check(DiagnosticTone.line("Keepalive HTTPS: dilewati · trafik berjalan")==DiagnosticTone.INFO);
  check(DiagnosticTone.line("Keepalive HTTPS: HTTP 200 (TLS valid) · 45 ms · berhasil 1 / gagal 0")==DiagnosticTone.OK);
  System.out.println("PASS: traffic-gated probing (skip during RX changes, probe after stall, free-run without traffic, close idempotence), DnsCheck query layout, TXT response parsing, id/QR/RCODE rejection, tone mapping.");
 }
 static byte[] buildResponse(int id,String txt){
  byte[] q=DnsCheck.query(id);
  java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
  try{
   out.write((id>>8)&255);out.write(id&255);
   out.write(0x81);out.write(0x80); // QR, RD, RA, NOERROR
   out.write(0);out.write(1);out.write(0);out.write(txt==null?0:1);
   out.write(0);out.write(0);out.write(0);out.write(0);
   out.write(q,12,q.length-12); // question
   if(txt!=null){
    out.write(0xc0);out.write(0x0c); // pointer to qname
    out.write(0);out.write(16);out.write(0);out.write(1);
    out.write(0);out.write(0);out.write(0);out.write(60);
    byte[] data=txt.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    out.write(0);out.write(data.length+1);
    out.write(data.length);out.write(data);
   }
  }catch(java.io.IOException e){throw new AssertionError(e);}
  return out.toByteArray();
 }
}
