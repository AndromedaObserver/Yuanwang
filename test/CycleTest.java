package cn.yuanwang.eye;
public class CycleTest {
 public static void main(String[] args){
  assert Cycle.ringMillis(5)==5000 && Cycle.ringMillis(3)==3000 && Cycle.ringMillis(10)==10000;
  assert Cycle.ringMillis(-1)==5000 && Cycle.ringMillis(999)==5000;
  Cycle x=new Cycle();
  assert x.remaining(100)==1200000;
  x.start(100);x.pause(100100);
  assert x.remaining(300000)==1100000;
  x.start(400000);
  assert !x.advance(1499999);
  assert x.advance(1500000)&&x.state==Cycle.DUE;
  assert !x.advance(1600000);
  x.rest(1600000);
  assert x.remaining(1600000)==300000;
  assert Cycle.countdown(x.remaining(1600000)).equals("05:00");
  assert !x.advance(1620000) && Cycle.countdown(x.remaining(1620000)).equals("04:40");
  assert !x.advance(1899999) && Cycle.countdown(x.remaining(1899999)).equals("00:01");
  assert x.advance(1900000)&&x.state==Cycle.WORK&&x.end==3100000;
  assert !x.advance(1900000);
  x=new Cycle();
  x.start(0);
  assert !x.tick(600000,true);
  assert !x.tick(5000000,true) && x.remaining(5000000)==600000;
  assert !x.tick(5100000,false) && x.end==5700000;
  assert !x.tick(5700000,true) && x.state==Cycle.WORK;
  assert !x.changedPhase(Cycle.WORK);
  assert !x.tick(5800000,false) && x.state==Cycle.REST;
  assert x.changedPhase(Cycle.WORK);
  assert !x.tick(5805000,true) && x.remaining(6000000)==295000;
  assert !x.tick(6100000,false);
  assert !x.changedPhase(Cycle.REST);
  assert !x.tick(6394999,false);
  assert x.tick(6395000,false) && x.state==Cycle.WORK;
  assert !x.tick(6395000,false) && x.remaining(6395000)==Cycle.PERIOD;
  x.tick(6396000,true);
  x.pause(8000000);
  assert !x.tick(9000000,false) && x.state==Cycle.PAUSED;
  x.start(9100000);
  assert x.remaining(9100000)==1199000;
  for(int i=0;i<100;i++){
    long t=x.end;
    assert !x.tick(t,false)&&x.state==Cycle.REST;
    assert x.changedPhase(Cycle.WORK) && !x.changedPhase(Cycle.REST);
    assert x.tick(t+300000,false)&&x.end==t+1500000;
    assert x.changedPhase(Cycle.REST) && !x.changedPhase(Cycle.WORK);
  }
  System.out.println("Cycle tests passed");
 }
}