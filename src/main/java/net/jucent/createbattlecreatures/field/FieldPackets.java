package net.jucent.createbattlecreatures.field;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.*;
import net.jucent.createbattlecreatures.combat.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.*;
import java.util.function.Consumer;

public final class FieldPackets {
    public record View(CompoundTag data) implements CustomPacketPayload {
        public static final Type<View> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"field_view"));
        public static final StreamCodec<RegistryFriendlyByteBuf,View> CODEC=StreamCodec.of((b,p)->b.writeNbt(p.data),b->new View(Objects.requireNonNull(b.readNbt())));public Type<View> type(){return TYPE;}
    }
    public record Action(int menu,String action,int value,int extra,String text) implements CustomPacketPayload {
        public static final Type<Action> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"field_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Action> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeUtf(p.action,24);b.writeInt(p.value);b.writeInt(p.extra);b.writeUtf(p.text,48);},b->new Action(b.readVarInt(),b.readUtf(24),b.readInt(),b.readInt(),b.readUtf(48)));public Type<Action> type(){return TYPE;}
    }
    public static Consumer<View> receiver=p->{};
    public record Edit(int menu,int team,CompoundTag draft) implements CustomPacketPayload {
        public static final Type<Edit> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"field_formation_edit"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Edit> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeByte(p.team);b.writeNbt(p.draft);},b->new Edit(b.readVarInt(),b.readByte(),Objects.requireNonNull(b.readNbt())));
        public Type<Edit> type(){return TYPE;}
    }
    private record Aim(Vec3 point,UUID target,Vec3 move){}
    public enum MarkerKind { MOVE, FOCUS, GUARD }
    public record Marker(ResourceLocation dimension,Vec3 point,MarkerKind kind,int entity) implements CustomPacketPayload {
        static final Type<Marker> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"commander_marker"));
        static final StreamCodec<RegistryFriendlyByteBuf,Marker> CODEC=StreamCodec.of((b,p)->{b.writeResourceLocation(p.dimension);b.writeDouble(p.point.x);b.writeDouble(p.point.y);b.writeDouble(p.point.z);b.writeEnum(p.kind);b.writeVarInt(p.entity);},b->new Marker(b.readResourceLocation(),new Vec3(b.readDouble(),b.readDouble(),b.readDouble()),b.readEnum(MarkerKind.class),b.readVarInt()));
        public boolean focus(){return kind==MarkerKind.FOCUS;}
        public static Consumer<Marker> receiver=p->{};
        public Type<Marker> type(){return TYPE;}
    }
    public record CommanderInput(int slot,int operation,int gesture) implements CustomPacketPayload {
        public static final int FORMATION=1,PREVIOUS=2,NEXT=3,MODE_PREVIOUS=4,MODE_NEXT=5,EXECUTE=6;
        public static final Type<CommanderInput> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"commander_input"));
        public static final StreamCodec<RegistryFriendlyByteBuf,CommanderInput> CODEC=StreamCodec.of(
            (b,p)->{b.writeByte(p.slot);b.writeByte(p.operation);b.writeVarInt(p.gesture);},
            b->new CommanderInput(b.readByte(),b.readByte(),b.readVarInt()));
        public Type<CommanderInput> type(){return TYPE;}
    }
    public enum OpenWornToolbox implements CustomPacketPayload {
        INSTANCE;
        public static final Type<OpenWornToolbox> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"open_worn_toolbox"));
        public static final StreamCodec<RegistryFriendlyByteBuf,OpenWornToolbox> CODEC=StreamCodec.unit(INSTANCE);
        @Override public Type<OpenWornToolbox> type(){return TYPE;}
    }
    private static final Map<ServerPlayer,Long> lastCommands=new WeakHashMap<>();
    private static final List<String> MODES=List.of("FOLLOW","FOCUS","MOVE","HOLD_FIRE","GUARD","RECALL");
    public static int commandModeCount(){return MODES.size();}
    public static String commandName(int mode){return MODES.get(mode);}
    public static int commandMode(CompoundTag controller){
        int mode=controller.getInt("CommandMode");
        if(!controller.getBoolean("CommandOrderV3")){
            if(!controller.getBoolean("CommandOrderV2"))return switch(mode){case 2->4;case 3->1;case 4->3;case 5->5;case 6->2;default->0;};
            if(mode==2||mode==3)return 5-mode;
        }
        return Math.max(0,Math.min(MODES.size()-1,mode));
    }
    public static Component commandModeLabel(int mode){return Component.translatable("create_battle_creatures.commander.mode."+MODES.get(mode).toLowerCase(java.util.Locale.ROOT));}
    public static Component commandModeDescription(int mode){return Component.translatable("create_battle_creatures.commander.mode."+MODES.get(mode).toLowerCase(java.util.Locale.ROOT)+".description");}
    public static void register(RegisterPayloadHandlersEvent event){var r=event.registrar("8");r.playToClient(View.TYPE,View.CODEC,(p,c)->c.enqueueWork(()->receiver.accept(p)));r.playToServer(Action.TYPE,Action.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer player)action(player,p);}));r.playToServer(Edit.TYPE,Edit.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer player&&player.containerMenu instanceof EquipmentMenu m&&m.containerId==p.menu&&!m.commander&&m.formation&&m.stillValid(player)){var src=m.source();if(src!=null&&src.data().saveFormation(p.team,p.draft)){src.changed();m.formation=false;m.sync();}else player.displayClientMessage(Component.translatable("create_battle_creatures.formation.limit_changed"),false);}}));
        r.playToClient(Marker.TYPE,Marker.CODEC,(p,c)->c.enqueueWork(()->Marker.receiver.accept(p)));
        r.playToClient(FlightNotice.TYPE,FlightNotice.CODEC,(p,c)->c.enqueueWork(()->FlightNotice.receiver.accept(p)));
        r.playToClient(FieldReturnVisual.TYPE,FieldReturnVisual.CODEC,(p,c)->c.enqueueWork(()->FieldReturnVisual.receiver.accept(p)));
        r.playToServer(CommanderInput.TYPE,CommanderInput.CODEC,(input,context)->context.enqueueWork(()->{if(context.player() instanceof ServerPlayer player)commanderInput(player,input);}));
        r.playToServer(OpenWornToolbox.TYPE,OpenWornToolbox.CODEC,(input,context)->context.enqueueWork(()->{if(context.player() instanceof ServerPlayer player)openWorn(player);}));
    }
    static void openWorn(ServerPlayer player){
        if(!player.isAlive()||player.isSpectator()||player.containerMenu!=player.inventoryMenu)return;
        var worn=FieldService.wornBoxes(player);
        if(worn.isEmpty()){player.displayClientMessage(Component.translatable("create_battle_creatures.toolbox.worn_missing"),true);return;}
        var data=FieldService.normalizeCarried(player,worn.getFirst());
        open(player,false,EquipmentMenu.WORN,BlockPos.ZERO,data.id(),false,0);
        if(player.containerMenu instanceof EquipmentMenu menu&&menu.sourceSlot==EquipmentMenu.WORN)ToolboxSounds.local(player,true);
    }
    static void commanderInput(ServerPlayer p,CommanderInput input){
        int slot=input.slot,op=input.operation;
        if(!p.isAlive()||p.isSpectator()||p.containerMenu!=p.inventoryMenu||(slot!=40&&slot!=p.getInventory().selected)||op<CommanderInput.FORMATION||op>CommanderInput.EXECUTE)return;
        var stack=p.getInventory().getItem(slot);
        if(!stack.is(BionicTechMod.COMMANDER.get())||(slot==40&&p.getMainHandItem().is(BionicTechMod.COMMANDER.get())))return;
        var t=ToolboxData.data(stack);
        if(!t.contains("Team"))t.putInt("Team",1);
        if(!t.hasUUID("Controller"))t.putUUID("Controller",UUID.randomUUID());
        if(op==CommanderInput.NEXT||op==CommanderInput.PREVIOUS){
            int team=Math.max(0,Math.min(3,t.getInt("Team")));
            team=Math.floorMod(team+(op==CommanderInput.NEXT?1:-1),4);
            t.putInt("Team",team);
            stack.set(DataComponents.CUSTOM_DATA,CustomData.of(t));
            p.displayClientMessage(team==0?Component.translatable("create_battle_creatures.commander.team_all"):Component.translatable("create_battle_creatures.commander.team",new String[]{"","I","II","III"}[team]),true);
            return;
        }
        int mode=commandMode(t);
        if(op==CommanderInput.MODE_PREVIOUS||op==CommanderInput.MODE_NEXT){
            mode=Math.floorMod(mode+(op==CommanderInput.MODE_NEXT?1:-1),MODES.size());
            t.putInt("CommandMode",mode);
            t.putBoolean("CommandOrderV3",true);
            stack.set(DataComponents.CUSTOM_DATA,CustomData.of(t));
            return;
        }
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(t));
        if(op==CommanderInput.EXECUTE){
            var source=t.hasUUID("Box")?FieldService.carriedBox(p,t.getUUID("Box")):null;
            String cmd=MODES.get(mode);
            execute(p,stack,source,cmd,Math.max(0,Math.min(3,t.getInt("Team"))),Set.of("MOVE","FOCUS","GUARD").contains(cmd)?captureAim(p):null);
        }else open(p,true,slot,BlockPos.ZERO,t.getUUID("Controller"),true,0);
    }
    public static void openCarried(Player raw,InteractionHand hand){if(!(raw instanceof ServerPlayer p))return;int slot=hand==InteractionHand.OFF_HAND?40:p.getInventory().selected;var stack=p.getInventory().getItem(slot);
        if(p.containerMenu instanceof EquipmentMenu current&&current.sourceSlot==slot&&!current.commander&&current.stillValid(p))return;
        var d=FieldService.normalizeCarried(p,stack);open(p,false,slot,BlockPos.ZERO,d.id(),false,0);
        if(p.containerMenu instanceof EquipmentMenu m&&!m.commander&&m.sourceSlot==slot)ToolboxSounds.local(p,true);
    }
    public static void openBox(Player raw,FieldToolbox.BoxEntity b){if(raw instanceof ServerPlayer p){if(!b.permitted(p)||p.containerMenu instanceof EquipmentMenu existing&&existing.box==b)return;open(p,false,-1,b.getBlockPos(),b.id(),false,0);if(p.containerMenu instanceof EquipmentMenu m&&m.box==b)b.opened(p,true);}}
    private static void open(ServerPlayer p,boolean commander,int slot,BlockPos pos,UUID id,boolean formation,int gesture){
        p.openMenu(new SimpleMenuProvider((n,i,player)->new EquipmentMenu(n,i,commander,slot,pos,id,formation,gesture),Component.translatable(commander?"item.create_battle_creatures.commander":"block.create_battle_creatures.field_toolbox")),b->{b.writeBoolean(commander);b.writeInt(slot);b.writeBlockPos(pos);b.writeUUID(id);b.writeBoolean(formation);b.writeVarInt(gesture);});
        if(p.containerMenu instanceof EquipmentMenu m)m.sync();
    }
    static final double MOVE_RANGE=256, COMBAT_RANGE=64, ENTITY_FOCUS_RANGE=96;
    private static final double MAX_ASSIST_MARGIN=3, ASSIST_SLOPE=.09;
    static BlockHitResult movementAim(ServerPlayer p){
        var level=p.serverLevel();var eye=p.getEyePosition();var direction=p.getLookAngle();var end=eye.add(direction.scale(MOVE_RANGE));
        var context=new net.minecraft.world.level.ClipContext(eye,end,net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,p);
        return net.minecraft.world.level.BlockGetter.traverseBlocks(eye,end,context,(clip,pos)->{
            var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
            if(chunk==null)return BlockHitResult.miss(Vec3.atCenterOf(pos),Direction.getNearest(direction.x,direction.y,direction.z),pos.immutable());
            var state=chunk.getBlockState(pos);
            return state.isAir()?null:level.clipWithInteractionOverride(eye,end,pos,clip.getBlockShape(state,level,pos),state);
        },clip->BlockHitResult.miss(end,Direction.getNearest(direction.x,direction.y,direction.z),BlockPos.containing(end)));
    }
    private static Aim captureAim(ServerPlayer p){
        var move=movementAim(p);var eye=p.getEyePosition();var look=p.getLookAngle();
        var end=eye.add(look.scale(ENTITY_FOCUS_RANGE));
        double blockDistance=move.getType()==HitResult.Type.BLOCK?eye.distanceToSqr(move.getLocation()):Double.POSITIVE_INFINITY;
        UUID targetId=focusTarget(p,eye,end,blockDistance<=ENTITY_FOCUS_RANGE*ENTITY_FOCUS_RANGE?move.getLocation():end);
        Vec3 movePoint=move.getType()==HitResult.Type.BLOCK?move.getLocation().add(Vec3.atLowerCornerOf(move.getDirection().getNormal()).scale(.025)):null;
        return new Aim(blockDistance<=COMBAT_RANGE*COMBAT_RANGE?movePoint:eye.add(look.scale(COMBAT_RANGE)),targetId,movePoint);
    }
    static UUID focusTarget(ServerPlayer p,Vec3 eye,Vec3 end,Vec3 point){
        var level=p.serverLevel();var ray=end.subtract(eye);var direction=ray.normalize();double rangeSq=ray.lengthSqr(),range=Math.sqrt(rangeSq);
        var corridor=new AABB(eye,end).inflate(MAX_ASSIST_MARGIN);
        var direct=net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(p,eye,point,corridor,FieldPackets::pickableLiving,eye.distanceToSqr(point));
        if(direct!=null&&visibleAim(p,eye,direct.getLocation()))return aimBody(direct.getEntity()).getUUID();

        LivingEntity best=null;double bestAngle=Double.POSITIVE_INFINITY,bestDistance=Double.POSITIVE_INFINITY;
        for(var part:level.getEntities(p,corridor,FieldPackets::pickableLiving)){
            var target=(LivingEntity)aimBody(part);
            if(target instanceof Player||target.isInvisibleTo(p)||p.isAlliedTo(target)||target instanceof net.minecraft.world.entity.TamableAnimal tame&&tame.isTame()
                ||target instanceof MechanicalBee||target instanceof ReconBat||target instanceof net.jucent.createbattlecreatures.transport.MechanicalAllay)continue;
            var bounds=part.getBoundingBox();var center=bounds.getCenter();
            double depth=center.subtract(eye).dot(direction);
            if(depth<=0)continue;
            var along=eye.add(direction.scale(Math.min(depth,range)));
            var nearest=nearestPoint(bounds,along);
            if(nearest.distanceToSqr(eye)>rangeSq)nearest=nearestPoint(bounds,eye);
            double miss=nearest.distanceToSqr(along),margin=Math.min(MAX_ASSIST_MARGIN,.35+depth*ASSIST_SLOPE);
            if(miss>margin*margin)continue;
            double angle=miss/(depth*depth),distance=eye.distanceToSqr(nearest);
            if(distance>rangeSq)continue;
            if(angle>bestAngle||angle==bestAngle&&(distance>bestDistance||distance==bestDistance&&best!=null&&target.getId()>=best.getId()))continue;
            if(!visibleAim(p,eye,nearest)&&(eye.distanceToSqr(center)>rangeSq||!visibleAim(p,eye,center)))continue;
            best=target;bestAngle=angle;bestDistance=distance;
        }
        return best==null?null:best.getUUID();
    }
    private static Vec3 nearestPoint(AABB bounds,Vec3 point){
        return new Vec3(net.minecraft.util.Mth.clamp(point.x,bounds.minX,bounds.maxX),net.minecraft.util.Mth.clamp(point.y,bounds.minY,bounds.maxY),net.minecraft.util.Mth.clamp(point.z,bounds.minZ,bounds.maxZ));
    }
    static double entityFocusDistanceSqr(LivingEntity target,Vec3 origin){
        return nearestPoint(target.getBoundingBox(),origin).distanceToSqr(origin);
    }
    private static boolean pickableLiving(Entity entity){return aimBody(entity) instanceof LivingEntity living&&living.isAlive()&&!living.isSpectator()&&entity.isPickable();}
    private static boolean visibleAim(ServerPlayer p,Vec3 eye,Vec3 point){
        var level=p.serverLevel();
        return CombatService.loadedRay(level,eye,point)&&level.clip(new net.minecraft.world.level.ClipContext(eye,point,
            net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,p)).getType()==HitResult.Type.MISS;
    }
    private static Entity aimBody(Entity e){return e instanceof net.neoforged.neoforge.entity.PartEntity<?> part?part.getParent():e;}
    private static void action(ServerPlayer p,Action a){
        if(!(p.containerMenu instanceof EquipmentMenu m)||m.containerId!=a.menu||!m.stillValid(p))return;var src=m.source();
        switch(a.action){
            case "GRID"->{if(m.commander||m.formation||src==null||a.value<0||a.value>=42)return;var entry=src.data().at(a.value);var carried=m.getCarried();if(carried.isEmpty()){var item=src.data().take(a.value);if(item.isEmpty())return;m.setCarried(item);}else{if(entry!=null||!src.data().insert(a.value,carried))return;m.setCarried(ItemStack.EMPTY);}src.changed();m.broadcastFullState();}
            case "MOVE"->{if(m.commander||m.formation||src==null||!m.getCarried().isEmpty())return;if(!src.data().move(a.value,a.extra)){p.displayClientMessage(Component.translatable("create_battle_creatures.message.toolbox.no_space"),true);m.sync();return;}src.changed();}
            case "FORMATION"->m.formation=a.value!=0;
            case "TEAM"->{if(!m.commander||a.value<0||a.value>3)return;var t=ToolboxData.data(m.controller());t.putInt("Team",a.value);m.controller().set(DataComponents.CUSTOM_DATA,CustomData.of(t));}
            case "NAME"->{String name=a.text.strip();if(name.isEmpty()||name.codePoints().anyMatch(Character::isISOControl))return;if(m.commander)m.controller().set(DataComponents.CUSTOM_NAME,Component.literal(name));else if(src!=null){src.data().tag.putString("Name",name);src.changed();}}
            case "COMMAND"->{if(m.commander||src==null||!a.text.equals("RECALL"))return;execute(p,ItemStack.EMPTY,src,"RECALL",0,null);}
            default->{return;}
        }m.sync();
    }
    private static void execute(ServerPlayer p,ItemStack commander,FieldService.Source src,String cmd,int team,Aim aim){
                if(p.level().getGameTime()-lastCommands.getOrDefault(p,-100L)<5)return;lastCommands.put(p,p.level().getGameTime());
                var controller=ToolboxData.data(commander);
                LivingEntity target=aim!=null&&aim.target!=null&&p.serverLevel().getEntity(aim.target) instanceof LivingEntity living&&living.isAlive()&&!living.isSpectator()?living:null;
                boolean groundOrder=cmd.equals("MOVE")||cmd.equals("GUARD");
                Vec3 goal=aim==null?p.position():groundOrder&&aim.move!=null?aim.move:aim.point;
                boolean entityFocus=cmd.equals("FOCUS")&&target!=null;
                if(entityFocus)goal=target.getBoundingBox().getCenter();
                double range=entityFocus?ENTITY_FOCUS_RANGE:cmd.equals("MOVE")?MOVE_RANGE:COMBAT_RANGE;
                double distanceSq=entityFocus?entityFocusDistanceSqr(target,p.getEyePosition()):goal.distanceToSqr(p.getEyePosition());
                if((cmd.equals("MOVE")&&(aim==null||aim.move==null))||(cmd.equals("FOCUS")&&!entityFocus&&(aim==null||!aim.point.equals(aim.move)))||((cmd.equals("MOVE")||cmd.equals("FOCUS")||cmd.equals("GUARD"))&&(distanceSq>range*range+1||!p.serverLevel().hasChunkAt(BlockPos.containing(goal))||!p.level().getWorldBorder().isWithinBounds(BlockPos.containing(goal))))){p.displayClientMessage(Component.translatable("create_battle_creatures.commander.invalid_point"),true);return;}
                int affected=0,queued=0;if(src!=null){
                    if(autoDeploy(cmd)&&src.item()!=null){
                        FieldService.deploy(p,src,team);
                        src=FieldService.carriedBox(p,src.data().id());
                    }
                    if(src!=null)for(var n:src.data().members()){
                        var member=(CompoundTag)n;if(team!=0&&member.getInt("Team")!=team||!member.hasUUID("Out"))continue;
                        if(!member.hasUUID("Id"))continue;
                        switch(FieldService.issueBoxCommand(p,src,member,cmd,FieldService.formationGoal(cmd,goal,affected),target)){
                            case ISSUED->affected++;
                            case QUEUED->queued++;
                            case UNAVAILABLE->{}
                        }
                    }
                }else if(!commander.isEmpty())affected=networkCommand(p,controller,cmd,team,goal,target);
                if(affected+queued>0&&!commander.isEmpty()){controller.putLong("PulseUntil",p.level().getGameTime()+4);commander.set(DataComponents.CUSTOM_DATA,CustomData.of(controller));}
                if(queued>0)p.displayClientMessage(Component.translatable("create_battle_creatures.toolbox.recall_queued",queued),true);
                else if(cmd.equals("RECALL")&&src==null&&controller.hasUUID("Box"))p.displayClientMessage(Component.translatable("create_battle_creatures.toolbox.recall_box_missing"),true);
                else if(affected==0)p.displayClientMessage(Component.translatable("create_battle_creatures.commander.no_available"),true);
                else if(cmd.equals("FOLLOW")||cmd.equals("HOLD_FIRE"))p.displayClientMessage(commandModeLabel(MODES.indexOf(cmd)),true);
                if(affected>0&&(groundOrder||entityFocus||cmd.equals("FOCUS")))net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p,new Marker(p.level().dimension().location(),goal,MarkerKind.valueOf(cmd),entityFocus?target.getId():-1));
    }
    private static boolean autoDeploy(String cmd){return switch(cmd){case "FOLLOW","GUARD","FOCUS","MOVE"->true;default->false;};}
    private static Map<String,Integer> demand(ReconStationEntity station,int team,List<MechanicalBee> active){
        var wanted=new LinkedHashMap<String,Integer>(station.settings[team-1].formation.units);
        for(var bee:active)if(bee.getPersistentData().getCompound("FieldNetwork").getInt("Team")==team)
            for(var entry:wanted.entrySet())if(entry.getValue()>0&&SupportCatalog.matches(entry.getKey(),bee.supportMode())){entry.setValue(entry.getValue()-1);break;}
        if(station.getLevel() instanceof ServerLevel level)for(var entry:wanted.entrySet())entry.setValue(Math.max(0,entry.getValue()-FieldTransit.get(level).networkCount(station.id,team,entry.getKey())));
        return wanted;
    }
    public static void networkView(ServerPlayer p,CompoundTag controller,CompoundTag view){
        if(!controller.hasUUID("Network")||!controller.getString("Dimension").equals(p.level().dimension().location().toString()))return;
        var station=CombatService.station(p.serverLevel(),controller.getUUID("Network"));if(station==null)return;
        view.putBoolean("Online",true);view.putBoolean("Network",true);view.putString("SourceName",station.address);
        var active=FieldService.networkUnits(p.serverLevel(),station.id);var members=new ListTag();
        var available=new ArrayList<BeePortEntity.FieldMember>();for(var port:CombatService.loadedPorts(p.serverLevel(),station.id))available.addAll(port.fieldItems(true));
        for(int team=1;team<=3;team++)for(var wanted:demand(station,team,active).entrySet()){
            for(var it=available.iterator();it.hasNext()&&wanted.getValue()>0;){var unit=it.next();var item=unit.item();if(!SupportCatalog.matches(wanted.getKey(),unit.mode()))continue;
                var entry=new CompoundTag();entry.put("Stack",item.save(p.registryAccess()));entry.putInt("Team",team);entry.putString("FlightStatus",unit.status());entry.putString("DeployIssue",unit.deployIssue());entry.putString("SupplyIssue",unit.supplyIssue());members.add(entry);it.remove();wanted.setValue(wanted.getValue()-1);}
        }
        for(var bee:active){var entry=new CompoundTag();entry.put("Stack",FieldService.snapshot(bee).save(p.registryAccess()));entry.putUUID("Out",bee.getUUID());var order=bee.getPersistentData().getCompound("FieldNetwork");entry.putInt("Team",order.getInt("Team"));if(order.getString("Command").equals("RECALL"))entry.putString("FlightStatus","returning");members.add(entry);}
        FieldTransit.get(p.serverLevel()).appendNetworkTrips(p.serverLevel(),station.id,members);
        var box=new CompoundTag();box.put("Members",members);view.put("Box",box);
    }
    static int support(ItemStack item){
        var kind=net.jucent.createbattlecreatures.assembly.MachineAssemblyItems.kind(item);if(kind==null)return 0;
        var data=ToolboxData.data(item);return switch(kind){case PARROT->6;case GUARDIAN->SupportCatalog.guardianMode(net.jucent.createbattlecreatures.guardian.GuardianAssembly.load(data));case PHANTOM->net.jucent.createbattlecreatures.assembly.AircraftAssembly.load(data,true).weapon();case BEE->net.jucent.createbattlecreatures.assembly.AircraftAssembly.load(data,false).weapon();case ALLAY->5;};
    }
    private static int networkCommand(ServerPlayer p,CompoundTag controller,String cmd,int team,Vec3 goal,LivingEntity target){
        if(!controller.hasUUID("Network")||!controller.getString("Dimension").equals(p.level().dimension().location().toString()))return 0;
        UUID network=controller.getUUID("Network");var station=CombatService.station(p.serverLevel(),network);
        var active=FieldService.networkUnits(p.serverLevel(),network);int count=0;
        if(cmd.equals("RECALL"))count+=FieldRecallData.get(p.serverLevel()).queueNetwork(p.serverLevel(),network,team);
        count+=FieldTransit.get(p.serverLevel()).commandNetwork(p.serverLevel(),network,p.getUUID(),team,cmd,goal,target);for(var bee:active){var tag=bee.getPersistentData().getCompound("FieldNetwork");if(team==0||tag.getInt("Team")==team){if(cmd.equals("RECALL")&&!tag.getString("Command").equals("RECALL")){var home=bee.home();FlightNotice.flight(p,FlightNotice.Phase.RETURNING,bee,bee.homeFlightPoint());}FieldService.command(bee,cmd,FieldService.formationGoal(cmd,goal,count),target);if(cmd.equals("FOLLOW"))tag.putUUID("Owner",p.getUUID());count++;}}
        return count+(station!=null&&autoDeploy(cmd)?launchNetwork(p,station,active,cmd,team,goal,target,count):0);
    }
    private record PortCandidate(BeePortEntity port,BeePortEntity.ReadyUnit unit){}
    private record PortLaunch(PortCandidate candidate,MechanicalBee bee){}
    private static int launchNetwork(ServerPlayer player,ReconStationEntity station,List<MechanicalBee> active,String cmd,int team,Vec3 goal,LivingEntity target,int firstSlot){
        var level=player.serverLevel();
        var ready=new ArrayList<PortCandidate>();
        for(var port:CombatService.loadedPorts(level,station.id)){
            var pos=port.getBlockPos();
            if(port.redstoneMode||!port.flightAvailable()||!station.inRange(port.worldCenter().x,port.worldCenter().z))continue;
            for(var unit:port.readyUnits())ready.add(new PortCandidate(port,unit));
        }
        int launched=0;
        for(int squad=1;squad<=3;squad++){
            if(team!=0&&squad!=team)continue;
            var needed=demand(station,squad,active);
            var prepared=new ArrayList<PortLaunch>();
            var available=new ArrayList<>(ready);
            boolean complete=true;
            for(var entry:needed.entrySet()){
                int remaining=entry.getValue();
                for(var it=available.iterator();remaining>0&&it.hasNext();){
                    var candidate=it.next();
                    if(!SupportCatalog.matches(entry.getKey(),candidate.unit.mode()))continue;
                    it.remove();
                    var bee=candidate.port.prepareFieldLaunch(candidate.unit.id());
                    if(bee==null){ready.remove(candidate);continue;}
                    prepared.add(new PortLaunch(candidate,bee));remaining--;
                }
                if(remaining>0)complete=false;
            }
            if(!complete&&!station.settings[squad-1].formation.allowIncomplete)continue;
            for(var launch:prepared){
                var bee=launch.bee;
                bee.assignment(null);
                var order=new CompoundTag();order.putUUID("Network",station.id);order.putUUID("Owner",player.getUUID());order.putInt("Team",squad);
                FieldService.startCommand(order,cmd,FieldService.formationGoal(cmd,goal,firstSlot+launched),target,level.getGameTime());
                bee.getPersistentData().put("FieldNetwork",order);
                if(!launch.candidate.port.launchField(bee))continue;
                ready.remove(launch.candidate);FieldService.trackNetwork(bee);launched++;
                FlightNotice.flight(player,FlightNotice.Phase.DEPLOYED,bee,goal);
            }
        }
        return launched;
    }
}
