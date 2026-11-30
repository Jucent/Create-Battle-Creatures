package net.jucent.createbattlecreatures;

import net.minecraft.network.chat.Component;

public final class DisplayNames {
    private DisplayNames() {}
    public static boolean isDefaultFormation(String name) {
        return name.equals("Squad") || name.equals("编队");
    }
    public static Component component(String name) {
        return switch (name) {
            case "战斗工具箱", "Field Toolbox" -> Component.translatable("block.create_battle_creatures.field_toolbox");
            case "调度器", "Commander" -> Component.translatable("item.create_battle_creatures.commander");
            case "防区", "Defense Area" -> Component.translatable("create_battle_creatures.name.area");
            case "编队", "Squad" -> Component.translatable("create_battle_creatures.name.squad");
            default -> {
                if(name.matches(".*_[1-4]") && (name.substring(0,name.length()-2).equals("防区") || name.substring(0,name.length()-2).equals("Defense Area")))
                    yield Component.translatable("create_battle_creatures.name.area").append(name.substring(name.lastIndexOf('_')));
                if (name.matches("(?:编队|Squad) [1-3]"))
                    yield Component.translatable("create_battle_creatures.ui.squad.number", name.substring(name.length()-1));
                yield Component.literal(name);
            }
        };
    }
}
