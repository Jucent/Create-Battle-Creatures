package net.jucent.createbattlecreatures.combat;

import java.util.*;

public final class TargetAllocation {
    public record Candidate(UUID id,double health,double distance,boolean visible) {}
    private record Claim(UUID target,double damage,long until) {}
    private record Pair(UUID unit,UUID target) {}
    private final Map<UUID,Claim> claims=new HashMap<>();
    private final Map<Pair,Long> blocked=new HashMap<>();

    public UUID choose(UUID unit,UUID current,List<Candidate> candidates,double damage,long now,int ttl) {
        claims.entrySet().removeIf(e->e.getValue().until<=now);
        blocked.entrySet().removeIf(e->e.getValue()<=now);
        claims.remove(unit);
        Map<UUID,Double> reserved=new HashMap<>();
        for(var claim:claims.values())reserved.merge(claim.target,claim.damage,Double::sum);
        Candidate best=null;double bestScore=Double.POSITIVE_INFINITY;
        boolean visible=candidates.stream().anyMatch(c->c.visible&&!blocked.containsKey(new Pair(unit,c.id)));
        for(var candidate:candidates) {
            if(candidate.health<=0||blocked.containsKey(new Pair(unit,candidate.id))||visible&&!candidate.visible)continue;
            double coverage=reserved.getOrDefault(candidate.id,0d)/Math.max(1,candidate.health);
            double score=coverage+(candidate.id.equals(current)?-.12:0)
                +Math.min(.1,Math.sqrt(candidate.distance)/1000);
            if(score<bestScore){best=candidate;bestScore=score;}
        }
        if(best==null)return null;
        claims.put(unit,new Claim(best.id,Math.max(1,damage),now+ttl));
        return best.id;
    }
    public void release(UUID unit){claims.remove(unit);}
    public void defer(UUID unit,UUID target,long until){release(unit);blocked.put(new Pair(unit,target),until);}
}
