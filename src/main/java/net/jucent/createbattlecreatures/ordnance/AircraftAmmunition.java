package net.jucent.createbattlecreatures.ordnance;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.world.item.ItemStack;

public enum AircraftAmmunition {
    AERIAL_BOMB, INCENDIARY_ROCKET, HIGH_EXPLOSIVE_ROCKET;

    public OrdnanceRules.Profile profile() {
        return switch (this) {
            case AERIAL_BOMB -> OrdnanceRules.config.aerialBomb();
            case INCENDIARY_ROCKET -> OrdnanceRules.config.incendiaryRocket();
            case HIGH_EXPLOSIVE_ROCKET -> OrdnanceRules.config.highExplosiveRocket();
        };
    }

    public ItemStack stack() {
        return new ItemStack(switch (this) {
            case AERIAL_BOMB -> BionicTechMod.AERIAL_BOMB.get();
            case INCENDIARY_ROCKET -> BionicTechMod.INCENDIARY_ROCKET.get();
            case HIGH_EXPLOSIVE_ROCKET -> BionicTechMod.HIGH_EXPLOSIVE_ROCKET.get();
        });
    }

    public static AircraftAmmunition from(ItemStack stack) {
        if (stack.is(BionicTechMod.AERIAL_BOMB.get())) return AERIAL_BOMB;
        if (stack.is(BionicTechMod.INCENDIARY_ROCKET.get())) return INCENDIARY_ROCKET;
        if (stack.is(BionicTechMod.HIGH_EXPLOSIVE_ROCKET.get())) return HIGH_EXPLOSIVE_ROCKET;
        return null;
    }
}
