package net.jucent.createbattlecreatures.transport;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

public final class FairWorkQueue {
    public interface Job { boolean step(); }
    private final ArrayDeque<Job> jobs=new ArrayDeque<>();
    private final Set<Job> queued=new HashSet<>();
    public void add(Job job){if(queued.add(job))jobs.addLast(job);}
    public int run(int budget){
        int used=0;
        while(used<budget&&!jobs.isEmpty()){
            var job=jobs.removeFirst();queued.remove(job);used++;
            if(!job.step())add(job);
        }
        return used;
    }
    public int size(){return jobs.size();}
    public void clear(){jobs.clear();queued.clear();}
}
