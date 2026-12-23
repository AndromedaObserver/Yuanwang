package cn.yuanwang.eye;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.provider.Settings;
import android.widget.*;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

final class Update {
    static final String URL_APK=Release.url(Repository.NAME);
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Activity a;
    final java.util.function.Consumer<String> showStatus;
    final SharedPreferences prefs;
    final PackageInfo current;
    boolean busy,waiting;
    // Main thread only. Settings is a dialog, so the activity stays resumed
    // even while its own window lacks focus.
    static Update foreground;
    AlertDialog prompt;
    int shown,readyCode;
    void pause(){if(foreground==this)foreground=null;}
    String ready;
    Update(Activity activity,java.util.function.Consumer<String> showStatus){
        a=activity;this.showStatus=showStatus;prefs=a.getSharedPreferences("updates",0);
        try{current=a.getPackageManager().getPackageInfo(a.getPackageName(),PackageManager.GET_SIGNATURES);}
        catch(Exception e){throw new IllegalStateException(e);}
        worker.execute(()->UpdateJob.schedule(activity.getApplicationContext()));
        reset();
    }
    void manualUpdate(){
        if(busy)toast("正在检查更新…");
        else if(ready!=null)offer();
        else {toast("正在检查更新…");check(true);}
    }
    String installedLabel(){return "当前版本 "+current.versionName;}
    void reset(){showStatus.accept("检查更新 · 自动检查已开启");}
    static final class OlderDownload extends IOException {}
    static File apk(Context c){return new File(c.getCacheDir(),"ready.apk");}
    void resume(){
        foreground=this;
        String error=prefs.getString("installError",null);
        if(error!=null){
            int code=prefs.getInt("errorCode",0);
            prefs.edit().remove("installError").remove("errorCode").apply();
            if(!Release.needsInstallReport(current.versionCode,current.versionName,code,Release.legacyTarget(error)))
                error=null;
        }
        if(error!=null){
            new AlertDialog.Builder(a).setTitle("更新未完成").setMessage(installedLabel()+"\n"+error)
                .setPositiveButton("知道了",null).show();
        }

        if(waiting){
            waiting=false;
            if(a.getPackageManager().canRequestPackageInstalls())install();
            return;
        }
        if(busy)return;
        ready=null;
        reset();
        File cached=apk(a);
        if(cached.isFile()){
            PackageInfo info=null;
            try{info=inspect(cached);}catch(RuntimeException ignored){}
            if(info!=null&&info.versionCode>current.versionCode){
                if(error!=null)shown=info.versionCode;
                downloaded(info,false);
                return;
            }
            cached.delete();
        }
        if(error!=null)return;
        if(Release.due(System.currentTimeMillis(),prefs.getLong("checked",0))
            ||prefs.getInt("available",0)>current.versionCode)check(false);
    }
    static PackageInfo fetch(Context c,boolean manual)throws Exception{
        SharedPreferences p=c.getSharedPreferences("updates",0);
        PackageInfo installed=c.getPackageManager().getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES);
        File cached=apk(c);
        if(!manual&&!Release.due(System.currentTimeMillis(),p.getLong("checked",0))){
            if(cached.isFile()){
                try{
                    PackageInfo info=inspect(c,installed,cached);
                    if(info.versionCode>installed.versionCode)return info;
                }catch(SecurityException ignored){}
            }
            if(p.getInt("available",0)<=installed.versionCode)return null;
        }
        File temp=new File(c.getCacheDir(),"update.part.apk");
        try{
            download(temp);
            PackageInfo info=inspect(c,installed,temp);
            if(info.versionCode<installed.versionCode)throw new OlderDownload();
            boolean newer=info.versionCode>installed.versionCode;
            if(newer&&!temp.renameTo(cached))throw new IOException();
            p.edit().putLong("checked",System.currentTimeMillis()).putInt("available",info.versionCode).apply();
            if(!newer)cached.delete();
            return newer?info:null;
        }finally{temp.delete();}
    }
    void check(boolean manual){
        if(busy)return;
        busy=true;
        showStatus.accept("正在检查更新…");
        worker.execute(()->{
            try{
                PackageInfo info=fetch(a,manual);
                a.runOnUiThread(()->{
                    busy=false;
                    if(info!=null){
                        dispatch(a,info,manual);
                    }else{
                        if(a.isFinishing()||a.isDestroyed())return;
                        reset();
                        if(manual)toast(installedLabel()+"，已是最新版本");
                    }
                });
            }catch(Exception e){
                a.runOnUiThread(()->{
                    busy=false;
                    showStatus.accept("更新检查失败   ·   点击重试");
                    if(manual)toast(e instanceof OlderDownload?"下载的版本低于当前版本，已停止更新":
                        e instanceof SecurityException?"安装包验证失败，已停止更新":
                        e instanceof ProtocolException?"下载内容不是完整的 APK，请检查网络后重试":"无法获取更新，请检查网络或稍后重试");
                });
            }
        });
    }
    PackageInfo inspect(File f){return inspect(a,current,f);}
    static PackageInfo inspect(Context a,PackageInfo current,File f){
        PackageInfo info=a.getPackageManager().getPackageArchiveInfo(f.getPath(),PackageManager.GET_SIGNATURES);
        if(info==null)throw new SecurityException();
        if(!current.packageName.equals(info.packageName)||info.signatures==null||info.signatures.length!=1
           ||!Arrays.equals(current.signatures,info.signatures))throw new SecurityException();
        return info;
    }
    static void download(File f)throws IOException{
        HttpsURLConnection c=(HttpsURLConnection)new URL(URL_APK).openConnection();
        c.setRequestProperty("User-Agent","Yuanwang-Android");c.setConnectTimeout(10000);c.setReadTimeout(20000);c.setUseCaches(false);
        c.setRequestProperty("Accept-Encoding","identity");
        try{
            if(c.getResponseCode()!=200)throw new IOException();
            long expected=c.getContentLengthLong();
            if(expected>16777216)throw new ProtocolException();
            try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(f)){
                byte[] buf=new byte[16384];int n,total=0;
                while((n=in.read(buf))!=-1){
                    total+=n;if(total>16777216)throw new IOException();
                    out.write(buf,0,n);
                }
            }
            try(DataInputStream data=new DataInputStream(new FileInputStream(f))){
                if(f.length()<4||!Release.validDownload(expected,f.length(),data.readInt()))
                    throw new ProtocolException();
            }
        }finally{c.disconnect();}
    }
    static void dispatch(Context c,PackageInfo info,boolean manual){
        Update u=foreground;
        if(u!=null&&!u.a.isFinishing()&&!u.a.isDestroyed()&&!u.busy&&!u.waiting){
            u.downloaded(info,manual);
        }else UpdateJob.notifyReady(c.getApplicationContext(),info);
    }
    void downloaded(PackageInfo info,boolean manual){
        if(info.versionCode<=current.versionCode)return;
        if(prompt!=null&&prompt.isShowing()&&shown!=info.versionCode)prompt.dismiss();
        ready=info.versionName;
        readyCode=info.versionCode;
        showStatus.accept("新版 "+ready+" · 点击安装");
        if(Release.shouldOffer(current.versionCode,readyCode,shown,foreground==this,manual))offer();
    }
    void offer(){
        if(prompt!=null&&prompt.isShowing())return;
        if(foreground!=this||a.isFinishing()||a.isDestroyed())return;
        shown=readyCode;
        prefs.edit().putInt("notified",shown).apply();
        a.getSystemService(NotificationManager.class).cancel(UpdateJob.ID);
        prompt=new AlertDialog.Builder(a).setTitle("更新到远望 "+ready)
            .setMessage(installedLabel()+"\n待安装版本 "+ready+"\n\n新版已下载并通过签名验证。首次更新时，请允许远望安装应用，再按系统提示确认安装。")
            .setNeutralButton("重新下载",(d,i)->{ready=null;check(true);})
            .setNegativeButton("稍后",null).setPositiveButton("安装更新",(d,i)->install()).show();
    }
    void install(){
        try{
            if(!a.getPackageManager().canRequestPackageInstalls()){
                waiting=true;
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));
                return;
            }
            if(busy)return;
            String requested=ready;
            busy=true;
            showStatus.accept("正在准备安装…");
            prefs.edit().remove("installError").remove("errorCode").apply();
            worker.execute(()->{
                String failure=null;
                try{
                    PackageInfo installed=a.getPackageManager().getPackageInfo(a.getPackageName(),PackageManager.GET_SIGNATURES);
                    File file=apk(a);
                    PackageInfo target=inspect(a,installed,file);
                    if(!Release.matchesUpdate(installed.versionCode,target.versionCode,requested,target.versionName))
                        failure="安装包版本已变化，请重新检查更新";
                    else InstallResult.submit(a,file,target);
                }catch(Exception e){
                    failure="无法提交安装包，请重新下载或检查安装权限";
                }
                String error=failure;
                a.runOnUiThread(()->{
                    busy=false;
                    if(a.isFinishing()||a.isDestroyed())return;
                    if(error!=null){ready=null;reset();toast(error);}
                    else showStatus.accept("新版 "+requested+" 已提交 · 点击重试");
                });
            });
        }catch(Exception e){waiting=false;ready=null;reset();toast("无法打开安装包，请检查安装权限并重新检查更新");}
    }
    void toast(String text){Toast.makeText(a,text,Toast.LENGTH_LONG).show();}
}
