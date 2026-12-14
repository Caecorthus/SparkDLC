package dev.caecorthus.sparkdlc.role.killer.timestealer;

import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesSilenceBridge;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.function.BooleanSupplier;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Server-side Clock gates: whether the user may use the Clock now, and whether a candidate may be affected.
 * Participant, Last Escape and Vendetta semantics follow the Control Expert's targeting, kept role-owned so neither
 * role depends on the other.
 * 服务端时钟判定：使用者当前能否使用时钟，以及候选者能否被影响。参与者、最后逃脱与复仇者隔离的语义与控场专家一致，
 * 但由本职业自行持有，两个职业互不依赖。
 */
public final class TimeStealerTargeting {
    private TimeStealerTargeting() {
    }

    /**
     * Use gate (plan §2): the round is exactly ACTIVE (not merely running), the user is alive and not a spectator, the
     * authoritative {@code ClockReadyAt} tick of the user's own component has passed, the user is not silenced by
     * NoellesRoles or traits, and traits allow the weapon action. A failed NoellesRoles silence read adds no block.
     * The holder's role and faction are never read (owner 2026-12-01, "凡是单独作为物品永远不绑定角色"): whoever holds
     * the Clock uses it.
     * 使用判定（计划 §2）：对局恰为 ACTIVE（而非仅在进行中）；使用者存活且非旁观；使用者自身组件中权威的
     * {@code ClockReadyAt} tick 已到；未被 NoellesRoles 或词条沉默；词条允许该武器动作。读取 NoellesRoles 沉默状态失败时
     * 不附加限制。从不读取持有者的职业与阵营（所有者 2026-12-01，“凡是单独作为物品永远不绑定角色”）：谁持有时钟谁就能用。
     */
    public static boolean canUse(ServerPlayerEntity user, ItemStack clock) {
        return user != null && clock != null && isClockReady(user) && canUseWhenReady(user, clock);
    }

    /**
     * Target veto (plan N5); ineligible candidates are transparent to the ray. Never the user; only living,
     * non-spectator participants of any faction (owner decision 2026-10-05: the Clock ignores factions, so fellow
     * killers are no longer see-through); not under the Last Escape trait; Vendetta exact-pair isolation;
     * the faction core's structural veto for {@code sparkdlc:time_stolen}; and not already stolen (N7). Kill
     * protections are never evaluated here; they resolve at the curse's death.
     * 目标否决（计划 N5）；不合格者对射线透明。永不影响使用者本人；影响任何阵营的存活且非旁观参与者（所有者决定
     * 2026-10-05：时钟无视阵营，同阵营杀手不再被射线穿过）；不处于最后逃脱词条状态；遵守复仇者精确配对隔离；遵守
     * 阵营核心对 {@code sparkdlc:time_stolen} 的结构性否决；且目标当前未被窃（N7）。这里从不评估击杀保护，
     * 它们在诅咒致死时结算。
     */
    public static boolean canAffect(ServerPlayerEntity user, ServerPlayerEntity target) {
        if (user == null || target == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(user.getWorld());
        return affects(
                isSamePlayer(user, target),
                () -> isParticipant(target, game),
                () -> SparkTraitsApi.isLastEscapeActive(target),
                () -> vendettaAllows(user, target),
                () -> DirectSkillTargeting.canAffect(user, target, SparkDlcDeathReasons.TIME_STOLEN, game),
                () -> TimeTheftPlayerComponent.KEY.get(target).isStolen());
    }

    /**
     * Gift Watch use gate (owner decision 2026-10-05): the Clock's gates with its own {@code GiftReadyAt} cooldown.
     * Since the owner's 2026-12-01 rule the holder's role and faction are not read: the watch is granted to the Time
     * Stealer ({@link TimeStealerRules#holdsGiftWatch}), but whoever holds one uses it.
     * 赠时怀表使用判定（所有者决定 2026-10-05）：时钟的各项判定，使用其独立的 {@code GiftReadyAt} 冷却。按所有者
     * 2026-12-01 的规则不再读取持有者的职业与阵营：怀表发给窃时者（{@link TimeStealerRules#holdsGiftWatch}），
     * 但谁持有谁就能用。
     */
    public static boolean canUseGift(ServerPlayerEntity user, ItemStack watch) {
        return user != null && watch != null && isGiftReady(user) && canUseGiftWhenReady(user, watch);
    }

    /**
     * Gift target veto: the Clock's veto ({@link #affects}) with the Gift Watch's own action id and "already gifted" in
     * place of "already stolen"; a curse on the same player does not matter.
     * 赠时目标否决：与时钟相同的否决（{@link #affects}），但使用赠时怀表自己的动作 id，并以“已在赠时中”代替“已被窃”；
     * 同一玩家身上的诅咒不影响赠时。
     */
    public static boolean canGift(ServerPlayerEntity user, ServerPlayerEntity target) {
        if (user == null || target == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(user.getWorld());
        return affects(
                isSamePlayer(user, target),
                () -> isParticipant(target, game),
                () -> SparkTraitsApi.isLastEscapeActive(target),
                () -> vendettaAllows(user, target),
                () -> DirectSkillTargeting.canAffect(user, target, TimeStealerRules.GIFT_ACTION_ID, game),
                () -> TimeGiftPlayerComponent.KEY.get(target).isGifted());
    }

    /**
     * Gift Watch cancel target (owner 2026-12-14, "赠时怀表现在对被窃时的玩家使用可以取消这次窃时"): the gift's veto
     * ({@link #affects}, the Gift Watch's own action id) with "is being stolen from" in place of "already gifted", so a
     * player who is also being gifted can still be rescued. Whoever cast the theft does not matter.
     * 赠时怀表取消窃时的目标（所有者 2026-12-14，“赠时怀表现在对被窃时的玩家使用可以取消这次窃时”）：与赠时相同的否决
     * （{@link #affects}，使用赠时怀表自己的动作 id），但以“正被窃取”代替“已在赠时中”，因此同时在受赠的玩家也能被救下。
     * 窃时由谁施下无关紧要。
     */
    public static boolean canCancelTheft(ServerPlayerEntity user, ServerPlayerEntity target) {
        if (user == null || target == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(user.getWorld());
        return affects(
                isSamePlayer(user, target),
                () -> isParticipant(target, game),
                () -> SparkTraitsApi.isLastEscapeActive(target),
                () -> vendettaAllows(user, target),
                () -> DirectSkillTargeting.canAffect(user, target, TimeStealerRules.GIFT_ACTION_ID, game),
                () -> !TimeTheftPlayerComponent.KEY.get(target).isStolen());
    }

    /** Authoritative Gift Watch cooldown gate. / 赠时怀表的权威冷却判定。 */
    static boolean isGiftReady(ServerPlayerEntity user) {
        return user.getWorld().getTime() >= TimeStealerPlayerComponent.KEY.get(user).giftReadyAt();
    }

    /** Every Gift Watch use condition except {@code GiftReadyAt}. / 除 {@code GiftReadyAt} 外的全部赠时怀表使用条件。 */
    static boolean canUseGiftWhenReady(ServerPlayerEntity user, ItemStack watch) {
        GameWorldComponent game = GameWorldComponent.KEY.get(user.getWorld());
        return usable(
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                () -> GameFunctions.isPlayerPlayingAndAlive(user) && !user.isSpectator(),
                () -> NoellesSilenceBridge.isSilenced(user),
                () -> SparkTraitsApi.isRoleSkillBlocked(user),
                () -> SparkTraitsApi.blocksWeaponAction(user, watch));
    }

    /** Authoritative cooldown gate: world time has reached {@code ClockReadyAt}. / 权威冷却判定：世界时间已到 {@code ClockReadyAt}。 */
    static boolean isClockReady(ServerPlayerEntity user) {
        return user.getWorld().getTime() >= TimeStealerPlayerComponent.KEY.get(user).clockReadyAt();
    }

    /**
     * Every use condition except {@code ClockReadyAt}; lets the service tell a cooldown-only refusal apart so it can
     * restore a display cooldown that something else shortened.
     * 除 {@code ClockReadyAt} 外的全部使用条件；使服务能识别“仅因冷却被拒”，从而恢复被其他机制缩短的显示冷却。
     */
    static boolean canUseWhenReady(ServerPlayerEntity user, ItemStack clock) {
        GameWorldComponent game = GameWorldComponent.KEY.get(user.getWorld());
        return usable(
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                () -> GameFunctions.isPlayerPlayingAndAlive(user) && !user.isSpectator(),
                () -> NoellesSilenceBridge.isSilenced(user),
                () -> SparkTraitsApi.isRoleSkillBlocked(user),
                () -> SparkTraitsApi.blocksWeaponAction(user, clock));
    }

    /** Pure gate; later seams are consulted only after every earlier one passed. / 纯判定；前序条件全部通过后才查询后续接缝。 */
    static boolean usable(boolean active, BooleanSupplier aliveParticipant,
                          BooleanSupplier noellesSilenced, BooleanSupplier roleSkillBlocked,
                          BooleanSupplier weaponActionBlocked) {
        return active
                && aliveParticipant.getAsBoolean()
                && !noellesSilenced.getAsBoolean()
                && !roleSkillBlocked.getAsBoolean()
                && !weaponActionBlocked.getAsBoolean();
    }

    /** Pure gate; later seams are consulted only after every earlier one passed. / 纯判定；前序条件全部通过后才查询后续接缝。 */
    static boolean affects(boolean samePlayer, BooleanSupplier participant, BooleanSupplier lastEscape,
                           BooleanSupplier vendettaAllows, BooleanSupplier factionAllows,
                           BooleanSupplier alreadyStolen) {
        return !samePlayer
                && participant.getAsBoolean()
                && !lastEscape.getAsBoolean()
                && vendettaAllows.getAsBoolean()
                && factionAllows.getAsBoolean()
                && !alreadyStolen.getAsBoolean();
    }

    static boolean vendettaAllows(boolean userVendetta, boolean targetVendetta, boolean exactPair) {
        return !(userVendetta || targetVendetta) || exactPair;
    }

    /**
     * Living, non-spectator, non-creative, non-active-Wraith player with a role in the user's {@code game}
     * ({@link RoundParticipants#ROLE_HOLDER}).
     * 存活、非旁观、非创造、非激活冤魂且在使用者的 {@code game} 中拥有职业的玩家（{@link RoundParticipants#ROLE_HOLDER}）。
     */
    private static boolean isParticipant(PlayerEntity player, GameWorldComponent game) {
        return RoundParticipants.ROLE_HOLDER.test(player, game);
    }

    /**
     * Mirrors the Vendetta packet guard: an active Vendetta endpoint is reachable only inside its exact pair.
     * 与复仇者数据包拦截一致：处于激活状态的复仇者一端只能在其精确配对内被影响。
     */
    private static boolean vendettaAllows(PlayerEntity user, PlayerEntity target) {
        return vendettaAllows(
                VendettaInteractionService.isActiveVendetta(user),
                VendettaInteractionService.isActiveVendetta(target),
                VendettaInteractionService.isExactPair(user, target));
    }

    private static boolean isSamePlayer(PlayerEntity user, PlayerEntity target) {
        return user == target || user.getUuid().equals(target.getUuid());
    }
}
