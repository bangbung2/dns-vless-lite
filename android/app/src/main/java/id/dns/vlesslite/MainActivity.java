package id.dns.vlesslite;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.VpnService;
import android.os.*;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.util.Locale;
import java.util.UUID;

public final class MainActivity extends Activity {
 private static final int BLUE=0xff8fc7ff,RED=0xffff9aab;
 private static final int BG=0xff0b1220,CARD=0xff141f30,EDGE=0xff263449,TEXT=0xffedf3fa,MUTED=0xff9babbe,MINT=0xff73efd0,AMBER=0xffffcb87;
 private ProfileStore store; private int tab=0; private LinearLayout shell,body,nav; private TextView liveStatus,detail,badge,pathDetails,trafficDetails,sessionNotice,keepaliveText,dnsCheckText,homeStats; private Button toggle,dnsCheckButton; private EditText resolver,resolverPort; private Spinner qtype,mode; private CheckBox fast; private boolean loaded,dnsChecking,updateChecking; private File pendingInstall;private boolean pendingInstallPending;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Runnable tick=new Runnable(){public void run(){updateStatus();handler.postDelayed(this,1000);}};
 @Override public void onCreate(Bundle state){super.onCreate(state);
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
  getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  getWindow().getDecorView().setSystemUiVisibility(0);
  try{store=ProfileStore.load(this);loaded=true;}catch(Exception e){store=new ProfileStore();new AlertDialog.Builder(this).setTitle("Penyimpanan belum terbuka").setMessage("Profil terenkripsi tidak dapat dibaca. Data lama tidak dihapus. Tutup lalu buka kembali aplikasi; jangan hapus data aplikasi.").setPositiveButton("Oke",null).show();}
  shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(BG);
  shell.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets.consumeSystemWindowInsets();});
  setContentView(shell);shell.requestApplyInsets();render();
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},9);
 }
 private void render(){
  shell.removeAllViews();liveStatus=null;detail=null;badge=null;pathDetails=null;trafficDetails=null;sessionNotice=null;keepaliveText=null;dnsCheckText=null;homeStats=null;toggle=null;dnsCheckButton=null;resolver=null;resolverPort=null;qtype=null;mode=null;fast=null;dnsChecking=false;updateChecking=false;
  LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(20),dp(15),dp(20),dp(10));
  ImageView logo=new ImageView(this);logo.setImageResource(id.dns.vlesslite.R.drawable.ic_dns);header.addView(logo,new LinearLayout.LayoutParams(dp(46),dp(46)));
  LinearLayout brand=column();brand.setPadding(dp(12),0,0,0);brand.addView(text("DNS VLESS",20,TEXT,true));brand.addView(text("LITE  /  UDP TUNNEL",10,MINT,true));header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
  TextView version=text("0.1.33",12,MUTED,false);header.addView(version);shell.addView(header);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);body=column();body.setPadding(dp(20),dp(10),dp(20),dp(24));scroll.addView(body);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  if(tab==0)home();else if(tab==1)profiles();else logs();
  nav=new LinearLayout(this);nav.setPadding(dp(12),dp(8),dp(12),dp(10));nav.setBackgroundColor(CARD);
  String[] titles={"Beranda","Profil","Log"};for(int i=0;i<3;i++){final int index=i;Button b=button(titles[i],tab==i,()->navigate(index));nav.addView(b,new LinearLayout.LayoutParams(0,dp(50),1));}shell.addView(nav);updateStatus();
 }
 private void home(){
  section("KONEKSI ANDA","Satu ketukan. Tetap sederhana.");
  LinearLayout hero=card();hero.setGravity(Gravity.CENTER_HORIZONTAL);
  badge=text("TERPUTUS",11,MINT,true);badge.setGravity(Gravity.CENTER);badge.setPadding(dp(14),dp(6),dp(14),dp(6));badge.setBackground(shape(EDGE,16));hero.addView(badge);
  Space gap=new Space(this);hero.addView(gap,new LinearLayout.LayoutParams(1,dp(16)));
  toggle=button("SAMBUNG",true,()->connection());toggle.setTextSize(15);toggle.setBackground(shape(MINT,80));toggle.setContentDescription("Sambungkan atau putuskan VPN");hero.addView(toggle,new LinearLayout.LayoutParams(dp(132),dp(132)));
  liveStatus=text("Siap terhubung",14,TEXT,true);liveStatus.setGravity(Gravity.CENTER);liveStatus.setPadding(0,dp(18),0,dp(8));hero.addView(liveStatus,wide());
  TextView info=text("VPN aktif tidak selalu berarti internet tersedia.",12,MUTED,false);info.setGravity(Gravity.CENTER);hero.addView(info,wide());
  LinearLayout alive=card();alive.addView(text("KEEPALIVE & PING HTTPS",11,BLUE,true));keepaliveText=text("",13,MUTED,false);alive.addView(keepaliveText,wide());alive.addView(text("Hanya berjalan saat tidak ada lalu lintas data. Jika trafik berjalan (unduhan/video), tes dilewati agar kecepatan tidak turun 1–3 Mbps. Tanpa trafik, cek sekitar setiap 30 detik. Latensi mencakup DNS + TLS + respons HTTPS lewat tunnel, bukan ICMP.",12,MUTED,false),wide());alive.addView(button("Atur baterai · Tanpa batasan",false,()->batterySettings()),wide());alive.addView(text("Xiaomi: pilih Tanpa batasan dan izinkan mulai otomatis jika tersedia. Android tetap bisa menghentikan aplikasi; force stop tidak dilawan.",11,MUTED,false),wide());
  LinearLayout stats=card();stats.addView(text("TRAFIK & KONFIGURASI",11,MINT,true));homeStats=text("Belum ada koneksi aktif. Sambungkan VPN untuk melihat trafik.",13,MUTED,false);stats.addView(homeStats,wide());
  ProfileStore.Entry entry=store.current();
  LinearLayout selected=card();selected.addView(text("PROFIL PILIHAN",10,MINT,true));
  selected.addView(text(entry==null?"Belum ada profil":entry.name,20,TEXT,true));
  if(entry==null){selected.addView(text("Tambahkan akun DNSTT milikmu untuk mulai.",14,MUTED,false));selected.addView(button("+ Tambah profil",true,()->edit(null)),wide());return;}
  selected.addView(text(entry.settings.profile.domain,13,MUTED,false));selected.addView(button("Ganti profil  ›",false,()->navigate(1)),wide());
  LinearLayout settings=card();settings.addView(text("PENGATURAN KONEKSI",11,MINT,true));
  resolver=addressField("1.1.1.1");resolverPort=portField();fillResolver(entry.settings.resolver,resolver,resolverPort);addressPortRow(settings,"Resolver DNS",resolver,resolverPort);
  LinearLayout dohRow=new LinearLayout(this);dohRow.setOrientation(LinearLayout.HORIZONTAL);dohRow.addView(button("DoH: Cloudflare",false,()->{resolver.setText("https://1.1.1.1/dns-query");resolverPort.setText("");toast("Resolver DoH Cloudflare diatur, tekan Simpan");}),weight());dohRow.addView(button("DoH: Google",false,()->{resolver.setText("https://8.8.8.8/dns-query");resolverPort.setText("");toast("Resolver DoH Google diatur, tekan Simpan");}),weight());settings.addView(dohRow,wide());
  settings.addView(text("DoH (HTTPS/443) lebih stabil di data seluler dan bypass DNS operator. Atau isi resolver biasa (host:port).",11,MUTED,false));
  dnsCheckButton=button("Cek DNS resolver (TXT google.com)",false,()->checkDns());settings.addView(dnsCheckButton,wide());
  settings.addView(button("Cek DNS bawaan operator",false,()->checkOperatorDns()),wide());
  dnsCheckText=text("",13,MUTED,false);dnsCheckText.setVisibility(View.GONE);settings.addView(dnsCheckText,wide());
  settings.addView(caption("QTYPE"));qtype=spinner(Settings.TYPES);for(int i=0;i<Settings.TYPES.length;i++)if(Settings.TYPES[i].equals(entry.settings.qtype))qtype.setSelection(i);settings.addView(qtype,wide());
  LinearLayout advanced=column();advanced.setVisibility(View.GONE);
  Button more=button("Pengaturan lanjutan  ▾",false,()->advanced.setVisibility(advanced.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));settings.addView(more,wide());
  advanced.addView(caption("Mode sesi"));mode=spinner(new String[]{"Mode 2 · disarankan","Mode 1 · alternatif"});mode.setSelection(entry.settings.smux==1?1:0);advanced.addView(mode,wide());fast=new CheckBox(this);fast.setText("Buffer throughput besar (uji)");fast.setTextColor(TEXT);fast.setButtonTintList(ColorStateList.valueOf(MINT));fast.setChecked(entry.settings.performance);advanced.addView(fast);advanced.addView(text("Transport tetap UDP. Mengubah profil atau pengaturan memerlukan sambung ulang.",12,MUTED,false));settings.addView(advanced);
  settings.addView(button("Simpan pengaturan",false,()->{if(saveHome())toast("Pengaturan profil tersimpan terenkripsi");}),wide());
  LinearLayout note=card();note.addView(text("PRIVASI & SCREENSHOT",10,AMBER,true));note.addView(text("Screenshot diizinkan. UUID dan tautan akun disembunyikan dari beranda dan log. Jangan bagikan layar editor saat akun ditampilkan.",12,MUTED,false));
 }
 private void profiles(){
  section("Profil tersimpan",store.entries.size()+" profil · terenkripsi di perangkat");
  LinearLayout addRow=new LinearLayout(this);addRow.addView(button("+ Tambah profil DNSTT",true,()->edit(null)),weight());addRow.addView(button("Impor profil",false,()->importProfile()),weight());body.addView(addRow,wide());
  if(store.entries.isEmpty()){LinearLayout empty=card();empty.addView(text("Akunmu, tersusun rapi.",19,TEXT,true));empty.addView(text("Tempel tautan akun, beri nama, lalu pilih untuk digunakan. Tidak ada akun bawaan.",14,MUTED,false));}
  for(ProfileStore.Entry e:store.entries){LinearLayout c=card();boolean chosen=e.id.equals(store.selected);c.addView(text(chosen?"● DIPILIH":"PROFIL TERSIMPAN",10,chosen?MINT:MUTED,true));c.addView(text(e.name,20,TEXT,true));c.addView(text(e.settings.profile.domain,13,MUTED,false));c.addView(text(e.settings.qtype+"  ·  Mode "+e.settings.smux+"  ·  UDP",12,MINT,false));LinearLayout row=new LinearLayout(this);row.addView(button(chosen?"Dipilih":"Gunakan",chosen,()->choose(e)),weight());row.addView(button("Edit",false,()->edit(e)),weight());row.addView(button("Export",false,()->export(e)),weight());row.addView(button("Hapus",false,()->remove(e)),weight());c.addView(row,wide());}
 }

 private static String sanitizeFragment(String name){String f=name==null?"":name.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+","-");f=f.replaceAll("^-+|-+$","");if(f.length()>32)f=f.substring(0,32);return f.isEmpty()?"DNSTT":f;}
 private void export(ProfileStore.Entry e){String link=e.settings.rebuild()+"#"+sanitizeFragment(e.name);ClipboardManager cb=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cb.setPrimaryClip(ClipData.newPlainText("Akun "+e.name,link));toast("Akun diekspor ke papan salin: "+link);}

 private static String lineValue(String text,String label){for(String line:text.split("\n")){String l=line.trim();if(l.startsWith(label+":"))return l.substring(label.length()+1).trim();}return null;}

 private void importProfile(){
  LinearLayout panel=column();panel.setPadding(dp(20),dp(10),dp(20),dp(10));
  panel.addView(text("IMPOR PROFIL",18,TEXT,true));
  panel.addView(text("Tempel blok backup hasil Export, tautan dnstt://, atau konfigurasi JSON Xray ... lalu periksa.",12,MUTED,false));
  final EditText box=field("Tempel blok backup / tautan / JSON");box.setMinLines(5);box.setGravity(Gravity.TOP);box.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
  panel.addView(box,wide());
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Impor profil").setView(panel).setNegativeButton("Batal",null).setPositiveButton("Impor",null).create();
  dialog.setOnShowListener(d->{dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   String raw=box.getText().toString().trim();
   if(raw.isEmpty()){box.setError("Tempel blok backup, tautan, atau JSON dulu");box.requestFocus();return;}
   try{
    String link=lineValue(raw,"Tautan");
    if(link==null){
     if(raw.trim().startsWith("{")){link=DnsProfile.linkFromXrayJson(raw);}
     else{int idx2=raw.indexOf("dnstt://");if(idx2>=0){int end=raw.length();for(int i=idx2;i<raw.length();i++){char ch=raw.charAt(i);if(ch==' '||ch=='\t'||ch=='\n'){end=i;break;}}link=raw.substring(idx2,end);}}
    }
    if(link==null){int idx=raw.indexOf("dnstt://");if(idx>=0){int end=raw.length();for(int i=idx;i<raw.length();i++){char ch=raw.charAt(i);if(ch==' '||ch=='\t'||ch=='\n'){end=i;break;}}link=raw.substring(idx,end);}}
    if(link==null||link.trim().isEmpty())throw new IllegalArgumentException("Tidak ada tautan dnstt di teks");
    link=Settings.normalize(link.trim());
    DnsProfile p=DnsProfile.parse(link);
    String q=lineValue(raw,"QTYPE");String r=lineValue(raw,"Resolver");String m=lineValue(raw,"Mode sesi");String b=lineValue(raw,"Buffer throughput");
    String name=lineValue(raw,"Profil");if(name==null||name.isEmpty())name=AccountFields.suggestedName(link);if(name.isEmpty())name="Profil impor";if(name.length()>48)name=name.substring(0,48);
    int mode=2;if(m!=null&&m.equals("1"))mode=1;
    boolean performance="Ya".equalsIgnoreCase(b==null?"":b);
    Settings s=new Settings(link,q==null?p.qtype:q,r==null?p.resolver:r,mode,performance);
    ProfileStore.Entry e=new ProfileStore.Entry(UUID.randomUUID().toString(),name,s);store.entries.add(e);
    String old=store.selected;store.selected=e.id;
    try{store.save(this);}catch(Exception ex){store.entries.remove(e);store.selected=old;throw ex;}
    dialog.dismiss();render();toast("Profil diimpor: "+name);
   }catch(IllegalArgumentException ex){box.setError(ex.getMessage());box.requestFocus();}
   catch(Exception ex){box.setError("Format impor tidak valid");box.requestFocus();}
  });});
  dialog.show();
 }
 private void logs(){
  section("Log & diagnostik","Warna + label status, diperbarui otomatis");
  LinearLayout summary=card();summary.addView(text("STATUS VPN",10,BLUE,true));liveStatus=text("",16,TEXT,true);summary.addView(liveStatus,wide());sessionNotice=text("",12,MUTED,false);summary.addView(sessionNotice,wide());
  summary.addView(button("Salin semua diagnostik",true,()->{android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cb.setPrimaryClip(ClipData.newPlainText("Diagnostik VPN","DNS VLESS Lite 0.1.33\n"+TunnelService.status+"\n"+ByteUnits.forCopy(TunnelService.diagnosticText())));toast("Diagnostik disalin tanpa UUID atau tautan akun");}),wide());
  summary.addView(button("Cek update apk",false,()->checkUpdate()),wide());
  LinearLayout legend=card();legend.addView(text("ARTI WARNA",10,MUTED,true));legend.addView(text("● OK — pemeriksaan berhasil",13,MINT,false),wide());legend.addView(text("● TUNGGU / PERINGATAN — proses atau perlu diperiksa",13,AMBER,false),wide());legend.addView(text("● GAGAL — pemeriksaan atau koneksi gagal",13,RED,false),wide());legend.addView(text("● INFO — konfigurasi dan statistik",13,BLUE,false),wide());
  LinearLayout path=card();path.addView(text("PEMERIKSAAN JALUR",11,BLUE,true));pathDetails=diagnosticView();path.addView(pathDetails,wide());
  LinearLayout traffic=card();traffic.addView(text("TRAFIK TUNNEL",11,BLUE,true));traffic.addView(text("Ukuran otomatis · 1 KB = 1.024 B",11,MUTED,false),wide());trafficDetails=diagnosticView();traffic.addView(trafficDetails,wide());
  LinearLayout technical=card();technical.addView(text("DETAIL TEKNIS",11,BLUE,true));technical.addView(text("Angka gagal/timeout/drop > 0 ditandai sebagai peringatan historis, bukan berarti VPN sedang mati.",12,MUTED,false),wide());detail=diagnosticView();detail.setVisibility(View.GONE);technical.addView(button("Tampilkan / sembunyikan detail",false,()->detail.setVisibility(detail.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE)),wide());technical.addView(detail,wide());
  body.addView(text("Warna membantu membaca hasil tes, bukan jaminan semua situs berjalan. Ini diagnostik sesi terakhir, bukan riwayat permanen. Salinan teks tetap menyertakan detail lengkap.",12,MUTED,false));
 }
 private TextView diagnosticView(){TextView t=text("",13,TEXT,false);t.setTextIsSelectable(true);t.setLineSpacing(dp(5),1);return t;}
 private int toneColor(int tone){return tone==DiagnosticTone.OK?MINT:tone==DiagnosticTone.ERROR?RED:tone==DiagnosticTone.WAIT||tone==DiagnosticTone.WARN?AMBER:tone==DiagnosticTone.IDLE?MUTED:BLUE;}
 private void paintDiagnostics(TextView target,String value){
  if(target==null||value.equals(target.getTag()))return;target.setTag(value);
  android.text.SpannableStringBuilder out=new android.text.SpannableStringBuilder();
  for(String line:value.split("\n")){
   if(line.trim().isEmpty())continue;if(out.length()>0)out.append("\n\n");int tone=DiagnosticTone.line(line);int start=out.length();out.append("["+DiagnosticTone.LABELS[tone]+"]  ");int end=out.length();out.setSpan(new android.text.style.ForegroundColorSpan(toneColor(tone)),start,end,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);out.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),start,end,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
   start=out.length();out.append(ByteUnits.readable(line));out.setSpan(new android.text.style.ForegroundColorSpan(tone==DiagnosticTone.INFO?TEXT:toneColor(tone)),start,out.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  }
  target.setText(out);
 }
 private void updateStatus(){if(keepaliveText!=null)paintDiagnostics(keepaliveText,TunnelService.keepaliveStatus+"\n"+TunnelService.cpuStatus);boolean on=TunnelService.active,working=TunnelService.busy;if(liveStatus!=null){String s=TunnelService.status; if(!on&&!working&&"Terputus".equals(s)&&tab==0)s="Siap terhubung";if(!s.contentEquals(liveStatus.getText()))liveStatus.setText(s);}if(tab==0&&homeStats!=null){homeStats.setText(ByteUnits.readable(TunnelService.homeSummary()));}if(tab==2){String d=TunnelService.diagnosticText();paintDiagnostics(pathDetails,DiagnosticTone.group(d,0));paintDiagnostics(trafficDetails,DiagnosticTone.group(d,1));paintDiagnostics(detail,DiagnosticTone.group(d,2));if(liveStatus!=null)liveStatus.setTextColor(toneColor(DiagnosticTone.status(TunnelService.status,on,working)));if(sessionNotice!=null){sessionNotice.setText(on||working?"Sesi berjalan · hasil tes dapat berubah":"Sesi tidak aktif · detail di bawah adalah hasil sesi terakhir, jika ada");sessionNotice.setTextColor(on||working?MUTED:AMBER);}}if(badge!=null){badge.setText(working?"MEMPROSES":on?"VPN AKTIF":"TERPUTUS");badge.setTextColor(on?MINT:working?AMBER:MUTED);}if(toggle!=null){toggle.setText(on||working?"PUTUSKAN":"SAMBUNG");toggle.setBackground(shape(on||working?AMBER:MINT,80));}}
 private boolean saveHome(){if(resolver==null)return true;ProfileStore.Entry e=store.current();if(e==null)return true;Settings previous=e.settings;try{String dns=AccountFields.resolver(resolver.getText().toString(),resolverPort.getText().toString(),"dns","dnsPort");Settings value=new Settings(e.settings.uri,qtype.getSelectedItem().toString(),dns,mode.getSelectedItemPosition()==1?1:2,fast.isChecked());e.settings=value;store.save(this);return true;}catch(AccountFields.Invalid ex){e.settings=previous;EditText target=ex.field.equals("dnsPort")?resolverPort:resolver;target.setError(ex.getMessage());target.requestFocus();return false;}catch(Exception ex){e.settings=previous;toast("Pengaturan belum tersimpan. Periksa akun dan penyimpanan.");return false;}}
 private boolean editable(){if(!loaded){toast("Penyimpanan belum terbuka; data tidak akan ditimpa");return false;}if(TunnelService.active||TunnelService.busy){toast("Putuskan VPN sebelum mengganti profil");return false;}return true;}
 private void navigate(int index){if(!saveHome())return;tab=index;render();}
 private void choose(ProfileStore.Entry e){if(!editable())return;String previous=store.selected;try{store.selected=e.id;store.save(this);e.settings.save(this);tab=0;render();toast("Profil dipilih");}catch(Exception ex){store.selected=previous;toast("Gagal memilih profil");}}
 private void remove(ProfileStore.Entry e){if(!editable())return;new AlertDialog.Builder(this).setTitle("Hapus profil?").setMessage(e.name+" akan dihapus dari perangkat ini. Akun di server tidak dihapus.").setNegativeButton("Batal",null).setPositiveButton("Hapus",(d,w)->{int at=store.entries.indexOf(e);String previous=store.selected;store.entries.remove(e);if(e.id.equals(store.selected))store.selected=store.entries.isEmpty()?"":store.entries.get(0).id;try{store.save(this);if(store.current()!=null)store.current().settings.save(this);else Vault.clearActive(this);render();}catch(Exception ex){store.entries.add(at,e);store.selected=previous;toast("Gagal menyimpan perubahan");}}).show();}
 private void edit(ProfileStore.Entry existing){
  if(!editable())return;
  if(existing==null&&store.entries.size()>=30){toast("Maksimal 30 profil");return;}
  LinearLayout panel=column();panel.setPadding(dp(20),dp(8),dp(20),dp(16));panel.setBackgroundColor(CARD);
  panel.addView(text("Isi kolom satu per satu, atau impor tautan untuk mengisinya otomatis.",13,MUTED,false));
  LinearLayout importBox=column();importBox.setVisibility(View.GONE);
  Button importToggle=button("Punya tautan? Impor otomatis  ▾",false,()->importBox.setVisibility(importBox.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));panel.addView(importToggle,wide());
  EditText link=field("Tempel tautan dnstt://");link.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_VARIATION_PASSWORD);link.setTransformationMethod(PasswordTransformationMethod.getInstance());link.setMinLines(2);link.setMaxLines(4);link.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);link.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);importBox.addView(link,wide());
  panel.addView(importBox,wide());
  panel.addView(caption("Nama profil"));EditText name=field("Contoh: Akun utama");name.setSingleLine(true);panel.addView(name,wide());
  panel.addView(caption("UUID / ID VLESS"));EditText uuid=field("xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx");uuid.setSingleLine(true);uuid.setTextSize(13);uuid.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);uuid.setTransformationMethod(PasswordTransformationMethod.getInstance());uuid.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);uuid.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);panel.addView(uuid,wide());
  CheckBox reveal=new CheckBox(this);reveal.setText("Tampilkan UUID");reveal.setTextColor(MUTED);reveal.setButtonTintList(ColorStateList.valueOf(MINT));reveal.setOnCheckedChangeListener((b,checked)->{uuid.setTransformationMethod(checked?null:PasswordTransformationMethod.getInstance());uuid.setSelection(uuid.length());});panel.addView(reveal);
  EditText server=addressField("server.example.org"),serverPort=portField();addressPortRow(panel,"Alamat server",server,serverPort);
  panel.addView(caption("Domain tunnel / NS domain"));EditText domain=addressField("ns.example.org");panel.addView(domain,wide());
  panel.addView(text("Isi domain tunnel akun, bukan alamat resolver. Tidak perlu https:// atau nomor port.",11,MUTED,false));
  EditText dns=addressField("1.1.1.1"),dnsPort=portField();dns.setText("1.1.1.1");addressPortRow(panel,"Resolver DNS",dns,dnsPort);
  panel.addView(caption("QTYPE"));Spinner record=spinner(Settings.TYPES);panel.addView(record,wide());
  panel.addView(text("VLESS · UDP · Mode sesi dapat diubah di Beranda. UUID tetap terenkripsi. Hindari screenshot saat UUID ditampilkan.",12,MUTED,false));
  if(existing!=null){Settings s=existing.settings;name.setText(existing.name);uuid.setText(s.profile.uuid);server.setText(s.profile.host);serverPort.setText(String.valueOf(s.profile.port));domain.setText(s.profile.domain);fillResolver(s.resolver,dns,dnsPort);select(record,s.qtype);}
  Button read=button("Isi kolom dari tautan",true,()->{
   try{String raw=Settings.normalize(link.getText().toString());DnsProfile p=DnsProfile.parse(raw);new Settings(raw,p.qtype,p.resolver,2,false);
    uuid.setText(p.uuid);server.setText(p.host);serverPort.setText(String.valueOf(p.port));domain.setText(p.domain);fillResolver(p.resolver,dns,dnsPort);select(record,p.qtype);
    if(name.getText().toString().trim().isEmpty()){String hint=AccountFields.suggestedName(raw);name.setText(hint.isEmpty()?"Profil baru":hint);}
    link.setText("");importBox.setVisibility(View.GONE);toast("Kolom sudah terisi. Periksa lalu Simpan.");
   }catch(Exception e){link.setError("Tautan DNSTT tidak valid atau belum didukung");}
  });importBox.addView(read,wide());
  ScrollView sc=new ScrollView(this);sc.addView(panel);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(existing==null?"Tambah akun":"Edit akun").setView(sc).setNegativeButton("Batal",null).setPositiveButton("Simpan",null).create();
  dialog.setOnShowListener(d->{dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   String title=name.getText().toString().trim();if(title.isEmpty()||title.length()>48){name.setError("Isi nama, maksimal 48 karakter");name.requestFocus();return;}
   try{
    Settings s=AccountFields.create(uuid.getText().toString(),server.getText().toString(),serverPort.getText().toString(),domain.getText().toString(),dns.getText().toString(),dnsPort.getText().toString(),record.getSelectedItem().toString(),existing==null?2:existing.settings.smux,existing!=null&&existing.settings.performance);
    if(existing==null){ProfileStore.Entry e=new ProfileStore.Entry(UUID.randomUUID().toString(),title,s);store.entries.add(e);String old=store.selected;store.selected=e.id;try{store.save(this);}catch(Exception ex){store.entries.remove(e);store.selected=old;throw ex;}}
    else{String oldName=existing.name;Settings old=existing.settings;existing.name=title;existing.settings=s;try{store.save(this);}catch(Exception ex){existing.name=oldName;existing.settings=old;throw ex;}}
    dialog.dismiss();render();toast("Akun tersimpan terenkripsi");
   }catch(AccountFields.Invalid ex){EditText target=ex.field.equals("uuid")?uuid:ex.field.equals("server")?server:ex.field.equals("serverPort")?serverPort:ex.field.equals("domain")?domain:ex.field.equals("dns")?dns:dnsPort;target.setError(ex.getMessage());target.requestFocus();}
   catch(IllegalArgumentException ex){toast("Periksa kolom akun dan QTYPE");}
   catch(Exception ex){toast("Gagal menyimpan akun terenkripsi");}
  });});dialog.show();
 }
 private EditText addressField(String hint){EditText e=field(hint);e.setSingleLine(true);e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);return e;}
 private EditText portField(){EditText e=field("53");e.setSingleLine(true);e.setInputType(InputType.TYPE_CLASS_NUMBER);e.setText("53");return e;}
 private void addressPortRow(LinearLayout parent,String title,EditText address,EditText port){
  LinearLayout row=new LinearLayout(this),left=column(),right=column();left.addView(caption(title));left.addView(address,wide());right.addView(caption("Port"));right.addView(port,wide());
  LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(0,-2,1);l.rightMargin=dp(10);row.addView(left,l);row.addView(right,new LinearLayout.LayoutParams(dp(88),-2));parent.addView(row,wide());
 }
 private void fillResolver(String value,EditText host,EditText port){if(value!=null&&value.startsWith("https://")){host.setText(value);port.setText("");return;}int colon=value.lastIndexOf(':');String h=value.substring(0,colon);if(h.startsWith("[")&&h.endsWith("]"))h=h.substring(1,h.length()-1);host.setText(h);port.setText(value.substring(colon+1));}
 private void select(Spinner spinner,String value){for(int i=0;i<Settings.TYPES.length;i++)if(Settings.TYPES[i].equals(value)){spinner.setSelection(i);return;}}
 private void connection(){if(TunnelService.active||TunnelService.busy){startService(new Intent(this,TunnelService.class).setAction("stop"));return;}if(!loaded){toast("Penyimpanan belum terbuka");return;}if(store.current()==null){edit(null);return;}if(!saveHome())return;try{store.current().settings.save(this);Intent consent=VpnService.prepare(this);if(consent==null)startVPN();else startActivityForResult(consent,77);}catch(Exception e){toast("Tidak dapat memulai VPN; periksa profil dan izin");}}
 private void batterySettings(){try{Intent intent=new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName()));startActivity(intent);}catch(Exception e){toast("Buka Setelan HP → Aplikasi → DNS VLESS Lite → Baterai → Tanpa batasan");}}
 private void checkUpdate(){
  if(updateChecking){toast("Pengecekan update sedang berjalan");return;}
  updateChecking=true;
  final AlertDialog progress=new AlertDialog.Builder(this).setTitle("Memeriksa update").setMessage("Menanyakan rilis terbaru…").setCancelable(false).create();
  progress.show();
  AppUpdater.check(this,new AppUpdater.Listener(){
   @Override public void onLatest(String version,String url){progress.dismiss();updateChecking=false;
    new AlertDialog.Builder(MainActivity.this).setTitle("Update tersedia").setMessage("Versi baru "+version+" tersedia. Unduh dan pasang langsung dari apk ini.").setNegativeButton("Nanti",null).setPositiveButton("Unduh & pasang",(d,w)->downloadUpdate(version,url)).show();
   }
   @Override public void onSame(String version){progress.dismiss();updateChecking=false;toast("Apk sudah versi terbaru ("+version+")");}
   @Override public void onError(String message){progress.dismiss();updateChecking=false;toast(message);}
  });
 }
 private void downloadUpdate(String version,String url){
  final File target=AppUpdater.targetFile(this);
  final AlertDialog progress=new AlertDialog.Builder(this).setTitle("Unduh update "+version).setMessage("Mengunduh apk… 0%").setCancelable(false).create();
  progress.show();
  AppUpdater.download(this,url,target,percent->runOnUiThread(()->{if(percent>=0&&progress.isShowing())progress.setMessage("Mengunduh apk… "+percent+"%");}),()->{
   progress.dismiss();
   try{
    if(Build.VERSION.SDK_INT>=26&&checkSelfPermission(Manifest.permission.REQUEST_INSTALL_PACKAGES)!=PackageManager.PERMISSION_GRANTED){pendingInstall=target;pendingInstallPending=true;requestPermissions(new String[]{Manifest.permission.REQUEST_INSTALL_PACKAGES},91);return;}
    AppUpdater.install(this,target);
   }catch(Exception e){toast("Unduhan selesai, tapi gagal membuka instalasi: "+e.getMessage());}
  },()->{progress.dismiss();toast("Gagal mengunduh update. Periksa koneksi lalu coba lagi.");});
 }
 private void openInstallPermissionSettings(){try{Intent i=new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName()));i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);toast("Buka \"Izin instal\" di halaman ini, aktifkan, lalu tekan Unduh & pasang lagi.");}catch(Exception e){toast("Buka Setelan → Aplikasi → DNS VLESS Lite → Izin instal, lalu aktifkan.");}}
 @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){
  if(requestCode==91){if(grantResults.length>0&&grantResults[0]==PackageManager.PERMISSION_GRANTED)tryRetryInstall();else{toast("Izin instalasi diperlukan untuk memakai update.");openInstallPermissionSettings();}}
 }
 private void tryRetryInstall(){if(pendingInstallPending&&pendingInstall!=null&&Build.VERSION.SDK_INT>=26&&checkSelfPermission(Manifest.permission.REQUEST_INSTALL_PACKAGES)==PackageManager.PERMISSION_GRANTED){File target=pendingInstall;pendingInstall=null;pendingInstallPending=false;try{AppUpdater.install(this,target);}catch(Exception e){toast("Gagal membuka instalasi: "+e.getMessage());}}}
 private void checkDns(){
  if(dnsChecking){toast("Cek DNS sedang berjalan");return;}
  if(resolver==null||resolverPort==null)return;
  String host=resolver.getText().toString().trim();
  String portText=resolverPort.getText().toString().trim();
  if(host.startsWith("https://")){if(dnsCheckText!=null){dnsCheckText.setVisibility(View.VISIBLE);dnsCheckText.setTextColor(MINT);dnsCheckText.setText("Resolver DoH ("+host+")\nCek akan dilakukan saat VPN aktif.");}toast("Resolver DoH siap. Tekan Simpan lalu sambungkan VPN.");return;}
  int port;
  try{port=AccountFields.port(portText,"dnsPort");host=AccountFields.dnsHost(host,"dns");}catch(AccountFields.Invalid ex){toast(ex.getMessage());return;}
  if(dnsCheckButton!=null)dnsCheckButton.setEnabled(false);
  dnsChecking=true;
  if(dnsCheckText!=null){dnsCheckText.setVisibility(View.VISIBLE);dnsCheckText.setTextColor(MUTED);dnsCheckText.setText("Mengirim query TXT ke "+(host.indexOf(':')>=0?"["+host+"]":host)+":"+port+" …");}
  final String target=host;final int targetPort=port;
  new Thread(()->{
   DnsCheck.Result r=DnsCheck.run(target,targetPort);
   runOnUiThread(()->{
    dnsChecking=false;
    if(dnsCheckButton!=null)dnsCheckButton.setEnabled(true);
    if(dnsCheckText!=null){dnsCheckText.setTextColor(r.ok?MINT:RED);dnsCheckText.setText("Resolver "+(target.indexOf(':')>=0?"["+target+"]":target)+":"+targetPort+"\n"+r.detail);}
   });
  },"dns-check").start();
 }
 private java.util.List<String> operatorDnsServers(){
  java.util.List<String> out=new java.util.ArrayList<>();
  try{ConnectivityManager cm=(ConnectivityManager)getSystemService(Context.CONNECTIVITY_SERVICE);if(cm!=null){Network n=cm.getActiveNetwork();if(n!=null){LinkProperties lp=cm.getLinkProperties(n);if(lp!=null)for(InetAddress a:lp.getDnsServers())if(!out.contains(a.getHostAddress()))out.add(a.getHostAddress());}}
  }catch(Exception ignored){}
  if(out.isEmpty()){try{BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream("/system/etc/resolv.conf")));String line;while((line=r.readLine())!=null){line=line.trim();if(line.startsWith("nameserver")){String ip=line.substring(line.indexOf(' ')+1).trim();if(!out.contains(ip)&&!ip.isEmpty())out.add(ip);}}r.close();}catch(Exception ignored){}}
  return out;
 }

 private void checkOperatorDns(){
  if(resolver==null||resolverPort==null)return;
  java.util.List<String> dns=operatorDnsServers();
  if(dns.isEmpty()){toast("Tidak ada DNS aktif terdeteksi di jaringan");return;}
  LinearLayout panel=column();panel.setPadding(dp(20),dp(10),dp(20),dp(10));
  panel.addView(text("DNS BAWAAN OPERATOR",18,TEXT,true));
  panel.addView(text("Mendeteksi DNS dari jaringan aktif lalu cek tiap server. Ketuk untuk memilih yang mau dipakai.",12,MUTED,false));
  LinearLayout list=column();panel.addView(list,wide());
  final java.util.List<TextView> statusViews=new java.util.ArrayList<>();
  final java.util.List<LinearLayout> rows=new java.util.ArrayList<>();
  final java.util.List<TextView> ipViews=new java.util.ArrayList<>();
  final int[] selected=new int[]{0};
  for(int i=0;i<dns.size();i++){
   final int idx=i;final String ip=dns.get(i);
   LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),dp(12),dp(14),dp(12));row.setBackground(shape(EDGE,12));
   TextView ipView=text(ip,15,TEXT,true);row.addView(ipView,new LinearLayout.LayoutParams(0,-2,1));
   TextView st=text("cek…",12,MUTED,false);row.addView(st);
   row.setOnClickListener(v->{selected[0]=idx;for(int j=0;j<rows.size();j++){rows.get(j).setBackground(shape(j==idx?0xff2a5d8a:EDGE,12));ipViews.get(j).setTextColor(j==idx?MINT:TEXT);}});
   list.addView(row,wide());rows.add(row);ipViews.add(ipView);statusViews.add(st);
  }
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("DNS bawaan operator").setView(panel).setNegativeButton("Tutup",null).setPositiveButton("Terapkan ke profil",null).create();
  dialog.setOnShowListener(d->{dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   if(selected[0]<0||selected[0]>=dns.size()){toast("Pilih salah satu DNS");return;}
   String ip=dns.get(selected[0]);fillResolver(AccountFields.resolver(ip,"53","dns","dnsPort"),resolver,resolverPort);dialog.dismiss();toast("DNS operator dipilih, tekan Simpan pengaturan");
  });});
  dialog.show();
  new Thread(()->{for(int i=0;i<dns.size();i++){final int idx=i;final String ip=dns.get(i);DnsCheck.Result r=DnsCheck.run(ip,53);runOnUiThread(()->{if(statusViews.size()>idx)statusViews.get(idx).setText(r.detail);});}},"dns-operator-check").start();
 }

 private void startVPN(){startForegroundService(new Intent(this,TunnelService.class).setAction("start"));}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==77){if(result==RESULT_OK)startVPN();else toast("Izin VPN belum diberikan");}}
 @Override protected void onResume(){super.onResume();tryRetryInstall();handler.removeCallbacks(tick);handler.post(tick);}
 @Override protected void onPause(){handler.removeCallbacks(tick);super.onPause();}
 private void section(String title,String subtitle){body.addView(text(title,26,TEXT,true));TextView t=text(subtitle,13,MUTED,false);t.setPadding(0,dp(5),0,dp(16));body.addView(t);}
 private TextView caption(String value){TextView t=text(value,12,MUTED,true);t.setPadding(0,dp(14),0,dp(7));return t;}
 private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private LinearLayout card(){LinearLayout c=column();c.setPadding(dp(18),dp(18),dp(18),dp(18));c.setBackground(shape(CARD,22));LinearLayout.LayoutParams p=wide();p.bottomMargin=dp(14);body.addView(c,p);return c;}
 private TextView text(String value,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));t.setLineSpacing(dp(2),1);return t;}
 private EditText field(String hint){EditText e=new EditText(this);e.setTextSize(15);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setHint(hint);e.setPadding(dp(12),dp(12),dp(12),dp(12));e.setMinHeight(dp(50));e.setBackground(shape(BG,12));e.setSaveEnabled(false);return e;}
 private Spinner spinner(String[] items){Spinner s=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,items){@Override public View getView(int position,View convert,android.view.ViewGroup parent){TextView t=(TextView)super.getView(position,convert,parent);t.setTextColor(TEXT);t.setTextSize(15);t.setPadding(dp(12),dp(14),dp(12),dp(14));return t;}@Override public View getDropDownView(int position,View convert,android.view.ViewGroup parent){TextView t=(TextView)super.getDropDownView(position,convert,parent);t.setTextColor(TEXT);t.setBackgroundColor(CARD);t.setPadding(dp(16),dp(15),dp(16),dp(15));return t;}};adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(adapter);s.setBackground(shape(BG,12));s.setMinimumHeight(dp(50));return s;}
 private Button button(String value,boolean primary,Runnable action){Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setTextSize(13);b.setTextColor(primary?BG:TEXT);b.setMinHeight(dp(48));b.setPadding(dp(8),dp(8),dp(8),dp(8));b.setBackgroundTintList(null);b.setBackground(shape(primary?MINT:EDGE,13));b.setOnClickListener(v->action.run());return b;}
 private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 private LinearLayout.LayoutParams wide(){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);return p;}
 private LinearLayout.LayoutParams weight(){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(2),dp(12),dp(2),0);return p;}
 private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
 private void toast(String value){Toast.makeText(this,value,Toast.LENGTH_SHORT).show();}
}
