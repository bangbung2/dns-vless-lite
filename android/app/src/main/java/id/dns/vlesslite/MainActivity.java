package id.dns.vlesslite;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.VpnService;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;

public final class MainActivity extends Activity {
 private EditText profile,resolver;private Spinner type,smux;private CheckBox performance;private TextView status,stats;private Button connect;private boolean visible;
 private final Handler refresh=new Handler(Looper.getMainLooper());
 private final Runnable tick=new Runnable(){public void run(){status.setText(TunnelService.status);stats.setText(TunnelService.diagnostics);connect.setText(TunnelService.active||TunnelService.busy?"PUTUSKAN":"SAMBUNGKAN VPN UJI");refresh.postDelayed(this,1000);}};
 @Override public void onCreate(Bundle state){super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);getWindow().setStatusBarColor(Color.rgb(12,21,33));getWindow().setNavigationBarColor(Color.rgb(12,21,33));
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(Color.rgb(12,21,33));LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(22),dp(24),dp(22),dp(30));scroll.addView(root);setContentView(scroll);
  TextView title=label("DNS VLESS LITE",27);title.setTextColor(Color.rgb(109,229,187));root.addView(title);root.addView(label("0.1.4 UJI • Native • Tanpa iklan",13));
  TextView warning=label("Transport DNS: UDP. Mode kompatibilitas IPv4. Trafik HP: TCP + DNS + UDP IPv4. UDP game/QUIC masih eksperimental. VPN aktif belum menjamin internet.",14);warning.setTextColor(Color.rgb(255,205,130));root.addView(warning);
  root.addView(label("PROFIL DNSTT",12));profile=new EditText(this);profile.setTextSize(14);profile.setTextColor(Color.WHITE);profile.setHintTextColor(Color.GRAY);profile.setHint("Tempel dnstt:// akun Anda");profile.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_MULTI_LINE);profile.setMinLines(3);profile.setMaxLines(6);profile.setSaveEnabled(false);profile.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);profile.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);root.addView(profile,wide());
  LinearLayout row=new LinearLayout(this);root.addView(row);button(row,"Baca profil",()->importProfile());button(row,"Lihat / sembunyikan",()->{visible=!visible;int pos=profile.getSelectionStart();profile.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|(visible?InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD:InputType.TYPE_TEXT_VARIATION_PASSWORD));if(pos>=0)profile.setSelection(Math.min(pos,profile.length()));});
  root.addView(label("QTYPE",12));type=new Spinner(this);type.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.LTGRAY));ArrayAdapter<String> types=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,Settings.TYPES);type.setAdapter(types);root.addView(type,wide());
  root.addView(label("RESOLVER DNS",12));resolver=new EditText(this);resolver.setSingleLine();resolver.setTextColor(Color.WHITE);resolver.setTextSize(16);resolver.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);resolver.setText("1.1.1.1:53");root.addView(resolver,wide());
  root.addView(label("MODE SESI (COBA 1 JIKA MODE 2 GAGAL)",12));smux=new Spinner(this);smux.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Mode 2 (bawaan)","Mode 1 (alternatif)"}));root.addView(smux,wide());
  performance=new CheckBox(this);performance.setText("Buffer throughput besar (uji; RAM lebih)");performance.setTextColor(Color.WHITE);performance.setTextSize(13);root.addView(performance,wide());
  LinearLayout storage=new LinearLayout(this);root.addView(storage);button(storage,"Simpan terenkripsi",()->{try{settings().save(this);toast("Tersimpan terenkripsi di HP");}catch(Exception e){toast("Profil atau resolver belum valid");}});button(storage,"Hapus",()->new AlertDialog.Builder(this).setMessage("Hapus akun tersimpan di HP?").setPositiveButton("Hapus",(d,w)->{try{Vault.delete(this);profile.setText("");toast("Akun dihapus");}catch(Exception e){toast("Gagal menghapus akun");}}).setNegativeButton("Batal",null).show());
  connect=new Button(this);connect.setText("SAMBUNGKAN VPN UJI");connect.setTextColor(Color.rgb(12,21,33));connect.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(109,229,187)));root.addView(connect,wide());connect.setOnClickListener(v->{if(TunnelService.active||TunnelService.busy){startService(new Intent(this,TunnelService.class).setAction("stop"));return;}try{settings().save(this);Intent consent=VpnService.prepare(this);if(consent==null)startVPN();else startActivityForResult(consent,77);}catch(Exception e){toast("Tempel profil lalu periksa resolver");}});
  status=label(TunnelService.status,17);root.addView(status);stats=label(TunnelService.diagnostics,13);root.addView(stats);button(root,"Salin diagnostik aman",()->{android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);cb.setPrimaryClip(ClipData.newPlainText("DNS VPN diagnostics","DNS VLESS Lite 0.1.4-test\n"+TunnelService.status+"\n"+TunnelService.diagnostics));toast("Diagnostik disalin tanpa akun");});
  try{Settings s=Settings.load(this);profile.setText(s.uri);resolver.setText(s.resolver);selectType(s.qtype);smux.setSelection(s.smux==1?1:0);performance.setChecked(s.performance);}catch(Exception ignored){}
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},9);
 }
 private void importProfile(){try{DnsProfile p=DnsProfile.parse(Settings.normalize(profile.getText().toString()));resolver.setText(p.resolver);selectType(p.qtype);toast("Profil terbaca. Mode 2 disarankan.");}catch(Exception e){toast("Format profil belum valid");}}
 private void selectType(String q){for(int i=0;i<Settings.TYPES.length;i++)if(Settings.TYPES[i].equals(q)){type.setSelection(i);return;}type.setSelection(0);}
 private Settings settings(){return new Settings(profile.getText().toString(),type.getSelectedItem().toString(),resolver.getText().toString(),smux.getSelectedItemPosition()==1?1:2,performance.isChecked());}
 private void startVPN(){startForegroundService(new Intent(this,TunnelService.class).setAction("start"));}
 @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==77&&result==RESULT_OK)startVPN();}
 @Override protected void onResume(){super.onResume();refresh.post(tick);}
 @Override protected void onPause(){refresh.removeCallbacks(tick);super.onPause();}
 private TextView label(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextColor(Color.rgb(213,224,233));t.setTextSize(size);t.setPadding(0,dp(9),0,dp(8));return t;}
 private void button(LinearLayout row,String name,Runnable action){Button b=new Button(this);b.setText(name);b.setTextSize(12);b.setOnClickListener(v->action.run());row.addView(b,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));if(row.getOrientation()==LinearLayout.VERTICAL)b.setLayoutParams(wide());}
 private LinearLayout.LayoutParams wide(){return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);}
 private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 private void toast(String m){Toast.makeText(this,m,Toast.LENGTH_SHORT).show();}
}
