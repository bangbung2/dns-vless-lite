package id.dns.vlesslite;
import android.content.Context;
import java.util.*;
import org.json.*;

final class ProfileStore {
 static final class Entry {
  final String id; String name; Settings settings;
  Entry(String i,String n,Settings s){id=i;name=n;settings=s;}
 }
 final ArrayList<Entry> entries=new ArrayList<>(); String selected="";
 Entry current(){for(Entry e:entries)if(e.id.equals(selected))return e;return null;}
 static ProfileStore load(Context c)throws Exception{
  ProfileStore p=new ProfileStore();String raw=Vault.loadNamed(c,"profiles-v2");
  if(!raw.isEmpty()){
   JSONObject j=new JSONObject(raw);JSONArray list=j.getJSONArray("entries");
   for(int i=0;i<list.length();i++){JSONObject e=list.getJSONObject(i);p.entries.add(new Entry(e.getString("id"),e.getString("name"),new Settings(e.getString("uri"),e.getString("qtype"),e.getString("resolver"),e.optInt("smux",2),e.optBoolean("performance",false))));}
   p.selected=j.optString("selected","");if(p.current()==null&&!p.entries.isEmpty())p.selected=p.entries.get(0).id;
  }else if(!Vault.load(c).isEmpty()){
   Settings old=Settings.load(c);Entry e=new Entry(UUID.randomUUID().toString(),"Profil saya",old);p.entries.add(e);p.selected=e.id;p.save(c);
  }
  return p;
 }
 void save(Context c)throws Exception{
  JSONObject j=new JSONObject();JSONArray list=new JSONArray();
  for(Entry e:entries){JSONObject x=new JSONObject();x.put("id",e.id);x.put("name",e.name);x.put("uri",e.settings.uri);x.put("qtype",e.settings.qtype);x.put("resolver",e.settings.resolver);x.put("smux",e.settings.smux);x.put("performance",e.settings.performance);list.put(x);}
  j.put("entries",list);j.put("selected",selected);Vault.saveNamed(c,"profiles-v2",j.toString());
 }
}
