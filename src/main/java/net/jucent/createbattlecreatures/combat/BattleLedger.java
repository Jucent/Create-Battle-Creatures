package net.jucent.createbattlecreatures.combat;

import java.util.*;

public final class BattleLedger {
    public enum Phase { ACTIVE, CLEARING, PAUSED, COMPLETE, CANCELLED }
    public enum Flight { PROMISED, EN_ROUTE, FIGHTING, SUSPENDED, RETURNING, FINISHED, EXPIRED }
    public record Position(double x,double y,double z) {
        public double distanceSquared(Position p){double a=x-p.x,b=y-p.y,c=z-p.z;return a*a+b*b+c*c;}
    }
    public record Rules(double joinRadius,double releaseRadius,long targetTtl,long clearDelay,long dispatchTimeout,long arrivalTimeout,int taskLimit,int targetLimit,int totalLimit) {
        public Rules {if(!Double.isFinite(joinRadius)||joinRadius<=0||!Double.isFinite(releaseRadius)||releaseRadius<joinRadius||targetTtl<1||clearDelay<1||dispatchTimeout<1||arrivalTimeout<1||taskLimit<1||targetLimit<1||totalLimit<1)throw new IllegalArgumentException("Invalid battle rules");}
    }
    public static final class Policy {
        public int batchSize=2,maxConcurrent=8;
        public long reinforcementInterval=1200;
        public boolean oneBatch;
        public void validate(){if(batchSize<1||maxConcurrent<1||batchSize>maxConcurrent||reinforcementInterval<1)throw new IllegalArgumentException("Invalid dispatch policy");}
    }
    public static final class Target {
        public final UUID id; public Position position; public long seenAt;
        public Target(UUID id,Position position,long seenAt){this.id=id;this.position=position;this.seenAt=seenAt;}
    }
    public static final class Commitment {
        public final UUID id,task,unit,port; public Flight state=Flight.PROMISED;
        public long deadline;
        public Flight suspendedState;
        public long remaining;
        public UUID previous;
        public UUID launchGroup;
        public boolean launched,groupReleased;
        public long rallySince;
        public Commitment(UUID id,UUID task,UUID unit,UUID port,long deadline){this.id=id;this.task=task;this.unit=unit;this.port=port;this.deadline=deadline;}
        public boolean occupies(){return state==Flight.PROMISED||state==Flight.EN_ROUTE||state==Flight.FIGHTING;}
    }
    public static final class Task {
        public final UUID id,network,station; public final String dimension;
        public Position anchor; public String address; public final int color;
        public UUID scout;
        public int priority,computedDemand;
        public double totalHealth;
        public Map<String,Integer> formation=new LinkedHashMap<>();
        public boolean allowIncomplete=true;
        public String support="create_battle_creatures:mechanical_bee";
        public boolean awaitingScout;
        public boolean patrol;
        public transient int dispatchReady;
        public transient boolean dispatchCapped;
        public UUID suspendedBy;
        public long suspendedAt;
        public final LinkedHashMap<UUID,Target> targets=new LinkedHashMap<>();
        public Phase phase=Phase.ACTIVE; public long clearSince=-1,nextBatchAt=Long.MAX_VALUE;
        public int batchMissing;public boolean firstBatchSent;
        public Task(UUID id,UUID network,UUID station,String dimension,Position anchor,String address,int color){this.id=id;this.network=network;this.station=station;this.dimension=dimension;this.anchor=anchor;this.address=address;this.color=color;}
        public boolean open(){return phase!=Phase.COMPLETE&&phase!=Phase.CANCELLED;}
    }
    public final LinkedHashMap<UUID,Task> tasks=new LinkedHashMap<>();
    public final LinkedHashMap<UUID,Commitment> commitments=new LinkedHashMap<>();
    public final Set<UUID> resupplyReturns=new HashSet<>();
    public final Set<UUID> escortReturns=new HashSet<>();
    private final Map<UUID,UUID> membership=new HashMap<>(),unitReservation=new HashMap<>();
    private final Rules rules;
    public BattleLedger(Rules rules){this.rules=rules;}
    public void rebuildIndexes(){membership.clear();unitReservation.clear();for(Task t:tasks.values())if(t.open())for(UUID id:t.targets.keySet()){UUID prior=membership.putIfAbsent(id,t.id);if(prior!=null)throw new IllegalArgumentException("Duplicate target membership");}for(Commitment c:commitments.values())if(c.occupies()&&unitReservation.putIfAbsent(c.unit,c.id)!=null)throw new IllegalArgumentException("Duplicate unit reservation");}
    public Task observe(UUID network,UUID station,String dimension,String address,UUID entity,Position position,long now){
        Task known=tasks.get(membership.get(entity));
        if(known!=null&&known.open()){
            if(!known.network.equals(network)||!known.dimension.equals(dimension))return null;
            if(known.anchor.distanceSquared(position)<=rules.releaseRadius*rules.releaseRadius){Target target=known.targets.get(entity);target.position=position;target.seenAt=now;known.phase=Phase.ACTIVE;known.clearSince=-1;return known;}
            removeTarget(entity);
        }
        Task best=null;double distance=rules.joinRadius*rules.joinRadius;
        for(Task t:tasks.values())if(t.open()&&!t.patrol&&t.network.equals(network)&&t.dimension.equals(dimension)&&t.targets.size()<rules.targetLimit){double d=t.anchor.distanceSquared(position);if(d<=distance){distance=d;best=t;}}
        if(best==null){if(tasks.values().stream().filter(t->!t.patrol).count()>=rules.taskLimit)return null;UUID id=UUID.randomUUID();int[] used=new int[8];
            for(var task:tasks.values())if(task.open()&&task.network.equals(network)&&task.dimension.equals(dimension))used[Math.floorMod(task.color,used.length)]++;
            int color=Math.floorMod(id.hashCode(),used.length);for(int i=0;i<used.length;i++)if(used[i]<used[color])color=i;
            best=new Task(id,network,station,dimension,position,address,color);tasks.put(id,best);}
        best.targets.put(entity,new Target(entity,position,now));membership.put(entity,best.id);best.phase=Phase.ACTIVE;best.clearSince=-1;return best;
    }
    public void removeTarget(UUID entity){UUID id=membership.remove(entity);Task t=tasks.get(id);if(t!=null)t.targets.remove(entity);}
    public Task observeByScout(UUID network,UUID station,String dimension,String address,UUID scout,UUID hint,UUID entity,Position position,long now){
        Task current=tasks.get(hint);if(current!=null&&(!current.open()||current.patrol||!scout.equals(current.scout)))current=null;
        if(current==null)for(Task candidate:tasks.values())if(candidate.open()&&!candidate.patrol&&candidate.network.equals(network)&&candidate.station.equals(station)&&scout.equals(candidate.scout)){current=candidate;break;}
        Task member=tasks.get(membership.get(entity));
        if(member!=null&&member.open()){
            if(!member.network.equals(network)||!member.dimension.equals(dimension))return null;
            if(member.scout==null&&current==null)member.scout=scout;
            if(!scout.equals(member.scout))return member;
            Target target=member.targets.get(entity);target.position=position;target.seenAt=now;member.phase=Phase.ACTIVE;member.clearSince=-1;return member;
        }
        if(current!=null){if(current.targets.size()>=rules.targetLimit)return current;current.targets.put(entity,new Target(entity,position,now));membership.put(entity,current.id);current.phase=Phase.ACTIVE;current.clearSince=-1;return current;}
        for(Task nearby:tasks.values())if(nearby.open()&&!nearby.patrol&&nearby.network.equals(network)&&nearby.dimension.equals(dimension)&&nearby.scout!=null&&!nearby.scout.equals(scout)&&nearby.anchor.distanceSquared(position)<=rules.joinRadius*rules.joinRadius)return nearby;
        Task found=observe(network,station,dimension,address,entity,position,now);
        if(found!=null&&found.scout==null)found.scout=scout;
        return found;
    }
    public void releaseScout(UUID scout){for(Task task:tasks.values())if(scout.equals(task.scout)){if(task.patrol)cancel(task.id);else task.scout=null;}}
    public int activeCount(UUID task){return (int)commitments.values().stream().filter(c->c.task.equals(task)&&c.occupies()).count();}
    public int totalActive(){return unitReservation.size();}
    public boolean reserved(UUID unit){return unitReservation.containsKey(unit);}

    public void groupSortie(List<UUID> ids,boolean wait,long now){
        if(ids.isEmpty())return;UUID group=UUID.randomUUID();
        for(UUID id:ids){var c=commitments.get(id);if(c!=null){c.launchGroup=group;c.groupReleased=!wait;c.rallySince=now;}}
    }
    public boolean rallyReady(UUID id,long now){
        var c=commitments.get(id);if(c==null||c.launchGroup==null)return true;
        if(!c.occupies())return false;c.launched=true;if(c.groupReleased)return true;
        var task=tasks.get(c.task);boolean incomplete=task!=null&&task.allowIncomplete;
        if(!incomplete)for(var peer:commitments.values())if(c.launchGroup.equals(peer.launchGroup)){
            if(!peer.occupies()){
                for(var member:commitments.values())if(c.launchGroup.equals(member.launchGroup)&&member.occupies())release(member,Flight.RETURNING);
                return false;
            }
            if(!peer.launched)return false;
        }
        for(var peer:commitments.values())if(c.launchGroup.equals(peer.launchGroup)){
            peer.groupReleased=true;if(peer.state==Flight.EN_ROUTE)peer.deadline=now+rules.arrivalTimeout;
        }
        return true;
    }
    public int demand(Task t,Policy policy,long now){
        policy.validate();if(!t.open()||t.suspendedBy!=null||t.phase!=Phase.ACTIVE||!t.patrol&&t.targets.isEmpty())return 0;
        int desired=Math.min(policy.batchSize,policy.maxConcurrent);
        t.batchMissing=Math.max(0,desired-activeCount(t.id));
        return Math.max(0,Math.min(t.batchMissing,rules.totalLimit-totalActive()));
    }
    public Commitment reserve(Task t,UUID unit,UUID port,Policy policy,long now){
        if(reserved(unit)||resupplyReturns.contains(unit)||demand(t,policy,now)==0)return null;
        Commitment c=new Commitment(UUID.randomUUID(),t.id,unit,port,now+rules.dispatchTimeout);commitments.put(c.id,c);unitReservation.put(unit,c.id);return c;
    }
    public boolean depart(UUID id,Policy policy,long now){Commitment c=commitments.get(id);if(c==null||c.state!=Flight.PROMISED)return false;Task t=tasks.get(c.task);if(t==null||!t.open()||t.phase!=Phase.ACTIVE){release(c,Flight.EXPIRED);return false;}c.state=Flight.EN_ROUTE;c.deadline=now+rules.arrivalTimeout;if(!t.firstBatchSent||t.batchMissing==policy.batchSize)t.nextBatchAt=now+policy.reinforcementInterval;t.firstBatchSent=true;t.batchMissing=Math.max(0,t.batchMissing-1);return true;}
    public boolean arrive(UUID id,long now){Commitment c=commitments.get(id);if(c==null||c.state!=Flight.EN_ROUTE||c.launchGroup!=null&&!c.groupReleased)return false;Task t=tasks.get(c.task);if(t==null||!t.open()||t.suspendedBy==null&&now>=c.deadline){release(c,Flight.EXPIRED);return false;}c.state=Flight.FIGHTING;c.deadline=Long.MAX_VALUE;return true;}
    public void withdraw(UUID id){Commitment c=commitments.get(id);if(c!=null&&c.occupies())release(c,Flight.RETURNING);}
    public void finishReturn(UUID id){Commitment c=commitments.get(id);if(c!=null)c.state=Flight.FINISHED;}
    public Commitment current(UUID unit){return commitments.get(unitReservation.get(unit));}
    public Commitment preempt(UUID oldId,Task urgent,long now){Commitment old=commitments.get(oldId);Task source=old==null?null:tasks.get(old.task);if(old==null||resupplyReturns.contains(old.unit)||!old.occupies()||source==null||source.patrol||urgent.patrol||!source.network.equals(urgent.network)||source.priority>=urgent.priority||urgent.priority!=2||!urgent.open())return null;if(source.suspendedBy!=null&&!source.suspendedBy.equals(urgent.id))return null;if(source.suspendedBy==null){source.suspendedBy=urgent.id;source.suspendedAt=now;}old.suspendedState=old.state;old.remaining=old.deadline==Long.MAX_VALUE?rules.arrivalTimeout:Math.max(1,old.deadline-now);old.state=Flight.SUSPENDED;unitReservation.remove(old.unit,old.id);Commitment next=new Commitment(UUID.randomUUID(),urgent.id,old.unit,old.port,now+rules.arrivalTimeout);next.state=Flight.EN_ROUTE;next.previous=old.id;commitments.put(next.id,next);unitReservation.put(next.unit,next.id);return next;}
    public void resumeCompletedPriorities(long now){for(Task source:tasks.values())if(source.suspendedBy!=null){Task urgent=tasks.get(source.suspendedBy);if(urgent!=null&&urgent.open()&&urgent.priority==2)continue;long pause=Math.max(0,now-source.suspendedAt);if(source.nextBatchAt!=Long.MAX_VALUE)source.nextBatchAt+=pause;for(Commitment c:commitments.values())if(c.task.equals(source.id)&&c.occupies()&&c.deadline!=Long.MAX_VALUE)c.deadline+=pause;for(Commitment old:List.copyOf(commitments.values()))if(old.task.equals(source.id)&&old.state==Flight.SUSPENDED){Commitment holder=current(old.unit);if(holder==null)for(Commitment c:commitments.values())if(old.id.equals(c.previous)&&c.state==Flight.RETURNING){holder=c;break;}if(source.open()&&!resupplyReturns.contains(old.unit)&&holder!=null&&old.id.equals(holder.previous)){release(holder,Flight.FINISHED);old.state=Flight.EN_ROUTE;old.deadline=now+Math.max(1,old.remaining);unitReservation.put(old.unit,old.id);}else old.state=Flight.FINISHED;}source.suspendedBy=null;}}
    public Commitment enlist(Task urgent,UUID unit,UUID port,Policy policy,long now){if(urgent.priority<=0)return null;Commitment c=reserve(urgent,unit,port,policy,now);if(c!=null)depart(c.id,policy,now);return c;}
    public void consumePreempted(Task task,Policy policy,long now){if(!task.firstBatchSent||task.batchMissing==policy.batchSize)task.nextBatchAt=now+policy.reinforcementInterval;task.firstBatchSent=true;task.batchMissing=Math.max(0,task.batchMissing-1);}
    public Commitment adopt(UUID previous,Task task,Policy policy,long now){Commitment old=commitments.get(previous);if(old==null||resupplyReturns.contains(old.unit)||demand(task,policy,now)==0)return null;release(old,Flight.FINISHED);Commitment next=new Commitment(UUID.randomUUID(),task.id,old.unit,old.port,Long.MAX_VALUE);next.state=Flight.FIGHTING;commitments.put(next.id,next);unitReservation.put(next.unit,next.id);if(!task.firstBatchSent||task.batchMissing==policy.batchSize)task.nextBatchAt=now+policy.reinforcementInterval;task.firstBatchSent=true;task.batchMissing=Math.max(0,task.batchMissing-1);return next;}
    private void release(Commitment c,Flight state){
        c.state=state;unitReservation.remove(c.unit,c.id);

        if(c.launchGroup!=null&&!c.groupReleased)for(var peer:commitments.values())if(c.launchGroup.equals(peer.launchGroup)&&peer.occupies()){
            peer.state=Flight.RETURNING;unitReservation.remove(peer.unit,peer.id);
        }
    }
    public void cancel(UUID id){
        Task t=tasks.get(id);if(t==null)return;
        if(t.patrol)for(Commitment c:commitments.values())if(c.task.equals(id)&&c.occupies())resupplyReturns.add(c.unit);
        t.phase=Phase.CANCELLED;t.batchMissing=0;
        for(UUID target:List.copyOf(t.targets.keySet()))removeTarget(target);
        for(Commitment c:commitments.values())if(c.task.equals(id)&&c.occupies())release(c,Flight.RETURNING);
    }

    public Set<UUID> cancelUnloadedTasks(java.util.function.Predicate<Position> loaded,java.util.function.Function<Target,Position> currentPosition){
        Set<UUID> affected=new HashSet<>();
        for(Task task:tasks.values())if(task.open()&&(!loaded.test(task.anchor)||task.targets.values().stream().anyMatch(t->!loaded.test(currentPosition.apply(t)))))affected.add(task.station);
        if(affected.isEmpty())return affected;
        Set<UUID> ending=new HashSet<>();for(Task task:tasks.values())if(task.open()&&affected.contains(task.station))ending.add(task.id);

        for(Commitment c:commitments.values())if(ending.contains(c.task)&&(c.occupies()||c.state==Flight.RETURNING&&current(c.unit)==null))resupplyReturns.add(c.unit);
        for(UUID id:ending)cancel(id);
        escortReturns.addAll(affected);
        return affected;
    }
    public List<UUID> cancelScout(UUID station,UUID scout){
        return cancelScout(station,scout,true);
    }
    public List<UUID> cancelScout(UUID station,UUID scout,boolean includePatrol){
        if(scout==null)return List.of();
        var cancelled=new ArrayList<UUID>();
        for(Task task:tasks.values())if(task.open()&&(includePatrol||!task.patrol)&&station.equals(task.station)&&scout.equals(task.scout)){cancelled.add(task.id);cancel(task.id);}
        return List.copyOf(cancelled);
    }
    public void maintain(long now,Set<UUID> coveredStations){
        maintain(now,t->coveredStations.contains(t.station));
    }
    public void maintainTasks(long now,Set<UUID> coveredTasks){maintain(now,t->coveredTasks.contains(t.id));}
    private void maintain(long now,java.util.function.Predicate<Task> covered){
        for(Commitment c:commitments.values())if((c.state==Flight.PROMISED||c.state==Flight.EN_ROUTE)&&now>=c.deadline&&(tasks.get(c.task)==null||tasks.get(c.task).suspendedBy==null)){Task t=tasks.get(c.task);if(c.state==Flight.EN_ROUTE&&t!=null&&t.open())t.batchMissing=Math.min(rules.totalLimit,t.batchMissing+1);release(c,Flight.EXPIRED);}
        for(Task t:tasks.values())if(t.open()){
            if(t.patrol||t.suspendedBy!=null)continue;
            if(!covered.test(t)){t.phase=t.awaitingScout?Phase.ACTIVE:Phase.PAUSED;t.clearSince=-1;continue;}
            for(Target target:List.copyOf(t.targets.values()))if(now-target.seenAt>=rules.targetTtl)removeTarget(target.id);
            if(!t.targets.isEmpty()){t.phase=Phase.ACTIVE;t.clearSince=-1;continue;}
            t.phase=Phase.CLEARING;if(t.clearSince<0)t.clearSince=now;
            if(now-t.clearSince>=rules.clearDelay){t.phase=Phase.COMPLETE;t.batchMissing=0;for(Commitment c:commitments.values())if(c.task.equals(t.id)&&c.occupies())release(c,Flight.RETURNING);}
        }
    }
    public void prune(){Set<UUID> pending=new HashSet<>();for(Commitment c:commitments.values())if(c.state!=Flight.FINISHED&&c.state!=Flight.EXPIRED)pending.add(c.task);tasks.values().removeIf(t->!t.open()&&!pending.contains(t.id));commitments.values().removeIf(c->c.state==Flight.FINISHED||c.state==Flight.EXPIRED);}
}
