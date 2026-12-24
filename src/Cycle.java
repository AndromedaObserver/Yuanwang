package cn.yuanwang.eye;
class Cycle {
    static final int IDLE=0, WORK=1, PAUSED=2, DUE=3, REST=4;
    static final long PERIOD=20 * 60_000L, BREAK=5 * 60_000L;
    static String countdown(long ms) {
        long sec=(ms+999)/1000;
        return String.format(java.util.Locale.ROOT,"%02d:%02d",sec/60,sec%60);
    }
    static int ringMillis(int seconds){
        return seconds==3 || seconds==10 ? seconds*1000 : 5000;
    }
    boolean changedPhase(int before){
        return !held && ((state==REST && (before==WORK || before==DUE))
            || (before==REST && state==WORK));
    }
    int state;
    boolean held;
    boolean running(){return state==WORK || state==REST || state==DUE;}
    void hold(long now, boolean blocked){
        if(!running() || held==blocked)return;
        if(blocked)left=remaining(now);
        else end=now+left;
        held=blocked;
    }
    static final long ROUND=PERIOD+BREAK;
    static long clockMinute(long wall,long now,long due){
        if(due-now<15000 || due-now>ROUND)return 0;
        return ((wall+(due-now)+59999)/60000)*60000;
    }
    static boolean sameRequest(long due,int boot,long requested,int savedBoot){
        return due>0 && boot>=0 && boot==savedBoot && due==requested;
    }
    static boolean timely(long now,long due){
        return due>0 && now>=due && now-due<=15000;
    }
    boolean alertDue(long now,long previousEnd){
        if(held || (state!=WORK && state!=REST))return false;
        if(timely(now,previousEnd))return true;
        // The work alarm may have been suspended through the entire break.
        // Accept only that break's finish, never a reminder from an older round.
        return state==WORK && previousEnd>0 && end-PERIOD==previousEnd+BREAK
            && timely(now,end-PERIOD);
    }
    long restFinish(){
        if(held)return 0;
        return state==WORK?end+BREAK:state==REST?end:0;
    }
    long checkDue(boolean finish){
        if(finish)return restFinish();
        return !held && state==WORK?end:0;
    }
    boolean acceptsCheck(boolean finish,long due,long now){
        return due>0 && now>=due && due==checkDue(finish);
    }
    static long protectionMs(long offSince,long now,long end,boolean active){
        if(!active||offSince<0||now<offSince||end<=now)return 0;
        return Math.max(0,Math.min(ROUND+15000-(now-offSince),end-now+5000));
    }
    // Advance from scheduled boundaries even if Android suspended the CPU for hours.
    int tick(long now, boolean call){
        if(!running())return 0;
        if(held)hold(now,call);
        if(held)return 0;
        if(state==DUE)rest(now);
        int completed=0;
        if(now>=end){
            long firstFinish=state==REST?end:end+BREAK;
            if(now<firstFinish){
                state=REST;
                end=firstFinish;
            }else{
                long elapsed=now-firstFinish;
                completed=(int)(elapsed/ROUND)+1;
                long offset=elapsed%ROUND;
                state=offset<PERIOD?WORK:REST;
                end=now-offset+(state==WORK?PERIOD:ROUND);
            }
        }
        hold(now,call);
        return completed;
    }
    int completedToday(int completed,long now,long sinceMidnight){
        if(completed==0)return 0;
        long lastFinish=end-(state==WORK?PERIOD:ROUND);
        long span=sinceMidnight-(now-lastFinish);
        return span<0?0:Math.min(completed,1+(int)(span/ROUND));
    }
    long end, left;
    void start(long now) {
        held=false; end=now+(state==PAUSED?left:PERIOD);
        state=WORK;
    }
    void pause(long now) { left=Math.max(1,remaining(now)); held=false; state=PAUSED; }
    void rest(long now) { held=false; state=REST; end=now+BREAK; }
    long remaining(long now) {
        return state==IDLE?PERIOD:(held||state==PAUSED)?left:state==DUE?0:Math.max(0,end-now);
    }
}
