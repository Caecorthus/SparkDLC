package dev.caecorthus.sparkdlc.role.jiahao.insider;

import dev.caecorthus.sparkdlc.SparkDlcFactions;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesFactions;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent;
import dev.caecorthus.sparkdlc.round.end.RoundEndRows;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server adapter between the Team Jiahao mixins and {@link JiahaoTeamWinRules}: it reads Wathe's role map and
 * liveness plus NoellesRoles' swallow flag (hard dependency, pinned {@code b58fa5f}), and maps the rules' UUIDs back
 * to players. Snapshots follow Wathe's role map order, which is also the order NoellesRoles' own
 * {@code getAllWithRole} walks. Members are every Corrupt Cop, Insider, Sphinx Hao and Sniper
 * ({@link InsiderParticipation#isTeamRole}); in a round without a partner (Insider, Sphinx Hao or Sniper,
 * {@link JiahaoTeamWinRules.Kind#partner}) the host rules apply except for the Rival Blades follower. Server only.
 * 嘉豪阵营 mixin 与 {@link JiahaoTeamWinRules} 之间的服务端适配器：读取 Wathe 职业表与存活状态以及 NoellesRoles 的
 * 吞噬标记（硬依赖，固定 {@code b58fa5f}），再把规则给出的 UUID 映射回玩家。快照沿用 Wathe 职业表的顺序，也就是
 * NoellesRoles 自身 {@code getAllWithRole} 的遍历顺序。成员为所有黑警、内应、狮身豪与狙击手
 * （{@link InsiderParticipation#isTeamRole}）；本局没有搭档（内应、狮身豪或狙击手，{@link JiahaoTeamWinRules.Kind#partner}）
 * 时，除跟随嘉豪的对立双刃外，沿用宿主规则。仅服务端。
 */
public final class JiahaoTeamWinSeam {
    private JiahaoTeamWinSeam() {
    }

    /**
     * The Cop branch needs one living representative even if only a Rival Blades pick remains.
     * 即使嘉豪只剩选边的双刃，黑警分支也需要一名存活代表。
     */
    public static List<UUID> memberLookup(ServerWorld world, GameWorldComponent game, List<UUID> hostLookup) {
        List<JiahaoTeamWinRules.Member> members = members(world, game);
        UUID rival = rivalRepresentative(world, game, members);
        return rival != null ? List.of(rival) : JiahaoTeamWinRules.lookup(members, hostLookup);
    }

    // Keep the native seats and title order. Only stand in for them when none can win the aliveCount check.
    // 保留原有的阵营席位和标题顺序，只有无人能通过存活计数时才由双刃代表嘉豪。
    private static @Nullable UUID rivalRepresentative(ServerWorld world, GameWorldComponent game,
                                                       List<JiahaoTeamWinRules.Member> members) {
        RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(world);
        if (duel.isEmpty()) {
            return null;
        }
        for (JiahaoTeamWinRules.Member member : members) {
            if (member.alive() && !member.swallowed()) {
                return null;
            }
        }
        UUID swallowed = null;
        for (RivalDuelWorldComponent.Duellist row : duel.duellists()) {
            PlayerEntity player = world.getPlayerByUuid(row.id());
            if (player == null || !SparkDlcFactions.JIAHAO.equals(RivalBladesFactions.chosenFaction(player, game))
                    || !GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            if (!SwallowedPlayerComponent.isPlayerSwallowed(player)) {
                return row.id();
            }
            swallowed = row.id();
        }
        return swallowed;
    }

    /** One per-player answer of the Corrupt Cop {@code aliveCount} loop. / 黑警 {@code aliveCount} 循环中的逐人结果。 */
    public static boolean countsTowardAliveCount(boolean hostAlive, PlayerEntity player) {
        if (!hostAlive || !(player.getWorld() instanceof ServerWorld world)) {
            return hostAlive;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (SparkDlcFactions.JIAHAO.equals(RivalBladesFactions.chosenFaction(player, game))) {
            return player.getUuid().equals(rivalRepresentative(world, game, members(world, game)));
        }
        return !InsiderParticipation.isTeamMember(player)
                || JiahaoTeamWinRules.countsTowardAliveCount(true, player.getUuid(), members(world, game));
    }

    /**
     * The team's win in place of NoellesRoles' single-winner result; {@code hostResult} is kept when the winners are
     * exactly NoellesRoles' own (a round without a partner, or a lone online member). Offline members cannot be named
     * in a {@code WinResult}; {@link #creditTeamJiahaoRows} credits their round-end rows.
     * 用阵营胜利替换 NoellesRoles 的单人胜利结果；胜者恰为 NoellesRoles 自身胜者（本局没有搭档，或只有一名在线成员）时保留
     * {@code hostResult}。离线成员无法列入 {@code WinResult}，由 {@link #creditTeamJiahaoRows} 在结算行中计为获胜。
     */
    public static CheckWinCondition.WinResult teamWin(
            @Nullable ServerPlayerEntity livingMember,
            CheckWinCondition.WinResult hostResult
    ) {
        if (livingMember == null) {
            return hostResult;
        }
        ServerWorld world = livingMember.getServerWorld();
        JiahaoTeamWinRules.Winners winners = JiahaoTeamWinRules.winners(
                members(world, GameWorldComponent.KEY.get(world)),
                livingMember.getUuid()
        );
        if (JiahaoTeamWinRules.isHostWin(winners, livingMember.getUuid())) {
            return hostResult;
        }
        ServerPlayerEntity primary = player(world, winners.primary());
        if (primary == null) {
            return hostResult;
        }
        List<ServerPlayerEntity> coWinners = new ArrayList<>();
        for (UUID id : winners.coWinners()) {
            ServerPlayerEntity coWinner = player(world, id);
            if (coWinner != null) {
                coWinners.add(coWinner);
            }
        }
        return CheckWinCondition.WinResult.neutralWin(primary, coWinners);
    }

    /**
     * Rewrites Wathe's explicit-winner rows before they sync, see {@link JiahaoTeamWinRules#roundEndCredit}: a Team
     * Jiahao win credits every team row, offline ones included (C14), and leads with a row of the primary's partner
     * kind ({@link JiahaoTeamWinRules#leadPartner}, D7). Wathe calls this overload in the same tick as the win check,
     * before {@code stopGame}, so the member snapshot here matches the one the win was decided on. Wathe's
     * {@code didWin} and {@code GameRecordManager.endMatch} read these same rows, so they agree with the end screen.
     * 在 Wathe 显式胜者结算行同步前改写它们，见 {@link JiahaoTeamWinRules#roundEndCredit}：嘉豪阵营胜利时所有阵营行（含离线行，
     * C14）计为获胜，并由与主胜者同类的搭档行领衔（{@link JiahaoTeamWinRules#leadPartner}，D7）。Wathe 在胜负判定的同一刻、
     * {@code stopGame} 之前调用该重载，因此这里的成员快照与判定胜利时一致。Wathe 的 {@code didWin} 与
     * {@code GameRecordManager.endMatch} 读取同一批结算行，因此与结算界面一致。
     */
    public static void creditTeamJiahaoRows(ServerWorld world, List<GameRoundEndComponent.RoundEndData> rows) {
        // The Rival Blades may be the only explicit winner when the team seats are dead or offline.
        // 嘉豪原有成员死亡或离线时，显式胜者可能只有对立双刃。
        if (RivalBladesFactions.winningJiahaoPick(rows, RivalDuelWorldComponent.KEY.get(world)::get) != null) {
            RoundEndRows.promoteCoWinners(rows, seat -> JiahaoTeamWinRules.Kind.of(seat.role()) != null, seat -> true);
        }
        creditTeamJiahaoRows(rows, JiahaoTeamWinRules.leadPartner(members(world, GameWorldComponent.KEY.get(world))));
    }

    static void creditTeamJiahaoRows(List<GameRoundEndComponent.RoundEndData> rows,
                                     @Nullable JiahaoTeamWinRules.Kind leadPartner) {
        List<JiahaoTeamWinRules.RoundEndRow> view = new ArrayList<>(rows.size());
        for (GameRoundEndComponent.RoundEndData row : rows) {
            view.add(new JiahaoTeamWinRules.RoundEndRow(row.role(), row.isWinner()));
        }
        JiahaoTeamWinRules.RoundEndCredit credit = JiahaoTeamWinRules.roundEndCredit(view, leadPartner);
        for (int index : credit.newWinners()) {
            GameRoundEndComponent.RoundEndData row = rows.get(index);
            rows.set(index, new GameRoundEndComponent.RoundEndData(row.player(), row.role(), row.endStatus(), true));
        }
        if (credit.leadRow() > 0) {
            rows.add(0, rows.remove(credit.leadRow()));
        }
    }

    private static List<JiahaoTeamWinRules.Member> members(ServerWorld world, GameWorldComponent game) {
        List<JiahaoTeamWinRules.Member> members = new ArrayList<>();
        for (Map.Entry<UUID, Role> entry : game.getRoles().entrySet()) {
            Role role = entry.getValue();
            JiahaoTeamWinRules.Kind kind = role == null ? null : JiahaoTeamWinRules.Kind.of(role.identifier());
            if (kind == null) {
                continue;
            }
            PlayerEntity player = world.getPlayerByUuid(entry.getKey());
            boolean alive = GameFunctions.isPlayerPlayingAndAlive(player);
            members.add(new JiahaoTeamWinRules.Member(
                    entry.getKey(),
                    kind,
                    player instanceof ServerPlayerEntity,
                    alive,
                    alive && SwallowedPlayerComponent.isPlayerSwallowed(player)
            ));
        }
        return members;
    }

    private static @Nullable ServerPlayerEntity player(ServerWorld world, UUID id) {
        return world.getPlayerByUuid(id) instanceof ServerPlayerEntity player ? player : null;
    }
}
