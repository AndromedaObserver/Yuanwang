package cn.yuanwang.eye;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;

public class ReportJob extends JobService {
    static final int ID=305;
    static final String REPO="AndromedaObserver/Yuanwang-Diagnostics";
    static final String CREATE="https://github.com/settings/personal-access-tokens/new?name=Yuanwang&target_name=AndromedaObserver&issues=write&expires_in=90";
    static HttpsURLConnection open(String key,String path)throws Exception{
        HttpsURLConnection h=(HttpsURLConnection)new URL("https://api.github.com/repos/"+REPO+path).openConnection();
        h.setInstanceFollowRedirects(false);
        h.setUseCaches(false);
        h.setConnectTimeout(15000);h.setReadTimeout(15000);
        h.setRequestProperty("User-Agent","Yuanwang-Android");
        h.setRequestProperty("Authorization","Bearer "+key);
        return h;
    }
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("upload",0);}
    static boolean enabled(Context c){return prefs(c).contains("key");}
    static int send(String key,String text){
        HttpsURLConnection h=null;
        try{
            h=open(key,"");
            int status=h.getResponseCode();
            if(status!=200)return status==201?-1:status;
            try(java.io.InputStream in=h.getInputStream();
                java.util.Scanner reader=new java.util.Scanner(in,"UTF-8")){
                org.json.JSONObject repo=new org.json.JSONObject(reader.useDelimiter("\\A").next());
                if(!repo.getBoolean("private")||repo.getLong("id")!=1507684483L||
                    !REPO.equals(repo.getString("full_name")))return -1;
            }
            h.disconnect();
            byte[] data=new org.json.JSONObject().put("body",text).toString().getBytes(StandardCharsets.UTF_8);
            if(data.length>32768)return 413;
            h=open(key,"/issues/1/comments");
            h.setRequestMethod("POST");h.setDoOutput(true);
            h.setRequestProperty("Content-Type","application/json; charset=utf-8");
            h.setFixedLengthStreamingMode(data.length);
            try(OutputStream out=h.getOutputStream()){out.write(data);}
            return h.getResponseCode();
        }catch(Exception e){return 0;}
        finally{if(h!=null)h.disconnect();}
    }
    static String status(int code){
        if(code==-1)return "仓库身份或私有状态不符，已拦截";
        if(code==401||code==403||code==404)return "请检查令牌有效期、仓库及 Issues 写入权限（"+code+"）";
        return code==201?"上传成功":code==0?"连接失败":"服务返回 "+code;
    }
    static void settings(Main a){
        SharedPreferences p=prefs(a);
        String info="向 GitHub 私有仓库 "+REPO+" 的 Issue #1 发送最近 120 条计时、屏幕及铃声事件和系统状态。可能透露使用习惯。每次提醒或测试后自动发送，历史评论需手动删除。";
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle("自动回传日志").setNegativeButton("取消",null);
        if(enabled(a)){
            b.setMessage(info+"\n\n"+p.getString("status","已配对"))
                .setPositiveButton("立即上传",(d,i)->queue(a,true))
                .setNeutralButton("关闭回传",(d,i)->{
                    p.edit().clear().apply();
                    a.getSystemService(JobScheduler.class).cancel(ID);
                    Toast.makeText(a,"已关闭并移除令牌，已上传的评论仍保留",1).show();
                }).show();
            return;
        }
        EditText input=new EditText(a);
        input.setHint("粘贴 github_pat_ 开头的令牌");
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        b.setMessage(info+"\n\n仅选择 Yuanwang-Diagnostics，Issues 设为读写。验证时只发测试文字，成功后自动上传当前日志。").setView(input)
            .setNeutralButton("创建令牌",(d,i)->{
                try{a.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(CREATE)));}
                catch(ActivityNotFoundException e){Toast.makeText(a,"请用浏览器打开 GitHub",1).show();}
            })
            .setPositiveButton("验证并启用",(d,i)->{
                String key=input.getText().toString().trim();
                if(!key.matches("github_pat_[a-zA-Z0-9_]{20,240}")){Toast.makeText(a,"请使用 GitHub 细粒度令牌",1).show();return;}
                Toast.makeText(a,"正在验证连接",0).show();
                new Thread(()->{
                    int code=send(key,"远望闹钟诊断 · 配对测试");
                    a.runOnUiThread(()->{
                        if(a.isFinishing()||a.isDestroyed())return;
                        if(code==201){p.edit().putString("key",key).apply();queue(a,true);}
                        Toast.makeText(a,code==201?"配对成功，已开启自动回传":status(code)+"，未开启",1).show();
                    });
                }).start();
            }).show();
    }
    static void queue(Context c,boolean manual){
        if(!enabled(c))return;
        try{
            JobScheduler js=c.getSystemService(JobScheduler.class);
            if(!manual&&js.getPendingJob(ID)!=null)return;
            JobInfo job=new JobInfo.Builder(ID,new ComponentName(c,ReportJob.class))
                .setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(manual?0:30000)
                .setBackoffCriteria(60000,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build();
            boolean ok=js.schedule(job)==JobScheduler.RESULT_SUCCESS;
            String msg=ok?"等待联网和系统调度":"上传任务未能安排";
            prefs(c).edit().putString("status",msg).apply();
            if(manual)Toast.makeText(c,msg,0).show();
        }catch(RuntimeException ignored){Trace.log(c,"上传调度失败");}
    }
    volatile JobParameters current;
    public boolean onStartJob(JobParameters params){
        SharedPreferences p=prefs(this);
        String key=p.getString("key",null);
        if(key==null)return false;
        current=params;
        new Thread(()->{
            int result=0;
            try{
                String version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;
                String body=Trace.report(this,version);
                if(current==params&&key.equals(p.getString("key",null)))result=send(key,body);
            }catch(Exception ignored){}
            int code=result;
            new Handler(Looper.getMainLooper()).post(()->{
                if(current!=params)return;
                current=null;
                boolean retry=code==0||code==429||code>=500;
                if(key.equals(p.getString("key",null))){
                    String stamp=new java.text.SimpleDateFormat("MM-dd HH:mm",Locale.ROOT).format(new java.util.Date());
                    p.edit().putString("status",stamp+" "+status(code)+(retry?"，稍后重试":"")).apply();
                }
                jobFinished(params,retry&&enabled(this));
            });
        }).start();
        return true;
    }
    public boolean onStopJob(JobParameters params){current=null;return enabled(this);}
}
