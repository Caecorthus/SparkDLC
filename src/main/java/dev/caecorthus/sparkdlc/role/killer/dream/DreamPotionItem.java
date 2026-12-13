package dev.caecorthus.sparkdlc.role.killer.dream;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsage;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;

/**
 * A potion of the Dream's brew. Its effects show no particles (owner 2026-12-12: "巨幕技能制造的药水应该没有粒子效果"),
 * so nobody sees the swirl give the drinker away; the drinker still sees the HUD icon.
 * 巨幕调制的药水。其效果不显示粒子（所有者 2026-12-12：「巨幕技能制造的药水应该没有粒子效果」），旁人看不到粒子旋涡暴露饮用者；
 * 饮用者仍能看到 HUD 图标。
 */
public final class DreamPotionItem extends Item {
    private final int effect;

    public DreamPotionItem(int effect) {
        super(new Settings().maxCount(1));
        this.effect = effect;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        return DreamRole.isActive(player) ? ItemUsage.consumeHeldItem(world, player, hand)
                : TypedActionResult.fail(player.getStackInHand(hand));
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) { return 32; }

    @Override
    public UseAction getUseAction(ItemStack stack) { return UseAction.DRINK; }

    @Override
    public ItemStack finishUsing(ItemStack stack, World world, LivingEntity user) {
        if (user instanceof ServerPlayerEntity player && DreamRole.isActive(player)) {
            switch (effect) {
                case 0 -> player.addStatusEffect(hidden(StatusEffects.SPEED, 300, 2));
                case 1 -> DreamRole.grantStrength(player);
                case 2 -> player.addStatusEffect(hidden(StatusEffects.INVISIBILITY, 200, 0));
                case 3 -> player.addStatusEffect(hidden(StatusEffects.HASTE, 200, 1));
                default -> throw new IllegalStateException("Unknown brewing potion " + effect);
            }
            stack.decrementUnlessCreative(1, player);
        }
        return stack;
    }

    /** Not ambient, no particles, icon shown. / 非信标式效果，无粒子，显示图标。 */
    static StatusEffectInstance hidden(RegistryEntry<StatusEffect> effect, int duration, int amplifier) {
        return new StatusEffectInstance(effect, duration, amplifier, false, false, true);
    }
}
