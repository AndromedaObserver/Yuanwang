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
    private static Vibrator vibrator;
    private static boolean previewing;
    private static final AudioAttributes attributes=new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();

    static void channel(Context c){
        NotificationChannel ch=new NotificationChannel(Bell.CHANNEL,"远眺提醒（画面）",NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null,null);
        ch.enableVibration(false);
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }
    static void stopPreview(){if(previewing)stop();}
    static void stop(){
        timer.removeCallbacksAndMessages(null);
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
    }
    private static boolean allowed(Context c){
        return c.getSystemService(AudioManager.class).getMode()==AudioManager.MODE_NORMAL;
    }
    private static void guard(Context c){
        if(!allowed(c)){stop();return;}
        timer.postDelayed(()->guard(c),200);
    }
    static void play(Context context,boolean preview){
        Context c=context.getApplicationContext();
        stop();
        if(!allowed(c)){
            if(preview)Toast.makeText(c,"通话时暂停提醒",0).show();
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
            timer.postDelayed(Alarm::stop,650);
            return;
        }
        if(preview && c.getSystemService(AudioManager.class).getStreamVolume(AudioManager.STREAM_ALARM)==0)
            Toast.makeText(c,"系统闹钟音量为零",0).show();
        guard(c);
        timer.postDelayed(Alarm::stop,4000);
        prepare(c,tone,Cycle.ringMillis(p.getInt("seconds",5)));
    }
    private static void prepare(Context c,String tone,int duration){
        try{
            MediaPlayer m=new MediaPlayer();
            player=m;
            m.setAudioAttributes(attributes);
            m.setOnErrorListener((source,what,extra)->{
                if(source==player)failed(c,tone,duration);
                return true;
            });
            m.setOnPreparedListener(source->{
                if(source!=player)return;
                if(!allowed(c)){stop();return;}
                try{
                    source.setLooping(true);
                    source.start();
                    timer.removeCallbacksAndMessages(null);
                    timer.postDelayed(Alarm::stop,duration);
                    guard(c);
                }catch(RuntimeException e){failed(c,tone,duration);}
            });
            m.setDataSource(c,tone.isEmpty()?Settings.System.DEFAULT_ALARM_ALERT_URI:Uri.parse(tone));
            m.prepareAsync();
        }catch(Exception e){failed(c,tone,duration);}
    }
    private static void failed(Context c,String tone,int duration){
        boolean preview=previewing;
        if(!tone.isEmpty()){
            MediaPlayer old=player;
            player=null;
            if(old!=null)try{old.release();}catch(RuntimeException ignored){}
            if(preview)Toast.makeText(c,"所选铃声不可用，改用系统闹钟铃声",0).show();
            prepare(c,"",duration);
        }else{
            stop();
            if(preview)Toast.makeText(c,"无法播放，请重新选择铃声",0).show();
        }
    }
}
