/*
 * Derived from StarRailExpress BarbarianKnifeItem at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.barbarianknife;

import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.item.KnifeItem;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * The Barbarian Blade (野人利刃, owner 2026-12-09), ported from StarRailExpress's {@code BarbarianKnifeItem}: a
 * hold-and-release knife with a short charge ({@code BarbarianRules.KNIFE_CHARGE_TICKS}) and a cooldown after every blow
 * ({@code BarbarianRules.KNIFE_COOLDOWN_TICKS}). An item of no role (iron rule, owner 2026-12-01): whoever holds it
 * uses it, and nothing here, in {@link BarbarianKnifeService} or in its client half reads a role or the berserk form.
 * The Barbarian's form only grants one and takes that one back.
 *
 * <p>It is a Wathe {@code KnifeItem} for what Wathe's client shows of one (the raised pose, the held model), but
 * neither {@code use} nor {@code onStoppedUsing} calls Wathe's: the hooks on Wathe's two methods are the Wathe knife's
 * (the Veteran's and the Silencer's takeovers of {@code use}, Wathe's own {@code KnifeStabPayload} at the release),
 * and this blade stabs through its own packet ({@link UseBarbarianKnifeC2SPacket}) with its own death reason, so the
 * punishments keyed on the Wathe knife never see it.</p>
 *
 * 野人利刃（所有者 2026-12-09），移植自 StarRailExpress 的 {@code BarbarianKnifeItem}：按住再松开的刀，蓄力很短
 * （{@code BarbarianRules.KNIFE_CHARGE_TICKS}），每次命中后有冷却（{@code BarbarianRules.KNIFE_COOLDOWN_TICKS}）。它不属于任何
 * 职业（铁令，所有者 2026-12-01）：谁持有谁就能用，这里、{@link BarbarianKnifeService} 以及客户端部分都不读取职业或魔了形态。野人的
 * 形态只负责发放一把并收回那一把。
 *
 * <p>它是 Wathe 的 {@code KnifeItem}，以沿用 Wathe 客户端对小刀的表现（举刀姿势、手持模型），但 {@code use} 与
 * {@code onStoppedUsing} 都不调用 Wathe 的实现：挂在 Wathe 这两个方法上的钩子属于 Wathe 小刀（老兵与静语者对 {@code use} 的接管、
 * Wathe 自己在松手时发出的 {@code KnifeStabPayload}），而这把刀经自己的数据包（{@link UseBarbarianKnifeC2SPacket}）、以自己的死因
 * 刺出，因此按 Wathe 小刀判定的各项惩罚都看不到它。</p>
 */
public final class BarbarianKnifeItem extends KnifeItem {
    /** Set by the client start-up; the common class names no client code. / 由客户端启动流程设置；公共类不引用客户端代码。 */
    private static ClientRelease clientRelease = (stack, holder, heldTicks) -> {
    };

    /**
     * Carries the Wathe knife's plain click as its main-hand attack damage, which the blade mechanic reads
     * ({@code MeleeAttackDamage}); every blade must carry one.
     * 以主手攻击伤害携带 Wathe 小刀的普通左键伤害，供刀刃机制读取（{@code MeleeAttackDamage}）；每把刀都必须带有。
     */
    public BarbarianKnifeItem(Settings settings) {
        super(settings.attributeModifiers(MeleeAttackDamage.attackDamage(BladeRules.KNIFE_PLAIN_DAMAGE)));
    }

    /** One per stack and no durability (StarRailExpress: not the killers' knife). / 每组一把，没有耐久。 */
    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    /** Recognises the blade by its class, so it is safe before the registry lookup. / 按物品类识别，不依赖注册表获取。 */
    public static boolean isBlade(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof BarbarianKnifeItem;
    }

    /**
     * Client start-up only: what a release on the local client does (aim and send the stab packet).
     * 仅客户端启动时调用：本地客户端松手时要做的事（选靶并发送刺击数据包）。
     */
    public static void setClientRelease(ClientRelease release) {
        clientRelease = Objects.requireNonNull(release, "release");
    }

    /**
     * Starts the charge for any holder; Wathe's {@code use} is not called (see the class comment). The prepare sound
     * is the Wathe knife's. / 为任何持有者开始蓄力；不调用 Wathe 的 {@code use}（见类注释）。举刀音效沿用 Wathe 小刀。
     */
    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (user instanceof ServerPlayerEntity player) {
            BarbarianKnifeService.clearPlayer(player);
        }
        if (user.isSpectator() || SparkTraitsApi.blocksWeaponAction(user, stack)) {
            return TypedActionResult.fail(stack);
        }
        user.setCurrentHand(hand);
        user.playSound(WatheSounds.ITEM_KNIFE_PREPARE, 1.0F, 1.0F);
        return TypedActionResult.consume(stack);
    }

    @Override
    public void onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        int heldTicks = getMaxUseTime(stack, user) - remainingUseTicks;
        if (world.isClient) {
            if (user instanceof PlayerEntity holder) {
                clientRelease.released(stack, holder, heldTicks);
            }
        } else if (user instanceof ServerPlayerEntity holder) {
            BarbarianKnifeService.recordServerRelease(holder, stack, heldTicks);
        }
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable("item.sparkdlc.barbarian_knife.desc").formatted(Formatting.GRAY));
    }

    /** See {@link #setClientRelease}. / 见 {@link #setClientRelease}。 */
    @FunctionalInterface
    public interface ClientRelease {
        void released(ItemStack stack, PlayerEntity holder, int heldTicks);
    }
}
