package sk.teswear.ble;
import android.Manifest;
import android.annotation.SuppressLint;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import java.util.concurrent.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import bridge.Bridge;
import bridge.Client;

/** Authenticated command-session diagnostic; no passive authorization or vehicle state changes. */
@SuppressLint("MissingPermission")
public final class PassiveService extends Service {
 static final String STOP="sk.teswear.ble.STOP_PASSIVE",PREF="passive",CHANNEL="passive_key";
 static volatile boolean running,requested;
 static volatile String message="Vypnuté";
 static volatile String summary="Bez výsledku";
 private final AtomicInteger frames=new AtomicInteger(), requests=new AtomicInteger(), handles=new AtomicInteger();
 private volatile boolean verified;
 private void updateSummary(){summary="Relácia: "+(verified?"overená":"neoverená")+" | Správy: "+frames.get()+" | Auth: "+requests.get()+" | Kľučka: "+handles.get();}
 private final Handler main=new Handler(Looper.getMainLooper());
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private volatile boolean active;
 private volatile BleLink link;
 private String vin;
 static boolean secure(Context c){KeyguardManager k=c.getSystemService(KeyguardManager.class);return k!=null&&k.isDeviceSecure()&&!k.isDeviceLocked();}
 static boolean allowedPermissions(Context c){return Build.VERSION.SDK_INT>=31&&c.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)==PackageManager.PERMISSION_GRANTED&&c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;}
 static void disable(Context c){requested=false;running=false;message="Vypnuté";RadioGate.EPOCH.incrementAndGet();c.stopService(new Intent(c,PassiveService.class));}
 @Override public IBinder onBind(Intent i){return null;}
 @Override public void onCreate(){super.onCreate();getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL,"Phone Key – diagnostika",NotificationManager.IMPORTANCE_LOW));}
 private Notification notification(){PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,PassiveService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_lock_idle_lock).setContentTitle("TesWear • diagnostika Phone Key").setContentText(message).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Vypnúť",stop).build()).build();}
 private void report(String text){main.post(()->{if(active&&requested){message=text;getSystemService(NotificationManager.class).notify(42,notification());}});}
 private boolean allowed(){return active&&requested&&secure(this)&&allowedPermissions(this);}
 @Override public int onStartCommand(Intent i,int flags,int id){
  if(i==null||STOP.equals(i.getAction())||!requested){disable(this);stopSelf();return START_NOT_STICKY;}
  if(active)return START_NOT_STICKY;
  message="Spúšťam diagnostiku (bez odomykania)";startForeground(42,notification());vin=i.getStringExtra("vin");
  if(vin==null||!vin.matches("[A-HJ-NPR-Z0-9]{17}")||!secure(this)||!allowedPermissions(this)||!getSharedPreferences(PREF,0).getBoolean("verified."+vin,false)){requested=false;message="Chýba overený kľúč alebo povolenie";stopSelf();return START_NOT_STICKY;}
  frames.set(0);requests.set(0);handles.set(0);verified=false;updateSummary();active=true;running=true;worker.execute(this::loop);main.postDelayed(check,1000);return START_NOT_STICKY;
 }
 private final Runnable check=new Runnable(){public void run(){if(!active)return;if(!allowed()){disable(PassiveService.this);return;}main.postDelayed(this,1000);}};
 private void loop(){while(allowed()){
  BleLink current=new BleLink(this);link=current;Client client=null;verified=false;updateSummary();
  current.guard(()->allowed()&&!verified);
  current.observe(b->{frames.incrementAndGet();String description=PassiveRequest.describe(b);if(description!=null){requests.incrementAndGet();if(description.startsWith("Kľučka"))handles.incrementAndGet();report("Prijatá požiadavka: "+description+" (bez odpovede)");}updateSummary();});
  try{report("Hľadám vozidlo • test relácie");
   byte[] secret=new KeyVault(this).loadOrCreate(vin);try{client=Bridge.newClient(vin,secret,current);}finally{Arrays.fill(secret,(byte)0);}
   current.attach(client);current.connect(vin);if(!allowed())break;
   report("BLE pripojené • overujem reláciu");client.run("verify");verified=true;updateSummary();
   report("Relácia overená • čakám na požiadavku (bez odomykania)");
   while(allowed()&&current.isReady())Thread.sleep(500);
  }catch(InterruptedException e){Thread.currentThread().interrupt();break;}
  catch(Exception e){report("Relácia nedostupná • opakujem");}
  finally{current.close();if(client!=null)client.close();if(link==current)link=null;}
  if(allowed())try{Thread.sleep(3000);}catch(InterruptedException e){Thread.currentThread().interrupt();break;}
 }}
 @Override public void onDestroy(){active=false;requested=false;running=false;main.removeCallbacks(check);BleLink l=link;if(l!=null)l.close();worker.shutdownNow();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
