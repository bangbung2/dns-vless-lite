package id.dns.vlesslite;
import android.content.Context;
import java.util.*;
/** JVM test fake only; never included in the Android application. */
final class Vault {
 static final Map<String,String> values=new HashMap<>();
 static String load(Context c){return loadNamed(c,"profile");}
 static void save(Context c,String s){saveNamed(c,"profile",s);}
 static String loadNamed(Context c,String k){return values.getOrDefault(k,"");}
 static void saveNamed(Context c,String k,String s){values.put(k,s);}
}
