package cn.yuanwang.eye;

import android.app.*;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

final class PreferencesPage extends Dialog {
    private static final int PAPER=0xfff5f8f2, MINT=0xffe9f3ed;
    private final Main a;
    private final SharedPreferences prefs;
    private final LinearLayout body;
    private final boolean advanced;
    private PreferencesPage details;
    private TextView hint,tone,preview,notification,exact,compat,upload,clockBackup,systemAlarms;
    private TextView timing;
    TextView updateAction;
    private LinearLayout duration;
    private TextView[] modes,lengths;
    private final int[] seconds={3,5,10};

    PreferencesPage(Main activity,boolean advanced){
        super(activity,android.R.style.Theme_Material_Light_NoActionBar);
        a=activity;
        this.advanced=advanced;
        prefs=Bell.prefs(a);
        Window w=getWindow();
        w.setStatusBarColor(PAPER);
        w.setNavigationBarColor(PAPER);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root=column();
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(PAPER);
        int margin=Math.max(dp(18),(a.getResources().getDisplayMetrics().widthPixels-dp(520))/2);
        root.setPadding(margin,dp(8),margin,0);
        LinearLayout header=row(root);
        View back=new View(a){
            protected void onDraw(Canvas c){
                Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(a.dark);p.setStrokeWidth(dp(2));p.setStrokeCap(Paint.Cap.ROUND);
                float y=getHeight()/2f;
                c.drawLine(dp(17),y-dp(8),dp(9),y,p);
                c.drawLine(dp(9),y,dp(17),y+dp(8),p);
            }
        };
        back.setContentDescription("返回");
        action(back,this::dismiss);
        header.addView(back,dp(48),dp(56));
        expand(header,text(advanced?"高级设置":"设置",23,a.dark,true));
        header.addView(new View(a){
            protected void onDraw(Canvas c){
                c.scale(getWidth()/100f,getHeight()/48f);
                Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(0xffefb969);c.drawCircle(68,15,8,p);
                Path hills=new Path();
                hills.moveTo(0,39);hills.cubicTo(29,35,35,0,62,25);
                hills.quadTo(79,39,100,39);
                p.setColor(0xffb7d8c5);c.drawPath(hills,p);
                hills.reset();hills.moveTo(19,39);hills.cubicTo(54,39,68,10,100,39);
                p.setColor(0xff559580);c.drawPath(hills,p);
            }
        },dp(90),dp(44));
        ScrollView scroll=new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll,-1,-1);
        body=column();
        body.setPadding(0,dp(10),0,dp(24));
        scroll.addView(body);
        if(advanced)buildAdvanced();else buildMain();
        setContentView(root);
        refresh();
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)refresh();
    }
    @Override protected void onStop(){
        if(details!=null)details.dismiss();
        super.onStop();
    }
    private int dp(int n){return a.dp(n);}
    private LinearLayout column(){
        LinearLayout l=new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    private LinearLayout row(LinearLayout parent){
        LinearLayout r=new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(r,-1,-2);
        return r;
    }
    private TextView text(String label,int size,int color,boolean bold){
        TextView t=new TextView(a);
        t.setText(label);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    private void expand(LinearLayout parent,View child){
        parent.addView(child,new LinearLayout.LayoutParams(0,-2,1));
    }
    private GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);d.setCornerRadius(dp(radius));
        return d;
    }
    private void action(View v,Runnable click){
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x21146c59),null,shape(Color.WHITE,14)));
        v.setOnClickListener(view->click.run());
    }
    private LinearLayout card(String title){
        LinearLayout box=column();
        box.setBackground(shape(Color.WHITE,22));
        box.setPadding(dp(16),dp(6),dp(16),dp(8));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin=dp(14);
        body.addView(box,lp);
        if(title!=null){
            TextView h=text(title,17,a.dark,true);
            h.setMinHeight(dp(48));box.addView(h);
        }
        return box;
    }
    private void divider(LinearLayout box){
        View v=new View(a);v.setBackgroundColor(0xffedf1ed);
        box.addView(v,-1,Math.max(1,dp(1)));
    }
    private TextView link(LinearLayout box,String title,Runnable click){
        LinearLayout r=row(box);
        r.setMinimumHeight(dp(54));
        expand(r,text(title,16,a.dark,false));
        TextView value=text("",14,a.muted,false);
        r.addView(value);
        r.addView(text("  ›",23,0xff719487,false));
        action(r,click);
        return value;
    }
    private TextView[] choices(LinearLayout box,String[] labels,java.util.function.IntConsumer select){
        LinearLayout strip=row(box);
        strip.setPadding(dp(4),dp(4),dp(4),dp(4));
        strip.setBackground(shape(MINT,18));
        TextView[] buttons=new TextView[labels.length];
        for(int i=0;i<labels.length;i++){
            int index=i;
            TextView t=text(labels[i],15,a.dark,true);
            t.setGravity(Gravity.CENTER);t.setMinHeight(dp(48));
            expand(strip,t);
            action(t,()->{select.accept(index);refresh();});
            buttons[i]=t;
        }
        return buttons;
    }
    private void select(TextView button,boolean active){
        button.setSelected(active);
        button.setTextColor(active?Color.WHITE:a.green);
        button.setBackground(active?shape(a.green,14):null);
    }
    private EditText minuteInput(LinearLayout parent,String title,long ms){
        LinearLayout group=column();
        group.setPadding(dp(6),0,dp(6),0);
        expand(parent,group);
        TextView name=text(title,15,a.dark,true);
        name.setGravity(Gravity.CENTER);
        group.addView(name,-1,dp(38));
        EditText value=new EditText(a);
        value.setSingleLine();
        value.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        value.setSelectAllOnFocus(true);
        value.setGravity(Gravity.CENTER);
        value.setTextSize(26);value.setTextColor(a.green);
        value.setBackground(shape(MINT,14));
        value.setText(Long.toString(ms/60000));
        value.setContentDescription(title+"，分钟");
        group.addView(value,-1,dp(60));
        return value;
    }
    private int readMinutes(EditText field){
        int value=0;
        try{value=Cycle.minutes(Integer.parseInt(field.getText().toString().trim()),0);}
        catch(NumberFormatException ignored){}
        if(value==0){field.requestFocus();field.setError("请输入 1–99 的整数");}
        return value;
    }
    private void editTiming(){
        Cycle current=Bell.read(a);
        LinearLayout box=column();
        box.setPadding(dp(16),dp(10),dp(16),0);
        LinearLayout inputs=row(box);
        EditText work=minuteInput(inputs,"专注时长",current.nextWork);
        EditText rest=minuteInput(inputs,"休息时长",current.nextRest);
        TextView note=text("单位为分钟，可填 1–99。计时中或暂停时修改，下一轮生效。",14,a.muted,false);
        note.setPadding(dp(6),dp(14),dp(6),dp(4));box.addView(note);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("计时时长").setView(box)
            .setNegativeButton("取消",null).setNeutralButton("恢复默认",null)
            .setPositiveButton("保存",null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            work.setText("20");rest.setText("5");work.setError(null);rest.setError(null);
        });
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int focus=readMinutes(work);if(focus==0)return;
            int pause=readMinutes(rest);if(pause==0)return;
            prefs.edit().putInt("workMinutes",focus).putInt("restMinutes",pause).apply();
            a.x=Bell.read(a);
            a.paint();refresh();dialog.dismiss();
            Toast.makeText(a,a.x.pending()?"已保存，下一轮生效":"计时时长已保存",Toast.LENGTH_SHORT).show();
        });
    }
    private void buildMain(){
        timing=link(card(null),"计时时长",this::editTiming);
        LinearLayout mode=card("休息模式");
        modes=choices(mode,new String[]{"温和提醒","强制休息"},i->a.setMode(i==1));
        hint=text("",14,a.muted,false);
        hint.setPadding(dp(2),dp(10),dp(2),dp(8));
        mode.addView(hint);
        LinearLayout sound=card(null);
        LinearLayout top=row(sound);
        expand(top,text("铃声与振动",17,a.dark,true));
        top.setMinimumHeight(dp(50));
        preview=text("▶  试听",14,a.green,true);
        preview.setGravity(Gravity.CENTER);
        preview.setMinHeight(dp(48));preview.setMinWidth(dp(72));
        action(preview,()->Alarm.play(a,true));
        top.addView(preview);
        systemAlarms=link(sound,"系统闹钟模式",a::systemAlarmSettings);
        tone=link(sound,"闹钟铃声",this::chooseTone);
        duration=column();
        sound.addView(duration,-1,-2);
        TextView label=text("响铃时长",14,a.muted,false);
        label.setMinHeight(dp(36));duration.addView(label);
        lengths=choices(duration,new String[]{"3 秒","5 秒","10 秒"},i->{
            Alarm.stopPreview();
            prefs.edit().putInt("seconds",seconds[i]).apply();
        });
        duration.setPadding(0,0,0,dp(12));
        Switch buzz=new Switch(a);
        buzz.setText("振动");buzz.setTextColor(a.dark);buzz.setTextSize(16);
        buzz.setMinHeight(dp(54));
        buzz.setChecked(prefs.getBoolean("buzz",true));
        int[][] states={{android.R.attr.state_checked},{}};
        buzz.setThumbTintList(new ColorStateList(states,new int[]{a.green,0xfff5f5f5}));
        buzz.setTrackTintList(new ColorStateList(states,new int[]{0xff9fd0bb,0xffbfcac6}));
        buzz.setOnCheckedChangeListener((v,on)->{
            Alarm.stopPreview();prefs.edit().putBoolean("buzz",on).apply();
        });
        sound.addView(buzz,-1,-2);
        link(card(null),"高级设置",()->{
            Alarm.stopPreview();
            details=new PreferencesPage(a,true);
            details.show();
        });
        updateAction=text(a.updateLabel,14,a.muted,false);
        updateAction.setMinHeight(dp(48));updateAction.setGravity(Gravity.CENTER);
        action(updateAction,a.update::manualUpdate);
        body.addView(updateAction,-1,-2);
    }
    private void chooseTone(){
        Alarm.stopPreview();
        new AlertDialog.Builder(a).setTitle("闹钟铃声")
            .setItems(new String[]{"跟随系统闹钟","选择其他铃声","静音"},(d,i)->{
                if(i==1){a.pickTone();return;}
                prefs.edit().putString("tone",i==0?"":"off").apply();
                if(i==2)SystemClockAlarms.warn(a);
                else SystemClockAlarms.plan(a,Bell.read(a));
                refresh();
            }).setNegativeButton("取消",null).show();
    }
    private void buildAdvanced(){
        LinearLayout alerts=card("系统提醒");
        notification=link(alerts,"通知设置",a::notificationSettings);
        divider(alerts);
        exact=link(alerts,"闹钟和提醒",a::exactSettings);
        divider(alerts);
        compat=link(alerts,"熄屏兼容模式",a::lockSettings);
        divider(alerts);
        clockBackup=link(alerts,"系统时钟备用提醒",a::clockBackupSettings);
        LinearLayout check=card("测试与诊断");
        link(check,"锁屏测试与提醒记录",a::testAlert);
        divider(check);
        link(check,"诊断日志",a::diagnostics);
        divider(check);
        upload=link(check,"自动回传日志",()->ReportJob.settings(a));
    }
    private String state(boolean on){return on?"已开启":"已关闭";}
    private void refresh(){
        if(advanced){
            notification.setText(state(a.notifications()));
            exact.setText(Bell.exact(a)?"已开启":"去授权");
            compat.setText(state(Watch.compatibility(a)));
            clockBackup.setText(state(prefs.getBoolean("clockBackup",false)));
            upload.setText(state(ReportJob.enabled(a)));
            return;
        }
        Cycle cycle=Bell.read(a);
        timing.setText("专注 "+(cycle.nextWork/60000)+" · 休息 "+(cycle.nextRest/60000)+" 分钟");
        boolean force=prefs.getBoolean("strict",false);
        select(modes[0],!force);select(modes[1],force);
        boolean missing=force&&!a.strict();
        hint.setText(missing?"暂用温和提醒，点此允许悬浮窗 ›":
            force?"到点全屏显示休息倒计时。":"到点发送通知，可以继续使用当前应用。");
        hint.setTextColor(missing?0xff92500e:a.muted);
        hint.setMinHeight(missing?dp(48):0);
        hint.setOnClickListener(missing?v->a.setMode(true):null);
        hint.setClickable(missing);
        hint.setFocusable(missing);
        boolean system=SystemClockAlarms.enabled(a);
        systemAlarms.setText(state(system));
        tone.setText((system?"备用 · ":"")+a.soundName());
        boolean silent="off".equals(prefs.getString("tone",""));
        preview.setVisibility(silent?View.GONE:View.VISIBLE);
        duration.setVisibility(silent||system?View.GONE:View.VISIBLE);
        for(int i=0;i<seconds.length;i++)select(lengths[i],seconds[i]==prefs.getInt("seconds",5));
    }
}
