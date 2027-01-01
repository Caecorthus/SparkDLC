package dev.caecorthus.sparkdlc.trait.api;

import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.trait.component.TraitIdCodec;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.trait.assignment.TraitRoleChangeRevalidation;
import dev.caecorthus.sparkdlc.trait.presentation.OwnerInventoryPresentation;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveConsequenceService;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveFactionFlip;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveInstinctService;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveTraitService;
import dev.caecorthus.sparkdlc.trait.lifecycle.RoundEndTraitResolver;
import dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionTraitService;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandFinalMomentService;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandService;
import dev.caecorthus.sparkdlc.trait.civilian.police.GoingDarkRules;
import dev.caecorthus.sparkdlc.trait.global.CautiousTrait;
import dev.caecorthus.sparkdlc.trait.global.GlobalTraitService;
import dev.caecorthus.sparkdlc.trait.global.StandsFirmService;
import dev.caecorthus.sparkdlc.trait.global.pig.PigTraitService;
import dev.caecorthus.sparkdlc.trait.killer.KillerTraitService;
import dev.caecorthus.sparkdlc.trait.killer.combat.CloseQuartersService;
import dev.caecorthus.sparkdlc.trait.killer.combat.ForcedMeleeCooldownService;
import dev.caecorthus.sparkdlc.trait.killer.conscience.BluePoisonInteropService;
import dev.caecorthus.sparkdlc.trait.killer.conscience.ConscienceCrowbarService;
import dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeService;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentProvider;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Stable, null-safe trait queries: the mod's public contract toward its other features and third-party add-ons.
 * 稳定且支持空值的天赋查询接口：本模组面向自身其他功能与第三方附属模组的公开契约。
 */
public final class SparkTraitsApi {
    /**
     * Visits an ordered snapshot of effective, owner-visible inventory trait texts.
     * Client only in effect, common-safe on servers. Mutable texts are detached copies.
     * An empty visit is successful; collection/visitor exceptions propagate to the presenter.
     */
    public static void visitOwnerInventoryTraits(PlayerEntity player, BiConsumer<Text, List<Text>> visitor) {
        OwnerInventoryPresentation.visit(player, visitor);
    }

    /**
     * V1 inventory presentation protocol, kept for its signature: the mod's own owner inventory card shows the owner's
     * traits itself (asked directly, it was this protocol's only registrant), so no external presenter is accepted
     * and the answer is always false.
     * V1 背包展示协议，仅为保留签名：本模组自己的本人背包卡片直接显示本人天赋（直接调用；它曾是该协议唯一的注册方），
     * 因此不接受任何外部展示方，恒返回 false。
     */
    public static boolean registerExternalInventoryPresenterV1(BooleanSupplier presenter) {
        return false;
    }

    /** One accepted trigger pull, including synthetic repeats; observers never own punishment.
     * 一次有效扣动扳机（含补射）；观察者不接管误杀惩罚。 */
    public interface GunShotCycleListener {
        void cycleStarted(ServerPlayerEntity shooter, UUID cycleId, net.minecraft.item.Item weapon);
        Object beforeTargetKill(ServerPlayerEntity shooter, UUID cycleId, ServerPlayerEntity target);
        void afterTargetKill(ServerPlayerEntity shooter, UUID cycleId, ServerPlayerEntity target, Object token);
        void initialCooldownEstablished(ServerPlayerEntity shooter, UUID cycleId, net.minecraft.item.Item weapon,
                                        int startTick, int endTick, int currentTick);
        void cycleClosed(ServerPlayerEntity shooter, UUID cycleId);
    }

    public static void registerGunShotCycleListener(GunShotCycleListener listener) {
        dev.caecorthus.sparkdlc.trait.civilian.police.GunShotCycles.addListener(listener);
    }

    /** Updates and syncs exact remaining time without applying cooldown modifiers twice.
     * 精确修改并同步剩余时间，不重复计算冷却倍率。
     * <p>The exact write runs past the trait cooldown modifiers and performs the vanilla set itself (negative
     * {@code ticks} count as 0). Returns true once it wrote; false, with nothing written, only for a null player or
     * item, and then the caller must fall back to {@code ItemCooldownManager.set}: never run both, that would send
     * two cooldown packets.
     * <p>精确写入越过词条冷却倍率，并自行完成原版写入（负的 {@code ticks} 按 0 处理）。写入后返回 true；仅在玩家或物品
     * 为空时不写入并返回 false，此时调用方需回退到 {@code ItemCooldownManager.set}：二者不可同时执行，否则会发送两次
     * 冷却数据包。 */
    public static boolean setExactItemCooldownRemaining(ServerPlayerEntity player, net.minecraft.item.Item item, int ticks) {
        if (player == null || item == null) {
            return false;
        }
        dev.caecorthus.sparkdlc.util.ExactItemCooldowns.setPastModifiers(player, item, ticks);
        return true;
    }

    public static int getItemCooldownTick(PlayerEntity player) {
        return player == null ? 0 : ((dev.caecorthus.sparkdlc.mixin.cooldown.ItemCooldownManagerAccessor)
                player.getItemCooldownManager()).sparkdlc$getTick();
    }

    public static int getItemCooldownRemaining(PlayerEntity player, net.minecraft.item.Item item) {
        return dev.caecorthus.sparkdlc.util.ExactItemCooldowns.remainingTicks(player, item);
    }

    /** Marksman range multiplier for downstream police weapons: 1.3 when the player's runtime police role
     * holds an active Marksman, otherwise 1.0. Never Niko's fixed range. Null-safe, client- and server-safe.
     * 下游警用武器的精确枪手射程倍率：运行时警职持有生效的精确枪手时为 1.3，否则为 1.0；
     * 绝不返回 Niko 固定射程。支持空值，客户端与服务端均可调用。 */
    public static double getMarksmanRangeMultiplier(PlayerEntity player) {
        return player == null || player.getWorld() == null ? 1.0
                : dev.caecorthus.sparkdlc.trait.civilian.police.VigilanteVeteranTraitService.marksmanRangeMultiplier(player);
    }

    /** Target range for a downstream gun that validates its own shots: Niko's fixed 300 blocks while
     * {@code shooter} is a sneaking Niko holder and {@code gun} is one Niko covers (revolver, derringer, Savior
     * pistol, Gun of Benevolence), otherwise {@code baseRange}; never below {@code baseRange}. For client-aimed shots,
     * a receiver that keeps its own tolerance rejects Niko's long shots. Null-safe, client- and server-safe.
     * 供自行校验射击的下游枪械查询目标距离：{@code shooter} 是潜行的 Niko 持有者且 {@code gun} 属于 Niko 覆盖的枪
     * （左轮、德林加、救世主手枪、仁之枪）时为固定 300 格，否则为 {@code baseRange}；绝不低于 {@code baseRange}。
     * 对客户端瞄准的枪械，接收方若沿用自身容差会拒绝 Niko 的远距离射击。支持空值，客户端与服务端均可调用。 */
    public static double getServerGunTargetRange(PlayerEntity shooter, net.minecraft.item.Item gun, double baseRange) {
        return shooter == null || shooter.getWorld() == null || gun == null ? baseRange
                : Math.max(baseRange, dev.caecorthus.sparkdlc.trait.civilian.police.VigilanteVeteranTraitService
                        .serverGunTargetRange(baseRange, shooter, gun));
    }

    /** Server-only, null-safe: whether a downstream police gun's wathe:gun_shot kill of victim by shooter counts as a Heavy Artillery shot (active trait on a gun-police runtime role, within the trait's 5-block feet-to-feet reach, shooter != victim). Never kills or mutates anything.
     *  仅服务端、支持空值：下游警用枪械以 wathe:gun_shot 击杀时，是否算作重炮手射击（持有生效词条的警职、在 5 格内、射手不是受害者）。不击杀也不修改任何状态。 */
    public static boolean isHeavyArtilleryGunShot(ServerPlayerEntity shooter, ServerPlayerEntity victim) {
        // Eligibility only: the Jester-transition guard belongs to the revolver's second kill call, and the owner
        // decided downstream guns also pierce Jester-moment armour (2026-10-07).
        // 仅判定资格：小丑过渡守卫属于左轮的第二次击杀调用，所有者决定下游枪械同样可击穿小丑时刻护甲（2026-10-07）。
        return dev.caecorthus.sparkdlc.trait.civilian.police.VigilanteVeteranTraitService.isHeavyArtilleryShot(
                shooter, victim, dev.doctor4t.wathe.game.GameConstants.DeathReasons.GUN);
    }

    /** Throw charge for downstream throwables that time their own charge instead of vanilla item use:
     * shortened when the player holds an active Herculean Strength, otherwise {@code baseTicks}.
     * Launch speed needs no call; the trait scales every thrown projectile itself. Null-safe, both sides.
     * 供自行计时蓄力（不走原版使用流程）的下游投掷物查询蓄力时长：玩家持有生效的力大无穷时缩短，
     * 否则返回 {@code baseTicks}。初速无需调用，该天赋会自行放大所有投掷物。支持空值，两端均可调用。 */
    public static int getThrowChargeTicks(PlayerEntity player, int baseTicks) {
        return player == null || player.getWorld() == null ? baseTicks
                : dev.caecorthus.sparkdlc.trait.killer.HerculeanStrengthService.throwChargeTicks(player, baseTicks);
    }

    /** Knife windup for downstream HUDs: the first held tick on which releasing Wathe's knife stabs. Pass Wathe's
     * own windup as {@code baseTicks} (11: the knife needs more than 10 elapsed ticks); the result is shorter while
     * the player holds an active Seasoned (9) or raises the knife with Close Quarters (3), or when {@code knife} is a
     * Dual-Faced Oath or Dancer blade (3, read from the stack, whoever holds it). It is the same rule the
     * knife's release check uses, so a meter driven by it fills exactly when a release starts to count.
     * {@code knife} is the stack being raised. Null-safe, both sides.
     * 供下游 HUD 查询小刀前摇：松手即可出刀的第一个按住刻。{@code baseTicks} 传入 Wathe 自身的前摇（11：小刀要求
     * 已用刻数超过 10）；玩家持有生效的老练时缩短为 9，以狭路相逢举刀时缩短为 3；{@code knife} 是双面怜人的影誓之刃或
     * 独舞之刃时也为 3（按物品堆判定，谁拿着都一样）。它与小刀松手判定使用同一条规则，
     * 因此据此绘制的进度条恰好在松手开始有效时读满。{@code knife} 为正在举起的物品。支持空值，两端均可调用。 */
    public static int getKnifeWindupTicks(PlayerEntity player, ItemStack knife, int baseTicks) {
        return player == null || player.getWorld() == null || knife == null || knife.isEmpty() || baseTicks <= 0
                ? baseTicks
                : dev.caecorthus.sparkdlc.trait.killer.combat.CloseQuartersService
                        .knifeReleaseThreshold(player, knife, baseTicks - 1) + 1;
    }

    /** Whether raising {@code knife} is a guard of its own for {@code player}: the raised knife of an active Close
     * Quarters, which parries while it is held up. The blade stance asks this so that such a holder may raise the
     * knife again while the stance runs; the stance itself is neither restarted nor extended by that raise. False for
     * every other holder and item. Null-safe, both sides.
     * 对 {@code player} 而言举起 {@code knife} 本身是否就是一种防御：即生效的狭路相逢的举刀，举着时可以格挡。举刀架势据此允许
     * 这类持有者在架势进行期间再次举刀；架势本身不会因这次举刀重新开始或延长。其他持有者与物品均为 false。支持空值，两端均可调用。 */
    public static boolean raisesKnifeAsGuard(PlayerEntity player, ItemStack knife) {
        return player != null && player.getWorld() != null && knife != null
                && CloseQuartersService.isRaisedKnife(knife) && CloseQuartersService.hasRaisedKnifeTrait(player);
    }

    /** Makes a death reason terminal: kills with it skip the trait revive/counter hooks (an unprotectable penalty).
     * Read live at kill time, so registering at server start is early enough; idempotent; {@code reason} must not
     * be null.
     * 把死亡原因登记为终结原因：以它造成的击杀会跳过词条的复活/反击钩子（不可保护的惩罚）。击杀时实时读取，因此在服务端
     * 启动时登记即足够早；可重复登记；{@code reason} 不可为空。 */
    public static void registerTerminalDeathReason(Identifier reason) {
        dev.caecorthus.sparkdlc.trait.lifecycle.TerminalDeathRules.register(reason);
    }

    /** Terminal for all other trait protections. / 对绝处逢生以外的词条保护属于终结死因。 */
    public static void registerTerminalDeathReasonAllowingLastEscape(Identifier reason) {
        dev.caecorthus.sparkdlc.trait.lifecycle.TerminalDeathRules.registerAllowingLastEscape(reason);
    }

    /**
     * Registers a trait every player whose final round role matches {@code role} must hold (for example a role whose
     * kit is built around one trait). Applied during round trait planning, after every role-changing step, as a
     * forced random trait: it replaces random traits that are incompatible with it or that would overflow the slots,
     * but it is skipped (logged) when the trait is disabled in this world, or when the player's admin-locked traits are
     * incompatible with it or already fill every slot; a locked trait is never removed for it. Rules apply in
     * registration order; register once at start-up. Neither argument may be null.
     * 登记一个天赋：最终本局职业匹配 {@code role} 的每名玩家都必须持有它（例如围绕某个天赋设计的职业）。在本局天赋规划中、
     * 所有改写身份的步骤之后，以“强制随机天赋”方式加入：会替换与它冲突或会超出槽位的随机天赋；但若该天赋在本世界被禁用，
     * 或玩家被管理员锁定的天赋与它冲突或已占满全部槽位，则跳过（并记录日志），绝不为它移除锁定天赋。规则按登记顺序应用；
     * 请在启动时登记一次。两个参数均不可为空。
     */
    public static void registerRoleRequiredTrait(Predicate<Role> role, Identifier traitId) {
        dev.caecorthus.sparkdlc.trait.assignment.RoleRequiredTraits.register(role, traitId);
    }

    /**
     * Whether a rule registered through {@link #registerRoleRequiredTrait} names this role. Such a trait is handed out
     * only by the round's trait planning, so a mid-round role pick (Schrödinger's Cat) leaves these roles out rather
     * than give one without the trait its kit is built on. Null-safe.
     * 是否有通过 {@link #registerRoleRequiredTrait} 登记的规则指向该职业。这类天赋只在开局的天赋规划中发放，因此对局中途的
     * 职业抽取（薛定谔之猫）会跳过这些职业，而不是发出一个缺少其核心天赋的职业。可传入 null。
     */
    public static boolean hasRoleRequiredTrait(@Nullable Role role) {
        return dev.caecorthus.sparkdlc.trait.assignment.RoleRequiredTraits.appliesToAny(role);
    }

    /**
     * Registers an item cooldown waiver, asked on both sides with a non-null player and item. While it answers true,
     * every server cooldown write for that item lands as zero (exact writes included), forced melee floors do not
     * apply to it and {@link #getForcedMeleeCooldownTicks} reads 0. Registering the same instance twice has no extra
     * effect; {@code waiver} must not be null.
     * 登记物品冷却豁免，两端都会以非空的玩家与物品询问它。它返回 true 期间，该物品的每次服务端冷却写入都按 0 落地（含精确
     * 写入），强制近战冷却下限不作用于它，{@link #getForcedMeleeCooldownTicks} 读到 0。重复登记同一实例没有额外效果；
     * {@code waiver} 不可为空。
     */
    public static void registerItemCooldownWaiver(java.util.function.BiPredicate<PlayerEntity, net.minecraft.item.Item> waiver) {
        dev.caecorthus.sparkdlc.trait.killer.combat.ItemCooldownWaivers.register(waiver);
    }

    /** Rewrites the duration of an ordinary server item cooldown write; see {@link #registerItemCooldownModifier}.
     *  改写服务端普通物品冷却写入的时长；见 {@link #registerItemCooldownModifier}。 */
    @FunctionalInterface
    public interface ItemCooldownModifier {
        /** Returns the new duration in ticks (return {@code ticks} to leave it). / 返回新的时长（tick；不改则返回 {@code ticks}）。 */
        int modify(ServerPlayerEntity player, net.minecraft.item.Item item, int ticks);
    }

    /**
     * Registers an item cooldown modifier, asked on the server with a non-null player and item for every ordinary
     * cooldown write, after the HEAD cooldown modifiers (NoellesRoles' Stimulation among them) and before the forced
     * melee floor. It is never asked for an exact write (such as {@link #setExactItemCooldownRemaining}, which keeps
     * its length) nor while an {@link #registerItemCooldownWaiver item cooldown waiver} holds (that write is zero).
     * Modifiers chain in registration order; registering the same instance twice has no extra effect; {@code modifier}
     * must not be null.
     * 登记物品冷却修正：服务端每次普通冷却写入都会以非空的玩家与物品询问它，位于 HEAD 冷却修正（含 NoellesRoles 的兴奋）之后、
     * 强制近战冷却下限之前。精确写入从不询问它（如 {@link #setExactItemCooldownRemaining}，保持原时长），物品冷却豁免成立时
     * 也不询问（该写入为 0）。各修正按登记顺序串联；重复登记同一实例没有额外效果；{@code modifier} 不可为空。
     */
    public static void registerItemCooldownModifier(ItemCooldownModifier modifier) {
        dev.caecorthus.sparkdlc.trait.killer.combat.ItemCooldownModifiers.register(modifier);
    }

    /**
     * Registers traits a role never holds: while {@code role} matches a player's role, none of {@code traitIds} is
     * rolled for them, offered in a killer trait pool (Paranoid) or accepted as an admin lock. Rules add up; register
     * once at start-up. Neither argument may be null.
     * 登记某职业永不持有的天赋：只要 {@code role} 匹配玩家的职业，{@code traitIds} 中的天赋就不会被抽给他、不会出现在杀手
     * 天赋池（偏执），也不会被接受为管理员锁定。各规则叠加生效；请在启动时登记一次。两个参数均不可为空。
     */
    public static void registerRoleExcludedTraits(Predicate<Role> role, Set<Identifier> traitIds) {
        dev.caecorthus.sparkdlc.trait.selection.RoleExcludedTraits.register(role, traitIds);
    }

    /**
     * Whether an operator lock of {@code trait} on {@code role} can stand: the check {@code /sparkdlc addTrait} and
     * {@code /wathe:forceRole} apply (audience, permanent role exclusions, Conscience, Last Stand, Refugee, Impostor),
     * plus the police traits' role gates that round start applies to a lock (gun police traits, Niko, the Veteran's
     * two). Gates that depend on the round (player counts, money, selected traits) are not asked. Client-safe: reads
     * only process-wide registrations. Used by the role codex so it never offers a lock the server rejects or drops.
     * 管理员把 {@code trait} 锁给 {@code role} 能否成立：即 {@code /sparkdlc addTrait} 与 {@code /wathe:forceRole} 所做的检查（受众、
     * 永久职业排除、善良、背水一战、难民、内鬼），再加上开局对锁定施加的警类职业门槛（枪械警类、Niko、老兵的两条）。依赖对局的
     * 条件（人数、金币、已选天赋）不询问。客户端可用：只读取进程级登记。供身份图鉴使用，使其不会提供服务端会拒绝或丢弃的锁定。
     */
    public static boolean canLockTraitForRole(Trait trait, Role role) {
        if (trait == null || role == null) {
            return false;
        }
        if (dev.caecorthus.sparkdlc.command.trait.TraitLockValidationService.findAudienceConflict(trait, role) != null) {
            return false;
        }
        Identifier id = trait.id();
        if (id.equals(dev.caecorthus.sparkdlc.trait.civilian.police.PoliceTraits.NIKO)) {
            return dev.caecorthus.sparkdlc.trait.civilian.police.VigilanteVeteranTraitService.canSelectNikoTrait(role);
        }
        if (id.equals(dev.caecorthus.sparkdlc.trait.civilian.police.PoliceTraits.MARKSMAN)
                || id.equals(dev.caecorthus.sparkdlc.trait.civilian.police.PoliceTraits.FAST_RELOAD)
                || id.equals(dev.caecorthus.sparkdlc.trait.civilian.police.PoliceTraits.HEAVY_ARTILLERY)) {
            return dev.caecorthus.sparkdlc.trait.civilian.police.VigilanteVeteranTraitService.canSelectVigilanteTrait(role);
        }
        if (id.equals(dev.caecorthus.sparkdlc.trait.civilian.police.PoliceTraits.WELL_TRAINED)
                || id.equals(dev.caecorthus.sparkdlc.trait.civilian.police.PoliceTraits.GOING_DARK)) {
            return dev.caecorthus.sparkdlc.trait.civilian.police.VigilanteVeteranTraitService.canSelectVeteranTrait(role);
        }
        return true;
    }

    /** How many slot-occupying traits a player may hold or lock. / 玩家可持有或锁定的占槽天赋数上限。 */
    public static int maxTraitSlots() {
        return TraitPlayerComponent.MAX_TRAITS;
    }

    /** Whether a death reason is registered terminal (an unprotectable penalty); a null reason answers false.
     * 该死亡原因是否已登记为终结原因（不可保护的惩罚）；原因为空时返回 false。 */
    public static boolean isTerminalDeathReason(Identifier reason) {
        return dev.caecorthus.sparkdlc.trait.lifecycle.TerminalDeathRules.contains(reason);
    }

    /** Last Escape, silenced effective killer, or a registered round-wide block (the Lone Walker Moment). The trait
     * feature gates NoellesRoles' skill packets itself; every other role's own skill packets must ask this themselves.
     * Both sides: a registered block must read synced state only.
     * 脱险、被沉默的有效杀手，或已登记的全局封锁（孤行者时刻）。词条功能只自行拦截 NoellesRoles 的技能数据包；其余职业自有的
     * 技能数据包必须自行查询。两端通用：登记的封锁只能读取已同步的状态。 */
    public static boolean isRoleSkillBlocked(PlayerEntity player) {
        return player != null && (isKillerInteractionBlocked(player)
                || dev.caecorthus.sparkdlc.trait.compat.noellesroles.SilencedKillerRestrictionService.isRestricted(player)
                || isRoleSkillBlockedByRule(player));
    }

    /**
     * Registers a block every role skill obeys while it answers true (StarRailExpress' one global
     * {@code isSkillAvailable}: the Lone Walker Moment turns every role skill off). The predicate runs on both sides for
     * every skill use, so it must be cheap and read synced state only. Call once at start-up.
     * 登记一条所有职业技能都服从的封锁，返回 true 期间生效（StarRailExpress 的全局 {@code isSkillAvailable}：孤行者时刻会关闭
     * 所有职业技能）。谓词在两端每次使用技能时执行，因此必须廉价且只读取已同步的状态。在启动时调用一次。
     */
    public static void registerRoleSkillBlock(Predicate<PlayerEntity> block) {
        ROLE_SKILL_BLOCKS.add(java.util.Objects.requireNonNull(block, "block"));
    }

    /**
     * Only the registered round-wide blocks of {@link #registerRoleSkillBlock}; the NoellesRoles skill-packet gate adds
     * them to its own Last Escape / silence checks.
     * 只看 {@link #registerRoleSkillBlock} 登记的全局封锁；NoellesRoles 技能数据包拦截在自身的脱险 / 沉默判定之外加上它们。
     */
    public static boolean isRoleSkillBlockedByRule(PlayerEntity player) {
        if (player == null) {
            return false;
        }
        for (Predicate<PlayerEntity> block : ROLE_SKILL_BLOCKS) {
            if (block.test(player)) {
                return true;
            }
        }
        return false;
    }

    private static final List<Predicate<PlayerEntity>> ROLE_SKILL_BLOCKS =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /**
     * Server only, for a {@code KillPlayer.AFTER} listener: whether the victim of the death being settled held the trait
     * at that death. Right on either side of the trait feature's own AFTER listener, which snapshots the victim's traits
     * and then wipes them: before it the active set answers, after it the death snapshot it just wrote.
     * 仅服务端，供 {@code KillPlayer.AFTER} 监听器使用：正在结算的这次死亡中，死者死亡时是否持有该词条。无论在词条功能自己的
     * AFTER 监听器（先快照死者词条、再清空）之前还是之后调用都正确：之前由当前词条回答，之后由它刚写下的死亡快照回答。
     */
    public static boolean heldTraitAtDeath(ServerPlayerEntity victim, Identifier traitId) {
        return victim != null && traitId != null
                && (hasActiveTrait(victim, traitId)
                || TraitWorldComponent.KEY.get(victim.getWorld()).getDeathTraitSnapshot(victim.getUuid())
                .contains(traitId));
    }

    /**
     * Whether a player Cardinal Component is the trait feature's trait list. Its state is restored through
     * {@link #restoreActiveTraitsForRuntime} (which reruns the traits' own hooks), never by replaying its NBT: the NBT
     * holds the trait lists but resets the runtime flags (pig body, hidden instinct, Depression) to their defaults.
     * 玩家 Cardinal 组件是否为词条功能的词条列表。其状态通过 {@link #restoreActiveTraitsForRuntime}（会重新执行词条自身钩子）恢复，
     * 绝不靠回放其 NBT：NBT 存有词条列表，但会把运行时标记（猪体型、隐藏直觉、抑郁）重置为默认值。
     */
    public static boolean isTraitPlayerComponent(org.ladysnake.cca.api.v3.component.ComponentKey<?> key) {
        return key == TraitPlayerComponent.KEY;
    }

    private SparkTraitsApi() {
    }

    /**
     * Returns whether the player currently owns the active trait.
     * 返回玩家当前是否拥有指定的生效天赋。
     */
    public static boolean hasActiveTrait(PlayerEntity player, Identifier traitId) {
        return player != null
                && traitId != null
                && TraitPlayerComponent.KEY.get(player).hasActiveTrait(traitId);
    }

    /**
     * The player's effective mood type: the one Wathe's mood component runs on after the traits' rules (Conscience
     * gives REAL, NONE while a Wraith is active; Impostor gives FAKE; otherwise the role's own; no role reads NONE).
     * Both sides. / 玩家的有效理智类型：按词条规则得出、Wathe 理智组件实际使用的类型（善良为 REAL，冤魂激活时为 NONE；
     * 内鬼为 FAKE；否则为职业自身的类型；没有职业时为 NONE）。双端可用。
     */
    public static Role.MoodType effectiveMoodType(PlayerEntity player, @Nullable Role role) {
        return EffectiveTraitService.effectiveMoodType(player, role);
    }

    /**
     * The mood a HUD shows for the player, as a signed fraction of the player's own mood range, always in -1..1.
     * At or above zero it is {@code mood / max}, where max is the player's mood maximum under
     * {@code effectiveMoodType}: 1, or 1.25 for a REAL mood with Steady, so a full Steady mood reads 1 like anyone
     * else's and only falls more slowly. Below zero it is {@code mood / |min|}; the minimum is -1 for every player (no
     * trait moves it), so the breakdown point reads -1. This is the ratio the traits' mood bar used.
     * {@code effectiveMoodType} is the mood type the player is shown with, after the traits' effective-mood rules; a
     * caller inside Wathe's {@code MoodRenderer.renderCivilian} passes REAL, the only type that reaches it. Reads the
     * player's active traits once per call and nothing below zero: a per-frame caller asks once per frame. Null-safe
     * (a null player has no trait); a mood that is not a number reads 0. Display only, both sides.
     * HUD 为该玩家显示的理智值，以其自身理智范围的带符号比例表示，恒在 -1..1 之间。不低于零时为 {@code mood / max}，其中 max 是
     * 玩家在 {@code effectiveMoodType} 下的理智上限：1，或真实理智且拥有“沉稳”时为 1.25，因此沉稳玩家满理智时与其他人一样
     * 读作 1，只是下降得更慢。低于零时为 {@code mood / |min|}；所有玩家的下限都是 -1（没有词条改变它），因此崩溃点读作 -1。
     * 这正是词条理智条所用的比例。{@code effectiveMoodType} 是按词条有效理智规则得出的、玩家实际显示的理智类型；位于 Wathe
     * {@code MoodRenderer.renderCivilian} 内的调用方传入 REAL（只有该类型会进入此方法）。每次调用只读取一次玩家的生效词条，
     * 低于零时完全不读取：逐帧调用方每帧只应询问一次。可传入空玩家（视为没有词条）；非数值的理智读作 0。仅用于展示，双端可用。
     */
    public static float displayedMoodFraction(PlayerEntity player, Role.MoodType effectiveMoodType, float mood) {
        if (Float.isNaN(mood)) {
            return 0.0F;
        }
        if (mood < 0.0F) {
            return -Math.min(1.0F, mood / GlobalTraitService.MOOD_MIN);
        }
        float moodMax = GlobalTraitService.moodMax(effectiveMoodType, getActiveTraitIds(player));
        return GlobalTraitService.positiveMoodBarProgress(mood, moodMax);
    }

    /** The preview has its own traits; the live player still belongs to the lobby. / 预抽有独立的词条，玩家本体仍在大厅阶段。 */
    public static Identifier previewFaction(Identifier base, Collection<Identifier> traits) {
        Identifier flipped = EffectiveFactionFlip.resolveEffectiveFaction(traits, base);
        return flipped == null ? base : flipped;
    }

    /**
     * Killer-team membership after the alignment flips, for a caller that already holds the player's role: Impostor
     * turns an original civilian into a killer, Conscience turns an original killer into a civilian, and with both
     * traits Impostor decides (killer). A null role is on neither side; a null player counts as holding neither trait.
     * 判断玩家是否属于阵营翻转后的有效杀手阵营（供已持有玩家身份的调用方使用）：内鬼词条会把原始好人翻为杀手；
     * 善良词条会把原始杀手翻为好人。若两个词条同时存在，则由内鬼词条负责判定为杀手。身份为空时不属于任何一方；
     * 玩家为空时视为两个词条都没有。
     */
    public static boolean isEffectiveKiller(Role role, PlayerEntity player) {
        if (role == null) {
            return false;
        }
        if (hasActiveTrait(player, TraitIds.IMPOSTOR)) {
            return true;
        }
        if (hasActiveTrait(player, TraitIds.CONSCIENCE)) {
            return false;
        }
        return role.canUseKiller();
    }

    /**
     * Civilian-team membership after the alignment flips, the counterpart of {@link #isEffectiveKiller(Role,
     * PlayerEntity)}: Conscience is asked first (civilian), then Impostor (not a civilian); without either trait the
     * role's original Wathe side decides. A null role is on neither side.
     * 判断玩家是否属于“有效好人阵营”，与 {@link #isEffectiveKiller(Role, PlayerEntity)} 对应：善良词条优先视作好人；
     * 内鬼词条优先视作杀手；没有相关词条时回退到 Wathe 原始角色阵营。身份为空时不属于任何一方。
     */
    public static boolean isEffectiveCivilian(Role role, PlayerEntity player) {
        if (role == null) {
            return false;
        }
        if (hasActiveTrait(player, TraitIds.CONSCIENCE)) {
            return true;
        }
        if (hasActiveTrait(player, TraitIds.IMPOSTOR)) {
            return false;
        }
        return role.isInnocent();
    }

    /**
     * Whether this side knows {@code player} to hold the Impostor trait, for a caller that looks at ANOTHER player.
     * Another player's traits are not synced, so on a client {@link #hasActiveTrait} and {@link #isEffectiveKiller}
     * read "no trait" for them; an effective killer's client (and a spectator's) receives the two alignment flips as
     * flags instead, the ones the killers' instinct colours by. True on the server and for the player's own client
     * whenever the trait is active; always false on the client of anyone outside that set. Null-safe.
     * 本端是否知道 {@code player} 拥有内鬼词条，供观察另一名玩家的调用方使用。其他玩家的词条不会同步，因此在客户端上
     * {@link #hasActiveTrait} 与 {@link #isEffectiveKiller} 对他们读到的是“没有词条”；有效杀手（以及旁观者）的客户端改为收到两个
     * 阵营翻转标记，也就是杀手本能着色所依据的标记。在服务端以及该玩家自己的客户端上，只要词条生效即为 true；不在上述范围内的客户端
     * 恒为 false。可传入空值。
     */
    public static boolean isImpostorVisibleToInstinct(PlayerEntity player) {
        return EffectiveInstinctService.isImpostorVisibleToInstinct(player);
    }

    /**
     * The Conscience counterpart of {@link #isImpostorVisibleToInstinct}. With both flags Impostor decides, as in
     * {@link #isEffectiveKiller}. / {@link #isImpostorVisibleToInstinct} 的善良词条版本。两个标记同时存在时由内鬼决定，与
     * {@link #isEffectiveKiller} 一致。
     */
    public static boolean isConscienceVisibleToInstinct(PlayerEntity player) {
        return EffectiveInstinctService.isConscienceVisibleToInstinct(player);
    }

    /** Normal Conscience range, independent of marks. / 善良本能的普通范围，不计额外标记。 */
    public static boolean withinConscienceInstinctRange(double distanceSquared) {
        return EffectiveInstinctService.withinConscienceInstinctRange(distanceSquared);
    }

    /**
     * Whether a kill of NoellesRoles' Jester by {@code killer}, whose role is {@code killerRole}, starts her moment
     * (her fake death), by this mod's rule rather than NoellesRoles' raw {@code Role.isInnocent()}: an original
     * innocent without the Impostor trait. The same rule the kill-time redirect inside NoellesRoles' listener applies
     * ({@code NoellesRolesJesterMomentMixin}), for code outside the trait feature that replays that listener (the pool's
     * Iron Man / whiskey rule). A null killer counts as holding no trait.
     * NoellesRoles 小丑被身份为 {@code killerRole} 的 {@code killer} 击杀时是否开启她的时刻（假死），按本模组的规则而非 NoellesRoles
     * 原始的 {@code Role.isInnocent()}：没有内鬼词条的原始好人。与 NoellesRoles 监听内击杀时的重定向
     * （{@code NoellesRolesJesterMomentMixin}）使用同一规则，供特质功能之外复现该监听的代码使用（血量池上的铁人 / 威士忌规则）。
     * 击杀者为空时视为没有任何词条。
     */
    public static boolean triggersJesterMoment(Role killerRole, @Nullable PlayerEntity killer) {
        return EffectiveConsequenceService.shouldTriggerJesterMoment(killerRole,
                killer == null ? Set.of() : TraitPlayerComponent.KEY.get(killer).getActiveTraitIds());
    }

    /**
     * Active escape is a timed state, not a query for ownership of the hidden trait.
     * 脱险是已触发的限时状态，不暴露隐藏词条的持有情况。
     */
    public static boolean isLastEscapeActive(PlayerEntity player) {
        return player != null && LastEscapeService.isActive(player);
    }

    /**
     * The crowbar cooldown {@code player} takes after a successful use whose base is {@code baseTicks}: two minutes
     * for a killer by original role with Conscience, {@code baseTicks} for everyone else. Both sides.
     * {@code player} 成功使用撬棍后的冷却，基础值为 {@code baseTicks}：原始职业为杀手且带善良的玩家为两分钟，其他人为
     * {@code baseTicks}。两端均可调用。
     */
    public static int crowbarCooldownTicks(PlayerEntity player, int baseTicks) {
        return ConscienceCrowbarService.crowbarCooldownTicks(player, baseTicks);
    }

    /** Server: grant the protected escape window without triggering or spending the trait.
     *  服务端：只给予脱险保护期，不触发或消耗绝处逢生词条。 */
    public static void grantEscapeWindow(ServerPlayerEntity player, int ticks) {
        LastEscapeService.grantWindow(player, ticks);
    }

    public static boolean isKillerInteractionBlocked(PlayerEntity player) {
        return isLastEscapeActive(player);
    }

    public static boolean hasLastEscapeGrayscale(PlayerEntity player) {
        return player != null && LastEscapeService.hasGrayscale(player);
    }

    public static float getLastEscapeDesaturation(PlayerEntity player) {
        return hasLastEscapeGrayscale(player) ? 0.5f : 0.0f;
    }

    /**
     * Whether the player is drawn with the baby proportions of the Childish trait (a bigger head on a shorter body,
     * filling the scaled-down box). Read from the synced scale modifier, so both sides and every viewer agree. Only
     * the shape is answered; who owns the hidden trait is not a question this is meant for.
     * 玩家是否按幼稚词条的幼体比例绘制（更大的头、更短的身体，填满缩小后的碰撞箱）。读取已同步的体型修饰符，因此两端与
     * 所有观察者的结论一致。这里只回答体型，不用于查询隐藏词条的持有情况。
     */
    public static boolean hasChildishBody(PlayerEntity player) {
        return player != null && GlobalTraitService.hasChildishScale(player);
    }

    /**
     * Whether the player is drawn as a pig with its own head (the Pig trait) instead of the player model. Both sides.
     * 玩家是否被绘制为带自己头颅的猪（猪词条），而非玩家模型。两端通用。
     */
    public static boolean hasPigBody(PlayerEntity player) {
        return PigTraitService.isPig(player);
    }

    /**
     * Forced melee lock is independent of ordinary weapon ability/attack cooldowns.
     * 强制近战禁用独立于武器普通技能和攻击蓄力冷却。
     */
    public static int getForcedMeleeCooldownTicks(PlayerEntity player, ItemStack weapon) {
        return player == null || weapon == null || weapon.isEmpty()
                ? 0 : ForcedMeleeCooldownService.remainingTicks(player, weapon);
    }

    /** Also blocks attacks that ignore vanilla item cooldowns. / 同时拦截不检查原版物品冷却的攻击。 */
    public static void imposeWeaponLock(ServerPlayerEntity player, Item weapon, int ticks) {
        ForcedMeleeCooldownService.impose(player, weapon, ticks);
    }

    /** Read inside the attack, before the player can switch weapons. / 在攻击作用域内读取，不能等到玩家切换武器后。 */
    public static @Nullable Item attackWeaponHint(ServerPlayerEntity attacker, ServerPlayerEntity victim,
                                                DeathCause cause) {
        return dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionFakeKillCooldowns
                .weaponHint(attacker, victim, cause);
    }

    /** New action gate, not a kill-source filter: emitted projectiles and marks keep resolving. True while killer
     * interactions are blocked (Last Escape), the weapon is under a forced melee cooldown, or a block registered with
     * {@link #registerWeaponActionBlock} answers for this player and stack. Null-safe, both sides.
     * 仅拦截新动作，不过滤击杀来源；已发出的投射物与标记继续结算。杀手交互被禁用（脱险）、该武器处于强制近战冷却，或经
     * {@link #registerWeaponActionBlock} 登记的封锁对该玩家与物品堆作答时为 true。支持空值，两端均可调用。 */
    public static boolean blocksWeaponAction(PlayerEntity player, ItemStack weapon) {
        return isKillerInteractionBlocked(player) || getForcedMeleeCooldownTicks(player, weapon) > 0
                || blocksWeaponActionByRule(player, weapon);
    }

    /**
     * Registers a block every weapon action obeys while it answers true for the acting player and the stack acted with
     * (the Decree Mage's 禁止使用枪械 / 禁止使用刀具 / 禁止使用物品). {@link #blocksWeaponAction} asks it on both sides,
     * for every weapon path of the mod and often every tick, so the predicate must be cheap, free of side effects, and
     * read synced state and the stack only; the stack is never null (an absent one arrives as
     * {@link ItemStack#EMPTY}). {@code refused} runs on the server when a receiver that asks
     * {@link #refusesWeaponActionByRule} turns an action down for this rule (its notice to the player); it may be
     * rate-limited by the rule itself. Call once at start-up.
     * 登记一条所有武器动作都服从的封锁：对行动玩家与其所用物品堆返回 true 期间生效（律令法师的“禁止使用枪械 / 刀具 / 物品”）。
     * {@link #blocksWeaponAction} 在两端、为本模组的每条武器路径询问它，且常常每刻询问，因此谓词必须廉价、无副作用，并且只读取
     * 已同步的状态与该物品堆；物品堆不为 null（没有时传入 {@link ItemStack#EMPTY}）。当经
     * {@link #refusesWeaponActionByRule} 询问的接收器因本规则拒绝一次动作时，{@code refused} 在服务端执行（对玩家的提示），
     * 规则可自行限频。在启动时调用一次。
     */
    public static void registerWeaponActionBlock(java.util.function.BiPredicate<PlayerEntity, ItemStack> block,
                                                 java.util.function.Consumer<ServerPlayerEntity> refused) {
        WEAPON_ACTION_BLOCKS.add(new WeaponActionBlock(java.util.Objects.requireNonNull(block, "block"),
                java.util.Objects.requireNonNull(refused, "refused")));
    }

    /** {@link #registerWeaponActionBlock(java.util.function.BiPredicate, java.util.function.Consumer)} without a
     * notice. / 不带提示的登记。 */
    public static void registerWeaponActionBlock(java.util.function.BiPredicate<PlayerEntity, ItemStack> block) {
        registerWeaponActionBlock(block, player -> { });
    }

    /**
     * Only the registered blocks of {@link #registerWeaponActionBlock}, without Last Escape and the forced melee
     * cooldown. Both sides, no side effect. / 只看 {@link #registerWeaponActionBlock} 登记的封锁，不含脱险与强制近战冷却。
     * 两端通用，无副作用。
     */
    public static boolean blocksWeaponActionByRule(PlayerEntity player, ItemStack weapon) {
        if (player == null || WEAPON_ACTION_BLOCKS.isEmpty()) {
            return false;
        }
        ItemStack stack = weapon == null ? ItemStack.EMPTY : weapon;
        for (WeaponActionBlock rule : WEAPON_ACTION_BLOCKS) {
            if (rule.block().test(player, stack)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Server only, for the receiver of a weapon packet (Wathe's gun and knife, NoellesRoles' Demon Hunter shot, this
     * mod's own shots and stabs): {@link #blocksWeaponActionByRule}, and the blocking rule tells the player. Call it
     * where the action is turned down, never to poll.
     * 仅服务端，供武器数据包的接收器使用（Wathe 的枪与刀、NoellesRoles 的猎魔人射击、本模组自己的射击与刺击）：即
     * {@link #blocksWeaponActionByRule}，并由拦下它的规则提示玩家。只在拒绝动作之处调用，不要用于轮询。
     */
    public static boolean refusesWeaponActionByRule(ServerPlayerEntity player, ItemStack weapon) {
        if (player == null || WEAPON_ACTION_BLOCKS.isEmpty()) {
            return false;
        }
        ItemStack stack = weapon == null ? ItemStack.EMPTY : weapon;
        for (WeaponActionBlock rule : WEAPON_ACTION_BLOCKS) {
            if (rule.block().test(player, stack)) {
                rule.refused().accept(player);
                return true;
            }
        }
        return false;
    }

    private record WeaponActionBlock(java.util.function.BiPredicate<PlayerEntity, ItemStack> block,
                                     java.util.function.Consumer<ServerPlayerEntity> refused) {
    }

    private static final List<WeaponActionBlock> WEAPON_ACTION_BLOCKS =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /**
     * Call after normal target validation but before an immediate melee action spends resources.
     * 在普通目标校验之后、即时近战行动消耗资源之前调用；抵挡会产生一次反制效果。
     */
    public static boolean shouldCancelMeleeAttack(
            ServerPlayerEntity attacker,
            ServerPlayerEntity victim,
            ItemStack weapon
    ) {
        return attacker != null && victim != null && weapon != null
                && CloseQuartersService.shouldCancelMeleeAttack(attacker, victim, weapon);
    }

    /**
     * The whole trait gate of a melee weapon that settles its own hit: the attack is refused while the attacker's
     * weapon action is blocked ({@link #blocksWeaponAction}, asked first so that a blocked attacker never spends the
     * victim's counter), otherwise when {@link #shouldCancelMeleeAttack} cancels it. Call only after normal role,
     * range, target permission and charge checks, before any costs. False when an argument is null.
     * 自行结算命中的近战武器所需的完整词条判定：攻击者的武器动作被禁用时拒绝（{@link #blocksWeaponAction}，先行检查，
     * 因此被禁用的攻击者不会消耗受害者的反制），否则在 {@link #shouldCancelMeleeAttack} 取消时拒绝。
     * 仅在职业、距离、目标权限及次数校验后、消耗前调用；反制由服务端词条功能结算。任一参数为空时返回 false。
     */
    public static boolean blocksOrCancelsMeleeAttack(
            ServerPlayerEntity attacker,
            ServerPlayerEntity victim,
            ItemStack weapon
    ) {
        return attacker != null && victim != null && weapon != null
                && (blocksWeaponAction(attacker, weapon) || shouldCancelMeleeAttack(attacker, victim, weapon));
    }

    /**
     * Re-sends the player's trait component using the current Wathe life-state permissions.
     * 按当前 Wathe 存活状态权限重新同步玩家词条组件。
     *
     * <p>This is a small compatibility seam for external debug tools that modify Wathe's
     * {@code deadPlayers} marker without running the normal death event. It does not alter
     * any trait state; it only makes the new visibility decision reach the client immediately.</p>
     */
    public static void syncTraitVisibility(ServerPlayerEntity player) {
        if (player != null && !player.getWorld().isClient()) {
            TraitPlayerComponent.KEY.sync(player);
        }
    }

    /**
     * Creates the spectator-visible death trait snapshot used by the debug life-state command.
     * 创建调试存活状态命令所需的旁观者可见死亡词条快照。
     *
     * <p>This does not kill the player, clear traits, spawn a body, or trigger any death event.
     * It only mirrors the snapshot step that normally happens in the traits' real-death hook,
     * so the existing RoleNameRenderer path has data to display immediately.</p>
     */
    public static void snapshotDeathTraitsForDebug(ServerPlayerEntity player) {
        if (player == null || player.getWorld().isClient()) {
            return;
        }
        TraitWorldComponent traitWorld = TraitWorldComponent.KEY.get(player.getWorld());
        Collection<Identifier> traits = TraitPlayerComponent.KEY.get(player).getActiveTraitIds();
        if (traits.isEmpty()) {
            // 如果组件同步/生命周期正好处于切换窗口，回退到本局分配时保存的权威快照。
            traits = traitWorld.getRoundTraitSnapshot(player.getUuid());
        }
        traitWorld.snapshotDeathTraits(player.getUuid(), traits);

        /*
         * CCA 的实体组件 sync(player) 只覆盖目标本人和实体追踪者；多人调试时，远处
         * 玩家可能因此收不到第一次状态转换。死亡快照属于世界组件，这里显式对同世界
         * 在线玩家重发一次，确保创造/旁观查看者都立即拿到同一份快照。
         */
        if (player.getServer() != null) {
            for (ServerPlayerEntity recipient : player.getServer().getPlayerManager().getPlayerList()) {
                if (recipient.getServerWorld() == player.getServerWorld()) {
                    // World 和 ServerPlayerEntity 由 CCA Mixin 在运行时实现 ComponentProvider。
                    TraitWorldComponent.KEY.syncWith(recipient, (ComponentProvider) player.getWorld());
                    TraitPlayerComponent.KEY.syncWith(recipient, (ComponentProvider) player);
                }
            }
        }
    }

    /**
     * Returns an immutable snapshot of the player's active trait ids.
     * 返回玩家当前生效天赋 id 的不可变快照。
     */
    public static Collection<Identifier> getActiveTraitIds(PlayerEntity player) {
        return player == null
                ? List.of()
                : TraitPlayerComponent.KEY.get(player).getActiveTraitIds();
    }

    /**
     * Immutable set of the player's active trait ids, as strings, limited to the traits this side's
     * {@link TraitRegistry} knows (an id from a newer server is skipped). A client is only sent a player's own
     * traits, so for the local player this is what the guide book and the achievement tracker may show. Cheap enough
     * for a per-tick poll: it reads the player's few active ids instead of asking about every registered trait.
     * 玩家生效天赋 id（字符串形式）的不可变集合，仅包含本端 {@link TraitRegistry} 认识的天赋（来自更新服务端的 id 会被跳过）。
     * 客户端只会收到玩家本人的天赋，因此对本地玩家而言，这正是指南与成就追踪可以展示的内容。开销足够小，可每 tick 轮询：
     * 直接读取玩家仅有的几个生效天赋，而不是逐个询问全部已注册天赋。
     */
    public static Set<String> getRegisteredActiveTraitIdStrings(PlayerEntity player) {
        if (player == null) {
            return Set.of();
        }
        Set<String> activeIds = new LinkedHashSet<>();
        for (Identifier id : getActiveTraitIds(player)) {
            if (TraitRegistry.contains(id)) {
                activeIds.add(id.toString());
            }
        }
        return Set.copyOf(activeIds);
    }

    /**
     * Returns an immutable snapshot of the trait ids revealed to their owner.
     * 返回已向持有者揭示的天赋 id 不可变快照。
     */
    public static Collection<Identifier> getRevealedTraitIds(PlayerEntity player) {
        return player == null
                ? List.of()
                : TraitPlayerComponent.KEY.get(player).getRevealedTraitIds();
    }

    /**
     * Applies the killer charisma discount to a shop entry when the player truly owns that trait.
     * 仅当玩家真实拥有杀手词条【魅力】时，对商店条目套用一次折扣包装。
     *
     * <p>这个公共门面专门给天赋功能之外（含第三方附属模组）的 shop 构建阶段使用，避免调用方直接依赖
     * 天赋包里的实现细节。</p>
     */
    public static @Nullable ShopEntry discountShopEntryForCharisma(
            PlayerEntity player,
            @Nullable ShopEntry entry
    ) {
        if (entry == null) {
            return null;
        }
        return KillerTraitService.applyCharismaDiscount(player, entry);
    }

    /**
     * Restores an exact runtime trait snapshot without exposing component internals downstream.
     * 恢复精确的运行时天赋快照，避免下游直接依赖组件内部实现。
     */
    public static void restoreActiveTraitsForRuntime(
            ServerPlayerEntity player,
            Collection<Identifier> activeTraitIds,
            Collection<Identifier> revealedTraitIds
    ) {
        if (player == null || activeTraitIds == null || revealedTraitIds == null) {
            return;
        }
        TraitPlayerComponent.KEY.get(player).restoreActiveTraitsForRuntime(
                List.copyOf(activeTraitIds),
                List.copyOf(revealedTraitIds),
                TraitAssignmentReason.INTERNAL
        );
    }

    /**
     * Server only: adds one registered trait to the player's current loadout mid-round, keeping every other active
     * trait, and runs its {@code onAssigned} hook (reason INTERNAL). It bypasses role eligibility and the slot cap on
     * purpose: the caller owns the rule that hands the trait over (the Cat Necromancer passes her Conscience to the
     * Cat Killers she raises). Nothing happens for a null player, an unknown id or a trait already held.
     * 仅服务端：在局中把一个已注册的词条加入玩家当前的词条组，保留其他全部生效词条，并运行其 {@code onAssigned}（原因 INTERNAL）。
     * 有意绕过身份资格与槽位上限：交出该词条的规则由调用方负责（猫娘召唤师把自己的善良传给她复活的猫娘杀手）。玩家为空、id 未注册或
     * 已持有该词条时不做任何事。
     */
    /**
     * Whether the world's trait settings have {@code traitId} switched on (the switch round-start role-required traits
     * obey). / 世界词条设置中 {@code traitId} 是否开启（开局职业必带词条遵循的开关）。
     */
    public static boolean isTraitEnabled(World world, Identifier traitId) {
        return TraitWorldComponent.KEY.get(world).isTraitEnabled(traitId);
    }

    public static void grantActiveTraitForRuntime(ServerPlayerEntity player, Identifier traitId) {
        if (player == null || traitId == null || TraitRegistry.get(traitId) == null) {
            return;
        }
        TraitPlayerComponent traits = TraitPlayerComponent.KEY.get(player);
        if (traits.hasActiveTrait(traitId)) {
            return;
        }
        LinkedHashSet<Identifier> loadout = new LinkedHashSet<>(traits.getActiveTraitIds());
        loadout.add(traitId);
        traits.replaceActiveTraitsForRuntime(loadout, TraitAssignmentReason.INTERNAL);
        // Round-end winners read this snapshot once the player has left.
        // 玩家离线后，回合结算读取此快照。
        TraitWorldComponent.KEY.get(player.getWorld()).snapshotRoundTraits(player.getUuid(), traits.getActiveTraitIds());
    }

    /**
     * Server only, for a player who begins a new life as another role: the trait snapshots of the life that ended no
     * longer stand for this player, only what they hold now. Without it {@link #getRoundEndTraitIds} falls back to them for a risen player who
     * holds no trait, and a former Conscience or Impostor holder is settled on the old life's side.
     * 仅服务端，供以另一身份开始新生命的玩家使用：已结束的那条命的词条快照不再代表该玩家，只算其现在持有的词条。否则对没有词条的复活者，
     * {@link #getRoundEndTraitIds} 会回退到这些快照，生前带善良或内鬼的人就会按上一条命的阵营结算。
     */
    public static void forgetFormerLifeTraits(ServerPlayerEntity player) {
        TraitWorldComponent traitWorld = TraitWorldComponent.KEY.get(player.getWorld());
        traitWorld.snapshotRoundTraits(player.getUuid(), TraitPlayerComponent.KEY.get(player).getActiveTraitIds());
        traitWorld.snapshotDeathTraits(player.getUuid(), List.of());
    }

    /**
     * Server only; call after a mid-round role change, once the player's new balance is written. Built for the former
     * Grand Witch recruitment (removed 2026-10-05); kept as a public role-change seam.
     * Removes every active trait the current role could not have rolled at round start (no slot cap; unique-trait
     * memory kept), then draws one replacement per removed trait, hidden ones included, from that role's pool, never
     * Pig, Childish or a removed trait; a free trait (Well Supplied) earns no draw. If the player then holds Well
     * Supplied, kept from any former role or drawn, the current balance is multiplied again like starting money.
     * Calls {@code visitor} once, only when something was removed, with the owner-visible removed names and the visible
     * drawn names, each in order; hidden traits are left out. Nothing happens outside a running game, for a null
     * visitor, for a dead, role-less or active-Wraith player, during a pending Last Stand or Depression fake death, or
     * while Depression psycho is active.
     * 仅服务端；在局中换身份、写入新余额后调用。原为大魔女招募（已于 2026-10-05 移除）而建，作为公共换身份
     * 接口保留。移除当前身份在开局时无法获得的全部生效天赋（不设槽位上限，
     * 保留每局唯一记录），再按移除数量（隐藏天赋同样计入）从该身份候选池中逐个补抽，不会抽到猪、幼稚或被移除的天赋；
     * 免费天赋（物资充沛）不补抽。之后若玩家持有物资充沛（从任何原身份保留或补抽到），当前余额会按起始金币再加成一次。仅在有天赋被移除时调用 {@code visitor} 一次，依次传入本人可见的被移除
     * 天赋名称与可见的补抽天赋名称；隐藏天赋不列出。对局未运行、visitor 为空、玩家已死亡、无身份、为激活冤魂、处于
     * 背水一战/抑郁假死待决或抑郁疯魔中时不做任何事。
     */
    public static void replaceTraitsIneligibleForCurrentRole(
            ServerPlayerEntity player,
            BiConsumer<List<Text>, List<Text>> visitor
    ) {
        replaceTraitsIneligibleForCurrentRole(player, Set.of(), visitor);
    }

    /**
     * As {@link #replaceTraitsIneligibleForCurrentRole(ServerPlayerEntity, BiConsumer)}, and the replacement draws never
     * give a trait of {@code neverDrawn}; one the player already holds and may keep stays.
     * 同 {@link #replaceTraitsIneligibleForCurrentRole(ServerPlayerEntity, BiConsumer)}，且补抽绝不会给出 {@code neverDrawn}
     * 中的天赋；玩家原本持有且可以保留的不受影响。
     */
    public static void replaceTraitsIneligibleForCurrentRole(
            ServerPlayerEntity player,
            Set<Identifier> neverDrawn,
            BiConsumer<List<Text>, List<Text>> visitor
    ) {
        // An active Wraith's trait snapshot belongs to the Wraith API. / 激活冤魂的天赋快照归冤魂 API 管理。
        if (visitor != null && !isWraithActive(player)) {
            TraitRoleChangeRevalidation.replaceTraitsIneligibleForCurrentRole(player, neverDrawn, visitor);
        }
    }

    /**
     * Server-authoritative: whether the player is in a Depression psycho (the trait's own psycho, not plain Wathe psycho),
     * whose stash holds their real inventory. Built for the former Grand Witch recruitment (removed
     * 2026-10-05), which refused such targets (owner decision 2026-10-04); kept as a public role-change seam. Null-safe;
     * always false on a remote client.
     * 服务端权威：玩家是否处于抑郁疯魔（该天赋自身的疯魔，而非普通 Wathe 疯魔），其暂存保存着真实物品。原为
     * 大魔女招募（已于 2026-10-05 移除）而建，该招募会拒绝此类目标（所有者 2026-10-04 决定）；作为公共换身份接口保留。
     * 支持空值；远端客户端始终返回 false。
     */
    public static boolean isDepressionPsychoActive(PlayerEntity player) {
        return player != null && DepressionTraitService.isPsychoActive(player);
    }

    /**
     * Server only: ends the Depression psycho of a living {@code player} the way a survivor leaves it (the stashed
     * inventory, the earlier Speed, stamina and mood come back, Wathe's psycho stops), for a role form that takes the
     * psycho over (the Barbarian's berserk form, 2026-12-09). False, and nothing changes, when none is running.
     * 仅服务端：按幸存者退出的方式结束存活 {@code player} 的抑郁疯魔（暂存的背包、先前的速度、体力与理智都恢复，Wathe 的疯魔停止），
     * 供接管疯魔的职业形态使用（野人的魔了形态，2026-12-09）。没有抑郁疯魔在进行时返回 false，且不做任何改动。
     */
    public static boolean endDepressionPsycho(ServerPlayerEntity player) {
        return player != null && DepressionTraitService.endPsychoForLastEscape(player);
    }

    /**
     * Captures Wraith-preserved trait state as an opaque, ordered NBT payload for the Wraith role.
     * 将冤魂保留的天赋状态保存为供冤魂职业使用的不透明有序 NBT 载荷。
     */
    public static NbtCompound captureWraithTraitSnapshot(PlayerEntity player) {
        NbtCompound snapshot = new NbtCompound();
        if (player == null) {
            return snapshot;
        }
        TraitPlayerComponent component = TraitPlayerComponent.KEY.get(player);
        return captureWraithTraitSnapshot(component.getActiveTraitIds(), component.getRevealedTraitIds());
    }

    /**
     * Restores the opaque Wraith trait snapshot and appends owner-visible Cautious beyond normal slots.
     * 恢复不透明冤魂天赋快照，并在普通槽位上限之外追加本人可见的小心翼翼。
     */
    public static void restoreWraithTraitSnapshot(PlayerEntity player, NbtCompound snapshot) {
        if (player == null || snapshot == null) {
            return;
        }
        TraitPlayerComponent component = TraitPlayerComponent.KEY.get(player);
        restoreWraithTraitSnapshot(
                snapshot,
                (active, revealed) -> component.restoreActiveTraitsForRuntime(
                        active,
                        revealed,
                        TraitAssignmentReason.INTERNAL
                )
        );
    }

    /**
     * Returns whether Last Stand currently owns a pending death transition for the player.
     * 返回背水一战当前是否持有该玩家的待决死亡转换。
     */
    public static boolean isLastStandPending(PlayerEntity player) {
        return player != null
                && (LastStandService.isPending(player)
                || TraitPlayerComponent.KEY.get(player).isLastStandPending());
    }

    /**
     * Returns whether Last Stand approved the current death or already owns its pending transition.
     * 返回背水一战是否已批准当前死亡拦截，或已经持有其待决转换。
     */
    public static boolean isLastStandDeathIntercepted(PlayerEntity player) {
        return player != null && LastStandService.isDeathIntercepted(player);
    }

    /**
     * The id Stands Firm is registered under as an immunity ({@code attack.api.Protections}), so a weapon can tell a
     * blow Stands Firm voided from one another immunity voided ({@code BodyHit.Builder#whenVoidedBy}).
     * 立场坚定作为免疫注册时的 id（{@code attack.api.Protections}），使武器能区分被立场坚定判为无效的一击与被其他免疫判为无效的一击
     * （{@code BodyHit.Builder#whenVoidedBy}）。
     */
    public static Identifier standsFirmProtection() {
        return StandsFirmService.PROTECTION;
    }

    /**
     * Clears Wraith-preserved traits with the lifecycle reason that downstream role ownership selects.
     * 使用下游身份所有者选择的生命周期原因清除冤魂保留天赋。
     */
    public static void clearWraithTraits(PlayerEntity player, boolean gameEnd) {
        if (player == null) {
            return;
        }
        clearWraithTraits(gameEnd, TraitPlayerComponent.KEY.get(player)::clearActiveTraits);
    }

    /**
     * Delegates Wraith activity to the Wraith role's own query ({@code SparkRoleApi.isWraithActive}).
     * 将冤魂活动状态委托给冤魂职业自身的查询（{@code SparkRoleApi.isWraithActive}）。
     */
    public static boolean isWraithActive(PlayerEntity player) {
        return SparkRoleApi.isWraithActive(player);
    }

    /** Run before restoring Wathe's inventory and psycho timer. / 在恢复 Wathe 背包与疯魔计时前执行。 */
    public static Consumer<ServerPlayerEntity> captureDepression(ServerPlayerEntity player) {
        return DepressionTraitService.captureForRewind(player);
    }

    /** Per-player Last Stand data outside the normal component snapshot. / 玩家组件快照以外的背水状态。 */
    @FunctionalInterface
    public interface LastStandSnapshot {
        void restore(ServerPlayerEntity player);
    }

    public static LastStandSnapshot captureLastStand(ServerPlayerEntity player) {
        return LastStandService.captureForRewind(player);
    }

    /** Runs after a successful return, before any subsequent conversion. / 复活成功后、可能的身份转换前触发。 */
    public static void registerLastStandRevival(Consumer<ServerPlayerEntity> listener) {
        LastStandService.registerRevivalListener(listener);
    }

    /** End only the Final Moment opened in the discarded interval. / 只撤销回溯期间新开启的终局时刻。 */
    public static void rewindFinalMoment(ServerWorld world) {
        LastStandFinalMomentService.rewind(world);
    }

    /**
     * Returns whether Last Stand has already triggered for the player this round.
     * 返回该玩家的背水一战是否已经在本局触发。
     */
    public static boolean hasLastStandTriggeredThisRound(ServerWorld world, UUID playerUuid) {
        return world != null
                && playerUuid != null
                && LastStandService.hasTriggeredThisRound(world, playerUuid);
    }

    /**
     * Returns the ordered trait ids the player ended the round with, including traits hidden from their owner:
     * online active traits, else the latest death snapshot, else the assignment-time round snapshot.
     * Server-only; meaningful until Wathe's finalize resets players (e.g. inside its replay generation). Never null.
     * Also right for a victim inside Wathe's {@code KillPlayer.AFTER}, on either side of the trait feature's own AFTER
     * listener (which snapshots, then wipes, the victim's traits).
     * 返回玩家本局结束时持有的有序词条 id（包含对本人隐藏的词条）：在线时取当前词条，否则取最近死亡快照，再否则取分配时快照。
     * 仅限服务端；在 Wathe 结算重置玩家之前（如回放生成期间）有效。永不返回 null。在 Wathe 的 {@code KillPlayer.AFTER}
     * 中查询受害者同样正确，无论调用发生在词条功能自己的 AFTER 监听器（先快照、再清空受害者词条）之前还是之后。
     */
    public static List<Identifier> getRoundEndTraitIds(ServerWorld world, UUID playerUuid) {
        if (world == null || playerUuid == null) {
            return List.of();
        }
        return List.copyOf(RoundEndTraitResolver.resolve(world, TraitWorldComponent.KEY.get(world), playerUuid));
    }

    /**
     * Returns whether the world is currently in Last Stand's final moment. The flag is synced with the world, so
     * clients can ask too.
     * 返回当前世界是否处于背水一战的终局时刻。该标记随世界同步，客户端同样可用。
     */
    public static boolean isFinalMomentActive(World world) {
        return world != null
                && TraitWorldComponent.KEY.get(world).isFinalMomentActive();
    }

    /**
     * Returns whether this player is one of the Loose Ends the running final moment made (never true outside one).
     * Both sides. A feature whose own win or clock rule must give way to the final moment asks this.
     * 返回该玩家是否为进行中的终局时刻所产生的亡命徒之一（终局时刻之外永远为 false）。双端可用。自身的胜利或倒计时规则必须给终局
     * 时刻让路的功能询问这里。
     */
    public static boolean isFinalMomentLooseEnd(PlayerEntity player) {
        return LastStandFinalMomentService.isFinalMomentLooseEnd(player);
    }

    /**
     * Returns whether this attacker's hit just turned into a non-final kill (e.g. a Depression fake death):
     * the victim survives, and the weapon should keep only {@link #getNonFinalKillCooldownTicks(int)}.
     * 返回该攻击者的这一击是否刚刚成为非最终击杀（如抑郁假死）：受害者未死亡，武器只保留
     * {@link #getNonFinalKillCooldownTicks(int)} 的冷却。
     */
    public static boolean isNonFinalKillPending(ServerPlayerEntity victim, ServerPlayerEntity attacker) {
        return victim != null && attacker != null && DepressionTraitService.isPendingFrom(victim, attacker);
    }

    /**
     * Weapon cooldown to keep after a non-final kill: 20% of the original, rounded up.
     * The trait already applies it to item cooldowns; weapons with their own cooldown state use this value.
     * Never negative and never longer than the original (0 for a non-positive original).
     * 非最终击杀后武器应保留的冷却：原冷却的 20%，向上取整。物品冷却已由该天赋处理，
     * 自带冷却状态的武器使用此值。不会为负，也不会超过原冷却（原冷却不为正时为 0）。
     */
    public static int getNonFinalKillCooldownTicks(int originalTicks) {
        return dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionFakeKillCooldowns.discountedTicks(originalTicks);
    }

    /**
     * Runs a kill that happens away from the attacker's hands (e.g. a push that later makes the victim fall),
     * naming the weapon item that keeps the non-final-kill cooldown if the kill turns out non-final.
     * The kill always runs exactly once, inside the weapon-hint scope (a null weapon runs it without a hint), and
     * whatever it throws surfaces unchanged.
     * 执行不在攻击者手中发生的击杀（如推人后受害者坠车），并指明若成为非最终击杀时应缩短冷却的武器物品。
     * 击杀恰好执行一次：在武器提示作用域内执行（武器为空时不带提示直接执行），击杀抛出的异常原样抛出。
     */
    public static void runWithNonFinalKillWeapon(net.minecraft.item.Item weapon, Runnable kill) {
        if (weapon == null) {
            kill.run();
            return;
        }
        dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionFakeKillCooldowns.withWeaponHint(weapon, kill);
    }

    /**
     * Runs {@code kill} while naming the weapon {@code actor} kills {@code victim} with, for
     * {@link #halveKillWeaponCooldown} only: unlike {@link #runWithNonFinalKillWeapon} it never changes which weapon a
     * Depression fake death discounts. The kill runs exactly once and whatever it throws surfaces unchanged.
     * 在指明 {@code actor} 击杀 {@code victim} 所用武器的作用域内执行击杀，仅供 {@link #halveKillWeaponCooldown} 使用：与
     * {@link #runWithNonFinalKillWeapon} 不同，它绝不改变抑郁假死所缩短的武器。击杀恰好执行一次，异常原样抛出。
     */
    public static void runWithKillWeapon(net.minecraft.item.Item weapon, ServerPlayerEntity actor,
                                         ServerPlayerEntity victim, Runnable kill) {
        dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionFakeKillCooldowns
                .withThreatWeaponHint(weapon, actor, victim, kill);
    }

    /**
     * Halves the remaining cooldown of the weapon {@code attacker} has just killed {@code victim} with (once per such
     * kill, rounded up). The weapon is found the way a Depression fake kill finds it (a named weapon, the held item the
     * attack wrote a cooldown to, or the death reason's delayed weapon), and the halving is applied when the attack
     * settles, together with any pending fake-kill discount. {@code poisonedByNeedle} must be read before the death
     * consumed the poison source ({@link #isNeedlePoisonKill}).
     * 将 {@code attacker} 刚击杀 {@code victim} 所用武器的剩余冷却减半（每次击杀一次，向上取整）。武器的认定方式与抑郁假死
     * 相同（指明的武器、攻击写入冷却的手持物品，或按死亡原因确定的延迟武器），减半在攻击结算时与待处理的假死缩短一同生效。
     * {@code poisonedByNeedle} 必须在死亡消费毒源之前读取（{@link #isNeedlePoisonKill}）。
     */
    public static void halveKillWeaponCooldown(ServerPlayerEntity attacker, ServerPlayerEntity victim,
                                               Identifier deathReason, boolean poisonedByNeedle) {
        dev.caecorthus.sparkdlc.trait.civilian.depression.DepressionFakeKillCooldowns
                .onThreatKilled(attacker, victim, deathReason, poisonedByNeedle);
    }

    /**
     * Whether a poison death of {@code victim} comes from the NoellesRoles needle; read it before the death decision
     * consumes the poison source.
     * {@code victim} 的中毒死亡是否来自 NoellesRoles 毒针；须在死亡判定消费毒源之前读取。
     */
    public static boolean isNeedlePoisonKill(UUID victim, Identifier deathReason) {
        return dev.doctor4t.wathe.game.GameConstants.DeathReasons.POISON.equals(deathReason)
                && org.agmas.noellesroles.Noellesroles.POISON_SOURCE_NEEDLE.equals(
                dev.caecorthus.sparkdlc.trait.effective.death.EffectiveDeathConsequenceRules.peekPoisonSource(victim));
    }

    /**
     * Returns whether the entity is an exact fake-death body owned by the traits' runtime state.
     * 返回该实体是否为天赋运行时状态精确记录的假死尸体。
     */
    public static boolean isFakeDeathBody(Entity entity) {
        return entity instanceof PlayerBodyEntity body
                && (LastStandService.isFakeDeathBody(body) || DepressionTraitService.isFakeDeathBody(body));
    }

    /**
     * Returns whether a trait currently prevents this viewer from highlighting the target by instinct.
     * 返回天赋当前是否阻止该观察者通过本能透视高亮目标。
     */
    public static boolean isInstinctHidden(PlayerEntity viewer, PlayerEntity target) {
        if (viewer == null || target == null) {
            return false;
        }

        TraitPlayerComponent targetTraits = TraitPlayerComponent.KEY.get(target);
        boolean finalMomentActive = TraitWorldComponent.KEY.get(viewer.getWorld()).isFinalMomentActive();

        TraitPlayerComponent viewerTraits = TraitPlayerComponent.KEY.get(viewer);
        GameWorldComponent game = GameWorldComponent.KEY.maybeGet(viewer.getWorld()).orElse(null);
        boolean goingDarkSuppressed = false;
        if (game != null) {
            boolean viewerPlayingAndAlive = GameFunctions.isPlayerPlayingAndAlive(viewer);
            boolean viewerCanSeeSpectatorInformation = GameFunctions.isPlayerSpectatingOrCreative(viewer)
                    && !viewerPlayingAndAlive;
            goingDarkSuppressed = GoingDarkRules.shouldSuppressInstinct(
                    targetTraits.isGoingDarkInstinctHidden(),
                    viewerPlayingAndAlive,
                    viewerCanSeeSpectatorInformation,
                    finalMomentActive,
                    game.getRole(viewer),
                    viewerTraits.getActiveTraitIds()
            );
        }

        // Spirit projection leaves a defenseless body; downstream instinct sources must still outline it, so
        // projection is not an input here.
        // 灵魂出窍留下的肉身毫无防备，下游本能来源仍须为其描边，因此出窍状态不参与此处判断。
        return EffectiveInstinctService.shouldHideFromInstinct(
                finalMomentActive,
                targetTraits.isLastStandPending(),
                targetTraits.isKillerInstinctHidden(),
                goingDarkSuppressed
        );
    }

    /**
     * Server only. Swaps a beverage plate's native Wathe poison for Conscience blue poison. With native poison present,
     * clears it, adds a blue layer owned by {@code poisoner} unless one already exists (the old owner is kept), and
     * returns true. Returns false without changes when there is no native poison, on client worlds, for null
     * arguments, or when {@code pos} holds no plate.
     * 仅服务端。把餐盘上的 Wathe 原生毒换成善良蓝毒：存在原生毒时清除它，若尚无蓝毒层则添加归属
     * {@code poisoner} 的蓝毒层（已有蓝毒层保留原归属者），并返回 true。无原生毒、客户端世界、参数为空
     * 或该位置不是餐盘时不做修改并返回 false。
     */
    public static boolean convertPlatePoisonToBlue(World world, BlockPos pos, UUID poisoner) {
        return BluePoisonInteropService.convertPlatePoisonToBlue(world, pos, poisoner);
    }

    /**
     * Server only. Bed variant of {@link #convertPlatePoisonToBlue}: {@code pos} may be either bed half, and both the
     * native scorpion and the blue scorpion are read from and written to the bed head.
     * 仅服务端。{@link #convertPlatePoisonToBlue} 的床版本：{@code pos} 可以是床的任一半，原生蝎子与蓝蝎子
     * 都在床头读写。
     */
    public static boolean convertBedPoisonToBlue(World world, BlockPos pos, UUID poisoner) {
        return BluePoisonInteropService.convertBedPoisonToBlue(world, pos, poisoner);
    }

    /**
     * Stack variant of {@link #convertPlatePoisonToBlue}: removes Wathe's poisoner component and adds a blue marker
     * owned by {@code poisoner} unless one is already present. Returns false when the stack carries no native poison.
     * {@link #convertPlatePoisonToBlue} 的物品版本：移除 Wathe 投毒者组件，若尚无蓝毒标记则添加归属
     * {@code poisoner} 的标记。物品没有原生毒时返回 false。
     */
    public static boolean convertStackPoisonToBlue(ItemStack stack, UUID poisoner) {
        return BluePoisonInteropService.convertStackPoisonToBlue(stack, poisoner);
    }

    /**
     * Stamps (overwrites) a blue-poison marker owned by {@code poisoner}; eating the stack springs the blue trap.
     * No-op for null or empty stacks.
     * 写入（覆盖）归属 {@code poisoner} 的蓝毒标记；食用该物品会触发蓝毒陷阱。空值或空物品时不做任何事。
     */
    public static void markStackBluePoison(ItemStack stack, UUID poisoner) {
        BluePoisonInteropService.markStackBluePoison(stack, poisoner);
    }

    /**
     * Returns the blue-poison owner on the stack, or null when absent or malformed. Never throws.
     * 返回物品上的蓝毒归属者；没有标记或格式错误时返回 null，不会抛异常。
     */
    public static @Nullable UUID getStackBluePoisoner(ItemStack stack) {
        return BluePoisonInteropService.getStackBluePoisoner(stack);
    }

    /**
     * Server only. Springs a blue trap with Conscience Poisoner's alignment rules: effective civilians get a short
     * sanity-drain window, everyone else lethal blue poison. No-op unless the target is playing and alive.
     * 仅服务端。按善良毒师的阵营规则触发蓝毒陷阱：有效好人获得短暂扣理智窗口，其余玩家中致死蓝毒。
     * 目标不在局内或已死亡时不做任何事。
     */
    public static void applyBlueTrap(ServerPlayerEntity target, UUID poisoner) {
        BluePoisonInteropService.applyBlueTrap(target, poisoner);
    }

    /**
     * Server only. Extends the blue sanity-drain window to at least {@code ticks} (never shortens it).
     * No-op for {@code ticks <= 0} or targets that are not playing and alive.
     * 仅服务端。把蓝毒扣理智窗口延长到至少 {@code ticks}（不会缩短）。{@code ticks <= 0} 或目标不在局内存活时不做任何事。
     */
    public static void applyBlueSanityDrain(ServerPlayerEntity target, int ticks) {
        BluePoisonInteropService.applyBlueSanityDrain(target, ticks);
    }

    /**
     * Server-authoritative remaining blue sanity-drain ticks. The window is never synced, so this is 0 on clients
     * and for null players.
     * 服务端权威的蓝毒扣理智剩余 tick。该窗口不会同步，因此客户端与空玩家始终返回 0。
     */
    public static int getBlueSanityDrainTicks(PlayerEntity player) {
        return BluePoisonInteropService.getBlueSanityDrainTicks(player);
    }

    /**
     * Registers a server-thread predicate; while any registered predicate returns true for a player, the blue-poison
     * tick skips that player's blue sanity drain but still counts the window down (so the owner can apply its own
     * effect).
     * A throwing predicate counts as not exempt. Registering the same instance twice has no extra effect.
     * 注册服务端线程谓词：只要任一谓词对某玩家返回 true，蓝毒逻辑就跳过该玩家的蓝毒扣理智，但窗口照常倒计时
     * （便于注册方施加自己的效果）。抛异常的谓词视为不豁免；重复注册同一实例没有额外效果。
     */
    public static void registerBlueSanityDrainExemption(Predicate<ServerPlayerEntity> exemption) {
        BluePoisonInteropService.registerBlueSanityDrainExemption(exemption);
    }

    private static NbtCompound captureWraithTraitSnapshot(
            Collection<Identifier> active,
            Collection<Identifier> revealed
    ) {
        NbtCompound snapshot = new NbtCompound();
        snapshot.put("ActiveTraits", TraitIdCodec.toNbt(active));
        snapshot.put("RevealedTraits", TraitIdCodec.toNbt(revealed));
        return snapshot;
    }

    private static void restoreWraithTraitSnapshot(
            NbtCompound snapshot,
            BiConsumer<Collection<Identifier>, Collection<Identifier>> restore
    ) {
        LinkedHashSet<Identifier> active = readIdentifiers(snapshot, "ActiveTraits");
        active.add(CautiousTrait.ID);
        LinkedHashSet<Identifier> revealed = readIdentifiers(snapshot, "RevealedTraits");
        revealed.add(CautiousTrait.ID);
        restore.accept(active, revealed);
    }

    private static void clearWraithTraits(
            boolean gameEnd,
            Consumer<TraitRemovalReason> clear
    ) {
        clear.accept(gameEnd ? TraitRemovalReason.GAME_END : TraitRemovalReason.DEATH);
    }

    private static LinkedHashSet<Identifier> readIdentifiers(NbtCompound snapshot, String key) {
        LinkedHashSet<Identifier> identifiers = new LinkedHashSet<>();
        TraitIdCodec.fromNbt(snapshot.getList(key, NbtElement.STRING_TYPE), identifiers);
        return identifiers;
    }
}
