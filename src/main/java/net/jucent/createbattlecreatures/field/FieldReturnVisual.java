package net.jucent.createbattlecreatures.field;

import java.util.UUID;
import java.util.function.Consumer;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.assembly.AircraftAssembly;
import net.jucent.createbattlecreatures.combat.CombatService;
import net.jucent.createbattlecreatures.guardian.GuardianAssembly;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public record FieldReturnVisual(UUID unit,int player,ResourceLocation dimension,FlightNotice.Machine machine,int appearance,
                                Vec3 start,long endsAt,int ticks) implements CustomPacketPayload {
    private static final Vec3 APPROACH_OFFSET=new Vec3(32,9,0);
    private static final int MAX_TICKS=window(.01);
    private static final double BROADCAST_RANGE=64;
    static final Type<FieldReturnVisual> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"field_return_visual"));
    static final StreamCodec<RegistryFriendlyByteBuf,FieldReturnVisual> CODEC=StreamCodec.of((b,v)->{
        b.writeUUID(v.unit);b.writeVarInt(v.player);b.writeResourceLocation(v.dimension);b.writeEnum(v.machine);b.writeVarInt(v.appearance);
        b.writeDouble(v.start.x);b.writeDouble(v.start.y);b.writeDouble(v.start.z);b.writeVarLong(v.endsAt);b.writeVarInt(v.ticks);
    },b->new FieldReturnVisual(b.readUUID(),b.readVarInt(),b.readResourceLocation(),b.readEnum(FlightNotice.Machine.class),b.readVarInt(),
        new Vec3(b.readDouble(),b.readDouble(),b.readDouble()),b.readVarLong(),Mth.clamp(b.readVarInt(),0,MAX_TICKS)));
    public static Consumer<FieldReturnVisual> receiver=v->{};

    @Override public Type<FieldReturnVisual> type(){return TYPE;}

    static Vec3[] origins(Vec3 goal,Vec3 from,float yaw,UUID id){
        var offset=from.subtract(goal);
        var bearing=offset.horizontalDistanceSqr()>1e-6?new Vec3(offset.x,0,offset.z).normalize():Vec3.directionFromRotation(0,yaw);
        var side=new Vec3(-bearing.z,0,bearing.x).scale((Math.floorMod(id.hashCode(),9)-4)*.35);
        return new Vec3[]{goal.add(bearing.scale(32)).add(side).add(0,9,0),goal.add(bearing.scale(24)).add(side).add(0,6,0),
            goal.add(bearing.scale(16)).add(side.scale(.5)).add(0,3,0),goal.add(bearing.scale(8)).add(0,.5,0)};
    }

    static int window(double speed){return (int)Math.max(10,net.jucent.createbattlecreatures.bee.FlightTravel.duration(APPROACH_OFFSET,Vec3.ZERO,speed));}

    static FieldReturnVisual begin(ServerPlayer player,UUID id,EntityType<?> type,CompoundTag state,Vec3 from,long now,int ticks){
        var level=player.serverLevel();var goal=hatch(player,1);
        for(var start:origins(goal,from,player.getYRot(),id)){
            if(!CombatService.loadedRay(level,start,goal)||!clearPath(level,type,start,goal))continue;
            var machine=FlightNotice.Machine.of(type);
            return new FieldReturnVisual(id,player.getId(),level.dimension().location(),machine,appearance(machine,state),start,now+ticks,ticks);
        }
        return null;
    }

    private static int appearance(FlightNotice.Machine machine,CompoundTag state){
        return switch(machine){
            case GUARDIAN->{var optics=GuardianAssembly.load(state);yield optics.head()|optics.lensType()<<2;}
            case ALLAY->(state.getBoolean("Expanded")?1:0)|(state.getBoolean("Magnet")?2:0);
            case BEE,PARROT,PHANTOM->{var assembly=AircraftAssembly.load(state,machine==FlightNotice.Machine.PHANTOM);yield assembly.weapon()|assembly.packedParts()<<3;}
            case BAT->0;
        };
    }

    void send(net.minecraft.server.level.ServerLevel level,boolean cancel){
        var message=cancel?new FieldReturnVisual(unit,player,dimension,machine,0,start,endsAt,0):this;
        PacketDistributor.sendToPlayersNear(level,null,start.x,start.y,start.z,BROADCAST_RANGE,message);
    }

    public static Vec3 hatch(Player player,float partial){
        return player.getPosition(partial).add(0,.95,0);
    }

    public static Vec3 point(Vec3 start,Vec3 end,double progress){
        double p=Mth.clamp(progress,0,1), glide=p*p*(3-2*p);
        return start.lerp(end,glide).add(0,2.4*p*(1-p),0);
    }

    public static float facingYaw(Vec3 at,Vec3 player,float fallback){
        var delta=player.subtract(at);
        return delta.horizontalDistanceSqr()<1e-6?fallback:(float)(Math.toDegrees(Math.atan2(delta.z,delta.x))-90);
    }

    public static float scale(double progress){
        float t=(float)Mth.clamp((progress-.72)/.28,0,1);
        return 1-t*t*(3-2*t);
    }

    private static boolean clearPath(Level level,EntityType<?> type,Vec3 start,Vec3 end){
        int samples=(int)Math.ceil(start.distanceTo(end)*3);
        for(int i=0;i<=samples;i++)if(!clearAt(level,type,point(start,end,(double)i/samples),(double)i/samples))return false;
        return true;
    }

    public static boolean clearAt(Level level,EntityType<?> type,Vec3 point,double progress){
        var pos=BlockPos.containing(point);
        if(!level.hasChunkAt(pos)||!level.getWorldBorder().isWithinBounds(pos))return false;
        var bounds=type.getDimensions().scale(Math.max(.12f,scale(progress))).makeBoundingBox(point);
        int maxX=Mth.floor(bounds.maxX-1e-6)>>4,maxZ=Mth.floor(bounds.maxZ-1e-6)>>4;
        for(int x=Mth.floor(bounds.minX)>>4;x<=maxX;x++)for(int z=Mth.floor(bounds.minZ)>>4;z<=maxZ;z++)if(!level.hasChunk(x,z))return false;
        return !level.getBlockCollisions(null,bounds).iterator().hasNext();
    }
}
