package net.jucent.createbattlecreatures.ordnance;

import net.jucent.createbattlecreatures.BionicTechMod;
import net.minecraft.world.item.ItemStack;

public enum AircraftAmmunition {
    AERIAL_BOMB, INCENDIARY_ROCKET, HIGH_EXPLOSIVE_ROCKET, INCENDIARY_BOMB, ARMOR_PIERCING_BOMB;

    public boolean isBomb() { return this == AERIAL_BOMB || this == INCENDIARY_BOMB || this == ARMOR_PIERCING_BOMB; }
    public boolean hasFirePatch() { return this == INCENDIARY_ROCKET || this == INCENDIARY_BOMB; }

    public static int validRackId(int id) { return id > 0 && id <= values().length ? id : 0; }

    public OrdnanceRules.Profile profile() {
        return switch (this) {
            case AERIAL_BOMB -> OrdnanceRules.config.aerialBomb();
            case INCENDIARY_BOMB -> OrdnanceRules.config.incendiaryBomb();
            case ARMOR_PIERCING_BOMB -> OrdnanceRules.config.armorPiercingBomb();
            case INCENDIARY_ROCKET -> OrdnanceRules.config.incendiaryRocket();
            case HIGH_EXPLOSIVE_ROCKET -> OrdnanceRules.config.highExplosiveRocket();
        };
    }

    public float blastDamage(OrdnanceRules.Profile profile, double distance) {
        if (distance >= profile.radius()) return 0;
        double fraction = distance / profile.radius();
        double retained = 1 - fraction;
        if (this == AERIAL_BOMB) retained *= 1 + 0.1 * fraction;
        return (float) (profile.damage() * retained);
    }

    public ItemStack stack() {
        return new ItemStack(switch (this) {
            case AERIAL_BOMB -> BionicTechMod.AERIAL_BOMB.get();
            case INCENDIARY_BOMB -> BionicTechMod.INCENDIARY_BOMB.get();
            case ARMOR_PIERCING_BOMB -> BionicTechMod.ARMOR_PIERCING_BOMB.get();
            case INCENDIARY_ROCKET -> BionicTechMod.INCENDIARY_ROCKET.get();
            case HIGH_EXPLOSIVE_ROCKET -> BionicTechMod.HIGH_EXPLOSIVE_ROCKET.get();
        });
    }

    public static AircraftAmmunition from(ItemStack stack) {
        if (stack.is(BionicTechMod.AERIAL_BOMB.get())) return AERIAL_BOMB;
        if (stack.is(BionicTechMod.INCENDIARY_ROCKET.get())) return INCENDIARY_ROCKET;
        if (stack.is(BionicTechMod.HIGH_EXPLOSIVE_ROCKET.get())) return HIGH_EXPLOSIVE_ROCKET;
        if (stack.is(BionicTechMod.INCENDIARY_BOMB.get())) return INCENDIARY_BOMB;
        if (stack.is(BionicTechMod.ARMOR_PIERCING_BOMB.get())) return ARMOR_PIERCING_BOMB;
        return null;
    }
}
