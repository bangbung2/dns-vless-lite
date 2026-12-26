package id.dns.vlesslite;
import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;
/** Independently implemented import model; no reference-app code or binaries. */
public final class DnsProfile {
 public final String uuid,host,domain,resolver,qtype,transport,utls;public final int port;
 public static final Map<String,Integer> QUERY_TYPES;
 static {
  LinkedHashMap<String,Integer> m=new LinkedHashMap<>();
  String[] names={
   "A", "NS", "MD", "MF", "CNAME", "SOA", "MB", "MG", "MR", "NULL", "WKS", "PTR", "HINFO",
   "MINFO", "MX", "TXT", "RP", "AFSDB", "X25", "ISDN", "RT", "NSAP", "NSAP-PTR", "SIG", "KEY",
   "PX", "GPOS", "AAAA", "LOC", "NXT", "EID", "NIMLOC", "SRV", "ATMA", "NAPTR", "KX", "CERT",
   "A6", "DNAME", "SINK", "OPT", "APL", "DS", "SSHFP", "IPSECKEY", "RRSIG", "NSEC", "DNSKEY",
   "DHCID", "NSEC3", "NSEC3PARAM", "TLSA", "SMIMEA", "HIP", "NINFO", "RKEY", "TALINK", "CDS",
   "CDNSKEY", "OPENPGPKEY", "CSYNC", "ZONEMD", "SVCB", "HTTPS", "DSYNC", "HHIT", "BRID",
   "UNECE", "ISO", "SPF", "UINFO", "UID", "GID", "UNSPEC", "NID", "L32", "L64", "LP", "EUI48",
   "EUI64", "TKEY", "TSIG", "IXFR", "AXFR", "MAILB", "MAILA", "ANY", "URI", "CAA", "AVC", "DOA",
   "AMTRELAY", "RESINFO", "WALLET", "CLA", "IPN", "TA", "DLV"
  };
  int[] codes={
   1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25,
   26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 45, 46, 47, 48,
   49, 50, 51, 52, 53, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 68, 69, 70, 99, 100,
   101, 102, 103, 104, 105, 106, 107, 108, 109, 249, 250, 251, 252, 253, 254, 255, 256, 257,
   258, 259, 260, 261, 262, 263, 264, 32768, 32769
  };
  for(int i=0;i<names.length;i++)m.put(names[i],codes[i]);QUERY_TYPES=Collections.unmodifiableMap(m);
 }
 private DnsProfile(String id,String h,int p,String d,String dns,String q,String t,String u){uuid=id;host=h;port=p;domain=d;resolver=dns;qtype=q;transport=t;utls=u;}
 private static String decode(String s){try{return URLDecoder.decode(s,StandardCharsets.UTF_8.name());}catch(Exception e){throw new IllegalArgumentException("Encoding profil tidak valid");}}
 private static String hostname(String s){
  if(s==null||s.isEmpty())throw new IllegalArgumentException("Hostname kosong");
  String h=IDN.toASCII(s,IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
  if(h.endsWith("."))h=h.substring(0,h.length()-1);
  if(h.length()>253||h.isEmpty())throw new IllegalArgumentException("Hostname tidak valid");
  for(String label:h.split("\\.",-1))if(label.isEmpty()||label.length()>63)throw new IllegalArgumentException("Label DNS tidak valid");return h;
 }
 public static DnsProfile parse(String raw){
  try{
   URI u=new URI(raw.trim());if(!"dnstt".equalsIgnoreCase(u.getScheme()))throw new IllegalArgumentException("Bukan profil dnstt");
   if(u.getPath()!=null&&!u.getPath().isEmpty()&&!u.getPath().equals("/"))throw new IllegalArgumentException("Path tidak didukung");
   String id=u.getRawUserInfo()==null?"":decode(u.getRawUserInfo());
   if(!id.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))throw new IllegalArgumentException("ID VLESS harus UUID");
   UUID.fromString(id);String host=hostname(u.getHost());int port=u.getPort()<0?53:u.getPort();if(port<1||port>65535)throw new IllegalArgumentException("Port tidak valid");
   Map<String,String> params=new LinkedHashMap<>();String query=u.getRawQuery();if(query!=null&&!query.isEmpty())for(String pair:query.split("&",-1)){
    String[] kv=pair.split("=",2);String k=decode(kv[0]).toLowerCase(Locale.ROOT),v=kv.length==2?decode(kv[1]):"";
    if(!Arrays.asList("protocol","domain","dns","qtype","transport","utls").contains(k))throw new IllegalArgumentException("Parameter belum didukung: "+k);
    if(params.put(k,v)!=null)throw new IllegalArgumentException("Parameter ganda: "+k);
   }
   if(!"vless".equalsIgnoreCase(params.getOrDefault("protocol","vless")))throw new IllegalArgumentException("Hanya VLESS didukung");
   String domain=hostname(params.get("domain")),dns=params.getOrDefault("dns","1.1.1.1:53");
   String transport=params.getOrDefault("transport","udp").toLowerCase(Locale.ROOT);
   // This first model admits only the observed UDP transport, not speculative modes.
   if(!transport.equals("udp"))throw new IllegalArgumentException("Transport ini belum divalidasi");
   String dnsHost,dnsPortText;
   int brace=dns.indexOf(']');
   if(brace>=0){if(!dns.startsWith("["))throw new IllegalArgumentException("Format resolver tidak valid");
    dnsHost=dns.substring(1,brace);int pc=dns.indexOf(':',brace);if(pc<0)throw new IllegalArgumentException("Format resolver [IPv6]:port tidak lengkap");
    dnsPortText=dns.substring(pc+1);}
   else{int colon=dns.lastIndexOf(':');if(colon<1||dns.indexOf(':')!=colon)throw new IllegalArgumentException("Resolver harus host:port IPv4/domain atau [IPv6]:port");
    dnsHost=dns.substring(0,colon);dnsPortText=dns.substring(colon+1);}
   if(dnsHost.indexOf(':')>=0){try{if(!(android.net.InetAddresses.parseNumericAddress(dnsHost) instanceof Inet6Address))throw new IllegalArgumentException("Resolver IPv6 tidak valid");}catch(IllegalArgumentException e){throw e;}catch(Exception e){throw new IllegalArgumentException("Resolver IPv6 tidak valid");}}
   else hostname(dnsHost);
   int dnsPort;try{dnsPort=Integer.parseInt(dnsPortText);}catch(Exception e){throw new IllegalArgumentException("Port resolver tidak valid");}
   if(dnsPort<1||dnsPort>65535)throw new IllegalArgumentException("Port resolver tidak valid");
   String q=params.getOrDefault("qtype","NULL").toUpperCase(Locale.ROOT);if(!QUERY_TYPES.containsKey(q))throw new IllegalArgumentException("QTYPE tidak dikenal");
   String utls=params.getOrDefault("utls","none");if(!utls.equalsIgnoreCase("none"))throw new IllegalArgumentException("uTLS tidak dipakai pada model UDP awal");
   return new DnsProfile(id.toLowerCase(Locale.ROOT),host,port,domain,dns,q,transport,"none");
  }catch(IllegalArgumentException e){throw e;}catch(Exception e){throw new IllegalArgumentException("Format profil tidak valid");}
 }
 public int queryTypeCode(){return QUERY_TYPES.get(qtype);}
 public DnsProfile withQueryType(String type){String q=type.toUpperCase(Locale.ROOT);if(!QUERY_TYPES.containsKey(q))throw new IllegalArgumentException("QTYPE tidak dikenal");return new DnsProfile(uuid,host,port,domain,resolver,q,transport,utls);}
 @Override public String toString(){return "DnsProfile{protocol=VLESS,transport="+transport+",qtype="+qtype+",credentials=hidden}";}
 /** Strip markdown link syntax [text](url) -> text, for Xray JSON fields. */
 static String stripMd(String s){if(s==null||s.isEmpty())return s;return s.replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)","$1").trim();}
 /** Parse a Xray JSON config and build the dnstt:// link from the vless+dnstt outbound. */
 public static String linkFromXrayJson(String raw){
  try{
   org.json.JSONObject cfg=new org.json.JSONObject(raw);
   org.json.JSONArray outs=cfg.optJSONArray("outbounds");if(outs==null||outs.length()==0)throw new IllegalArgumentException("Tidak ada outbound");
   org.json.JSONObject ob=null;for(int i=0;i<outs.length();i++){org.json.JSONObject o=outs.getJSONObject(i);if("vless".equalsIgnoreCase(o.optString("protocol",""))){ob=o;break;}}if(ob==null)ob=outs.getJSONObject(0);
   org.json.JSONArray vnext=ob.optJSONObject("settings").optJSONArray("vnext");if(vnext==null||vnext.length()==0)throw new IllegalArgumentException("Tidak ada vnext");
   org.json.JSONObject srv=vnext.getJSONObject(0);
   String addr=stripMd(srv.optString("address",""));int port=srv.optInt("port",53);
   String uid=srv.optJSONArray("users").getJSONObject(0).optString("id","");
   if(!uid.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))throw new IllegalArgumentException("ID VLESS harus UUID");
   org.json.JSONObject st=ob.optJSONObject("streamSettings");if(st==null)throw new IllegalArgumentException("Tidak ada streamSettings");
   if(!"dnstt".equalsIgnoreCase(st.optString("network","")))throw new IllegalArgumentException("Transport harus dnstt");
   org.json.JSONObject dt=st.optJSONObject("dnsttSettings");if(dt==null)throw new IllegalArgumentException("Tidak ada dnsttSettings");
   String domain=stripMd(dt.optString("domain",""));String server=dt.optString("server","1.1.1.1:53");
   String qtype=dt.optString("qtype","NULL").toUpperCase(Locale.ROOT);String transport=dt.optString("transport","udp").toLowerCase(Locale.ROOT);String utls=dt.optString("utls","none");
   if(!QUERY_TYPES.containsKey(qtype))throw new IllegalArgumentException("QTYPE tidak dikenal: "+qtype);
   if(!"udp".equals(transport))throw new IllegalArgumentException("Transport ini belum divalidasi");
   String frag=stripMd(ob.optString("tag","")).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+","-").replaceAll("^-+|-+$","");if(frag.length()>32)frag=frag.substring(0,32);if(frag.isEmpty())frag="DNSTT";
   StringBuilder b=new StringBuilder();b.append("dnstt://").append(uid).append("@").append(addr).append(":").append(port)
    .append("?protocol=vless&domain=").append(java.net.URLEncoder.encode(domain,"UTF-8"))
    .append("&dns=").append(java.net.URLEncoder.encode(server,"UTF-8"))
    .append("&qtype=").append(qtype).append("&transport=").append(transport).append("&utls=").append(utls).append("#").append(frag);
   return b.toString();
  }catch(IllegalArgumentException e){throw e;}catch(Exception e){throw new IllegalArgumentException("Format JSON Xray tidak valid: "+(e.getMessage()==null?"periksa tempelan":e.getMessage()));}
 }
}
