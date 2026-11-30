package net.jucent.createbattlecreatures.transport;

import java.util.*;

public final class TransferQueue {
    private final LinkedHashMap<UUID,Long> waiting=new LinkedHashMap<>();
    public int request(UUID unit,long now,int lease,int limit){
        expire(now);
        if(!waiting.containsKey(unit)&&waiting.size()>=limit)return -1;
        waiting.put(unit,now+lease);
        int index=0;for(var id:waiting.keySet()){if(id.equals(unit))return index;index++;}
        return -1;
    }
    public void release(UUID unit){waiting.remove(unit);}
    public void expire(long now){waiting.values().removeIf(deadline->deadline<=now);}
    public boolean busy(long now){expire(now);return !waiting.isEmpty();}
    public void clear(){waiting.clear();}
}
