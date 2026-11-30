package net.jucent.createbattlecreatures.combat;
import com.simibubi.create.Create;
import com.simibubi.create.content.redstone.link.*;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
public final class AlarmLink implements IRedstoneLinkable {
    private final ReconStationEntity station;
    public ItemStack first=ItemStack.EMPTY,second=ItemStack.EMPTY;
    private int strength;private boolean registered;
    public AlarmLink(ReconStationEntity station){this.station=station;}
    public void update(int value){if(station.getLevel()==null||station.getLevel().isClientSide)return;if(!registered&&!first.isEmpty()&&!second.isEmpty()){Create.REDSTONE_LINK_NETWORK_HANDLER.addToNetwork(station.getLevel(),this);registered=true;}if(strength!=value){strength=value;if(registered)Create.REDSTONE_LINK_NETWORK_HANDLER.updateNetworkOf(station.getLevel(),this);}}
    public void remove(){if(registered&&station.getLevel()!=null){Create.REDSTONE_LINK_NETWORK_HANDLER.removeFromNetwork(station.getLevel(),this);registered=false;}}
    public void frequency(boolean firstSlot,ItemStack stack){remove();if(firstSlot)first=stack.copyWithCount(1);else second=stack.copyWithCount(1);station.setChanged();}
    @Override public int getTransmittedStrength(){return strength;}
    @Override public void setReceivedStrength(int strength){}
    @Override public boolean isListening(){return false;}
    @Override public boolean isAlive(){return !station.isRemoved()&&station.getLevel()!=null&&station.getLevel().hasChunkAt(station.getBlockPos());}
    @Override public Couple<RedstoneLinkNetworkHandler.Frequency> getNetworkKey(){return Couple.create(RedstoneLinkNetworkHandler.Frequency.of(first),RedstoneLinkNetworkHandler.Frequency.of(second));}
    @Override public BlockPos getLocation(){return station.getBlockPos();}
}
