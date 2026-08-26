package com.liar.aimodcreator.command;

import com.liar.aimodcreator.backend.BackendGenerationClient;
import com.liar.aimodcreator.backend.BackendManagementClient;
import com.liar.aimodcreator.item.GeneratedItems;
import com.liar.aimodcreator.item.RuntimeGeneratedRegistry;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;

import java.util.List;

public final class AiCreatorCommands {
    private AiCreatorCommands() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("aic")
                    .then(Commands.literal("test").executes(context -> giveTestItem(context.getSource())))
                    .then(Commands.literal("list").executes(context -> {
                        BackendManagementClient.list(context.getSource().getPlayerOrException());
                        return 1;
                    }))
                    .then(Commands.literal("info")
                            .then(Commands.argument("generated_id", StringArgumentType.word())
                                    .executes(context -> {
                                        BackendManagementClient.info(
                                                context.getSource().getPlayerOrException(),
                                                StringArgumentType.getString(context, "generated_id")
                                        );
                                        return 1;
                                    })))
                    .then(Commands.literal("delete")
                            .then(Commands.argument("generated_id", StringArgumentType.word())
                                    .executes(context -> {
                                        BackendManagementClient.delete(
                                                context.getSource().getPlayerOrException(),
                                                StringArgumentType.getString(context, "generated_id")
                                        );
                                        return 1;
                                    })))
                    .then(Commands.literal("undo").executes(context -> {
                        BackendManagementClient.undo(context.getSource().getPlayerOrException());
                        return 1;
                    }))
                    .then(Commands.literal("cancel").executes(context -> {
                        BackendGenerationClient.cancel(context.getSource().getPlayerOrException());
                        return 1;
                    }))
                    .then(Commands.literal("status").executes(context -> {
                        BackendManagementClient.status(context.getSource().getPlayerOrException());
                        return 1;
                    }))
            );
            dispatcher.register(Commands.literal("ai")
                    .then(Commands.argument("prompt", StringArgumentType.greedyString())
                            .executes(context -> {
                                String prompt = StringArgumentType.getString(context, "prompt");
                                BackendGenerationClient.generate(
                                        context.getSource().getPlayerOrException(),
                                        prompt
                                );
                                return 1;
                            }))
            );
        });
    }

    private static int giveTestItem(net.minecraft.commands.CommandSourceStack source)
            throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        ItemStack stack = new ItemStack(GeneratedItems.GENERATED_FOOD);
        stack.set(GeneratedItems.GENERATED_ITEM_ID, "curry_phase0");
        RuntimeGeneratedRegistry.add("curry_phase0");
        stack.set(DataComponents.ITEM_NAME, Component.literal("カレー"));
        stack.set(DataComponents.ITEM_MODEL, GeneratedItems.id("curry_phase0"));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Phase 0 fixed ItemSpec"),
                Component.literal("満腹度: 8 / Speed: 10秒")
        )));
        stack.set(DataComponents.FOOD, new FoodProperties(8, 0.8F, false));
        stack.set(
                DataComponents.CONSUMABLE,
                Consumables.defaultFood()
                        .consumeSeconds(1.6F)
                        .onConsume(new ApplyStatusEffectsConsumeEffect(
                                new MobEffectInstance(MobEffects.SPEED, 200, 0),
                                1.0F
                        ))
                        .build()
        );
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
        source.sendSuccess(() -> Component.literal("[AI Creator] ✓ カレーを追加しました！"), false);
        return 1;
    }
}
