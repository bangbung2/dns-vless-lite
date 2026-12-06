package id.dns.vlesslite;
import java.util.Locale;
import java.util.regex.*;
/** UI-only interpretation of safe diagnostic text, not a connectivity decision. */
final class DiagnosticTone {
 static final int INFO=0,OK=1,WAIT=2,WARN=3,ERROR=4,IDLE=5;
 static final String[] LABELS={"INFO","OK","TUNGGU","PERINGATAN","GAGAL","NONAKTIF"};
 private static final Pattern RCODE=Pattern.compile("\\brcode\\s*:?\\s*(\\d+)");
 private static final Pattern HTTP=Pattern.compile("\\bhttp\\s+(\\d{3})");
 private static final Pattern COUNT=Pattern.compile("(?:\\bgagal|\\bfail|\\btimeout|\\bdibuang|\\bdrop)\\s*:\\s*(\\d+)");
 static int line(String value){
  String s=value.toLowerCase(Locale.ROOT).trim();
  if(s.isEmpty())return INFO;
  if(s.contains("belum diuji")||s.contains("belum berhasil"))return WARN;
  if(s.contains("menunggu")||s.contains("memeriksa")||s.contains("memulai")||s.contains("menyiapkan")||s.contains("handshake: belum"))return WAIT;
  Matcher r=RCODE.matcher(s);if(r.find()){
   if(!zero(r.group(1)))return ERROR;
   if(s.matches(".*jawaban\\s+0(?:\\D.*)?"))return WARN;
   return OK;
  }
  Matcher h=HTTP.matcher(s);if(h.find()){
   int code=Integer.parseInt(h.group(1));return code>=200&&code<400&&s.contains("tls valid")?OK:WARN;
  }
  Matcher counts=COUNT.matcher(s);boolean counters=false;
  while(counts.find()){counters=true;if(!zero(counts.group(1)))return WARN;}
  if(counters)return INFO;
  if(s.contains("gagal")||s.contains("timeout")||s.contains("ditolak/gagal")||s.contains("tidak valid")||s.contains("berhenti")||s.contains("dicabut")||s.contains("koneksi ditutup"))return ERROR;
  if(s.contains("handshake: ok"))return OK;
  if(s.endsWith(": nonaktif"))return IDLE;
  if(s.equals("terputus")||s.contains("belum ada trafik")||s.contains("resolver aktif: belum ada"))return IDLE;
  return INFO;
 }
 static boolean zero(String n){for(int i=0;i<n.length();i++)if(n.charAt(i)!='0')return false;return true;}
 static int status(String value,boolean active,boolean busy){
  if(busy)return WAIT;
  String s=value.toLowerCase(Locale.ROOT);
  if(!active){if(s.contains("gagal")||s.contains("berhenti")||s.contains("dicabut"))return ERROR;if(s.contains("jaringan berubah")||s.contains("matikan vpn"))return WARN;return IDLE;}
  if(s.contains("belum berhasil")||s.contains("gagal"))return WARN;
  return INFO; // Active VPN/core probe alone does not prove whole-phone internet.
 }
 static String group(String all,int group){
  StringBuilder b=new StringBuilder();for(String line:all.split("\\n")){
   boolean path=line.startsWith("Resolver aktif:")||line.startsWith("Tes ")||line.startsWith("Keepalive HTTPS:");
   boolean adapter=line.startsWith("Adaptor:")||line.startsWith("TUN ");
   boolean traffic=line.startsWith("TX/RX:")||line.startsWith("UDP TX/RX:")||line.contains("Handshake:")||line.startsWith("DNS kirim/terima:");
   if((group==0&&path)||(group==1&&traffic)||(group==2&&!path)){if(b.length()>0)b.append('\n');b.append(line);}
  }return b.length()==0?(group==0?"Menunggu pemeriksaan jalur":group==1?"Belum ada trafik":"Belum ada diagnostik"):b.toString();
 }
}
