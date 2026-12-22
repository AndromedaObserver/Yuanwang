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
    static boolean exact(Context c){
        return Build.VERSION.SDK_INT<31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }
    static void schedule(Context c,Cycle x){
        AlarmManager am=c.getSystemService(AlarmManager.class);
        PendingIntent fire=PendingIntent.getBroadcast(c,0,new Intent(c,Bell.class).setAction(BOUNDARY),
            PendingIntent.FLAG_IMMUTABLE);
        if(!x.running()||x.held){am.cancel(fire);return;}
        if(exact(c)){
            PendingIntent open=PendingIntent.getActivity(c,1,new Intent(c,Main.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
            long wall=System.currentTimeMillis()+Math.max(1,x.end-SystemClock.elapsedRealtime());
            try{am.setAlarmClock(new AlarmManager.AlarmClockInfo(wall,open),fire);return;}
            catch(SecurityException denied){android.util.Log.w("Eye","Using inexact alarm",denied);}
        }
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,x.end,fire);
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
        else if(x.changedPhase(before))Alarm.play(c,false);
        return true;
    }
    static void sync(Context c,Cycle x){
        schedule(c,x);
        Intent i=new Intent(c,Watch.class);
        if(x.running())c.startForegroundService(i);
        else c.stopService(i);
    }
    public void onReceive(Context c,Intent i){
        Cycle x=read(c);
        if(!x.running())return;
        save(c,x);
        advance(c,x,SystemClock.elapsedRealtime());
        try{sync(c,x);}catch(IllegalStateException e){android.util.Log.w("Eye","Restart deferred",e);}
    }
}
