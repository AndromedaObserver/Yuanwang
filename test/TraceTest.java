package cn.yuanwang.eye;

public class TraceTest {
    public static void main(String[] args){
        String log="";
        for(int i=0;i<500;i++)log=TraceBuffer.append(log,"event "+i);
        assert log.startsWith("event 380\n") && log.endsWith("event 499\n");
        assert log.split("\n").length==120;
        assert TraceBuffer.append("","a\nb").equals("a b\n");
        System.out.println("Trace retention tests passed");
    }
}
