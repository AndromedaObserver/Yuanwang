package cn.yuanwang.eye;

import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.Toast;

// All playback and callbacks run on the main looper. Only one alert can own it.
final class Alarm {
    private static final Handler timer=new Handler(Looper.getMainLooper());
    private static PowerManager.WakeLock wake;
    private static MediaPlayer player;
    private static AudioFocusRequest focus;
    private static AudioManager audio;
    private static ToneGenerator backup;
    private static Runnable completion;
    static boolean ringing(){return completion!=null;}
    static void record(Context c,String result){
        Trace.log(c,result);
        ReportJob.queue(c,false);
        String stamp=new java.text.SimpleDateFormat("MM-dd HH:mm:ss",java.util.Locale.ROOT).format(new java.util.Date());
        String screen=!c.getSystemService(PowerManager.class).isInteractive()?" 熄屏":
            c.getSystemService(KeyguardManager.class).isKeyguardLocked()?" 亮屏未解锁":" 已解锁";
        Bell.prefs(c).edit().putString("lastAlert",stamp+screen+"\n"+result).apply();
    }
    private static Vibrator vibrator;
    private static boolean previewing;
    private static long expires;
    private static final AudioAttributes attributes=new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
    private static final String SHARED="clone_alarm";
    private static final int SHARED_ID=46;
    private static NotificationManager shared;
    private static long sharedRestEnd;
    static boolean sharedRest(long end){return sharedRestEnd!=0 && sharedRestEnd==end;}
    // The OEM may forward notifications to the active space. Posting does not
    // establish that the other space received or played the sound.
    private static void notifyOtherSpace(Context c,int duration,boolean test){
        if(Trace.foregroundUser(c))return;
        if(!"realme".equalsIgnoreCase(Build.BRAND)&&!"realme".equalsIgnoreCase(Build.MANUFACTURER))return;
        try{
            NotificationManager nm=c.getSystemService(NotificationManager.class);
            if(!nm.areNotificationsEnabled()){Trace.log(c,"分身提醒未授权通知");return;}
            NotificationChannel ch=new NotificationChannel(SHARED,"系统分身闹钟",NotificationManager.IMPORTANCE_HIGH);
            ch.setSound(Settings.System.DEFAULT_ALARM_ALERT_URI,attributes);
            ch.enableVibration(false);
            nm.createNotificationChannel(ch);
            ch=nm.getNotificationChannel(SHARED);
            if(ch==null||ch.getImportance()==NotificationManager.IMPORTANCE_NONE){
                Trace.log(c,"分身闹钟通道已关闭");return;
            }
            Cycle x=Bell.read(c);
            boolean rest=x.state==Cycle.REST;
            String title=test?"远望提醒测试":rest?"休息 "+(x.restMs/60000)+" 分钟":"休息结束";
            Notification n=new Notification.Builder(c,SHARED)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentTitle(title).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setTimeoutAfter(duration).setAutoCancel(true).build();
            nm.notify(SHARED_ID,n);
            shared=nm;
            sharedRestEnd=rest&&!test?x.end:0;
            Trace.log(c,"已向系统提交通知 分身闹钟 等级="+ch.getImportance()+" 有声音="+(ch.getSound()!=null));
        }catch(RuntimeException e){Trace.log(c,"分身闹钟通知提交失败");}
    }

    static void channel(Context c){
        NotificationChannel ch=new NotificationChannel(Bell.CHANNEL,"远眺提醒（画面）",NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null,null);
        ch.enableVibration(false);
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }
    static void stopPreview(){if(previewing)stop();}
    static void stop(){
        if(shared!=null){
            try{shared.cancel(SHARED_ID);}catch(RuntimeException ignored){}
            shared=null;
        }
        timer.removeCallbacksAndMessages(null);
        if(backup!=null){backup.release();backup=null;}
        if(focus!=null){
            try{audio.abandonAudioFocusRequest(focus);}catch(RuntimeException ignored){}
            focus=null;
        }
        if(wake!=null){
            if(wake.isHeld())wake.release();
            wake=null;
        }
        previewing=false;
        MediaPlayer old=player;
        player=null;
        if(old!=null)try{old.release();}catch(RuntimeException ignored){}
        if(vibrator!=null){
            try{vibrator.cancel();}catch(RuntimeException ignored){}
            vibrator=null;
        }
        Runnable done=completion;
        completion=null;
        if(done!=null)done.run();
    }
    private static boolean allowed(Context c){
        return c.getSystemService(AudioManager.class).getMode()==AudioManager.MODE_NORMAL;
    }
    private static void guard(Context c){
        if(!allowed(c)||SystemClock.elapsedRealtime()>=expires){stop();return;}
        timer.postDelayed(()->guard(c),200);
    }
    static void preview(Context context){
        if(!ringing())play(context,true,false,null);
    }
    static void play(Context context,boolean preview,boolean test,Runnable done){
        Context c=context.getApplicationContext();
        stop();
        completion=done;
        if(!allowed(c)){
            if(preview)Toast.makeText(c,"通话时暂停提醒",0).show();
            else record(c,"通话中，未响铃");
            stop();
            return;
        }
        SharedPreferences p=Bell.prefs(c);
        previewing=preview;
        if(!preview){
            wake=c.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Yuanwang:alert");
            wake.setReferenceCounted(false);
            wake.acquire(16000);
        }
        if(p.getBoolean("buzz",true)){
            try{
                vibrator=c.getSystemService(Vibrator.class);
                vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0,220,140,220},-1),attributes);
            }catch(RuntimeException ignored){}
        }
        String tone=p.getString("tone","");
        if(tone.equals("off")){
            if(preview)Toast.makeText(c,"铃声已关闭",0).show();
            else record(c,"铃声已关闭");
            timer.postDelayed(Alarm::stop,650);
            return;
        }
        if(preview && c.getSystemService(AudioManager.class).getStreamVolume(AudioManager.STREAM_ALARM)==0)
            Toast.makeText(c,"系统闹钟音量为零",0).show();
        audio=c.getSystemService(AudioManager.class);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes).build();
        try{int result=audio.requestAudioFocus(focus);Trace.log(c,Trace.audio(c)+" 焦点="+result);}
        catch(RuntimeException ignored){Trace.log(c,"音频焦点或状态查询失败");}
        if(!preview)record(c,"已触发，准备播放");
        int duration=Cycle.ringMillis(p.getInt("seconds",5));
        if(!preview)notifyOtherSpace(c,duration,test);
        expires=SystemClock.elapsedRealtime()+4000+duration;
        guard(c);
        timer.postDelayed(()->fallback(c,duration),4000);
        prepare(c,tone,duration);
    }
    private static void prepare(Context c,String tone,int duration){
        try{
            MediaPlayer m=new MediaPlayer();
            player=m;
            m.setAudioAttributes(attributes);
            m.setOnErrorListener((source,what,extra)->{
                if(source==player){Trace.log(c,"播放器错误 "+what+"/"+extra);failed(c,tone,duration);}
                return true;
            });
            m.setOnPreparedListener(source->{
                if(source!=player)return;
                if(!allowed(c)||SystemClock.elapsedRealtime()>=expires){stop();return;}
                try{
                    expires=SystemClock.elapsedRealtime()+duration;
                    source.setLooping(true);
                    source.start();
                    if(!previewing)record(c,audio.getStreamVolume(AudioManager.STREAM_ALARM)==0?
                        "系统闹钟音量为零":"已启动铃声播放");
                    timer.removeCallbacksAndMessages(null);
                    long started=SystemClock.elapsedRealtime();
                    timer.postDelayed(()->{
                        if(source!=player)return;
                        try{Trace.log(c,"播放检查 间隔ms="+(SystemClock.elapsedRealtime()-started)
                            +" 播放中="+source.isPlaying()+" 进度ms="+source.getCurrentPosition());}
                        catch(RuntimeException e){Trace.log(c,"播放检查失败");}
                    },1000);
                    timer.postDelayed(()->{Trace.log(c,"停止响铃 间隔ms="+(SystemClock.elapsedRealtime()-started));stop();},duration);
                    guard(c);
                }catch(RuntimeException e){Trace.log(c,"播放启动失败");failed(c,tone,duration);}
            });
            m.setDataSource(c,tone.isEmpty()?Settings.System.DEFAULT_ALARM_ALERT_URI:Uri.parse(tone));
            m.prepareAsync();
        }catch(Exception e){Trace.log(c,"加载铃声失败");failed(c,tone,duration);}
    }
    private static void failed(Context c,String tone,int duration){
        boolean preview=previewing;
        if(!tone.isEmpty()){
            MediaPlayer old=player;
            player=null;
            if(old!=null)try{old.release();}catch(RuntimeException ignored){}
            if(preview)Toast.makeText(c,"所选铃声不可用，改用系统闹钟铃声",0).show();
            prepare(c,"",duration);
        }else fallback(c,duration);
    }
    private static void fallback(Context c,int duration){
        Trace.log(c,"尝试备用提示音");
        timer.removeCallbacksAndMessages(null);
        MediaPlayer old=player;
        player=null;
        if(old!=null)try{old.release();}catch(RuntimeException ignored){}
        if(!allowed(c)||SystemClock.elapsedRealtime()>=expires){stop();return;}
        try{
            backup=new ToneGenerator(AudioManager.STREAM_ALARM,75);
            if(!backup.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD,duration))
                throw new IllegalStateException();
            if(!previewing)record(c,"原铃声无法播放，已启动备用提示音");
            timer.postDelayed(Alarm::stop,duration);
            guard(c);
        }catch(RuntimeException e){
            if(previewing)Toast.makeText(c,"无法播放，请重新选择铃声",0).show();
            else record(c,"铃声与备用提示音均无法播放");
            stop();
        }
    }
}
