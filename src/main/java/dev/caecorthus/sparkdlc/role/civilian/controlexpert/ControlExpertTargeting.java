package dev.caecorthus.sparkdlc.role.civilian.controlexpert;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;

/**
 * Control Expert participant and targeting predicates. Same participant profile as the Bell Ringer's
 * ({@link RoundParticipants#ROLE_HOLDER}); neither role depends on the other.
 * 控场专家的参与者与目标判定。参与者档案与敲钟人一致（{@link RoundParticipants#ROLE_HOLDER}）；两个职业互不依赖。
 */
public final class ControlExpertTargeting {
    private ControlExpertTargeting() {
    }

    /**
     * Living, non-spectator, non-creative, non-active-Wraith player with a role in a running game
     * ({@link RoundParticipants#ROLE_HOLDER}, the player's own world). Both sides.
     * 在进行中的对局里存活、非旁观、非创造、非激活冤魂且拥有职业的玩家（{@link RoundParticipants#ROLE_HOLDER}，
     * 读取玩家自身世界）。双端可用。
     */
    public static boolean isParticipant(@Nullable PlayerEntity player) {
        return RoundParticipants.ROLE_HOLDER.test(player);
    }

    /**
     * Server only. Whether {@code ce}'s {@code actionId} may affect {@code target}: never the user, only
     * participants, honouring the faction core's structural veto, the Last Escape trait and Vendetta isolation.
     * Players who fail it are treated as absent by every item (no hit, no detonation, no notice).
     * 仅服务端。{@code ce} 的 {@code actionId} 能否影响 {@code target}：永不影响使用者本人，只影响参与者，
     * 并遵守阵营核心的结构性否决、最后逃脱词条与复仇者隔离。未通过者对所有道具而言视同不存在
     * （不被命中、不触发引爆、不收到提示）。
     */
    public static boolean canAffect(@Nullable ServerPlayerEntity ce, @Nullable ServerPlayerEntity target,
                                    Identifier actionId) {
        if (ce == null || target == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(ce.getWorld());
        return affects(
                isSamePlayer(ce, target),
                () -> isParticipant(target),
                () -> SparkFactionApi.canAffectPlayer(ce, target, actionId, game),
                () -> SparkTraitsApi.isLastEscapeActive(target),
                () -> vendettaAllows(ce, target));
    }

    /**
     * Server only. The actor-less form of {@link #canAffect} for a thrown device whose thrower died, left or stopped
     * participating mid-flight (the Holy Flash precedent, {@code HolyFlashTargeting.canFlash}): with no actor there is
     * nothing for the faction veto to judge, so it is skipped; the target must still be a participant, Last Escape is
     * still honoured, and an active Vendetta endpoint is never reached (no actor can be its exact pair).
     * 仅服务端。{@link #canAffect} 的无发起者形式，用于投掷者在飞行途中死亡、离开或不再参与的投掷装置（沿用圣光弹先例，
     * {@code HolyFlashTargeting.canFlash}）：没有发起者，阵营否决无从判定，因此跳过；目标仍须是参与者，仍遵守最后逃脱，
     * 且永不影响处于激活状态的复仇者一端（没有发起者能与其构成精确配对）。
     */
    public static boolean canAffectWithoutActor(@Nullable ServerPlayerEntity target) {
        if (target == null) {
            return false;
        }
        return affects(
                false,
                () -> isParticipant(target),
                () -> true,
                () -> SparkTraitsApi.isLastEscapeActive(target),
                () -> !VendettaInteractionService.isActiveVendetta(target));
    }

    /**
     * Server only. The holder must be a participant in a running game, not stunned, and not under a trait role-skill
     * block. Owner 2026-11-30: use never reads the role, so the Disruptor, Taser and Shock Device work for whoever
     * holds them ({@code ce} is the user, a Control Expert or not).
     * 仅服务端。持有者必须是进行中对局里的参与者，未被眩晕，且未被词条封锁职业技能。所有者 2026-11-30：使用从不读取
     * 职业，干扰器、电击枪与电击装置谁持有谁能用（{@code ce} 即使用者，不论是否为控场专家）。
     */
    public static boolean canUse(@Nullable ServerPlayerEntity ce) {
        if (ce == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(ce.getWorld());
        return usable(
                game.isRunning(),
                () -> isParticipant(ce),
                () -> ControlExpertStun.isStunned(ce),
                () -> SparkTraitsApi.isRoleSkillBlocked(ce));
    }

    /** Pure gate; later seams are consulted only after every earlier one passed. / 纯判定；前序条件全部通过后才查询后续接缝。 */
    static boolean affects(boolean samePlayer, BooleanSupplier participant, BooleanSupplier factionAllows,
                           BooleanSupplier lastEscape, BooleanSupplier vendettaAllows) {
        return !samePlayer
                && participant.getAsBoolean()
                && factionAllows.getAsBoolean()
                && !lastEscape.getAsBoolean()
                && vendettaAllows.getAsBoolean();
    }

    /** Pure use gate; it has no role input (owner 2026-11-30). / 纯使用判定；不含职业输入（所有者 2026-11-30）。 */
    static boolean usable(boolean running, BooleanSupplier participant,
                          BooleanSupplier stunned, BooleanSupplier roleSkillBlocked) {
        return running
                && participant.getAsBoolean()
                && !stunned.getAsBoolean()
                && !roleSkillBlocked.getAsBoolean();
    }

    /**
     * Mirrors the Vendetta packet guard: an active Vendetta endpoint is reachable only inside its exact pair.
     * 与复仇者数据包拦截一致：处于激活状态的复仇者一端只能在其精确配对内被影响。
     */
    static boolean vendettaAllows(PlayerEntity ce, PlayerEntity target) {
        return vendettaAllows(
                VendettaInteractionService.isActiveVendetta(ce),
                VendettaInteractionService.isActiveVendetta(target),
                VendettaInteractionService.isExactPair(ce, target));
    }

    static boolean vendettaAllows(boolean ceVendetta, boolean targetVendetta, boolean exactPair) {
        return !(ceVendetta || targetVendetta) || exactPair;
    }

    private static boolean isSamePlayer(PlayerEntity ce, PlayerEntity target) {
        return ce == target || ce.getUuid().equals(target.getUuid());
    }
}
