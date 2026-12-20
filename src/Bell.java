package cn.yuanwang.eye;
import android.app.*;
import android.content.*;
import android.os.SystemClock;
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
    static void sync(Context c,Cycle x){
        Intent i=new Intent(c,Watch.class);
        if(x.running())c.startForegroundService(i);
        else c.stopService(i);
    }
    public void onReceive(Context c,Intent i){
        if(!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) &&
           !Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction()))return;
        Cycle x=read(c);
        if(!x.running())return;
        save(c,x);
        try{sync(c,x);}catch(IllegalStateException e){android.util.Log.w("Eye","Restart deferred",e);}
    }
}
