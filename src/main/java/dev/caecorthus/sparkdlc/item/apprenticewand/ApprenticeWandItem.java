/*
 * Derived from StarRailExpress ApprenticeWandItem at commit
 * 9912b45c7dd76bc62b0a7f3bda3f95d993d2e484 (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.apprenticewand;

import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.SparkPlayers;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * The Apprentice Wand: hold to charge for 0.3 s, release to cast the selected spell, then a 12 s cooldown. Its state
 * (mana, unlocked spells, selection) is the {@code sparkdlc:apprentice_wand} component on the stack, so the wand works
 * for whoever holds it and never reads the holder's role. The charge is vanilla's bow use (the release reaches the
 * server by itself, no cast packet); the cast is {@link ApprenticeWandCasting}. Mana regenerates on a world-time beat
 * while a living caster carries the wand anywhere in the inventory.
 * 见习法杖：按住蓄力 0.3 秒，松开释放选中的法术，之后冷却 12 秒。其状态（魔力、已解锁法术、选中项）是物品上的
 * {@code sparkdlc:apprentice_wand} 组件，因此谁持有都能用，从不读取持有者的职业。蓄力即原版拉弓式使用（松手自行抵达服务端，无需
 * 施法数据包）；施法见 {@link ApprenticeWandCasting}。存活的施法者把法杖放在背包任意位置时，魔力按世界时间节拍回复。
 */
public class ApprenticeWandItem extends Item {
    private static final int MAX_USE_TICKS = 72000;

    public ApprenticeWandItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1).component(SparkDlcDataComponents.APPRENTICE_WAND, ApprenticeWandState.INITIAL);
    }

    /**
     * Starts the charge. Both sides answer with what they know (the client predicts, the server decides again at the
     * release): a trait weapon lock refuses, a spectator, a wand cooling down and a holder who is not a living
     * participant of a running round pass without charging.
     * 开始蓄力。两端各按自己所知作答（客户端预测，服务端在松手时再次裁决）：词条武器锁拒绝；旁观者、冷却中的法杖以及不是进行中
     * 对局存活参与者的持有者直接放行、不蓄力。
     */
    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (SparkTraitsApi.blocksWeaponAction(user, stack)) {
            return TypedActionResult.fail(stack);
        }
        if (user.isSpectator() || user.getItemCooldownManager().isCoolingDown(this)
                || !SparkPlayers.isLivingParticipant(user)) {
            return TypedActionResult.pass(stack);
        }
        int opening = ApprenticeWands.openingTicksRemaining(stack, world.getTime());
        if (opening > 0) {
            if (!world.isClient()) {
                user.sendMessage(Text.translatable("hud.sparkdlc.skill.cooldown",
                        Text.translatable(ApprenticeWandSpellRules.spellNameKey(WandSpell.FIREBALL)), (opening + 19) / 20), true);
            }
            return TypedActionResult.fail(stack);
        }
        user.setCurrentHand(hand);
        return TypedActionResult.consume(stack);
    }

    /** Server only: a release after a full charge casts, once every gate passes again. / 仅服务端：蓄满后松手，且所有门槛再次通过时施法。 */
    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        if (world.isClient()
                || !(user instanceof ServerPlayerEntity caster)
                || getMaxUseTime(stack, user) - remainingUseTicks < ApprenticeWandRules.CHARGE_TICKS
                || !ApprenticeWandCasting.mayCast(caster, stack)) {
            return;
        }
        ApprenticeWandCasting.cast(caster, stack);
    }

    /** Enchanting sparkles at the tip once charged (server-side, seen by everyone near). / 蓄满后尖端的附魔闪光（服务端生成，附近的人都能看到）。 */
    @Override
    public void usageTick(World world, LivingEntity user, ItemStack stack, int remainingUseTicks) {
        if (!(world instanceof ServerWorld serverWorld)
                || getMaxUseTime(stack, user) - remainingUseTicks < ApprenticeWandRules.CHARGE_TICKS
                || remainingUseTicks % ApprenticeWandSpellRules.CHARGED_PARTICLE_INTERVAL != 0) {
            return;
        }
        Vec3d tip = user.getEyePos().add(user.getRotationVec(1.0F).multiply(0.75D));
        serverWorld.spawnParticles(ParticleTypes.ENCHANT, tip.x, tip.y, tip.z, 2, 0.04D, 0.04D, 0.04D, 0.02D);
    }

    /**
     * Server only: +{@link ApprenticeWandRules#REGEN_AMOUNT} mana on each regeneration beat while the carrier is a living
     * participant of an ACTIVE round; written only when it changes.
     * 仅服务端：携带者是 ACTIVE 对局的存活参与者时，每个回复节拍 +{@link ApprenticeWandRules#REGEN_AMOUNT} 魔力；只在数值变化时写入。
     */
    @Override
    public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (world.isClient()
                || !ApprenticeWandSpellRules.isRegenBeat(world.getTime())
                || !(entity instanceof ServerPlayerEntity carrier)
                || !ApprenticeWandCasting.CASTER.test(carrier)) {
            return;
        }
        ApprenticeWandState state = ApprenticeWands.state(stack);
        ApprenticeWandState next = state.regenerate();
        if (!next.equals(state)) {
            ApprenticeWands.setState(stack, next);
        }
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.BOW;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return MAX_USE_TICKS;
    }

    /**
     * Fabric seam: casting and regeneration only rewrite the wand component, so the held wand never replays the equip
     * animation (the M1903A4 precedent).
     * Fabric 接缝：施法与回复只改写法杖组件，因此手持法杖不会重播换手动画（沿用 M1903A4 先例）。
     */
    @Override
    public boolean allowComponentsUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack,
                                                  ItemStack newStack) {
        return false;
    }
}
