package cn.yuanwang.eye;
import android.app.*;
import android.app.job.*;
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
        x.work=Cycle.minutes(p.getInt("activeWork",20),20)*60000L;
        x.restMs=Cycle.minutes(p.getInt("activeRest",5),5)*60000L;
        x.configure(p.getInt("workMinutes",20),p.getInt("restMinutes",5));
        x.end=p.getLong("end",0);
        x.left=p.getLong("left",0);
        x.held=p.getBoolean("held",false);
        if(x.running() && p.getInt("boot",-1)!=boot(c)){
            x.start(SystemClock.elapsedRealtime());
        }
        return x;
    }
    static void save(Context c,Cycle x){
        if(x.state==Cycle.IDLE)x.applyDurations();
        prefs(c).edit().putInt("state",x.state).putLong("end",x.end).putLong("left",x.left)
            .putInt("activeWork",(int)(x.work/60000)).putInt("activeRest",(int)(x.restMs/60000))
            .putBoolean("held",x.held).putInt("boot",boot(c)).apply();
    }
    static final String BOUNDARY="cn.yuanwang.eye.BOUNDARY";
    static final String TEST="cn.yuanwang.eye.TEST";
    static final String FINISH="cn.yuanwang.eye.FINISH";
    static PendingIntent receiver(Context c,String action){
        return PendingIntent.getBroadcast(c,0,new Intent(c,Bell.class).setAction(action)
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),PendingIntent.FLAG_IMMUTABLE);
    }
    static boolean exact(Context c){
        return Build.VERSION.SDK_INT<31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }
    // Independent of AlarmManager. A job can be delayed or dropped by the OS.
    public static final class Check extends JobService {
        static final int START=306, END=307;
        static void plan(Context c,Cycle x,boolean finish){
            int id=finish?END:START;
            long due=x.checkDue(finish);
            try{
                JobScheduler jobs=c.getSystemService(JobScheduler.class);
                JobInfo old=jobs.getPendingJob(id);
                if(due<=0){
                    if(old!=null)jobs.cancel(id);
                    return;
                }
                if(old!=null && old.getExtras().getLong("due")==due)return;
                PersistableBundle data=new PersistableBundle();
                data.putLong("due",due);
                long wait=Math.max(0,due-SystemClock.elapsedRealtime());
                JobInfo job=new JobInfo.Builder(id,new ComponentName(c,Check.class))
                    .setExtras(data).setMinimumLatency(wait+1000).setOverrideDeadline(wait+5000).build();
                if(jobs.schedule(job)!=JobScheduler.RESULT_SUCCESS)Trace.log(c,"后台检查安排失败 "+id);
            }catch(RuntimeException e){Trace.log(c,"后台检查不可用 "+id);}
        }
        public boolean onStartJob(JobParameters p){
            Cycle x=read(this);
            long due=p.getExtras().getLong("due"),now=SystemClock.elapsedRealtime();
            if(!x.acceptsCheck(p.getJobId()==END,due,now))return false;
            Trace.log(this,"后台检查 "+p.getJobId()+" 延迟ms="+(now-due));
            if(advance(this,x,now)){
                try{startForegroundService(new Intent(this,Watch.class));}
                catch(IllegalStateException denied){Trace.log(this,"后台检查恢复服务受限");}
            }
            return false;
        }
        public boolean onStopJob(JobParameters p){return false;}
    }
    static void schedule(Context c,Cycle x){
        Check.plan(c,x,false);
        Check.plan(c,x,true);
        arm(c,BOUNDARY,x.checkDue(false));
        arm(c,FINISH,x.checkDue(true));
    }
    static void arm(Context c,String action,long due){
        AlarmManager am=c.getSystemService(AlarmManager.class);
        if(due<=0){am.cancel(receiver(c,action));return;}
        if(scheduleExact(c,action,due))return;
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,due,receiver(c,action));
        Trace.log(c,"非精确定时 剩余ms="+(due-SystemClock.elapsedRealtime()));
    }
    static PendingIntent openTimer(Context c){
        return PendingIntent.getActivity(c,1,new Intent(c,Main.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
    }
    static boolean scheduleExact(Context c,String action,long end){
        if(!exact(c)){Trace.log(c,"无精确定时权限");return false;}
        long delay=end-SystemClock.elapsedRealtime();
        try{
            AlarmManager am=c.getSystemService(AlarmManager.class);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(
                System.currentTimeMillis()+Math.max(1,delay),openTimer(c)),receiver(c,action));
            if(TEST.equals(action))prefs(c).edit().putLong("testDue",end).apply();
            Trace.log(c,(TEST.equals(action)?"测试":FINISH.equals(action)?"休息结束":"开始休息")
                +" 已设闹钟 剩余ms="+delay);
            return true;
        }catch(SecurityException denied){Trace.log(c,"闹钟调度被拒");return false;}
    }
    // Activity, service and alarm receiver all run on the main looper.
    static boolean advance(Context c,Cycle x,long now){
        int before=x.state;
        boolean wasHeld=x.held;
        long oldEnd=x.end;
        int completed=x.tick(now,c.getSystemService(AudioManager.class).getMode()!=AudioManager.MODE_NORMAL);
        if(before==x.state&&wasHeld==x.held&&oldEnd==x.end)return false;
        Trace.log(c,"状态 "+before+"→"+x.state+" 暂停="+x.held+" 距原定时刻ms="+(now-oldEnd));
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
        if(x.held)Alarm.stop();
        else if(!wasHeld && oldEnd<=now){
            if(x.alertDue(now,oldEnd)){
                boolean finish=x.state==Cycle.WORK;
                long due=x.end-(finish?x.work:x.restMs);
                if(SystemClockAlarms.enabled(c) && SystemClockAlarms.requested(c,finish,due))
                    Alarm.record(c,"本次已请求系统时钟，远望不重复响铃");
                else RingService.dispatch(c,due,x.end,false);
            }
            else Alarm.record(c,"系统延迟 "+((now-oldEnd)/1000)+" 秒，已校正计时，不补响");
        }
        schedule(c,x);
        if(x.held)SystemClockAlarms.warn(c);
        else SystemClockAlarms.plan(c,x);
        return true;
    }
    static void sync(Context c,Cycle x){
        schedule(c,x);
        updateWatch(c,x);
    }
    static void updateWatch(Context c,Cycle x){
        Intent i=new Intent(c,Watch.class);
        if(x.running())c.startForegroundService(i);
        else c.stopService(i);
    }
    public void onReceive(Context c,Intent i){
        String action=i.getAction();
        long now=SystemClock.elapsedRealtime();
        if(TEST.equals(action)){
            long due=prefs(c).getLong("testDue",0);
            if(due<=0 || now<due)return;
            prefs(c).edit().remove("testDue").apply();
            Trace.log(c,"测试广播 延迟ms="+(now-due));
            RingService.dispatch(c,due,0,true);
            return;
        }
        if(Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)){
            // Cancel foreground-service PendingIntents left by releases through 1.5.1.20.
            for(String old:new String[]{BOUNDARY,FINISH,TEST}){
                PendingIntent legacy=PendingIntent.getForegroundService(c,0,new Intent(c,Watch.class)
                    .setAction(old),PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE);
                if(legacy!=null)c.getSystemService(AlarmManager.class).cancel(legacy);
            }
        }
        Trace.log(c,BOUNDARY.equals(action)?"休息开始广播":FINISH.equals(action)?"休息结束广播":"系统变更，恢复调度");
        Cycle x=read(c);
        if(!x.running())return;
        save(c,x);
        if(!advance(c,x,SystemClock.elapsedRealtime()))schedule(c,x);
        try{updateWatch(c,x);}catch(IllegalStateException e){Trace.log(c,"服务重启被拒");}
    }
}
