package cn.yuanwang.eye;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageInfo;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;

public class UpdateJob extends JobService {
    static final int ID=304;
    private JobParameters active;

    static void schedule(Context c){
        try{
            JobScheduler scheduler=c.getSystemService(JobScheduler.class);
            if(scheduler==null||scheduler.getPendingJob(ID)!=null)return;
            int result=scheduler.schedule(new JobInfo.Builder(ID,new ComponentName(c,UpdateJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(6*3600000L).setPersisted(true).build());
            if(result!=JobScheduler.RESULT_SUCCESS)
                android.util.Log.w("Yuanwang","Background checks unavailable, using foreground checks");
        }catch(RuntimeException e){
            android.util.Log.w("Yuanwang","Using foreground update checks",e);
        }
    }
    public boolean onStartJob(JobParameters params){
        active=params;
        Update.worker.execute(()->{
            boolean retry=false;
            try{
                PackageInfo info=Update.fetch(this,false);
                if(info!=null)new Handler(Looper.getMainLooper()).post(()->Update.dispatch(this,info,false));
            }catch(IOException e){retry=true;}
            catch(Exception ignored){}
            boolean again=retry;
            new Handler(Looper.getMainLooper()).post(()->{
                if(active==params){active=null;jobFinished(params,again);}
            });
        });
        return true;
    }
    public boolean onStopJob(JobParameters params){
        active=null;
        return true;
    }
    static void notifyReady(Context c,PackageInfo info){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        SharedPreferences p=c.getSharedPreferences("updates",0);
        if(!nm.areNotificationsEnabled()||p.getInt("notified",0)>=info.versionCode)return;
        nm.createNotificationChannel(new NotificationChannel("updates","版本更新",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(c,ID,new Intent(c,Main.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
        nm.notify(ID,new Notification.Builder(c,"updates")
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("远望 "+info.versionName+" 已下载")
            .setContentText("轻触打开远望，确认安装更新").setContentIntent(open)
            .setAutoCancel(true).setOnlyAlertOnce(true).build());
        p.edit().putInt("notified",info.versionCode).apply();
    }
}
