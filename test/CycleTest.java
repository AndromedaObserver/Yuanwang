package cn.yuanwang.eye;
public class CycleTest {
 public static void main(String[] args){
  java.util.Set<String> builtIn=new java.util.HashSet<>(),available=new java.util.HashSet<>();
  assert ClockChoice.pick("",null,builtIn,available)==null;
  available.add("other");
  assert ClockChoice.pick("","other",builtIn,available)==null;
  assert "other".equals(ClockChoice.pick("other",null,builtIn,available));
  builtIn.add("clock");available.add("clock");
  assert "clock".equals(ClockChoice.pick("","other",builtIn,available));
  assert ClockChoice.pick("removed","clock",builtIn,available)==null;
  builtIn.add("second");available.add("second");
  assert ClockChoice.pick("",null,builtIn,available)==null;
  assert "second".equals(ClockChoice.pick("","second",builtIn,available));
  for(int minutes:new int[]{1,5}){
    Cycle delayed=new Cycle();
    delayed.configure(20,minutes);
    delayed.start(100);
    long boundary=delayed.end,arrival=boundary+48051;
    delayed.tick(arrival,false);
    long end=delayed.end;
    assert delayed.alertDue(arrival,boundary)==(minutes==5);
    assert delayed.playable(arrival,boundary,end)==(minutes==5);
    assert !delayed.playable(arrival,boundary,end+1);
    assert !delayed.playable(boundary+60001,boundary,end);
    delayed.hold(arrival,true);
    assert !delayed.playable(arrival,boundary,end);
    delayed.hold(arrival,false);
    delayed.tick(boundary+465000,false);
    assert !delayed.alertDue(boundary+465000,boundary);
    assert !delayed.playable(boundary+465000,boundary,end);
  }
  assert Cycle.minutes(-1,20)==20 && Cycle.minutes(0,5)==5 && Cycle.minutes(100,5)==5;
  for(int w:new int[]{1,20,45,99})for(int r:new int[]{1,5,15,99}){
    long work=w*60000L,rest=r*60000L,round=work+rest;
    Cycle t=new Cycle();
    t.configure(w,r);
    assert t.remaining(0)==work && !t.pending();
    t.rest(0);
    assert t.remaining(0)==rest && t.tick(rest,false)==1 && t.remaining(rest)==work;
    t.start(100);
    assert t.checkDue(false)==100+work && t.checkDue(true)==100+round;
    assert Cycle.clockMinute(60000,100,t.checkDue(true))==60000+round;
    t.pause(1100);
    t.configure(30,7);
    assert t.pending() && t.remaining(1500)==work-1000;
    t.start(2100);
    assert t.restFinish()==1100+round;
    long boundary=t.end;
    assert t.tick(boundary,false)==0 && t.remaining(boundary)==rest;
    t.configure(10,2);
    assert t.tick(boundary+rest,false)==1 && !t.pending();
    assert t.remaining(boundary+rest)==600000 && t.restFinish()==boundary+rest+720000;
    t.configure(2,1);
    long finish=t.restFinish(),before=t.end;
    assert t.tick(finish+5000,false)==1 && t.alertDue(finish+5000,before);
    assert t.remaining(finish+5000)==115000;
    t.configure(3,2);
    long late=t.restFinish()+3*300000+185000;
    int nCompleted=t.tick(late,false);
    assert nCompleted==4 && t.state==Cycle.REST && t.remaining(late)==115000;
    assert t.completedToday(nCompleted,late,485000)==2;
  }
  long wall=23*3600000L+45*60000L+12345,base=10000L,day=86400000L;
  Cycle plan=new Cycle();
  plan.start(base);
  long first=Cycle.clockMinute(wall,base,plan.checkDue(false));
  long second=Cycle.clockMinute(wall,base,plan.checkDue(true));
  assert first==day+6*60000 && second-first==Cycle.BREAK;
  assert Cycle.clockMinute(wall-12345,base,plan.end)==day+5*60000;
  assert Cycle.clockMinute(wall,base,base+14999)==0;
  assert Cycle.clockMinute(wall,base,0)==0;
  long saved=plan.end;
  assert Cycle.sameRequest(plan.end,3,saved,3);
  assert !Cycle.sameRequest(plan.end,4,saved,3);
  assert !Cycle.sameRequest(0,3,0,3);
  plan.pause(base+60000);
  assert plan.checkDue(false)==0 && plan.checkDue(true)==0;
  plan.start(base+120000);
  assert !Cycle.sameRequest(plan.end,3,saved,3);
  plan.rest(base);
  assert plan.checkDue(false)==0 && plan.checkDue(true)==base+Cycle.BREAK;
  for(boolean skipStart:new boolean[]{false,true}){
    Cycle t=new Cycle();
    t.start(100);
    long start=t.checkDue(false),finish=t.checkDue(true);
    assert start==100+Cycle.PERIOD && finish==100+Cycle.ROUND;
    assert !t.acceptsCheck(false,start,start-1);
    if(!skipStart){
      assert t.acceptsCheck(false,start,start+5000);
      t.tick(start+5000,false);
      assert t.alertDue(start+5000,start);
      assert !t.acceptsCheck(false,start,start+5001);
    }
    long old=t.end;
    assert t.acceptsCheck(true,finish,finish+5000);
    assert t.tick(finish+5000,false)==1 && t.alertDue(finish+5000,old);
    assert !t.acceptsCheck(true,finish,finish+5001);
    long next=t.checkDue(false);
    t.hold(finish+6000,true);
    assert !t.acceptsCheck(false,next,next) && t.checkDue(true)==0;
    t.hold(finish+7000,false);
    assert !t.acceptsCheck(false,next,next+1000);
    t.pause(finish+8000);
    assert t.checkDue(false)==0 && t.checkDue(true)==0;
  }
  for(long lag:new long[]{0,1,15000,15001,48051,60000,60001,258722}){
    Cycle timer=new Cycle();
    timer.start(100);
    long startDue=timer.end,finish=timer.restFinish();
    assert finish==100+Cycle.ROUND;
    assert timer.tick(finish+lag,false)==1;
    assert timer.alertDue(finish+lag,startDue)==(lag<=60000);
    assert timer.tick(finish+lag,false)==0;
    assert !timer.alertDue(finish+lag,timer.end);
    timer.rest(100);
    assert timer.restFinish()==100+Cycle.BREAK;
    timer.hold(200,true);
    assert timer.restFinish()==0;
    timer.hold(300,false);
    assert timer.restFinish()==200+Cycle.BREAK;
    timer.state=Cycle.IDLE;
    assert timer.restFinish()==0;
  }
  assert Cycle.ringMillis(5)==5000 && Cycle.ringMillis(3)==3000 && Cycle.ringMillis(10)==10000;
  assert Cycle.ringMillis(-1)==5000 && Cycle.ringMillis(999)==5000;
  Cycle x=new Cycle();
  assert x.remaining(100)==1200000;
  x.start(100);x.pause(100100);
  assert x.remaining(300000)==1100000;
  x.start(400000);
  assert x.tick(1499999,false)==0 && x.state==Cycle.WORK;
  assert x.tick(1500000,false)==0 && x.state==Cycle.REST;
  assert x.tick(1600000,false)==0;
  x.rest(1600000);
  assert x.remaining(1600000)==300000;
  assert Cycle.countdown(x.remaining(1600000)).equals("05:00");
  assert x.tick(1620000,false)==0 && Cycle.countdown(x.remaining(1620000)).equals("04:40");
  assert x.tick(1899999,false)==0 && Cycle.countdown(x.remaining(1899999)).equals("00:01");
  assert x.tick(1900000,false)==1 &&x.state==Cycle.WORK&&x.end==3100000;
  assert x.tick(1900000,false)==0;
  x=new Cycle();
  x.start(0);
  assert x.tick(600000,true)==0;
  assert x.tick(5000000,true)==0 && x.remaining(5000000)==600000;
  assert x.tick(5100000,false)==0 && x.end==5700000;
  assert x.tick(5699999,true)==0 && x.state==Cycle.WORK;
  assert !x.changedPhase(Cycle.WORK);
  assert x.tick(5800000,false)==0 && x.remaining(5800000)==1;
  assert x.tick(5800001,false)==0 && x.state==Cycle.REST;
  assert x.changedPhase(Cycle.WORK);
  assert x.tick(5805001,true)==0 && x.remaining(6000000)==295000;
  assert x.tick(6100000,false)==0;
  assert !x.changedPhase(Cycle.REST);
  assert x.tick(6394999,false)==0;
  assert x.tick(6395000,false)==1 && x.state==Cycle.WORK;
  assert x.tick(6395000,false)==0 && x.remaining(6395000)==Cycle.PERIOD;
  x.tick(6396000,true);
  x.pause(8000000);
  assert x.tick(9000000,false)==0 && x.state==Cycle.PAUSED;
  x.start(9100000);
  assert x.remaining(9100000)==1199000;
  for(int i=0;i<100;i++){
    long t=x.end;
    assert x.tick(t,false)==0&&x.state==Cycle.REST;
    assert x.changedPhase(Cycle.WORK) && !x.changedPhase(Cycle.REST);
    assert x.tick(t+300000,false)==1 &&x.end==t+1500000;
    assert x.changedPhase(Cycle.REST) && !x.changedPhase(Cycle.WORK);
  }
  // No callbacks while locked, including a wakeup inside a later break.
  x=new Cycle();
  x.start(0);
  long minute=60000L;
  assert x.tick(12*minute,false)==0 && x.remaining(12*minute)==8*minute;
  assert x.tick(22*minute,false)==0 && x.state==Cycle.REST && x.remaining(22*minute)==3*minute;
  assert x.tick(28*minute,false)==1 && x.state==Cycle.WORK && x.remaining(28*minute)==17*minute;
  assert x.tick(72*minute,false)==1 && x.state==Cycle.REST && x.remaining(72*minute)==3*minute;
  assert x.completedToday(1,72*minute,21*minute)==0;
  assert x.completedToday(1,72*minute,22*minute)==1;
  int n=x.tick(8*60*minute,false);
  assert n==17 && x.state==Cycle.WORK && x.remaining(480*minute)==15*minute;
  assert x.completedToday(n,480*minute,30*minute)==2;
  assert x.tick(480*minute,false)==0;
  assert x.tick(495*minute,true)==0 && x.held && x.state==Cycle.REST;
  assert x.tick(600*minute,false)==0 && x.remaining(600*minute)==Cycle.BREAK;
  assert x.tick(605*minute,false)==1 && x.remaining(605*minute)==Cycle.PERIOD;
  // Late delivery and multiple owners observing the same deadline.
  for(long delay:new long[]{0,2000,5000,61000,299999}){
    x=new Cycle();
    x.start(0);
    long now=Cycle.PERIOD+delay;
    int before=x.state;
    assert x.tick(now,false)==0 && x.changedPhase(before);
    assert x.state==Cycle.REST && x.remaining(now)==Cycle.BREAK-delay;
    before=x.state;
    assert x.tick(now,false)==0 && !x.changedPhase(before);
    assert x.tick(Cycle.ROUND+delay,false)==1 && x.changedPhase(before);
    assert x.tick(Cycle.ROUND+delay,false)==0 && !x.changedPhase(Cycle.WORK);
  }
  for(long late:new long[]{0,4000,15000,15001,48051,60000,60001,299999}){
    x=new Cycle();x.start(0);
    long due=x.end,now=due+late;
    x.tick(now,false);
    assert x.alertDue(now,due)==(late<=60000);
    assert !x.alertDue(now,x.end);
    assert x.state==Cycle.REST && x.remaining(now)==Cycle.BREAK-late;
    due=x.end;now=due+late;
    x.tick(now,false);
    assert x.alertDue(now,due)==(late<=60000);
  }
  x=new Cycle();x.start(0);
  long due=x.end,now=Cycle.ROUND*10+100000;
  assert x.tick(now,false)==10 && !x.alertDue(now,due);
  assert !Cycle.timely(20000,0) && !Cycle.timely(1,2);
  x=new Cycle();x.rest(0);
  due=x.end;now=due+1501306;
  assert x.tick(now,false)==2 && x.state==Cycle.WORK;
  assert !x.alertDue(now,due) && x.remaining(now)==1198694;
  assert Cycle.protectionMs(100,100,1200100,true)==1205000;
  assert Cycle.protectionMs(100,1200100,1500100,true)==305000;
  assert Cycle.protectionMs(100,1500100,2700100,true)==15000;
  assert Cycle.protectionMs(100,1515100,2700100,true)==0;
  assert Cycle.protectionMs(-1,500,1000,true)==0;
  assert Cycle.protectionMs(100,500,1000,false)==0;
  System.out.println("Cycle tests passed");
 }
}
