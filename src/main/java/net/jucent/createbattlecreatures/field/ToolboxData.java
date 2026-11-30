package net.jucent.createbattlecreatures.field;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.assembly.MachineAssemblyItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import java.util.*;

public final class ToolboxData {
    public static final int WIDTH=7,HEIGHT=6,SUPPLIES=12;
    public final CompoundTag tag;
    public final HolderLookup.Provider registries;
    public ToolboxData(CompoundTag tag,HolderLookup.Provider registries){this.tag=tag;this.registries=registries;}
    public UUID id(){if(!tag.hasUUID("Id"))tag.putUUID("Id",UUID.randomUUID());return tag.getUUID("Id");}
    public void separateCopy(){
        tag.remove("Id");id();
        members().removeIf(raw->((CompoundTag)raw).hasUUID("Out"));
        for(var raw:members())((CompoundTag)raw).putUUID("Id",UUID.randomUUID());
    }
    public String name(){return tag.contains("Name")?tag.getString("Name"):"Field Toolbox";}
    public ListTag members(){if(!tag.contains("Members",9))tag.put("Members",new ListTag());return tag.getList("Members",10);}
    public static int[] size(ItemStack s){
        if(s.is(BionicTechMod.RECON_BAT_ITEM.get()))return new int[]{2,1};
        var kind=MachineAssemblyItems.kind(s);return kind==null?null:switch(kind){case BEE->new int[]{3,1};case PARROT,ALLAY->new int[]{2,2};case PHANTOM->new int[]{3,2};case GUARDIAN->new int[]{3,3};};
    }
    public ItemStack stack(CompoundTag m){return ItemStack.parseOptional(registries,m.getCompound("Stack"));}
    public ItemStack take(int cell){var m=at(cell);if(m==null||m.hasUUID("Out"))return ItemStack.EMPTY;var item=stack(m);if(!item.isEmpty())members().remove(m);return item;}
    public CompoundTag at(int cell){if(cell<0||cell>=42)return null;for(var n:members()){var m=(CompoundTag)n;int x=m.getInt("X"),y=m.getInt("Y");if(cell%7>=x&&cell%7<x+m.getInt("W")&&cell/7>=y&&cell/7<y+m.getInt("H"))return m;}return null;}
    public boolean fits(int cell,int w,int h,CompoundTag exclude){
        if(w<=0||h<=0||cell<0||cell>=42||cell%7+w>7||cell/7+h>6)return false;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){var occupied=at(cell+x+y*7);if(occupied!=null&&occupied!=exclude)return false;}return true;
    }
    public boolean insert(int cell,ItemStack item){var size=size(item);if(size==null||item.getCount()!=1||!fits(cell,size[0],size[1],null))return false;var m=new CompoundTag();m.putUUID("Id",UUID.randomUUID());m.putInt("X",cell%7);m.putInt("Y",cell/7);m.putInt("W",size[0]);m.putInt("H",size[1]);m.putInt("Team",1);m.put("Stack",item.save(registries));members().add(m);return true;}
    public boolean insertFirst(ItemStack item){for(int c=0;c<42;c++)if(insert(c,item))return true;return false;}
    public boolean canMove(int from,int to){
        var moving=at(from);if(moving==null||moving.hasUUID("Out")||to<0||to>=42)return false;
        int old=moving.getInt("X")+moving.getInt("Y")*7;if(old==to)return true;
        var other=at(to);if(other==moving)other=null;if(other!=null&&other.hasUUID("Out"))return false;
        int w=moving.getInt("W"),h=moving.getInt("H");if(to%7+w>7||to/7+h>6)return false;
        if(other!=null&&(old%7+other.getInt("W")>7||old/7+other.getInt("H")>6))return false;
        for(var raw:members()){
            var member=(CompoundTag)raw;if(member==moving||member==other)continue;
            if(overlaps(to%7,to/7,w,h,member.getInt("X"),member.getInt("Y"),member.getInt("W"),member.getInt("H")))return false;
            if(other!=null&&overlaps(old%7,old/7,other.getInt("W"),other.getInt("H"),member.getInt("X"),member.getInt("Y"),member.getInt("W"),member.getInt("H")))return false;
        }
        return other==null||!overlaps(to%7,to/7,w,h,old%7,old/7,other.getInt("W"),other.getInt("H"));
    }
    private static boolean overlaps(int x,int y,int w,int h,int a,int b,int c,int d){return x<a+c&&a<x+w&&y<b+d&&b<y+h;}
    public boolean move(int from,int to){if(!canMove(from,to))return false;var moving=at(from);int old=moving.getInt("X")+moving.getInt("Y")*7;var other=at(to);if(other!=null&&other!=moving){other.putInt("X",old%7);other.putInt("Y",old/7);}moving.putInt("X",to%7);moving.putInt("Y",to/7);return true;}
    public ItemStack supply(int slot){return ItemStack.parseOptional(registries,tag.getCompound("Supply"+slot));}
    public void supply(int slot,ItemStack item){if(item.isEmpty())tag.remove("Supply"+slot);else tag.put("Supply"+slot,item.save(registries));}
    ItemStack acceptCargo(ItemStack stack){
        if(stack.isEmpty()||!stack.getItem().canFitInsideContainerItems()||stack.is(net.jucent.createbattlecreatures.BionicTechMod.FIELD_TOOLBOX_ITEM.get()))return stack;
        var remaining=stack.copy();
        for(int pass=0;pass<2&&!remaining.isEmpty();pass++)for(int slot=0;slot<12&&!remaining.isEmpty();slot++){
            var stored=supply(slot);
            if(pass==0&&(stored.isEmpty()||!ItemStack.isSameItemSameComponents(stored,remaining))||pass==1&&!stored.isEmpty())continue;
            int count=Math.min(remaining.getCount(),remaining.getMaxStackSize()-stored.getCount());
            if(count<=0)continue;
            if(stored.isEmpty())supply(slot,remaining.split(count));else{stored.grow(count);remaining.shrink(count);supply(slot,stored);}
        }
        return remaining;
    }
    public static CompoundTag data(ItemStack s){return s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();}
    public static float maxHealth(ItemStack item){
        if(item.is(BionicTechMod.RECON_BAT_ITEM.get()))return 8;
        var kind=MachineAssemblyItems.kind(item);if(kind==null)return 0;
        return switch(kind){
            case ALLAY->12;
            case PARROT->(float)net.jucent.createbattlecreatures.parrot.ParrotRules.config.health();
            case BEE,PHANTOM,GUARDIAN->{boolean phantom=kind==net.jucent.createbattlecreatures.assembly.MachineAssembly.Kind.PHANTOM;
                int armor=net.jucent.createbattlecreatures.assembly.AircraftAssembly.load(data(item),phantom).armor();
                yield (float)(24*net.jucent.createbattlecreatures.bee.BeeRules.assemblyHealthMultiplier(phantom,armor,24));}
        };
    }
    public static ToolboxData of(ItemStack stack,HolderLookup.Provider r){return new ToolboxData(data(stack).getCompound("FieldBox"),r);}
    public void write(ItemStack stack){var root=data(stack);root.put("FieldBox",tag);stack.set(DataComponents.CUSTOM_DATA,CustomData.of(root));}
    public CompoundTag member(UUID id){for(var n:members()){var m=(CompoundTag)n;if(m.hasUUID("Id")&&m.getUUID("Id").equals(id))return m;}return null;}
    public static String type(ItemStack item){
        if(item.is(BionicTechMod.RECON_BAT_ITEM.get()))return "create_battle_creatures:recon_bat";
        int mode=FieldPackets.support(item);
        return net.jucent.createbattlecreatures.combat.SupportCatalog.values().stream().filter(t->!t.id().equals(net.jucent.createbattlecreatures.combat.SupportCatalog.GUARDIAN)&&net.jucent.createbattlecreatures.combat.SupportCatalog.matches(t.id(),mode)).map(t->t.id()).findFirst().orElse("");
    }
    public void ensureFormations(){
        if(tag.contains("Formations",9)){upgradeGuardianFormations();return;}
        var forms=new ListTag();for(int team=1;team<=3;team++){var f=new CompoundTag();f.putString("Name","Squad "+team);f.putBoolean("Incomplete",true);var counts=new LinkedHashMap<String,Integer>();for(var raw:members()){var m=(CompoundTag)raw;if(m.getInt("Team")==team)counts.merge(type(stack(m)),1,Integer::sum);}var units=new ListTag();counts.forEach((type,count)->{if(type.isEmpty())return;var n=new CompoundTag();n.putString("Type",type);n.putInt("Count",count);units.add(n);});f.put("Units",units);forms.add(f);}tag.put("Formations",forms);
    }
    private void upgradeGuardianFormations(){
        var generic=net.jucent.createbattlecreatures.combat.SupportCatalog.GUARDIAN;
        var forms=tag.getList("Formations",10);
        for(int index=0;index<forms.size();index++){
            var form=forms.getCompound(index);var units=form.getList("Units",10);
            int legacy=0;
            for(var raw:units){var unit=(CompoundTag)raw;if(unit.getString("Type").equals(generic))legacy+=unit.getInt("Count");}
            if(legacy<=0)continue;
            units.removeIf(raw->((CompoundTag)raw).getString("Type").equals(generic));
            var byType=new LinkedHashMap<String,Integer>();
            for(var raw:members()){
                var member=(CompoundTag)raw;if(member.getInt("Team")!=index+1)continue;
                var type=type(stack(member));
                if(net.jucent.createbattlecreatures.combat.SupportCatalog.guardianHead(type)>0){byType.merge(type,1,Integer::sum);if(--legacy==0)break;}
            }
            if(legacy>0)byType.merge(net.jucent.createbattlecreatures.combat.SupportCatalog.GUARDIAN_BURST,legacy,Integer::sum);
            byType.forEach((type,count)->{
                for(var raw:units){var unit=(CompoundTag)raw;if(unit.getString("Type").equals(type)){unit.putInt("Count",unit.getInt("Count")+count);return;}}
                var unit=new CompoundTag();unit.putString("Type",type);unit.putInt("Count",count);units.add(unit);
            });
        }
    }
    public CompoundTag formation(int team){ensureFormations();return tag.getList("Formations",10).getCompound(Math.max(0,Math.min(2,team-1)));}
    public void reconcile(){
        for(var raw:members()){
            var m=(CompoundTag)raw;
            if(m.hasUUID("Out")||m.getInt("W")!=2||(m.getInt("H")!=1&&m.getInt("H")!=3))continue;
            var size=size(stack(m));int cell=m.getInt("X")+m.getInt("Y")*WIDTH;
            if(size!=null&&size[0]==3&&size[1]==1){
                if(!fits(cell,3,1,m)&&cell%WIDTH>0&&fits(cell-1,3,1,m)){cell--;m.putInt("X",cell%WIDTH);}
                if(fits(cell,3,1,m)){m.putInt("W",3);m.putInt("H",1);}
            }
        }
        assign(m->type(stack(m)));
    }
    private void assign(java.util.function.Function<CompoundTag,String> typeOf){
        ensureFormations();for(var raw:members()){var m=(CompoundTag)raw;if(!m.hasUUID("Out"))m.putInt("Team",0);}
        for(int team=1;team<=3;team++)for(var raw:formation(team).getList("Units",10)){
            var unit=(CompoundTag)raw;String type=unit.getString("Type");int count=unit.getInt("Count");
            for(var n:members()){var m=(CompoundTag)n;if(m.hasUUID("Out")&&m.getInt("Team")==team&&typeOf.apply(m).equals(type))count--;}
            for(var n:members()){var m=(CompoundTag)n;if(count>0&&!m.hasUUID("Out")&&m.getInt("Team")==0&&typeOf.apply(m).equals(type)){m.putInt("Team",team);count--;}}
        }
    }
    public static boolean validType(String id){return id.equals("create_battle_creatures:recon_bat")||net.jucent.createbattlecreatures.combat.SupportCatalog.contains(id);}
    public Map<String,Integer> formationCapacity(int team){return formationCapacity(team,m->type(stack(m)));}
    private Map<String,Integer> formationCapacity(int team,java.util.function.Function<CompoundTag,String> typeOf){
        var available=new LinkedHashMap<String,Integer>();
        for(var raw:members()){var m=(CompoundTag)raw;var type=typeOf.apply(m);if(!type.isEmpty())available.merge(type,1,Integer::sum);}
        for(int other=1;other<=3;other++)if(other!=team){
            var reserved=new HashMap<String,Integer>();var outgoing=new HashMap<String,Integer>();
            for(var raw:formation(other).getList("Units",10)){var entry=(CompoundTag)raw;reserved.put(entry.getString("Type"),entry.getInt("Count"));}
            for(var raw:members()){var m=(CompoundTag)raw;if(m.hasUUID("Out")&&m.getInt("Team")==other)outgoing.merge(typeOf.apply(m),1,Integer::sum);}
            outgoing.forEach((type,count)->reserved.merge(type,count,Math::max));
            reserved.forEach((type,count)->available.computeIfPresent(type,(key,total)->Math.max(0,total-count)));
        }
        return available;
    }
    public boolean saveFormation(int team,CompoundTag draft){
        if(!saveFormation(team,draft,m->type(stack(m))))return false;
        reconcile();return true;
    }
    private boolean saveFormation(int team,CompoundTag draft,java.util.function.Function<CompoundTag,String> typeOf){
        if(team<1||team>3||draft.getList("Units",10).size()>18)return false;
        String name=draft.getString("Name").strip();if(name.isEmpty()||name.length()>32||name.codePoints().anyMatch(Character::isISOControl))return false;
        var clean=new CompoundTag();clean.putString("Name",name);clean.putBoolean("Incomplete",draft.getBoolean("Incomplete"));var units=new ListTag();var seen=new HashSet<String>();
        var available=formationCapacity(team,typeOf);var previous=new HashMap<String,Integer>();
        for(var raw:formation(team).getList("Units",10)){var entry=(CompoundTag)raw;previous.put(entry.getString("Type"),entry.getInt("Count"));}
        for(var n:draft.getList("Units",10)){var e=(CompoundTag)n;String type=e.getString("Type");int count=e.getInt("Count");if(!validType(type)||!seen.add(type)||count<1||count>Math.min(42,Math.max(available.getOrDefault(type,0),previous.getOrDefault(type,0))))return false;var unit=new CompoundTag();unit.putString("Type",type);unit.putInt("Count",count);units.add(unit);}
        clean.put("Units",units);ensureFormations();tag.getList("Formations",10).set(team-1,clean);assign(typeOf);return true;
    }
}
