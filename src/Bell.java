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
    static void protectTest(Context c,long due){
        PowerManager.WakeLock lock=c.getSystemService(PowerManager.class)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Yuanwang:shortTest");
        lock.setReferenceCounted(false);
        long timeout=Math.max(1,due-SystemClock.elapsedRealtime())+6000;
        try{lock.acquire(timeout);}catch(RuntimeException e){Trace.log(c,"测试保护不可用");return;}
        new Handler(Looper.getMainLooper()).postDelayed(()->{
            if(prefs(c).getLong("testDue",0)!=due)return;
            try{c.startForegroundService(new Intent(c,Watch.class).setAction(TEST));}
            catch(IllegalStateException e){Trace.log(c,"测试备用服务受限");}
        },Math.max(1,due-SystemClock.elapsedRealtime()+200));
    }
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
        AlarmManager am=c.getSystemService(AlarmManager.class);
        PendingIntent fire=receiver(c,BOUNDARY);
        PendingIntent finish=serviceAlarm(c,FINISH);
        long due=x.restFinish();
        if(due>0 && exact(c)){
            long wall=System.currentTimeMillis()+Math.max(1,due-SystemClock.elapsedRealtime());
            try{
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(wall,openTimer(c)),finish);
                Trace.log(c,"已设独立休息结束闹钟 剩余ms="+(due-SystemClock.elapsedRealtime()));
            }catch(SecurityException e){am.cancel(finish);Trace.log(c,"独立结束闹钟被拒");}
        }else am.cancel(finish);
        if(!x.running()||x.held){am.cancel(fire);am.cancel(serviceAlarm(c,BOUNDARY));return;}
        if(scheduleExact(c,BOUNDARY,x.end,x.state==Cycle.WORK))return;
        am.cancel(serviceAlarm(c,BOUNDARY));
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,x.end,fire);
        Trace.log(c,"非精确定时 剩余ms="+(x.end-SystemClock.elapsedRealtime()));
    }
    static PendingIntent serviceAlarm(Context c,String action){
        return PendingIntent.getForegroundService(c,0,new Intent(c,Watch.class).setAction(action),
            PendingIntent.FLAG_IMMUTABLE);
    }
    static PendingIntent openTimer(Context c){
        return PendingIntent.getActivity(c,1,new Intent(c,Main.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
    }
    static boolean scheduleExact(Context c,String action,long end){
        return scheduleExact(c,action,end,false);
    }
    static boolean scheduleExact(Context c,String action,long end,boolean direct){
        if(!exact(c)){Trace.log(c,"无精确定时权限");return false;}
        PendingIntent open=openTimer(c);
        long wall=System.currentTimeMillis()+Math.max(1,end-SystemClock.elapsedRealtime());
        try{
            AlarmManager am=c.getSystemService(AlarmManager.class);
            PendingIntent broadcast=receiver(c,action), service=serviceAlarm(c,action);
            // At break start, deliver directly to Watch. FINISH already targets Watch at break end.
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(wall,open),direct?service:broadcast);
            Trace.log(c,(TEST.equals(action)?"测试":"计时")+" 已设闹钟 剩余ms="+(end-SystemClock.elapsedRealtime()));
            if(TEST.equals(action))prefs(c).edit().putLong("testDue",end).apply();
            // A different clock and delivery path cover a missed broadcast.
            try{am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                end+4000,direct?broadcast:service);}catch(SecurityException ignored){Trace.log(c,"备用定时被拒");}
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
        schedule(c,x);
        if(x.held)Alarm.stop();
        else if(!wasHeld && oldEnd<=now){
            if(x.alertDue(now,oldEnd)){
                boolean finish=x.state==Cycle.WORK;
                long due=x.end-(finish?x.work:x.restMs);
                if(SystemClockAlarms.enabled(c) && SystemClockAlarms.requested(c,finish,due))
                    Alarm.record(c,"本次已请求系统时钟，远望不重复响铃");
                else Alarm.play(c,false);
            }
            else Alarm.record(c,"系统延迟 "+((now-oldEnd)/1000)+" 秒，已校正计时，不补响");
        }
        if(x.held)SystemClockAlarms.warn(c);
        else SystemClockAlarms.plan(c,x);
        return true;
    }
    static void sync(Context c,Cycle x){
        schedule(c,x);
        Intent i=new Intent(c,Watch.class);
        if(x.running())c.startForegroundService(i);
        else c.stopService(i);
    }
    public void onReceive(Context c,Intent i){
        long due=TEST.equals(i.getAction())?prefs(c).getLong("testDue",0):read(c).end;
        if(TEST.equals(i.getAction())||BOUNDARY.equals(i.getAction()))
            Trace.log(c,(TEST.equals(i.getAction())?"测试":"计时")+" 广播 距到期ms="+(due==0?"无":SystemClock.elapsedRealtime()-due));
        else Trace.log(c,"系统变更，恢复调度");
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
        try{sync(c,x);}catch(IllegalStateException e){Trace.log(c,"服务重启被拒");}
    }
}
