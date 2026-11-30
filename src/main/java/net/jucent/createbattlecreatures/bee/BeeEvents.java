package net.jucent.createbattlecreatures.bee;

import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;

public final class BeeEvents {
    @SubscribeEvent public void starting(ServerStartingEvent e){try{BeeRules.load();net.jucent.createbattlecreatures.guardian.GuardianRules.load();net.jucent.createbattlecreatures.parrot.ParrotRules.load();net.jucent.createbattlecreatures.ordnance.OrdnanceRules.load();net.jucent.createbattlecreatures.combat.CombatRules.load();net.jucent.createbattlecreatures.turret.TurretRules.load();}catch(Exception ex){throw new IllegalStateException("Could not load Battle Creatures JSON settings",ex);}}
    @SubscribeEvent public void commands(RegisterCommandsEvent e){e.getDispatcher().register(Commands.literal("beedefense").requires(s->s.hasPermission(2)).then(Commands.literal("reload").executes(c->{try{BeeRules.load();net.jucent.createbattlecreatures.guardian.GuardianRules.load();net.jucent.createbattlecreatures.parrot.ParrotRules.load();net.jucent.createbattlecreatures.ordnance.OrdnanceRules.load();net.jucent.createbattlecreatures.turret.TurretRules.load();c.getSource().sendSuccess(()->Component.translatable("create_battle_creatures.message.config.reloaded"),true);return 1;}catch(Exception ex){c.getSource().sendFailure(Component.translatable("create_battle_creatures.message.config.error",ex.getMessage()));return 0;}})));}
}
