package com.privacyswitch.local;
import android.content.*;
import android.provider.Settings;
public final class BootReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context c,Intent i){
  if(!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())&&!Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction()))return;
  if(!Device.prefs(c).getBoolean("autoBoot",true)||!Device.prefs(c).getBoolean("monitorRequested",false))return;
  if(!Detection.ready(c)||!Settings.System.canWrite(c)||Device.read(c)<0)return;
  try{c.startForegroundService(new Intent(c,MonitorService.class));}
  catch(RuntimeException e){android.util.Log.w("PrivacySwitch","Automatic restart blocked",e);}
 }
}
