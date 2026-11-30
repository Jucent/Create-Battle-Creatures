package net.jucent.createbattlecreatures.client;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.EntityElement;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.jucent.createbattlecreatures.bee.BeePortEntity;
import net.jucent.createbattlecreatures.bee.MechanicalBee;
import net.jucent.createbattlecreatures.combat.ReconStationEntity;
import net.jucent.createbattlecreatures.ordnance.AircraftAmmunition;
import net.jucent.createbattlecreatures.transport.MechanicalAllay;
import net.jucent.createbattlecreatures.turret.ShulkerTurret;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static net.jucent.createbattlecreatures.BionicTechMod.*;

final class WorkshopPonder {
    private static final BlockPos CENTER = new BlockPos(3, 1, 3);
    private static final Vec3 BENCH = new Vec3(3.5, 1, 3.5);

    static double wingTime(net.minecraft.world.level.Level level,double time){
        return level instanceof net.createmod.ponder.api.level.PonderLevel?time*.35:time;
    }

    static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.addStoryBoard(MECHANICAL_BEE.getId(), "supply_ports", WorkshopPonder::bee);
        helper.addStoryBoard(MECHANICAL_PARROT.getId(), "supply_ports", WorkshopPonder::parrot);
        helper.forComponents(MECHANICAL_PHANTOM.getId(), PHANTOM_BOMBER.getId(), PHANTOM_ROCKET.getId())
            .addStoryBoard("supply_ports", WorkshopPonder::phantom);
        helper.addStoryBoard(MECHANICAL_GUARDIAN.getId(), "supply_ports", WorkshopPonder::guardian);
        helper.addStoryBoard(MECHANICAL_ALLAY.getId(), "supply_ports", WorkshopPonder::allay);
    }

    static void refill(SceneBuilder scene, SceneBuildingUtil util) {
        EquipmentPonder.plate(scene, "port_refill", "Refilling Docked Machines");
        var itemPort = new BlockPos(2, 1, 4);
        var hopper = itemPort.east();
        var chest = hopper.above();
        EquipmentPonder.reveal(scene, util, itemPort);
        stage(scene, util, hopper, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.WEST));
        stage(scene, util, chest, Blocks.CHEST.defaultBlockState());
        scene.overlay().showOutline(PonderPalette.INPUT, "item_feed", util.select().position(hopper), 75);
        cueIcon(scene, chest.getCenter(), BEE_DART.get(), true);
        caption(scene, chest.getCenter(), "Feed the item port with a hopper. Load ammunition that matches each machine.");
        scene.idle(20);
        var ammo = scene.world().createItemEntity(chest.getCenter(), Vec3.ZERO, new ItemStack(BEE_DART.get()));
        moveSupply(scene, ammo, chest.getCenter(), hopper.getCenter());
        moveSupply(scene, ammo, hopper.getCenter(), itemPort.getCenter());
        scene.world().modifyEntity(ammo, entity -> entity.discard());
        scene.idle(29);
        scene.world().modifyBlockEntity(itemPort, BeePortEntity.class, port -> port.displayDocked = 1);
        scene.effects().indicateSuccess(itemPort);
        cue(scene, chest.getCenter(), REDSTONE_ENERGY_CELL.get(), true, "Guardians use charged redstone cells. The port passes supplies to machines while docked.");
        scene.world().hideSection(util.select().fromTo(itemPort, chest), Direction.UP);
        scene.idle(12);

        var intake = new BlockPos(3, 1, 3);
        var liquidPort = intake.above();
        var pump = intake.west();
        var source = pump.west();
        var cog = pump.north();
        var drive = cog.west();
        stage(scene, util, source, Blocks.LAVA.defaultBlockState());
        stage(scene, util, pump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        stage(scene, util, intake, AllBlocks.FLUID_PIPE.getDefaultState()
            .setValue(BlockStateProperties.UP, true).setValue(BlockStateProperties.WEST, true)
            .setValue(BlockStateProperties.DOWN, false).setValue(BlockStateProperties.EAST, false)
            .setValue(BlockStateProperties.NORTH, false).setValue(BlockStateProperties.SOUTH, false));
        EquipmentPonder.reveal(scene, util, liquidPort);
        stage(scene, util, cog, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        stage(scene, util, drive, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        var create = new CreateSceneBuilder(scene);
        create.world().setKineticSpeed(util.select().fromTo(drive, cog), 32);
        create.world().setKineticSpeed(util.select().position(pump), -32);
        create.effects().rotationDirectionIndicator(pump);
        scene.overlay().showOutline(PonderPalette.INPUT, "fluid_feed", util.select().position(intake), 75);
        cueIcon(scene, intake.getCenter(), Items.LAVA_BUCKET, false);
        caption(scene, intake.getCenter(), "Connect a pipe to the bottom of the fluid port. Drive the pump to draw from a lava source.");
        scene.idle(20);
        streak(scene, source.getCenter(), intake.getCenter(), ParticleTypes.DRIPPING_LAVA);
        streak(scene, intake.getCenter(), liquidPort.getCenter(), ParticleTypes.DRIPPING_LAVA);
        scene.idle(59);
        scene.world().modifyBlockEntity(liquidPort, BeePortEntity.class, port -> port.displayDocked = 1);
        scene.effects().indicateSuccess(liquidPort);
        cue(scene, liquidPort.getCenter(), BEE_SPRAYER_COMPONENT.get(), false, "Sprayer bees stay docked for servicing and launch when their tanks reach the required level.");
        EquipmentPonder.finish(scene);
    }

    static void turretNetwork(SceneBuilder scene, SceneBuildingUtil util) {
        EquipmentPonder.plate(scene, "turret_network", "Linking a Shulker Emplacement");
        var station = new BlockPos(2, 1, 4);
        var mount = CENTER.above();
        stage(scene, util, station, RECON_STATION.get().defaultBlockState());
        cue(scene, station.getCenter(), SHULKER_TURRET_ITEM.get(), true, "Use the emplacement item on your Recon Station, then place the linked emplacement within range.");
        EquipmentPonder.reveal(scene, util, CENTER);
        EquipmentPonder.reveal(scene, util, mount);
        var allowed = new Vec3(3.5, 1, 1.5);
        var excluded = new Vec3(5.5, 1, 2.5);
        var husk = actor(scene, EntityType.HUSK, allowed);
        actor(scene, EntityType.ZOMBIE, excluded);
        cue(scene, allowed.add(0, 1, 0), BIO_FILTER.get(), true, "Use the Biological Filter on a Husk to record a sample. Use it in the air and set a rule that matches Husks.");
        cue(scene, station.getCenter(), BIO_FILTER.get(), true, "Use the configured filter on the Recon Station to install it. Enable the station and keep the emplacement supplied.");
        scene.world().modifyBlockEntity(station, ReconStationEntity.class, block -> block.displayActive = 1);
        scene.world().modifyBlockEntity(mount, ShulkerTurret.class, turret -> {
            turret.powered = true;
            turret.open = turret.previousOpen = 1;
            turret.yaw = turret.previousYaw = 180;
        });
        scene.overlay().chaseBoundingBoxOutline(PonderPalette.RED, "turret_allowed", targetBox(allowed), 80);
        scene.overlay().chaseBoundingBoxOutline(PonderPalette.GREEN, "turret_excluded", targetBox(excluded), 80);
        caption(scene, allowed.add(0, 1, 0), "Linked emplacements follow the station's filter. Here the Husk is targeted and the Zombie is ignored.");
        streak(scene, mount.getCenter(), allowed.add(0, 1, 0), ParticleTypes.CRIT);
        scene.world().modifyEntity(husk, entity -> entity.setGlowingTag(true));
        scene.idle(75);
        EquipmentPonder.finish(scene);
    }

    private static void bee(SceneBuilder scene, SceneBuildingUtil util) {
        EquipmentPonder.plate(scene, "assemble_bee", "Equipping a Mechanical Bee");
        var machine = actor(scene, BEE_TYPE.get(), BENCH);
        install(scene, machine, BEE_GUN_COMPONENT.get(), MechanicalBee.ITEM, "Use the gun assembly on your grounded bee to install it.");
        demonstrate(scene, machine, BEE_DART.get(), ParticleTypes.CRIT, "The gun assembly fires ammunition from the bee's item storage.");
        remove(scene, machine, 0, "Empty the cargo and use a wrench to remove the fitted assembly before swapping.");
        install(scene, machine, BEE_SPRAYER_COMPONENT.get(), MechanicalBee.FLUID, "Use the sprayer assembly to fit a tank and nozzle instead.");
        demonstrate(scene, machine, Items.LAVA_BUCKET, ParticleTypes.LAVA, "The sprayer uses supported liquids such as lava. Refill it at a fluid port.");
        EquipmentPonder.finish(scene);
    }

    private static void parrot(SceneBuilder scene, SceneBuildingUtil util) {
        EquipmentPonder.plate(scene, "assemble_parrot", "Equipping a Mechanical Parrot");
        var machine = actor(scene, PARROT_TYPE.get(), BENCH);
        install(scene, machine, BEE_GUN_COMPONENT.get(), MechanicalBee.ITEM, "Use a gun assembly on your grounded parrot. It does not accept a sprayer.");
        var target = new Vec3(5.5, 3, 1.5);
        actor(scene, EntityType.PHANTOM, target);
        cueIcon(scene, BENCH.add(0, 1, 0), BEE_DART.get(), false);
        caption(scene, target, "Supply standard darts. The interceptor engages airborne targets.");
        var air = BENCH.add(0, 1.65, 0);
        ReconStationPonder.fly(scene, machine, BENCH, air, 20);
        streak(scene, air.add(0, .35, 0), target, ParticleTypes.CRIT);
        ReconStationPonder.fly(scene, machine, air, BENCH, 20);
        scene.idle(38);
        EquipmentPonder.finish(scene);
    }

    private static void phantom(SceneBuilder scene, SceneBuildingUtil util) {
        EquipmentPonder.plate(scene, "assemble_phantom", "Equipping a Mechanical Phantom");
        var machine = actor(scene, PHANTOM_TYPE.get(), BENCH);
        int wings = 1 << 5, armor = 2 << 3;
        install(scene, machine, ANDESITE_WINGS.get(), wings, "Use a set of wings on your grounded phantom. It needs wings and a weapon rack to fly.");
        install(scene, machine, BRASS_ARMOR.get(), wings | armor, "Add an optional backplate for more durability. Wings and backplates come in andesite and brass.");
        install(scene, machine, BOMB_RACK.get(), wings | armor | MechanicalBee.BOMB, "Fit a bomb rack and stock aerial bombs to attack from above.");
        demonstrate(scene, machine, AERIAL_BOMB.get(), ParticleTypes.EXPLOSION, "The bomber releases its payload downward over the target.", true);
        remove(scene, machine, wings | armor, "Unload the machine and remove the rack with a wrench before replacing it.");
        install(scene, machine, ROCKET_RACK.get(), wings | armor | MechanicalBee.ROCKET, "Fit a rocket rack to fire at targets from a distance.");
        var air=BENCH.add(0,1.5,0);
        var release=air.add(.45,0,-.25);
        var impact=new Vec3(5.8,1.1,1.65);
        cueIcon(scene,BENCH.add(0,1,0),HIGH_EXPLOSIVE_ROCKET.get(),false);
        scene.overlay().showText(100).pointAt(impact).attachKeyFrame().placeNearTarget()
            .text("Stock the rocket rack with incendiary or high-explosive rockets.");
        payload(scene,machine,AircraftAmmunition.HIGH_EXPLOSIVE_ROCKET,true);
        ReconStationPonder.fly(scene,machine,BENCH,air,18);
        ReconStationPonder.fly(scene,machine,air,release,8);
        payload(scene,machine,AircraftAmmunition.HIGH_EXPLOSIVE_ROCKET,false);
        projectile(scene,AircraftAmmunition.HIGH_EXPLOSIVE_ROCKET,release.add(.2,.25,-.18),impact,15);
        emit(scene,impact,ParticleTypes.EXPLOSION,Vec3.ZERO,1);
        ReconStationPonder.fly(scene,machine,release,BENCH,20);
        scene.idle(42);
        EquipmentPonder.finish(scene);
    }

    private static void guardian(SceneBuilder scene, SceneBuildingUtil util) {
        EquipmentPonder.plate(scene, "assemble_guardian", "Equipping a Mechanical Guardian");
        var bench = BENCH.add(0,.6,0);
        var machine = actor(scene, GUARDIAN_TYPE.get(), bench);
        install(scene, machine, GUARDIAN_BURST_HEAD.get(), 1, "Use a focus head on your grounded guardian before adding a lens.");
        install(scene, machine, GUARDIAN_REDSTONE_LENS.get(), 1 | (1 << 2), "Fit a redstone lens for standard charging and damage. Remove the lens first when disassembling.");
        var air = BENCH.add(0, 1.45, 0);
        var impact = new Vec3(5.5, 1.75, 2.5);
        cueIcon(scene, BENCH.add(0, 1, 0), REDSTONE_ENERGY_CELL.get(), false);
        caption(scene, impact, "Supply charged redstone cells. A burst shot also damages enemies near its impact.");
        ReconStationPonder.fly(scene, machine, bench, air, 18);
        beamCharge(scene,machine,impact,16);
        beam(scene,machine,impact,3,1);
        emit(scene, impact, ParticleTypes.EXPLOSION, Vec3.ZERO, 1);
        scene.overlay().chaseBoundingBoxOutline(PonderPalette.RED, "burst_impact",
            new AABB(impact.add(-.65, -.65, -.65), impact.add(.65, .65, .65)), 32);
        scene.idle(9);
        beam(scene,machine,impact,0,0);
        ReconStationPonder.fly(scene, machine, air, bench, 18);
        scene.idle(43);
        swapOptics(scene, machine, GUARDIAN_SUSTAINED_HEAD.get(), GUARDIAN_LENS.get(), 2, 2,
            "The sustained head grows stronger while it keeps hitting a target.", "An amethyst lens shortens the charge.");
        var sustainedTarget=actor(scene,EntityType.HUSK,new Vec3(5.5,1,2.5));
        scene.overlay().showText(120).pointAt(impact).attachKeyFrame().placeNearTarget()
            .text("Keep the beam on the target to build up damage.");
        ReconStationPonder.fly(scene,machine,bench,air,18);
        beamCharge(scene,machine,impact,12);
        for(int step=0;step<=10;step++){
            beam(scene,machine,impact,4,step/10f);
            scene.idle(5);
        }
        beam(scene,machine,impact,0,0);
        scene.world().modifyEntity(sustainedTarget,entity->entity.discard());
        ReconStationPonder.fly(scene,machine,air,bench,18);
        scene.idle(12);
        swapOptics(scene, machine, GUARDIAN_BREACHING_HEAD.get(), GUARDIAN_EMERALD_LENS.get(), 3, 3,
            "Fit a breaching head to cut through certain blocks.", "An emerald lens trades a longer charge for more damage.");
        var obstruction = new BlockPos(5, 1, 2);
        stage(scene, util, obstruction, Blocks.DIRT.defaultBlockState());
        caption(scene, obstruction.getCenter(), "When block breaking is allowed, the breaching beam can clear eligible blocks in its path.");
        ReconStationPonder.fly(scene, machine, bench, air, 18);
        beamCharge(scene,machine,obstruction.getCenter(),22);
        beam(scene,machine,obstruction.getCenter(),4,0);
        scene.idle(8);
        scene.world().destroyBlock(obstruction);
        beam(scene,machine,obstruction.getCenter().add(.5,-.15,-.3),4,0);
        scene.idle(9);
        beam(scene,machine,obstruction.getCenter(),0,0);
        ReconStationPonder.fly(scene, machine, air, bench, 18);
        scene.idle(35);
        EquipmentPonder.finish(scene);
    }

    private static void allay(SceneBuilder scene, SceneBuildingUtil util) {
        EquipmentPonder.plate(scene, "assemble_allay", "Upgrading a Mechanical Allay");
        var machine = actor(scene, ALLAY_TYPE.get(), BENCH);
        install(scene, machine, CARGO_UPGRADE.get(), 1, "Use the cargo upgrade on your grounded Allay to increase its carrying capacity.");
        install(scene, machine, MAGNET_UPGRADE.get(), 3, "Add the magnet upgrade to pull nearby drops straight into the Allay's cargo. Both upgrades can be installed together.");
        var air = BENCH.add(1, .8, -.65);
        ReconStationPonder.fly(scene, machine, BENCH, air, 24);
        var drop = scene.world().createItemEntity(air.add(.8, -.65, 0), Vec3.ZERO, new ItemStack(Items.IRON_NUGGET));
        moveSupply(scene, drop, air.add(.8, -.65, 0), air);
        scene.world().modifyEntity(drop, entity -> entity.discard());
        scene.effects().indicateSuccess(BlockPos.containing(air));
        caption(scene, air, "The magnet collects as the Allay flies past, while there is space in its cargo.");
        scene.idle(75);
        EquipmentPonder.finish(scene);
    }

    private static void stage(SceneBuilder scene, SceneBuildingUtil util, BlockPos pos, BlockState state) {
        scene.world().setBlock(pos, state, false);
        EquipmentPonder.reveal(scene, util, pos);
    }

    private static void moveSupply(SceneBuilder scene, ElementLink<EntityElement> item, Vec3 start, Vec3 end) {
        scene.world().modifyEntity(item, entity -> entity.setNoGravity(true));
        ReconStationPonder.fly(scene, item, start, end, 15);
    }

    private static void projectile(SceneBuilder scene,AircraftAmmunition kind,Vec3 start,Vec3 end,int ticks){
        Vec3 heading=end.subtract(start).normalize();
        var shot=scene.world().createEntity(level->{
            var entity=AIRCRAFT_PROJECTILE.get().create(level);
            if(entity!=null){entity.setPos(start);entity.preview(kind,heading);}
            return entity;
        });
        for(int frame=1;frame<=ticks;frame++){
            Vec3 at=start.lerp(end,frame/(double)ticks);
            scene.world().modifyEntity(shot,entity->entity.setPos(at));
            if(kind!=AircraftAmmunition.AERIAL_BOMB&&frame%2==0)emit(scene,at.subtract(heading.scale(.2)),ParticleTypes.SMOKE,Vec3.ZERO,2);
            scene.idle(1);
        }
        scene.world().modifyEntity(shot,entity->entity.discard());
    }

    private static void payload(SceneBuilder scene,ElementLink<EntityElement> machine,AircraftAmmunition kind,boolean loaded){
        scene.world().modifyEntity(machine,entity->{if(entity instanceof MechanicalBee bee)bee.previewPayload(kind,loaded);});
    }

    private static void beam(SceneBuilder scene,ElementLink<EntityElement> machine,Vec3 aim,int mode,float progress){
        scene.world().modifyEntity(machine,entity->{if(entity instanceof MechanicalBee bee)bee.previewGuardianBeam(aim,mode,progress);});
    }

    private static void beamCharge(SceneBuilder scene,ElementLink<EntityElement> machine,Vec3 aim,int ticks){
        beam(scene,machine,aim,1,0);
        scene.idle(9);
        for(int elapsed=0;elapsed<ticks;elapsed+=2){
            beam(scene,machine,aim,2,elapsed/(float)ticks);
            scene.idle(2);
        }
    }

    private static ElementLink<EntityElement> actor(SceneBuilder scene, EntityType<?> type, Vec3 pos) {
        return scene.world().createEntity(level -> {
            var entity = type.create(level);
            if (entity instanceof net.minecraft.world.entity.Mob mob) mob.setNoAi(true);
            if (entity != null) {
                entity.setPos(pos);
                entity.setNoGravity(true);
                entity.setYRot(-40);
                entity.setYBodyRot(-40);
            }
            return entity;
        });
    }

    private static AABB targetBox(Vec3 pos) {
        return new AABB(pos.add(-.35, 0, -.35), pos.add(.35, 1.95, .35));
    }

    private static void caption(SceneBuilder scene, Vec3 pos, String text) {
        scene.overlay().showText(74).pointAt(pos).attachKeyFrame().placeNearTarget().text(text);
    }

    private static void cueIcon(SceneBuilder scene, Vec3 pos, ItemLike item, boolean click) {
        var controls = scene.overlay().showControls(pos, Pointing.DOWN, 34);
        if (click) controls.rightClick();
        controls.withItem(new ItemStack(item));
    }

    private static void cue(SceneBuilder scene, Vec3 pos, ItemLike item, boolean click, String text) {
        cueIcon(scene, pos, item, click);
        caption(scene, pos, text);
        scene.idle(79);
    }

    private static void appearance(SceneBuilder scene, ElementLink<EntityElement> machine, int variant) {
        scene.world().modifyEntity(machine, entity -> {
            if (entity instanceof MechanicalBee bee) bee.previewReturn(variant);
            if (entity instanceof MechanicalAllay allay) allay.previewReturn(variant);
        });
    }

    private static void install(SceneBuilder scene, ElementLink<EntityElement> machine, ItemLike part, int variant, String text) {
        var point = BENCH.add(0, .65, 0);
        cueIcon(scene, point, part, true);
        caption(scene, point, text);
        scene.idle(18);
        appearance(scene, machine, variant);
        scene.effects().indicateSuccess(CENTER);
        scene.idle(61);
    }

    private static void remove(SceneBuilder scene, ElementLink<EntityElement> machine, int variant, String text) {
        install(scene, machine, com.simibubi.create.AllItems.WRENCH.get(), variant, text);
    }

    private static void swapOptics(SceneBuilder scene, ElementLink<EntityElement> machine, ItemLike head, ItemLike lens,
                                   int headId, int lensId, String headText, String lensText) {
        appearance(scene, machine, 0);
        install(scene, machine, head, headId, headText);
        install(scene, machine, lens, headId | (lensId << 2), lensText);
    }

    private static void demonstrate(SceneBuilder scene, ElementLink<EntityElement> machine, ItemLike supply,
                                    net.minecraft.core.particles.SimpleParticleType particles, String text) {
        demonstrate(scene, machine, supply, particles, text, false);
    }

    private static void demonstrate(SceneBuilder scene, ElementLink<EntityElement> machine, ItemLike supply,
                                    net.minecraft.core.particles.SimpleParticleType particles, String text, boolean area) {
        var air = BENCH.add(0, 1.45, 0);
        var target = new Vec3(5.25, 1.15, 2.0);
        cueIcon(scene, BENCH.add(0, 1, 0), supply, false);
        caption(scene, target, text);
        ReconStationPonder.fly(scene, machine, BENCH, air, 18);
        if (area) {
            var above = target.add(0, 1.9, 0);
            ReconStationPonder.fly(scene, machine, air, above, 12);
            projectile(scene,AircraftAmmunition.AERIAL_BOMB,above,target,12);
            emit(scene, target, particles, Vec3.ZERO, 1);
            ReconStationPonder.fly(scene, machine, above, air, 12);
            scene.overlay().chaseBoundingBoxOutline(PonderPalette.RED, "impact_area",
                new AABB(target.add(-.6, -.1, -.6), target.add(.6, .7, .6)), 20);
        } else {
            streak(scene, air.add(0, .32, 0), target, particles);
        }
        ReconStationPonder.fly(scene, machine, air, BENCH, 18);
        scene.idle(area ? 20 : 43);
    }

    private static void streak(SceneBuilder scene, Vec3 from, Vec3 to, net.minecraft.core.particles.SimpleParticleType particles) {
        for (int step = 1; step <= 7; step++) emit(scene, from.lerp(to, step / 7d), particles, Vec3.ZERO, 4);
    }

    private static void emit(SceneBuilder scene, Vec3 position, net.minecraft.core.particles.SimpleParticleType particles,
                             Vec3 motion, int ticks) {
        var fx = scene.effects();
        fx.emitParticles(position, fx.simpleParticleEmitter(particles, motion), 1, ticks);
    }
}
