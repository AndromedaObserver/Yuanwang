package cn.yuanwang.eye;
class Cycle {
    static final int IDLE=0, WORK=1, PAUSED=2, DUE=3, REST=4;
    static final long PERIOD=20 * 60_000L, BREAK=5 * 60_000L;
    static final int MAX_MINUTES=99;
    long work=PERIOD, restMs=BREAK, nextWork=PERIOD, nextRest=BREAK;
    private long previousRest=BREAK;
    static int minutes(int value,int fallback){
        return value>=1 && value<=MAX_MINUTES?value:fallback;
    }
    void configure(int focus,int pause){
        nextWork=minutes(focus,20)*60000L;
        nextRest=minutes(pause,5)*60000L;
        if(state==IDLE)applyDurations();
    }
    void applyDurations(){work=nextWork;restMs=nextRest;}
    boolean pending(){return work!=nextWork || restMs!=nextRest;}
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
        if(due-now<15000 || due-now>2L*MAX_MINUTES*60000)return 0;
        return ((wall+(due-now)+59999)/60000)*60000;
    }
    static boolean sameRequest(long due,int boot,long requested,int savedBoot){
        return due>0 && boot>=0 && boot==savedBoot && due==requested;
    }
    static boolean timely(long now,long due){
        return due>0 && now>=due && now-due<=60000;
    }
    boolean playable(long now,long due,long phaseEnd){
        return !held && (state==WORK || state==REST) && phaseEnd==end
            && timely(now,due) && end-now>=15000;
    }
    boolean alertDue(long now,long previousEnd){
        if(held || (state!=WORK && state!=REST) || end-now<15000)return false;
        if(timely(now,previousEnd))return true;
        // The work alarm may have been suspended through the entire break.
        // Accept only that break's finish, never a reminder from an older round.
        return state==WORK && previousEnd>0 && end-work==previousEnd+previousRest
            && timely(now,end-work);
    }
    long restFinish(){
        if(held)return 0;
        return state==WORK?end+restMs:state==REST?end:0;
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
            previousRest=restMs;
            long firstFinish=state==REST?end:end+restMs;
            if(now<firstFinish){
                state=REST;
                end=firstFinish;
            }else{
                applyDurations();
                long elapsed=now-firstFinish,round=work+restMs;
                completed=(int)(elapsed/round)+1;
                long offset=elapsed%round;
                state=offset<work?WORK:REST;
                end=now-offset+(state==WORK?work:round);
            }
        }
        hold(now,call);
        return completed;
    }
    int completedToday(int completed,long now,long sinceMidnight){
        if(completed==0)return 0;
        long round=work+restMs;
        long lastFinish=end-(state==WORK?work:round);
        long span=sinceMidnight-(now-lastFinish);
        return span<0?0:Math.min(completed,1+(int)(span/round));
    }
    long end, left;
    void start(long now) {
        if(state!=PAUSED)applyDurations();
        held=false; end=now+(state==PAUSED?left:work);
        state=WORK;
    }
    void pause(long now) { left=Math.max(1,remaining(now)); held=false; state=PAUSED; }
    void rest(long now) { held=false; state=REST; end=now+restMs; }
    long remaining(long now) {
        return state==IDLE?work:(held||state==PAUSED)?left:state==DUE?0:Math.max(0,end-now);
    }
}
