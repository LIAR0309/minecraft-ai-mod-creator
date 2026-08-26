package com.liar.aimodcreator.item;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GeneratedStackFactoryTest {
    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void generatedIdComponentHasPersistentCodec() {
        var encoded = GeneratedItems.GENERATED_ITEM_ID.codecOrThrow()
                .encodeStart(JsonOps.INSTANCE, "curry_a41e67")
                .getOrThrow();
        assertEquals("curry_a41e67", encoded.getAsString());
        assertFalse(GeneratedItems.GENERATED_ITEM_ID.isTransient());
    }

    @Test
    void foodSpecParsesRuntimeFoodAndSpeedEffect() {
        var definition = GeneratedStackFactory.definition(foodSpec());

        assertEquals("curry_a41e67", definition.itemId());
        assertEquals("カレー", definition.displayName());
        assertEquals(16, definition.stackSize());
        assertEquals(8, definition.food().nutrition());
        assertEquals(0.8F, definition.food().saturationModifier());
        assertFalse(definition.food().alwaysEdible());
        assertEquals(32, definition.food().eatDurationTicks());
        assertEquals(1, definition.effects().size());
        assertEquals("minecraft:speed", definition.effects().getFirst().effectId());
        assertEquals(200, definition.effects().getFirst().durationTicks());
        assertEquals(0, definition.effects().getFirst().amplifier());
        assertEquals(1.0F, definition.effects().getFirst().probability());
    }

    @Test
    void genericItemDoesNotBecomeEdible() {
        JsonObject spec = foodSpec();
        spec.addProperty("type", "generic_item");
        spec.remove("food");
        spec.remove("effects");

        var definition = GeneratedStackFactory.definition(spec);

        assertEquals("generic_item", definition.type());
        assertNull(definition.food());
        assertTrue(definition.effects().isEmpty());
    }

    @Test
    void deletedIdUsesMissingFallbackDecisionAndUndoRestoresKnownState() {
        RuntimeGeneratedRegistry.replace(java.util.List.of());
        assertTrue(GeneratedRuntimeItem.isMissing("curry_a41e67"));

        RuntimeGeneratedRegistry.add("curry_a41e67");
        assertFalse(GeneratedRuntimeItem.isMissing("curry_a41e67"));
        assertTrue(RuntimeGeneratedRegistry.isKnown("curry_a41e67"));
    }

    private static JsonObject foodSpec() {
        return JsonParser.parseString("""
                {
                  "schema_version": 1,
                  "id": "curry_a41e67",
                  "type": "food",
                  "display_name": "カレー",
                  "description": "スパイスの香りがするカレー。",
                  "rarity": "common",
                  "stack_size": 16,
                  "food": {
                    "nutrition": 8,
                    "saturation_modifier": 0.8,
                    "eat_duration_ticks": 32,
                    "always_edible": false
                  },
                  "effects": [{
                    "effect_id": "minecraft:speed",
                    "duration_ticks": 200,
                    "amplifier": 0,
                    "probability": 1.0
                  }]
                }
                """).getAsJsonObject();
    }
}
