package id.dns.vlesslite;
import android.content.Context;
import java.net.URLEncoder;
import java.util.Arrays;
import org.json.JSONObject;
final class Settings {
 final String uri,qtype,resolver;final int smux;final DnsProfile profile;
 Settings(String raw,String type,String dns,int version){
  uri=normalize(raw);profile=DnsProfile.parse(uri);qtype=type;resolver=dns.trim();smux=version;
  if(!Arrays.asList("SPF","NULL","TXT").contains(qtype))throw new IllegalArgumentException("Versi uji ini mendukung SPF, NULL, TXT");
  if(version!=1&&version!=2)throw new IllegalArgumentException("Versi sesi tidak didukung");
  DnsProfile.parse(rebuild());
 }
 static String normalize(String raw){return raw.trim().replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)","$1");}
 String rebuild(){try{return "dnstt://"+profile.uuid+"@"+profile.host+":"+profile.port+"?protocol=vless&domain="+URLEncoder.encode(profile.domain,"UTF-8")+"&dns="+URLEncoder.encode(resolver,"UTF-8")+"&qtype="+qtype+"&transport=udp&utls=none";}catch(Exception e){throw new IllegalArgumentException("Profil tidak dapat dibentuk");}}
 void save(Context c)throws Exception{JSONObject j=new JSONObject();j.put("uri",uri);j.put("qtype",qtype);j.put("resolver",resolver);j.put("smux",smux);Vault.save(c,j.toString());}
 static Settings load(Context c)throws Exception{String raw=Vault.load(c);if(raw.isEmpty())throw new IllegalArgumentException("Tempel profil lalu simpan dahulu");JSONObject j=new JSONObject(raw);return new Settings(j.getString("uri"),j.getString("qtype"),j.getString("resolver"),j.optInt("smux",2));}
}
