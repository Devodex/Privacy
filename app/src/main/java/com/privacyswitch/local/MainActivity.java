package com.privacyswitch.local;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
 private LinearLayout root;
 private TextView status,help,count;
 private Button start,stop;
 private Switch mode;
 private EditText search;
 private Spinner filter,sort,category;
 private ListView list;
 private AppsAdapter adapter;
 private final Map<String,App> apps=new HashMap<>();
 private final ArrayList<App> visible=new ArrayList<>();
 private final android.util.LruCache<String,Drawable> icons=new android.util.LruCache<>(80);
 private final Handler ui=new Handler(Looper.getMainLooper());
 private final java.text.Collator collator=java.text.Collator.getInstance();
 private String testResult="";
 private final Runnable refresh=new Runnable(){public void run(){update();ui.postDelayed(this,1000);}};
 private static final String HISTORY="history:";
 private static final class App {
  final String pkg,name,category;
  App(String p,String n,String c){pkg=p;name=n;category=c;}
 }
 private android.content.SharedPreferences prefs(){return Device.prefs(this);}
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private TextView label(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setPadding(0,dp(4),0,dp(4));return v;}
 private Button button(LinearLayout parent,String text,Runnable f){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setOnClickListener(v->f.run());parent.addView(b);return b;}
 private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private void weight(View v){v.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));}
 private boolean inverse(){return prefs().getBoolean("inverse",true);}
 private String selectionKey(){return inverse()?"normalApps":"maxApps";}
 private Set<String> selected(){return prefs().getStringSet(selectionKey(),Collections.emptySet());}
 private long history(App a){return prefs().getLong(HISTORY+a.pkg,-1);}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(MonitorService.CHANNEL,"Privacy monitoring",NotificationManager.IMPORTANCE_LOW));
  root=column();root.setPadding(dp(16),dp(12),dp(16),dp(12));
  if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,insets)->{
   android.graphics.Insets s=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
   v.setPadding(dp(16)+s.left,dp(12)+s.top,dp(16)+s.right,dp(12)+s.bottom);return insets;});
  setContentView(root);root.requestApplyInsets();
  LinearLayout heading=row();TextView title=label("PrivacySwitch",25);heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));button(heading,"Settings",this::settings);root.addView(heading);
  status=label("",14);status.setTextIsSelectable(true);root.addView(status);
  LinearLayout controls=row();start=button(controls,"Start monitoring",this::startMonitor);weight(start);stop=button(controls,"Stop",this::stopMonitor);weight(stop);root.addView(controls);
  mode=new Switch(this);mode.setText("Inverse mode");mode.setChecked(inverse());root.addView(mode);
  help=label("",13);root.addView(help);
  search=new EditText(this);search.setSingleLine(true);search.setHint("Search apps or package names");root.addView(search);
  loadApps();seedHistory();
  LinearLayout filters=row();
  filter=spinner(filters,new String[]{"All apps","History","Selected"});weight(filter);
  sort=spinner(filters,new String[]{"A to Z","Z to A","Recently toggled"});weight(sort);root.addView(filters);
  LinearLayout categoryRow=row();category=spinner(categoryRow,categoryNames());weight(category);button(categoryRow,"+ Package",this::addPackage);root.addView(categoryRow);
  count=label("",12);root.addView(count);
  list=new ListView(this);adapter=new AppsAdapter();list.setAdapter(adapter);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  AdapterView.OnItemSelectedListener changed=new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int i,long id){renderApps();}public void onNothingSelected(AdapterView<?> p){}};
  filter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int i,long id){if(i==1)sort.setSelection(2);renderApps();}public void onNothingSelected(AdapterView<?> p){}});
  sort.setOnItemSelectedListener(changed);category.setOnItemSelectedListener(changed);
  search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int before,int count){renderApps();}public void afterTextChanged(android.text.Editable e){}});
  mode.setOnCheckedChangeListener((v,checked)->{prefs().edit().putBoolean("inverse",checked).apply();renderApps();});
  renderApps();update();
 }
 private Spinner spinner(LinearLayout parent,String[] values){Spinner s=new Spinner(this);setOptions(s,values);parent.addView(s);return s;}
 private void setOptions(Spinner s,String[] values){ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);}
 private String[] categoryNames(){TreeSet<String> c=new TreeSet<>(collator);c.add("Finance");for(App a:apps.values())c.add(effectiveCategory(a));ArrayList<String> r=new ArrayList<>();r.add("All categories");r.addAll(c);return r.toArray(new String[0]);}
 private String effectiveCategory(App a){String choice=prefs().getString("category:"+a.pkg,"auto");if("finance".equals(choice))return "Finance";if("system".equals(choice))return a.category;return FinanceCategory.matches(a.pkg,a.name)?"Finance":a.category;}
 private void editCategory(App a){new AlertDialog.Builder(this).setTitle("Category: "+a.name).setItems(new String[]{"Automatic","Finance","Original Android category"},(d,w)->{prefs().edit().putString("category:"+a.pkg,new String[]{"auto","finance","system"}[w]).apply();String old=String.valueOf(category.getSelectedItem());String[] names=categoryNames();setOptions(category,names);int i=Arrays.asList(names).indexOf(old);category.setSelection(i<0?0:i);renderApps();}).setNegativeButton("Cancel",null).show();}
 private void openSettings(Intent i){try{startActivity(i);}catch(ActivityNotFoundException e){Toast.makeText(this,"Open this permission manually in Android Settings",Toast.LENGTH_LONG).show();}}
 private void loadApps(){PackageManager pm=getPackageManager();Intent i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);for(ResolveInfo r:pm.queryIntentActivities(i,0)){String p=r.activityInfo.packageName;if(!p.equals(getPackageName())){ApplicationInfo info=r.activityInfo.applicationInfo;CharSequence title=ApplicationInfo.getCategoryTitle(this,info.category);apps.put(p,new App(p,r.loadLabel(pm).toString(),title==null?"Uncategorized":title.toString()));}}
  for(String p:prefs().getStringSet("manual",Collections.emptySet()))addUnknown(p);
  for(String k:new String[]{"normalApps","maxApps"})for(String p:prefs().getStringSet(k,Collections.emptySet()))addUnknown(p);
  for(String key:prefs().getAll().keySet())if(key.startsWith(HISTORY))addUnknown(key.substring(HISTORY.length()));
 }
 private void addUnknown(String p){if(!apps.containsKey(p))apps.put(p,new App(p,p,"Uncategorized"));}
 private void seedHistory(){android.content.SharedPreferences.Editor e=prefs().edit();for(String k:new String[]{"normalApps","maxApps"})for(String p:prefs().getStringSet(k,Collections.emptySet()))if(!prefs().contains(HISTORY+p))e.putLong(HISTORY+p,0);e.apply();}
 private void addPackage(){EditText e=new EditText(this);e.setSingleLine(true);e.setHint("com.example.app");new AlertDialog.Builder(this).setTitle("Add app package").setView(e).setPositiveButton("Add",(d,w)->{String p=e.getText().toString().trim();if(!p.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")){Toast.makeText(this,"Invalid package name",Toast.LENGTH_SHORT).show();return;}addUnknown(p);Set<String>s=new HashSet<>(prefs().getStringSet("manual",Collections.emptySet()));s.add(p);prefs().edit().putStringSet("manual",s).apply();setSelected(p,true);setOptions(category,categoryNames());renderApps();}).setNegativeButton("Cancel",null).show();}
 private void setSelected(String p,boolean checked){String key=selectionKey();Set<String>s=new HashSet<>(prefs().getStringSet(key,Collections.emptySet()));if(checked)s.add(p);else s.remove(p);prefs().edit().putStringSet(key,s).putLong(HISTORY+p,System.currentTimeMillis()).apply();}
 private void renderApps(){if(adapter==null||category==null)return;help.setText(inverse()?"Checked = normal. Unchecked = maximum.":"Checked = maximum. Unchecked = normal.");String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);String c=String.valueOf(category.getSelectedItem());int f=filter.getSelectedItemPosition(),s=sort.getSelectedItemPosition();Set<String> selected=selected();visible.clear();for(App a:apps.values()){if(f==1&&history(a)<0)continue;if(f==2&&!selected.contains(a.pkg))continue;if(!"All categories".equals(c)&&!effectiveCategory(a).equals(c))continue;if(!(a.name+" "+a.pkg).toLowerCase(Locale.ROOT).contains(q))continue;visible.add(a);}
  Comparator<App> alpha=(a,b)->{int x=collator.compare(a.name,b.name);return x==0?a.pkg.compareTo(b.pkg):x;};
  visible.sort(s==2?Comparator.<App>comparingLong(this::history).reversed().thenComparing(alpha):s==1?alpha.reversed():alpha);
  count.setText(visible.size()+" apps · "+selected.size()+" selected · Hold an app to change category");adapter.notifyDataSetChanged();
 }
 private Drawable appIcon(String pkg){Drawable d=icons.get(pkg);if(d==null){try{d=getPackageManager().getApplicationIcon(pkg);}catch(PackageManager.NameNotFoundException e){d=getPackageManager().getDefaultActivityIcon();}icons.put(pkg,d);}return d;}
 private final class AppsAdapter extends BaseAdapter{
  public int getCount(){return visible.size();} public App getItem(int i){return visible.get(i);}public long getItemId(int i){return getItem(i).pkg.hashCode();}
  public View getView(int i,View convert,android.view.ViewGroup parent){
   App a=getItem(i);LinearLayout item=row();item.setPadding(dp(4),dp(7),dp(4),dp(7));ImageView image=new ImageView(MainActivity.this);image.setImageDrawable(appIcon(a.pkg));item.addView(image,new LinearLayout.LayoutParams(dp(42),dp(42)));
   LinearLayout text=column();text.setPadding(dp(12),0,dp(8),0);TextView name=label(a.name,16);name.setMaxLines(2);text.addView(name);TextView detail=label(effectiveCategory(a)+" · "+a.pkg,11);detail.setMaxLines(2);text.addView(detail);item.addView(text,new LinearLayout.LayoutParams(0,-2,1));
   CheckBox box=new CheckBox(MainActivity.this);box.setChecked(selected().contains(a.pkg));box.setContentDescription(a.name);item.addView(box);box.setOnCheckedChangeListener((v,checked)->{setSelected(a.pkg,checked);renderApps();});item.setOnClickListener(v->box.setChecked(!box.isChecked()));item.setOnLongClickListener(v->{editCategory(a);return true;});return item;
  }
 }
 private void settings(){
  ScrollView scroll=new ScrollView(this);LinearLayout panel=column();panel.setPadding(dp(16),dp(8),dp(16),dp(12));scroll.addView(panel);
  Switch boot=new Switch(this);boot.setText("Restart monitoring after reboot");boot.setChecked(prefs().getBoolean("autoBoot",true));panel.addView(boot);boot.setOnCheckedChangeListener((v,checked)->prefs().edit().putBoolean("autoBoot",checked).apply());
  panel.addView(label("Restarts after first unlock only if monitoring was enabled. Android or Samsung battery restrictions can prevent restart.",13));
  button(panel,"Detection mode and switching speeds",this::detectionSettings);
  button(panel,"Hide / show monitoring notification",()->openSettings(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,MonitorService.CHANNEL)));
  button(panel,"App notification permissions",()->openSettings(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));
  panel.addView(label("Android requires a foreground service notification internally; disabling its channel in Settings does not stop monitoring. The Active apps indicator may remain.",13));
  button(panel,"Allow Usage Access",()->openSettings(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
  button(panel,"Allow changing system settings",()->openSettings(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:"+getPackageName()))));
  button(panel,"App battery settings",()->openSettings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));
  TextView diagnostic=label(details(),13);diagnostic.setTextIsSelectable(true);panel.addView(diagnostic);
  Button n=button(panel,"Test normal (0)",()->{test(0);diagnostic.setText(details());});Button m=button(panel,"Test maximum (1)",()->{test(1);diagnostic.setText(details());});n.setEnabled(!MonitorService.active);m.setEnabled(!MonitorService.active);
  button(panel,"Refresh diagnostics",()->diagnostic.setText(details()));
  new AlertDialog.Builder(this).setTitle("PrivacySwitch settings").setView(scroll).setPositiveButton("Done",null).show();
 }
 private void detectionSettings(){
 ScrollView scroll=new ScrollView(this);LinearLayout p=column();p.setPadding(dp(16),dp(8),dp(16),dp(8));scroll.addView(p);
 p.addView(label("Detection method",18));
 RadioGroup methods=new RadioGroup(this);methods.setOrientation(RadioGroup.VERTICAL);p.addView(methods);
 String[] names={"Usage Access only — no accessibility (current method)","Hybrid — events + Usage Access fallback","Accessibility only — event-driven"};
 for(int i=0;i<names.length;i++){RadioButton b=new RadioButton(this);b.setId(700+i);b.setText(names[i]);methods.addView(b);}
 methods.check(700+Detection.mode(this));
 methods.setOnCheckedChangeListener((g,id)->{
  int mode=id-700;if(mode<0||mode>2)return;
  if(mode==Detection.EVENTS)new AlertDialog.Builder(this).setTitle("Accessibility-only limitations").setMessage("This mode does not continuously poll foreground apps. If Usage Access is granted, it briefly verifies ambiguous windows and startup/unlock events. If no window event arrives, switching can still be missed. Hybrid is recommended for banking if that happens.").setPositiveButton("Use anyway",(d,w)->prefs().edit().putInt("detectionMode",mode).apply()).setNegativeButton("Cancel",(d,w)->methods.check(700+Detection.mode(this))).show();
  else prefs().edit().putInt("detectionMode",mode).apply();
 });
 p.addView(label("Accessibility is optional. Only window package/class metadata is used. No screen content, text, taps or gestures are read or performed.",13));
 button(p,"Enable / disable Accessibility service",()->openSettings(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
 button(p,"Allow Usage Access",()->openSettings(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
 p.addView(label("Usage-only polling interval",16));speed(p,"usageMs",500,Detection.POLL);
 p.addView(label("Hybrid fallback polling interval",16));speed(p,"hybridMs",500,Detection.FALLBACK);
 p.addView(label("Accessibility event timeout (Hybrid / Accessibility)",16));speed(p,"eventMs",100,Detection.TIMEOUT);
 p.addView(label("Screen-locked check interval (all modes)",16));speed(p,"lockedMs",5000,Detection.LOCKED);
 p.addView(label("Hybrid wakes immediately on a window event and briefly checks faster. Accessibility mode optionally verifies ambiguous windows with short Usage Access checks, without continuous polling. Lower polling intervals use more battery. Accessibility timeout is not guaranteed switching latency. The screen-wake listener checks immediately.",13));
 new AlertDialog.Builder(this).setTitle("Switching performance").setView(scroll).setPositiveButton("Done",null).show();
 }
 private void speed(LinearLayout p,String key,int fallback,int[] values){
 String[] labels=new String[values.length];int index=0,chosen=Detection.choice(this,key,fallback,values);
 for(int i=0;i<values.length;i++){labels[i]=values[i]>=1000?(values[i]/1000.0)+" s":values[i]+" ms";if(values[i]==chosen)index=i;}
 Spinner s=spinner(p,labels);s.setSelection(index);s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> parent,View v,int i,long id){prefs().edit().putInt(key,values[i]).apply();}public void onNothingSelected(AdapterView<?> p){}});
 }
 private String details(){return "Detection: "+Detection.label(this)+"\nAccessibility: "+(WindowSignalService.connected?"Connected":Detection.accessibilityEnabled(this)?"Enabled, connecting":"Disabled")+"\nUsage Access: "+(Device.usage(this)?"Granted":"Missing")+"\nChange system settings: "+(Settings.System.canWrite(this)?"Granted":"Missing")+"\nSamsung level: "+Device.read(this)+" (0 normal, 1 maximum, -1 unavailable)\n"+MonitorService.status+"\nLast observed external app: "+MonitorService.lastExternal+(testResult.isEmpty()?"":"\n"+testResult);}
 private void test(int v){if(MonitorService.active)return;boolean ok=Device.write(this,v);testResult="Manual test: requested "+v+", read "+Device.read(this)+(ok?" (OK)":" (FAILED)");update();}
 private void startMonitor(){if(!Detection.ready(this)||!Settings.System.canWrite(this)||Device.read(this)<0){Toast.makeText(this,"Grant the chosen detection permission and change-system-settings permission",Toast.LENGTH_LONG).show();return;}prefs().edit().putBoolean("monitorRequested",true).apply();try{startForegroundService(new Intent(this,MonitorService.class));}catch(RuntimeException e){prefs().edit().putBoolean("monitorRequested",false).apply();testResult="Start failed: "+e.getClass().getSimpleName();update();}}
 private void stopMonitor(){prefs().edit().putBoolean("monitorRequested",false).apply();stopService(new Intent(this,MonitorService.class));}
 private void update(){boolean active=MonitorService.active;int level=Device.read(this);status.setText((active?"Monitoring active":"Monitoring stopped")+" · "+(level==1?"Maximum":level==0?"Normal":"Unavailable")+"\n"+(Detection.ready(this)&&Settings.System.canWrite(this)?MonitorService.status:"Grant the required permissions in Settings"));start.setEnabled(!active);stop.setEnabled(active||prefs().getBoolean("monitorRequested",false));}
 @Override protected void onResume(){super.onResume();ui.removeCallbacks(refresh);ui.post(refresh);}
 @Override protected void onPause(){ui.removeCallbacks(refresh);super.onPause();}
}
