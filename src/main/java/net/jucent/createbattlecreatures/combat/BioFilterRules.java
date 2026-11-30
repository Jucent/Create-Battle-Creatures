package net.jucent.createbattlecreatures.combat;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import java.util.*;

public record BioFilterRules(int mode, List<Rule> entries) {
    public static final int LIMIT = 32;
    public record Rule(String kind, String value, boolean inverted) {
        public Rule { Objects.requireNonNull(kind); Objects.requireNonNull(value); }
        public String label() { return description().getString(); }
        public net.minecraft.network.chat.Component description() {
            var name = switch (kind) {
                case "type" -> Component.translatable("create_battle_creatures.filter.type",entityName(value));
                case "mod" -> Component.translatable("create_battle_creatures.filter.mod",value);
                case "tag" -> Component.translatable("create_battle_creatures.filter.tag",value);
                default -> Component.translatable("create_battle_creatures.filter.hostile");
            };
            return inverted ? Component.translatable("create_battle_creatures.filter.inverted",name) : name;
        }
        private static net.minecraft.network.chat.Component entityName(String value) {
            ResourceLocation id = ResourceLocation.tryParse(value);
            return id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id) ?
                BuiltInRegistries.ENTITY_TYPE.get(id).getDescription() : Component.literal(value);
        }
        public boolean test(LivingEntity entity) {
            ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
            boolean matched = switch (kind) {
                case "type" -> type.toString().equals(value);
                case "mod" -> type.getNamespace().equals(value);
                case "tag" -> entity.getType().is(TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse(value)));
                case "hostile" -> entity instanceof Enemy;
                default -> false;
            };
            return inverted != matched;
        }
    }

    public static BioFilterRules read(ItemStack stack) {
        CompoundTag data = data(stack);
        List<Rule> rules = new ArrayList<>();
        for (Tag entry : data.getList("Rules", Tag.TAG_COMPOUND)) {
            CompoundTag rule = (CompoundTag) entry;
            String kind = rule.getString("Kind"), value = rule.getString("Value");
            if (rules.size() >= LIMIT) break;
            if (!Set.of("type", "mod", "tag", "hostile").contains(kind) || value.length() > 256) continue;
            if ((kind.equals("tag") || kind.equals("type")) && ResourceLocation.tryParse(value) == null) continue;
            rules.add(new Rule(kind, value, rule.getBoolean("Inverted")));
        }
        return new BioFilterRules(Math.max(0, Math.min(2, data.getInt("Mode"))), List.copyOf(rules));
    }

    public boolean matches(LivingEntity entity) {
        if (mode == 1) return entries.stream().allMatch(rule -> rule.test(entity));
        boolean any = entries.stream().anyMatch(rule -> rule.test(entity));
        return mode == 2 ? !any : any;
    }

    public static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound("BioFilter");
    }

    public static void write(ItemStack stack, int mode, List<Rule> rules, String sample) {
        CompoundTag root = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag data = new CompoundTag();
        data.putInt("Mode", Math.max(0, Math.min(2, mode)));
        data.putString("Sample", sample);
        ListTag list = new ListTag();
        for (Rule rule : rules.stream().limit(LIMIT).toList()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Kind", rule.kind); entry.putString("Value", rule.value);
            entry.putBoolean("Inverted", rule.inverted); list.add(entry);
        }
        data.put("Rules", list); root.put("BioFilter", data);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
    }
}
