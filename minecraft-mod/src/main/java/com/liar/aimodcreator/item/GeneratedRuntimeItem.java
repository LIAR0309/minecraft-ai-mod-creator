package com.liar.aimodcreator.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;

public final class GeneratedRuntimeItem extends Item {
    public GeneratedRuntimeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(net.minecraft.world.level.Level level, Player player, InteractionHand hand) {
        sanitizeIfMissing(player.getItemInHand(hand));
        return super.use(level, player, hand);
    }

    @Override
    public void inventoryTick(
            ItemStack stack,
            ServerLevel level,
            Entity entity,
            EquipmentSlot slot
    ) {
        sanitizeIfMissing(stack);
        super.inventoryTick(stack, level, entity, slot);
    }

    static void sanitizeIfMissing(ItemStack stack) {
        String itemId = stack.get(GeneratedItems.GENERATED_ITEM_ID);
        if (!isMissing(itemId)) {
            return;
        }
        stack.remove(DataComponents.FOOD);
        stack.remove(DataComponents.CONSUMABLE);
        stack.remove(DataComponents.RARITY);
        stack.set(DataComponents.ITEM_NAME, Component.literal("Unknown Generated Item"));
        stack.set(DataComponents.ITEM_MODEL, GeneratedItems.id("generated_item"));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("This generated ID was deleted or is unavailable."),
                Component.literal(itemId)
        )));
    }

    static boolean isMissing(String itemId) {
        return itemId != null && !RuntimeGeneratedRegistry.isKnown(itemId);
    }
}
