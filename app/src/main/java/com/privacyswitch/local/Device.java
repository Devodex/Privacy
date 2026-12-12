package com.privacyswitch.local;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Process;
import android.provider.Settings;
final class Device {
 static final String KEY="privacy_display_level";
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("settings",Context.MODE_PRIVATE);}
 static boolean usage(Context c){AppOpsManager a=c.getSystemService(AppOpsManager.class);return a!=null&&a.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;}
 static int read(Context c){try{return Settings.System.getInt(c.getContentResolver(),KEY,-1);}catch(RuntimeException e){return -1;}}
 static boolean write(Context c,int v){try{int current=read(c);if(current<0)return false;if(current==v)return true;if(!Settings.System.canWrite(c))return false;return (Settings.System.putInt(c.getContentResolver(),KEY,v)&&read(c)==v);}catch(RuntimeException e){return false;}}
}
