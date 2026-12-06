package id.dns.vlesslite;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.net.SocketTimeoutException;

public final class KeepAliveWorkerTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  AtomicInteger calls=new AtomicInteger(),closed=new AtomicInteger();CountDownLatch results=new CountDownLatch(3);List<String> lines=Collections.synchronizedList(new ArrayList<>());
  KeepAliveWorker.Probe fake=new KeepAliveWorker.Probe(){public KeepAliveWorker.Result run()throws Exception{int n=calls.incrementAndGet();if(n==2)throw new SocketTimeoutException("private message must not appear");return new KeepAliveWorker.Result(45,n==3?403:200);}public void close(){closed.incrementAndGet();}};
  KeepAliveWorker worker=new KeepAliveWorker(fake,s->{lines.add(s);if(!s.contains("menunggu"))results.countDown();},0,20);
  worker.start();worker.start();check(results.await(3,TimeUnit.SECONDS));worker.close();worker.close();int stoppedCalls=calls.get(),stoppedLines=lines.size();Thread.sleep(100);check(calls.get()==stoppedCalls);check(lines.size()==stoppedLines);check(closed.get()==1);
  check(lines.stream().anyMatch(s->s.contains("HTTP 200 (TLS valid)")&&s.contains("45 ms")));check(lines.stream().anyMatch(s->s.contains("timeout")));check(lines.stream().anyMatch(s->s.contains("HTTP 403")));check(lines.stream().noneMatch(s->s.contains("private message")));
  check(DiagnosticTone.line("Keepalive HTTPS: HTTP 200 (TLS valid) · 45 ms · berhasil 1 / gagal 0")==DiagnosticTone.OK);
  check(DiagnosticTone.line("Keepalive HTTPS: timeout · berhasil 1 / gagal 1")==DiagnosticTone.ERROR);
  check(DiagnosticTone.line("Keepalive HTTPS: nonaktif")==DiagnosticTone.IDLE);
  check(DiagnosticTone.group("Keepalive HTTPS: HTTP 200 (TLS valid)\nCPU keepalive: aktif",0).startsWith("Keepalive"));
  AtomicInteger beforeCalls=new AtomicInteger();KeepAliveWorker before=new KeepAliveWorker(new KeepAliveWorker.Probe(){public KeepAliveWorker.Result run(){beforeCalls.incrementAndGet();return new KeepAliveWorker.Result(1,200);}public void close(){}},s->{},0,10);before.close();before.start();Thread.sleep(40);check(beforeCalls.get()==0);
  System.out.println("PASS: recurring keepalive, duplicate-start prevention, timeout continuation, HTTP status/latency labels, safe error text, close/stop idempotence, no callbacks after close, close-before-start, UI severity/grouping. HTTPS network and Android wake lock are not device-tested.");
 }
}
