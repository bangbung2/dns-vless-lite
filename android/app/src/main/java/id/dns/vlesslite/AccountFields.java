package id.dns.vlesslite;
import java.net.*;

/** Independent manual account form conversion. No account is bundled. */
final class AccountFields {
 static final class Invalid extends IllegalArgumentException {
  final String field;
  Invalid(String f,String message){super(message);field=f;}
 }
 static int port(String value,String field){
  String raw=value==null?"":value.trim();
  if(raw.isEmpty())return 53;
  if(!raw.matches("[0-9]{1,5}"))throw new Invalid(field,"Port harus angka 1–65535");
  int n=Integer.parseInt(raw);if(n<1||n>65535)throw new Invalid(field,"Port harus angka 1–65535");return n;
 }
 static String host(String input,String field){
  String s=input==null?"":input.trim();
  if(s.isEmpty())throw new Invalid(field,"Kolom ini wajib diisi");
  if(s.contains(":")||s.contains("/")||s.contains("@")||s.contains("?"))throw new Invalid(field,"Isi alamat saja, tanpa https:// atau port");
  try{
   String h=IDN.toASCII(s,IDN.USE_STD3_ASCII_RULES).toLowerCase(java.util.Locale.ROOT);
   if(h.endsWith("."))h=h.substring(0,h.length()-1);
   if(h.length()>253||h.isEmpty())throw new Exception();
   for(String label:h.split("\\.",-1))if(label.isEmpty()||label.length()>63)throw new Exception();
   return h;
  }catch(Exception e){throw new Invalid(field,"Alamat domain atau IPv4 tidak valid");}
 }
 static String dnsHost(String input,String field){
  String s=input==null?"":input.trim();
  if(s.isEmpty())throw new Invalid(field,"Kolom ini wajib diisi");
  if(s.startsWith("[")&&s.endsWith("]"))s=s.substring(1,s.length()-1);
  if(s.indexOf(':')>=0){try{if(!(android.net.InetAddresses.parseNumericAddress(s) instanceof java.net.Inet6Address))throw new Invalid(field,"Alamat IPv6 tidak valid");}catch(Invalid e){throw e;}catch(Exception e){throw new Invalid(field,"Alamat IPv6 tidak valid");}}
  else return host(s,field);
  return s;
 }
 static String resolver(String hostText,String portText,String hostField,String portField){
  String raw=hostText==null?"":hostText.trim();
  if(raw.startsWith("https://")){try{new java.net.URI(raw);return raw;}catch(Exception e){throw new Invalid(hostField,"URL DoH tidak valid (contoh https://1.1.1.1/dns-query)");}}
  String dh=dnsHost(raw,hostField);
  int p=port(portText,portField);
  return dh.indexOf(':')>=0?"["+dh+"]:"+p:dh+":"+p;
 }
 static Settings create(String uuid,String server,String serverPort,String domain,String dns,String dnsPort,String qtype,int mode,boolean performance){
  String id=uuid==null?"":uuid.trim();
  if(!id.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))throw new Invalid("uuid","Isi UUID VLESS lengkap");
  String h=host(server,"server"),zone=host(domain,"domain"),resolver=resolver(dns,dnsPort,"dns","dnsPort");
  int p=port(serverPort,"serverPort");
  try{
   String uri="dnstt://"+id+"@"+h+":"+p+"?protocol=vless&domain="+URLEncoder.encode(zone,"UTF-8")+"&dns="+URLEncoder.encode(resolver,"UTF-8")+"&qtype="+qtype+"&transport=udp&utls=none";
   return new Settings(uri,qtype,resolver,mode,performance);
  }catch(Invalid e){throw e;}catch(Exception e){throw new IllegalArgumentException("Periksa pengaturan akun");}
 }
 static String suggestedName(String raw){
  try{String fragment=new URI(Settings.normalize(raw)).getRawFragment();if(fragment==null)return "";String n=URLDecoder.decode(fragment.replace("+","%2B"),"UTF-8").trim();return n.length()>48?n.substring(0,48):n;}catch(Exception e){return "";}
 }
}
