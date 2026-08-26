package com.liar.aimodcreator.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;

import java.util.List;

public final class GeneratedStackFactory {
    private GeneratedStackFactory() {
    }

    public static ItemStack create(JsonObject spec) {
        GeneratedItemDefinition definition = definition(spec);
        ItemStack stack = new ItemStack(
                definition.food() != null
                        ? GeneratedItems.GENERATED_FOOD
                        : GeneratedItems.GENERATED_ITEM
        );
        apply(stack, definition);
        return stack;
    }

    public static void apply(ItemStack stack, JsonObject spec) {
        apply(stack, definition(spec));
    }

    private static void apply(ItemStack stack, GeneratedItemDefinition definition) {
        stack.set(GeneratedItems.GENERATED_ITEM_ID, definition.itemId());
        stack.set(DataComponents.ITEM_NAME, Component.literal(definition.displayName()));
        stack.set(DataComponents.ITEM_MODEL, GeneratedItems.id(definition.itemId()));
        stack.set(DataComponents.MAX_STACK_SIZE, definition.stackSize());
        stack.set(DataComponents.RARITY, rarity(definition.rarity()));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal(definition.description()),
                Component.literal("AI MOD Creator")
        )));

        if (definition.food() != null) {
            applyFood(stack, definition.food(), definition.effects());
        }
    }

    private static void applyFood(
            ItemStack stack,
            FoodDefinition food,
            List<EffectDefinition> effects
    ) {
        stack.set(DataComponents.FOOD, new FoodProperties(
                food.nutrition(),
                food.saturationModifier(),
                food.alwaysEdible()
        ));
        Consumable.Builder consumable = Consumables.defaultFood()
                .consumeSeconds(food.eatDurationTicks() / 20.0F);
        for (EffectDefinition effect : effects) {
            Identifier id = Identifier.parse(effect.effectId());
            var holder = BuiltInRegistries.MOB_EFFECT.get(id)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown effect: " + id));
            consumable.onConsume(new ApplyStatusEffectsConsumeEffect(
                    new MobEffectInstance(holder, effect.durationTicks(), effect.amplifier()),
                    effect.probability()
            ));
        }
        stack.set(DataComponents.CONSUMABLE, consumable.build());
    }

    static GeneratedItemDefinition definition(JsonObject spec) {
        String type = requiredString(spec, "type");
        FoodDefinition food = null;
        if ("food".equals(type)) {
            JsonObject source = spec.getAsJsonObject("food");
            if (source == null) {
                throw new IllegalArgumentException("Generated food is missing food properties");
            }
            food = new FoodDefinition(
                    requiredInt(source, "nutrition"),
                    source.get("saturation_modifier").getAsFloat(),
                    requiredInt(source, "eat_duration_ticks"),
                    source.get("always_edible").getAsBoolean()
            );
        } else if (!"generic_item".equals(type)) {
            throw new IllegalArgumentException("Unsupported generated item type: " + type);
        }

        java.util.ArrayList<EffectDefinition> effects = new java.util.ArrayList<>();
        JsonArray sourceEffects = spec.getAsJsonArray("effects");
        if (sourceEffects != null) {
            for (var element : sourceEffects) {
                JsonObject effect = element.getAsJsonObject();
                effects.add(new EffectDefinition(
                        requiredString(effect, "effect_id"),
                        requiredInt(effect, "duration_ticks"),
                        requiredInt(effect, "amplifier"),
                        effect.get("probability").getAsFloat()
                ));
            }
        }
        return new GeneratedItemDefinition(
                requiredString(spec, "id"),
                type,
                requiredString(spec, "display_name"),
                requiredString(spec, "description"),
                requiredString(spec, "rarity"),
                requiredInt(spec, "stack_size"),
                food,
                List.copyOf(effects)
        );
    }

    record GeneratedItemDefinition(
            String itemId,
            String type,
            String displayName,
            String description,
            String rarity,
            int stackSize,
            FoodDefinition food,
            List<EffectDefinition> effects
    ) { }

    record FoodDefinition(
            int nutrition,
            float saturationModifier,
            int eatDurationTicks,
            boolean alwaysEdible
    ) { }

    record EffectDefinition(
            String effectId,
            int durationTicks,
            int amplifier,
            float probability
    ) { }

    private static Rarity rarity(String value) {
        return switch (value) {
            case "uncommon" -> Rarity.UNCOMMON;
            case "rare" -> Rarity.RARE;
            case "epic", "legendary" -> Rarity.EPIC;
            default -> Rarity.COMMON;
        };
    }

    private static String requiredString(JsonObject object, String key) {
        if (!object.has(key) || !object.get(key).isJsonPrimitive()) {
            throw new IllegalArgumentException("Missing string field: " + key);
        }
        return object.get(key).getAsString();
    }

    private static int requiredInt(JsonObject object, String key) {
        if (!object.has(key) || !object.get(key).isJsonPrimitive()) {
            throw new IllegalArgumentException("Missing integer field: " + key);
        }
        return object.get(key).getAsInt();
    }
}
