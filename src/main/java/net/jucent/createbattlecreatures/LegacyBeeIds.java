package net.jucent.createbattlecreatures;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.RegisterEvent;
import java.util.List;

public final class LegacyBeeIds {
    public static ResourceLocation old(String path){return ResourceLocation.fromNamespaceAndPath("disturbance_value",path);}
    public static ResourceLocation current(String path){return ResourceLocation.fromNamespaceAndPath(BionicTechMod.ID,path);}
    public static void aliases(RegisterEvent event){
        var key=event.getRegistryKey();List<String> names;
        if(key.equals(Registries.ITEM))names=List.of("mechanical_bee","bee_dart","bee_port");
        else if(key.equals(Registries.BLOCK)||key.equals(Registries.BLOCK_ENTITY_TYPE))names=List.of("bee_port");
        else if(key.equals(Registries.ENTITY_TYPE))names=List.of("mechanical_bee");else return;
        var registry=event.getRegistry();for(String name:names)registry.addAlias(old(name),current(name));
    }
}
