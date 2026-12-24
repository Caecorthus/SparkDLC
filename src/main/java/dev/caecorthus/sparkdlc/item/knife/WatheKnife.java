package dev.caecorthus.sparkdlc.item.knife;

import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeProfiles;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
import dev.caecorthus.sparkdlc.item.throwingknife.ThrowingKnifeItem;
import dev.caecorthus.sparkdlc.role.NonPlayerTargetWeapons;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranKnifeService;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranRules;
import dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedWeapons;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.OutlawKnifeItem;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

/**
 * The Wathe knife as a blade ({@code item.blade}): its profile, and the two questions every server path of a knife
 * stab asks. The paths themselves stay where they were: Wathe's {@code KnifeStabPayload} receiver
 * ({@code mixin.item.knife.KnifeStabPayloadBladeMixin}) and the takeovers of that receiver (the Veteran and the
 * Coroner's instant knife in {@code VeteranKnifeService}, the Silencer in {@code SilencerKnifeService}), plus the
 * Magician's replay of a recorded stab. The client still sends Wathe's {@code KnifeStabPayload}; there is no packet
 * of this mod for the knife.
 *
 * <p>Every stab strikes through the attack core ({@code BladeStrike.Stab}): a kill where the body-health pool does not
 * take it (health mode off, a victim outside the round, a stand-in target), as every knife always was; the knife's blow
 * where it does.</p>
 *
 * <p>Profile: a plain left-click deals {@link BladeRules#KNIFE_PLAIN_DAMAGE}, a stab
 * {@link BladeRules#KNIFE_STAB_DAMAGE}, both with reason {@code GameConstants.DeathReasons.KNIFE} (the constant
 * itself; NoellesRoles compares it by reference). The knife is sharpened by holding it in use for today's charge
 * time, traits included ({@code SparkTraitsApi.getKnifeWindupTicks}: 11 ticks, 9 with Seasoned, 3 raised with Close
 * Quarters; 3 for a Dual-Faced Oath or Dancer blade, read from its stack). Three holders sharpen it at once
 * ({@link #sharpensInstantly}): for the Veteran, a Coroner whose disguise
 * lends the instant knife, and the NoellesRoles Scavenger, the press of the use key raises the stance itself, with no
 * windup, no item use and no sound ({@code mixin.item.knife.KnifeItemInstantSharpenMixin}), from either hand
 * ({@code BladeStance.bladeHand}: the off hand when only it holds a blade). They stab only from the
 * stance like everybody else: outside it their left-click is the plain click, so a holder who only wants to shove
 * somebody cannot kill by accident (owner, 2026-11-30; before that these three stabbed straight from the use key).
 * Nobody stabs with the knife without the stance. A Close Quarters holder may raise the knife again during the
 * stance, because that raise is the trait's parry. A lethal plain click pays what a lethal stab pays: the Veteran a
 * use, the Outlaw Knife its own kill cooldown, other knives 30 s before traits. So does a fully shielded hit (owner,
 * 2026-11-30); one an immunity voided costs nothing.</p>
 *
 * <p>A stance allows three stabs, and one that ends without a kill leaves a cooldown on the knife (owner, 2026-12-03,
 * {@code BladeRules.stanceCooldownTicks}): 10 s when it saw no stab, 33 % of the knife's kill cooldown per stab
 * ({@code NonPlayerTargetWeapons.knifeStabCooldownTicks}). The Outlaw Knife can charge another dash in the stance
 * and pays no idle cooldown. No stance cooldown for holders whose kills cost no cooldown, nor for the
 * Dancer and Oath blades, whose kills skip the native knife cooldown ({@link #killCooldownTicks}).</p>
 *
 * 作为刀刃（{@code item.blade}）的 Wathe 小刀：它的配置，以及小刀刺击的每条服务端路径都要问的两个问题。路径本身留在原处：
 * Wathe 的 {@code KnifeStabPayload} 接收器（{@code mixin.item.knife.KnifeStabPayloadBladeMixin}）与对该接收器的接管
 * （{@code VeteranKnifeService} 中的老兵与验尸官瞬发刀、{@code SilencerKnifeService} 中的静语者），外加魔术师对录制刺击的回放。
 * 客户端仍然发送 Wathe 的 {@code KnifeStabPayload}；本模组没有为小刀新增数据包。
 *
 * <p>每一刺都经攻击核心出手（{@code BladeStrike.Stab}）：部位血量池不接下时（血量模式关闭、受害者不在对局中、替身目标）为击杀，
 * 与每把小刀一贯的行为一致；接下时为小刀的一击。</p>
 *
 * <p>配置：普通左键造成 {@link BladeRules#KNIFE_PLAIN_DAMAGE}，刺击造成 {@link BladeRules#KNIFE_STAB_DAMAGE}，死因均为
 * {@code GameConstants.DeathReasons.KNIFE}（常量本身；NoellesRoles 按引用比较）。按住使用达到现有的蓄力时间即磨好，词条照常
 * 计入（{@code SparkTraitsApi.getKnifeWindupTicks}：11 刻，老练 9 刻，狭路相逢举刀 3 刻；双面怜人的影誓之刃与独舞之刃按物品堆
 * 判定为 3 刻）。有三类持有者可以立刻磨好
 * （{@link #sharpensInstantly}）：老兵、伪装借得瞬发刀的验尸官，以及 NoellesRoles 的清道夫——按下使用键本身即举起架势，没有前摇、
 * 不开始物品使用、也没有音效（{@code mixin.item.knife.KnifeItemInstantSharpenMixin}），任一只手皆可
 * （{@code BladeStance.bladeHand}：只有副手持刀时即副手）。他们与其他人一样只能在架势中刺出：架势
 * 之外的左键就是普通左键，因此只想把人推开的持有者不会误杀（所有者，2026-11-30；在此之前这三类持有者按下使用键即直接刺出）。
 * 没有人能不经架势用小刀刺出。狭路相逢的持有者在架势期间仍可再次举刀，因为那次举刀就是该词条的格挡。致命的普通左键与致命的
 * 刺击付出相同的代价：老兵扣一次次数，亡命徒之刀按自身击杀冷却计，其他刀在词条修正前为 30 秒。被护盾整个吸收的攻击同样如此
 * （所有者，2026-11-30）；被免疫判为无效的则不付出任何代价。</p>
 *
 * <p>一次架势允许刺三刀；没有击杀而结束的架势会在小刀上留下冷却（所有者，2026-12-03，{@code BladeRules.stanceCooldownTicks}）：
 * 一刺未出 10 秒，每刺小刀击杀冷却的 33%（{@code NonPlayerTargetWeapons.knifeStabCooldownTicks}）。亡命徒之刀在架势中仍可
 * 蓄力冲刺，一刺未出时免去架势冷却。击杀不付冷却的持有者
 * 同样不付；舞者之刃与影誓刀也不付——它们的击杀跳过原生小刀冷却（{@link #killCooldownTicks}）。</p>
 */
public final class WatheKnife {
    /**
     * Wathe's own windup: the knife stabs on release once more than 10 ticks have elapsed.
     * Wathe 自身的前摇：已用刻数超过 10 之后松手才会刺出。
     */
    public static final int WINDUP_TICKS = 11;
    /** Wathe's server reach of a knife stab. / Wathe 刀刺的服务端距离。 */
    public static final double REACH = 3.0;

    /**
     * The Wathe knife's profile. It also takes the Outlaw Knife ({@code role.neutral.lonewalker.OutlawKnifeItem}), a
     * {@code KnifeItem} sharing Wathe's stance, three stabs and plain click (2026-12-08, PR #53), but paying the dash
     * cooldown on a kill. The cooldown goes on the knife that stabbed ({@link #knifeOf}). This profile also takes
     * the Throwing Knife ({@code item.throwingknife.ThrowingKnifeItem}, owner 2026-12-11: its charge "当正常刀使用"),
     * whose drop key throws it instead.
     * Wathe 小刀的配置。它同样接纳亡命徒之刀（{@code role.neutral.lonewalker.OutlawKnifeItem}）——一把独立的
     * {@code KnifeItem}，与 Wathe 小刀共用架势、三刺与普通左键（2026-12-08，PR #53），但击杀按冲刺命中计冷却。冷却记在出刺
     * 的刀上（{@link #knifeOf}）。飞刀（{@code item.throwingknife.ThrowingKnifeItem}，所有者 2026-12-11：蓄力
     * “当正常刀使用”）同样如此，其丢弃键则把它投出。
     */
    public static final BladeProfile PROFILE = BladeProfile.of(
                    stack -> stack.isOf(WatheItems.KNIFE) || stack.getItem() instanceof OutlawKnifeItem
                            || stack.getItem() instanceof ThrowingKnifeItem,
                    GameConstants.DeathReasons.KNIFE)
            .stabDamage(BladeRules.KNIFE_STAB_DAMAGE)
            .reach(REACH)
            .stanceTicks(BladeRules.STANCE_TICKS)
            .sharpenedAfter((holder, stack) -> SparkTraitsApi.getKnifeWindupTicks(holder, stack, WINDUP_TICKS))
            .sharpenedAtOnceBy(WatheKnife::sharpensInstantly)
            .raisesInStance((holder, stack) -> stack.getItem() instanceof OutlawKnifeItem
                    || SparkTraitsApi.raisesKnifeAsGuard(holder, stack))
            .freeIdleStanceWhen(stack -> stack.getItem() instanceof OutlawKnifeItem)
            .plainClick(WatheKnife::beginPlainClick)
            .killCooldown(WatheKnife::killCooldownTicks)
            .build();

    private static boolean registered;

    private WatheKnife() {
    }

    /**
     * Registered once from {@code SparkDLC#onInitialize}: the profile, and Wathe's knife carrying its plain click
     * ({@link BladeRules#KNIFE_PLAIN_DAMAGE}) as its main-hand attack damage, added to its default components (Fabric's
     * {@code DefaultItemComponentEvents.MODIFY}, merged with what it has), which vanilla's own attack reads too.
     * 由 {@code SparkDLC#onInitialize} 注册一次：配置，以及让 Wathe 小刀以主手攻击伤害携带其普通左键伤害
     * （{@link BladeRules#KNIFE_PLAIN_DAMAGE}），通过 Fabric 的 {@code DefaultItemComponentEvents.MODIFY} 加入其默认组件（与其已有
     * 组件合并），原版自身攻击同样读取它。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BladeProfiles.register(PROFILE);
        DefaultItemComponentEvents.MODIFY.register(context -> context.modify(WatheItems.KNIFE, components ->
                components.add(DataComponentTypes.ATTRIBUTE_MODIFIERS, MeleeAttackDamage.withAttackDamage(
                        components.getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS,
                                AttributeModifiersComponent.DEFAULT), BladeRules.KNIFE_PLAIN_DAMAGE))));
    }

    /**
     * Both sides: whether {@code holder} sharpens the knife at once, by the press of the use key alone: the Veteran,
     * a Coroner whose disguise lends the instant knife, and the NoellesRoles Scavenger. With health mode off these
     * are the holders whose use key stabs straight away, as it always did.
     * 两端通用：{@code holder} 是否只需按下使用键即可立刻磨好小刀：老兵、伪装借得瞬发刀的验尸官，以及 NoellesRoles 的清道夫。
     * 血量模式关闭时，这些正是按下使用键即直接刺出的持有者，与以往相同。
     */
    public static boolean sharpensInstantly(PlayerEntity holder) {
        if (holder == null || holder.getWorld() == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(holder.getWorld());
        return VeteranRules.isVeteran(game.getRole(holder))
                || CoronerService.hasInstantSilentKnifeDisguise(holder)
                || game.isRole(holder, Noellesroles.SCAVENGER);
    }

    /**
     * Whether the entity behind a stab payload's raw id is a stand-in for {@code victim} (today a Raven Form crow,
     * which the stab paths resolve to its owner): the stab then keeps its old outcome, the owner dies outright.
     * 刺击数据包原始 id 对应的实体是否是 {@code victim} 的替身（目前为化鸦乌鸦，各刺击路径会把它解析为其主人）：此时这一刺保持
     * 原有结果，主人直接死亡。
     */
    public static boolean isStandIn(ServerPlayerEntity attacker, int targetId, ServerPlayerEntity victim) {
        Entity raw = attacker.getServerWorld().getEntityById(targetId);
        return raw != victim;
    }

    /**
     * Whether a knife stab of {@code attacker} at {@code victim} must be dropped: the blade mechanic governs it (it would
     * land on the pool and does not go through a stand-in) and the attacker is not in the stance, does not hold the knife
     * in the hand the stance was raised in (main or off, {@code BladeStance.bladeHand}), has it cooling down, has used
     * the stance's three stabs, or already stabbed in this server tick ({@code BladeStrike.refusesStab}, which also takes
     * and counts an accepted stab). False, with nothing touched, for a stab the mechanic does not govern. Ask once per
     * stab, after the path's own target checks and before its parry, record and costs.
     * {@code attacker} 刺向 {@code victim} 的一刺是否必须丢弃：刀刃机制管辖它（它会落在血量池上且不经由替身），而攻击者不在架势中、
     * 举起架势的那只手（主手或副手，{@code BladeStance.bladeHand}）中没有持刀、刀在冷却中、架势的三刺已用完，或本服务端刻内已经
     * 刺过（{@code BladeStrike.refusesStab}，同时占用并计入被接受的一刺）。机制不管辖的刺击返回 false，且不改动任何状态。每次刺击
     * 询问一次，位于该路径自身的目标检查之后、其格挡、记录与各项代价之前。
     */
    public static boolean refusesStab(ServerPlayerEntity attacker, ServerPlayerEntity victim, boolean standIn) {
        return BladeStrike.refusesStab(attacker, victim, PROFILE, standIn);
    }

    /**
     * The blade mechanic's gate of a knife stab whose path knows the victim directly (Wathe's receiver before any
     * stand-in is resolved); see {@code BladeStrike.gate}. / 路径直接知道受害者时（Wathe 的接收器，尚未解析任何替身）小刀刺击的
     * 刀刃机制关口；见 {@code BladeStrike.gate}。
     */
    public static BladeStrike.StabGate gateStab(ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        return BladeStrike.gate(attacker, victim, PROFILE, false);
    }

    /**
     * The blow of an accepted knife stab, in place of the path's own
     * {@code GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE)}, which the caller
     * passes to {@code strike} as the kill: 7 damage on the struck body part where the pool takes it, that kill call
     * where it does not ({@code BladeStrike.Stab}). The caller declares on it what the stab owes (its cooldown or its
     * use, as {@code whenKillIsPaid}).
     * 已被接受的小刀刺击的这一击，用来取代该路径自身的
     * {@code GameFunctions.killPlayer(victim, true, attacker, GameConstants.DeathReasons.KNIFE)}——调用方把后者作为击杀传给
     * {@code strike}：血量池接下时对被击中的部位造成 7 点伤害，不接下时即该击杀调用（{@code BladeStrike.Stab}）。调用方在其上声明
     * 这一刺欠下的东西（冷却或次数，作为 {@code whenKillIsPaid}）。
     */
    public static BladeStrike.Stab stab(ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        return BladeStrike.stab(attacker, victim, PROFILE);
    }

    /**
     * The same blow for a stab nobody aims right now (the Magician's replay): {@code attacker} answers for it, the
     * ray starts at {@code start} and runs along {@code direction}, and no player's latency is rewound.
     * 同样的一击，用于此刻无人瞄准的刺击（魔术师的回放）：由 {@code attacker} 负责，射线自 {@code start} 起沿 {@code direction}
     * 延伸，不回溯任何玩家的延迟。
     */
    public static BladeStrike.Stab stabFrom(ServerPlayerEntity attacker, ServerPlayerEntity victim, Vec3d start,
                                            Vec3d direction) {
        return stab(attacker, victim).along(null, start, direction);
    }

    /**
     * The blow of a stab that Wathe's own receiver settles ({@code mixin.item.knife.KnifeStabPayloadBladeMixin}), with
     * {@code kill} Wathe's kill call. Wathe sets the knife cooldown itself right after that call, with every modifier
     * of that call, and the receiver lets it do so only for a blow that {@code costsAKill()}; what a wound owes is the
     * cooldown at the day the victim dies of the bleeding it caused (owner 2026-12-02), paid then with the formula of
     * that moment ({@code NonPlayerTargetWeapons.applyKnifeStabCooldown}: none in creative, in Loose Ends, for a Veteran
     * or an instant-knife Coroner), on the knife item, in hand or not. Declared on the attack, so the bleed-out pays it
     * by itself; the declared cost does nothing at the stab itself, where Wathe's call is the payment.
     * 由 Wathe 自己的接收器结算的一刺（{@code mixin.item.knife.KnifeStabPayloadBladeMixin}），{@code kill} 为 Wathe 的击杀调用。
     * Wathe 会在该调用之后立即自行设置刀的冷却（带有该调用上的全部修正），接收器只让 {@code costsAKill()} 的一击这样做；伤势欠下的
     * 是受害者因它引发的出血而死那一天的冷却（所有者 2026-12-02），届时按当时的公式支付
     * （{@code NonPlayerTargetWeapons.applyKnifeStabCooldown}：创造模式、Loose Ends、老兵与验尸官瞬刀没有冷却），记在小刀这件物品
     * 上，无论它是否在手中。它声明在攻击上，因此流血致死会自行支付；声明的代价在刺击当时什么都不做，那时 Wathe 的调用就是支付。
     */
    public static AttackOutcome receiverStab(ServerPlayerEntity attacker, ServerPlayerEntity victim, boolean standIn,
                                             Runnable kill) {
        boolean[] struck = {false};
        Item knife = knifeOf(attacker, WatheItems.KNIFE);
        AttackOutcome blow = stab(attacker, victim)
                .throughStandIn(standIn)
                .whenKillIsPaid(() -> {
                    if (struck[0]) {
                        NonPlayerTargetWeapons.applyKnifeStabCooldown(attacker, new ItemStack(knife));
                    }
                })
                .strike(kill);
        struck[0] = true;
        return blow;
    }

    /**
     * The Silencer and puppet stab handlers replace Wathe's receiver, including its creative and Loose Ends exemptions.
     * 静语者刺击和刺中皮套时接管 Wathe 的接收器，保留创造模式和 Loose Ends 的冷却豁免。
     */
    public static void applyStabCooldown(ServerPlayerEntity attacker) {
        if (!attacker.isCreative()
                && GameWorldComponent.KEY.get(attacker.getWorld()).getGameMode() != WatheGameModes.LOOSE_ENDS) {
            attacker.getItemCooldownManager().set(WatheItems.KNIFE, BladeRules.KNIFE_KILL_COOLDOWN_TICKS);
        }
    }

    /**
     * The knife item a stab of {@code attacker} charges its cooldown to: the item of the blade the mechanic reads
     * ({@code BladeStance.bladeStack}) when this profile takes it (the Wathe knife, the Outlaw Knife or the Throwing
     * Knife), else
     * {@code fallback} (Wathe's receiver names the Wathe knife, and accepts a stab without any knife in hand). Reads the
     * stacks, never the role.
     * {@code attacker} 的一刺把冷却记在哪件小刀物品上：本配置接纳机制所读那只手中的刀（{@code BladeStance.bladeStack}，即 Wathe
     * 小刀、亡命徒之刀或飞刀）时为该刀的物品，否则为 {@code fallback}（Wathe 的接收器写的是 Wathe 小刀，且手中无刀也接受刺击）。
     * 只读取物品堆，从不读取身份。
     */
    public static Item knifeOf(PlayerEntity attacker, Item fallback) {
        ItemStack blade = BladeStance.bladeStack(attacker);
        return PROFILE.matches(blade) ? blade.getItem() : fallback;
    }

    /**
     * The stance uses the actual knife's kill cooldown. The Dancer and Oath blades skip the native cooldown
     * ({@code DualFacedWeapons.killSkipsNativeCooldown}; the Oath blade keeps its own timer).
     * 架势按出刺的刀自身的击杀冷却计价。舞者之刃和影誓刀跳过原生冷却（{@code DualFacedWeapons.killSkipsNativeCooldown}；
     * 影誓刀使用自己的计时）。
     */
    private static int killCooldownTicks(ServerPlayerEntity holder, ItemStack blade) {
        return DualFacedWeapons.killSkipsNativeCooldown(blade) ? 0
                : NonPlayerTargetWeapons.knifeStabCooldownTicks(holder, blade.getItem());
    }

    private static BladeProfile.PlainClick.Landed beginPlainClick(ServerPlayerEntity attacker,
                                                                  ServerPlayerEntity victim) {
        @Nullable BladeProfile.PlainClick.Landed veteran = VeteranKnifeService.beginPlainClick(attacker, victim);
        if (veteran != null) {
            return veteran;
        }
        // A plain click is the main hand's: its knife pays. / 普通左键属于主手：由主手的刀支付。
        ItemStack mainHand = attacker.getMainHandStack();
        Item knife = PROFILE.matches(mainHand) ? mainHand.getItem() : WatheItems.KNIFE;
        return costsAKill -> {
            if (costsAKill) {
                // A bleed-out can settle after the holder switched knives. / 出血致死结算时，持有者可能已换刀。
                NonPlayerTargetWeapons.applyKnifeStabCooldown(attacker, new ItemStack(knife));
            }
        };
    }
}
