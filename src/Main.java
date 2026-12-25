package cn.yuanwang.eye;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.media.RingtoneManager;
import android.os.*;
import android.provider.Settings;
import android.provider.AlarmClock;
import android.view.*;
import android.widget.*;

import static cn.yuanwang.eye.Cycle.*;

public class Main extends Activity {
    Cycle x;
    boolean clockPrompted;
    TextView count,status,time,primary,other,summary;
    Dial dial;
    Update update;
    Handler handler=new Handler(Looper.getMainLooper());
    int dark=0xff123f39, green=0xff146c59, muted=0xff50736a;
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView label(LinearLayout parent,String s,int size,int color,int h){
        TextView v=new TextView(this);
        v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setGravity(Gravity.CENTER);
        parent.addView(v,-1,dp(h));return v;
    }
    void round(TextView v,int color){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(32));v.setBackground(d);
    }
    public void onCreate(Bundle b){
        super.onCreate(b);
        Trace.log(this,"打开远望");
        Alarm.channel(this);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(0xfff5f8f2);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);box.setGravity(Gravity.CENTER);
        box.setPadding(dp(26),dp(18),dp(26),dp(18));
        scroll.addView(box);
        FrameLayout header=new FrameLayout(this);
        box.addView(header,-1,dp(48));
        TextView title=new TextView(this);
        title.setText("远 望");title.setTextSize(24);title.setTextColor(dark);
        title.setTypeface(Typeface.DEFAULT_BOLD);title.setGravity(Gravity.CENTER);
        header.addView(title,-1,-1);
        Button settings=new Button(this,null,android.R.attr.borderlessButtonStyle);
        settings.setText("设置");settings.setTextSize(16);settings.setTextColor(green);
        settings.setPadding(dp(10),0,dp(10),0);
        settings.setOnClickListener(v->showSettings());
        header.addView(settings,new FrameLayout.LayoutParams(-2,-1,Gravity.END));
        TextView installedVersion=label(box,"",14,muted,26);
        count=label(box,"",14,muted,34);
        int side=Math.min(dp(324),getResources().getDisplayMetrics().widthPixels-dp(52));
        FrameLayout scene=new FrameLayout(this);
        box.addView(scene,side,side);
        dial=new Dial();scene.addView(dial);
        LinearLayout face=new LinearLayout(this);face.setOrientation(LinearLayout.VERTICAL);
        face.setGravity(Gravity.CENTER);face.setPadding(0,0,0,side/6);
        scene.addView(face);
        status=label(face,"",15,green,32);
        time=label(face,"",Math.min(58,side/dp(5)),dark,78);
        time.setTypeface(Typeface.create("sans-serif-medium",0));
        summary=label(box,"",15,muted,66);
        primary=label(box,"",18,Color.WHITE,56);round(primary,green);
        other=label(box,"",16,green,54);
        primary.setOnClickListener(v->{
            x=Bell.read(this);
            long now=SystemClock.elapsedRealtime();
            if(x.state==WORK)x.pause(now);
            else if(x.state==DUE)x.rest(now);
            else if(x.state!=REST)x.start(now);
            save();
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
            else suggestExactAlarm();
        });
        other.setOnClickListener(v->{
            x=Bell.read(this);
            boolean immediate=x.state==IDLE;
            if(immediate)x.rest(SystemClock.elapsedRealtime());
            else if(x.state==DUE)x.start(SystemClock.elapsedRealtime());
            else {x.state=IDLE;x.held=false;}
            save();
            if(immediate&&!SystemClockAlarms.enabled(this))
                RingService.dispatch(this,x.end-x.restMs,x.end,false);
            if(immediate&&!SystemClockAlarms.enabled(this)&&Bell.prefs(this).getBoolean("clockBackup",false)
                &&x.state==REST&&!x.held&&!"off".equals(Bell.prefs(this).getString("tone",""))){
                try{
                    startActivity(new Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_LENGTH,(int)((x.remaining(SystemClock.elapsedRealtime())+999)/1000))
                        .putExtra(AlarmClock.EXTRA_MESSAGE,"远望 · 休息结束")
                        .putExtra(AlarmClock.EXTRA_SKIP_UI,true));
                    Trace.log(this,"已请求时钟倒计时");
                    return;
                }catch(RuntimeException e){
                    Trace.log(this,"时钟倒计时请求失败");
                    Toast.makeText(this,"无法打开系统时钟，远望将继续计时",1).show();
                }
            }
            suggestExactAlarm();
        });

        update=new Update(this,this::updateSettingsLabel);
        installedVersion.setText(update.installedLabel());
        setContentView(scroll);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        getWindow().setStatusBarColor(0xfff5f8f2);getWindow().setNavigationBarColor(0xfff5f8f2);
    }
    String updateLabel;
    PreferencesPage settingsPage;
    void updateSettingsLabel(String text){
        updateLabel=text;
        if(settingsPage!=null)settingsPage.updateAction.setText(text);
    }
    void showSettings(){
        settingsPage=new PreferencesPage(this,false);
        settingsPage.setOnDismissListener(d->{Alarm.stopPreview();settingsPage=null;});
        settingsPage.show();
    }
    protected void onDestroy(){
        if(update!=null&&update.prompt!=null)update.prompt.dismiss();
        if(settingsPage!=null)settingsPage.dismiss();
        super.onDestroy();
    }
    void systemAlarmSettings(){
        Alarm.stopPreview();
        boolean on=SystemClockAlarms.enabled(this);
        boolean limited=Build.VERSION.SDK_INT>=29&&!Settings.canDrawOverlays(this);
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("系统闹钟模式")
            .setMessage("每轮提前请手机时钟设置休息开始、结束两个闹钟，按整分钟向后取整。使用系统闹钟铃声，需手动停铃。\n\n暂停、通话、静音或关闭模式不会撤回已请求的闹钟，请在时钟中取消。系统可能拦截请求，请核对时钟列表。"
                +(limited?"\n\n未允许悬浮窗，后台新一轮暂由远望提醒。":"")
                +(on?SystemClockAlarms.status(this):""))
            .setPositiveButton(on?"关闭模式":"开启模式",(d,i)->{
                if(!on && SystemClockAlarms.silent(this)){
                    Toast.makeText(this,"请先在闹钟铃声中取消静音",1).show();
                    return;
                }
                SharedPreferences.Editor edit=Bell.prefs(this).edit().putBoolean(SystemClockAlarms.MODE,!on);
                if(!on)edit.putBoolean("clockBackup",false);
                edit.apply();
                if(on)SystemClockAlarms.clear(this);
                else SystemClockAlarms.plan(this,Bell.read(this));
            }).setNegativeButton("返回",null);
        android.widget.Button picker=new android.widget.Button(this);
        picker.setText("选择时钟应用");
        picker.setOnClickListener(v->SystemClockAlarms.choose(this));
        dialog.setView(picker);
        if(limited)dialog.setNeutralButton("悬浮窗权限",(d,i)->overlaySettings());
        dialog.show();
    }
    void clockBackupSettings(){
        if(SystemClockAlarms.enabled(this)){
            Toast.makeText(this,"系统闹钟模式已接管，请先关闭该模式",1).show();
            return;
        }
        SharedPreferences p=Bell.prefs(this);
        boolean enabled=p.getBoolean("clockBackup",false);
        new AlertDialog.Builder(this).setTitle("系统时钟备用提醒")
            .setMessage("点「立即远眺」时，同时请手机时钟按休息时长设置倒计时。自动循环和静音时不创建。\n\n时钟独立运行，可能和远望同时响铃。它不会跟随远望暂停、通话或结束，需要在时钟里停铃或取消。")
            .setPositiveButton(enabled?"关闭":"开启",(d,i)->p.edit().putBoolean("clockBackup",!enabled).apply())
            .setNegativeButton("返回",null).show();
    }
    boolean exempt(){
        return getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
    }
    void backgroundAccess(){
        Intent request=new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:"+getPackageName()));
        Intent details=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,request.getData());
        boolean allowed=exempt();
        Bell.prefs(this).edit().putBoolean("checkPowerReturn",true).apply();
        if(!allowed){
            try{startActivity(request);return;}catch(RuntimeException ignored){}
            try{startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));return;}
            catch(RuntimeException ignored){}
        }
        try{startActivity(details);}
        catch(RuntimeException e){
            Bell.prefs(this).edit().remove("checkPowerReturn").apply();
            Toast.makeText(this,"请长按远望图标，在应用信息中允许后台活动",1).show();
        }
    }
    void checkPowerReturn(){
        SharedPreferences p=Bell.prefs(this);
        if(!p.getBoolean("checkPowerReturn",false))return;
        p.edit().remove("checkPowerReturn").apply();
        boolean ok=exempt();
        Trace.log(this,"返回后台设置 电池优化豁免="+ok);
        ReportJob.queue(this,false);
        Toast.makeText(this,ok?"已确认电池优化豁免":"电池优化仍生效，请在电池设置中允许远望后台活动",1).show();
    }
    void suggestBackground(){
        SharedPreferences p=Bell.prefs(this);
        if(!Watch.realme()||p.getBoolean("powerAsked",false)||exempt())return;
        p.edit().putBoolean("powerAsked",true).apply();
        new AlertDialog.Builder(this).setTitle("允许远望在后台运行")
            .setMessage("电池优化可能让锁屏和后台提醒延迟。点「去设置」，在系统提示中允许远望不受电池优化限制。可能增加耗电。")
            .setPositiveButton("去设置",(d,i)->backgroundAccess())
            .setNegativeButton("稍后",null).show();
    }
    void lockSettings(){
        boolean on=Watch.compatibility(this);
        boolean exempt=exempt();
        new AlertDialog.Builder(this).setTitle("熄屏兼容模式")
            .setMessage("计时中熄屏后，最多约 25 分钟保持处理器运行，不点亮屏幕，可能增加耗电。亮屏、暂停或通话时释放。真我手机默认开启。\n\n"
                +(exempt?"系统电池优化已豁免。":"系统电池优化仍生效，请点「允许后台」。")
                +(Watch.realme()?"\n\n真我手机还请检查「设置 → 电池 → 省电设置 → 应用耗电管理 → 远望」，允许后台活动。":""))
            .setPositiveButton(on?"关闭兼容模式":"开启兼容模式",(d,i)->{
                Bell.prefs(this).edit().putBoolean("lockCompat",!on).apply();
                Cycle current=Bell.read(this);
                if(current.running())Bell.sync(this,current);
            }).setNeutralButton(exempt?"应用信息":"允许后台",(d,i)->backgroundAccess())
            .setNegativeButton("返回",null).show();
    }
    boolean suggestedExact;
    public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)suggestExactAlarm();
    }
    void suggestExactAlarm(){
        if(x==null||!x.running()||isFinishing())return;
        if(Bell.exact(this)){suggestBackground();return;}
        if(suggestedExact)return;
        suggestedExact=true;
        new AlertDialog.Builder(this).setTitle("开启锁屏准时提醒")
            .setMessage("精确定时尚未开启，锁屏后闹钟可能延迟。请在系统中允许远望使用“闹钟和提醒”，返回后会自动重新安排计时。")
            .setPositiveButton("去开启",(dialog,i)->exactSettings())
            .setNegativeButton("稍后",null).show();
    }
    void exactSettings(){
        if(Bell.exact(this))Toast.makeText(this,"精确定时已开启",0).show();
        else try{startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.parse("package:"+getPackageName())));}
        catch(RuntimeException e){Toast.makeText(this,"请在系统特殊应用权限中允许远望使用闹钟和提醒",1).show();}
    }
    void diagnostics(){
        String report=Trace.report(this,update.installedLabel());
        new AlertDialog.Builder(this).setTitle("诊断日志 · 最近 120 条").setMessage(report)
            .setPositiveButton("分享日志",(d,i)->{
                Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT,report).putExtra(Intent.EXTRA_SUBJECT,"远望闹钟诊断");
                try{startActivity(Intent.createChooser(send,"分享给信任的人"));}
                catch(ActivityNotFoundException e){Toast.makeText(this,"请改用复制日志",1).show();}
            })
            .setNegativeButton("复制日志",(d,i)->getSystemService(ClipboardManager.class)
                .setPrimaryClip(ClipData.newPlainText("远望诊断",report)))
            .setNeutralButton("清空",(d,i)->new AlertDialog.Builder(this).setMessage("清空本机诊断日志？")
                .setPositiveButton("清空",(a,b)->{
                    Trace.store(this).edit().remove("events").remove("sleep").apply();
                    Bell.prefs(this).edit().remove("lastAlert").apply();
                }).setNegativeButton("取消",null).show()).show();
    }
    void testAlert(){
        android.media.AudioManager audio=getSystemService(android.media.AudioManager.class);
        int stream=android.media.AudioManager.STREAM_ALARM;
        String message="闹钟音量 "+audio.getStreamVolume(stream)+"/"+audio.getStreamMaxVolume(stream)
            +" · "+soundName()+"\n最近记录  "+Bell.prefs(this).getString("lastAlert","暂无")
            +"\n电池优化："+(exempt()?"已豁免":"未豁免")
            +"\n\n选好时间后请熄屏、切到其他应用或系统分身。测试只提醒一次，不会改变当前计时。";
        new AlertDialog.Builder(this).setTitle("锁屏测试与提醒记录").setMessage(message)
            .setNeutralButton(exempt()?"应用信息":"允许后台",(d,i)->backgroundAccess())
            .setPositiveButton("15 秒测试",(d,i)->scheduleTest(15))
            .setNegativeButton("2 分钟测试",(d,i)->scheduleTest(120)).show();
    }
    void scheduleTest(int seconds){
        if(!Bell.exact(this)){exactSettings();return;}
        long due=SystemClock.elapsedRealtime()+seconds*1000L;
        if(Bell.scheduleExact(this,Bell.TEST,due)){
            Alarm.record(this,seconds+" 秒测试已安排，等待系统触发");
            Toast.makeText(this,"请熄屏或切到后台，"+seconds+" 秒后测试",1).show();
        }else Toast.makeText(this,"无法安排测试，请检查闹钟和提醒权限",1).show();
    }
    void setMode(boolean force){
        Bell.prefs(this).edit().putBoolean("strict",force).apply();
        if(force && !Settings.canDrawOverlays(this))overlaySettings();
        x=Bell.read(this);
        Bell.sync(this,x);
        paint();
    }
    void overlaySettings(){
        try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:"+getPackageName())));}
        catch(ActivityNotFoundException e){Toast.makeText(this,"请在设置中允许远望显示在其他应用上层",1).show();}
    }
    void notificationSettings(){
        try{
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
        }catch(ActivityNotFoundException e){Toast.makeText(this,"请在系统设置中管理通知权限",0).show();}
    }
    String soundName(){
        String tone=Bell.prefs(this).getString("tone","");
        return tone.isEmpty()?"系统闹钟":tone.equals("off")?"静音":"自选铃声";
    }
    void pickTone(){
        String old=Bell.prefs(this).getString("tone","");
        Intent picker=new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT,true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                old.startsWith("content:")?Uri.parse(old):Settings.System.DEFAULT_ALARM_ALERT_URI);
        try{startActivityForResult(picker,12);}
        catch(RuntimeException e){Toast.makeText(this,"本机无法打开系统铃声选择器",0).show();}
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code!=12||result!=RESULT_OK||data==null)return;
        Uri uri=data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        if(uri==null)return;
        if(!"content".equals(uri.getScheme())){
            Toast.makeText(this,"请重新选择系统铃声",0).show();return;
        }
        Bell.prefs(this).edit().putString("tone",RingtoneManager.isDefault(uri)?"":uri.toString()).apply();
    }
    boolean notifications(){
        NotificationManager n=getSystemService(NotificationManager.class);
        NotificationChannel channel=n.getNotificationChannel(Bell.CHANNEL);
        return n.areNotificationsEnabled() && channel!=null && channel.getImportance()!=0;
    }
    boolean strict(){return Bell.prefs(this).getBoolean("strict",false)&&Settings.canDrawOverlays(this);}
    void save(){
        Bell.save(this,x);Bell.sync(this,x);paint();handler.removeCallbacks(clock);handler.post(clock);
        if(x.running())SystemClockAlarms.plan(this,x);
        else {Alarm.stop();SystemClockAlarms.warn(this);}
    }
    void paint(){
        int s=x.state;
        status.setText(new String[]{"准备开始","距离下次远眺","已暂停","该休息了","请看向远方"}[s]);
        primary.setText(new String[]{"开始护眼","暂停计时","继续计时","开始远眺","休息结束后自动继续"}[s]);
        primary.setEnabled(s!=REST);
        summary.setText("每 "+(x.work/60000)+" 分钟休息 "+(x.restMs/60000)+" 分钟，远眺 6 米外");
        other.setText(s==IDLE?"立即远眺 "+(x.restMs/60000)+" 分钟":s==DUE?"跳过，开始下一轮":"结束本轮");
        count.setText("今日已完成  "+Bell.prefs(this).getInt(Bell.today(),0)+"  次远眺");
        if(x.held)status.setText("自动暂停中");
        getWindow().getDecorView().setKeepScreenOn(s==REST&&!x.held);
        refresh();
    }
    void refresh(){
        long ms=x.remaining(SystemClock.elapsedRealtime());
        time.setText(countdown(ms));
        dial.fraction=(float)ms/(x.state==REST?x.restMs:x.work);dial.invalidate();
    }
    Runnable clock=new Runnable(){public void run(){
        Cycle old=x;
        x=Bell.read(Main.this);
        if(x.running()&&Bell.advance(Main.this,x,SystemClock.elapsedRealtime()))Bell.updateWatch(Main.this,x);
        if(old.state!=x.state||old.held!=x.held||old.end!=x.end||old.work!=x.work||old.restMs!=x.restMs)paint();
        else refresh();
        if(x.running())handler.postDelayed(this,500);
    }};
    protected void onStart(){
        super.onStart();
        SystemClockAlarms.visible=true;
        Trace.log(this,"远望界面可见");
    }
    protected void onStop(){
        SystemClockAlarms.visible=false;
        Trace.log(this,"远望界面离开");
        super.onStop();
    }
    protected void onResume(){
        super.onResume();
        checkPowerReturn();
        x=Bell.read(this);
        boolean advanced=false;
        if(x.running()){
            Bell.save(this,x);
            advanced=Bell.advance(this,x,SystemClock.elapsedRealtime());
            if(!advanced)Bell.schedule(this,x);
            Bell.updateWatch(this,x);
        }
        paint();handler.removeCallbacks(clock);clock.run();
        if(!advanced)SystemClockAlarms.plan(this,x);
        update.resume();
    }
    protected void onPause(){update.pause();Alarm.stopPreview();handler.removeCallbacks(clock);super.onPause();}
    class Dial extends View {
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        float fraction;
        Dial(){super(Main.this);}
        protected void onDraw(Canvas c){
            c.scale(getWidth()/320f,getHeight()/320f);
            Path circle=new Path();circle.addCircle(160,160,142,Path.Direction.CW);
            c.save();c.clipPath(circle);
            c.drawColor(0xffe2efe6);
            p.setStyle(Paint.Style.FILL);p.setColor(0xffffca77);c.drawCircle(215,207,24,p);
            int[] colors={0xffbad9cc,0xff89bca9,0xff508f7c,0xff286b5f};
            for(int j=0;j<4;j++){
                Path hill=new Path();hill.moveTo(0,330);
                for(int i=0;i<=320;i+=2)hill.lineTo(i,216+j*21+(float)(19*Math.sin(i*.024+j*2)+7*Math.cos(i*.043+j)));
                hill.lineTo(320,330);hill.close();p.setColor(colors[j]);c.drawPath(hill,p);
            }
            c.restore();
            p.setStrokeWidth(8);p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);
            p.setColor(0xffd6e6dd);c.drawCircle(160,160,153,p);
            p.setColor(green);c.drawArc(7,7,313,313,-90,360*fraction,false,p);
        }
    }
}
