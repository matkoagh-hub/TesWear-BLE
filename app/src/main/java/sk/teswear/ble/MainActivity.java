package sk.teswear.ble;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import bridge.Bridge;
import bridge.Client;

public final class MainActivity extends Activity {
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final ArrayList<Button> controls=new ArrayList<>();
 private TextView status; private EditText vinField; private String activeVin; private Client client; private BleLink link; private boolean busy; private volatile boolean visible;
 private Switch passive; private TextView passiveState; private boolean syncing;
 private final Handler ui=new Handler(Looper.getMainLooper());
 private final Runnable refresh=new Runnable(){public void run(){syncPassive();ui.postDelayed(this,1000);}};
 private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(Color.BLACK);LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setGravity(Gravity.CENTER_HORIZONTAL);root.setPadding(dp(20),dp(26),dp(20),dp(35));scroll.addView(root);
  TextView title=new TextView(this);title.setText("TesWear BLE");title.setTextColor(Color.WHITE);title.setTextSize(20);title.setTypeface(null,Typeface.BOLD);title.setGravity(Gravity.CENTER);root.addView(title);
  status=new TextView(this);status.setGravity(Gravity.CENTER);status.setTextSize(13);status.setTextColor(Color.rgb(160,205,255));status.setText("Offline • iba Bluetooth");root.addView(status,new LinearLayout.LayoutParams(-1,-2));
  vinField=new EditText(this);vinField.setSingleLine(true);vinField.setTextSize(13);vinField.setHint("VIN (17 znakov)");vinField.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);vinField.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(17)});vinField.setText(getPreferences(0).getString("vin",""));root.addView(vinField,new LinearLayout.LayoutParams(-1,-2));
  passive=new Switch(this);passive.setText("Phone Key – test");passive.setTextSize(15);passive.setTextColor(Color.WHITE);root.addView(passive,new LinearLayout.LayoutParams(-1,-2));
  passiveState=new TextView(this);passiveState.setGravity(Gravity.CENTER);passiveState.setTextSize(11);passiveState.setTextColor(Color.LTGRAY);root.addView(passiveState,new LinearLayout.LayoutParams(-1,-2));
  passive.setOnCheckedChangeListener((button,on)->{if(!syncing){if(on)enablePassive();else PassiveService.disable(this);syncPassive();}});syncPassive();
  add(root,"Pridať kľúč","pair",true);add(root,"Overiť kľúč","verify",false);
  row(root,"Odomknúť","unlock","Zamknúť","lock");add(root,"Povoliť jazdu","drive",true);row(root,"Frunk","frunk","Kufor","trunk");add(root,"Nabíjací port","charge",true);add(root,"Zobudiť auto","wake",false);
  TextView info=new TextView(this);info.setText("Vozidlo musí schváliť nový kľúč kartou. Pri testovaní maj originálnu kartu pri sebe.");info.setTextSize(11);info.setTextColor(Color.LTGRAY);info.setGravity(Gravity.CENTER);root.addView(info);setContentView(scroll);
 }
 private void syncPassive(){if(passive==null)return;syncing=true;passive.setChecked(PassiveService.requested);passiveState.setText(PassiveService.message+"\n"+PassiveService.summary);vinField.setEnabled(!PassiveService.requested&&!busy);passive.setEnabled(!busy);syncing=false;}
 private void enablePassive(){
  if(!permitted()){requestPermissions(permissions(),7);show("Povoľ BLE a potom zapni pasívny kľúč.");return;}
  if(Build.VERSION.SDK_INT<31){show("Pasívny režim vyžaduje Wear OS s Android 12 alebo novším.");return;}
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},8);show("Povoľ upozornenia a zapni pasívny kľúč znova.");return;}
  String vin=vinField.getText().toString().trim().toUpperCase(Locale.ROOT);
  if(!PassiveService.secure(this)){show("Odomkni hodinky s PIN-om.");return;}
  if(!vin.matches("[A-HJ-NPR-Z0-9]{17}")||!getSharedPreferences(PassiveService.PREF,0).getBoolean("verified."+vin,false)){show("Najskôr pridaj a over kľúč vozidla.");return;}
  new AlertDialog.Builder(this).setTitle("Phone Key – diagnostika").setMessage("Tento test otvorí overenú reláciu a prijíma požiadavky vozidla. Zatiaľ NEODOMYKÁ, NEZAMYKÁ ani nepovoľuje jazdu. Maj originálnu kartu pri sebe. Zapnúť diagnostiku?").setNegativeButton("Nie",(d,w)->syncPassive()).setPositiveButton("Zapnúť",(d,w)->{if(!visible||!PassiveService.secure(this))return;PassiveService.requested=true;PassiveService.message="Spúšťam…";try{startForegroundService(new Intent(this,PassiveService.class).putExtra("vin",vin));}catch(Exception e){PassiveService.disable(this);show("Službu sa nepodarilo spustiť: "+e.getMessage());}syncPassive();}).show();
 }
 private void row(LinearLayout root,String a,String aa,String b,String bb){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);root.addView(r,new LinearLayout.LayoutParams(-1,-2));button(r,a,aa,false,new LinearLayout.LayoutParams(0,-2,1));button(r,b,bb,false,new LinearLayout.LayoutParams(0,-2,1));}
 private void add(LinearLayout r,String text,String act,boolean confirm){button(r,text,act,confirm,new LinearLayout.LayoutParams(-1,-2));}
 private void button(LinearLayout r,String text,String act,boolean confirm,LinearLayout.LayoutParams p){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(13);b.setMinHeight(dp(44));b.setOnClickListener(v->{if(confirm)new AlertDialog.Builder(this).setTitle(text).setMessage(act.equals("pair")?"Priprav originálnu kartu a potvrď pridanie v aute.":"Potvrdiť príkaz pre vozidlo?").setNegativeButton("Nie",null).setPositiveButton("Áno",(d,w)->run(act)).show();else run(act);});controls.add(b);r.addView(b,p);}
 private String[] permissions(){return Build.VERSION.SDK_INT>=31?new String[]{Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT}:new String[]{Manifest.permission.ACCESS_FINE_LOCATION};}
 private boolean permitted(){for(String p:permissions())if(checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)return false;return true;}
 private void show(String msg){status.setText(msg);}
 private void setBusy(boolean b){busy=b;for(Button v:controls)v.setEnabled(!b);syncPassive();}
 private void run(String action){if(busy)return;if(!permitted()){requestPermissions(permissions(),7);show("Povoľ zariadenia v okolí, potom zopakuj príkaz.");return;}
  KeyguardManager km=getSystemService(KeyguardManager.class);if(km==null||!km.isDeviceSecure()||km.isDeviceLocked()){show("Nastav PIN/zámok hodiniek a odomkni ich.");return;}
  String vin=vinField.getText().toString().trim().toUpperCase(Locale.ROOT);if(!vin.matches("[A-HJ-NPR-Z0-9]{17}")){show("Zadaj platný 17-miestny VIN.");return;}
  if(PassiveService.requested){show("Pred ručným príkazom vypni diagnostiku Phone Key.");return;}
  if(action.equals("pair"))getSharedPreferences(PassiveService.PREF,0).edit().remove("verified."+vin).apply();
  RadioGate.outcome="";RadioGate.manual=true;RadioGate.EPOCH.incrementAndGet();getPreferences(0).edit().putString("vin",vin).apply();setBusy(true);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);show("Pripájam sa cez BLE…");
  worker.execute(()->{String result; synchronized(RadioGate.LOCK){try{if(!visible)throw new IllegalStateException("Aplikácia už nie je otvorená");if(link==null||!link.isReady()||!vin.equals(activeVin)){disconnect();byte[] secret=new KeyVault(this).loadOrCreate(vin);try{link=new BleLink(this);client=Bridge.newClient(vin,secret,link);link.attach(client);link.connect(vin);activeVin=vin;}finally{Arrays.fill(secret,(byte)0);}}
   if(!visible)throw new IllegalStateException("Aplikácia už nie je otvorená");String reply=client.run(action);RadioGate.outcome=action;if(action.equals("verify"))getSharedPreferences(PassiveService.PREF,0).edit().putBoolean("verified."+vin,true).apply();result=action.equals("pair")?"Žiadosť odoslaná. Prilož kartu, potvrď v aute a potom daj Overiť kľúč.":"verify".equals(action)?"Kľúč overený vozidlom.":"Vozidlo potvrdilo: "+reply;
  }catch(Exception e){result="Nepotvrdené: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());disconnect();}finally{if(!action.equals("pair"))disconnect();RadioGate.EPOCH.incrementAndGet();RadioGate.manual=false;}}String msg=result;runOnUiThread(()->{if(!isDestroyed()){show(msg);setBusy(false);if(!action.equals("pair")||msg.startsWith("Nepotvrdené"))getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}});});
 }
 private void disconnect(){BleLink l=link;Client c=client;link=null;client=null;activeVin=null;if(l!=null)l.close();if(c!=null)c.close();}
 @Override protected void onStart(){super.onStart();visible=true;ui.post(refresh);}
 @Override protected void onStop(){visible=false;ui.removeCallbacks(refresh);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);worker.execute(()->{synchronized(RadioGate.LOCK){disconnect();}});super.onStop();}
 @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
}
