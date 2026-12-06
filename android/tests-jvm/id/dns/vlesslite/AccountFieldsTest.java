package id.dns.vlesslite;
public final class AccountFieldsTest {
 static final String ID="12345678-1234-1234-1234-123456789abc";
 static void check(boolean v){if(!v)throw new AssertionError();}
 static Settings make(String id,String host,String port,String zone,String dns,String dp,String qt){return AccountFields.create(id,host,port,zone,dns,dp,qt,2,true);}
 static void invalid(String expected,String id,String host,String port,String zone,String dns,String dp){try{make(id,host,port,zone,dns,dp,"TXT");throw new AssertionError("Expected invalid "+expected);}catch(AccountFields.Invalid e){check(e.field.equals(expected));}}
 public static void main(String[] args){
  for(String qt:Settings.TYPES){Settings s=make(ID,"sg.example.org","53","ns.example.org","1.1.1.1","53",qt);check(s.profile.uuid.equals(ID));check(s.profile.host.equals("sg.example.org"));check(s.profile.port==53);check(s.profile.domain.equals("ns.example.org"));check(s.profile.resolver.equals("1.1.1.1:53"));check(s.qtype.equals(qt));check(s.performance);check(s.smux==2);}
  Settings s=make(" "+ID.toUpperCase()+" "," SG.EXAMPLE.ORG. ","","NS.EXAMPLE.ORG.","192.0.2.1","5300","TXT");check(s.profile.uuid.equals(ID));check(s.profile.port==53);check(s.profile.resolver.equals("192.0.2.1:5300"));
  invalid("uuid","bad","example.org","53","ns.example.org","1.1.1.1","53");
  for(String host:new String[]{"https://example.org","example.org:53","","a..org"})invalid("server",ID,host,"53","ns.example.org","1.1.1.1","53");
  for(String p:new String[]{"0","65536","-1","abc","123456","1.5"}){invalid("serverPort",ID,"example.org",p,"ns.example.org","1.1.1.1","53");invalid("dnsPort",ID,"example.org","53","ns.example.org","1.1.1.1",p);}
  invalid("domain",ID,"example.org","53","ns.example.org:53","1.1.1.1","53");
  invalid("dns",ID,"example.org","53","ns.example.org","1.1.1.1:53","53");
  check(AccountFields.port("65535","port")==65535);
  String raw="dnstt://["+ID+"@sg.example.org](mailto:"+ID+"@sg.example.org):53?protocol=vless&domain=[ns.example.org](https://ns.example.org)&dns=1.1.1.1%3A53&qtype=NULL&transport=udp&utls=none#Contoh-DNSTT";
  DnsProfile p=DnsProfile.parse(Settings.normalize(raw));check(p.host.equals("sg.example.org"));check(p.domain.equals("ns.example.org"));check(AccountFields.suggestedName(raw).equals("Contoh-DNSTT"));
  check(AccountFields.suggestedName(raw.replace("Contoh-DNSTT","A+B%20C")).equals("A+B C"));
  System.out.println("PASS: six QTYPE field construction, UUID/server/domain normalization, custom/default ports, field-specific validation, Markdown-link import, fragment name decoding. Only synthetic credentials used.");
 }
}
