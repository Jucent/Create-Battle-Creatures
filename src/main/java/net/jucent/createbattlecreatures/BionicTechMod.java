package net.jucent.createbattlecreatures;

import net.jucent.createbattlecreatures.bee.*;
import net.jucent.createbattlecreatures.transport.*;
import net.jucent.createbattlecreatures.combat.*;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.*;
import java.util.function.Supplier;

@Mod(BionicTechMod.ID)
public final class BionicTechMod {
    public static final String ID="create_battle_creatures";
    private static final DeferredRegister<net.minecraft.sounds.SoundEvent> SOUNDS=DeferredRegister.create(Registries.SOUND_EVENT,ID);
    public static final int GUARDIAN_SOUND_RANGE=48;
    public static final Supplier<net.minecraft.sounds.SoundEvent> GUARDIAN_CHARGE=SOUNDS.register("guardian_charge",id->net.minecraft.sounds.SoundEvent.createFixedRangeEvent(id,GUARDIAN_SOUND_RANGE));
    public static final Supplier<net.minecraft.sounds.SoundEvent> GUARDIAN_LASER_FIRE=SOUNDS.register("guardian_laser_fire",id->net.minecraft.sounds.SoundEvent.createFixedRangeEvent(id,GUARDIAN_SOUND_RANGE));
    public static final Supplier<net.minecraft.sounds.SoundEvent> GUARDIAN_LASER_IMPACT=SOUNDS.register("guardian_laser_impact",id->net.minecraft.sounds.SoundEvent.createFixedRangeEvent(id,GUARDIAN_SOUND_RANGE));
    public static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPES=DeferredRegister.create(Registries.RECIPE_SERIALIZER,ID);
    public static final Supplier<net.minecraft.world.item.crafting.RecipeSerializer<ClearPortFrequencyRecipe>> CLEAR_PORT_FREQUENCY=RECIPES.register("clear_port_frequency",()->new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(ClearPortFrequencyRecipe::new));
    public static final Supplier<net.minecraft.world.item.crafting.RecipeSerializer<net.jucent.createbattlecreatures.assembly.MachineModificationRecipe>> MODIFY_MACHINE=RECIPES.register("modify_machine",()->new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(net.jucent.createbattlecreatures.assembly.MachineModificationRecipe::new));
    public static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks(ID);
    public static final DeferredRegister.Items ITEMS=DeferredRegister.createItems(ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES=DeferredRegister.create(Registries.ENTITY_TYPE,ID);
    public static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,ID);
    public static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,ID);
    public static final DeferredBlock<net.jucent.createbattlecreatures.field.FieldToolbox> FIELD_TOOLBOX=BLOCKS.register("field_toolbox",()->new net.jucent.createbattlecreatures.field.FieldToolbox(BlockBehaviour.Properties.of().strength(2.5f).noOcclusion()));
    public static final DeferredBlock<net.jucent.createbattlecreatures.ordnance.ImpactFire> IMPACT_FIRE=BLOCKS.register("impact_fire",()->new net.jucent.createbattlecreatures.ordnance.ImpactFire(BlockBehaviour.Properties.of().replaceable().noCollission().instabreak().noLootTable().lightLevel(s->15).sound(net.minecraft.world.level.block.SoundType.WOOL)));
    public static final DeferredItem<net.jucent.createbattlecreatures.field.FieldToolbox.BoxItem> FIELD_TOOLBOX_ITEM=ITEMS.register("field_toolbox",()->new net.jucent.createbattlecreatures.field.FieldToolbox.BoxItem(FIELD_TOOLBOX.get(),new Item.Properties().stacksTo(1)));
    public static final DeferredItem<net.jucent.createbattlecreatures.field.CommanderItem> COMMANDER=ITEMS.register("commander",()->new net.jucent.createbattlecreatures.field.CommanderItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> REPAIR_KIT=ITEMS.register("portable_repair_kit",()->new Item(new Item.Properties().durability(256)){
        @Override public int getEnchantmentValue(){return 14;}
    });
    public static final Supplier<BlockEntityType<net.jucent.createbattlecreatures.field.FieldToolbox.BoxEntity>> FIELD_TOOLBOX_TYPE=TYPES.register("field_toolbox",()->BlockEntityType.Builder.of(net.jucent.createbattlecreatures.field.FieldToolbox.BoxEntity::new,FIELD_TOOLBOX.get()).build(null));
    public static final Supplier<net.minecraft.world.inventory.MenuType<net.jucent.createbattlecreatures.field.EquipmentMenu>> EQUIPMENT_MENU=MENUS.register("field_equipment",()->net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(net.jucent.createbattlecreatures.field.EquipmentMenu::new));
    public static final Supplier<net.minecraft.world.inventory.MenuType<ReconStationMenu>> RECON_MENU=MENUS.register("recon_station",()->net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(ReconStationMenu::new));
    public static final Supplier<net.minecraft.world.inventory.MenuType<BioFilterMenu>> BIO_FILTER_MENU=MENUS.register("bio_filter",()->net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(BioFilterMenu::new));
    public static final Supplier<net.minecraft.world.inventory.MenuType<TransportMenu>> TRANSPORT_MENU=MENUS.register("transport",()->net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(TransportMenu::new));
    public static final Supplier<net.minecraft.world.inventory.MenuType<AllayCargoMenu>> ALLAY_CARGO_MENU=MENUS.register("allay_cargo",()->net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(AllayCargoMenu::new));
    public static final Supplier<net.minecraft.world.inventory.MenuType<net.jucent.createbattlecreatures.guardian.GuardianCargoMenu>> GUARDIAN_CARGO_MENU=MENUS.register("guardian_cargo",()->new net.minecraft.world.inventory.MenuType<>(net.jucent.createbattlecreatures.guardian.GuardianCargoMenu::new,net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
    public static final Supplier<EntityType<MechanicalAllay>> ALLAY_TYPE=ENTITIES.register("mechanical_allay",()->EntityType.Builder.of(MechanicalAllay::new,MobCategory.MISC).sized(MechanicalAllay.BODY_WIDTH,MechanicalAllay.BODY_HEIGHT).eyeHeight(MechanicalAllay.EYE_HEIGHT).clientTrackingRange(8).updateInterval(3).build(ID+":mechanical_allay"));
    public static final DeferredItem<AllayItem> MECHANICAL_ALLAY=ITEMS.register("mechanical_allay",()->new AllayItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> MAGNET_UPGRADE=ITEMS.registerSimpleItem("magnet_upgrade");
    public static final DeferredItem<Item> CARGO_UPGRADE=ITEMS.registerSimpleItem("cargo_upgrade");
    private static DeferredItem<net.jucent.createbattlecreatures.assembly.AssemblyComponentItem> component(String id,net.jucent.createbattlecreatures.assembly.AssemblyComponentItem.Slot slot,int value){return ITEMS.register(id,()->new net.jucent.createbattlecreatures.assembly.AssemblyComponentItem(new Item.Properties(),slot,value));}
    public static final DeferredItem<net.jucent.createbattlecreatures.assembly.AssemblyComponentItem> BEE_GUN_COMPONENT=component("bee_gun_component",net.jucent.createbattlecreatures.assembly.AssemblyComponentItem.Slot.BEE_WEAPON,1);
    public static final DeferredItem<net.jucent.createbattlecreatures.assembly.AssemblyComponentItem> BEE_SPRAYER_COMPONENT=component("bee_sprayer_component",net.jucent.createbattlecreatures.assembly.AssemblyComponentItem.Slot.BEE_WEAPON,2);
    public static final DeferredItem<net.jucent.createbattlecreatures.assembly.AssemblyComponentItem> BOMB_RACK=component("bomb_rack",net.jucent.createbattlecreatures.assembly.AssemblyComponentItem.Slot.PHANTOM_WEAPON,3);
    public static final DeferredItem<net.jucent.createbattlecreatures.assembly.AssemblyComponentItem> ROCKET_RACK=component("rocket_rack",net.jucent.createbattlecreatures.assembly.AssemblyComponentItem.Slot.PHANTOM_WEAPON,4);
    public static final DeferredItem<net.jucent.createbattlecreatures.assembly.AssemblyComponentItem> ANDESITE_ARMOR=component("andesite_backplate",net.jucent.createbattlecreatures.assembly.AssemblyComponentItem.Slot.ARMOR,1);
    public static final DeferredItem<net.jucent.createbattlecreatures.assembly.AssemblyComponentItem> BRASS_ARMOR=component("brass_backplate",net.jucent.createbattlecreatures.assembly.AssemblyComponentItem.Slot.ARMOR,2);
    public static final DeferredItem<net.jucent.createbattlecreatures.assembly.AssemblyComponentItem> ANDESITE_WINGS=component("andesite_wings",net.jucent.createbattlecreatures.assembly.AssemblyComponentItem.Slot.WINGS,1);
    public static final DeferredItem<net.jucent.createbattlecreatures.assembly.AssemblyComponentItem> BRASS_WINGS=component("brass_wings",net.jucent.createbattlecreatures.assembly.AssemblyComponentItem.Slot.WINGS,2);
    public static final DeferredBlock<TransportBlock> TRANSPORT=BLOCKS.register("transport_station",()->new TransportBlock(BlockBehaviour.Properties.of().strength(3.5f).noOcclusion()));
    public static final Supplier<BlockEntityType<TransportStation>> TRANSPORT_TYPE=TYPES.register("transport_station",()->BlockEntityType.Builder.of(TransportStation::new,TRANSPORT.get()).build(null));
    public static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    public static final Supplier<EntityType<MechanicalBee>> BEE_TYPE=ENTITIES.register("mechanical_bee",()->EntityType.Builder.of(MechanicalBee::new,MobCategory.MISC).sized(.8f,.95f).eyeHeight(.65f).clientTrackingRange(8).updateInterval(3).fireImmune().build(ID+":mechanical_bee"));
    public static final Supplier<EntityType<MechanicalBee>> PARROT_TYPE=ENTITIES.register("mechanical_parrot",()->EntityType.Builder.of(MechanicalBee::new,MobCategory.MISC).sized(.6f,1.1f).eyeHeight(.85f).clientTrackingRange(8).updateInterval(3).fireImmune().build(ID+":mechanical_parrot"));
    public static final DeferredItem<net.jucent.createbattlecreatures.parrot.ParrotItem> MECHANICAL_PARROT=ITEMS.register("mechanical_parrot",()->new net.jucent.createbattlecreatures.parrot.ParrotItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<BeeItem> MECHANICAL_BEE=ITEMS.register("mechanical_bee",()->new BeeItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<BioFilterItem> BIO_FILTER=ITEMS.register("bio_filter",()->new BioFilterItem(new Item.Properties().stacksTo(1)));
    public static final Supplier<EntityType<net.jucent.createbattlecreatures.ordnance.AircraftProjectile>> AIRCRAFT_PROJECTILE=ENTITIES.register("aircraft_projectile",()->EntityType.Builder.<net.jucent.createbattlecreatures.ordnance.AircraftProjectile>of(net.jucent.createbattlecreatures.ordnance.AircraftProjectile::new,MobCategory.MISC).sized(.25f,.25f).clientTrackingRange(8).updateInterval(1).fireImmune().build(ID+":aircraft_projectile"));
    public static final Supplier<EntityType<MechanicalBee>> PHANTOM_TYPE=ENTITIES.register("mechanical_phantom",()->EntityType.Builder.of(MechanicalBee::new,MobCategory.MISC).sized(1.4f,.65f).clientTrackingRange(10).updateInterval(3).fireImmune().build(ID+":mechanical_phantom"));
    public static final DeferredItem<net.jucent.createbattlecreatures.ordnance.PhantomItem> MECHANICAL_PHANTOM=ITEMS.register("mechanical_phantom",()->new net.jucent.createbattlecreatures.ordnance.PhantomItem(new Item.Properties().stacksTo(1),MechanicalBee.NONE));
    public static final DeferredItem<net.jucent.createbattlecreatures.ordnance.PhantomItem> PHANTOM_BOMBER=ITEMS.register("phantom_bomber",()->new net.jucent.createbattlecreatures.ordnance.PhantomItem(new Item.Properties().stacksTo(1),MechanicalBee.BOMB));
    public static final DeferredItem<net.jucent.createbattlecreatures.ordnance.PhantomItem> PHANTOM_ROCKET=ITEMS.register("phantom_rocket",()->new net.jucent.createbattlecreatures.ordnance.PhantomItem(new Item.Properties().stacksTo(1),MechanicalBee.ROCKET));
    public static final DeferredItem<Item> AERIAL_BOMB=ITEMS.registerSimpleItem("aerial_bomb");
    public static final DeferredItem<Item> INCENDIARY_BOMB=ITEMS.register("incendiary_bomb",()->new net.jucent.createbattlecreatures.ordnance.AerialBombItem(new Item.Properties()));
    public static final DeferredItem<Item> ARMOR_PIERCING_BOMB=ITEMS.register("armor_piercing_bomb",()->new net.jucent.createbattlecreatures.ordnance.AerialBombItem(new Item.Properties()));
    public static final DeferredItem<Item> INCENDIARY_ROCKET=ITEMS.registerSimpleItem("incendiary_rocket");
    public static final DeferredItem<Item> HIGH_EXPLOSIVE_ROCKET=ITEMS.registerSimpleItem("high_explosive_rocket");
    public static final DeferredItem<Item> UNCHARGED_REDSTONE_ENERGY_CELL=ITEMS.registerSimpleItem("uncharged_redstone_energy_cell",new Item.Properties().stacksTo(16));
    private static DeferredItem<net.jucent.createbattlecreatures.guardian.GuardianComponentItem> optical(String id,int head){return ITEMS.register(id,()->new net.jucent.createbattlecreatures.guardian.GuardianComponentItem(new Item.Properties(),head));}
    public static final DeferredItem<net.jucent.createbattlecreatures.guardian.GuardianComponentItem> GUARDIAN_LENS=optical("amethyst_convex_lens",0),GUARDIAN_BURST_HEAD=optical("burst_focus_head",1),GUARDIAN_SUSTAINED_HEAD=optical("sustained_focus_head",2),GUARDIAN_BREACHING_HEAD=optical("breaching_focus_head",3);
    public static final DeferredItem<net.jucent.createbattlecreatures.guardian.GuardianComponentItem> GUARDIAN_REDSTONE_LENS=ITEMS.register("redstone_convex_lens",()->new net.jucent.createbattlecreatures.guardian.GuardianComponentItem(new Item.Properties(),0,net.jucent.createbattlecreatures.guardian.GuardianAssembly.REDSTONE)),GUARDIAN_EMERALD_LENS=ITEMS.register("emerald_convex_lens",()->new net.jucent.createbattlecreatures.guardian.GuardianComponentItem(new Item.Properties(),0,net.jucent.createbattlecreatures.guardian.GuardianAssembly.EMERALD));
    public static final DeferredItem<Item> REDSTONE_ENERGY_CELL=ITEMS.register("redstone_energy_cell",()->new net.jucent.createbattlecreatures.guardian.GuardianCellItem(new Item.Properties().stacksTo(16)));
    public static final Supplier<EntityType<MechanicalBee>> GUARDIAN_TYPE=ENTITIES.register("mechanical_guardian",()->EntityType.Builder.of(MechanicalBee::new,MobCategory.MISC).sized(1.05f,.85f).eyeHeight(.42f).clientTrackingRange(10).updateInterval(3).build(ID+":mechanical_guardian"));
    public static final DeferredItem<net.jucent.createbattlecreatures.guardian.GuardianItem> MECHANICAL_GUARDIAN=ITEMS.register("mechanical_guardian",()->new net.jucent.createbattlecreatures.guardian.GuardianItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> INCOMPLETE_MACHINE=ITEMS.registerSimpleItem("incomplete_machine",new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> BEE_DART=ITEMS.registerSimpleItem("bee_dart");
    public static final DeferredItem<Item> EXPLOSIVE_ROUND=ITEMS.registerSimpleItem("explosive_round");
    public static final DeferredItem<Item> PENETRATING_ROUND=ITEMS.registerSimpleItem("penetrating_round");
    public static final DeferredBlock<BeePortBlock> BEE_PORT=BLOCKS.register("bee_port",()->new BeePortBlock(BlockBehaviour.Properties.of().strength(3.5f).noOcclusion()));
    public static final DeferredBlock<BeePortBlock> FLUID_BEE_PORT=BLOCKS.register("fluid_bee_port",()->new BeePortBlock(BlockBehaviour.Properties.of().strength(3.5f).noOcclusion(),true));
    public static final DeferredItem<BlockItem> FLUID_BEE_PORT_ITEM=ITEMS.register("fluid_bee_port",()->new BeePortItem(FLUID_BEE_PORT.get(),new Item.Properties()));
    public static final Supplier<BlockEntityType<BeePortEntity>> BEE_PORT_TYPE=TYPES.register("bee_port",()->BlockEntityType.Builder.of(BeePortEntity::new,BEE_PORT.get(),FLUID_BEE_PORT.get()).build(null));
    public static final DeferredBlock<net.jucent.createbattlecreatures.turret.ShulkerTurretBlock> SHULKER_TURRET=BLOCKS.register("shulker_emplacement",()->new net.jucent.createbattlecreatures.turret.ShulkerTurretBlock(BlockBehaviour.Properties.of().strength(4.5f).noOcclusion()));
    public static final DeferredItem<BlockItem> SHULKER_TURRET_ITEM=ITEMS.register("shulker_emplacement",()->new BeePortItem(SHULKER_TURRET.get(),new Item.Properties()));
    public static final Supplier<BlockEntityType<net.jucent.createbattlecreatures.turret.ShulkerTurret>> SHULKER_TURRET_TYPE=TYPES.register("shulker_emplacement",()->BlockEntityType.Builder.of(net.jucent.createbattlecreatures.turret.ShulkerTurret::new,SHULKER_TURRET.get()).build(null));
    public static final DeferredBlock<ReconStationBlock> RECON_STATION=BLOCKS.register("recon_station",()->new ReconStationBlock(BlockBehaviour.Properties.of().strength(3.5f).noOcclusion()));
    public static final Supplier<BlockEntityType<ReconStationEntity>> RECON_STATION_TYPE=TYPES.register("recon_station",()->BlockEntityType.Builder.of(ReconStationEntity::new,RECON_STATION.get()).build(null));
    public static final DeferredItem<BlockItem> RECON_STATION_ITEM=ITEMS.register("recon_station",()->new ReconStationItem(RECON_STATION.get(),new Item.Properties()));
    public static final Supplier<EntityType<ReconBat>> RECON_BAT_TYPE=ENTITIES.register("recon_bat",()->EntityType.Builder.of(ReconBat::new,MobCategory.MISC).sized(.65f,.5f).clientTrackingRange(8).updateInterval(3).build(ID+":recon_bat"));
    public static final DeferredItem<ReconBatItem> RECON_BAT_ITEM=ITEMS.register("recon_bat",()->new ReconBatItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<NetworkBinderItem> NETWORK_BINDER=ITEMS.register("network_binder",()->new NetworkBinderItem(new Item.Properties().stacksTo(1)));
    public static final Supplier<CreativeModeTab> MAIN_TAB=TABS.register("main",()->CreativeModeTab.builder().title(Component.translatable("itemGroup."+ID)).icon(()->new ItemStack(MECHANICAL_BEE.get())).displayItems((parameters,output)->{output.accept(BEE_PORT.get());output.accept(FLUID_BEE_PORT.get());output.accept(RECON_STATION.get());output.accept(TRANSPORT.get());output.accept(SHULKER_TURRET.get());output.accept(MECHANICAL_BEE.get());output.accept(RECON_BAT_ITEM.get());output.accept(MECHANICAL_PHANTOM.get());output.accept(MECHANICAL_PARROT.get());output.accept(MECHANICAL_GUARDIAN.get());output.accept(MECHANICAL_ALLAY.get());output.accept(MAGNET_UPGRADE.get());output.accept(CARGO_UPGRADE.get());output.accept(BEE_GUN_COMPONENT.get());output.accept(BEE_SPRAYER_COMPONENT.get());output.accept(BOMB_RACK.get());output.accept(ROCKET_RACK.get());output.accept(ANDESITE_ARMOR.get());output.accept(BRASS_ARMOR.get());output.accept(ANDESITE_WINGS.get());output.accept(BRASS_WINGS.get());output.accept(BIO_FILTER.get());output.accept(BEE_DART.get());output.accept(EXPLOSIVE_ROUND.get());output.accept(PENETRATING_ROUND.get());output.accept(AERIAL_BOMB.get());output.accept(INCENDIARY_BOMB.get());output.accept(ARMOR_PIERCING_BOMB.get());output.accept(INCENDIARY_ROCKET.get());output.accept(HIGH_EXPLOSIVE_ROCKET.get());output.accept(REDSTONE_ENERGY_CELL.get());output.accept(UNCHARGED_REDSTONE_ENERGY_CELL.get());output.accept(GUARDIAN_REDSTONE_LENS.get());output.accept(GUARDIAN_LENS.get());output.accept(GUARDIAN_EMERALD_LENS.get());output.accept(GUARDIAN_BURST_HEAD.get());output.accept(GUARDIAN_SUSTAINED_HEAD.get());output.accept(GUARDIAN_BREACHING_HEAD.get());}).build());
    public BionicTechMod(IEventBus bus){
        NeoForge.EVENT_BUS.register(net.jucent.createbattlecreatures.field.FieldService.class);
        bus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event)->event.enqueueWork(()->{
            if(net.neoforged.fml.ModList.get().isLoaded("curios"))net.jucent.createbattlecreatures.field.ToolboxCurios.register();
        }));
        bus.addListener(net.jucent.createbattlecreatures.field.FieldPackets::register);
        bus.addListener((net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e)->{if(e.getTabKey().location().equals(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ID,"main"))){e.accept(FIELD_TOOLBOX_ITEM.get());e.accept(COMMANDER.get());e.accept(REPAIR_KIT.get());}});
        ITEMS.register("transport_station",()->new BeePortItem(TRANSPORT.get(),new Item.Properties()));
        ITEMS.register("bee_port",()->new BeePortItem(BEE_PORT.get(),new Item.Properties()));
        BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);TYPES.register(bus);TABS.register(bus);MENUS.register(bus);RECIPES.register(bus);SOUNDS.register(bus);
        bus.addListener((net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent e)->{e.put(ALLAY_TYPE.get(),MechanicalAllay.attributes().build());e.put(BEE_TYPE.get(),MechanicalBee.attributes().build());e.put(PHANTOM_TYPE.get(),MechanicalBee.attributes().build());e.put(PARROT_TYPE.get(),MechanicalBee.attributes().build());e.put(GUARDIAN_TYPE.get(),MechanicalBee.attributes().build());e.put(RECON_BAT_TYPE.get(),ReconBat.attributes().build());});
        bus.addListener(TargetMarksPayload::register);bus.addListener(StationUi::register);bus.addListener(this::capabilities);bus.addListener(LegacyBeeIds::aliases);
        NeoForge.EVENT_BUS.register(new BeeEvents());NeoForge.EVENT_BUS.register(new net.jucent.createbattlecreatures.assembly.CreateMachineAssembly());
        NeoForge.EVENT_BUS.register(new CombatService());NeoForge.EVENT_BUS.register(new MachineRecovery());
    }
    private void capabilities(RegisterCapabilitiesEvent event){
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,SHULKER_TURRET_TYPE.get(),(be,side)->side==be.supplyFace()?be.ammunition:null);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,TRANSPORT_TYPE.get(),(be,side)->side==Direction.DOWN?be.automation():null);
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,BEE_PORT_TYPE.get(),(be,side)->be.fluidPort()?null:be.items);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,BEE_PORT_TYPE.get(),(be,side)->be.fluidPort()&&side==Direction.DOWN?be.tank:null);
    }
}
