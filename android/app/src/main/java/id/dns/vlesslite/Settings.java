package id.dns.vlesslite;
import android.content.Context;
import java.net.URLEncoder;
import java.util.Arrays;
import org.json.JSONObject;
final class Settings {
 // Carrier-capable record types, generated from core/dns/qtype.go by
 // core/cmd/qtypegen. Do not hand-edit: core/dns/table_test.go fails on drift.
 static final String[] TYPES={
   "TXT", "SPF", "NULL", "DNSKEY", "URI", "CAA", "NS", "CNAME", "PTR", "DNAME", "MX", "SRV",
   "MD", "MF", "MB", "MG", "MR", "NSAP-PTR", "AFSDB", "RT", "KX", "LP", "SVCB", "HTTPS",
   "HINFO", "X25", "ISDN", "GPOS", "AVC", "RESINFO", "WALLET", "DS", "CDS", "CDNSKEY", "RRSIG",
   "SIG", "KEY", "TA", "DLV", "SSHFP", "TLSA", "SMIMEA", "CERT", "OPENPGPKEY", "DHCID",
   "IPSECKEY", "HIP", "ZONEMD", "WKS", "NSAP", "ATMA", "EID", "NIMLOC", "SINK", "NINFO", "RKEY",
   "UNECE", "ISO", "UINFO", "UID", "GID", "UNSPEC", "NID", "L32", "L64", "DOA", "AMTRELAY",
   "CLA", "IPN", "DSYNC", "HHIT", "BRID"
  };
 final String uri,qtype,resolver;final int smux;final boolean performance;final DnsProfile profile;
 Settings(String raw,String type,String dns,int version){this(raw,type,dns,version,false);}
 Settings(String raw,String type,String dns,int version,boolean fast){
  performance=fast;
  uri=normalize(raw);profile=DnsProfile.parse(uri);qtype=type;resolver=dns.trim();smux=version;
  if(!Arrays.asList(TYPES).contains(qtype))throw new IllegalArgumentException("QTYPE "+qtype+" tidak bisa membawa data tunnel. Pilih tipe lain.");
  if(version!=1&&version!=2)throw new IllegalArgumentException("Versi sesi tidak didukung");
  DnsProfile.parse(rebuild());
 }
 static String normalize(String raw){return raw.trim().replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)","$1");}
 String rebuild(){try{return "dnstt://"+profile.uuid+"@"+profile.host+":"+profile.port+"?protocol=vless&domain="+URLEncoder.encode(profile.domain,"UTF-8")+"&dns="+URLEncoder.encode(resolver,"UTF-8")+"&qtype="+qtype+"&transport=udp&utls=none";}catch(Exception e){throw new IllegalArgumentException("Profil tidak dapat dibentuk");}}
 void save(Context c)throws Exception{JSONObject j=new JSONObject();j.put("uri",uri);j.put("qtype",qtype);j.put("resolver",resolver);j.put("smux",smux);j.put("performance",performance);Vault.save(c,j.toString());}
 static Settings load(Context c)throws Exception{String raw=Vault.load(c);if(raw.isEmpty())throw new IllegalArgumentException("Tempel profil lalu simpan dahulu");JSONObject j=new JSONObject(raw);return new Settings(j.getString("uri"),j.getString("qtype"),j.getString("resolver"),j.optInt("smux",2),j.optBoolean("performance",false));}
}
