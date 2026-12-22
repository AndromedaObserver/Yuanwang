package cn.yuanwang.eye;

final class TraceBuffer {
    static final int LIMIT=120;
    static String append(String history,String event){
        String next=history+event.replace('\n',' ').replace('\r',' ')+"\n";
        int count=0;
        for(int i=next.length()-1;i>=0;i--){
            if(next.charAt(i)=='\n'&&++count>LIMIT)return next.substring(i+1);
        }
        return next;
    }
}
