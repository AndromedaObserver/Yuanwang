package cn.yuanwang.eye;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.media.AudioManager;
import android.os.*;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.widget.Toast;
import java.util.Calendar;

// All callers run on the main looper. SET_ALARM has no acknowledgement of creation.
final class SystemClockAlarms {
    static boolean visible;
    static final String MODE="systemAlarms";
    static boolean enabled(Context c){return Bell.prefs(c).getBoolean(MODE,false);}
    static boolean silent(Context c){return "off".equals(Bell.prefs(c).getString("tone",""));}
    static String key(boolean finish){return finish?"sysFinish":"sysStart";}
    static boolean requested(Context c,boolean finish,long due){
        String k=key(finish);
        SharedPreferences p=Bell.prefs(c);
        return Cycle.sameRequest(due,Bell.boot(c),p.getLong(k,0),p.getInt(k+"Boot",-1));
    }
    static void warn(Context c){
        for(boolean finish:new boolean[]{false,true}){
            long due=Bell.prefs(c).getLong(key(finish),0);
            if(due+60000>SystemClock.elapsedRealtime() && requested(c,finish,due)){
                Toast.makeText(c,"请到系统时钟取消不再需要的「远望」闹钟",Toast.LENGTH_LONG).show();
                return;
            }
        }
    }
    static void clear(Context c){
        warn(c);
        Bell.prefs(c).edit().remove(key(false)).remove(key(true)).apply();
    }
    static final String CHOICE="clockActivity";
    static final class Clocks {
        final java.util.Map<String,ActivityInfo> apps=new java.util.LinkedHashMap<>();
        final java.util.Set<String> system=new java.util.HashSet<>();
        String preferred;
        Clocks(Context c){
            PackageManager pm=c.getPackageManager();
            Intent alarm=new Intent(AlarmClock.ACTION_SET_ALARM);
            java.util.Set<String> lists=new java.util.HashSet<>();
            for(ResolveInfo r:pm.queryIntentActivities(new Intent(AlarmClock.ACTION_SHOW_ALARMS),0)){
                ActivityInfo a=r.activityInfo;
                if(a!=null && a.enabled && a.exported)lists.add(a.packageName);
            }
            String chosen=Bell.prefs(c).getString(CHOICE,"");
            ResolveInfo rDefault=pm.resolveActivity(alarm,PackageManager.MATCH_DEFAULT_ONLY);
            ActivityInfo def=rDefault==null?null:rDefault.activityInfo;
            for(ResolveInfo r:pm.queryIntentActivities(alarm,PackageManager.MATCH_DEFAULT_ONLY)){
                ActivityInfo a=r.activityInfo;
                if(a==null || !a.exported || !a.enabled || "android".equals(a.packageName))continue;
                if(a.permission!=null && c.checkSelfPermission(a.permission)!=PackageManager.PERMISSION_GRANTED)continue;
                String id=a.packageName;
                // Preserve an explicit component from 1.5.1.21 while grouping aliases by app.
                ActivityInfo old=apps.get(id);
                if(old==null || (!component(old).equals(chosen) &&
                    (component(a).equals(chosen) || (def!=null && component(a).equals(component(def))))))
                    apps.put(id,a);
                if((a.applicationInfo.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0)
                    system.add(id);
            }
            preferred=ClockChoice.preferred(def==null?null:def.packageName,system,lists);
        }
        static String component(ActivityInfo a){
            return new ComponentName(a.packageName,a.name).flattenToString();
        }
        String selection(Context c){
            String saved=Bell.prefs(c).getString(CHOICE,"");
            ComponentName old=ComponentName.unflattenFromString(saved);
            return old==null?saved:old.getPackageName();
        }
    }
    static void choose(Activity c){
        Clocks clocks;
        try{clocks=new Clocks(c);}
        catch(RuntimeException e){failure(c,"无法读取时钟列表");return;}
        choose(c,clocks,false);
    }
    static void choose(Activity c,Clocks clocks,boolean prompt){
        if(c.isFinishing()||c.isDestroyed())return;
        java.util.List<String> ids=new java.util.ArrayList<>(clocks.apps.keySet());
        if(!prompt)ids.add(0,"");
        String[] labels=new String[ids.size()];
        if(!prompt)labels[0]="自动选择系统时钟";
        for(int i=prompt?0:1;i<labels.length;i++){
            ActivityInfo a=clocks.apps.get(ids.get(i));
            labels[i]=a.applicationInfo.loadLabel(c.getPackageManager())+"\n"+a.packageName;
        }
        android.app.AlertDialog.Builder dialog=new android.app.AlertDialog.Builder(c)
            .setTitle(prompt?"请选择手机自带的时钟，之后自动使用":"选择时钟应用");
        if(clocks.apps.isEmpty())dialog.setTitle("未发现支持设置闹钟的应用");
        dialog.setSingleChoiceItems(labels,ids.indexOf(clocks.selection(c)),(d,i)->{
            Bell.prefs(c).edit().putString(CHOICE,ids.get(i)).apply();
            d.dismiss();
            plan(c,Bell.read(c));
        }).setNegativeButton("返回",null).show();
    }
    static void failure(Context c,String reason){
        Trace.log(c,reason+"，保留远望提醒");
        ReportJob.queue(c,false);
        if(visible)Toast.makeText(c,reason+"，改用远望提醒",Toast.LENGTH_SHORT).show();
    }
    static void plan(Context c,Cycle x){
        if(!enabled(c)||silent(c)||x.held||!x.running())return;
        long now=SystemClock.elapsedRealtime();
        boolean needed=false;
        for(boolean finish:new boolean[]{false,true}){
            long due=x.checkDue(finish);
            if(due-now>=15000 && !requested(c,finish,due))needed=true;
        }
        if(!needed)return;
        if(!visible && Build.VERSION.SDK_INT>=29 && !Settings.canDrawOverlays(c)){
            failure(c,"后台无法直接打开时钟");
            return;
        }
        if(!Trace.foregroundUser(c) || c.getSystemService(AudioManager.class).getMode()!=AudioManager.MODE_NORMAL)return;
        Clocks clocks;
        try{clocks=new Clocks(c);}
        catch(RuntimeException e){failure(c,"无法读取时钟列表");return;}
        String choice=clocks.selection(c);
        String id=ClockChoice.pick(choice,clocks.preferred,clocks.system,clocks.apps.keySet());
        Trace.log(c,"时钟候选="+clocks.apps.size()+" 内置="+clocks.system.size()+" 已选="+(id!=null)+" 手选="+!choice.isEmpty());
        if(id==null){
            if(c instanceof Main && visible && !((Main)c).clockPrompted && !clocks.apps.isEmpty()){
                ((Main)c).clockPrompted=true;
                choose((Main)c,clocks,true);
                ReportJob.queue(c,false);
            }else failure(c,!choice.isEmpty()?"所选时钟不可用":clocks.apps.isEmpty()?"未发现支持设置闹钟的应用":"请在系统闹钟模式中选择时钟应用");
            return;
        }
        ComponentName target=new ComponentName(id,clocks.apps.get(id).name);
        boolean start=request(c,x,false,target);
        boolean end=request(c,x,true,target);
        ReportJob.queue(c,false);
        if(visible)Toast.makeText(c,(start||end)?"请在系统时钟核对"+status(c):"未能设置系统闹钟，改用远望提醒",Toast.LENGTH_LONG).show();
    }
    static boolean request(Context c,Cycle x,boolean finish,ComponentName target){
        long due=x.checkDue(finish);
        int boot=Bell.boot(c);
        if(due<=0 || boot<0 || requested(c,finish,due))return false;
        long wall=Cycle.clockMinute(System.currentTimeMillis(),SystemClock.elapsedRealtime(),due);
        if(wall==0)return false;
        Calendar time=Calendar.getInstance();
        time.setTimeInMillis(wall);
        String label=finish?"远望 · 休息结束":"远望 · 开始休息";
        Intent i=new Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR,time.get(Calendar.HOUR_OF_DAY))
            .putExtra(AlarmClock.EXTRA_MINUTES,time.get(Calendar.MINUTE))
            .putExtra(AlarmClock.EXTRA_MESSAGE,label)
            .putExtra(AlarmClock.EXTRA_VIBRATE,Bell.prefs(c).getBoolean("buzz",true))
            .putExtra(AlarmClock.EXTRA_SKIP_UI,true);
        if(!(c instanceof Activity))i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{
            i.setComponent(target);
            c.startActivity(i);
            String k=key(finish);
            Bell.prefs(c).edit().putLong(k,due).putInt(k+"Boot",boot).putLong(k+"Wall",wall).apply();
            Trace.log(c,label+" 已向系统时钟发出请求 前台="+visible);
            return true;
        }catch(RuntimeException e){
            Trace.log(c,label+" 系统时钟请求失败 "+e.getClass().getSimpleName()+"，保留远望提醒");
            return false;
        }
    }
    static String status(Context c){
        StringBuilder s=new StringBuilder();
        Cycle x=Bell.read(c);
        for(boolean finish:new boolean[]{false,true}){
            long due=x.checkDue(finish);
            if(due<=SystemClock.elapsedRealtime())continue;
            s.append(finish?"\n休息结束　":"\n开始休息　");
            if(requested(c,finish,due)){
                long time=Bell.prefs(c).getLong(key(finish)+"Wall",0);
                s.append("已请求 ").append(new java.text.SimpleDateFormat("HH:mm",java.util.Locale.ROOT)
                    .format(new java.util.Date(time)));
            }else s.append("远望提醒");
        }
        return s.toString();
    }
}
