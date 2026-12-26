package id.dns.vlesslite;
import android.content.Context;
import org.json.*;
import java.util.*;
public final class ProfileStoreTest {
 static void check(boolean condition){if(!condition)throw new AssertionError();}
 static Settings config(String q,String dns){return new Settings("dnstt://12345678-1234-1234-1234-123456789abc@example.org:53?protocol=vless&domain=t.example.org&dns=1.1.1.1%3A53&qtype=TXT&transport=udp&utls=none",q,dns,2,true);}
 public static void main(String[] args)throws Exception{
  Context c=new Context();Vault.values.clear();ProfileStore empty=ProfileStore.load(c);check(empty.entries.isEmpty());check(empty.current()==null);
  Settings old=config("SPF","8.8.8.8:53");old.save(c);ProfileStore migrated=ProfileStore.load(c);check(migrated.entries.size()==1);check(migrated.current().settings.qtype.equals("SPF"));check(migrated.current().settings.resolver.equals("8.8.8.8:53"));check(migrated.current().settings.performance);
  for(int i=1;i<30;i++)migrated.entries.add(new ProfileStore.Entry("test-"+i,"Profil "+i,config(Settings.TYPES[i%Settings.TYPES.length],"1.1.1.1:53")));
  migrated.selected="test-17";migrated.save(c);ProfileStore loaded=ProfileStore.load(c);check(loaded.entries.size()==30);check(loaded.current().name.equals("Profil 17"));check(loaded.current().settings.qtype.equals(Settings.TYPES[17%Settings.TYPES.length]));
  loaded.entries.remove(loaded.current());loaded.selected=loaded.entries.get(0).id;loaded.save(c);check(ProfileStore.load(c).entries.size()==29);
  loaded.current().name="Nama baru";loaded.save(c);check(ProfileStore.load(c).current().name.equals("Nama baru"));
  loaded.selected="missing";loaded.save(c);check(ProfileStore.load(c).current()!=null);
  String corrupt="{invalid";Vault.values.put("profiles-v2",corrupt);try{ProfileStore.load(c);throw new AssertionError();}catch(JSONException expected){}check(Vault.values.get("profiles-v2").equals(corrupt));
  for(String q:Settings.TYPES){Settings x=config(q,"192.0.2.1:5300");check(DnsProfile.parse(x.rebuild()).qtype.equals(q));}
  check(Settings.normalize("dnstt://[user@example.org](mailto:user@example.org):53").equals("dnstt://user@example.org:53"));
  System.out.println("PASS: empty state, legacy migration, 30-profile roundtrip, selection, rename, deletion, corrupt-data preservation, six QTYPE settings. Vault mocked; device Keystore not tested.");
 }
}
