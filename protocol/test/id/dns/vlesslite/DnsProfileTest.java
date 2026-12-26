package id.dns.vlesslite;
import java.util.*;
public final class DnsProfileTest {
 static void check(boolean ok,String m){if(!ok)throw new AssertionError(m);}
 static String uri(String params){return "dnstt://11111111-2222-4333-8444-555555555555@gateway.example.invalid:53?domain=zone.example.invalid&"+params;}
 static void denied(String raw){boolean failed=false;try{DnsProfile.parse(raw);}catch(IllegalArgumentException e){failed=true;}check(failed,"Invalid profile must be rejected");}
 public static void main(String[] args){
  DnsProfile p=DnsProfile.parse(uri("protocol=vless&dns=1.1.1.1%3A53&qtype=NULL&transport=udp&utls=none#Test"));
  check(p.port==53&&p.domain.equals("zone.example.invalid")&&p.resolver.equals("1.1.1.1:53")&&p.queryTypeCode()==10,"Imported fields");
  check(!p.toString().contains(p.uuid)&&!p.toString().contains(p.host),"Credentials and account host omitted from diagnostic");
  check(DnsProfile.QUERY_TYPES.size()==98&&new HashSet<Integer>(DnsProfile.QUERY_TYPES.values()).size()==98,"98 unique standard record codes (IANA registry)");
  for(Map.Entry<String,Integer> e:DnsProfile.QUERY_TYPES.entrySet()){DnsProfile q=p.withQueryType(e.getKey().toLowerCase(Locale.ROOT));check(q.queryTypeCode()==e.getValue()&&q.uuid.equals(p.uuid)&&q.domain.equals(p.domain),"QTYPE changes do not alter account");}
  DnsProfile defaults=DnsProfile.parse(uri("protocol=vless"));check(defaults.qtype.equals("NULL")&&defaults.transport.equals("udp")&&defaults.utls.equals("none"),"Observed defaults");
  denied(uri("qtype=ANYTHING"));denied(uri("qtype=NULL&qtype=TXT"));denied(uri("protocol=ssh"));denied(uri("transport=doh"));denied(uri("dns=1.1.1.1%3A0"));denied(uri("dns=1.1.1.1%3A99999"));denied(uri("utls=chrome"));denied(uri("unknown=1"));denied(uri("qtype=NULL").replace("domain=zone.example.invalid&",""));denied(uri("qtype=NULL").replace("11111111-2222-4333-8444-555555555555","not-a-uuid"));
  System.out.println("PASS: import, safe diagnostics, 98 QTYPE mappings/change, defaults and rejected ambiguous/unsupported profiles.");
  System.out.println("Parser test only; no DNS tunnel, VLESS server or Android VPN success claim.");
 }
}
