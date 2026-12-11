/*
 * Derived from StarRailExpress SlimeGrenadeItem and IncendiaryGrenadeItem at commit
 * 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.areagrenade;

import dev.doctor4t.wathe.index.WatheSounds;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;

import java.util.List;

/**
 * The Slime Grenade (粘液弹) and the Incendiary Grenade (燃烧弹), 2026-12-08, one class for both
 * ({@link AreaGrenadeKind}). Usable by whoever holds them: raise it with the use key and let go; the longer it was held
 * (up to {@link AreaGrenadeRules#FULL_CHARGE_TICKS}), the farther it flies ({@link AreaGrenadeRules#speed}). It leaves
 * as an {@link AreaGrenadeEntity} that opens its ground area where it lands ({@link AreaGrenadeAreas}). No cooldown,
 * as in StarRailExpress.
 * 粘液弹与燃烧弹（2026-12-08），两者共用一个类（{@link AreaGrenadeKind}）。谁持有谁能用：按使用键举起再松开；按住越久
 * （最多 {@link AreaGrenadeRules#FULL_CHARGE_TICKS}）飞得越远（{@link AreaGrenadeRules#speed}）。它作为 {@link AreaGrenadeEntity}
 * 离手，在落点打开地面区域（{@link AreaGrenadeAreas}）。与 StarRailExpress 一样没有冷却。
 */
public class AreaGrenadeItem extends Item {
    private static final float THROW_VOLUME = 0.5F;

    private final AreaGrenadeKind kind;

    public AreaGrenadeItem(AreaGrenadeKind kind, Settings settings) {
        super(settings);
        this.kind = kind;
    }

    public static Settings createSettings() {
        return new Settings().maxCount(AreaGrenadeRules.MAX_COUNT);
    }

    public AreaGrenadeKind kind() {
        return kind;
    }

    /**
     * Raises the grenade only when a release could throw it. / 只有松手能投出时才举起手雷。
     */
    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!AreaGrenadeRules.mayThrow(user, stack)) {
            return TypedActionResult.fail(stack);
        }
        user.setCurrentHand(hand);
        return TypedActionResult.consume(stack);
    }

    /**
     * Server: any release throws, at the speed of the charge. Vanilla's release reaches the server by itself (the
     * {@code RELEASE_USE_ITEM} action), so no packet of the mod's is needed.
     * 服务端：任何一次松手都会按蓄力对应的速度投出。原版松手会自行抵达服务端（{@code RELEASE_USE_ITEM} 动作），无需本模组的数据包。
     */
    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (!(world instanceof ServerWorld serverWorld) || !(user instanceof ServerPlayerEntity thrower)
                || !AreaGrenadeRules.mayThrow(thrower, stack)) {
            return;
        }
        float speed = AreaGrenadeRules.speed(getMaxUseTime(stack, user) - remainingUseTicks);
        AreaGrenadeEntity grenade = new AreaGrenadeEntity(serverWorld, thrower, kind);
        grenade.setItem(stack.copyWithCount(1));
        grenade.setPosition(thrower.getX(), thrower.getEyeY() - AreaGrenadeRules.THROW_EYE_OFFSET, thrower.getZ());
        grenade.setVelocity(thrower, thrower.getPitch(), thrower.getYaw(), 0.0F, speed, AreaGrenadeRules.DIVERGENCE);
        if (!serverWorld.spawnEntity(grenade)) {
            return;
        }
        serverWorld.playSound(null, thrower.getX(), thrower.getY(), thrower.getZ(), WatheSounds.ITEM_GRENADE_THROW,
                SoundCategory.NEUTRAL, THROW_VOLUME, 1.0F + (serverWorld.random.nextFloat() - 0.5F) / 10.0F);
        thrower.incrementStat(Stats.USED.getOrCreateStat(this));
        stack.decrementUnlessCreative(1, thrower);
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.BOW;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return AreaGrenadeRules.MAX_USE_TICKS;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable(getTranslationKey() + ".desc").formatted(Formatting.GRAY));
    }
}
