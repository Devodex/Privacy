package com.privacyswitch.local;
import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
 private LinearLayout root,list;
 private TextView status,help;
 private Switch mode;
 private Button start,stop,testNormal,testMax;
 private EditText search;
 private final Map<String,String> apps=new TreeMap<>();
 private final Handler ui=new Handler(Looper.getMainLooper());
 private String testResult="";
 private final Runnable refresh=new Runnable(){public void run(){update();ui.postDelayed(this,750);}};
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private TextView label(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setPadding(0,dp(6),0,dp(6));return v;}
 private Button button(String text,Runnable f){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setOnClickListener(v->f.run());root.addView(b);return b;}
 private boolean inverse(){return Device.prefs(this).getBoolean("inverse",true);}
 private String selectionKey(){return inverse()?"normalApps":"maxApps";}
 @Override public void onCreate(Bundle b){
 super.onCreate(b);
 ScrollView scroll=new ScrollView(this);root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(40),dp(20),dp(40));scroll.addView(root);setContentView(scroll);
 root.addView(label("PrivacySwitch",28));root.addView(label("Samsung hardware privacy intensity — experimental",15));
 status=label("",15);status.setTextIsSelectable(true);root.addView(status);
 button("1. Allow Usage Access",()->openSettings(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
 button("2. Allow changing system settings",()->openSettings(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:"+getPackageName()))));
 root.addView(label("3. Test the setting with monitoring stopped",17));
 testNormal=button("Test: normal (0)",()->test(0));testMax=button("Test: maximum (1)",()->test(1));
 mode=new Switch(this);mode.setText("Inverse mode — maximum by default");mode.setChecked(inverse());root.addView(mode);
 mode.setOnCheckedChangeListener((v,checked)->{Device.prefs(this).edit().putBoolean("inverse",checked).apply();renderApps();});
 help=label("",15);root.addView(help);
 start=button("Start monitoring",this::startMonitor);stop=button("Stop and restore previous level",()->stopService(new Intent(this,MonitorService.class)));
 root.addView(label("Select apps",20));search=new EditText(this);search.setSingleLine(true);search.setHint("Search apps or package names");root.addView(search);
 search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int before,int count){renderApps();}public void afterTextChanged(android.text.Editable e){}});
 button("Add package manually",this::addPackage);list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);root.addView(list);loadApps();renderApps();update();
 }
 private void openSettings(Intent i){try{startActivity(i);}catch(ActivityNotFoundException e){Toast.makeText(this,"Open the permission manually in Settings",Toast.LENGTH_LONG).show();}}
 private void loadApps(){PackageManager pm=getPackageManager();Intent i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);for(ResolveInfo r:pm.queryIntentActivities(i,0)){String pkg=r.activityInfo.packageName;if(!pkg.equals(getPackageName()))apps.put(pkg,r.loadLabel(pm).toString());}apps.putIfAbsent("com.bankid.bus","BankID (package candidate)");}
 private void addPackage(){EditText e=new EditText(this);e.setSingleLine(true);e.setHint("com.example.app");new android.app.AlertDialog.Builder(this).setTitle("Add app package").setView(e).setPositiveButton("Add",(d,w)->{String p=e.getText().toString().trim();if(!p.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")){Toast.makeText(this,"Invalid package name",Toast.LENGTH_SHORT).show();return;}apps.putIfAbsent(p,p);Set<String>s=new HashSet<>(Device.prefs(this).getStringSet("manual",Collections.emptySet()));s.add(p);Device.prefs(this).edit().putStringSet("manual",s).apply();setSelected(p,true);renderApps();}).setNegativeButton("Cancel",null).show();}
 private void setSelected(String p,boolean checked){String key=selectionKey();Set<String>s=new HashSet<>(Device.prefs(this).getStringSet(key,Collections.emptySet()));if(checked)s.add(p);else s.remove(p);Device.prefs(this).edit().putStringSet(key,s).apply();}
 private void renderApps(){if(list==null||search==null)return;help.setText(inverse()?"Selected apps use NORMAL privacy. Everything else uses MAXIMUM.":"Selected apps use MAXIMUM privacy. Everything else uses NORMAL.");for(String p:Device.prefs(this).getStringSet("manual",Collections.emptySet()))apps.putIfAbsent(p,p);Set<String>selected=Device.prefs(this).getStringSet(selectionKey(),Collections.emptySet());for(String p:selected)apps.putIfAbsent(p,p);String q=search.getText().toString().toLowerCase(Locale.ROOT);List<Map.Entry<String,String>>sorted=new ArrayList<>(apps.entrySet());sorted.sort(Comparator.comparing(e->e.getValue().toLowerCase(Locale.ROOT)));list.removeAllViews();for(Map.Entry<String,String>a:sorted){String p=a.getKey();if(!(a.getValue()+" "+p).toLowerCase(Locale.ROOT).contains(q))continue;CheckBox c=new CheckBox(this);c.setText(a.getValue()+"\n"+p);c.setChecked(selected.contains(p));c.setPadding(0,dp(6),0,dp(6));c.setOnCheckedChangeListener((v,checked)->setSelected(p,checked));list.addView(c);}}
 private void test(int v){if(MonitorService.active)return;boolean ok=Device.write(this,v);testResult="Manual test: requested "+v+", read "+Device.read(this)+(ok?" (OK)":" (FAILED)");update();}
 private void startMonitor(){if(!Device.usage(this)||!Settings.System.canWrite(this)||Device.read(this)<0){Toast.makeText(this,"Grant both permissions and confirm Samsung setting is available",Toast.LENGTH_LONG).show();return;}if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1);try{startForegroundService(new Intent(this,MonitorService.class));}catch(RuntimeException e){testResult="Start failed: "+e.getClass().getSimpleName();update();}}
 private void update(){boolean active=MonitorService.active;status.setText("Usage Access: "+(Device.usage(this)?"Granted":"Missing")+"\nChange system settings: "+(Settings.System.canWrite(this)?"Granted":"Missing")+"\nSamsung level: "+Device.read(this)+" (0 normal, 1 maximum, -1 unavailable)\n"+MonitorService.status+"\nLast observed external app: "+MonitorService.lastExternal+(testResult.isEmpty()?"":"\n"+testResult));start.setEnabled(!active);stop.setEnabled(active);testNormal.setEnabled(!active);testMax.setEnabled(!active);}
 @Override protected void onResume(){super.onResume();ui.removeCallbacks(refresh);ui.post(refresh);}
 @Override protected void onPause(){ui.removeCallbacks(refresh);super.onPause();}
}
