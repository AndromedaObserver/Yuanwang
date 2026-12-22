package cn.yuanwang.eye;
import android.app.*;
import android.content.*;
import android.os.*;
import android.media.AudioManager;
import android.provider.Settings;
import java.text.SimpleDateFormat;
import java.util.*;

public class Bell extends BroadcastReceiver {
    static final String CHANNEL="break_visual", TRACK="timer";
    static String today(){return new SimpleDateFormat("yyyyMMdd",Locale.US).format(new Date());}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("eye",0);}
    static int boot(Context c){return Settings.Global.getInt(c.getContentResolver(),"boot_count",-1);}
    static Cycle read(Context c){
        SharedPreferences p=prefs(c);
        Cycle x=new Cycle();
        x.state=p.getInt("state",0);
        x.end=p.getLong("end",0);
        x.left=p.getLong("left",0);
        x.held=p.getBoolean("held",false);
        if(x.running() && p.getInt("boot",-1)!=boot(c)){
            x.start(SystemClock.elapsedRealtime());
        }
        return x;
    }
    static void save(Context c,Cycle x){
        prefs(c).edit().putInt("state",x.state).putLong("end",x.end).putLong("left",x.left)
            .putBoolean("held",x.held).putInt("boot",boot(c)).apply();
    }
    static final String BOUNDARY="cn.yuanwang.eye.BOUNDARY";
    static final String TEST="cn.yuanwang.eye.TEST";
    static PendingIntent receiver(Context c,String action){
        return PendingIntent.getBroadcast(c,0,new Intent(c,Bell.class).setAction(action)
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),PendingIntent.FLAG_IMMUTABLE);
    }
    static boolean exact(Context c){
        return Build.VERSION.SDK_INT<31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }
    static void schedule(Context c,Cycle x){
        AlarmManager am=c.getSystemService(AlarmManager.class);
        PendingIntent fire=receiver(c,BOUNDARY);
        if(!x.running()||x.held){am.cancel(fire);am.cancel(serviceAlarm(c,BOUNDARY));return;}
        if(scheduleExact(c,BOUNDARY,x.end))return;
        am.cancel(serviceAlarm(c,BOUNDARY));
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,x.end,fire);
    }
    static PendingIntent serviceAlarm(Context c,String action){
        return PendingIntent.getForegroundService(c,0,new Intent(c,Watch.class).setAction(action),
            PendingIntent.FLAG_IMMUTABLE);
    }
    static boolean scheduleExact(Context c,String action,long end){
        if(!exact(c))return false;
        PendingIntent open=PendingIntent.getActivity(c,1,new Intent(c,Main.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
        long wall=System.currentTimeMillis()+Math.max(1,end-SystemClock.elapsedRealtime());
        try{
            AlarmManager am=c.getSystemService(AlarmManager.class);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(wall,open),receiver(c,action));
            if(TEST.equals(action))prefs(c).edit().putLong("testDue",end).apply();
            // A different clock and delivery path cover a missed broadcast.
            try{am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                end+4000,serviceAlarm(c,action));}catch(SecurityException ignored){}
            return true;
        }catch(SecurityException denied){return false;}
    }
    // Activity, service and alarm receiver all run on the main looper.
    static boolean advance(Context c,Cycle x,long now){
        int before=x.state;
        boolean wasHeld=x.held;
        long oldEnd=x.end;
        int completed=x.tick(now,c.getSystemService(AudioManager.class).getMode()!=AudioManager.MODE_NORMAL);
        if(before==x.state&&wasHeld==x.held&&oldEnd==x.end)return false;
        if(completed>0){
            Calendar midnight=Calendar.getInstance();
            long wall=midnight.getTimeInMillis();
            midnight.set(Calendar.HOUR_OF_DAY,0);
            midnight.set(Calendar.MINUTE,0);
            midnight.set(Calendar.SECOND,0);
            midnight.set(Calendar.MILLISECOND,0);
            int today=x.completedToday(completed,now,wall-midnight.getTimeInMillis());
            String day=today();
            SharedPreferences p=prefs(c);
            if(today>0)p.edit().putInt(day,p.getInt(day,0)+today).apply();
        }
        save(c,x);
        schedule(c,x);
        if(x.held)Alarm.stop();
        else if(!wasHeld && oldEnd<=now){
            if(x.alertDue(now,oldEnd))Alarm.play(c,false);
            else Alarm.record(c,"提醒已过期，已校正计时，不补响");
        }
        return true;
    }
    static void sync(Context c,Cycle x){
        schedule(c,x);
        Intent i=new Intent(c,Watch.class);
        if(x.running())c.startForegroundService(i);
        else c.stopService(i);
    }
    public void onReceive(Context c,Intent i){
        if(TEST.equals(i.getAction())){
            if(prefs(c).getLong("testDue",0)==0)return;
            PowerManager.WakeLock bridge=c.getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Yuanwang:testDelivery");
            bridge.acquire(6000);
            try{c.startForegroundService(new Intent(c,Watch.class).setAction(TEST));}
            catch(IllegalStateException denied){Alarm.record(c,"系统阻止启动测试服务");}
            return;
        }
        Cycle x=read(c);
        if(!x.running())return;
        save(c,x);
        advance(c,x,SystemClock.elapsedRealtime());
        try{sync(c,x);}catch(IllegalStateException e){android.util.Log.w("Eye","Restart deferred",e);}
    }
}
