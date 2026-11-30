package net.jucent.createbattlecreatures.client;

import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.combat.BioFilterMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class BioFilterScreen extends AbstractContainerScreen<BioFilterMenu> {
    public net.minecraft.client.renderer.Rect2i referenceArea(){return new net.minecraft.client.renderer.Rect2i(leftPos+16,topPos+28,16,16);}
    public void chooseReference(ItemStack item){
        if(item.getItem() instanceof net.minecraft.world.item.SpawnEggItem egg)
            action(1000+net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getId(egg.getType(item)));
    }
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
        BionicTechMod.ID, "textures/gui/bio_filter.png");
    private ScrollInput attribute;
    private int selectedRule;
    private String hover;
    private final com.simibubi.create.foundation.gui.widget.IconButton[] modes=new com.simibubi.create.foundation.gui.widget.IconButton[3];
    private com.simibubi.create.foundation.gui.widget.IconButton add,addInverted;
    private final java.util.List<com.simibubi.create.foundation.gui.widget.IconButton> controls=new java.util.ArrayList<>();

    private com.simibubi.create.foundation.gui.widget.IconButton button(int x,int y,
            com.simibubi.create.foundation.gui.AllIcons icon,String label,Runnable callback) {
        var button=CreateUiControls.button(leftPos+x,topPos+y,icon,label,callback);
        controls.add(button);
        return addRenderableWidget(button);
    }

    public BioFilterScreen(BioFilterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 233;
        imageHeight = 194;
    }

    @Override protected void init() {
        super.init();
        controls.clear();
        attribute = new com.simibubi.create.foundation.gui.widget.SelectionScrollInput(37,27,139,18).forOptions(menu.candidates().stream().map(rule->rule.description()).toList())
            .titled(Component.translatable("create_battle_creatures.ui.filter.attributes"));
        var icons=new com.simibubi.create.foundation.gui.AllIcons[]{
            com.simibubi.create.foundation.gui.AllIcons.I_WHITELIST_AND,
            com.simibubi.create.foundation.gui.AllIcons.I_WHITELIST_OR,
            com.simibubi.create.foundation.gui.AllIcons.I_WHITELIST_NOT};
        int[] values={1,0,2};
        String[] labels={Component.translatable("create_battle_creatures.ui.filter.all").getString(),Component.translatable("create_battle_creatures.ui.filter.any").getString(),Component.translatable("create_battle_creatures.ui.filter.exclude").getString()};
        for(int i=0;i<3;i++){final int mode=values[i];modes[i]=button(38+i*18,61,icons[i],labels[i],()->action(mode));}
        add=button(182,27,com.simibubi.create.foundation.gui.AllIcons.I_ADD,Component.translatable("create_battle_creatures.ui.filter.add").getString(),()->action(100+attribute.getState()*2));
        addInverted=button(200,27,com.simibubi.create.foundation.gui.AllIcons.I_ADD_INVERTED_ATTRIBUTE,Component.translatable("create_battle_creatures.ui.filter.add_inverted").getString(),()->action(101+attribute.getState()*2));
        button(182,61,com.simibubi.create.foundation.gui.AllIcons.I_TRASH,Component.translatable("create_battle_creatures.ui.filter.clear").getString(),()->action(300));
        button(208,61,com.simibubi.create.foundation.gui.AllIcons.I_CONFIRM,Component.translatable("create_battle_creatures.ui.save_close").getString(),this::onClose);
    }

    private static boolean inside(double x, double y, int bx, int by, int width, int height) {
        return x >= bx && x < bx + width && y >= by && y < by + height;
    }

    @Override protected void containerTick() {
        super.containerTick();
        attribute.tick();
    }

    private void action(int button) {
        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override public void renderBackground(GuiGraphics graphics, int mx, int my, float partial) {
        renderBg(graphics, partial, mx, my);
    }
    @Override protected void renderLabels(GuiGraphics graphics, int mx, int my) { }

    @Override protected void renderBg(GuiGraphics graphics, float partial, int mx, int my) {
        double x = mx - leftPos, y = my - topPos;
        hover = null;
        graphics.pose().pushPose();
        graphics.pose().translate(leftPos, topPos, 0);
        graphics.blit(TEXTURE, 0, 0, 0f, 0f, 242, 86, 256, 256);
        AllGuiTextures.PLAYER_INVENTORY.render(graphics, 28, 86);
        graphics.drawString(font, title, (233 - font.width(title)) / 2, 3, 0xffe1d1ae, false);
        var choices = menu.candidates();
        attribute.withRange(0, choices.size());
        if (attribute.getState() >= choices.size()) attribute.setState(0);
        ((com.simibubi.create.foundation.gui.widget.SelectionScrollInput)attribute).forOptions(choices.stream().map(rule->rule.description()).toList());
        var reference=menu.getSlot(0).getItem();
        attribute.titled((reference.isEmpty()?Component.translatable("create_battle_creatures.ui.filter.attributes"):reference.getHoverName().copy()).withStyle(net.minecraft.ChatFormatting.BLUE));
        var sampleId=ResourceLocation.tryParse(net.jucent.createbattlecreatures.combat.BioFilterRules.data(menu.filter()).getString("Sample"));
        boolean hasSample=sampleId!=null&&net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(sampleId);
        String candidate = hasSample?choices.get(attribute.getState()).label():Component.translatable("create_battle_creatures.ui.filter.reference").getString();
        add.active=hasSample;
        addInverted.active=hasSample;
        graphics.drawString(font, font.plainSubstrByWidth(candidate, 129), 41, 31, 0xffeeeeee, true);
        var rules = menu.rules();
        var chosen=choices.get(attribute.getState());
        add.active=hasSample&&rules.entries().size()<32&&!rules.entries().contains(chosen);
        addInverted.active=hasSample&&rules.entries().size()<32&&!rules.entries().contains(
            new net.jucent.createbattlecreatures.combat.BioFilterRules.Rule(chosen.kind(),chosen.value(),true));
        selectedRule = Math.max(0, Math.min(selectedRule, rules.entries().size() - 1));
        graphics.renderItem(new ItemStack(net.minecraft.world.item.Items.NAME_TAG), 16, 62);
        String current = rules.entries().isEmpty() ? Component.translatable("create_battle_creatures.ui.filter.empty").getString() : rules.entries().get(selectedRule).label();
        graphics.renderItemDecorations(font,new ItemStack(net.minecraft.world.item.Items.NAME_TAG),16,62,Integer.toString(rules.entries().size()));
        modes[0].green=rules.mode()==1;
        modes[1].green=rules.mode()==0;
        modes[2].green=rules.mode()==2;
        if (inside(x, y, 37, 27, 139, 18)) hover = Component.translatable("create_battle_creatures.ui.filter.candidate_hint",candidate).getString();
        if (inside(x,y,15,61,18,18)) hover=Component.translatable("create_battle_creatures.ui.filter.rules_hint",current,rules.entries().size()).getString();
        graphics.pose().popPose();
    }

    @Override public void render(GuiGraphics graphics, int mx, int my, float partial) {
        graphics.fill(0, 0, width, height, 0x66000000);
        super.render(graphics, mx, my, partial);
        renderTooltip(graphics, mx, my);
        if(CreateUiControls.tooltip(graphics,font,controls,mx,my))return;
        if(inside(mx-leftPos,my-topPos,37,27,139,18)) {
            graphics.renderTooltip(font,attribute.getToolTip(),java.util.Optional.empty(),mx,my);
        } else if (inside(mx-leftPos,my-topPos,15,61,18,18)) {
            var lines=new java.util.ArrayList<Component>();
            lines.add(Component.translatable("create_battle_creatures.ui.filter.count",menu.rules().entries().size()));
            for(var rule:menu.rules().entries())lines.add(rule.description());
            lines.add(Component.translatable("create_battle_creatures.ui.filter.remove_hint"));
            graphics.renderTooltip(font,lines,java.util.Optional.empty(),mx,my);
        } else if (hover != null) graphics.renderTooltip(font, Component.literal(hover), mx, my);
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        double x = mx - leftPos, y = my - topPos;
        if (inside(x, y, 15, 59, 18, 18) && button == 1) {
            action(hasShiftDown() ? 300 : 200 + selectedRule); return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        double x = mx - leftPos, y = my - topPos;
        if (inside(x, y, 37, 27, 139, 18)) return attribute.mouseScrolled(x, y, dx, dy);
        if (inside(x, y, 15, 59, 18, 18)) {
            int count = menu.rules().entries().size();
            if (count > 0) selectedRule = Math.floorMod(selectedRule + (dy > 0 ? -1 : 1), count);
            return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
    }
}
