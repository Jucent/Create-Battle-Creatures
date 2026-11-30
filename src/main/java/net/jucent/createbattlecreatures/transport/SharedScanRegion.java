package net.jucent.createbattlecreatures.transport;

import net.minecraft.core.BlockPos;
import java.util.*;

public final class SharedScanRegion {
    public static List<Long> chunks(BlockPos center,double radius){
        var tiles=new ArrayList<Long>();
        for(int x=(int)Math.floor((center.getX()-radius)/16);x<=(int)Math.floor((center.getX()+radius)/16);x++)
            for(int z=(int)Math.floor((center.getZ()-radius)/16);z<=(int)Math.floor((center.getZ()+radius)/16);z++)tiles.add(((long)x<<32)^(z&0xffffffffL));
        tiles.sort(Comparator.comparingDouble(key->{double dx=((int)(key>>32))*16+8-center.getX(),dz=((int)(long)key)*16+8-center.getZ();return dx*dx+dz*dz;}));
        return List.copyOf(tiles);
    }
    public static final class Pages {
        private int buckets=1,bucket;
        private boolean any;
        public boolean accepts(UUID id){return (id.hashCode()&(buckets-1))==bucket;}
        public void sampled(int count,int limit){
            if(count>=limit&&buckets<1024){buckets*=2;bucket=0;any=false;return;}
            any|=count>0;bucket=(bucket+1)%buckets;
            if(bucket==0){if(!any)buckets=Math.max(1,buckets/2);any=false;}
        }
    }
}
