package net.jucent.createbattlecreatures.combat;

import net.minecraft.nbt.CompoundTag;
import java.util.*;
import java.util.function.IntBinaryOperator;

public final class ScoutMapData {
    public static final int SIZE=256, BUDGET=2048;
    private int radius, cursor;
    private final int[] pixels=new int[SIZE*SIZE];
    private final BitSet changed=new BitSet(SIZE*SIZE);
    private long nextSweep, sampledAt=Long.MIN_VALUE;
    private boolean sweeping=true;
    private double centerX,centerZ;
    private boolean positioned,sendFull;
    private int shiftX,shiftZ;
    private static final int TILE=16,MAX_HISTORY_TILES=256;
    private final LinkedHashMap<Long,int[]> history=new LinkedHashMap<>(32,.75f,true);
    private static long tileKey(int x,int z){return ((x>>4)&0xffffffffL)|((long)(z>>4)<<32);}
    private void remember(int x,int z,int color){
        if(color==0)return;long key=tileKey(x,z);var tile=history.computeIfAbsent(key,k->new int[TILE*TILE]);tile[(z&15)*TILE+(x&15)]=color;
        if(history.size()>MAX_HISTORY_TILES)history.pollFirstEntry();
    }
    private int remembered(int x,int z){var tile=history.get(tileKey(x,z));return tile==null?0:tile[(z&15)*TILE+(x&15)];}
    public double centerX(){return centerX;}
    public double centerZ(){return centerZ;}
    public void position(double x,double z){
        if(radius<=0)return;
        double step=radius*2./SIZE;
        double nx=Math.rint(x/step)*step,nz=Math.rint(z/step)*step;
        if(!positioned){centerX=nx;centerZ=nz;positioned=true;sendFull=true;return;}
        int dx=(int)Math.round((nx-centerX)/step),dz=(int)Math.round((nz-centerZ)/step);
        if(dx==0&&dz==0)return;
        var old=pixels.clone();var dirty=(BitSet)changed.clone();changed.clear();
        int gx=(int)Math.round(centerX/step),gz=(int)Math.round(centerZ/step);

        for(int py=0;py<SIZE;py++){
            boolean outgoingRow=py-dz<0||py-dz>=SIZE;
            int lo=outgoingRow||dx>=0?0:Math.max(0,SIZE+dx),hi=outgoingRow||dx<0?SIZE:Math.min(SIZE,dx);
            for(int px=lo;px<hi;px++)remember(gx+px,gz+py,old[py*SIZE+px]);
        }
        int left=Math.min(SIZE,Math.max(0,-dx)),right=Math.max(left,Math.min(SIZE,SIZE-dx));
        for(int py=0;py<SIZE;py++){
            int sy=py+dz;boolean row=sy>=0&&sy<SIZE;
            if(row&&right>left)System.arraycopy(old,sy*SIZE+left+dx,pixels,py*SIZE+left,right-left);
            for(int px=0;px<(row?left:SIZE);px++)restorePixel(py,px,gx+dx,gz+dz);
            if(row)for(int px=right;px<SIZE;px++)restorePixel(py,px,gx+dx,gz+dz);
        }
        for(int i=dirty.nextSetBit(0);i>=0;i=dirty.nextSetBit(i+1)){
            int px=i%SIZE-dx,py=i/SIZE-dz;if(px>=0&&px<SIZE&&py>=0&&py<SIZE)changed.set(py*SIZE+px);
        }
        centerX=nx;centerZ=nz;shiftX+=dx;shiftZ+=dz;if(Math.abs(dx)>=SIZE||Math.abs(dz)>=SIZE)cursor=0;sweeping=true;nextSweep=0;
    }
    private void restorePixel(int row,int column,int gx,int gz){int i=row*SIZE+column;pixels[i]=remembered(gx+column,gz+row);if(pixels[i]!=0)changed.set(i);}
    public int radius(){return radius;}
    public void configure(double patrolRadius){

        int next=(int)Math.ceil((patrolRadius+16)*152/120);
        if(radius==next)return;
        radius=next;Arrays.fill(pixels,0);changed.clear();history.clear();cursor=0;sweeping=true;nextSweep=0;sampledAt=Long.MIN_VALUE;positioned=false;sendFull=true;shiftX=shiftZ=0;
    }
    public void clear(){radius=0;Arrays.fill(pixels,0);changed.clear();history.clear();cursor=0;nextSweep=0;sweeping=true;sampledAt=Long.MIN_VALUE;positioned=false;sendFull=true;shiftX=shiftZ=0;}
    public void refresh(){if(!sweeping)nextSweep=0;}
    public int offset(int pixel){return (int)Math.floor(((pixel+.5)/SIZE*2-1)*radius);}
    public boolean sample(long now,int interval,IntBinaryOperator sampler){
        return sample(now,interval,BUDGET,sampler);
    }
    public boolean sample(long now,int interval,int budget,IntBinaryOperator sampler){
        if(now==sampledAt||radius<=0)return false;
        sampledAt=now;
        if(!sweeping){if(now<nextSweep)return false;sweeping=true;cursor=0;}
        boolean dirty=false;
        for(int end=Math.min(pixels.length,cursor+Math.max(1,Math.min(BUDGET,budget)));cursor<end;cursor++){
            int color=sampler.applyAsInt(offset(cursor%SIZE),offset(cursor/SIZE));
            if(color!=0&&color!=pixels[cursor]){pixels[cursor]=color;changed.set(cursor);dirty=true;}
        }
        if(cursor==pixels.length){sweeping=false;cursor=0;nextSweep=now+interval;}
        return dirty;
    }
    public CompoundTag update(boolean full){
        var tag=new CompoundTag();tag.putInt("MapSize",SIZE);tag.putInt("MapRadius",radius);
        tag.putDouble("MapCenterX",centerX);tag.putDouble("MapCenterZ",centerZ);
        if(full||sendFull)tag.putIntArray("Map",pixels.clone());
        else if(!changed.isEmpty()){
            int[] delta=new int[changed.cardinality()*2];int j=0;
            for(int i=changed.nextSetBit(0);i>=0;i=changed.nextSetBit(i+1)){delta[j++]=i;delta[j++]=pixels[i];}
            tag.putIntArray("MapChanges",delta);
        }
        if(!full&&!sendFull){tag.putInt("MapShiftX",shiftX);tag.putInt("MapShiftZ",shiftZ);}return tag;
    }
    public void sent(){changed.clear();sendFull=false;shiftX=shiftZ=0;}
    public CompoundTag save(){var tag=new CompoundTag();tag.putInt("Radius",radius);tag.putIntArray("Pixels",pixels.clone());tag.putBoolean("Positioned",positioned);tag.putDouble("CenterX",centerX);tag.putDouble("CenterZ",centerZ);
        var tiles=new net.minecraft.nbt.ListTag();for(var entry:history.entrySet()){var tile=new CompoundTag();tile.putLong("Key",entry.getKey());tile.putIntArray("Pixels",entry.getValue());tiles.add(tile);}tag.put("History",tiles);return tag;}
    public void load(CompoundTag tag){
        clear();int[] stored=tag.getIntArray("Pixels");int r=tag.getInt("Radius");
        if(stored.length!=pixels.length||r<17||r>1024)return;
        radius=r;System.arraycopy(stored,0,pixels,0,pixels.length);
        positioned=tag.getBoolean("Positioned");centerX=tag.getDouble("CenterX");centerZ=tag.getDouble("CenterZ");
        for(var raw:tag.getList("History",net.minecraft.nbt.Tag.TAG_COMPOUND)){if(history.size()>=MAX_HISTORY_TILES)break;var tile=(CompoundTag)raw;var colors=tile.getIntArray("Pixels");if(colors.length==TILE*TILE)history.put(tile.getLong("Key"),colors.clone());}
    }
}
