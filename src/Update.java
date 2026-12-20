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
    final TextView button;
    final SharedPreferences prefs;
    final PackageInfo current;
    boolean busy,waiting;
    String ready;
    Update(Activity activity,TextView view){
        a=activity;button=view;prefs=a.getSharedPreferences("updates",0);
        try{current=a.getPackageManager().getPackageInfo(a.getPackageName(),PackageManager.GET_SIGNATURES);}
        catch(Exception e){throw new IllegalStateException(e);}
        worker.execute(()->UpdateJob.schedule(activity.getApplicationContext()));
        reset();
        button.setOnClickListener(v->manualUpdate());
    }
    void manualUpdate(){
        if(busy)toast("正在检查更新…");
        else if(ready!=null)offer();
        else check(true);
    }
    String installedLabel(){return "当前版本 "+current.versionName;}
    void reset(){button.setText("自动检查已开启 · 检查更新");}
    void resume(){

        if(waiting){
            waiting=false;
            if(a.getPackageManager().canRequestPackageInstalls())install();
            return;
        }
        if(busy||ready!=null)return;
        File cached=ApkProvider.apk(a);
        if(cached.isFile()){
            try{
                PackageInfo info=inspect(cached);
                if(info.versionCode>current.versionCode){
                    ready=info.versionName;
                    button.setText("新版 "+ready+" 已下载   ·   点击安装");
                    return;
                }
            }catch(RuntimeException ignored){}
            cached.delete();
        }
        if(Release.due(System.currentTimeMillis(),prefs.getLong("checked",0))
            ||prefs.getInt("available",0)>current.versionCode)check(false);
    }
    static PackageInfo fetch(Context c,boolean manual)throws Exception{
        SharedPreferences p=c.getSharedPreferences("updates",0);
        PackageInfo installed=c.getPackageManager().getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES);
        File cached=ApkProvider.apk(c);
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
            boolean newer=info.versionCode>installed.versionCode;
            if(newer&&!temp.renameTo(cached))throw new IOException();
            p.edit().putLong("checked",System.currentTimeMillis()).putInt("available",info.versionCode).apply();
            return newer?info:null;
        }finally{temp.delete();}
    }
    void check(boolean manual){
        if(busy)return;
        busy=true;
        button.setText("正在检查更新…");
        worker.execute(()->{
            try{
                PackageInfo info=fetch(a,manual);
                a.runOnUiThread(()->{
                    busy=false;
                    if(a.isFinishing()||a.isDestroyed())return;
                    if(info!=null){
                        ready=info.versionName;
                        button.setText("新版 "+ready+" 已下载   ·   点击安装");
                        if(a.hasWindowFocus()){
                            prefs.edit().putInt("notified",info.versionCode).apply();
                            offer();
                        }
                    }else{
                        reset();
                        if(manual)toast(installedLabel()+"，已是最新版本");
                    }
                });
            }catch(Exception e){
                a.runOnUiThread(()->{
                    busy=false;
                    button.setText("更新检查失败   ·   点击重试");
                    if(manual)toast(e instanceof SecurityException?"安装包验证失败，已停止更新":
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
    void offer(){
        new AlertDialog.Builder(a).setTitle("更新到远望 "+ready)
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
            if(inspect(ApkProvider.apk(a)).versionCode<=current.versionCode)throw new SecurityException();
            a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(ApkProvider.URI,"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }catch(Exception e){waiting=false;ready=null;reset();toast("无法打开安装包，请检查安装权限并重新检查更新");}
    }
    void toast(String text){Toast.makeText(a,text,Toast.LENGTH_LONG).show();}
}
