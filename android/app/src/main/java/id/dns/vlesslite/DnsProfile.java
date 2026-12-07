package id.dns.vlesslite;
import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;
/** Independently implemented import model; no reference-app code or binaries. */
public final class DnsProfile {
 public final String uuid,host,domain,resolver,qtype,transport,utls;public final int port;
 public static final Map<String,Integer> QUERY_TYPES;
 static {
  LinkedHashMap<String,Integer> m=new LinkedHashMap<>();
  String[] names={"A","NS","MD","MF","CNAME","SOA","MB","MG","MR","NULL","WKS","PTR","HINFO","MINFO","MX","TXT","RP","AFSDB","RT","PX","AAAA","SRV","NAPTR","KX","CERT","DNAME","DS","SSHFP","IPSECKEY","RRSIG","NSEC","DNSKEY","DHCID","TLSA","SMIMEA","HIP","CDS","CDNSKEY","OPENPGPKEY","SPF","URI","CAA"};
  int[] codes={1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,21,26,28,33,35,36,37,39,43,44,45,46,47,48,49,52,53,55,59,60,61,99,256,257};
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
}
