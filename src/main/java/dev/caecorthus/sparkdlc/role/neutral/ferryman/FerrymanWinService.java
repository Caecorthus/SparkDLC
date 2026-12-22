package dev.caecorthus.sparkdlc.role.neutral.ferryman;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendWinService;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.taotie.TaotiePlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Soul Moment's win listener, ordered after the Fiend Moment's phase ({@link FiendWinService#PHASE}) and before the
 * default phase, so it decides before every faction win: while the moment runs and outsiders remain, every faction win
 * (KILLERS, PASSENGERS, ...) is blocked; when no outsider is left alive the Ferryman wins with the Lost Souls, and every
 * soul the moment raised is a co-winner whether it still stands or fell during the fight (owner 2026-12-05). The train
 * clock is the exception (owner 2026-11-09, "时间到照常结算"): when Wathe hands in {@code TIME} the moment abstains, so
 * the round ends on time as usual and the Charon and the souls simply do not win. A moment whose owner died or lost the
 * role ends here and normal resolution resumes.
 * 亡魂时刻的胜负监听器，排在魔人时刻阶段（{@link FiendWinService#PHASE}）之后、默认阶段之前，因此先于所有阵营胜利作出
 * 决定：时刻进行且仍有外部存活者时，阻断一切阵营胜利（KILLERS、PASSENGERS 等）；外部存活者清零时，摆渡人与迷失的灵魂
 * 获胜，且时刻复活过的每一名灵魂都算并列胜者——仍在站立的、以及在那场战斗里倒下的都算（所有者 2026-12-05）。列车时间是
 * 例外（所有者 2026-11-09：“时间到照常结算”）：Wathe 传入 {@code TIME} 时时刻弃权，对局照常按时间结束，摆渡人与灵魂
 * 只是不获胜。拥有者死亡或失去职业则在此结束时刻，恢复常规结算。
 */
public final class FerrymanWinService {
    public static final Identifier PHASE = SparkDLC.id("ferryman_moment_win");
    private static boolean registered;

    private FerrymanWinService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Stable phase order on Wathe's first-non-null CheckWinCondition: Fiend Moment, then Soul Moment, then the
        // default phase (every faction win). The Fiend Moment is short and timed, so its block or win settles first;
        // the Soul Moment still decides before every default listener. FerrymanMomentService's tick ends a moment whose
        // Charon is gone even on a tick the Fiend's block keeps this listener from running.
        // Wathe「首个非 null 生效」的 CheckWinCondition 上的稳定阶段顺序：魔人时刻、亡魂时刻、默认阶段（所有阵营胜利）。
        // 魔人时刻短且限时，因此它的阻断或胜利先结算；亡魂时刻仍先于所有默认阶段监听器作出决定。即使某个 tick 魔人的阻断让
        // 本监听器未能运行，FerrymanMomentService 的 tick 也会结束卡戎已不在的时刻。
        CheckWinCondition.EVENT.addPhaseOrdering(FiendWinService.PHASE, PHASE);
        CheckWinCondition.EVENT.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
        CheckWinCondition.EVENT.register(PHASE, FerrymanWinService::checkWin);
    }

    /** What the listener answers for a running moment. / 时刻进行中时监听器的回答。 */
    enum Verdict {
        /** Owner gone: end the moment (souls die with him), then abstain. / 拥有者不在：结束时刻（灵魂随之而去）后弃权。 */
        END_AND_ABSTAIN,
        /** Let the other listeners and Wathe decide. / 交给其他监听器与 Wathe 决定。 */
        ABSTAIN,
        BLOCK,
        WIN
    }

    /**
     * Pure decision, in order: owner gone, nothing was ever raised or the train clock ran out (never blocked), no soul
     * is standing any more (block), outsiders left (block), otherwise the moment wins. {@code TIME} comes before the win
     * test as in Wathe, where an expired clock outranks a same-tick KILLERS result.
     * 纯判定，依次为：拥有者不在、从未有人起身或列车时间耗尽（绝不阻断）、已无灵魂站立（阻断）、仍有外部者（阻断），否则
     * 时刻获胜。{@code TIME} 排在获胜判定之前，与 Wathe 中时间耗尽优先于同一 tick 的 KILLERS 结果一致。
     *
     * <p>The win gate asks about <b>standing</b> souls, never about the member set: the moment must never hand the
     * Charon a win of his own. A moment whose last soul fell in the same tick as the last outsider blocks that tick
     * instead, and {@link FerrymanMomentService}'s tick then ends it the way the design asks for — the Charon follows
     * the souls. Who <em>wins</em> is a different question, answered by {@link #coWinners}: the whole roster, fallen
     * souls included.
     * 获胜门问的是<b>仍站立</b>的灵魂，而不是成员集合：时刻绝不把一场只属于卡戎的胜利送给他。最后一名灵魂与最后一名外部者
     * 在同一 tick 倒下时，时刻改为阻断该 tick，随后由 {@link FerrymanMomentService} 的 tick 按设计收尾——卡戎随灵魂而去。
     * 谁<b>获胜</b>是另一个问题，由 {@link #coWinners} 回答：整份名册，阵亡的灵魂也算。</p>
     */
    static Verdict verdict(boolean ownerActive, int soulMembers, int standingSouls,
                           GameFunctions.WinStatus currentStatus, int outsidersAlive) {
        if (!ownerActive) {
            return Verdict.END_AND_ABSTAIN;
        }
        if (soulMembers == 0 || currentStatus == GameFunctions.WinStatus.TIME) {
            return Verdict.ABSTAIN;
        }
        if (standingSouls == 0) {
            return Verdict.BLOCK;
        }
        return outsidersAlive != 0 ? Verdict.BLOCK : Verdict.WIN;
    }

    /**
     * The listener itself; package-private so the game tests can drive the decision without the rest of the win chain.
     * Players are looked up among the server's online players, exactly as {@link FerrymanMomentService}'s tick does, so
     * the gate and the tick's prune never disagree about who stands (a disagreement would block every tick while the
     * tick keeps the moment running).
     * 监听器本体；包级可见，便于游戏测试绕开其余胜负链直接驱动这个判定。玩家在服务器在线玩家中查找，与
     * {@link FerrymanMomentService} 的 tick 完全一致，因此胜负门与 tick 的剔除对“谁还站着”永远看法相同（若两者不一致，
     * 时刻会在 tick 维持运行的同时每个 tick 都阻断）。
     */
    static CheckWinCondition.WinResult checkWin(ServerWorld world, GameWorldComponent game,
                                                GameFunctions.WinStatus currentStatus) {
        FerrymanMomentWorldComponent moment = FerrymanMomentWorldComponent.get(world);
        if (!moment.isActive()) {
            return null;
        }
        UUID ownerId = moment.owner();
        ServerPlayerEntity owner = onlinePlayer(world, ownerId);
        boolean ownerActive = owner != null && FerrymanParticipation.isActiveFerryman(owner);
        // One liveness snapshot decides the gate; the winners are the moment's whole roster. Reading the member set in
        // one place and liveness in the other is what let the Charon win alone.
        // 一张存活快照决定胜负门；胜者名单取时刻的完整名册。一处读成员集合、另一处读存活状态，正是卡戎独自获胜的来源。
        List<ServerPlayerEntity> standingSouls = ownerActive ? standingSouls(world, moment) : List.of();
        // Outsiders are counted only when the answer depends on them. / 只在结果取决于外部者时才计数。
        int outsiders = ownerActive && !standingSouls.isEmpty() && currentStatus != GameFunctions.WinStatus.TIME
                ? FerrymanMomentRules.outsidersAlive(world, moment)
                : 0;
        return switch (verdict(ownerActive, moment.soulCount(), standingSouls.size(), currentStatus, outsiders)) {
            case END_AND_ABSTAIN -> {
                // The Charon is gone: the Lost Souls die with him before normal resolution resumes.
                // 卡戎已不在：迷失的灵魂随他一同消亡，然后恢复常规结算。
                FerrymanMomentService.endWithSouls(world, moment);
                yield null;
            }
            case ABSTAIN -> null;
            case BLOCK -> taotieWinOrBlock(world, game);
            case WIN -> CheckWinCondition.WinResult.neutralWin(owner, coWinners(world, game, moment));
        };
    }

    /**
     * Swallowed souls stay alive. A block would hide both Taotie wins in NoellesRoles' later listener, while abstaining
     * would let unrelated wins through too.
     * 被吞的灵魂仍算存活。直接阻断会挡住后面 NoellesRoles 的两种饕餮胜利，直接弃权又会放行其他胜利。
     */
    private static CheckWinCondition.WinResult taotieWinOrBlock(ServerWorld world, GameWorldComponent game) {
        for (UUID id : game.getAllWithRole(Noellesroles.TAOTIE)) {
            if (!(world.getPlayerByUuid(id) instanceof ServerPlayerEntity taotie)
                    || !GameFunctions.isPlayerPlayingAndAlive(taotie)) {
                continue;
            }
            TaotiePlayerComponent stomach = TaotiePlayerComponent.KEY.get(taotie);
            if (stomach.hasSwallowedEveryone() || stomach.hasTaotieMomentCompleted()) {
                return CheckWinCondition.WinResult.neutralWin(taotie);
            }
        }
        return CheckWinCondition.WinResult.block();
    }

    /**
     * Every soul the moment raised that is still online, fallen ones included: the moment is one team, so a soul that
     * died in the fight still wins with the Charon (owner 2026-12-05). Only holders of the Lost Soul role count, so a
     * soul re-roled by another system is not credited by name; a soul that left the server cannot be named in a
     * {@code WinResult} at all (Wathe only takes online players) and keeps its leaving row.
     * 时刻复活过、且仍然在线的每一名灵魂，包括在战斗中倒下的：时刻是一支队，因此阵亡的灵魂同样随卡戎获胜（所有者
     * 2026-12-05）。只有仍持有迷失的灵魂职业者计入，被其他系统改写职业的灵魂不会按名字计胜；已经离开服务器的灵魂无法出现在
     * {@code WinResult} 里（Wathe 只接受在线玩家），其 {@code LEFT} 结算行保持不变。
     */
    static List<ServerPlayerEntity> coWinners(ServerWorld world, GameWorldComponent game,
                                              FerrymanMomentWorldComponent moment) {
        List<ServerPlayerEntity> coWinners = new ArrayList<>();
        // The raised roster, not the member set: the tick prunes a fallen soul from the members at the end of the tick
        // it fell on, so the members alone would only remember souls that fell on the winning tick itself.
        // 用复活名册而不是成员集合：tick 会在灵魂倒下的那个 tick 末尾把它从成员中剔除，只看成员就只会记得恰好在获胜那个
        // tick 倒下的灵魂。
        for (UUID soulId : moment.raisedSouls()) {
            ServerPlayerEntity soul = onlinePlayer(world, soulId);
            if (soul != null && FerrymanRules.isLostSoul(game.getRole(soul))) {
                coWinners.add(soul);
            }
        }
        return coWinners;
    }

    /**
     * The Lost Souls that still stand: the only thing the win gate may count, so a moment whose souls are all down
     * never hands the Charon a win of his own (the moment's own tick then kills him).
     * 仍在站立的迷失灵魂：胜负门唯一可以计数的东西，因此灵魂全部倒下的时刻绝不把一场只属于卡戎的胜利送给他（随后由时刻
     * 自己的 tick 处死卡戎）。
     */
    static List<ServerPlayerEntity> standingSouls(ServerWorld world, FerrymanMomentWorldComponent moment) {
        List<ServerPlayerEntity> standingSouls = new ArrayList<>();
        for (UUID soulId : moment.souls()) {
            ServerPlayerEntity soul = onlinePlayer(world, soulId);
            if (FerrymanMomentRules.isSoulAlive(soul)) {
                standingSouls.add(soul);
            }
        }
        return standingSouls;
    }

    /**
     * The online player with this id, or null: the same lookup as the moment's tick.
     * 该 id 的在线玩家，没有则为 null：与时刻 tick 相同的查找。
     */
    private static @Nullable ServerPlayerEntity onlinePlayer(ServerWorld world, @Nullable UUID id) {
        return id == null ? null : world.getServer().getPlayerManager().getPlayer(id);
    }
}
