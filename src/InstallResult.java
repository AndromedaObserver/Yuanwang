package cn.yuanwang.eye;

import android.app.PendingIntent;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import java.io.*;

public class InstallResult extends BroadcastReceiver {
    static void submit(Context c,File apk,PackageInfo target)throws IOException{
        PackageInstaller installer=c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        params.setSize(apk.length());
        if(Build.VERSION.SDK_INT>=31)
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        int id=installer.createSession(params);
        boolean committed=false;
        try(PackageInstaller.Session session=installer.openSession(id)){
            try(InputStream in=new FileInputStream(apk);
                OutputStream out=session.openWrite("base.apk",0,apk.length())){
                byte[] buf=new byte[16384];
                int n;
                long size=0;
                while((n=in.read(buf))!=-1){out.write(buf,0,n);size+=n;}
                if(size!=apk.length())throw new IOException("Incomplete APK");
                session.fsync(out);
            }
            Intent result=new Intent(c,InstallResult.class).putExtra("target",target.versionName)
                .putExtra("targetCode",target.versionCode).putExtra("attempt",id);
            int flags=PendingIntent.FLAG_UPDATE_CURRENT;
            if(Build.VERSION.SDK_INT>=31)flags|=PendingIntent.FLAG_MUTABLE;
            PendingIntent callback=PendingIntent.getBroadcast(c,id,result,flags);
            c.getSharedPreferences("updates",0).edit().putInt("attempt",id)
                .remove("installError").remove("errorCode").commit();
            session.commit(callback.getIntentSender());
            committed=true;
        }finally{
            if(!committed)try{installer.abandonSession(id);}catch(RuntimeException ignored){}
        }
    }
    public void onReceive(Context c,Intent result){
        int status=result.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        SharedPreferences prefs=c.getSharedPreferences("updates",0);
        int attempt=result.getIntExtra("attempt",-1);
        if(attempt!=prefs.getInt("attempt",-1))return;
        String target=result.getStringExtra("target");
        int code=result.getIntExtra("targetCode",0);
        try{
            PackageInfo installed=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
            if(status==PackageInstaller.STATUS_SUCCESS||
                !Release.needsInstallReport(installed.versionCode,installed.versionName,code,target)){
                prefs.edit().remove("installError").remove("errorCode").remove("attempt").apply();
                return;
            }
        }catch(PackageManager.NameNotFoundException e){return;}
        String message;
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
            Intent prompt=result.getParcelableExtra(Intent.EXTRA_INTENT);
            if(prompt!=null)try{
                c.startActivity(prompt.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }catch(RuntimeException ignored){}
            message="无法打开系统确认界面";
        }else if(status==PackageInstaller.STATUS_FAILURE_ABORTED){
            message="安装已取消";
        }else{
            String reason=result.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            message="系统安装失败 ("+status+")"+(reason==null?"":"\n"+reason);
        }
        String detail="目标版本 "+target+"\n"+message;
        prefs.edit().putString("installError",detail).putInt("errorCode",code).apply();
    }
}
