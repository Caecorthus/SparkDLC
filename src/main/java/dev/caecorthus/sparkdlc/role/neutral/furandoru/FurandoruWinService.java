/*
 * Derived from StarRailExpress CustomWinnerClass at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendParticipation;
import dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerService;
import dev.caecorthus.sparkdlc.round.settlement.SettlementExclusions;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Devil's Sister's win (owner text; StarRailExpress {@code CustomWinnerClass}), the Lone Walker's pattern: a
 * {@code CheckWinCondition} listener in its own phase, after the Lone Walker's (and so after the Fiend's, the
 * Ferryman's, Koko's and the Criminal Reasoner's, whose own wins come first, as StarRailExpress lets its custom winners
 * win before her) and before the default phase, where every ordinary win is decided. The decision is
 * {@link FurandoruRules#winVerdict}: alone she wins; when the round clock runs out ({@code TIME}) every living sister
 * wins; otherwise a living sister blocks every other win. Counted by the round, never by the game mode (playing and
 * alive: a player a Taotie swallowed or a Rift Gate holds is alive in spectator mode and still counts, so she is not
 * "alone" while one of them lives); the others also not excluded from settlement and not a dormant Fiend.
 *
 * <p>Last Stand's Final Moment comes first (owner 2026-12-09: "背水一战的最终时刻无论如何都是最高优先级"). It starts from a
 * hook in Wathe's loop before any listener is asked, so her earlier phase never keeps it from starting. While one runs
 * and one of its Loose Ends lives she answers nothing ({@link FurandoruRules#finalMomentDecides}); and when its clock
 * reaches zero (its Loose Ends drop dead, {@code TIME} is rewritten before the listeners) that is the clock running out
 * for her ({@link FurandoruRules#clockRanOut}), so the round ends instead of hanging at zero on her block.</p>
 * 恶魔之妹的胜利（所有者原文；StarRailExpress {@code CustomWinnerClass}），沿用孤行者的写法：一个位于自有阶段的
 * {@code CheckWinCondition} 监听器，排在孤行者之后（因而也在魔人、摆渡人、可可与犯罪推理家之后，它们自己的胜利优先，正如
 * StarRailExpress 让自定义胜利者先于她获胜），并排在裁定所有普通胜利的默认阶段之前。裁定由 {@link FurandoruRules#winVerdict}
 * 给出：只剩她一人时她获胜；倒计时结束（{@code TIME}）时所有存活的恶魔之妹获胜；否则存活的恶魔之妹阻断其他一切胜利。计数只看对局、
 * 不看游戏模式（在局中存活：被饕餮吞下或被裂隙门留住的玩家以旁观模式活着，照样计入，因此他们活着时她并不算“独自一人”）；
 * 其他人还须未被结算排除、不是休眠魔人。
 *
 * <p>背水一战的终局时刻优先（所有者 2026-12-09：“背水一战的最终时刻无论如何都是最高优先级”）。它由 Wathe 循环中的钩子在询问任何
 * 监听器之前启动，因此她较早的阶段从不妨碍它开始。终局时刻进行中且其亡命徒仍有人存活时，她不作任何答复
 * （{@link FurandoruRules#finalMomentDecides}）；其倒计时归零时（亡命徒当场暴毙，{@code TIME} 在监听器之前被改写），对她而言就是
 * 倒计时结束（{@link FurandoruRules#clockRanOut}），因此回合会结束，而不是被她的阻断卡在零。</p>
 */
public final class FurandoruWinService {
    public static final Identifier WIN_PHASE = SparkDLC.id("furandoru_win");

    private static boolean registered;

    private FurandoruWinService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        CheckWinCondition.EVENT.addPhaseOrdering(LoneWalkerService.WIN_PHASE, WIN_PHASE);
        CheckWinCondition.EVENT.addPhaseOrdering(WIN_PHASE, Event.DEFAULT_PHASE);
        CheckWinCondition.EVENT.register(WIN_PHASE, FurandoruWinService::checkWin);
    }

    static CheckWinCondition.@Nullable WinResult checkWin(ServerWorld world, GameWorldComponent game,
                                                          GameFunctions.WinStatus status) {
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return null;
        }
        boolean finalMoment = SparkTraitsApi.isFinalMomentActive(world);
        boolean finalMomentLooseEndAlive = false;
        List<ServerPlayerEntity> sisters = new ArrayList<>();
        int othersAlive = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            if (finalMoment && SparkTraitsApi.isFinalMomentLooseEnd(player)) {
                finalMomentLooseEndAlive = true;
            }
            if (FurandoruRules.isFurandoru(game.getRole(player))) {
                sisters.add(player);
            } else if (!SettlementExclusions.isExcluded(game, player.getUuid())
                    && !FiendParticipation.isDormantFiend(player)) {
                othersAlive++;
            }
        }
        if (FurandoruRules.finalMomentDecides(finalMoment, finalMomentLooseEndAlive)) {
            // The Final Moment first, whatever else is true (owner): its own listener and Wathe-loop hooks decide.
            // 终局时刻无论如何都优先（所有者）：由它自己的监听器与 Wathe 循环中的钩子裁定。
            return null;
        }
        boolean clockRanOut = FurandoruRules.clockRanOut(status == GameFunctions.WinStatus.TIME, finalMoment,
                !GameTimeComponent.KEY.get(world).hasTime());
        return switch (FurandoruRules.winVerdict(sisters.size(), othersAlive, clockRanOut)) {
            case SILENT -> null;
            case BLOCK -> CheckWinCondition.WinResult.block();
            case WIN -> sisters.size() == 1
                    ? CheckWinCondition.WinResult.neutralWin(sisters.get(0))
                    : CheckWinCondition.WinResult.neutralWin(sisters.get(0), List.copyOf(sisters.subList(1, sisters.size())));
        };
    }
}
