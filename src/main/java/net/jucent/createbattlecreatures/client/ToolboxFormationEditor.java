package net.jucent.createbattlecreatures.client;

import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.widget.*;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.assembly.AssemblyStacks;
import net.jucent.createbattlecreatures.combat.SupportCatalog;
import net.jucent.createbattlecreatures.field.ToolboxData;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import java.util.*;
import java.util.function.Consumer;

final class ToolboxFormationEditor {
    private static final ResourceLocation TEXTURE=ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"textures/gui/formation.png");
    final CompoundTag draft;final List<IconButton> buttons=new ArrayList<>();final ScrollInput selector;
    private final List<String> types=new ArrayList<>();private final Map<String,Integer> available=new LinkedHashMap<>();private final int x,y;private final Font font;
    private ToolboxData live;private final int team;
    ToolboxFormationEditor(ToolboxData data,int team,int x,int y,Font font,Consumer<CompoundTag> save){
        this.x=x;this.y=y;this.font=font;this.team=team;live=data;draft=data.formation(team).copy();
        available.putAll(data.formationCapacity(team));
        types.addAll(available.keySet());for(var raw:entries()){String t=((CompoundTag)raw).getString("Type");if(!types.contains(t))types.add(t);}
        selector=CreateUiControls.selection(x+55,y+66,82,18,types.isEmpty()?List.of(Component.translatable("create_battle_creatures.ui.no_units")):types.stream().map(t->icon(t).getHoverName()).toList(),Component.translatable("create_battle_creatures.ui.support_type").getString());
        for(int i=0;i<2;i++){final int policy=i;buttons.add(CreateUiControls.button(x+11+i*18,y+97,i==0?AllIcons.I_WHITELIST_OR:AllIcons.I_WHITELIST_AND,i==0?Component.translatable("create_battle_creatures.ui.policy.available").getString():Component.translatable("create_battle_creatures.ui.policy.complete").getString(),()->draft.putBoolean("Incomplete",policy==0)));}
        buttons.add(CreateUiControls.button(x+145,y+66,(g,gx,gy)->sprite(g,gx,gy,146,67,16,16),Component.translatable("create_battle_creatures.ui.squad.add").getString(),()->changeSelected(1)));
        buttons.add(CreateUiControls.button(x+163,y+66,(g,gx,gy)->sprite(g,gx,gy,164,67,16,16),Component.translatable("create_battle_creatures.ui.squad.remove").getString(),()->changeSelected(-1)));
        buttons.add(CreateUiControls.button(x+185,y+97,AllIcons.I_CONFIRM,Component.translatable("create_battle_creatures.ui.squad.save_toolbox").getString(),()->save.accept(draft.copy())));
    }
    ListTag entries(){return draft.getList("Units",10);}
    static ItemStack icon(String type){return type.equals("create_battle_creatures:recon_bat")?new ItemStack(BionicTechMod.RECON_BAT_ITEM.get()):AssemblyStacks.support(type);}
    private void changeSelected(int delta){if(!types.isEmpty())change(types.get(selector.getState()),delta,false);}
    void refresh(ToolboxData data,int team){
        live=data;
        var latest=data.formationCapacity(team);if(available.equals(latest))return;
        var selected=types.isEmpty()?null:types.get(selector.getState());available.clear();available.putAll(latest);
        types.clear();types.addAll(available.keySet());for(var raw:entries()){var type=((CompoundTag)raw).getString("Type");if(!types.contains(type))types.add(type);}
        CreateUiControls.options(selector,types.isEmpty()?List.of(Component.translatable("create_battle_creatures.ui.no_units")):types.stream().map(t->icon(t).getHoverName()).toList());
        selector.setState(Math.max(0,types.indexOf(selected)));
    }
    private void change(String type,int delta,boolean remove){var list=entries();CompoundTag found=null;for(var raw:list)if(((CompoundTag)raw).getString("Type").equals(type))found=(CompoundTag)raw;int current=found==null?0:found.getInt("Count"),count=remove?0:current+delta;if(delta>0&&count>Math.min(42,available.getOrDefault(type,0)))return;if(count<=0){if(found!=null)list.remove(found);}else{if(found==null){if(list.size()>=18)return;found=new CompoundTag();found.putString("Type",type);list.add(found);}found.putInt("Count",count);}draft.put("Units",list);}
    private static void sprite(GuiGraphics g,int x,int y,int u,int v,int w,int h){g.blit(TEXTURE,x,y,(float)u,(float)v,w,h,227,121);}
    void render(GuiGraphics g,int mx,int my){
        sprite(g,x,y,0,0,210,91);sprite(g,x,y+91,0,91,218,30);
        var entries=entries();for(int i=0;i<entries.size();i++){var entry=entries.getCompound(i);var item=icon(entry.getString("Type"));int sx=x+25+i%9*18,sy=y+24+i/9*18;g.renderItem(item,sx,sy);g.renderItemDecorations(font,item,sx,sy,Integer.toString(entry.getInt("Count")));}
        if(!types.isEmpty()){String type=types.get(selector.getState());var item=icon(type);g.renderItem(item,x+30,y+67);g.renderItemDecorations(font,item,x+30,y+67,Integer.toString(available.getOrDefault(type,0)));g.drawString(font,font.plainSubstrByWidth(item.getHoverName().getString(),74),x+59,y+71,0x404040,false);}
        int policy=draft.getBoolean("Incomplete")?0:1;for(int i=0;i<2;i++)buttons.get(i).green=i==policy;
    }
    private int cell(double mx,double my){int dx=(int)mx-x-24,dy=(int)my-y-23;return dx>=0&&dx<162&&dy>=0&&dy<36?dy/18*9+dx/18:-1;}
    boolean click(double mx,double my,int button,boolean shift){int i=cell(mx,my);if(i<0)return false;if(i<entries().size()&&button==0&&shift)change(entries().getCompound(i).getString("Type"),0,true);return true;}
    boolean scroll(double mx,double my,double dx,double dy){int i=cell(mx,my);if(i>=0&&i<entries().size()){change(entries().getCompound(i).getString("Type"),dy>0?1:-1,false);return true;}return !types.isEmpty()&&selector.mouseScrolled(mx,my,dx,dy);}
    boolean selectorTooltip(GuiGraphics g,int mx,int my){
        if(!selector.isMouseOver(mx,my))return false;
        List<Component> tip=types.isEmpty()?List.of(Component.translatable("create_battle_creatures.ui.no_units")):List.copyOf(selector.getToolTip());
        if(!tip.isEmpty())g.renderTooltip(font,tip,Optional.empty(),mx,my);
        return true;
    }
    List<Component> tip(int mx,int my){
        int i=cell(mx,my);if(i<0||i>=entries().size())return List.of();
        var entry=entries().getCompound(i);String type=entry.getString("Type");
        var result=new ArrayList<Component>();result.add(icon(type).getHoverName());
        var counts=new LinkedHashMap<String,Integer>();
        for(var raw:live.members()){
            var member=(CompoundTag)raw;if(member.getInt("Team")!=team||!ToolboxData.type(live.stack(member)).equals(type))continue;
            String state=member.getString("FlightStatus"),deploy=member.getString("DeployIssue"),supply=member.getString("SupplyIssue");
            String label=switch(state){case "return_eta"->Component.translatable("create_battle_creatures.ui.return_eta",member.getLong("ReturnSeconds")).getString();case "approach"->Component.translatable("create_battle_creatures.ui.approach").getString();case "return_queued"->Component.translatable("create_battle_creatures.ui.wait_chunks").getString();case "return_retry"->Component.translatable("create_battle_creatures.toolbox.return_retry").getString();case "return_remote"->Component.translatable("create_battle_creatures.ui.return_remote").getString();case "returning"->Component.translatable("create_battle_creatures.ui.returning").getString();default->"";};
            if(!label.isEmpty())counts.merge(label,1,Integer::sum);
            if(!deploy.isEmpty())counts.merge(Component.translatable("create_battle_creatures.deploy."+deploy).getString(),1,Integer::sum);
            if(!supply.isEmpty())counts.merge(switch(supply){case "energy"->Component.translatable("create_battle_creatures.ui.supply.energy").getString();case "fluid_port"->Component.translatable("create_battle_creatures.ui.supply.fluid_port").getString();default->Component.translatable("create_battle_creatures.ui.supply.ammo").getString();},1,Integer::sum);
        }
        counts.entrySet().stream().limit(8).forEach(e->result.add(Component.literal(e.getKey()+" ×"+e.getValue()).withStyle(net.minecraft.ChatFormatting.GOLD)));
        result.add(Component.translatable("create_battle_creatures.ui.squad.count_hint").withStyle(net.minecraft.ChatFormatting.GRAY));return result;
    }
}
