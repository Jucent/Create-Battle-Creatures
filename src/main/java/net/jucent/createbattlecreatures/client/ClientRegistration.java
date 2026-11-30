package net.jucent.createbattlecreatures.client;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid=BionicTechMod.ID,bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class ClientRegistration {
    @SubscribeEvent public static void keys(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event){event.register(ToolboxKey.OPEN);}
    static net.minecraft.nbt.CompoundTag commanderTag(net.minecraft.world.item.ItemStack stack){
        return stack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.EMPTY).getUnsafe();
    }
    @SubscribeEvent public static void equipmentSetup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e){
        net.jucent.createbattlecreatures.field.FieldPackets.receiver=EquipmentScreen::receive;
        net.jucent.createbattlecreatures.field.FlightNotice.receiver=FlightToasts::receive;
        net.jucent.createbattlecreatures.bee.MechanicalBee.guardianChargeSound=GuardianChargeSound::start;
        net.jucent.createbattlecreatures.field.FieldReturnVisual.receiver=FieldReturnRenderer::receive;
        e.enqueueWork(()->{
            net.createmod.ponder.foundation.PonderIndex.addPlugin(new ReconStationPonder());
            var commander=BionicTechMod.COMMANDER.get();
            com.simibubi.create.foundation.item.TooltipModifier.REGISTRY.register(commander,new com.simibubi.create.foundation.item.ItemDescription.Modifier(commander,net.createmod.catnip.lang.FontHelper.Palette.STANDARD_CREATE));
            net.minecraft.client.renderer.item.ItemProperties.register(commander,net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,"field_state"),(stack,level,entity,seed)->{
            var tag=commanderTag(stack);var world=level!=null?level:entity!=null?entity.level():net.minecraft.client.Minecraft.getInstance().level;
            return (Math.max(0,Math.min(3,tag.contains("Team")?tag.getInt("Team"):1))*2+(world!=null&&tag.getLong("PulseUntil")>world.getGameTime()?1:0))/7f;
            });
        });
    }
    @SubscribeEvent public static void equipmentModels(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional e){e.register(FieldToolboxRenderer.LID);}
    @SubscribeEvent public static void equipmentMenus(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e){e.register(BionicTechMod.EQUIPMENT_MENU.get(),EquipmentScreen::new);e.register(BionicTechMod.GUARDIAN_CARGO_MENU.get(),GuardianCargoScreen::new);}
    @SubscribeEvent public static void equipmentRenderers(EntityRenderersEvent.RegisterRenderers e){e.registerBlockEntityRenderer(BionicTechMod.FIELD_TOOLBOX_TYPE.get(),FieldToolboxRenderer::new);}
    @SubscribeEvent public static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e){net.jucent.createbattlecreatures.combat.TargetMarksPayload.receiver=TargetMarks::receive;net.jucent.createbattlecreatures.field.FieldPackets.Marker.receiver=CommanderMarkers::receive;net.jucent.createbattlecreatures.combat.StationUi.receiver=ReconStationScreen::receive;e.enqueueWork(AssemblyItemModels::register);}
    @SubscribeEvent public static void extensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event){
        event.registerItem(new CommanderHandAnimation(),BionicTechMod.COMMANDER.get());
        event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions(){
            private ParrotItemRenderer renderer;
            @Override public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer(){if(renderer==null)renderer=new ParrotItemRenderer();return renderer;}
        },BionicTechMod.MECHANICAL_PARROT.get(),BionicTechMod.MECHANICAL_GUARDIAN.get());
    }
    @SubscribeEvent public static void menus(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e){e.register(BionicTechMod.ALLAY_CARGO_MENU.get(),AllayCargoScreen::new);e.register(BionicTechMod.TRANSPORT_MENU.get(),TransportScreen::new);e.register(BionicTechMod.RECON_MENU.get(),ReconStationScreen::new);e.register(BionicTechMod.BIO_FILTER_MENU.get(),BioFilterScreen::new);}
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e){e.registerBlockEntityRenderer(BionicTechMod.SHULKER_TURRET_TYPE.get(),ShulkerTurretRenderer::new);e.registerEntityRenderer(BionicTechMod.ALLAY_TYPE.get(),AllayRenderer::new);e.registerBlockEntityRenderer(BionicTechMod.TRANSPORT_TYPE.get(),c->new PortRenderer<>(c,"transport_station"));e.registerEntityRenderer(BionicTechMod.BEE_TYPE.get(),BeeRenderer::new);e.registerEntityRenderer(BionicTechMod.PARROT_TYPE.get(),BeeRenderer::new);e.registerEntityRenderer(BionicTechMod.GUARDIAN_TYPE.get(),BeeRenderer::new);e.registerEntityRenderer(BionicTechMod.PHANTOM_TYPE.get(),BeeRenderer::new);e.registerEntityRenderer(BionicTechMod.AIRCRAFT_PROJECTILE.get(),BeeRenderer.PayloadRenderer::new);e.registerEntityRenderer(BionicTechMod.RECON_BAT_TYPE.get(),ReconBatRenderer::new);e.registerBlockEntityRenderer(BionicTechMod.RECON_STATION_TYPE.get(),c->new PortRenderer<>(c,"recon_station"));e.registerBlockEntityRenderer(BionicTechMod.BEE_PORT_TYPE.get(),c->new PortRenderer<>(c,"bee_port"));}
}
