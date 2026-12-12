package com.privacyswitch.local;
import android.content.Context;
import android.content.ComponentName;
import android.content.SharedPreferences;
import android.provider.Settings;

final class Detection {
 static final int USAGE=0, HYBRID=1, EVENTS=2;
 static final int[] POLL={50,100,200,250,500,1000,2000};
 static final int[] FALLBACK={100,200,250,500,1000,2000,5000};
 static final int[] TIMEOUT={0,25,50,100,200,500};
 static final int[] LOCKED={5000,15000,30000,60000};
 static int mode(Context c){int v=Device.prefs(c).getInt("detectionMode",USAGE);return v>=USAGE&&v<=EVENTS?v:USAGE;}
 static int choice(Context c,String key,int fallback,int[] choices){int n=Device.prefs(c).getInt(key,fallback);for(int v:choices)if(v==n)return n;return fallback;}
 static int poll(Context c){return choice(c,"usageMs",500,POLL);}
 static int fallback(Context c){return choice(c,"hybridMs",500,FALLBACK);}
 static int timeout(Context c){return choice(c,"eventMs",100,TIMEOUT);}
 static int locked(Context c){return choice(c,"lockedMs",5000,LOCKED);}
 static String label(Context c){switch(mode(c)){case HYBRID:return "Hybrid";case EVENTS:return "Accessibility only";default:return "Usage Access";}}
 static boolean accessibilityEnabled(Context c){
  String raw=Settings.Secure.getString(c.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
  if(raw==null)return false;
  ComponentName target=new ComponentName(c,WindowSignalService.class);
  for(String part:raw.split(":"))if(target.equals(ComponentName.unflattenFromString(part)))return true;
  return false;
 }
 static boolean ready(Context c){return mode(c)==EVENTS?accessibilityEnabled(c):Device.usage(c);}
 static boolean relevant(String key){return "detectionMode".equals(key)||"usageMs".equals(key)||"hybridMs".equals(key)||"eventMs".equals(key)||"lockedMs".equals(key)||"inverse".equals(key)||"normalApps".equals(key)||"maxApps".equals(key);}
}
