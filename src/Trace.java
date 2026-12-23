package cn.yuanwang.eye;

import android.app.*;
import android.content.*;
import android.media.AudioManager;
import android.os.*;
import java.util.*;
import java.text.SimpleDateFormat;

// Main looper only. Pass fixed event names and numeric status, never intents, URIs or exception text.
final class Trace {
    static SharedPreferences store(Context c){return c.getSharedPreferences("diagnostics",0);}
    private static boolean switchedAway;
    static void userSwitched(boolean away){switchedAway=away;}
    static boolean foregroundUser(Context c){
        if(Build.VERSION.SDK_INT<31)return !switchedAway;
        try{return c.getSystemService(UserManager.class).isUserForeground();}
        catch(RuntimeException unavailable){return !switchedAway;}
    }
    static String screen(Context c){
        PowerManager p=c.getSystemService(PowerManager.class);
        return (!p.isInteractive()?"熄屏":c.getSystemService(KeyguardManager.class).isKeyguardLocked()?"锁屏":"解锁")
            +(p.isDeviceIdleMode()?" idle":"")+(p.isPowerSaveMode()?" 省电":"")
            +(foregroundUser(c)?"":" 后台用户");
    }
    static void log(Context c,String event){
        try{
            SharedPreferences p=store(c);
            String time=new SimpleDateFormat("MM-dd HH:mm:ss.SSS",Locale.ROOT).format(new Date());
            long sleep=SystemClock.elapsedRealtime()-SystemClock.uptimeMillis();
            long delta=sleep-p.getLong("sleep",sleep);
            String row=time+" "+screen(c)+(delta>100?" 期间休眠ms="+delta:"")+" "+event;
            p.edit().putLong("sleep",sleep).putString("events",TraceBuffer.append(p.getString("events",""),row)).apply();
        }catch(RuntimeException ignored){}
    }
    static String audio(Context c){
        AudioManager a=c.getSystemService(AudioManager.class);
        return "闹钟音量="+a.getStreamVolume(AudioManager.STREAM_ALARM)+"/"+a.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            +" 勿扰过滤="+c.getSystemService(NotificationManager.class).getCurrentInterruptionFilter();
    }
    static String report(Context c,String version){
        PowerManager pm=c.getSystemService(PowerManager.class);
        Cycle x=Bell.read(c);
        return "远望闹钟诊断 · "+version+" · Android API "+Build.VERSION.SDK_INT
            +"\n精确定时="+Bell.exact(c)+" 电池优化豁免="+pm.isIgnoringBatteryOptimizations(c.getPackageName())
            +(Build.VERSION.SDK_INT>=28?" 后台受限="+c.getSystemService(ActivityManager.class).isBackgroundRestricted():"")
            +" 熄屏兼容="+Watch.compatibility(c)
            +"\n"+audio(c)+" 通知="+c.getSystemService(NotificationManager.class).areNotificationsEnabled()
            +"\n计时状态="+x.state+" 剩余毫秒="+x.remaining(SystemClock.elapsedRealtime())
            +"\n"+store(c).getString("events","暂无事件");
    }
}
