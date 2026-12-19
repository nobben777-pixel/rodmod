package com.example.rodmod;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class RodMod implements ModInitializer {

    private static final double RANGE = 50.0;
    private static final double SKY_OFFSET = 50.0;
    private static final double SPREAD_RADIUS = 4.0;
    private static final String ROD_NAME = "Гром-удочка";

    // Количество варденов по умолчанию 30, меняется командой.
    // Сбрасывается до 30 при перезапуске сервера.
    private static volatile int wardenCount = 30;

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("zorbital")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("warden")
                                .executes(RodMod::giveRod))
                        .then(Commands.literal("settings")
                                .then(Commands.literal("warden")
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 50))
                                                .executes(RodMod::setWardenCount))))
                )
        );

        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (world.isClientSide() || !isDoomRod(stack)) {
                return InteractionResult.PASS;
            }

            // Ломаем удочку
            stack.shrink(1);

            // Точка, куда смотрит игрок (блок или дистанция 50)
            Vec3 eye = player.getEyePosition();
            Vec3 end = eye.add(player.getLookAngle().scale(RANGE));
            BlockHitResult hit = world.clip(new ClipContext(
                    eye, end,
                    ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.NONE,
                    player
            ));
            Vec3 target = hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();

            spawnWardens((ServerLevel) world, target);
            return InteractionResult.SUCCESS;
        });
    }

    // /zorbital warden
    private static int giveRod(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();

        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        rod.set(DataComponents.CUSTOM_NAME,
                Component.literal(ROD_NAME).withStyle(ChatFormatting.DARK_RED));
        rod.setDamageValue(rod.getMaxDamage() - 1); // минимальная прочность

        player.getInventory().add(rod);
        ctx.getSource().sendSuccess(() -> Component.literal("Выдана " + ROD_NAME), false);
        return 1;
    }

    // /zorbital settings warden <1-50>
    private static int setWardenCount(CommandContext<CommandSourceStack> ctx) {
        int count = IntegerArgumentType.getInteger(ctx, "count");
        wardenCount = count;
        ctx.getSource().sendSuccess(
                () -> Component.literal("Количество варденов установлено: " + count), true);
        return count;
    }

    private static boolean isDoomRod(ItemStack stack) {
        return stack.is(Items.FISHING_ROD)
                && stack.has(DataComponents.CUSTOM_NAME)
                && stack.getHoverName().getString().equals(ROD_NAME);
    }

    private static void spawnWardens(ServerLevel level, Vec3 target) {
        int count = wardenCount;
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count;
            double x = target.x + Math.cos(angle) * SPREAD_RADIUS;
            double z = target.z + Math.sin(angle) * SPREAD_RADIUS;
            double y = target.y + SKY_OFFSET;

            Warden warden = EntityType.WARDEN.create(level, EntitySpawnReason.COMMAND);
            if (warden == null) continue;

            warden.moveTo(x, y, z, 0.0F, 0.0F);
            level.addFreshEntity(warden);
        }
    }
}
