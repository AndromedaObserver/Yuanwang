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
    static void plan(Context c,Cycle x){
        if(!enabled(c)||silent(c)||x.held||!x.running())return;
        if(!visible && Build.VERSION.SDK_INT>=29 && !Settings.canDrawOverlays(c)){
            Trace.log(c,"后台无法直接打开时钟，暂用远望提醒");
            return;
        }
        if(!Trace.foregroundUser(c) || c.getSystemService(AudioManager.class).getMode()!=AudioManager.MODE_NORMAL)return;
        boolean start=request(c,x,false);
        boolean end=request(c,x,true);
        if(start||end){
            ReportJob.queue(c,false);
            if(visible)Toast.makeText(c,"请在系统时钟核对"+status(c),Toast.LENGTH_LONG).show();
        }
    }
    static boolean request(Context c,Cycle x,boolean finish){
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
            // Never send the schedule to an arbitrary third-party intent handler.
            ResolveInfo clock=c.getPackageManager().resolveActivity(i,
                PackageManager.MATCH_DEFAULT_ONLY|PackageManager.MATCH_SYSTEM_ONLY);
            if(clock==null || clock.activityInfo==null || "android".equals(clock.activityInfo.packageName))
                throw new ActivityNotFoundException();
            i.setPackage(clock.activityInfo.packageName);
            c.startActivity(i);
            String k=key(finish);
            Bell.prefs(c).edit().putLong(k,due).putInt(k+"Boot",boot).putLong(k+"Wall",wall).apply();
            Trace.log(c,label+" 已向系统时钟发出请求 前台="+visible);
            return true;
        }catch(RuntimeException e){
            Trace.log(c,label+" 系统时钟请求失败，保留远望提醒");
            if(visible)Toast.makeText(c,label+"无法交给系统时钟，改用远望提醒",Toast.LENGTH_SHORT).show();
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
