package dev.caecorthus.sparkdlc.role.neutral.koko;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.jiahao.insider.JiahaoTeamWinRules;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanWinService;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendWinService;
import dev.caecorthus.sparkdlc.round.settlement.SettlementExclusions;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Koko's place in the round's settlement since the owner spec of 2026-12-13 ("泽渡可可现在不再会夺取胜利，而是改为流量达标后
 * 跟随好人/杀手/魔女/嘉豪阵营获胜"): she never wins alone and never blocks anyone; once her traffic has reached the round's
 * threshold ({@link KokoComponent#winReached}, latched) she joins the win of the civilians, the killers, the witch
 * faction or Team Jiahao, if she is alive at the round's end ({@link KokoRules#joinsWinningSide}).
 * <ul>
 *   <li>Settlement exclusion, the Stowaway's and Schrödinger's Cat's seams: her raw role is in
 *   {@link SettlementExclusions} (the traits' team census, Last Stand thresholds, "last one alive" wins), she answers
 *   false to {@code isPlayerPlayingAndAlive} inside the Stowaway's win-dispatch scope
 *   ({@code mixin/role/neutral/koko/GameFunctionsKokoSettlementMixin}: the witch faction's "only witches alive", the
 *   Corrupt Cop's {@code aliveCount == 1} and every other win listener), and {@code FiendWinExclusion.countsAsAlive}
 *   skips her in NoellesRoles' moment-trigger counts. So every win, block and moment comes out as if she were not in
 *   the round; her real living state is untouched.</li>
 *   <li>The witch faction's win is a custom faction win: a {@code FactionCoWinnerRule} adds her to its winners
 *   ({@link #addFactionCoWinners}), so the rows and {@code didWin} read her as a winner.</li>
 *   <li>A civilian (PASSENGERS, TIME), killer (KILLERS) or Team Jiahao (a NEUTRAL win with a winning Team Jiahao row)
 *   win: her ALIVE row is made a winner when the round-end rows sync ({@link #completeRoundEndRows}, from
 *   {@code mixin/role/neutral/koko/GameRoundEndComponentKokoWinnerMixin}), then moved behind the other rows, because
 *   Wathe titles a neutral win with the first winning row.</li>
 * </ul>
 * {@link #PHASE} no longer has a listener (her solo win was removed); it is kept as an ordering anchor of Wathe's
 * {@code CheckWinCondition}, after the Fiend's and the Charon's phases and before the default phase, because the
 * Criminal Reasoner and the Lone Walker order their own phases after it.
 * 自所有者 2026-12-13 的规格（“泽渡可可现在不再会夺取胜利，而是改为流量达标后跟随好人/杀手/魔女/嘉豪阵营获胜”）起可可在
 * 本局结算中的位置：她从不独自获胜，也不阻止任何人；本局流量一旦达到过阈值（{@link KokoComponent#winReached}，锁存），只要
 * 对局结束时她仍存活，就加入好人、杀手、魔女阵营或嘉豪阵营的胜利（{@link KokoRules#joinsWinningSide}）。
 * <ul>
 *   <li>结算排除，沿用偷渡客与薛定谔之猫的接缝：她的原始职业登记在 {@link SettlementExclusions}（词条的阵营统计、背水一战
 *   门槛、“最后存活者”胜利）；在偷渡客的胜负分发作用域内她对 {@code isPlayerPlayingAndAlive} 返回 false
 *   （{@code mixin/role/neutral/koko/GameFunctionsKokoSettlementMixin}：魔女阵营的“只剩魔女存活”、黑警的
 *   {@code aliveCount == 1} 以及其他所有胜负监听器）；{@code FiendWinExclusion.countsAsAlive} 在 NoellesRoles 的时刻触发计数中
 *   跳过她。因此所有胜利、阻止与时刻的结果都与她不在本局时相同；她真实的存活状态不受影响。</li>
 *   <li>魔女阵营的胜利是自定义阵营胜利：一条 {@code FactionCoWinnerRule} 把她加入其赢家（{@link #addFactionCoWinners}），
 *   结算行与 {@code didWin} 因此把她视为赢家。</li>
 *   <li>好人（PASSENGERS、TIME）、杀手（KILLERS）或嘉豪阵营（有嘉豪阵营行获胜的 NEUTRAL 胜利）胜利：结算行同步时把她的 ALIVE
 *   行改为获胜（{@link #completeRoundEndRows}，由 {@code mixin/role/neutral/koko/GameRoundEndComponentKokoWinnerMixin} 调用），
 *   再移到其他行之后，因为 Wathe 用第一条获胜行作为中立胜利的标题。</li>
 * </ul>
 * {@link #PHASE} 已没有监听器（她的独自胜利已移除）；它作为 Wathe {@code CheckWinCondition} 的排序锚点保留，位于魔人与卡戎的
 * 阶段之后、默认阶段之前，因为犯罪推理学家与独行者把各自的阶段排在它之后。
 */
public final class KokoWinService {
    public static final Identifier PHASE = SparkDLC.id("koko_stream_win");
    private static boolean registered;

    private KokoWinService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        CheckWinCondition.EVENT.addPhaseOrdering(FiendWinService.PHASE, PHASE);
        CheckWinCondition.EVENT.addPhaseOrdering(FerrymanWinService.PHASE, PHASE);
        CheckWinCondition.EVENT.addPhaseOrdering(PHASE, Event.DEFAULT_PHASE);
        // A living Koko never counts as alive in the settlement counts of other features (owner 2026-12-13).
        // 存活的可可在其他功能的结算计数中同样不算存活（所有者 2026-12-13）。
        SettlementExclusions.registerRole(KokoRules.ROLE_ID);
        SparkFactionApi.registerFactionCoWinnerRule(KokoWinService::addFactionCoWinners);
    }

    /**
     * The witch faction's win (a custom faction win; every other faction, the Murderous Witch's included, is not one of
     * hers): every Koko of the round who is not dead and has reached her threshold joins its winners. It runs inside
     * the win dispatch, where she answers false to {@code isPlayerPlayingAndAlive}, so it reads Wathe's dead list.
     * 魔女阵营的胜利（自定义阵营胜利；其他阵营，包括杀意魔女的，都不在她跟随之列）：本局每名未死亡且达到过阈值的可可都加入其
     * 赢家。它在胜负分发内运行，那里她对 {@code isPlayerPlayingAndAlive} 返回 false，因此读取 Wathe 的死亡名单。
     */
    static void addFactionCoWinners(ServerWorld world, GameWorldComponent game, Identifier faction,
                                    Set<UUID> winners) {
        KokoRules.WinningSide side = KokoRules.factionSide(faction);
        if (side == KokoRules.WinningSide.OTHER) {
            return;
        }
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (KokoRules.isKoko(game.getRole(player)) && KokoRules.joinsWinningSide(side,
                    !game.isPlayerDead(player.getUuid()), KokoComponent.KEY.get(player).winReached())) {
                winners.add(player.getUuid());
            }
        }
    }

    /**
     * Server, at the HEAD of every round-end {@code sync()}: completes the Koko rows of {@code rows} with each online
     * Koko's latched threshold (an offline one has a LEFT row and never joins).
     * 服务端，在每次回合结算 {@code sync()} 的 HEAD：按每名在线可可锁存的阈值补全 {@code rows} 中的可可行（离线者的行为 LEFT，
     * 从不加入）。
     */
    public static void completeRoundEndRows(MinecraftServer server, List<GameRoundEndComponent.RoundEndData> rows,
                                            GameFunctions.WinStatus status) {
        completeRoundEndRows(rows, status, id -> {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
            return player != null && KokoComponent.KEY.get(player).winReached();
        });
    }

    /**
     * Pure form: when the round's status is a civilian, killer or Team Jiahao win ({@link KokoRules#statusSide}; Team
     * Jiahao = a NEUTRAL win with a winning Team Jiahao row), every ALIVE Koko row whose player reached the threshold
     * ({@code winReached}) becomes a winner; no row is ever demoted, so a row another writer already made a winner (a
     * witch faction co-winner) keeps it. Every winning Koko row is then moved behind all other rows, relative order
     * kept. Idempotent.
     * 纯规则形式：本局状态为好人、杀手或嘉豪阵营胜利（{@link KokoRules#statusSide}；嘉豪阵营 = 有嘉豪阵营行获胜的 NEUTRAL 胜利）
     * 时，玩家达到过阈值（{@code winReached}）的每条 ALIVE 可可行都改为获胜；从不撤销任何行的获胜，因此其他写入方已标为获胜的行
     * （魔女阵营的共同赢家）保持不变。随后把所有获胜的可可行移到其他行之后（保持相对顺序）。可重复执行。
     */
    public static void completeRoundEndRows(List<GameRoundEndComponent.RoundEndData> rows,
                                            GameFunctions.WinStatus status, Predicate<UUID> winReached) {
        if (status == GameFunctions.WinStatus.NONE || rows.isEmpty()) {
            return;
        }
        boolean anyKoko = false;
        boolean teamJiahaoWon = false;
        for (GameRoundEndComponent.RoundEndData row : rows) {
            anyKoko |= isKokoRow(row);
            teamJiahaoWon |= row.isWinner() && JiahaoTeamWinRules.Kind.of(row.role()) != null;
        }
        if (!anyKoko) {
            return;
        }
        KokoRules.WinningSide side = KokoRules.statusSide(status, teamJiahaoWon);
        List<GameRoundEndComponent.RoundEndData> others = new ArrayList<>(rows.size());
        List<GameRoundEndComponent.RoundEndData> winningKoko = new ArrayList<>();
        for (GameRoundEndComponent.RoundEndData row : rows) {
            if (!isKokoRow(row)) {
                others.add(row);
                continue;
            }
            GameRoundEndComponent.RoundEndData next = row;
            if (!row.isWinner() && KokoRules.joinsWinningSide(side,
                    row.endStatus() == GameRoundEndComponent.PlayerEndStatus.ALIVE,
                    winReached.test(row.player().getId()))) {
                next = new GameRoundEndComponent.RoundEndData(row.player(), row.role(), row.endStatus(), true);
            }
            if (next.isWinner()) {
                winningKoko.add(next);
            } else {
                others.add(next);
            }
        }
        rows.clear();
        rows.addAll(others);
        rows.addAll(winningKoko);
    }

    /**
     * Whether this player's raw role is Koko; false for a null player or a world without Wathe's game component.
     * 该玩家的原始职业是否为可可；玩家为 null 或世界没有 Wathe 对局组件时为 false。
     */
    public static boolean isExcluded(@Nullable PlayerEntity player) {
        if (player == null || player.getWorld() == null) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.getNullable(player.getWorld());
        return game != null && KokoRules.isKoko(game.getRole(player));
    }

    /**
     * True while NoellesRoles' Pathogen win asks whether one other player is alive (set by
     * {@code NoellesRolesPathogenKokoCountMixin}). There Koko still counts: the Pathogen wins only once every living
     * player carries the shop Virus (owner: 「病原体让所有玩家感染上病毒后获胜」; 2026-12-14: the bought Virus is meant). Every other win check, the Taotie's and the
     * counts behind {@code FiendWinExclusion} included, still skips her. Server thread only.
     * NoellesRoles 的病原体胜利询问某个其他玩家是否存活时为 true（由 {@code NoellesRolesPathogenKokoCountMixin} 设置）。
     * 那里可可仍计入：病原体须让所有存活玩家都携带商店病毒才获胜（主人：「病原体让所有玩家感染上病毒后获胜」；2026-12-14：指商店买的病毒）。其余所有胜负判定，
     * 包括饕餮的与 {@code FiendWinExclusion} 背后的计数，仍跳过她。仅服务端线程。
     */
    private static boolean pathogenWinCount;

    /** Opens the Pathogen win count; returns the previous state for {@link #exitPathogenWinCount}. / 进入病原体胜利计数，返回先前状态。 */
    public static boolean enterPathogenWinCount() {
        boolean previous = pathogenWinCount;
        pathogenWinCount = true;
        return previous;
    }

    /** Restores the state {@link #enterPathogenWinCount} returned. / 恢复进入前的状态。 */
    public static void exitPathogenWinCount(boolean previous) {
        pathogenWinCount = previous;
    }

    /**
     * Whether the settlement seam hides this player from the running win check: a Koko, except inside the Pathogen
     * win count. / 结算接缝是否在当前胜负判定中隐藏该玩家：可可，病原体胜利计数内除外。
     */
    public static boolean isHiddenFromWinCheck(@Nullable PlayerEntity player) {
        return !pathogenWinCount && isExcluded(player);
    }

    /** Rows carry the raw role identifier. / 结算行记录的是原始职业标识。 */
    private static boolean isKokoRow(GameRoundEndComponent.RoundEndData row) {
        return KokoRules.ROLE_ID.equals(row.role());
    }
}
