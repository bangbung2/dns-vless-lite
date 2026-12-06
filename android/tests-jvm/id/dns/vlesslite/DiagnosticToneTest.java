package id.dns.vlesslite;
public final class DiagnosticToneTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static void tone(String s,int want){int got=DiagnosticTone.line(s);if(got!=want)throw new AssertionError(s+" -> "+got+", expected "+want);}
 public static void main(String[] args){
  tone("Tes core SOCKS: HTTP 200 (TLS valid)",DiagnosticTone.OK);
  tone("Tes HTTPS via VPN: HTTP 302 (TLS valid)",DiagnosticTone.OK);
  tone("Tes HTTPS via VPN: HTTP 403 (TLS valid)",DiagnosticTone.WARN);
  tone("Tes HTTPS via VPN: HTTP 500 (TLS valid)",DiagnosticTone.WARN);
  tone("HTTP 200",DiagnosticTone.WARN);
  tone("Tes DNS via VPN: RCODE 0, jawaban 2",DiagnosticTone.OK);
  tone("Tes DNS via VPN: RCODE 0, jawaban 0",DiagnosticTone.WARN);
  tone("DNS kirim/terima: 99 / 98 · RCODE: 3",DiagnosticTone.ERROR);
  tone("DNS kirim/terima: 99 / 98 · RCODE: 0",DiagnosticTone.OK);
  tone("UDP gagal: 0 · Timeout: 0 · Dibuang: 0",DiagnosticTone.INFO);
  tone("UDP gagal: 0 · Timeout: 1 · Dibuang: 0",DiagnosticTone.WARN);
  tone("TCP aplikasi: 20 · DNS HP: 2 · Gagal: 1",DiagnosticTone.WARN);
  tone("TCP aplikasi: 20 · DNS HP: 2 · Gagal: 0",DiagnosticTone.INFO);
  tone("DNS kompatibilitas: 10 · IPv6 ditolak: 90",DiagnosticTone.INFO);
  tone("Adaptor: paket biasa, offload OFF",DiagnosticTone.INFO);
  tone("UDP · IPv4 · Handshake: OK",DiagnosticTone.OK);
  tone("UDP · IPv4 · Handshake: belum",DiagnosticTone.WAIT);
  tone("Tes DNS via VPN: memeriksa",DiagnosticTone.WAIT);
  tone("Tes DNS via VPN: menunggu",DiagnosticTone.WAIT);
  tone("Tes HTTPS via VPN: belum diuji: DNS A gagal",DiagnosticTone.WARN);
  tone("Tes core SOCKS: TLS handshake: timeout",DiagnosticTone.ERROR);
  tone("Tes core SOCKS: TLS handshake gagal",DiagnosticTone.ERROR);
  tone("Inti DNS berhenti",DiagnosticTone.ERROR);
  tone("Belum ada trafik",DiagnosticTone.IDLE);
  check(DiagnosticTone.status("Core HTTPS berhasil",true,false)==DiagnosticTone.INFO);
  check(DiagnosticTone.status("Inti DNS berhenti",false,false)==DiagnosticTone.ERROR);
  check(DiagnosticTone.status("Terputus",false,false)==DiagnosticTone.IDLE);
  check(DiagnosticTone.status("Menyiapkan",false,true)==DiagnosticTone.WAIT);
  String text="TX/RX: 1 / 2 B\nResolver aktif: 1.1.1.1:53\nTes DNS via VPN: RCODE 0, jawaban 2\nAdaptor: paket biasa, offload OFF\nTUN paket TX/RX: 1 / 2";
  check(DiagnosticTone.group(text,0).contains("Tes DNS"));check(!DiagnosticTone.group(text,0).contains("TUN paket"));
  check(DiagnosticTone.group(text,1).equals("TX/RX: 1 / 2 B"));check(!DiagnosticTone.group(text,2).contains("Resolver aktif"));
  check(DiagnosticTone.group("",0).contains("Menunggu"));
  System.out.println("PASS: diagnostic severity, HTTP/RCODE, pending states, historical nonzero counters, zero-counter neutrality, IPv6/offload neutrality, active-VPN-not-success, grouped views.");
 }
}
