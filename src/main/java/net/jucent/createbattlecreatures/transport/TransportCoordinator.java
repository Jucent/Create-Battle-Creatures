package net.jucent.createbattlecreatures.transport;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import java.util.*;

public final class TransportCoordinator {
    private static final Map<ServerLevel,TransportCoordinator> WORLDS=new HashMap<>();
    public static TransportCoordinator get(ServerLevel level){return WORLDS.computeIfAbsent(level,TransportCoordinator::new);}
    public static void tick(ServerLevel level){var work=WORLDS.get(level);if(work!=null)work.tick();}
    public static void releaseClaim(ServerLevel level,UUID item,UUID unit){var work=WORLDS.get(level);if(work!=null)work.release(item,unit);}
    public static void unload(ServerLevel level){var work=WORLDS.remove(level);if(work!=null)work.clear();}
    public static void removed(ServerLevel level,TransportStation station){var work=WORLDS.get(level);if(work!=null)work.remove(station);}
    public static void itemJoined(ServerLevel level,ItemEntity item){
        var work=WORLDS.get(level);
        if(work==null||work.powered.isEmpty()||!CollectionInventory.accepts(item.getItem()))return;
        work.recent.put(item.getUUID(),level.getGameTime());
        if(work.recent.size()>TransportPerformance.config.collectionCandidates())work.recent.pollFirstEntry();
    }
    private final ServerLevel level;
    private final Map<BlockPos,TransportStation> stations=new LinkedHashMap<>();
    private List<TransportStation> snapshot=List.of();
    private boolean indexDirty;
    private final Set<TransportStation> powered=new HashSet<>();
    private final LinkedHashMap<UUID,Long> recent=new LinkedHashMap<>();
    public void powerChanged(TransportStation station){
        if(station.collection())powered.add(station);
        else{
            powered.remove(station);
            invalidateCollection(station);
            if(powered.isEmpty())recent.clear();
        }
    }
    private final LinkedHashMap<Long,Cell> cells=new LinkedHashMap<>(16,.75f,true);
    private final LinkedHashMap<BlockPos,CollectionJob> collections=new LinkedHashMap<>(16,.75f,true);
    private final Map<UUID,Claim> claims=new HashMap<>();
    private final FairWorkQueue scans=new FairWorkQueue(),filters=new FairWorkQueue();
    private long lastTick=Long.MIN_VALUE,pathTick=Long.MIN_VALUE;
    private int paths;
    private record Claim(UUID unit,long until){}
    private TransportCoordinator(ServerLevel level){this.level=level;}

    public void register(TransportStation station){
        var previous=stations.put(station.getBlockPos(),station);
        if(previous!=station){indexDirty=true;}
    }
    public void remove(TransportStation station){
        if(stations.remove(station.getBlockPos(),station)){indexDirty=true;}
        powered.remove(station);
        if(powered.isEmpty())recent.clear();
        invalidateCollection(station);
    }
    public void invalidateCollection(TransportStation station){
        var job=collections.get(station.getBlockPos());
        if(job!=null&&job.source==station){collections.remove(station.getBlockPos());job.cancelled=true;}
    }
    private boolean live(TransportStation station){
        var pos=station.getBlockPos();
        return !station.isRemoved()&&level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null&&level.getBlockEntity(pos)==station;
    }
    public List<TransportStation> stations(){if(indexDirty){snapshot=List.copyOf(stations.values());indexDirty=false;}return snapshot;}
    public List<TransportStation> networkStations(net.jucent.createbattlecreatures.combat.ReconStationEntity recon){
        return stations().stream().filter(s->live(s)&&Objects.equals(s.network,recon.id)&&recon.inRange(s.getBlockPos().getX()+.5,s.getBlockPos().getZ()+.5)).toList();
    }
    public TransportStation home(MechanicalAllay allay){
        TransportStation best=null;double distance=TransportRules.config.radius()*TransportRules.config.radius();
        for(var station:stations())if(live(station)&&station.accepts(allay)){
            double d=station.getBlockPos().distToCenterSqr(allay.position());if(d<=distance){distance=d;best=station;}
        }
        return best;
    }
    public void tick(){
        long now=level.getGameTime();if(now==lastTick)return;lastTick=now;
        var c=TransportPerformance.config;
        while(!recent.isEmpty()&&now-recent.firstEntry().getValue()>c.sharedCellTicks())recent.pollFirstEntry();
        scans.run(c.cellQueriesPerTick());filters.run(c.collectionStepsPerTick());
        if(now%100==0){
            if(stations.values().removeIf(s->!live(s))){indexDirty=true;powered.removeIf(s->!live(s));}
            claims.values().removeIf(claim->claim.until<=now||level.getEntity(claim.unit)==null);
            cells.values().removeIf(cell->now-cell.used>c.sharedCellTicks()*4L&&!cell.queued);
            collections.values().removeIf(job->{boolean old=now-job.used>c.idlePollTicks()*4L||!live(job.source);if(old)job.cancelled=true;return old;});
        }
    }
    private void clear(){stations.clear();powered.clear();recent.clear();snapshot=List.of();cells.clear();collections.clear();claims.clear();scans.clear();filters.clear();}
    public boolean pathPermit(){long now=level.getGameTime();if(pathTick!=now){pathTick=now;paths=0;}return paths<TransportPerformance.config.pathSearchesPerTick()&&++paths>0;}
    public boolean available(UUID item,UUID unit){var claim=claims.get(item);return claim==null||claim.until<=level.getGameTime()||Objects.equals(claim.unit,unit);}
    public boolean claim(UUID item,UUID unit){
        var claim=claims.get(item);
        long now=level.getGameTime();
        int duration=TransportPerformance.config.claimTicks();
        if(claim!=null&&claim.until>now){
            if(!claim.unit.equals(unit))return false;
            if(claim.until-now>duration/2)return true;
        }
        claims.put(item,new Claim(unit,now+duration));
        return true;
    }
    public void release(UUID item,UUID unit){var claim=claims.get(item);if(claim!=null&&claim.unit.equals(unit))claims.remove(item);}

    private final class Cell implements FairWorkQueue.Job {
        final int x,z;
        List<UUID> items=List.of();
        long sampled=Long.MIN_VALUE,used;
        boolean queued;
        final SharedScanRegion.Pages pages=new SharedScanRegion.Pages();
        Cell(int x,int z){this.x=x;this.z=z;}
        public boolean step(){
            queued=false;long now=level.getGameTime();
            if(level.getChunkSource().getChunkNow(x,z)==null){items=List.of();sampled=now;return true;}
            var found=new ArrayList<ItemEntity>();
            level.getEntities(EntityTypeTest.forClass(ItemEntity.class),
                new AABB(x*16,level.getMinBuildHeight(),z*16,x*16+16,level.getMaxBuildHeight(),z*16+16),
                item->item.isAlive()&&!item.getItem().isEmpty()&&pages.accepts(item.getUUID()),
                found,TransportPerformance.config.candidatesPerCell());
            items=found.stream().map(ItemEntity::getUUID).toList();sampled=now;
            pages.sampled(found.size(),TransportPerformance.config.candidatesPerCell());
            return true;
        }
    }
    private Cell cell(int x,int z){
        long key=((long)x<<32)^(z&0xffffffffL);var found=cells.get(key);
        if(found==null){
            if(cells.size()>=TransportPerformance.config.cacheEntries()){
                var iterator=cells.values().iterator();while(iterator.hasNext()){if(!iterator.next().queued){iterator.remove();break;}}
                if(cells.size()>=TransportPerformance.config.cacheEntries())return null;
            }
            found=new Cell(x,z);cells.put(key,found);
        }
        found.used=level.getGameTime();
        if(!found.queued&&(found.sampled==Long.MIN_VALUE||found.used-found.sampled>=TransportPerformance.config.sharedCellTicks())){found.queued=true;scans.add(found);}
        return found;
    }
    private final class CollectionJob implements FairWorkQueue.Job {
        final TransportStation source;
        final List<Long> area;
        final LinkedHashSet<UUID> found=new LinkedHashSet<>();
        List<UUID> result=List.of(),page;
        int cursor,index,visited;
        long completed=Long.MIN_VALUE,used;
        boolean queued,cancelled;
        CollectionJob(TransportStation source){
            this.source=source;area=SharedScanRegion.chunks(BlockPos.containing(source.collectionCenter().x(),source.collectionCenter().y(),source.collectionCenter().z()),source.collectionRadius());
        }
        public boolean step(){
            if(cancelled||!live(source)||!source.collection()){queued=false;return true;}
            if(visited>=area.size()||found.size()>=TransportPerformance.config.collectionCandidates()){
                result=List.copyOf(found);found.clear();completed=level.getGameTime();visited=0;queued=false;return true;
            }
            if(page==null){
                long key=area.get(cursor);var sample=cell((int)(key>>32),(int)key);
                if(sample==null)return false;
                if(sample.sampled==Long.MIN_VALUE)return false;
                page=sample.items;index=0;
            }
            if(index>=page.size()){cursor=(cursor+1)%area.size();visited++;page=null;return false;}
            UUID id=page.get(index++);var entity=level.getEntity(id);
            if(entity instanceof ItemEntity item&&item.isAlive()&&!item.getItem().isEmpty()&&available(id,source.unit)&&
                source.contains(item.position())&&source.matches(item.getItem()))found.add(id);
            return false;
        }
    }
    private CollectionJob collection(TransportStation source){
        var job=collections.get(source.getBlockPos());
        if(job==null||job.source!=source){
            if(collections.size()>=TransportPerformance.config.cacheEntries()){
                var iterator=collections.values().iterator();while(iterator.hasNext()){if(!iterator.next().queued){iterator.remove();break;}}
                if(collections.size()>=TransportPerformance.config.cacheEntries())return null;
            }
            job=new CollectionJob(source);collections.put(source.getBlockPos(),job);
        }
        job.used=level.getGameTime();
        if(!job.queued&&(job.completed==Long.MIN_VALUE||job.used-job.completed>=TransportPerformance.config.collectionPollTicks())){job.queued=true;filters.add(job);}
        return job;
    }
    public List<ItemEntity> collectionTargets(TransportStation source){
        if(!source.collection())return List.of();
        var job=collection(source);
        var result=new ArrayList<ItemEntity>();
        var ids=new LinkedHashSet<UUID>(recent.keySet());
        if(job!=null){ids.addAll(job.found);ids.addAll(job.result);}
        for(var id:ids)if(level.getEntity(id) instanceof ItemEntity item&&item.isAlive()&&available(id,source.unit)&&
            source.contains(item.position())&&source.matches(item.getItem()))result.add(item);
        return result;
    }
    public boolean collectionPending(TransportStation source){if(!source.collection())return false;var job=collection(source);return job==null||job.queued;}

}
