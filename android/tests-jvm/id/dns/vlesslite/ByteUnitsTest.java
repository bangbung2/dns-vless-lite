package id.dns.vlesslite;
public final class ByteUnitsTest {
 static void eq(String got,String want){if(!got.equals(want))throw new AssertionError(got+" != "+want);}
 public static void main(String[] args){
  eq(ByteUnits.format(0),"0 B");eq(ByteUnits.format(1),"1 B");eq(ByteUnits.format(1023),"1023 B");eq(ByteUnits.format(1024),"1 KB");eq(ByteUnits.format(1536),"1.5 KB");eq(ByteUnits.format(1048576),"1 MB");eq(ByteUnits.format(1572864),"1.5 MB");
  eq(ByteUnits.format(1073741824L),"1 GB");eq(ByteUnits.format(1099511627776L),"1 TB");eq(ByteUnits.format(1125899906842624L),"1 PB");eq(ByteUnits.format(1152921504606846976L),"1 EB");eq(ByteUnits.format(Long.MAX_VALUE),"8 EB");
  eq(ByteUnits.format(1048575),"1 MB");eq(ByteUnits.format(-1),"-1 B");
  String input="TX/RX: 1536 / 1048576 B\nUDP TX/RX: 0 / 1073741824 B\nTUN paket TX/RX: 1000 / 2000 · byte: 1024 / 1572864\nUDP kirim/terima: 1024 / 2000 · Flow aktif: 3\nQTYPE: SPF · Mode 2 · KCP 512";
  String want="TX/RX: 1.5 KB / 1 MB\nUDP TX/RX: 0 B / 1 GB\nTUN paket TX/RX: 1000 / 2000 · data: 1 KB / 1.5 MB\nUDP kirim/terima: 1024 / 2000 · Flow aktif: 3\nQTYPE: SPF · Mode 2 · KCP 512";
  eq(ByteUnits.readable(input),want);eq(ByteUnits.readable(want),want);
  eq(ByteUnits.readable("TX/RX: 99999999999999999999999 / 1 B"),"TX/RX: 99999999999999999999999 / 1 B");
  String copy=ByteUnits.forCopy(input);if(!copy.startsWith(want)||!copy.contains("byte: 1024 / 1572864")||!copy.contains("TX/RX: 1536 / 1048576 B"))throw new AssertionError();
  eq(ByteUnits.forCopy("Belum ada trafik"),"Belum ada trafik");
  System.out.println("PASS: B through EB, boundaries, decimal rounding and unit carry, Long.MAX_VALUE, independent TX/RX scaling, TUN bytes, packet counter preservation, idempotence, overflow-safe text and raw-copy appendix.");
 }
}
