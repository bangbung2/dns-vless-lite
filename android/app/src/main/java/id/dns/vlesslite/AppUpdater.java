package id.dns.vlesslite;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;
/** In-app update check and APK install straight from the GitHub release. No external dependency. All callbacks land on the main thread. */
final class AppUpdater {
 static final String REPO="bangbung2/dns-vless-lite";
 interface Listener {void onLatest(String version,String url);void onSame(String version);void onError(String message);}
 interface ProgressListener {void onProgress(int percent);}
 static String currentVersion(Activity a){try{return a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}catch(Exception e){return "";}}
 static void check(Activity a,Listener l){
  final String cur=currentVersion(a);
  new Thread(()->{try{
   HttpURLConnection c=(HttpURLConnection)new URL("https://api.github.com/repos/"+REPO+"/releases/latest").openConnection();
   c.setRequestProperty("User-Agent","dns-vless-lite");
   c.setConnectTimeout(8000);c.setReadTimeout(8000);
   int code=c.getResponseCode();
   if(code!=200){final String m="Gagal menghubungi server update (HTTP "+code+")";a.runOnUiThread(()->l.onError(m));return;}
   StringBuilder sb=new StringBuilder();
   try(InputStream in=c.getInputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))>0)sb.append(new String(b,0,n,StandardCharsets.UTF_8));}
   JSONObject j=new JSONObject(sb.toString());
   String tag=j.optString("tag_name","").trim();
   String url=null;
   JSONArray assets=j.optJSONArray("assets");
   if(assets!=null)for(int i=0;i<assets.length();i++){JSONObject as=assets.getJSONObject(i);String name=as.optString("name","");if(name.endsWith(".apk")&&name.contains("universal")){url=as.optString("browser_download_url","");if(!url.isEmpty())break;}}
   if((url==null||url.isEmpty())&&assets!=null&&assets.length()>0)url=assets.getJSONObject(0).optString("browser_download_url","");
   String ver=tag.startsWith("v")?tag.substring(1):tag;
   if(ver.isEmpty()||url==null||url.isEmpty()){final String m="Format rilis update tidak dikenal";a.runOnUiThread(()->l.onError(m));return;}
   if(newer(ver,cur)){final String u=url;a.runOnUiThread(()->l.onLatest(ver,u));}else a.runOnUiThread(()->l.onSame(ver));
  }catch(Exception e){String m=e.getMessage();final String msg="Gagal memeriksa update: "+(m==null||m.isEmpty()?"periksa koneksi jaringan":m);a.runOnUiThread(()->l.onError(msg));}},"update-check").start();
 }
 static boolean newer(String a,String b){
  String[] pa=a.split("[.+]"),pb=b.split("[.+]");
  int n=Math.max(pa.length,pb.length);
  for(int i=0;i<n;i++){int x=i<pa.length?parseInt(pa[i]):0,y=i<pb.length?parseInt(pb[i]):0;if(x!=y)return x>y;}
  return false;
 }
 private static int parseInt(String s){try{return Integer.parseInt(s.trim());}catch(Exception e){return 0;}}
 static File targetFile(Activity a){return new File(a.getExternalFilesDir(null),"dns-vless-lite-update.apk");}
 static void download(Activity a,String url,File target,ProgressListener p,Runnable done,Runnable fail){
  new Thread(()->{HttpURLConnection c=null;
   try{
    c=(HttpURLConnection)new URL(url).openConnection();
    c.setRequestProperty("User-Agent","dns-vless-lite");
    c.setConnectTimeout(10000);c.setReadTimeout(30000);c.setInstanceFollowRedirects(true);
    int code=c.getResponseCode();
    if(code!=200)throw new Exception("HTTP "+code);
    long total=c.getContentLengthLong();
    try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(target)){
     byte[] b=new byte[65536];long done2=0;int n;
     while((n=in.read(b))>0){out.write(b,0,n);done2+=n;if(p!=null){final int pct=total>0?(int)(done2*100/total):-1;a.runOnUiThread(()->{if(p!=null)p.onProgress(pct);});}}
    }
    final int pct100=100;
    if(p!=null)a.runOnUiThread(()->p.onProgress(pct100));
    a.runOnUiThread(done);
   }catch(Exception e){
    a.runOnUiThread(fail);
   }},"update-download").start();
 }
 static void install(Activity a,File apk){
  try{
   Uri uri=androidx.core.content.FileProvider.getUriForFile(a,"id.dns.vlesslite.fileprovider",apk);
   Intent i=new Intent(Intent.ACTION_VIEW);
   i.setDataAndType(uri,"application/vnd.android.package-archive");
   i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
   i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   a.startActivity(i);
  }catch(Exception e){throw new RuntimeException("Gagal membuka instalasi: "+e.getMessage());}
 }
 private AppUpdater(){}
}
