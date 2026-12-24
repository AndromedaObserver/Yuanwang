package cn.yuanwang.eye;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.AudioManager;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

import static cn.yuanwang.eye.Cycle.*;

public class Watch extends Service {
    final Handler h=new Handler(Looper.getMainLooper());
    long nextPulse;
    final Runnable pulse=this::refresh;
    void postPulse(long delay){
        nextPulse=SystemClock.elapsedRealtime()+delay;
        h.postDelayed(pulse,delay);
    }
    static boolean realme(){
        return "realme".equalsIgnoreCase(Build.BRAND)||"realme".equalsIgnoreCase(Build.MANUFACTURER);
    }
    static boolean compatibility(Context c){
        return Bell.prefs(c).getBoolean("lockCompat",realme());
    }
    long offSince=-1,protectedEnd=-1;
    PowerManager.WakeLock protection;
    void releaseProtection(){
        if(protection!=null){
            if(protection.isHeld())protection.release();
            protection=null;
            Trace.log(this,"结束熄屏保护");
        }
        protectedEnd=-1;
    }
    void protect(Cycle x,long now){
        PowerManager pm=getSystemService(PowerManager.class);
        if(pm.isInteractive())offSince=-1;
        else if(offSince<0)offSince=now;
        long ms=Cycle.protectionMs(offSince,now,x.end,!x.held&&compatibility(this));
        if(ms==0){releaseProtection();return;}
        if(protection!=null&&protectedEnd==x.end&&protection.isHeld())return;
        releaseProtection();
        try{
            protection=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Yuanwang:screenOff");
            protection.setReferenceCounted(false);
            protection.acquire(ms);
            protectedEnd=x.end;
            Trace.log(this,"熄屏保护ms="+ms+" 持有="+protection.isHeld());
        }catch(RuntimeException e){releaseProtection();Trace.log(this,"无法开启熄屏保护");}
    }
    final BroadcastReceiver screen=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){
            String action=i.getAction();
            boolean enter=Intent.ACTION_USER_FOREGROUND.equals(action);
            boolean leave=Intent.ACTION_USER_BACKGROUND.equals(action);
            Trace.log(c,enter?"切回本系统":leave?"切出本系统":"屏幕状态变化");
            if(enter||leave)Trace.userSwitched(leave);
            refresh();
            if(enter||leave){
                Cycle current=Bell.read(c);
                if(current.running())Bell.schedule(c,current);
                if(enter)ReportJob.queue(c,false);
            }
        }
    };
    NotificationManager nm;
    WindowManager wm;
    AudioManager audio;
    LinearLayout cover;
    TextView digits;
    String last="";
    boolean alerted, failed;
    Runnable unregister;
    public IBinder onBind(Intent i){return null;}
    public void onCreate(){
        super.onCreate();
        nm=getSystemService(NotificationManager.class);
        wm=getSystemService(WindowManager.class);
        audio=getSystemService(AudioManager.class);
        nm.createNotificationChannel(new NotificationChannel(Bell.TRACK,"计时状态",NotificationManager.IMPORTANCE_LOW));
        Alarm.channel(this);
        startForeground(2,message(Bell.TRACK,"远望","正在恢复计时",0).build());
        Trace.log(this,"前台服务创建");
        IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_USER_FOREGROUND);
        f.addAction(Intent.ACTION_USER_BACKGROUND);
        registerReceiver(screen,f);
        if(Build.VERSION.SDK_INT>=31)listen();
    }
    @android.annotation.TargetApi(31)
    void listen(){
        AudioManager.OnModeChangedListener listener=mode->refresh();
        audio.addOnModeChangedListener(getMainExecutor(),listener);
        unregister=()->audio.removeOnModeChangedListener(listener);
    }
    public int onStartCommand(Intent intent,int flags,int id){
        String action=intent==null?null:intent.getAction();
        Trace.log(this,Bell.FINISH.equals(action)?"独立休息结束闹钟触发":
            Bell.TEST.equals(action)?"服务收到测试":Bell.BOUNDARY.equals(action)?"计时服务闹钟触发":"服务恢复计时");
        if(Bell.TEST.equals(action)){
            long due=Bell.prefs(this).getLong("testDue",0);
            long now=SystemClock.elapsedRealtime();
            if(due!=0)Trace.log(this,"测试服务延迟ms="+(now-due));
            if(due==0||now<due){refresh();return START_NOT_STICKY;}
            Bell.prefs(this).edit().remove("testDue").apply();
            getSystemService(AlarmManager.class).cancel(Bell.serviceAlarm(this,Bell.TEST));
            getSystemService(AlarmManager.class).cancel(Bell.receiver(this,Bell.TEST));
            Cycle current=Bell.read(this);
            if(!Cycle.timely(now,due))
                Alarm.record(this,"测试延迟 "+((now-due)/1000)+" 秒，已跳过");
            else if(!current.running()||current.end-now>16000)
                Alarm.play(this,false,true);
            else Alarm.record(this,"临近正式提醒，跳过测试");
            if(!current.running()){
                testUntil=SystemClock.elapsedRealtime()+16000;
                nm.notify(2,message(Bell.TRACK,"远望","锁屏提醒测试",0).build());
                h.postDelayed(pulse,16000);
                return START_NOT_STICKY;
            }
        }
        if(Bell.BOUNDARY.equals(action)){
            Cycle current=Bell.read(this);
            if(current.running()&&!current.held&&current.end>SystemClock.elapsedRealtime())
                Bell.schedule(this,current);
        }
        refresh();
        return START_STICKY;
    }
    long testUntil;
    Notification.Builder message(String channel,String title,String text,long ms){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Main.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=new Notification.Builder(this,channel)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(title)
            .setContentText(text).setContentIntent(open).setOnlyAlertOnce(true)
            .setOngoing(channel.equals(Bell.TRACK));
        if(ms>0)b.setWhen(System.currentTimeMillis()+ms).setUsesChronometer(true).setChronometerCountDown(true);
        return b;
    }
    void refresh(){
        h.removeCallbacks(pulse);
        long late=SystemClock.elapsedRealtime()-nextPulse;
        if(nextPulse!=0 && late>10000)Trace.log(this,"计时服务刷新延迟ms="+late);
        nextPulse=0;
        Cycle x=Bell.read(this);
        if(!x.running()){
            releaseProtection();
            long delay=testUntil-SystemClock.elapsedRealtime();
            if(delay>0)h.postDelayed(pulse,delay);
            else stopSelf();
            return;
        }
        testUntil=0;
        long now=SystemClock.elapsedRealtime();
        boolean awake=getSystemService(PowerManager.class).isInteractive()
            && !getSystemService(KeyguardManager.class).isKeyguardLocked();
        Bell.advance(this,x,now);
        protect(x,now);
        boolean currentUser=Trace.foregroundUser(this);
        awake=awake&&currentUser;
        long ms=x.remaining(now);
        boolean rest=x.state==REST && !x.held;
        boolean strict=awake && rest && Bell.prefs(this).getBoolean("strict",false) && Settings.canDrawOverlays(this);
        if(strict && !failed)show(ms);
        else hide();
        if(rest && cover==null && (currentUser||!Alarm.sharedRest(x.end))){
            if(!alerted){
                nm.notify(1,message(Bell.CHANNEL,"请看向 6 米以外","放松双眼，倒计时结束后自动继续",ms)
                    .setTimeoutAfter(ms).setAutoCancel(true).build());
                alerted=true;
            }
        }else if(alerted){nm.cancel(1);alerted=false;}
        if(!rest)failed=false;
        String title=x.held?"通话中 · 已暂停":rest?"正在远眺":"距离下次远眺";
        String key=title+x.end;
        if(!key.equals(last)){
            nm.notify(2,message(Bell.TRACK,title,"轻触查看护眼计时",x.held?0:ms).build());
            last=key;
        }
        if(awake||Build.VERSION.SDK_INT<31)
            postPulse(x.held?1000:Math.max(1,(ms-1)%1000+1));
        else if(!x.held){
            // Handler uses uptime. Recheck elapsed time after short sleeps while protected.
            boolean protectedNow=protection!=null && protection.isHeld();
            postPulse(protectedNow?Math.min(ms,5000L):ms);
        }
    }
    TextView line(LinearLayout box,String text,int size,int color){
        TextView v=new TextView(this);
        v.setText(text);v.setTextSize(size);v.setTextColor(color);
        v.setGravity(Gravity.CENTER);box.addView(v,-1,-2);
        return v;
    }
    void show(long ms){
        if(cover==null){
            LinearLayout box=new LinearLayout(this);
            box.setBackgroundColor(0xff103e36);
            box.setOrientation(LinearLayout.VERTICAL);box.setGravity(Gravity.CENTER);
            box.setClickable(true);
            line(box,"远 望   /   休 息",15,0xffa8d9c5);
            digits=line(box,"",76,0xffffd097);
            digits.setTypeface(Typeface.create("sans-serif-light",0));
            line(box,"看向 6 米以外",24,Color.WHITE);
            line(box,"放松双眼，结束后自动继续",15,0xffc6e6d8);
            WindowManager.LayoutParams p=new WindowManager.LayoutParams(-1,-1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.OPAQUE);
            try{wm.addView(box,p);cover=box;}
            catch(RuntimeException denied){failed=true;digits=null;return;}
        }
        digits.setText(countdown(ms));
    }
    void hide(){
        if(cover!=null){
            try{wm.removeViewImmediate(cover);}catch(IllegalArgumentException ignored){}
            cover=null;digits=null;
        }
    }
    public void onDestroy(){
        releaseProtection();
        Trace.log(this,"服务销毁");
        Alarm.stop();
        unregisterReceiver(screen);
        if(unregister!=null)unregister.run();
        h.removeCallbacksAndMessages(null);
        hide();nm.cancel(1);stopForeground(true);
        super.onDestroy();
    }
}
