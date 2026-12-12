package com.privacyswitch.local;
import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import java.util.Collections;

public class MonitorService extends Service {
 static final String CHANNEL="privacy_monitor";
 private static volatile MonitorService instance;
 private HandlerThread thread;
 private Handler worker;
 private volatile boolean running;
 static volatile boolean active;
 static volatile String status="Stopped";
 static volatile String lastExternal="No external app observed yet";
 private String foreground,foregroundClass,eventForeground,urgentPackage;
 private long cursor,urgentUntil,burstUntil,lastSignalTime=-1;
 private int previousMode=-1, eventChecks;
 private long nextEventCheck;
 private String ambiguousPackage;
 private String lastMessage="";
 private BroadcastReceiver wakeReceiver;
 private SharedPreferences prefs;
 private int original=-1;
 private boolean wasLocked;
 private final SharedPreferences.OnSharedPreferenceChangeListener prefListener=(p,key)->{if(Detection.relevant(key))kick();};
 private boolean locked(){PowerManager power=getSystemService(PowerManager.class);KeyguardManager keyguard=getSystemService(KeyguardManager.class);return !power.isInteractive()||keyguard.isKeyguardLocked();}
 private int desired(String pkg){boolean inverse=prefs.getBoolean("inverse",true);return Policy.desired(inverse,prefs.getStringSet(inverse?"normalApps":"maxApps",Collections.emptySet()),pkg);}
 private void kick(){Handler h=worker;if(running&&h!=null)h.post(()->{if(running){h.removeCallbacks(tick);h.post(tick);}});}
 static void signalConnectionChanged(){MonitorService m=instance;if(m!=null){Handler h=m.worker;if(h!=null)h.post(()->{if(!WindowSignalService.connected){m.eventForeground=null;m.ambiguousPackage=null;}m.scheduleEventCheck();m.kick();});}}
 private void scheduleEventCheck(){eventChecks=3;nextEventCheck=0;}
 static void signalWindow(String pkg,boolean real,long eventTime){
  MonitorService m=instance;if(m==null||!m.running)return;
  Handler h=m.worker;if(h==null)return;
  h.post(()->{
   if(!m.running||m.locked()||eventTime<m.lastSignalTime)return;
   int mode=Detection.mode(m);
   if(mode==Detection.USAGE)return;
   m.lastSignalTime=eventTime;
   if(mode==Detection.EVENTS){
    if(m.wasLocked){m.wasLocked=false;m.eventForeground=null;}
    if(real){
     m.eventForeground=pkg;m.ambiguousPackage=null;
     m.foreground=pkg;m.foregroundClass=null;m.cursor=System.currentTimeMillis();
     m.eventChecks=0;
    }else if(!pkg.equals(m.eventForeground)){
     // An unvalidated window is not a foreground-app transition.
     // Resolve it with bounded Usage Access checks, without ongoing polling.
     m.ambiguousPackage=pkg;
     m.scheduleEventCheck();
    }
   }else{
    // Accessibility is a hint, not authority to REDUCE protection.
    // Raise promptly on a real maximum-policy app; confirm normal via Usage Access.
    if(real&&m.desired(pkg)==1){
     m.urgentPackage=pkg;m.urgentUntil=SystemClock.elapsedRealtime()+500;
    }else if(!real&&m.prefs.getBoolean("inverse",true)&&!pkg.equals(m.foreground)){
     m.urgentPackage=pkg;m.urgentUntil=SystemClock.elapsedRealtime()+500;
    }
    m.burstUntil=SystemClock.elapsedRealtime()+400;
   }
   h.removeCallbacks(m.tick);h.post(m.tick);
  });
 }
 private void queryUsage(long now){
  if(cursor>now){foreground=foregroundClass=null;cursor=0;}
  UsageStatsManager us=getSystemService(UsageStatsManager.class);
  long begin=cursor==0?now-60000:Math.max(0,cursor-2000);
  UsageEvents events=us.queryEvents(begin,now+1);
  if(events==null){foreground=foregroundClass=null;}
  else{
   UsageEvents.Event e=new UsageEvents.Event();
   while(events.hasNextEvent()){
    events.getNextEvent(e);
    String pkg=e.getPackageName(),cls=e.getClassName();int type=e.getEventType();
    if(type==UsageEvents.Event.ACTIVITY_RESUMED&&pkg!=null){foreground=pkg;foregroundClass=cls;}
    else if((type==UsageEvents.Event.ACTIVITY_PAUSED||type==UsageEvents.Event.ACTIVITY_STOPPED)&&pkg!=null&&pkg.equals(foreground)&&(cls==null||foregroundClass==null||cls.equals(foregroundClass))){foreground=foregroundClass=null;}
    else if(type==UsageEvents.Event.DEVICE_SHUTDOWN||type==UsageEvents.Event.KEYGUARD_SHOWN){foreground=foregroundClass=null;}
   }
  }
  cursor=now;
 }
 // Query only on startup/unlock or an ambiguous event. Never infer a normal
 // app from an unvalidated accessibility window alone.
 private void verifyEventForeground(long now,long elapsed){
  if(eventChecks<=0||elapsed<nextEventCheck)return;
  if(!Device.usage(this)){eventChecks=0;return;}
  if(cursor>now){foreground=foregroundClass=null;cursor=0;}
  else if(cursor>0&&now-cursor>60000)cursor=now-60000;
  queryUsage(now);
  if(foreground!=null){
   // During a transition, wait for the last sample before overriding a real
   // event with a different app; never lower protection on an early stale sample.
   if(foreground.equals(ambiguousPackage)||eventChecks==1){
    eventForeground=foreground;
    ambiguousPackage=null;
   }
  }else if(eventChecks==1){
   // No activity evidence is not evidence that a dialog changed the app.
   // Preserve the last confirmed app only when no different package is pending.
   if(ambiguousPackage!=null)eventForeground=null;
  }
  eventChecks--;
  nextEventCheck=elapsed+(eventChecks==2?120:350);
 }
 private final Runnable tick=new Runnable(){
 public void run(){
  if(!running)return;
  long delay=500;
  try{
   int mode=Detection.mode(MonitorService.this);
   boolean eventsConnected=WindowSignalService.connected&&Detection.accessibilityEnabled(MonitorService.this);
   if(!Settings.System.canWrite(MonitorService.this)){status="Change system settings permission lost";stopSelf();return;}
   if(mode!=Detection.EVENTS&&!Device.usage(MonitorService.this)){Device.write(MonitorService.this,1);status="Usage Access lost — maximum requested";stopSelf();return;}
   if(mode!=previousMode){foreground=foregroundClass=null;cursor=0;urgentPackage=null;urgentUntil=burstUntil=0;ambiguousPackage=null;eventChecks=0;if(mode!=Detection.EVENTS)eventForeground=null;else scheduleEventCheck();previousMode=mode;}
   long now=System.currentTimeMillis(),elapsed=SystemClock.elapsedRealtime();
   boolean locked=locked();
   String current=null,source;
   int level;
   if(locked){
    foreground=foregroundClass=eventForeground=null;ambiguousPackage=null;eventChecks=0;urgentPackage=null;urgentUntil=burstUntil=0;cursor=now;wasLocked=true;delay=Detection.locked(MonitorService.this);
    level=desired(null);source="Screen locked";
   }else if(mode==Detection.EVENTS){
    if(wasLocked){wasLocked=false;cursor=0;scheduleEventCheck();}
    if(eventsConnected)verifyEventForeground(now,elapsed);
    else{eventForeground=null;ambiguousPackage=null;eventChecks=0;}
    current=eventsConnected?eventForeground:null;
    // Be conservative while a different, unconfirmed window is being checked.
    level=current==null||ambiguousPackage!=null?1:desired(current);
    delay=eventChecks>0?Math.max(20,nextEventCheck-elapsed):5000;
    source=eventsConnected?(eventChecks>0?"Accessibility — checking window":"Accessibility event"):"Accessibility disconnected — maximum requested";
   }else{
    if(wasLocked){foreground=foregroundClass=null;cursor=now-2000;wasLocked=false;}
    queryUsage(now);current=foreground;
    level=desired(current);
    if(mode==Detection.HYBRID){
     delay=eventsConnected?Detection.fallback(MonitorService.this):Math.min(Detection.fallback(MonitorService.this),Detection.poll(MonitorService.this));
     if(urgentPackage!=null&&(urgentPackage.equals(current)||elapsed>=urgentUntil)){urgentPackage=null;urgentUntil=0;}
     if(urgentPackage!=null&&elapsed<urgentUntil)level=1;
     if(elapsed<burstUntil)delay=Math.min(delay,80);
     source=eventsConnected?"Hybrid":"Hybrid — Usage Access fallback";
    }else{delay=Detection.poll(MonitorService.this);source="Usage Access";}
   }
   boolean ok=Device.write(MonitorService.this,level);
   status=source+" · "+(current==null?"No foreground app confirmed":current)+"\nRequested: "+level+" | Actual: "+Device.read(MonitorService.this)+(ok?"":" | WRITE FAILED");
   if(current!=null&&!getPackageName().equals(current))lastExternal=status.replace("\n"," — ");
   String message=ok?"Monitoring active":"Setting write failed";
   if(!message.equals(lastMessage)){getSystemService(NotificationManager.class).notify(1,notification(message));lastMessage=message;}
  }catch(RuntimeException e){foreground=foregroundClass=eventForeground=null;Device.write(MonitorService.this,1);status="Monitoring error: "+e.getClass().getSimpleName();delay=1500;}
  if(running)worker.postDelayed(this,delay);
 }};
 @Override public void onCreate(){super.onCreate();getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL,"Privacy monitoring",NotificationManager.IMPORTANCE_LOW));}
 private Notification notification(String message){
  PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,MonitorService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_lock_lock).setContentTitle("PrivacySwitch").setContentText(message).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open).addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Stop",stop).build()).setVisibility(Notification.VISIBILITY_SECRET).build();
 }
 @Override public int onStartCommand(Intent intent,int flags,int id){
  if(intent!=null&&"STOP".equals(intent.getAction())){Device.prefs(this).edit().putBoolean("monitorRequested",false).apply();stopSelf();return START_NOT_STICKY;}
  if(running)return START_STICKY;
  startForeground(1,notification("Starting monitor"));original=Device.read(this);
  if(original<0||!Detection.ready(this)||!Settings.System.canWrite(this)){status="Unsupported setting or permissions missing";stopSelf();return START_NOT_STICKY;}
  prefs=Device.prefs(this);thread=new HandlerThread("PrivacySwitch-monitor");thread.start();worker=new Handler(thread.getLooper());lastExternal="No external app observed yet";running=active=true;instance=this;
  prefs.registerOnSharedPreferenceChangeListener(prefListener);
  wakeReceiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){kick();}};
  IntentFilter wake=new IntentFilter();wake.addAction(Intent.ACTION_SCREEN_ON);wake.addAction(Intent.ACTION_SCREEN_OFF);wake.addAction(Intent.ACTION_USER_PRESENT);
  if(Build.VERSION.SDK_INT>=33)registerReceiver(wakeReceiver,wake,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(wakeReceiver,wake);
  worker.post(tick);return START_STICKY;
 }
 @Override public void onDestroy(){running=false;if(instance==this)instance=null;if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(prefListener);if(wakeReceiver!=null){unregisterReceiver(wakeReceiver);wakeReceiver=null;}if(worker!=null){worker.removeCallbacks(tick);worker.post(()->{if(original>=0)Device.write(this,original);active=false;status="Stopped — setting: "+Device.read(this);thread.quitSafely();});}else active=false;super.onDestroy();}
 @Override public IBinder onBind(Intent intent){return null;}
}
