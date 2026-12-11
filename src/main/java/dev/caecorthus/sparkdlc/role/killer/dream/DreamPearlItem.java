package dev.caecorthus.sparkdlc.role.killer.dream;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public final class DreamPearlItem extends Item {
    public DreamPearlItem() { super(new Settings().maxCount(1)); }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);
        if (!DreamRole.isActive(player) || player.getItemCooldownManager().isCoolingDown(this)) {
            return TypedActionResult.fail(stack);
        }
        // Decree Mage 禁止传送: a bound holder cannot throw the pearl; nothing is spent and no cooldown starts. Read on
        // both sides from where the holder stands, never from a role; the landing is checked again
        // (EnderPearlEntityDecreeMixin). / 律令法师“禁止传送”：受约束的持有者不能投出珍珠；不消耗、不进冷却。两端都按持有者所处
        // 位置判断，从不读取职业；落地时还会再查一次（EnderPearlEntityDecreeMixin）。
        if (DecreeEntryGates.blocksTeleportOf(player)) {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                Decrees.notifyBlocked(serverPlayer);
            }
            return TypedActionResult.fail(stack);
        }
        world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_ENDER_PEARL_THROW,
                SoundCategory.PLAYERS, 0.5F, 1.0F);
        if (!world.isClient) {
            EnderPearlEntity pearl = new EnderPearlEntity(world, player);
            pearl.setItem(stack);
            pearl.setVelocity(player, player.getPitch(), player.getYaw(), 0, 1.5F, 1.0F);
            world.spawnEntity(pearl);
            player.getItemCooldownManager().set(this, DreamRole.masked(player) ? 20 : 600);
        }
        return TypedActionResult.success(stack, world.isClient);
    }
}
