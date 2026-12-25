package cn.yuanwang.eye;

import java.util.Set;

final class ClockChoice {
    // Only an explicit user selection can route an alarm to a third-party app.
    static String pick(String chosen,String preferred,Set<String> system,Set<String> available){
        if(!chosen.isEmpty())return available.contains(chosen)?chosen:null;
        if(preferred!=null && system.contains(preferred))return preferred;
        return system.size()==1?system.iterator().next():null;
    }
}
