package net.jucent.createbattlecreatures.combat;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.*;
import java.util.function.Consumer;
public record TargetMarksPayload(ResourceLocation dimension,List<Mark> marks) implements CustomPacketPayload {
    public record Mark(int entity,int color){}
    public static final Type<TargetMarksPayload> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"target_marks"));
    public static Consumer<TargetMarksPayload> receiver=p->{};
    public static final StreamCodec<RegistryFriendlyByteBuf,TargetMarksPayload> CODEC=StreamCodec.of((b,p)->{b.writeResourceLocation(p.dimension);b.writeVarInt(p.marks.size());for(var m:p.marks){b.writeVarInt(m.entity);b.writeVarInt(m.color);}},b->{var dimension=b.readResourceLocation();int count=b.readVarInt();if(count<0||count>4096)throw new IllegalArgumentException("Target mark packet limit");List<Mark> marks=new ArrayList<>();for(int i=0;i<count;i++)marks.add(new Mark(b.readVarInt(),b.readVarInt()));return new TargetMarksPayload(dimension,List.copyOf(marks));});
    @Override public Type<TargetMarksPayload> type(){return TYPE;}
    public static void register(RegisterPayloadHandlersEvent event){event.registrar("1").playToClient(TYPE,CODEC,(p,c)->c.enqueueWork(()->receiver.accept(p)));}
}
