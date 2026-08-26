package com.liar.aimodcreator.item;

import com.liar.aimodcreator.AiModCreator;
import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

import java.util.function.Function;

public final class GeneratedItems {
    public static final DataComponentType<String> GENERATED_ITEM_ID = Registry.register(
            BuiltInRegistries.DATA_COMPONENT_TYPE,
            id("generated_item_id"),
            DataComponentType.<String>builder()
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8)
                    .build()
    );

    public static final ResourceKey<Item> GENERATED_FOOD_KEY = itemKey("generated_food");
    public static final ResourceKey<Item> GENERATED_ITEM_KEY = itemKey("generated_item");

    public static final Item GENERATED_FOOD = register(
            GENERATED_FOOD_KEY,
            GeneratedRuntimeItem::new,
            new Item.Properties().stacksTo(64)
    );
    public static final Item GENERATED_ITEM = register(
            GENERATED_ITEM_KEY,
            GeneratedRuntimeItem::new,
            new Item.Properties().stacksTo(64)
    );

    private GeneratedItems() {
    }

    public static void initialize() {
    }

    private static Item register(
            ResourceKey<Item> key,
            Function<Item.Properties, Item> factory,
            Item.Properties properties
    ) {
        Item item = factory.apply(properties.setId(key));
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    private static ResourceKey<Item> itemKey(String path) {
        return ResourceKey.create(BuiltInRegistries.ITEM.key(), id(path));
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(AiModCreator.MOD_ID, path);
    }
}

