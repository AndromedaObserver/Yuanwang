package cn.yuanwang.eye;

import android.app.*;
import android.content.*;
import android.os.*;

/** Short-lived owner of alarm audio. The timer UI and Watch may both be absent. */
public final class RingService extends Service {
    private static final String CHANNEL="ringing";
    private static final int ID=47;
    private static PowerManager.WakeLock bridge;
    private int owner;

    static void dispatch(Context c,long due,long end,boolean test){
        Intent intent=new Intent(c,RingService.class).putExtra("due",due)
            .putExtra("end",end).putExtra("test",test);
        try{
            if(bridge==null){
                bridge=c.getSystemService(PowerManager.class).newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,"Yuanwang:delivery");
                bridge.setReferenceCounted(false);
            }
            bridge.acquire(6000);
        }catch(RuntimeException ignored){Trace.log(c,"响铃交接保护不可用");}
        try{
            if(c.startForegroundService(intent)!=null)return;
        }catch(IllegalStateException|SecurityException ignored){}
        releaseBridge();
        Trace.log(c,"响铃服务启动受限，尝试本地播放");
        if(valid(c,intent))Alarm.play(c,false,test,()->{});
    }
    static void releaseBridge(){
        if(bridge!=null && bridge.isHeld())bridge.release();
    }
    private static boolean valid(Context c,Intent intent){
        long due=intent.getLongExtra("due",0),now=SystemClock.elapsedRealtime();
        Cycle x=Bell.read(c);
        if(intent.getBooleanExtra("test",false))
            return Cycle.timely(now,due) && !Alarm.ringing() && (!x.running() || x.end-now>16000);
        return x.playable(now,due,intent.getLongExtra("end",0));
    }
    public IBinder onBind(Intent i){return null;}
    public int onStartCommand(Intent intent,int flags,int id){
        boolean test=intent!=null && intent.getBooleanExtra("test",false);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"响铃中",NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null,null);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
        String title=test?"远望提醒测试":Bell.read(this).state==Cycle.REST?"开始休息":"休息结束";
        Notification.Builder b=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setCategory(Notification.CATEGORY_ALARM)
            .setContentTitle(title).setContentIntent(Bell.openTimer(this)).setOngoing(true).setOnlyAlertOnce(true);
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        try{startForeground(ID,b.build());}
        catch(IllegalStateException|SecurityException denied){
            releaseBridge();
            Trace.log(this,"响铃服务前台权限受限，尝试本地播放");
            if(intent!=null && valid(this,intent))Alarm.play(this,false,test,()->{});
            if(owner==0)stopSelf(id);
            return START_NOT_STICKY;
        }
        try{
            if(intent==null || !valid(this,intent)){
                Alarm.record(this,"提醒已失效或临近正式提醒，跳过");
                if(owner==0)stopSelf(id);
                return START_NOT_STICKY;
            }
            Trace.log(this,"响铃服务启动 延迟ms="+(SystemClock.elapsedRealtime()-intent.getLongExtra("due",0)));
            owner=id;
            Alarm.play(this,false,test,()->{
                if(owner==id){owner=0;stopSelf();}
            });
        }finally{releaseBridge();}
        return START_NOT_STICKY;
    }
    public void onDestroy(){
        if(owner!=0){owner=0;Alarm.stop();}
        stopForeground(true);
        super.onDestroy();
    }
}
