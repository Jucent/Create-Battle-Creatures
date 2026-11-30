package net.jucent.createbattlecreatures.client;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.bee.BeePortEntity;
import net.jucent.createbattlecreatures.field.FieldToolbox;
import net.jucent.createbattlecreatures.turret.ShulkerTurret;
import net.jucent.createbattlecreatures.transport.TransportStation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.phys.Vec3;

final class EquipmentPonder {
    private static final BlockPos CENTER = new BlockPos(3,1,3);

    static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(BionicTechMod.BEE_PORT.getId(), BionicTechMod.FLUID_BEE_PORT.getId())
            .addStoryBoard("supply_ports", EquipmentPonder::supply);
        helper.forComponents(BionicTechMod.BEE_PORT.getId(), BionicTechMod.FLUID_BEE_PORT.getId())
            .addStoryBoard("port_refill", WorkshopPonder::refill);
        helper.addStoryBoard(BionicTechMod.FIELD_TOOLBOX.getId(), "field_toolbox", EquipmentPonder::toolbox);
        helper.addStoryBoard(BionicTechMod.SHULKER_TURRET.getId(), "shulker_emplacement", EquipmentPonder::turret);
        helper.addStoryBoard(BionicTechMod.SHULKER_TURRET.getId(), "shulker_emplacement", WorkshopPonder::turretNetwork);
        helper.addStoryBoard(BionicTechMod.TRANSPORT.getId(), "transport_station", EquipmentPonder::transport);
    }

    static void plate(SceneBuilder scene, String id, String title) {
        scene.title(id,title);
        scene.configureBasePlate(0,0,7);
        scene.scaleSceneView(.85f);
        scene.showBasePlate();
        scene.idle(10);
    }

    static void reveal(SceneBuilder scene, SceneBuildingUtil util, BlockPos pos) {
        scene.world().showSection(util.select().position(pos),Direction.DOWN);
        scene.idle(10);
    }

    private static void tip(SceneBuilder scene, BlockPos pos, int ticks, String text) {
        scene.overlay().showText(ticks).pointAt(pos.getCenter()).placeNearTarget().attachKeyFrame().text(text);
        scene.idle(ticks+5);
    }

    static void finish(SceneBuilder scene) {
        var plate = scene.getScene();
        double x = plate.getBasePlateOffsetX();
        double z = plate.getBasePlateOffsetZ();
        int size = plate.getBasePlateSize();
        scene.overlay().chaseBoundingBoxOutline(PonderPalette.GREEN, "completion_plate",
            new net.minecraft.world.phys.AABB(x, 1.02, z, x + size, 1.04, z + size), 12);
        scene.idle(20);
        scene.markAsFinished();
    }

    private static void supply(SceneBuilder scene, SceneBuildingUtil util) {
        var station = new BlockPos(2,1,2);
        var items = new BlockPos(2,1,4);
        var fluids = new BlockPos(4,1,4);
        plate(scene,"supply_ports","Setting up Supply Ports");
        reveal(scene,util,station);
        scene.overlay().showControls(station.getCenter(),Pointing.DOWN,44).rightClick().withItem(new ItemStack(BionicTechMod.BEE_PORT.get()));
        tip(scene,station,85,"Use a port item on a Recon Station to copy its network, then place it.");
        reveal(scene,util,items);
        scene.overlay().showControls(items.getCenter(),Pointing.DOWN,44).rightClick().withItem(new ItemStack(BionicTechMod.MECHANICAL_BEE.get()));
        scene.world().modifyBlockEntity(items,BeePortEntity.class,port->port.displayDocked=1);
        tip(scene,items,95,"Place an assembled bee near a matching port. It docks automatically and lights one indicator.");
        reveal(scene,util,fluids);
        scene.overlay().showOutline(PonderPalette.INPUT,"port_supplies",util.select().position(items),95);
        scene.overlay().showOutline(PonderPalette.OUTPUT,"port_fluid",util.select().position(fluids),95);
        tip(scene,fluids,95,"Item ports reload ammunition and cells. Fluid ports refill sprayer bees.");
        finish(scene);
    }

    private static void toolbox(SceneBuilder scene, SceneBuildingUtil util) {
        plate(scene,"field_toolbox","Taking a Squad into the Field");
        reveal(scene,util,CENTER);
        scene.overlay().showControls(CENTER.getCenter(),Pointing.DOWN,40).rightClick();
        scene.world().modifyBlockEntity(CENTER,FieldToolbox.BoxEntity.class,box->{box.lid=1;box.previousLid=1;});
        tip(scene,CENTER,90,"Open the toolbox, store your machines and assign them to a squad.");
        scene.overlay().showControls(CENTER.getCenter(),Pointing.DOWN,40).rightClick().withItem(new ItemStack(BionicTechMod.COMMANDER.get()));
        tip(scene,CENTER,85,"Use the Commander on the placed toolbox to link it.");
        scene.overlay().showControls(CENTER.getCenter(),Pointing.DOWN,40).whileSneaking().rightClick();
        scene.world().modifyBlockEntity(CENTER,FieldToolbox.BoxEntity.class,box->{box.lid=0;box.previousLid=0;});
        tip(scene,CENTER,85,"Sneak and use an empty hand to pick up the toolbox. Carry it to launch a squad.");
        scene.world().hideSection(util.select().position(CENTER),Direction.UP);
        var hand = CENTER.getCenter().add(0,.4,0);
        scene.overlay().showControls(hand,Pointing.DOWN,45).rightClick().withItem(new ItemStack(BionicTechMod.COMMANDER.get()));
        scene.overlay().showText(105).attachKeyFrame().pointAt(hand)
            .text("With the linked Commander, hold Alt and scroll to Follow. Use it to launch the selected squad.");
        scene.idle(110);
        finish(scene);
    }

    private static void transport(SceneBuilder scene, SceneBuildingUtil util) {
        var station = CENTER.above();
        var lever = station.east();
        var ground = new Vec3(1.65,1.1,4.5);
        var hatch = new Vec3(3.5,3.15,3.5);
        plate(scene,"transport_station","Collecting Dropped Items");
        reveal(scene,util,CENTER);
        reveal(scene,util,station);
        scene.overlay().showControls(hatch,Pointing.DOWN,40).rightClick().withItem(new ItemStack(BionicTechMod.MECHANICAL_ALLAY.get()));
        tip(scene,station,80,"Use a Mechanical Allay on the station to dock it.");
        reveal(scene,util,lever);
        scene.overlay().showControls(lever.getCenter(),Pointing.DOWN,35).rightClick();
        scene.world().modifyBlock(lever,state->state.setValue(LeverBlock.POWERED,true),false);
        tip(scene,lever,85,"Power the station with redstone to collect nearby dropped items.");
        var item = scene.world().createEntity(level->{var entity=new ItemEntity(level,ground.x,ground.y,ground.z,new ItemStack(Items.IRON_NUGGET));entity.setNoGravity(true);entity.setDeltaMovement(Vec3.ZERO);return entity;});
        scene.world().modifyBlockEntity(station,TransportStation.class,port->{port.door=1;port.previousDoor=1;});
        var allay = scene.world().createEntity(level->{var entity=BionicTechMod.ALLAY_TYPE.get().create(level);if(entity!=null)entity.setPos(hatch);return entity;});
        ReconStationPonder.fly(scene,allay,hatch,ground.add(0,.24,0),24);
        scene.world().modifyEntity(item,entity->entity.discard());
        ReconStationPonder.fly(scene,allay,ground.add(0,.24,0),hatch,24);
        scene.world().modifyEntity(allay,entity->entity.discard());
        scene.world().modifyBlockEntity(station,TransportStation.class,port->{port.door=0;port.previousDoor=0;});
        scene.overlay().showOutline(PonderPalette.OUTPUT,"collection_output",util.select().position(CENTER),90);
        tip(scene,CENTER,90,"The Allay unloads into the station or a container directly below it.");
        scene.overlay().showControls(station.getCenter().add(-.5,0,0),Pointing.DOWN,40).rightClick().withItem(new ItemStack(com.simibubi.create.AllItems.FILTER.get()));
        tip(scene,station,85,"Add a Create Filter on the side to choose what gets collected.");
        finish(scene);
    }

    private static void turret(SceneBuilder scene, SceneBuildingUtil util) {
        var mount = CENTER.above();
        var lever = CENTER.east();
        plate(scene,"shulker_emplacement","Supplying a Shulker Emplacement");
        reveal(scene,util,CENTER);
        reveal(scene,util,mount);
        scene.overlay().showOutline(PonderPalette.INPUT,"turret_feed",util.select().position(CENTER),85);
        scene.overlay().showControls(CENTER.getCenter(),Pointing.DOWN,40).withItem(new ItemStack(BionicTechMod.BEE_DART.get()));
        tip(scene,CENTER,85,"Put ammunition in a container against the base. When floor-mounted, feed it from below.");
        reveal(scene,util,lever);
        scene.overlay().showControls(lever.getCenter(),Pointing.DOWN,35).rightClick();
        scene.world().modifyBlock(lever,state->state.setValue(LeverBlock.POWERED,true),false);
        scene.world().modifyBlockEntity(mount,ShulkerTurret.class,turret->turret.powered=true);
        tip(scene,lever,90,"Enable a standalone emplacement with redstone. A linked Recon Station can enable it instead.");
        scene.world().modifyBlockEntity(mount,ShulkerTurret.class,turret->{turret.open=1;turret.previousOpen=1;});
        tip(scene,mount,90,"It opens when it finds a target in range. Keep the field of view clear.");
        finish(scene);
    }
}
