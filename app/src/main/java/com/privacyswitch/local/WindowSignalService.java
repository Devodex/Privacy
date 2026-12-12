package com.privacyswitch.local;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.*;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.util.LruCache;

public final class WindowSignalService extends AccessibilityService {
 static volatile boolean connected;
 private final LruCache<String,Boolean> activities=new LruCache<>(256);
 private SharedPreferences prefs;
 private final SharedPreferences.OnSharedPreferenceChangeListener listener=(p,key)->{
  if("detectionMode".equals(key)||"eventMs".equals(key))configure();
 };
 private void configure(){
  AccessibilityServiceInfo info=getServiceInfo();
  if(info==null)return;
  info.eventTypes=Detection.mode(this)==Detection.USAGE?0:AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
  info.notificationTimeout=Detection.timeout(this);
  setServiceInfo(info);
 }
 @Override protected void onServiceConnected(){
  super.onServiceConnected();connected=true;prefs=Device.prefs(this);prefs.registerOnSharedPreferenceChangeListener(listener);configure();MonitorService.signalConnectionChanged();
 }
 @Override public void onAccessibilityEvent(AccessibilityEvent e){
  if(Detection.mode(this)==Detection.USAGE||e.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return;
  CharSequence p=e.getPackageName(),c=e.getClassName();
  if(p==null)return;
  String pkg=p.toString();
  if(pkg.equals("com.android.systemui"))return;
  String ime=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);
  if(ime!=null&&ime.startsWith(pkg+"/"))return;
  boolean real=false;
  if(c!=null){String cls=c.toString();String k=pkg+"/"+cls;Boolean known=activities.get(k);
   if(known==null){try{getPackageManager().getActivityInfo(new ComponentName(pkg,cls),0);known=true;}catch(PackageManager.NameNotFoundException|SecurityException ex){known=false;}activities.put(k,known);}
   real=known;
  }
  // No event text, view hierarchy, gestures or screen content is read.
  MonitorService.signalWindow(pkg,real,e.getEventTime());
 }
 @Override public void onInterrupt(){}
 @Override public void onDestroy(){connected=false;if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(listener);MonitorService.signalConnectionChanged();super.onDestroy();}
}
