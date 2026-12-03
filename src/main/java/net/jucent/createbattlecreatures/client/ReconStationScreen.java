package net.jucent.createbattlecreatures.client;

import com.simibubi.create.foundation.gui.widget.ScrollInput;
import com.simibubi.create.content.trains.station.NoShadowFontWrapper;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.combat.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

public final class ReconStationScreen extends AbstractContainerScreen<ReconStationMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
        BionicTechMod.ID, "textures/gui/recon_station.png");
    private static final ResourceLocation MAIN = ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"textures/gui/recon_station_main.png");
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"textures/gui/recon_station_background.png");
    private static final ResourceLocation ADDRESS_BUTTON = ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"textures/gui/recon_station_address.png");
    private static final ResourceLocation ALARM_BACKGROUND=ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"textures/gui/alarm_background.png");
    private static final int ALARM_X=49,ALARM_SAMPLE_Y=24,ALARM_INVENTORY_X=29,ALARM_INVENTORY_Y=85;
    private static final int MAP_X=4,MAP_Y=17,MAP_W=152,MAP_H=120;
    private static final int EDIT_X=148,EDIT_Y=129,EDIT_W=9,EDIT_H=9;
    private static final int INFO_X=171,INFO_W=39,NAME_LINE=76,STATUS_LINE=94;
    private static final int LABEL_COLOR=0xffeeeeee;
    private static final int[] BAT_X={173,191,173,191},BAT_Y={21,21,39,39};
    private static StationUi.View lastView;
    static void clearPendingView(){lastView=null;}
    private CompoundTag state = new CompoundTag();
    private int[] map = new int[ScoutMapData.SIZE*ScoutMapData.SIZE];
    private double mapRadius=183,mapCenterX,mapCenterZ;
    private long[] loadedMapChunks=new long[0];
    private final Set<Long> loadedMapSet=new HashSet<>();
    private final ScoutMapViewport viewport=new ScoutMapViewport();
    private boolean panning,syncingControls;
    private int draggingPoint=-1;
    private static final int[] ROUTE_COLORS={0xffa93539,0xff60b42d,0xfff0c742,0xff44c0d0};
    private ResourceLocation mapTexture;
    private boolean mapDirty;
    private boolean formationView;
    private final StationEdits.Draft draft = new StationEdits.Draft();
    private final List<SupportCatalog.Type> availableTypes=new ArrayList<>();
    private boolean editing;
    private boolean renaming;
    private boolean alarmEditor;
    private boolean compactInventory;
    private int selected;
    private int editX;
    private int alarmSourceSlot=-1;
    private EditBox address;
    private ScrollInput time;
    private ScrollInput support;
    private com.simibubi.create.foundation.gui.widget.IconButton alarmConfirm;
    private ReconStationButton channels;
    private final ReconStationButton[] scoutButtons=new ReconStationButton[4];
    private final List<com.simibubi.create.foundation.gui.widget.IconButton> controls=new ArrayList<>();
    private final List<com.simibubi.create.foundation.gui.widget.IconButton> scoutControls=new ArrayList<>();
    private final com.simibubi.create.foundation.gui.widget.IconButton[] policyButtons=new com.simibubi.create.foundation.gui.widget.IconButton[2];
    private final com.simibubi.create.foundation.gui.widget.IconButton[] formationModes=new com.simibubi.create.foundation.gui.widget.IconButton[2];
    private String hover;
    private final List<SupportCatalog.Type> types = SupportCatalog.values();

    public ReconStationScreen(ReconStationMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 234;
        imageHeight = 169;
        state.putString("Address", "Defense Area");
        state.putDouble("Radius", 128);
        state.putInt("HealthCapacity", 800);
        if (lastView != null && lastView.pos().equals(menu.pos) && lastView.dimension().equals(inventory.player.level().dimension().location())) update(lastView.data());
    }

    public static void receive(StationUi.View packet) {
        var client = Minecraft.getInstance();
        if (client.level == null || !client.level.dimension().location().equals(packet.dimension())) return;
        lastView = packet;
        if (client.screen instanceof ReconStationScreen screen && screen.menu.pos.equals(packet.pos()))
            screen.update(packet.data());
    }

    private void update(CompoundTag data) {
        boolean sableChanged=state.getBoolean("Sable")!=data.getBoolean("Sable");
        boolean framesChanged=!state.getList("EditFrames",Tag.TAG_COMPOUND).equals(data.getList("EditFrames",Tag.TAG_COMPOUND));
        if(data.contains("MapCenterX")){mapCenterX=data.getDouble("MapCenterX");mapCenterZ=data.getDouble("MapCenterZ");}
        if(data.contains("MapShiftX")&&(data.getInt("MapShiftX")!=0||data.getInt("MapShiftZ")!=0)){
            int dx=data.getInt("MapShiftX"),dz=data.getInt("MapShiftZ");var old=map.clone();int size=ScoutMapData.SIZE;
            for(int z=0;z<size;z++)for(int x=0;x<size;x++){int sx=x+dx,sz=z+dz;map[z*size+x]=sx>=0&&sx<size&&sz>=0&&sz<size?old[sz*size+sx]:0;}mapDirty=true;
        }
        if(data.contains("MapRadius"))mapRadius=Math.max(1,data.getInt("MapRadius"));
        if(data.contains("Map")){int[] full=data.getIntArray("Map");if(full.length==map.length){map=full;mapDirty=true;}}
        if(data.contains("MapChanges")){int[] changes=data.getIntArray("MapChanges");for(int i=0;i+1<changes.length;i+=2)if(changes[i]>=0&&changes[i]<map.length){map[changes[i]]=changes[i+1];mapDirty=true;}}
        if(data.contains("MapLoadedChunks")){
            long[] chunks=data.getLongArray("MapLoadedChunks");
            if(!Arrays.equals(chunks,loadedMapChunks)){loadedMapChunks=chunks;loadedMapSet.clear();for(long chunk:chunks)loadedMapSet.add(chunk);mapDirty=true;}
        }
        state = data;
        menu.updateFlightState(data);
        if(!occupied(selected)&&!(alarmEditor&&!menu.getCarried().isEmpty())){
            boolean changed=editing||formationView||alarmEditor;
            finishRouteEditing(false);draft.finishFormation(false);
            formationView=false;alarmEditor=false;if(changed)renaming=false;
            for(int slot=0;slot<4;slot++)if(occupied(slot)){selected=slot;break;}
            if(changed&&time!=null){rebuildWidgets();return;}
        }
        if(time!=null){if(sableChanged||editing&&framesChanged)rebuildWidgets();else syncControls();}
    }

    private CompoundTag scout() { return state.getList("Scouts", Tag.TAG_COMPOUND).getCompound(selected); }
    private boolean occupied(int slot){var scouts=state.getList("Scouts",Tag.TAG_COMPOUND);return slot>=0&&slot<scouts.size()&&!scouts.getCompound(slot).getString("Stage").isEmpty()&&!"EMPTY".equals(scouts.getCompound(slot).getString("Stage"));}

    private void syncControls() {
        syncingControls=true;
        try{
            for(int i=0;i<4;i++)if(scoutButtons[i]!=null){scoutButtons[i].heldDown=!occupied(i);scoutButtons[i].active=occupied(i);}
            for(var button:scoutControls)button.active=occupied(selected);
            time.active=occupied(selected);
            if(channels!=null)channels.setToolTip(Component.literal(tr("bat.channels",selected+1)));
            var selectedType=formationView&&support!=null&&support.getState()<availableTypes.size()?availableTypes.get(support.getState()):null;
            availableTypes.clear();for(var type:types)if(state.getCompound("Available").getInt(type.id())>0)availableTypes.add(type);
            if(formationView){CreateUiControls.options(support,availableTypes.isEmpty()?List.of(Component.translatable("gui.create_battle_creatures.no_available_units")):availableTypes.stream().map(type->Component.translatable(type.translation())).toList());support.setState(Math.max(0,availableTypes.indexOf(selectedType)));return;}
            time.setState(scout().getBoolean("Once")?0:Math.max(1,scout().getInt("Promise")/20));
            time.addHint(Component.translatable("create_battle_creatures.ui.current",time.getState()==0?Component.translatable("create_battle_creatures.ui.unlimited"):Component.translatable("create_battle_creatures.ui.seconds",time.getState())));
        }finally{syncingControls=false;}
    }

    @Override protected void init() {
        String nameDraft=renaming&&address!=null?address.getValue():(formationView?formation().getString("Name"):state.getString("Address"));
        compactInventory=height<(alarmEditor?201:237);
        imageWidth=formationView?218:234;imageHeight=alarmEditor?(compactInventory?171:185):formationView?(compactInventory?192:221):169;
        menu.formationView=formationView;
        menu.alarmView=alarmEditor;
        super.init();controls.clear();scoutControls.clear();Arrays.fill(scoutButtons,null);alarmConfirm=null;channels=null;menu.layoutInventory(compactInventory);
        if(alarmEditor){
            alarmConfirm=new ReconStationButton(leftPos+151,topPos+61,com.simibubi.create.foundation.gui.AllIcons.I_CONFIRM);
            alarmConfirm.setToolTip(Component.literal(tr("confirm")));
            alarmConfirm.withCallback(()->setAlarmEditor(false));addRenderableWidget(alarmConfirm);return;
        }
        address=CreateUiControls.nameField(font,leftPos,topPos,formationView?210:226,formationView?32:25,nameDraft);
        address.setVisible(renaming);address.setFocused(renaming);addWidget(address);if(renaming)setFocused(address);
        time=new ScrollInput(107,145,37,18).withRange(0,3601).withShiftStep(10)
            .titled(Component.translatable("create_battle_creatures.ui.duration"))
            .calling(value->{if(!syncingControls)send(value==0?"ONCE":"TIME",value==0?1:value*20,"",0,0);});
        support=CreateUiControls.selection(55,66,82,18,types.stream().map(type->Component.translatable(type.translation())).toList(),Component.translatable("create_battle_creatures.ui.support_type").getString());
        syncControls();
        if(formationView){
            control(47,97,com.simibubi.create.foundation.gui.AllIcons.I_REFRESH,tr("formation.auto"),()->{formation().putBoolean("AutomaticName",true);formation().putString("Name",state.getString("Address")+"_"+(selected+1));});
            var icons=new com.simibubi.create.foundation.gui.AllIcons[]{com.simibubi.create.foundation.gui.AllIcons.I_WHITELIST_OR,com.simibubi.create.foundation.gui.AllIcons.I_WHITELIST_AND};
            for(int i=0;i<2;i++){final int policy=i;policyButtons[i]=control(11+i*18,97,icons[i],tr(i==0?"policy.reinforce":"policy.complete"),()->send("FORM_POLICY",policy,"",0,0));}
            formationModes[0]=control(70,97,com.simibubi.create.foundation.gui.AllIcons.I_CENTERED,()->send("FORM_PATROL",0,"",0,0),uiText("squad.port_requests"),uiText("squad.port_requests_hint"));
            formationModes[1]=control(88,97,com.simibubi.create.foundation.gui.AllIcons.I_ATTACHED,()->send("FORM_PATROL",1,"",0,0),uiText("squad.follow_patrol"),uiText("squad.follow_patrol_hint"));
            atlasControl(145,66,145,66,true,tr("squad.add"),()->changeFormationCount(1));
            atlasControl(163,66,163,66,true,tr("squad.remove"),()->changeFormationCount(-1));
            control(185,97,com.simibubi.create.foundation.gui.AllIcons.I_CONFIRM,tr("squad.save_station"),()->finishFormation(true));
            return;
        }
        for(int i=0;i<4;i++){
            final int slot=i;
            scoutButtons[i]=atlasButton(BAT_X[i],BAT_Y[i],18,18,BAT_X[i],BAT_Y[i],tr("map.bat",i+1),()->{if(occupied(slot)){selected=slot;viewport.reset();send("SELECT",0,"",0,0);if(editing){centerMap();rebuildWidgets();}else syncControls();}});
        }
        String[] priorities={"off","normal","urgent"};
        for(int i=0;i<3;i++){final int priority=i;scoutControls.add(atlasButton(164+i*18,116,18,18,164+i*18,116,tr("patrol."+priorities[i]),()->send("PRIORITY",priority,"",0,0)));}
        if(editing){
            atlasButton(7,145,18,18,7,145,tr("route.save"),()->{finishRouteEditing(true);rebuildWidgets();});
            atlasButton(25,145,18,18,25,145,tr("map.reset_selected"),()->currentRoute().clear());
            atlasButton(43,145,18,18,43,145,tr("map.center"),this::centerMap);
            atlasButton(61,145,18,18,61,145,tr("map.zoom_in"),()->zoomMap(1.25,MAP_W/2.,MAP_H/2.));
            atlasButton(79,145,18,18,79,145,tr("map.zoom_out"),()->zoomMap(1/1.25,MAP_W/2.,MAP_H/2.));
        }
        scoutControls.add(atlasButton(154,145,18,18,154,145,tr("squad.configure"),()->{finishRouteEditing(false);draft.beginFormation(scout().getCompound("Formation"));formationView=true;renaming=false;rebuildWidgets();}));
        atlasButton(172,145,18,18,172,145,tr("targets.state",Component.translatable("create_battle_creatures.ui."+(TargetMarks.visible?"show":"hide"))),()->{TargetMarks.visible=!TargetMarks.visible;rebuildWidgets();});
        atlasButton(201,145,18,18,201,145,tr("save_close"),this::onClose);
        if(editing&&state.getBoolean("Sable")){
            var mode=new ReconStationButton(leftPos+98,topPos+145,patrolData(selected).getBoolean("Fixed")?com.simibubi.create.foundation.gui.AllIcons.I_CENTERED:com.simibubi.create.foundation.gui.AllIcons.I_ATTACHED);
            CreateUiControls.setTooltip(mode,uiText(patrolData(selected).getBoolean("Fixed")?"patrol.fixed":"patrol.escort"),uiText("patrol.switch_hint"));
            mode.active=occupied(selected)&&patrolData(selected).hasUUID("EditToken");mode.withCallback(this::switchPatrolMode);controls.add(addRenderableWidget(mode));
        }
        if(editing){
            channels=new ReconStationButton(leftPos+118,topPos+145,
                (g,x,y)->g.blit(ResourceLocation.parse("minecraft:textures/item/redstone.png"),x,y,0f,0f,16,16,16,16));
            channels.setToolTip(Component.literal(tr("bat.channels",selected+1)));channels.withCallback(()->setAlarmEditor(true));controls.add(addRenderableWidget(channels));
        }

        scoutControls.add(atlasButton(EDIT_X,EDIT_Y,EDIT_W,EDIT_H,editing?225:EDIT_X,editing?229:EDIT_Y,tr(editing?"map.exit_discard":"route.edit"),()->{if(editing)finishRouteEditing(false);else {editing=true;send("BEGIN_EDIT",0,"",0,0);}draggingPoint=-1;panning=false;rebuildWidgets();}));
        syncControls();
    }

    private static Component uiText(String key,Object...args){return Component.translatable("create_battle_creatures.ui."+key,args);}
    private static String tr(String key,Object...args){return uiText(key,args).getString();}
    private void setAlarmEditor(boolean open){
        if(open&&!occupied(selected))return;
        if(!open&&!menu.getCarried().isEmpty()){

            for(int pass=0;pass<2&&!menu.getCarried().isEmpty();pass++)for(int index=4;index<menu.slots.size()&&!menu.getCarried().isEmpty();index++){
                int target=pass==0?alarmSourceSlot:index;
                if(target<4||target>=menu.slots.size())continue;
                var slot=menu.slots.get(target);var carried=menu.getCarried();var current=slot.getItem();
                if(slot.mayPlace(carried)&&(current.isEmpty()||ItemStack.isSameItemSameComponents(current,carried)&&current.getCount()<slot.getMaxStackSize(carried)))
                    minecraft.gameMode.handleInventoryMouseClick(menu.containerId,target,0,net.minecraft.world.inventory.ClickType.PICKUP,minecraft.player);
                if(pass==0)break;
            }
            if(!menu.getCarried().isEmpty()){
                minecraft.player.displayClientMessage(Component.translatable("create_battle_creatures.ui.alarm.return_items"),true);return;
            }
        }
        alarmEditor=open;renaming=false;draggingPoint=-1;panning=false;rebuildWidgets();
    }
    @Override protected void slotClicked(net.minecraft.world.inventory.Slot slot,int index,int button,net.minecraft.world.inventory.ClickType type){
        if(alarmEditor&&slot!=null&&index>=4&&menu.getCarried().isEmpty())alarmSourceSlot=index;
        super.slotClicked(slot,index,button,type);
    }
    private ReconStationButton atlasButton(int x,int y,int w,int h,int u,int v,String title,Runnable action){
        var button=new ReconStationButton(leftPos+x,topPos+y,w,h,u,v);button.setToolTip(Component.literal(title));button.withCallback(action);controls.add(addRenderableWidget(button));
        return button;
    }

    private com.simibubi.create.foundation.gui.widget.IconButton control(int x,int y,net.createmod.catnip.gui.element.ScreenElement icon,String title,Runnable action){
        var button=CreateUiControls.button(leftPos+x,topPos+y,icon,title,action);controls.add(addRenderableWidget(button));return button;
    }
    private com.simibubi.create.foundation.gui.widget.IconButton control(int x,int y,net.createmod.catnip.gui.element.ScreenElement icon,Runnable action,Component... lines){
        var button=CreateUiControls.button(leftPos+x,topPos+y,icon,action,lines);controls.add(addRenderableWidget(button));return button;
    }
    private void atlasControl(int x,int y,int u,int v,boolean formation,String title,Runnable action){
        control(x,y,(g,gx,gy)->{if(formation)formationSprite(g,gx,gy,u+1,v+1,16,16);else sprite(g,gx,gy,u+1,v+1,16,16);},title,action);
    }
    private void changeFormationCount(int delta){
        if(availableTypes.isEmpty())return;
        String type=availableTypes.get(support.getState()).id();int count=formationEntries().stream().filter(e->e.getString("Type").equals(type)).mapToInt(e->e.getInt("Count")).findFirst().orElse(0);
        send("FORM_COUNT",count+delta,type,0,0);
    }

    private void send(String action, int value, String text, int x, int z) {
        if(!occupied(selected)&&!Set.of("ADDRESS","POWER","REFRESH","CLOSE","SELECT","PAN","FOLLOW","BEGIN_EDIT","END_EDIT").contains(action))return;
        if(action.equals("PRIORITY"))scout().putInt("Priority",value);
        if(action.equals("TIME")){scout().putBoolean("Once",false);scout().putInt("Promise",value);}
        if(action.equals("ONCE"))scout().putBoolean("Once",value!=0);
        if(action.startsWith("FORM_")){
            if(!formationView)return;
            var f=formation();
            if(action.equals("FORM_COUNT")){var entries=f.getList("Units",Tag.TAG_COMPOUND);CompoundTag existing=null;for(var raw:entries)if(((CompoundTag)raw).getString("Type").equals(text))existing=(CompoundTag)raw;int current=existing==null?0:existing.getInt("Count");int limit=Math.min(64,state.getCompound("Available").getInt(text));if(value>current&&value>limit)return;if(value<=0){if(existing!=null)entries.remove(existing);}else if(existing!=null)existing.putInt("Count",value);else if(entries.size()<18){var entry=new CompoundTag();entry.putString("Type",text);entry.putInt("Count",value);entries.add(entry);}f.put("Units",entries);}
            if(action.equals("FORM_PATROL"))f.putBoolean("FollowPatrol",value!=0);
            if(action.equals("FORM_POLICY"))f.putBoolean("Incomplete",value==0);
            if(action.equals("FORM_NAME")){String name=text.strip();if(!name.isEmpty()&&name.length()<=32&&name.codePoints().noneMatch(Character::isISOControl)){f.putString("Name",name);f.putBoolean("AutomaticName",false);}}
            return;
        }
        if(action.equals("POINT")||action.equals("UNDO")||action.equals("CLEAR")){
            if(!editing)return;
            var route=currentRoute();
            if(action.equals("CLEAR"))route.clear();
            else if(action.equals("UNDO")){if(!route.isEmpty())route.remove(route.size()-1);}
            else if(route.size()<Math.max(1,state.getInt("MaxRoutePoints"))&&(double)x*x+(double)z*z<=Math.pow(state.getDouble("Radius"),2)){
                var point=new CompoundTag();point.putInt("X",x);point.putInt("Z",z);route.add(point);
            }
            return;
        }
        PacketDistributor.sendToServer(new StationUi.Action(menu.pos, action, selected, value, text, x, z));
    }

    private CompoundTag patrolData(int slot){
        if(editing){var live=state.getList("EditFrames",Tag.TAG_COMPOUND).getCompound(slot);if(live.hasUUID("EditToken"))return draft.patrol(slot,live);}
        return state.getList("Scouts",Tag.TAG_COMPOUND).getCompound(slot).getCompound("Patrol");
    }
    private ListTag currentRoute(){var p=patrolData(selected);return p.getList(p.getBoolean("Fixed")?"FixedRoute":"EscortRoute",Tag.TAG_COMPOUND);}
    private double[] routeFrame(int slot){
        var p=patrolData(slot);boolean fixed=p.getBoolean("Fixed");
        if(editing&&p.hasUUID("EditToken"))return new double[]{p.getDouble(fixed?"FixedX":"EscortX"),p.getDouble(fixed?"FixedZ":"EscortZ"),fixed?0:p.getDouble("EscortHeading")};
        return new double[]{p.getDouble("CenterX"),p.getDouble("CenterZ"),p.getDouble("Heading")};
    }
    private double[] routeWorld(int slot,double x,double z){var f=routeFrame(slot);double c=Math.cos(f[2]),sn=Math.sin(f[2]);return new double[]{f[0]+c*x-sn*z,f[1]+sn*x+c*z};}
    private double[] routeLocal(double x,double z){var f=routeFrame(selected);double c=Math.cos(f[2]),sn=Math.sin(f[2]);x-=f[0];z-=f[1];return new double[]{c*x+sn*z,-sn*x+c*z};}
    private void centerMap(){viewport.reset();send("FOLLOW",patrolData(selected).getBoolean("Fixed")?1:0,"",0,0);}
    private void switchPatrolMode(){
        var p=patrolData(selected);if(!p.hasUUID("EditToken"))return;
        if(!p.getBoolean("Fixed")&&!p.getBoolean("Anchored")){
            var route=currentRoute();var converted=new ListTag();
            for(int i=0;i<route.size();i++){
                double x=route.getCompound(i).getInt("X"),z=route.getCompound(i).getInt("Z");
                var w=routeWorld(selected,x,z);int ix=(int)Math.round(w[0]-p.getDouble("FixedX")),iz=(int)Math.round(w[1]-p.getDouble("FixedZ"));double limit=state.getDouble("Radius");
                if(Math.hypot(ix,iz)>limit){double length=Math.hypot(ix,iz);ix=(int)(ix*limit/length);iz=(int)(iz*limit/length);}
                var point=new CompoundTag();point.putInt("X",ix);point.putInt("Z",iz);converted.add(point);
            }
            p.put("FixedRoute",converted);p.putBoolean("Anchored",true);
        }
        p.putBoolean("Fixed",!p.getBoolean("Fixed"));draggingPoint=-1;centerMap();rebuildWidgets();
    }
    private void submit(int slot,String kind,CompoundTag data){if(occupied(slot))PacketDistributor.sendToServer(new StationUi.Edit(menu.pos,menu.containerId,slot,kind,data));}
    private void finishRouteEditing(boolean confirm){
        if(!editing)return;
        var changes=draft.finishPatrols();draft.finishRoutes();editing=false;
        if(confirm)changes.forEach((slot,data)->submit(slot,"PATROL",data));
        send("END_EDIT",0,"",0,0);
    }
    private void finishFormation(boolean confirm){
        if(confirm&&renaming)finishAddress();
        var data=draft.finishFormation(confirm);
        if(data!=null){scout().put("Formation",data.copy());submit(selected,"FORMATION",data);}
        formationView=false;renaming=false;rebuildWidgets();
    }

    @Override protected void containerTick() {
        super.containerTick();
        if(time!=null)time.tick();
        if(support!=null)support.tick();
    }

    private static boolean inside(double x, double y, int bx, int by, int width, int height) {
        return x >= bx && x < bx + width && y >= by && y < by + height;
    }

    private void sprite(GuiGraphics graphics, int x, int y, int u, int v, int width, int height) {
        graphics.blit(TEXTURE, x, y, (float) u, (float) v, width, height, 256, 252);
    }

    private void text(GuiGraphics graphics, String text, int x, int y, int color) {
        graphics.drawString(font, text, x, y, color, false);
    }

    private void label(GuiGraphics g,String value,int x,int textY,int width,int color){
        String visible=font.plainSubstrByWidth(value,width-1);
        g.drawString(font,visible,x+(width-font.width(visible))/2,textY,color,true);
    }

    private void line(GuiGraphics graphics, int x0, int y0, int x1, int y1, int color) {

        double[] clip={0,1};double vx=(double)x1-x0,vy=(double)y1-y0;
        if(!clipLine(-vx,x0-MAP_X,clip)||!clipLine(vx,MAP_X+MAP_W-1-x0,clip)||!clipLine(-vy,y0-MAP_Y,clip)||!clipLine(vy,MAP_Y+MAP_H-1-y0,clip))return;
        int endX=(int)Math.round(x0+vx*clip[1]),endY=(int)Math.round(y0+vy*clip[1]);
        x0=(int)Math.round(x0+vx*clip[0]);y0=(int)Math.round(y0+vy*clip[0]);x1=endX;y1=endY;
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, error = dx + dy;
        while (true) {
            graphics.fill(x0, y0, x0 + 1, y0 + 1, color);
            if (x0 == x1 && y0 == y1) return;
            int next = 2 * error;
            if (next >= dy) { error += dy; x0 += sx; }
            if (next <= dx) { error += dx; y0 += sy; }
        }
    }
    private static boolean clipLine(double p,double q,double[] range){
        if(Math.abs(p)<1e-10)return q>=0;double r=q/p;
        if(p<0){if(r>range[1])return false;range[0]=Math.max(range[0],r);}else{if(r<range[0])return false;range[1]=Math.min(range[1],r);}return true;
    }

    private boolean mapChunkLoaded(int pixel){
        int px=pixel%ScoutMapData.SIZE,pz=pixel/ScoutMapData.SIZE;
        int x=(int)Math.floor(mapCenterX)+(int)Math.floor(((px+.5)/ScoutMapData.SIZE*2-1)*mapRadius);
        int z=(int)Math.floor(mapCenterZ)+(int)Math.floor(((pz+.5)/ScoutMapData.SIZE*2-1)*mapRadius);
        return loadedMapSet.contains(((x>>4)&0xffffffffL)|(((z>>4)&0xffffffffL)<<32));
    }
    private void uploadMap() {
        if(!mapDirty)return;mapDirty=false;
        if(mapTexture!=null)minecraft.getTextureManager().release(mapTexture);
        var image=new com.mojang.blaze3d.platform.NativeImage(ScoutMapData.SIZE,ScoutMapData.SIZE,false);
        for(int i=0;i<map.length;i++){
            int color=map[i];
            if(color==0)color=((i%ScoutMapData.SIZE/8+i/ScoutMapData.SIZE/8)%2==0?0xff292a2c:0xff323335);
            else if(!mapChunkLoaded(i))color=0xff000000|((color&0xfefefe)>>>1);
            image.setPixelRGBA(i%ScoutMapData.SIZE,i/ScoutMapData.SIZE,(color&0xff00ff00)|((color>>>16)&255)|((color&255)<<16));
        }
        var texture=new net.minecraft.client.renderer.texture.DynamicTexture(image);
        mapTexture=minecraft.getTextureManager().register("bionic_station_map",texture);texture.setFilter(false,false);
    }

    @Override public void renderBackground(GuiGraphics graphics, int mx, int my, float partial) {
        renderBg(graphics, partial, mx, my);
    }
    @Override protected void renderLabels(GuiGraphics graphics, int mx, int my) { }

    @Override protected void renderBg(GuiGraphics graphics, float partial, int mx, int my) {
        hover=null;
        for(var control:controls)control.visible=!alarmEditor;
        if(alarmConfirm!=null)alarmConfirm.visible=alarmEditor;
        double x=mx-leftPos,y=my-topPos;
        if(alarmEditor){renderAlarm(graphics,x,y);return;}
        if(formationView){renderFormation(graphics,x,y);return;}
        graphics.pose().pushPose();graphics.pose().translate(leftPos,topPos,0);
        graphics.blit(BACKGROUND,0,0,0f,0f,234,169,234,238);
        String title=font.plainSubstrByWidth(net.jucent.createbattlecreatures.DisplayNames.component(state.getString("Address")).getString(),194);
        if(!renaming){
            int pencil=CreateUiControls.nameX(226,font.width(title),address.getWidth())+font.width(title)+5;
            boolean over=inside(x,y,pencil+2,3,9,9);
            editX=CreateUiControls.name(graphics,font,title,0,0,226,address.getWidth(),(g,gx,gy)->g.blit(ADDRESS_BUTTON,gx+2,gy+2,0f,0f,9,9,9,9));
            if(over)hover=tr("address.edit");
        }
        drawMap(graphics,x,y);

        String name=occupied(selected)?net.jucent.createbattlecreatures.DisplayNames.component(formation().getString("Name")).getString():"/";
        String status=tr("formation_state."+scout().getString("FormationState"));
        if(!scout().contains("FormationState"))status=tr("formation_state.waiting");
        if("EMPTY".equals(scout().getString("Stage")))status=tr("map.empty");
        label(graphics,name,INFO_X,NAME_LINE-9,INFO_W,LABEL_COLOR);
        label(graphics,status,INFO_X,STATUS_LINE-9,INFO_W,LABEL_COLOR);
        if(inside(x,y,161,64,60,14))hover=tr("map.formation")+"\n"+name;
        if(inside(x,y,161,82,60,14)){hover=status;String key="create_battle_creatures.ui.formation_state."+scout().getString("FormationState")+".hint";if(net.minecraft.client.resources.language.I18n.exists(key))hover+="\n"+Component.translatable(key).getString();}
        int priority=scout().getInt("Priority");
        for(int i=0;i<3;i++)mainSprite(graphics,164+i*18,110,occupied(selected)&&i==priority?new int[]{200,162,181}[i]:143,232,18,6);
        if(!editing)renderDispatch(graphics,x,y);
        if(inside(x,y,172,145,18,18))hover=tr("targets.state",Component.translatable("create_battle_creatures.ui."+(TargetMarks.visible?"show":"hide")));
        for(int i=0;i<4;i++){
            var data=state.getList("Scouts",Tag.TAG_COMPOUND).getCompound(i);
            String tip=tr("map.bat",i+1)+"\n"+("EMPTY".equals(data.getString("Stage"))?tr("map.empty"):Component.translatable("create_battle_creatures.ui.bat.health",i+1,String.format(Locale.ROOT,"%.2f / 8.00",Math.max(0,data.getInt("Health"))/100.0),data.getInt("Targets")).getString()+"\n"+tr("bat.alarm",i+1));
            var tooltip=controls.get(i).getToolTip();tooltip.clear();for(String line:tip.split("\n"))tooltip.add(Component.literal(line));
        }
        graphics.pose().popPose();
    }

    private void renderAlarm(GuiGraphics g,double mx,double my){
        g.pose().pushPose();g.pose().translate(leftPos,topPos,0);
        g.blit(ALARM_BACKGROUND,ALARM_X,0,0f,0f,135,85,135,85);
        text(g,tr("bat.number",selected+1),ALARM_X+(125-font.width(tr("bat.number",selected+1)))/2,3,0xffe1d1ae);
        for(int i=0;i<2;i++){
            int x=82+i*39;g.blit(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"textures/gui/alarm_"+(i==0?"red":"blue")+".png"),x,ALARM_SAMPLE_Y,0f,0f,20,20,20,20);
            String key="Frequency"+(i+1);var stack=minecraft.level==null?ItemStack.EMPTY:ItemStack.parseOptional(minecraft.level.registryAccess(),scout().getCompound(key));
            if(!stack.isEmpty())g.renderItem(stack,x+2,ALARM_SAMPLE_Y+2);
            if(inside(mx,my,x,ALARM_SAMPLE_Y,20,20))hover=(stack.isEmpty()?"":stack.getHoverName().getString()+"\n")+tr("alarm.sample_hint");
        }
        var inventoryTexture=ResourceLocation.parse("create:textures/gui/player_inventory.png");
        if(compactInventory){g.blit(inventoryTexture,ALARM_INVENTORY_X,ALARM_INVENTORY_Y,0f,0f,176,3,256,256);g.blit(inventoryTexture,ALARM_INVENTORY_X,ALARM_INVENTORY_Y+3,0f,17f,176,83,256,256);g.blit(inventoryTexture,ALARM_INVENTORY_X+40,ALARM_INVENTORY_Y+84,80f,98f,32,2,256,256);}
        else{g.blit(inventoryTexture,ALARM_INVENTORY_X,ALARM_INVENTORY_Y,0f,0f,176,100,256,256);g.blit(inventoryTexture,ALARM_INVENTORY_X+40,ALARM_INVENTORY_Y+98,80f,98f,32,2,256,256);}
        g.pose().popPose();
    }

    private void mainSprite(GuiGraphics g,int x,int y,int u,int v,int w,int h){g.blit(MAIN,x,y,(float)u,(float)v,w,h,234,238);}
    private void renderDispatch(GuiGraphics g,double x,double y){

        sprite(g,7,145,7,145,137,18);
        var configured=formationEntries();String type=configured.isEmpty()?types.get(0).id():configured.get(0).getString("Type");
        g.renderItem(net.jucent.createbattlecreatures.assembly.AssemblyStacks.support(type),24,146);
        String responding=Integer.toString(scout().getInt("Responding"));g.drawString(font,responding,40-font.width(responding),154,0xffffffff,true);

        String name=occupied(selected)?net.jucent.createbattlecreatures.DisplayNames.component(formation().getString("Name")).getString():"/";label(g,name,49,150,52,LABEL_COLOR);
        String promise=!occupied(selected)||time.getState()==0?"/":time.getState()+"s";

        label(g,promise,108,150,35,LABEL_COLOR);
        if(inside(x,y,49,145,52,18))hover=tr("map.formation")+"\n"+name;
        if(inside(x,y,23,145,18,18)){int needed=scout().getInt("Needed");hover=tr("dispatch.count",scout().getInt("Responding"),needed);if(needed>0)hover+=scout().getBoolean("DispatchCapped")?tr("dispatch.capped"):scout().contains("DispatchReady")?tr("dispatch.ready",scout().getInt("DispatchReady"),needed):tr("dispatch.wait_ready");}
        if(inside(x,y,107,145,37,18))hover=tr("duration.hint");
    }

    @Override public void render(GuiGraphics graphics, int mx, int my, float partial) {
        graphics.fill(0, 0, width, height, 0x66000000);
        super.render(graphics, mx, my, partial);
        if (renaming) address.render(graphics, mx, my, partial);
        renderTooltip(graphics, mx, my);
        if(alarmEditor&&alarmConfirm!=null&&CreateUiControls.tooltip(graphics,font,List.of(alarmConfirm),mx,my))return;
        if(CreateUiControls.tooltip(graphics,font,controls,mx,my))return;
        if(formationView&&inside(mx-leftPos,my-topPos,55,66,82,18))graphics.renderTooltip(font,support.getToolTip(),Optional.empty(),mx,my);
        else if (hover != null) graphics.renderComponentTooltip(font,Arrays.stream(hover.split("\n")).<Component>map(Component::literal).toList(),mx,my);
    }

    private void finishAddress() {
        send(formationView?"FORM_NAME":"ADDRESS", 0, address.getValue(), 0, 0);
        renaming = false;
        address.setVisible(false);
        address.setFocused(false);
        setFocused(null);
    }

    private boolean click() {
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
            net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
        return true;
    }

    @Override public boolean mouseClicked(double mx,double my,int button){
        double x=mx-leftPos,y=my-topPos;
        if(formationView)return formationClick(mx,my,button,x,y);
        if(alarmEditor){
            if(alarmConfirm!=null&&alarmConfirm.mouseClicked(mx,my,button))return true;
            for(int i=0;i<2;i++)if(button<=1&&inside(x,y,82+i*39,ALARM_SAMPLE_Y,20,20)){if(button==1||!menu.getCarried().isEmpty())chooseAlarm(i,button==1?ItemStack.EMPTY:menu.getCarried());return click();}
            return super.mouseClicked(mx,my,button);
        }
        if(renaming){if(address.mouseClicked(mx,my,button))return true;finishAddress();}
        if(button==0&&inside(x,y,editX+2,3,9,9)){
            renaming=true;address.setValue(net.jucent.createbattlecreatures.DisplayNames.component(state.getString("Address")).getString());address.setVisible(true);address.setFocused(true);setFocused(address);return click();
        }
        for(var control:controls)if(control.mouseClicked(mx,my,button))return true;
        if(inside(x,y,MAP_X,MAP_Y,MAP_W,MAP_H))return mapClick(x-MAP_X,y-MAP_Y,button);
        return super.mouseClicked(mx,my,button);
    }

    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy){
        if(alarmEditor)return true;
        double x=mx-leftPos,y=my-topPos;
        if(formationView){int cell=formationCell(x,y);var entries=formationEntries();if(cell>=0&&cell<entries.size()){var entry=entries.get(cell);send("FORM_COUNT",entry.getInt("Count")+(dy>0?1:-1),entry.getString("Type"),0,0);return true;}if(inside(x,y,55,66,82,18)&&!availableTypes.isEmpty())return support.mouseScrolled(x,y,dx,dy);return super.mouseScrolled(mx,my,dx,dy);}
        if(inside(x,y,MAP_X,MAP_Y,MAP_W,MAP_H)){if(dy!=0)zoomMap(dy>0?1.25:1/1.25,x-MAP_X,y-MAP_Y);return true;}
        if(!editing&&occupied(selected)&&inside(x,y,107,145,37,18))return time.mouseScrolled(x,y,dx,dy);
        return super.mouseScrolled(mx,my,dx,dy);
    }

    @Override public boolean mouseReleased(double mx,double my,int button){
        draggingPoint=-1;panning=false;
        if(alarmEditor&&button==0&&!menu.getCarried().isEmpty())for(int i=0;i<2;i++)if(inside(mx-leftPos,my-topPos,82+i*39,ALARM_SAMPLE_Y,20,20)){chooseAlarm(i,menu.getCarried());break;}
        return super.mouseReleased(mx,my,button);
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers){
        if(alarmEditor){if(key==256){setAlarmEditor(false);return true;}return super.keyPressed(key,scan,modifiers);}
        if(renaming){
            if(key==257||key==335){finishAddress();return true;}
            if(key==256){renaming=false;address.setVisible(false);address.setFocused(false);setFocused(null);return true;}
            address.keyPressed(key,scan,modifiers);return true;
        }
        if(formationView&&key==256){finishFormation(false);return true;}
        if(editing&&key==256){finishRouteEditing(false);rebuildWidgets();return true;}
        return super.keyPressed(key,scan,modifiers);
    }

    private void zoomMap(double factor,double px,double pz){viewport.zoom(factor,px,pz,MAP_W,MAP_H,mapRadius);}
    private void drawMap(GuiGraphics g,double mx,double my){
        uploadMap();
        int x=MAP_X,y=MAP_Y;
        g.fill(x,y,x+MAP_W,y+MAP_H,0xff292a2c);
        if(mapTexture!=null){
            double half=viewport.half(mapRadius),halfZ=viewport.halfZ(MAP_W,MAP_H,mapRadius);
            float u=(float)(((viewport.x-half)/mapRadius+1)*ScoutMapData.SIZE/2),v=(float)(((viewport.z-halfZ)/mapRadius+1)*ScoutMapData.SIZE/2);
            g.blit(mapTexture,x,y,MAP_W,MAP_H,u,v,Math.max(1,(int)Math.round(ScoutMapData.SIZE/viewport.zoom)),Math.max(1,(int)Math.round(ScoutMapData.SIZE/viewport.zoom*MAP_H/MAP_W)),ScoutMapData.SIZE,ScoutMapData.SIZE);
        }
        g.enableScissor(leftPos+x,topPos+y,leftPos+x+MAP_W,topPos+y+MAP_H);
        double radius=state.getDouble("Radius");var selectedFrame=routeFrame(selected);
        int cx=mapPixelX(selectedFrame[0]),cz=mapPixelZ(selectedFrame[1]);
        ring(g,cx,cz,radius/viewport.half(mapRadius)*MAP_W/2,0xffe4dfce);
        for(int slot=0;slot<4;slot++){
            var data=state.getList("Scouts",Tag.TAG_COMPOUND).getCompound(slot);if(data.getString("Stage").equals("EMPTY"))continue;
            var p=patrolData(slot);var route=p.getList(p.getBoolean("Fixed")?"FixedRoute":"EscortRoute",Tag.TAG_COMPOUND);
            int color=ROUTE_COLORS[slot];if(slot!=selected)color=0xff000000|((color&0xfefefe)>>>1);
            int count=route.size(),firstX=0,firstZ=0,lastX=0,lastZ=0;
            for(int i=0;i<count;i++){
                double wx=route.getCompound(i).getInt("X"),wz=route.getCompound(i).getInt("Z");
                var w=routeWorld(slot,wx,wz);int px=mapPixelX(w[0]),pz=mapPixelZ(w[1]);if(i==0){firstX=px;firstZ=pz;}else line(g,lastX,lastZ,px,pz,color);
                g.fill(px-1,pz-1,px+2,pz+2,color);if(editing&&slot==selected)text(g,Integer.toString(i+1),px+3,pz-5,color);lastX=px;lastZ=pz;
            }
            if(count>1)line(g,lastX,lastZ,firstX,firstZ,color);
            String stage=data.getString("Stage");if(!stage.isEmpty()&&!stage.equals("DOCKED")){
                int px=mapPixelX(data.getDouble("X")),pz=mapPixelZ(data.getDouble("Z"));g.fill(px-2,pz-2,px+3,pz+3,color);if(slot==selected)ring(g,px,pz,state.getDouble("Vision")/viewport.half(mapRadius)*MAP_W/2,color);
            }
        }
        int portX=mapPixelX(state.getDouble("PortX")),portZ=mapPixelZ(state.getDouble("PortZ"));
        int edgeX=Math.max(x+3,Math.min(x+MAP_W-4,portX)),edgeZ=Math.max(y+3,Math.min(y+MAP_H-4,portZ));
        g.fill(edgeX-2,edgeZ-2,edgeX+3,edgeZ+3,0xff191919);g.fill(edgeX-1,edgeZ-1,edgeX+2,edgeZ+2,0xffeeeeee);
        if(portX!=edgeX||portZ!=edgeZ){double length=Math.hypot(portX-edgeX,portZ-edgeZ);line(g,edgeX,edgeZ,edgeX+(int)Math.round((portX-edgeX)/length*5),edgeZ+(int)Math.round((portZ-edgeZ)/length*5),0xffeeeeee);}
        g.disableScissor();text(g,"N",x+MAP_W-9,y+3,0xffeeeeee);
        if(inside(mx,my,x,y,MAP_W,MAP_H)&&!inside(mx,my,EDIT_X,EDIT_Y,EDIT_W,EDIT_H)){
            double wx=viewport.worldX(mx-x,MAP_W,mapRadius),wz=viewport.worldZ(my-y,MAP_W,MAP_H,mapRadius);
            int px=Math.max(0,Math.min(ScoutMapData.SIZE-1,(int)((wx/mapRadius+1)*ScoutMapData.SIZE/2))),pz=Math.max(0,Math.min(ScoutMapData.SIZE-1,(int)((wz/mapRadius+1)*ScoutMapData.SIZE/2)));
            hover=tr("map.position",(int)Math.round(mapCenterX+wx),(int)Math.round(mapCenterZ+wz));
            if(map[pz*ScoutMapData.SIZE+px]==0)hover+="\n"+tr("map.unknown");else if(!mapChunkLoaded(pz*ScoutMapData.SIZE+px))hover+="\n"+tr("map.unloaded");
            hover+="\n"+tr(editing?"map.editing":"map.browse");
            if(state.getBoolean("Sable")&&occupied(selected)&&(patrolData(selected).getBoolean("Fixed")||state.getBoolean("PortOnStructure")))hover+="\n"+tr(patrolData(selected).getBoolean("Fixed")?"patrol.fixed":"patrol.escort");
        }
    }
    private int mapPixelX(double world){return MAP_X+(int)Math.round(viewport.pixelX(world-mapCenterX,MAP_W,mapRadius));}
    private int mapPixelZ(double world){return MAP_Y+(int)Math.round(viewport.pixelZ(world-mapCenterZ,MAP_W,MAP_H,mapRadius));}
    private void ring(GuiGraphics g,int x,int z,double radius,int color){int lastX=x+(int)Math.round(radius),lastZ=z;for(int i=1;i<=96;i++){double a=i*Math.PI*2/96;int px=x+(int)Math.round(Math.cos(a)*radius),pz=z+(int)Math.round(Math.sin(a)*radius);line(g,lastX,lastZ,px,pz,color);lastX=px;lastZ=pz;}}
    private boolean mapClick(double px,double py,int button){
        if((!editing&&button==0)||button==2){panning=true;send("PAN",0,"",0,0);return true;}
        if(!editing||button>1||!patrolData(selected).hasUUID("EditToken"))return true;
        var route=currentRoute();var local=routeLocal(mapCenterX+viewport.worldX(px,MAP_W,mapRadius),mapCenterZ+viewport.worldZ(py,MAP_W,MAP_H,mapRadius));double wx=local[0],wz=local[1];
        int nearest=-1;double distance=6*2*viewport.half(mapRadius)/MAP_W;
        for(int i=0;i<route.size();i++){var point=route.getCompound(i);double d=Math.hypot(point.getInt("X")-wx,point.getInt("Z")-wz);if(d<distance){nearest=i;distance=d;}}
        if(button==1){if(nearest>=0)route.remove(nearest);else send("UNDO",0,"",0,0);}else if(nearest>=0)draggingPoint=nearest;else send("POINT",0,"",(int)Math.round(wx),(int)Math.round(wz));
        return true;
    }
    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy){
        if(!formationView&&!alarmEditor){
            if(panning){viewport.pan(dx,dy,MAP_W,MAP_H,mapRadius);return true;}
            if(editing&&draggingPoint>=0){var local=routeLocal(mapCenterX+viewport.worldX(mx-leftPos-MAP_X,MAP_W,mapRadius),mapCenterZ+viewport.worldZ(my-topPos-MAP_Y,MAP_W,MAP_H,mapRadius));int x=(int)Math.round(local[0]),z=(int)Math.round(local[1]);var route=currentRoute();if(draggingPoint<route.size()&&(double)x*x+(double)z*z<=Math.pow(state.getDouble("Radius"),2)){var point=route.getCompound(draggingPoint);point.putInt("X",x);point.putInt("Z",z);}return true;}
        }
        return super.mouseDragged(mx,my,button,dx,dy);
    }

    private CompoundTag formation(){return formationView?draft.formation():scout().getCompound("Formation");}
    private List<CompoundTag> formationEntries(){var entries=new ArrayList<CompoundTag>();for(var raw:formation().getList("Units",Tag.TAG_COMPOUND))entries.add((CompoundTag)raw);return entries;}
    private static int formationCell(double x,double y){return inside(x,y,24,23,162,36)?((int)y-23)/18*9+((int)x-24)/18:-1;}
    private void formationSprite(GuiGraphics g,int x,int y,int u,int v,int w,int h){g.blit(ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"textures/gui/formation.png"),x,y,(float)u,(float)v,w,h,227,121);}
    private ItemStack typeItem(String id){return types.stream().filter(t->t.id().equals(id)).findFirst().map(t->net.jucent.createbattlecreatures.assembly.AssemblyStacks.support(t.id())).orElse(ItemStack.EMPTY);}
    private void renderFormation(GuiGraphics g,double x,double y){
        hover=null;g.pose().pushPose();g.pose().translate(leftPos,topPos,0);
        formationSprite(g,0,0,0,0,210,91);formationSprite(g,0,91,0,91,218,30);
        var inventoryTexture=ResourceLocation.parse("create:textures/gui/player_inventory.png");
        if(compactInventory){g.blit(inventoryTexture,21,120,0f,17f,176,54,256,256);g.blit(inventoryTexture,21,174,0f,75f,176,18,256,256);}
        else{g.blit(inventoryTexture,21,121,0f,0f,176,100,256,256);g.blit(inventoryTexture,61,219,80f,98f,32,2,256,256);}
        String title=font.plainSubstrByWidth(renaming?address.getValue():net.jucent.createbattlecreatures.DisplayNames.component(formation().getString("Name")).getString(),170);
        if(!renaming){editX=CreateUiControls.name(g,font,title,0,0,210,address.getWidth(),(graphics,gx,gy)->formationSprite(graphics,gx,gy,214,1,13,13));if(inside(x,y,editX,1,13,13))hover=Component.translatable("create_battle_creatures.ui.squad.edit_name").getString();}
        var entries=formationEntries();for(int i=0;i<entries.size();i++){var entry=entries.get(i);int sx=25+i%9*18,sy=24+i/9*18;String type=entry.getString("Type");var item=typeItem(type);g.renderItem(item,sx,sy);g.renderItemDecorations(font,item,sx,sy,Integer.toString(entry.getInt("Count")));if(formationCell(x,y)==i)hover=item.getHoverName().getString()+(" · "+Component.translatable("create_battle_creatures.ui.squad.count_hint").getString())+formationStatus(type,entry.getInt("Count"));}
        if(!availableTypes.isEmpty()){var type=availableTypes.get(support.getState());var item=typeItem(type.id());g.renderItem(item,30,67);g.renderItemDecorations(font,item,30,67,Integer.toString(state.getCompound("Available").getInt(type.id())));text(g,font.plainSubstrByWidth(Component.translatable(type.translation()).getString(),74),59,71,0xff404040);}
        int policy=formation().getBoolean("Incomplete")?0:1;for(int i=0;i<2;i++)policyButtons[i].green=i==policy;
        boolean follow=formation().getBoolean("FollowPatrol");
        formationModes[0].green=!follow;formationModes[1].green=follow;
        text(g,font.plainSubstrByWidth(tr(follow?"squad.follow_patrol":"squad.port_requests"),74),109,102,LABEL_COLOR);
        g.pose().popPose();
    }
    private String formationStatus(String type,int wanted){
        var counts=state.getCompound("FormationStatus").getCompound(type);var tip=new StringBuilder();
        int owned=state.getCompound("Available").getInt(type);
        if(wanted>owned)tip.append("\n").append(Component.translatable("create_battle_creatures.ui.network.missing",wanted-owned).getString());
        for(String phase:new String[]{"approach","resupplying"})if(counts.getInt(phase)>0)tip.append(phase.equals("approach")?("\n"+Component.translatable("create_battle_creatures.ui.approach").getString()+" ×"):("\n"+Component.translatable("create_battle_creatures.ui.resupplying").getString()+" ×")).append(counts.getInt(phase));
        for(String reason:new String[]{"damaged","components","service","supplies"})if(counts.getInt("deploy_"+reason)>0)tip.append("\n").append(Component.translatable("create_battle_creatures.deploy."+reason).getString()).append(" ×").append(counts.getInt("deploy_"+reason));
        for(String reason:new String[]{"ammo","fluid","energy"})if(counts.getInt("supply_"+reason)>0)tip.append(switch(reason){case "ammo"->("\n"+Component.translatable("create_battle_creatures.ui.supply.ammo").getString()+" ×");case "fluid"->("\n"+Component.translatable("create_battle_creatures.ui.supply.fluid").getString()+" ×");default->("\n"+Component.translatable("create_battle_creatures.ui.supply.energy").getString()+" ×");}).append(counts.getInt("supply_"+reason));
        return tip.toString();
    }
    private boolean formationClick(double mx,double my,int button,double x,double y){
        if(renaming){if(address.mouseClicked(mx,my,button))return true;finishAddress();}
        if(inside(x,y,editX,1,13,13)){renaming=true;address.setMaxLength(32);address.setValue(net.jucent.createbattlecreatures.DisplayNames.component(formation().getString("Name")).getString());address.setVisible(true);address.setFocused(true);setFocused(address);return click();}
        var entries=formationEntries();int cell=formationCell(x,y);if(cell>=0){if(cell<entries.size()&&button==0&&hasShiftDown())send("FORM_COUNT",0,entries.get(cell).getString("Type"),0,0);return true;}
        if(y<121){for(var control:controls)if(control.mouseClicked(mx,my,button))return true;return true;}
        return super.mouseClicked(mx,my,button);
    }

    public java.util.List<net.minecraft.client.renderer.Rect2i> alarmAreas(){if(!alarmEditor)return java.util.List.of();return java.util.List.of(new net.minecraft.client.renderer.Rect2i(leftPos+82,topPos+ALARM_SAMPLE_Y,20,20),new net.minecraft.client.renderer.Rect2i(leftPos+121,topPos+ALARM_SAMPLE_Y,20,20));}
    public void chooseAlarm(int slot,ItemStack stack){if(occupied(selected))PacketDistributor.sendToServer(new StationUi.AlarmSample(menu.pos,selected,slot,stack.copyWithCount(1)));}
    @Override public void onClose() { if (renaming&&!formationView) finishAddress();draft.finishFormation(false);finishRouteEditing(false);send("CLOSE",0,"",0,0);super.onClose(); }
    @Override public void removed() {
        if (mapTexture != null) { minecraft.getTextureManager().release(mapTexture); mapTexture = null; mapDirty = true; }

        super.removed();
    }
    @Override public boolean isPauseScreen() { return false; }
}
