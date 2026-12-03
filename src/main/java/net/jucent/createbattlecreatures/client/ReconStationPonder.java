package net.jucent.createbattlecreatures.client;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.EntityElement;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.jucent.createbattlecreatures.BionicTechMod;
import net.jucent.createbattlecreatures.combat.ReconStationEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class ReconStationPonder implements PonderPlugin {
    private static final BlockPos STATION = new BlockPos(2, 1, 4);

    @Override public String getModId() { return BionicTechMod.ID; }

    @Override public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(BionicTechMod.RECON_STATION.getId(), BionicTechMod.RECON_BAT_ITEM.getId())
            .addStoryBoard("recon_station", ReconStationPonder::basics);
        helper.forComponents(BionicTechMod.RECON_STATION.getId(), BionicTechMod.RECON_BAT_ITEM.getId())
            .addStoryBoard("recon_station", ReconStationPonder::alarmChannels);
        EquipmentPonder.register(helper);
        WorkshopPonder.register(helper);
    }

    private static void basics(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("recon_station", "Setting up a Recon Station");
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(.9f);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().position(STATION), Direction.DOWN);
        scene.idle(15);

        Vec3 hatch = new Vec3(2.28125, 1.8, 4.28125);
        Vec3 controls = new Vec3(2.7, 1.8125, 4.7);
        scene.overlay().showText(75).attachKeyFrame().pointAt(hatch).placeNearTarget()
            .text("A Recon Station can house up to four Recon Bats.");
        scene.idle(80);
        scene.overlay().showControls(hatch, Pointing.DOWN, 38).rightClick().withItem(new ItemStack(BionicTechMod.RECON_BAT_ITEM.get()));
        scene.overlay().showText(75).attachKeyFrame().pointAt(hatch)
            .text("Use a Recon Bat on the station to dock it.");
        scene.idle(22);
        scene.world().modifyBlockEntity(STATION, ReconStationEntity.class, station -> station.displayDocked = 1);
        scene.idle(58);

        scene.overlay().showControls(controls, Pointing.DOWN, 32).rightClick();
        scene.overlay().showText(95).attachKeyFrame().pointAt(controls).placeNearTarget()
            .text("Open the station and select a bat with the colored buttons. Choose Normal or Urgent to launch its patrol.");
        scene.idle(100);
        scene.world().modifyBlockEntity(STATION, ReconStationEntity.class, station -> {
            station.displayDocked = 0;
            station.displayDoor = true;
            station.displayDoorMask = 1;
        });
        scene.idle(8);
        var bat = scene.world().createEntity(level -> {
            var entity = BionicTechMod.RECON_BAT_TYPE.get().create(level);
            if (entity != null) {
                entity.setPos(hatch);
                entity.previewReturn();
            }
            return entity;
        });
        Vec3 air = new Vec3(hatch.x, 2.95, hatch.z);
        Vec3 patrol = new Vec3(4.7, 2.75, 2.65);
        fly(scene, bat, hatch, air, 20);
        scene.world().modifyBlockEntity(STATION, ReconStationEntity.class, station -> {
            station.displayDoor = false;
            station.displayDoorMask = 0;
            station.displayActive = 1;
        });
        fly(scene, bat, air, patrol, 26);

        Vec3 target = new Vec3(5, 1, 2);
        var hostile = scene.world().createEntity(level -> {
            var entity = EntityType.HUSK.create(level);
            if (entity != null) {
                entity.setPos(target);
                entity.setNoAi(true);
                entity.setNoGravity(true);
            }
            return entity;
        });
        scene.idle(12);
        scene.world().modifyEntity(hostile, entity -> entity.setGlowingTag(true));
        scene.world().modifyBlockEntity(STATION, ReconStationEntity.class, station -> station.displayAlarm = 1);
        scene.overlay().chaseBoundingBoxOutline(PonderPalette.RED, "recon_target",
            new AABB(target.add(-.37, 0, -.37), target.add(.37, 1.98, .37)), 90);
        scene.overlay().showText(90).attachKeyFrame().colored(PonderPalette.RED).pointAt(target.add(0, 1.2, 0))
            .text("Bats use sonar to mark hostiles inside their patrol area. Leaves and fluids let echoes through; solid blocks can stop them.");
        scene.idle(95);
        scene.overlay().showText(140).attachKeyFrame().pointAt(STATION.getCenter())
            .text("In the bat’s squad editor, choose Follow Patrol to keep combat aircraft with the bat between contacts. Port Requests launches them only when needed.");scene.idle(145);
        EquipmentPonder.finish(scene);
    }

    private static void alarmChannels(SceneBuilder scene,SceneBuildingUtil util){
        scene.title("recon_alarm","Configuring Recon Bat alarm channels");
        scene.configureBasePlate(0,0,7);scene.scaleSceneView(.9f);scene.showBasePlate();scene.idle(10);
        scene.world().showSection(util.select().position(STATION),Direction.DOWN);scene.idle(15);
        Vec3 controls=STATION.getCenter().add(.2,.3,.2);
        scene.overlay().showControls(controls,Pointing.DOWN,40).rightClick();
        scene.overlay().showText(105).attachKeyFrame().pointAt(controls).placeNearTarget()
            .text("Open the station and select a bat. Enter map editing, then click the redstone-dust toolbar button to edit its alarm channels.");scene.idle(110);
        scene.overlay().showControls(controls.add(-.3,.3,0),Pointing.DOWN,45).withItem(new ItemStack(net.minecraft.world.item.Items.IRON_INGOT));
        scene.overlay().showControls(controls.add(.3,.3,0),Pointing.DOWN,45).withItem(new ItemStack(net.minecraft.world.item.Items.DIAMOND));
        scene.overlay().showText(100).attachKeyFrame().pointAt(controls).placeNearTarget()
            .text("Pick up an item from the inventory below and click a frequency sample. Samples do not consume items. Right-click to clear; confirm to return to the map.");scene.idle(105);
        var link=new BlockPos(4,1,3);var lamp=new BlockPos(5,1,3);
        scene.world().setBlock(link,com.simibubi.create.AllBlocks.REDSTONE_LINK.getDefaultState().setValue(com.simibubi.create.content.redstone.link.RedstoneLinkBlock.RECEIVER,true),false);
        scene.world().setBlock(lamp,net.minecraft.world.level.block.Blocks.REDSTONE_LAMP.defaultBlockState(),false);
        scene.world().showSection(util.select().position(link),Direction.DOWN);scene.world().showSection(util.select().position(lamp),Direction.DOWN);
        scene.overlay().showControls(link.getCenter().add(-.2,.6,0),Pointing.DOWN,40).withItem(new ItemStack(net.minecraft.world.item.Items.IRON_INGOT));
        scene.overlay().showControls(link.getCenter().add(.2,.6,0),Pointing.DOWN,40).withItem(new ItemStack(net.minecraft.world.item.Items.DIAMOND));
        scene.overlay().showText(100).attachKeyFrame().pointAt(link.getCenter()).placeNearTarget()
            .text("Set a Create Redstone Link to receiver mode and use the same two items in the same order, within wireless range.");scene.idle(105);
        scene.world().modifyBlockEntity(STATION,ReconStationEntity.class,station->station.displayAlarm=1);
        scene.world().modifyBlock(link,state->state.setValue(com.simibubi.create.content.redstone.link.RedstoneLinkBlock.POWERED,true),false);
        scene.world().modifyBlock(lamp,state->state.setValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT,true),false);
        scene.effects().indicateRedstone(link);
        scene.overlay().showText(105).attachKeyFrame().colored(PonderPalette.RED).pointAt(lamp.getCenter())
            .text("That bat's tracked contacts set the alarm strength. When those contacts clear, the output falls to zero. Bats sharing the same pair share a channel.");scene.idle(110);
        scene.world().modifyBlockEntity(STATION,ReconStationEntity.class,station->station.displayAlarm=0);
        scene.world().modifyBlock(link,state->state.setValue(com.simibubi.create.content.redstone.link.RedstoneLinkBlock.POWERED,false),false);
        scene.world().modifyBlock(lamp,state->state.setValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT,false),false);
        scene.idle(20);EquipmentPonder.finish(scene);
    }

    static void fly(SceneBuilder scene, ElementLink<EntityElement> bat, Vec3 from, Vec3 to, int ticks) {
        Vec3 delta = to.subtract(from);
        float yaw = (float) Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90;
        for (int i = 1; i <= ticks; i++) {
            double progress = (double) i / ticks;
            Vec3 step = from.lerp(to, progress * progress * (3 - 2 * progress));
            scene.world().modifyEntity(bat, entity -> {
                entity.setPos(step);
                if (delta.horizontalDistanceSqr() > .01) {
                    entity.setYRot(yaw);
                    entity.setYBodyRot(yaw);
                }
            });
            scene.idle(1);
        }
    }
}
