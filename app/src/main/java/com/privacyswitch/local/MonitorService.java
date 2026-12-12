package com.privacyswitch.local;
import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import java.util.Collections;

public class MonitorService extends Service {
 static final String CHANNEL="privacy_monitor";
 private HandlerThread thread;
 private Handler worker;
 private volatile boolean running;
 static volatile boolean active;
 static volatile String status="Stopped";
 static volatile String lastExternal="No external app observed yet";
 private String foreground,foregroundClass;
 private long cursor;
 private String lastMessage="";
 private BroadcastReceiver wakeReceiver;
 private int original=-1;
 private boolean wasLocked;
 private final Runnable tick=new Runnable(){
 public void run(){
 if(!running)return;
 long delay=500;
 try{
 if(!Device.usage(MonitorService.this)||!Settings.System.canWrite(MonitorService.this)){status="Permission lost";stopSelf();return;}
 PowerManager power=getSystemService(PowerManager.class);
 KeyguardManager keyguard=getSystemService(KeyguardManager.class);
 boolean locked=!power.isInteractive()||keyguard.isKeyguardLocked();
 long now=System.currentTimeMillis();
 if(locked){foreground=foregroundClass=null;cursor=now;wasLocked=true;delay=5000;}
 else{
 if(wasLocked||cursor>now){foreground=foregroundClass=null;cursor=now-2000;}
 wasLocked=false;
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
 }}
 cursor=now;
 }
 SharedPreferences p=Device.prefs(MonitorService.this);
 boolean inverse=p.getBoolean("inverse",true);
 int desired=Policy.desired(inverse,p.getStringSet(inverse?"normalApps":"maxApps",Collections.emptySet()),foreground);
 boolean ok=Device.write(MonitorService.this,desired);
 status=(foreground==null?"No foreground app confirmed":foreground)+"\nRequested: "+desired+" | Actual: "+Device.read(MonitorService.this)+(ok?"":" | WRITE FAILED");
 if(foreground!=null&&!getPackageName().equals(foreground))lastExternal=status.replace("\n"," — ");
 String message=ok?"Monitoring active":"Setting write failed";
 if(!message.equals(lastMessage)){getSystemService(NotificationManager.class).notify(1,notification(message));lastMessage=message;}
 }catch(RuntimeException e){foreground=foregroundClass=null;Device.write(MonitorService.this,Device.prefs(MonitorService.this).getBoolean("inverse",true)?1:0);status="Monitoring error: "+e.getClass().getSimpleName();delay=1500;}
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
 if(original<0||!Device.usage(this)||!Settings.System.canWrite(this)){status="Unsupported setting or permissions missing";stopSelf();return START_NOT_STICKY;}
 thread=new HandlerThread("PrivacySwitch-monitor");thread.start();worker=new Handler(thread.getLooper());lastExternal="No external app observed yet";running=active=true;wakeReceiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){if(running&&worker!=null){worker.post(()->{worker.removeCallbacks(tick);if(running)worker.post(tick);});}}};
 IntentFilter wake=new IntentFilter();wake.addAction(Intent.ACTION_SCREEN_ON);wake.addAction(Intent.ACTION_SCREEN_OFF);wake.addAction(Intent.ACTION_USER_PRESENT);
 if(Build.VERSION.SDK_INT>=33)registerReceiver(wakeReceiver,wake,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(wakeReceiver,wake);
 worker.post(tick);return START_STICKY;
 }
 @Override public void onDestroy(){running=false;if(wakeReceiver!=null){unregisterReceiver(wakeReceiver);wakeReceiver=null;}if(worker!=null){worker.removeCallbacks(tick);worker.post(()->{if(original>=0)Device.write(this,original);active=false;status="Stopped — setting: "+Device.read(this);thread.quitSafely();});}else active=false;super.onDestroy();}
 @Override public IBinder onBind(Intent intent){return null;}
}
