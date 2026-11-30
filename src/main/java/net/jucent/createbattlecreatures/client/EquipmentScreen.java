package net.jucent.createbattlecreatures.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.simibubi.create.foundation.gui.AllIcons;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.assembly.AircraftAssembly;
import net.jucent.createbattlecreatures.assembly.AssemblyStacks;
import net.jucent.createbattlecreatures.assembly.MachineAssembly.Kind;
import net.jucent.createbattlecreatures.assembly.MachineAssemblyItems;
import net.jucent.createbattlecreatures.bee.BeeAmmo;
import net.jucent.createbattlecreatures.bee.BeeRules;
import net.jucent.createbattlecreatures.bee.MechanicalBee;
import net.jucent.createbattlecreatures.field.*;
import net.jucent.createbattlecreatures.guardian.GuardianRules;
import net.jucent.createbattlecreatures.ordnance.AircraftAmmunition;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

public final class EquipmentScreen extends AbstractContainerScreen<EquipmentMenu> {
    private static final ResourceLocation BOX=tex("toolbox"),COMMANDER=tex("commander"),EDIT=tex("edit"),HOVER=tex("hover"),PRESSED=tex("pressed");
    private static FieldPackets.View latest;
    private final Map<UUID,MachineStatus> machineStatuses=new HashMap<>();
    private record Supply(String label,int amount,int capacity,String unit){}
    private record MachineStatus(float health,float maxHealth,Supply supply){}
    private CompoundTag state=new CompoundTag();private final boolean wheel;private int team=1,page,selected=-1,drag=-1;private String pressed="";private EditBox name;private ToolboxFormationEditor editor;
    private double grabX,grabY;private int tooltipOffset;private UUID tooltipMember;
    private NameEditButton rename;private final List<Hit> hits=new ArrayList<>();private record Hit(String id,int x,int y,int w,int h,String tip,Runnable action){}
    static final AllIcons[] ICONS={AllIcons.I_FOLLOW_DIAGONAL,AllIcons.I_TARGET,AllIcons.I_MOVE_PLACE,AllIcons.I_STOP,AllIcons.I_PLACE,AllIcons.I_REFRESH};
    private static ResourceLocation tex(String n){return ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"textures/gui/field/"+n+".png");}
    public EquipmentScreen(EquipmentMenu m,Inventory i,Component title){super(m,i,title);imageWidth=234;imageHeight=m.commander?125:259;wheel=m.gesture!=0;var pending=latest;latest=null;if(pending!=null&&pending.data().getInt("Menu")==m.containerId)update(pending.data());}
    public static void receive(FieldPackets.View p){var mc=net.minecraft.client.Minecraft.getInstance();if(mc.screen instanceof EquipmentScreen s&&s.menu.containerId==p.data().getInt("Menu"))s.update(p.data());else latest=p;}
    static void clearPendingView(){latest=null;}
    private void update(CompoundTag data){state=data;machineStatuses.clear();if(menu.commander)team=Math.max(0,Math.min(3,data.getInt("Team")));else if(editor!=null)editor.refresh(data(),team);}
    @Override protected void init(){boolean wasRenaming=name!=null&&name.isVisible();String typed=wasRenaming?name.getValue():null;if(wasRenaming&&editor!=null)editor.draft.putString("Name",typed);imageWidth=menu.formation&&!menu.commander?218:234;imageHeight=menu.formation&&!menu.commander?221:menu.commander?125:266;super.init();
        menu.layoutInventory();
        if(menu.formation&&!menu.commander){editor=new ToolboxFormationEditor(editor==null?data():withDraft(),team,leftPos,topPos,font,this::saveEditor);for(var b:editor.buttons)addRenderableWidget(b);addWidget(editor.selector);}
        name=CreateUiControls.nameField(font,leftPos,topPos,menu.commander||editor!=null?210:226,editor!=null?32:24,editor!=null?editor.draft.getString("Name"):state.getString("Name"));name.setResponder(text->{int w=menu.commander||menu.formation?210:226;name.setX(leftPos+CreateUiControls.nameX(w,font.width(text),w-20));});addRenderableWidget(name);
        rename=addRenderableWidget(new NameEditButton(()->{int w=menu.commander||editor!=null?210:226;name.setWidth(w-20);name.setValue(net.jucent.createbattlecreatures.DisplayNames.component(editor!=null?editor.draft.getString("Name"):state.getString("Name")).getString());name.setY(topPos+(menu.commander||editor!=null?0:-3)+4);name.setVisible(true);name.setFocused(true);setFocused(name);}));
        if(wasRenaming){name.setValue(typed);name.setY(topPos+(menu.commander||editor!=null?0:-3)+4);name.setVisible(true);name.setFocused(true);setFocused(name);}}
    private void saveEditor(CompoundTag draft){if(name.isVisible())draft.putString("Name",name.getValue());String text=draft.getString("Name").strip();if(text.isEmpty()||text.codePoints().anyMatch(Character::isISOControl))return;draft.putString("Name",text);PacketDistributor.sendToServer(new FieldPackets.Edit(menu.containerId,team,draft));name.setVisible(false);closeEditor();}
    private ToolboxData withDraft(){var d=data();d.ensureFormations();d.tag.getList("Formations",10).set(team-1,editor.draft.copy());return d;}
    private void closeEditor(){if(name!=null)name.setVisible(false);editor=null;menu.formation=false;send("FORMATION",0,0,"");rebuildWidgets();}
    private void openEditor(){commitName();editor=null;menu.formation=true;send("FORMATION",1,0,"");rebuildWidgets();}
    private void send(String action,int value,int extra,String text){PacketDistributor.sendToServer(new FieldPackets.Action(menu.containerId,action,value,extra,text));}
    private void action(String command){send("COMMAND",0,menu.gesture,command);}
    private void commitName(){if(name.isVisible()){if(editor!=null)editor.draft.putString("Name",name.getValue());else send("NAME",0,0,name.getValue());name.setVisible(false);name.setFocused(false);}}
    private void hit(String id,int x,int y,int w,int h,String tip,Runnable action){hits.add(new Hit(id,x,y,w,h,tip,action));}
    private void sprite(GuiGraphics g,ResourceLocation t,int x,int y,int u,int v,int w,int h,int tw,int th){g.blit(t,x,y,u,v,w,h,tw,th);}
    private void button(GuiGraphics g,ResourceLocation atlas,int x,int y,int u,int v,String id,String tip,Runnable action,int mx,int my){
        boolean hovered=mx>=x&&mx<x+18&&my>=y&&my<y+18;
        if(hovered){sprite(g,pressed.equals(id)?PRESSED:HOVER,x,y,0,0,18,18,18,18);String icon=id.startsWith("assign")?"squad"+id.substring(6):id.startsWith("team")?"squad"+id.substring(4):switch(id){case "formation"->"box-formation";case "recall"->"box-recall";case "page"->"page";default->"confirm";};sprite(g,tex(icon),x+1,y+1,0,0,16,16,16,16);}
        hit(id,x,y,18,18,tip,action);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        hits.clear();rename.visible=!wheel&&!name.isVisible();if(wheel){drawWheel(g);return;}int x=leftPos,y=topPos;
        if(editor!=null){editor.render(g,mx,my);g.blit(ResourceLocation.parse("create:textures/gui/player_inventory.png"),x+21,y+121,0f,0f,176,100,256,256);g.blit(ResourceLocation.parse("create:textures/gui/player_inventory.png"),x+61,y+219,80f,98f,32,2,256,256);title(g,mx,my,210,0);return;}
        boolean formation=menu.commander||menu.formation;
        if(formation){sprite(g,COMMANDER,x,y,0,0,210,92,227,125);sprite(g,COMMANDER,x,y+92,0,92,218,33,227,125);drawMembers(g,mx,my);}
        else{
            sprite(g,BOX,x,y,0,0,234,164,234,234);
            sprite(g,COMMANDER,x,y-3,0,0,4,15,227,125);g.blit(COMMANDER,x+4,y-3,218,15,4,0,202,15,227,125);sprite(g,COMMANDER,x+222,y-3,206,0,4,15,227,125);
            g.blit(ResourceLocation.parse("create:textures/gui/player_inventory.png"),x+29,y+166,0f,0f,176,100,256,256);
            drawGrid(g,mx,my);
            for(int i=0;i<3;i++){int n=i+1,bx=x+164+i*18; sprite(g,BOX,bx,y+104,team==n?182:164,104,18,6,234,234);button(g,BOX,bx,y+110,164+i*18,110,"assign"+n,Component.translatable("create_battle_creatures.ui.squad.assign",n).getString(),()->team=n,mx,my);}
            button(g,BOX,x+11,y+142,11,142,"recall",Component.translatable("create_battle_creatures.ui.toolbox.recall_all").getString(),()->action("RECALL"),mx,my);
            button(g,BOX,x+171,y+142,171,142,"formation",Component.translatable("create_battle_creatures.ui.squad.edit",team).getString(),this::openEditor,mx,my);
            button(g,BOX,x+201,y+142,201,142,"confirm",Component.translatable("create_battle_creatures.ui.confirm").getString(),()->{commitName();onClose();},mx,my);
        }
        title(g,mx,my,formation?210:226,formation?0:-3);
    }
    private void title(GuiGraphics g,int mx,int my,int width,int offset){
        String title=editor!=null?editor.draft.getString("Name"):state.getString("Name");if(title.isBlank())title=menu.commander?Component.translatable("create_battle_creatures.ui.commander").getString():Component.translatable("create_battle_creatures.ui.toolbox").getString();title=font.plainSubstrByWidth(net.jucent.createbattlecreatures.DisplayNames.component(title).getString(),width-40);
        int x=leftPos+CreateUiControls.nameX(width,font.width(title),width-20),y=topPos+offset;
        if(!name.isVisible()){g.drawString(font,title,x,y+4,CreateUiControls.NAME_COLOR,false);rename.setX(x+font.width(title)+5);rename.setY(y+1);}
    }
    private ToolboxData data(){return new ToolboxData(state.getCompound("Box"),minecraft.level.registryAccess());}
    private int gridCell(double mx,double my){if(menu.commander||menu.formation||mx<leftPos+17||mx>=leftPos+143||my<topPos+20||my>=topPos+128)return -1;return (int)(mx-leftPos-17)/18+(int)(my-topPos-20)/18*7;}
    private int dragDestination(double mx,double my){int x=(int)Math.floor((mx-leftPos-17-grabX+9)/18),y=(int)Math.floor((my-topPos-20-grabY+9)/18);return x<0||x>=7||y<0||y>=6?-1:x+y*7;}
    private void drawDrag(GuiGraphics g,int mx,int my){var d=data();var member=d.at(drag);if(member==null)return;int w=member.getInt("W")*18,h=member.getInt("H")*18,x=(int)(mx-grabX),y=(int)(my-grabY),dest=dragDestination(mx,my);boolean fits=d.canMove(drag,dest);g.pose().pushPose();g.pose().translate(0,0,350);g.fill(x,y,x+w,y+h,fits?0x904a8059:0x909c4747);g.renderOutline(x,y,w,h,fits?0xffd7d977:0xffe46b62);g.renderItem(d.stack(member),x+(w-16)/2,y+(h-16)/2);g.pose().popPose();}
    private MachineStatus machineStatus(CompoundTag member,ItemStack item){
        UUID id=member.hasUUID("Id")?member.getUUID("Id"):null;
        return id==null?readMachineStatus(item):machineStatuses.computeIfAbsent(id,key->readMachineStatus(item));
    }
    private MachineStatus readMachineStatus(ItemStack item){
        var tag=ToolboxData.data(item);
        float max=tag.contains("MaxHealth")?tag.getFloat("MaxHealth"):ToolboxData.maxHealth(item);
        return new MachineStatus(tag.contains("Health")?tag.getFloat("Health"):max,max,readSupply(item,tag));
    }
    private Supply readSupply(ItemStack item,CompoundTag tag){
        var kind=MachineAssemblyItems.kind(item);
        if(kind==null)return null;
        int weapon=AssemblyStacks.state(item).weapon();
        if(kind==Kind.BEE&&weapon==AircraftAssembly.SPRAYER){
            int amount=tag.getCompound("Tank").getCompound("Fluid").getInt("amount");
            return new Supply(Component.translatable("create_battle_creatures.ui.fluid").getString(),amount,state.contains("TankCapacity")?state.getInt("TankCapacity"):BeeRules.config.tankCapacity()," mB");
        }
        int racks=switch(kind){case PHANTOM->weapon==AircraftAssembly.BOMB?1:weapon==AircraftAssembly.ROCKET?2:0;default->0;};
        boolean guardian=kind==Kind.GUARDIAN;
        boolean darts=kind==Kind.PARROT;
        boolean gun=(kind==Kind.BEE||darts)&&weapon==AircraftAssembly.GUN;
        if(!guardian&&!gun&&racks==0)return null;
        int amount=0;
        if(racks>0&&tag.getInt("LeftRack")>0)amount++;
        if(racks>1&&tag.getInt("RightRack")>0)amount++;
        for(var raw:tag.getList("Cargo",Tag.TAG_COMPOUND)){
            var stack=ItemStack.parseOptional(minecraft.level.registryAccess(),(CompoundTag)raw);
            if(stack.isEmpty())continue;
            boolean valid;
            if(guardian)valid=stack.is(BionicTechMod.REDSTONE_ENERGY_CELL.get());
            else if(racks>0){var ammo=AircraftAmmunition.from(stack);valid=ammo!=null&&(weapon==AircraftAssembly.BOMB)==(ammo==AircraftAmmunition.AERIAL_BOMB);}
            else valid=(!darts||stack.is(BionicTechMod.BEE_DART.get()))&&BeeAmmo.rule(stack)!=null;
            if(valid)amount+=stack.getCount();
        }
        return guardian?new Supply(Component.translatable("create_battle_creatures.ui.cells").getString(),amount,state.contains("CellCapacity")?state.getInt("CellCapacity"):GuardianRules.config.capacity(),"")
            :new Supply(Component.translatable("create_battle_creatures.ui.ammo").getString(),amount,MechanicalBee.CARGO_SLOTS*64+racks,"");
    }
    private List<Component> machineTooltip(CompoundTag member){
        var item=data().stack(member);var lines=new ArrayList<Component>(net.minecraft.client.gui.screens.Screen.getTooltipFromItem(minecraft,item));
        var status=machineStatus(member,item);
        lines.add(Component.translatable("create_battle_creatures.ui.health",Math.round(status.health()),Math.round(status.maxHealth())));
        if(status.supply()!=null){var s=status.supply();lines.add(Component.translatable("create_battle_creatures.ui.supply_amount",s.label(),s.amount(),s.capacity(),s.unit()));}
        lines.add(Component.literal(member.hasUUID("Out")?Component.translatable("create_battle_creatures.ui.active_synced").getString():Component.translatable("create_battle_creatures.ui.stored_hint").getString()));
        for(var raw:ToolboxData.data(item).getList("Cargo",Tag.TAG_COMPOUND)){var stack=ItemStack.parseOptional(minecraft.level.registryAccess(),(CompoundTag)raw);if(!stack.isEmpty())lines.add(Component.literal("  "+stack.getCount()+" × ").append(stack.getHoverName()));}
        return lines;
    }
    private int tooltipLimit(){return Math.max(4,Math.min(10,(height-40)/font.lineHeight-2));}
    private void machineTooltip(GuiGraphics g,CompoundTag member,int mx,int my){UUID id=member.hasUUID("Id")?member.getUUID("Id"):null;if(!Objects.equals(tooltipMember,id)){tooltipMember=id;tooltipOffset=0;}var lines=machineTooltip(member);int limit=tooltipLimit();tooltipOffset=Math.max(0,Math.min(tooltipOffset,Math.max(0,lines.size()-limit)));if(lines.size()>limit){var visible=new ArrayList<Component>();visible.add(lines.get(0));visible.addAll(lines.subList(1+tooltipOffset,Math.min(lines.size(),limit+tooltipOffset)));visible.add(Component.translatable("create_battle_creatures.ui.tooltip_scroll",tooltipOffset+1,Math.min(lines.size()-1,limit-1+tooltipOffset),lines.size()-1).withStyle(net.minecraft.ChatFormatting.GRAY));lines=visible;}g.renderTooltip(font,lines,Optional.empty(),data().stack(member),mx,my);}
    private void drawGrid(GuiGraphics g,int mx,int my){
        var data=data();for(var n:data.members()){var m=(CompoundTag)n;int x=leftPos+17+m.getInt("X")*18,y=topPos+20+m.getInt("Y")*18,w=m.getInt("W")*18,h=m.getInt("H")*18;
            g.fill(x,y,x+w,y+h,0xff454545);g.fill(x+1,y+1,x+w-1,y+h-1,m.hasUUID("Out")?0xff535353:0xff777777);
            if(data.at(selected)==m)g.renderOutline(x,y,w,h,0xffe5ca6a);
            ItemStack item=data.stack(m);var status=machineStatus(m,item);
            if(h==18){g.pose().pushPose();g.pose().translate(x+(w-12)/2,y,0);g.pose().scale(.75f,.75f,1);g.renderItem(item,0,0);g.pose().popPose();}
            else g.renderItem(item,x+(w-16)/2,y+(h-16)/2-2);
            g.drawString(font,""+m.getInt("Team"),x+2,y+2,0xffe6c77d,false);
            if(m.hasUUID("Out"))g.drawString(font,"↑",x+w-9,y+2,0xffe6c77d,false);
            var supply=status.supply();
            drawStatusBar(g,x+2,y+h-(supply==null?4:6),w-4,status.health(),status.maxHealth(),status.health()<=status.maxHealth()*.5f?0xffd56d5d:0xffa2c363);
            if(supply!=null)drawStatusBar(g,x+2,y+h-3,w-4,supply.amount(),supply.capacity(),0xffe1b35d);
        }
    }
    private static void drawStatusBar(GuiGraphics g,int x,int y,int width,float amount,float max,int color){
        g.fill(x,y,x+width,y+2,0xff303030);
        int filled=Math.round(width*Math.clamp(amount/Math.max(1,max),0,1));
        if(filled>0)g.fill(x,y,x+filled,y+2,color);
    }
    private List<CompoundTag> members(){var list=new ArrayList<CompoundTag>();for(var n:data().members()){var m=(CompoundTag)n;if(team==0||m.getInt("Team")==team)list.add(m);}return list;}
    private void drawMembers(GuiGraphics g,int mx,int my){
        var list=members();page=Math.max(0,Math.min(page,Math.max(0,(list.size()-1)/4)));int x=leftPos,y=topPos;
        for(int i=0;i<4;i++){int ix=x+14+i%2*99,iy=y+23+i/2*36,bx=x+37+i%2*99,by=y+43+i/2*36;sprite(g,COMMANDER,bx,by,37,79,58,5,227,125);
            if(page*4+i>=list.size())continue;var member=list.get(page*4+i);var item=data().stack(member);g.renderItem(item,ix+1,iy+1);String label=font.plainSubstrByWidth(item.getHoverName().getString(),53);g.drawString(font,label,bx+2,iy+(menu.commander?5:2),0x3d3e48,false);
            var tag=ToolboxData.data(item);float max=tag.contains("MaxHealth")?tag.getFloat("MaxHealth"):ToolboxData.maxHealth(item);float hp=tag.contains("Health")?tag.getFloat("Health"):max;
            int pixels=Math.max(0,Math.min(58,Math.round(58*hp/Math.max(1,max))));if(pixels>0)sprite(g,COMMANDER,bx,by,37,43,pixels,5,227,125);
            String status=switch(member.getString("FlightStatus")){
                case "return_eta"->Component.translatable("create_battle_creatures.ui.return_eta",member.getLong("ReturnSeconds")).getString();
                case "returning"->Component.translatable("create_battle_creatures.ui.returning").getString();case "approach"->Component.translatable("create_battle_creatures.ui.approach").getString();
                case "return_queued"->Component.translatable("create_battle_creatures.ui.wait_chunks").getString();case "return_retry"->Component.translatable("create_battle_creatures.toolbox.return_retry").getString();case "return_remote"->Component.translatable("create_battle_creatures.ui.return_remote").getString();
                case "resupplying"->Component.translatable("create_battle_creatures.ui.resupplying").getString();case "docked_port"->Component.translatable("create_battle_creatures.ui.docked").getString();
                default->member.hasUUID("Out")?Component.translatable("create_battle_creatures.ui.active").getString():Component.translatable("create_battle_creatures.ui.stored").getString();
            };
            String deploy=member.getString("DeployIssue"),supply=member.getString("SupplyIssue");
            String compact=!supply.isEmpty()?Component.translatable("create_battle_creatures.ui.low_supplies").getString():!deploy.isEmpty()&&!deploy.equals("service")?Component.translatable("create_battle_creatures.ui.deploy_failed").getString():status;
            if(!menu.commander)g.drawString(font,font.plainSubstrByWidth(compact,56),bx+2,iy+11,(!deploy.isEmpty()||!supply.isEmpty())?0x8b4e20:0x3d3e48,false);
            boolean standby=!member.hasUUID("Out")&&(member.getString("FlightStatus").isEmpty()||member.getString("FlightStatus").equals("docked_port"));
            String details=item.getHoverName().getString()+"\n"+(menu.commander&&standby?"":status+" · ")+Math.round(hp)+" / "+Math.round(max);
            if(!deploy.isEmpty())details+="\n"+Component.translatable("create_battle_creatures.ui.deploy_issue",Component.translatable("create_battle_creatures.deploy."+deploy)).getString();
            if(!supply.isEmpty())details+="\n"+Component.translatable("create_battle_creatures.ui.supply_issue",Component.translatable(switch(supply){case "energy"->"create_battle_creatures.ui.supply.energy";case "fluid"->"create_battle_creatures.ui.supply.fluid";case "fluid_port"->"create_battle_creatures.ui.supply.fluid_port";default->"create_battle_creatures.ui.supply.ammo";})).getString();
            hit("unit"+i,ix,iy,81,26,details,()->{if(!menu.commander){selected=member.getInt("X")+member.getInt("Y")*7;menu.formation=false;send("FORMATION",0,0,"");}});
        }
        for(int i=0;i<3;i++){int n=i+1,bx=x+10+i*18;sprite(g,COMMANDER,bx,y+95,team==n||team==0?28:10,95,18,6,227,125);button(g,COMMANDER,bx,y+101,10+i*18,101,"team"+n,Component.translatable("create_battle_creatures.ui.squad.select",n).getString(),()->{team=hasShiftDown()?0:n;page=0;if(menu.commander)send("TEAM",team,0,"");},mx,my);}
        button(g,COMMANDER,x+156,y+101,156,101,"page",Component.translatable("create_battle_creatures.ui.page_hint").getString(),()->page=Math.min(Math.max(0,(list.size()-1)/4),page+1),mx,my);
        button(g,COMMANDER,x+185,y+101,185,101,"ok",Component.translatable("create_battle_creatures.ui.confirm").getString(),()->{commitName();if(menu.commander)onClose();else{menu.formation=false;send("FORMATION",0,0,"");}},mx,my);
    }
    private int sector(double mx,double my){return CommanderWheelGeometry.sector(mx-width/2,my-height/2,wheelScale());}
    private double wheelScale(){return Math.min(1,Math.min(width,height)/276d);}
    private double cursorX(){return minecraft.mouseHandler.xpos()*width/minecraft.getWindow().getScreenWidth();}
    private double cursorY(){return minecraft.mouseHandler.ypos()*height/minecraft.getWindow().getScreenHeight();}
    private void drawWheel(GuiGraphics g){
        if(!CommanderControls.wheelVisible(menu))return;
        int cx=width/2,cy=height/2,hover=sector(cursorX(),cursorY());float scale=(float)wheelScale();g.pose().pushPose();g.pose().translate(cx,cy,0);g.pose().scale(scale,scale,1);g.pose().translate(-cx,-cy,0);g.flush();RenderSystem.disableCull();RenderSystem.disableDepthTest();RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.setShaderColor(1,1,1,1);RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var buf=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);var matrix=g.pose().last().pose();
        for(int s=0;s<FieldPackets.commandModeCount();s++)for(int n=0;n<24;n++){double a=CommanderWheelGeometry.angle(s,n/24d),b=CommanderWheelGeometry.angle(s,(n+1)/24d);
            for(int band=0;band<(s==hover?3:2);band++){int inner=band==0?CommanderWheelGeometry.INNER:band==1?47:112,outer=band==0?CommanderWheelGeometry.OUTER:band==1?48:113,color=band==0?(s==hover?0x60d8cb49:0x0dffffff):band==1?0x4dffffff:0xffead16d;
                buf.addVertex(matrix,(float)(cx+Math.cos(a)*inner),(float)(cy+Math.sin(a)*inner),0).setColor(color);buf.addVertex(matrix,(float)(cx+Math.cos(a)*outer),(float)(cy+Math.sin(a)*outer),0).setColor(color);buf.addVertex(matrix,(float)(cx+Math.cos(b)*outer),(float)(cy+Math.sin(b)*outer),0).setColor(color);buf.addVertex(matrix,(float)(cx+Math.cos(b)*inner),(float)(cy+Math.sin(b)*inner),0).setColor(color);
            }
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());RenderSystem.disableBlend();RenderSystem.enableDepthTest();RenderSystem.enableCull();
        for(int i=0;i<FieldPackets.commandModeCount();i++){double angle=CommanderWheelGeometry.center(i);int x=cx+(int)(Math.cos(angle)*80),y=cy+(int)(Math.sin(angle)*80);ICONS[i].render(g,x-8,y-14);g.drawCenteredString(font,FieldPackets.commandModeLabel(i),x,y+6,i==hover?0xfff3a7:0xdedfd7);}
        g.drawCenteredString(font,net.jucent.createbattlecreatures.DisplayNames.component(state.getString("SourceName")),cx,cy-130,0xe6c77d);
        g.drawCenteredString(font,Component.literal(team==0?(state.getBoolean("Network")?Component.translatable("create_battle_creatures.ui.all_network").getString():Component.translatable("create_battle_creatures.ui.all_toolbox").getString()):Component.translatable("create_battle_creatures.ui.squad.number",new String[]{"","I","II","III"}[team]).getString()),cx,cy-12,0xe6c77d);
        g.drawCenteredString(font,Component.literal(state.getBoolean("Online")?Component.translatable("create_battle_creatures.ui.linked").getString():Component.translatable("create_battle_creatures.ui.source_offline").getString()),cx,cy+5,0xbcbcb0);
        g.drawCenteredString(font,hover<0?Component.translatable("create_battle_creatures.commander.wheel_hint"):FieldPackets.commandModeLabel(hover),cx,cy+130,0xe6c77d);
        g.pose().popPose();
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){}
    @Override public void render(GuiGraphics g,int mx,int my,float partial){super.render(g,mx,my,partial);if(drag>=0){drawDrag(g,mx,my);return;}if(!wheel){renderTooltip(g,mx,my);if(rename.visible&&rename.isHovered())g.renderTooltip(font,Component.translatable("create_battle_creatures.ui.edit_name"),mx,my);if(editor!=null){if(CreateUiControls.tooltip(g,font,editor.buttons,mx,my)||editor.selectorTooltip(g,mx,my))return;var tip=editor.tip(mx,my);if(!tip.isEmpty())g.renderComponentTooltip(font,tip,mx,my);}for(var h:hits)if(mx>=h.x&&mx<h.x+h.w&&my>=h.y&&my<h.y+h.h){g.renderComponentTooltip(font,Arrays.stream(h.tip.split("\n")).map(Component::literal).map(c->(Component)c).toList(),mx,my);break;}var member=data().at(gridCell(mx,my));if(member!=null)machineTooltip(g,member,mx,my);else{tooltipMember=null;tooltipOffset=0;}}}
    @Override public boolean mouseClicked(double mx,double my,int button){
        if(wheel)return true;
        if(editor!=null&&editor.click(mx,my,button,hasShiftDown()))return true;
        if(button==1&&menu.commander&&mx>=leftPos+156&&mx<leftPos+174&&my>=topPos+101&&my<topPos+119){page=Math.max(0,page-1);return true;}
        for(var h:hits)if(button==0&&mx>=h.x&&mx<h.x+h.w&&my>=h.y&&my<h.y+h.h){pressed=h.id;setDragging(false);return true;}
        int cell=gridCell(mx,my);if(cell>=0){selected=cell;if(button==1||!menu.getCarried().isEmpty())send("GRID",cell,0,"");else if(button==0){var member=data().at(cell);if(member!=null&&!member.hasUUID("Out")){drag=member.getInt("X")+member.getInt("Y")*7;grabX=mx-leftPos-17-member.getInt("X")*18;grabY=my-topPos-20-member.getInt("Y")*18;setDragging(true);}}return true;}
        return super.mouseClicked(mx,my,button);
    }
    @Override public boolean mouseReleased(double mx,double my,int button){
        if(wheel){if(CommanderControls.releaseMouse(menu,button))finishWheel(mx,my);return true;}
        if(!pressed.isEmpty()){for(var h:hits)if(h.id.equals(pressed)&&mx>=h.x&&mx<h.x+h.w&&my>=h.y&&my<h.y+h.h){h.action.run();net.minecraft.client.resources.sounds.SimpleSoundInstance sound=net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK,1);minecraft.getSoundManager().play(sound);break;}pressed="";return true;}
        if(drag>=0){int cell=dragDestination(mx,my);if(cell>=0&&cell!=drag)send("MOVE",drag,cell,"");drag=-1;setDragging(false);return true;}return super.mouseReleased(mx,my,button);
    }
    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy){return drag>=0||super.mouseDragged(mx,my,button,dx,dy);}
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy){if(wheel)return true;var member=data().at(gridCell(mx,my));if(member!=null&&drag<0){UUID id=member.hasUUID("Id")?member.getUUID("Id"):null;if(!Objects.equals(tooltipMember,id)){tooltipMember=id;tooltipOffset=0;}int max=Math.max(0,machineTooltip(member).size()-tooltipLimit());tooltipOffset=Math.max(0,Math.min(max,tooltipOffset+(dy<0?1:-1)));return true;}return editor!=null&&editor.scroll(mx,my,dx,dy)||super.mouseScrolled(mx,my,dx,dy);}
    @Override public boolean keyReleased(int key,int scan,int modifiers){
        if(!wheel)return super.keyReleased(key,scan,modifiers);
        if(CommanderControls.releaseKey(menu,key,scan))finishWheel(cursorX(),cursorY());
        return true;
    }
    private void finishWheel(double mx,double my){int s=sector(mx,my);if(s>=0)action(FieldPackets.commandName(s));onClose();}
    @Override public void onClose(){if(wheel)CommanderControls.cancelWheel(menu);super.onClose();}
    @Override public boolean keyPressed(int key,int scan,int modifiers){if(name.isVisible()){if(key==257||key==335){commitName();return true;}if(key==256){name.setVisible(false);name.setFocused(false);return true;}}if(key==256&&editor!=null){closeEditor();return true;}return super.keyPressed(key,scan,modifiers);}
}
