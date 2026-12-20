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
    boolean tick(long now, boolean blocked){
        hold(now,blocked);
        if(held || !running())return false;
        if(state==DUE || (state==WORK && now>=end)){
            rest(now);
            return false;
        }
        return state==REST && advance(now);
    }
    long end, left;
    void start(long now) {
        held=false; end=now+(state==PAUSED?left:PERIOD);
        state=WORK;
    }
    void pause(long now) { left=Math.max(1,remaining(now)); held=false; state=PAUSED; }
    void rest(long now) { held=false; state=REST; end=now+BREAK; }
    boolean advance(long now) {
        if(held||now<end) return false;
        if(state==WORK) state=DUE;
        else if(state==REST) start(now);
        else return false;
        return true;
    }
    long remaining(long now) {
        return state==IDLE?PERIOD:(held||state==PAUSED)?left:state==DUE?0:Math.max(0,end-now);
    }
}