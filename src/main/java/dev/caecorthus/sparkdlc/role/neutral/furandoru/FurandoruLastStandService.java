/*
 * Derived from StarRailExpress GhostRoleData (startFuranLastStand) at commit eaabe9d (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.furandoru;

import dev.caecorthus.sparkdlc.faction.api.FactionCategory;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.neutral.fiend.FiendParticipation;
import dev.caecorthus.sparkdlc.round.settlement.SettlementExclusions;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The Devil's Sister's passive 2 (owner text: "当场上只剩下你与另一个阵营（不含中立）的时候，时间将会缩短为90s，你将会发光60s"),
 * once a round ({@link FurandoruWorldComponent}). Asked every server tick of an ACTIVE round until it happens: a living
 * sister whose role skills are not blocked ({@code SparkTraitsApi.isRoleSkillBlocked}, StarRailExpress's
 * {@code isSkillAvailable} / skill-ban guards), and the other living players, neutrals not counted, all on one side
 * ({@link FurandoruRules#lastStand}, sides by {@link FurandoruRules#side} from the effective faction, so a Wraith, a
 * trait flip or a Rival Blades choice counts as what it is now). Then, once: the round clock is cut to 90 s when it
 * shows more, every living sister gets vanilla Glowing for 60 s (seen by everyone, as the Lone Walker's), one line is
 * sent to every player's chat and the replay records {@link FurandoruRules#LAST_STAND_EVENT} with the sister who
 * triggered it. StarRailExpress's wind-charge handout and music are not ported (owner); since 2026-12-12 the owner's
 * own track plays for everyone once the clock is cut (the synced {@link FurandoruWorldComponent} flag, client
 * {@code FurandoruClockMusic}), until the round ends. Counted like her win: playing
 * and alive whatever the game mode (a player a Taotie swallowed or a Rift Gate holds is alive in spectator mode and
 * still counts), not excluded from settlement, not a dormant Fiend.
 * 恶魔之妹的被动 2（所有者原文：“当场上只剩下你与另一个阵营（不含中立）的时候，时间将会缩短为90s，你将会发光60s”），每局一次
 * （{@link FurandoruWorldComponent}）。在 ACTIVE 对局的每个服务端 tick 询问，直到发生：存在一名职业技能未被封锁的存活恶魔之妹
 * （{@code SparkTraitsApi.isRoleSkillBlocked}，对应 StarRailExpress 的 {@code isSkillAvailable} / 技能禁用判定），且其余存活玩家
 * （不含中立）同属一方（{@link FurandoruRules#lastStand}，阵营由 {@link FurandoruRules#side} 按生效阵营给出，因此冤魂、词条翻转或
 * 对立双刃的选择都按当前身份计）。随后只执行一次：倒计时多于 90 秒时缩短为 90 秒，每名存活的恶魔之妹获得 60 秒原版发光（所有人
 * 可见，与孤行者相同），向每名玩家的聊天栏发送一行文字，回放以触发的那名恶魔之妹记录 {@link FurandoruRules#LAST_STAND_EVENT}。
 * StarRailExpress 的风弹发放与音乐没有移植（所有者）；自 2026-12-12 起，倒计时缩短后所有人都会听到所有者提供的音轨（同步的
 * {@link FurandoruWorldComponent} 标记，客户端 {@code FurandoruClockMusic}），直到回合结束。计数方式与她的胜利相同：在局中存活，不看游戏模式（被饕餮吞下或被裂隙门
 * 留住的玩家以旁观模式活着，照样计入）、未被结算排除、不是休眠魔人。
 */
public final class FurandoruLastStandService {
    private static boolean registered;

    private FurandoruLastStandService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // A fresh round, and a finished one: the once-a-round mark is dropped at both boundaries.
        // 新的一局与结束的一局：两个边界都清掉“每局一次”的标记。
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> clear(world));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> clear(world));
        ServerTickEvents.END_WORLD_TICK.register(FurandoruLastStandService::tick);
    }

    private static void clear(World world) {
        if (world instanceof ServerWorld serverWorld) {
            FurandoruWorldComponent.KEY.get(serverWorld).clear();
        }
    }

    static void tick(ServerWorld world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        FurandoruWorldComponent round = FurandoruWorldComponent.KEY.get(world);
        if (round.lastStand()) {
            return;
        }
        // Sisters first: without one (nearly every round) nobody's faction is resolved.
        // 先找恶魔之妹：没有她（几乎每一局）就不解析任何人的阵营。
        List<ServerPlayerEntity> sisters = new ArrayList<>();
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (FurandoruRules.isFurandoru(game.getRole(player)) && counts(player)) {
                sisters.add(player);
            }
        }
        if (sisters.isEmpty()) {
            return;
        }
        boolean finalMoment = SparkTraitsApi.isFinalMomentActive(world);
        boolean finalMomentLooseEndAlive = false;
        Set<Identifier> sides = new HashSet<>();
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (finalMoment && counts(player) && SparkTraitsApi.isFinalMomentLooseEnd(player)) {
                finalMomentLooseEndAlive = true;
            }
            if (!counts(player) || FurandoruRules.isFurandoru(game.getRole(player))
                    || SettlementExclusions.isExcluded(game, player.getUuid())
                    || FiendParticipation.isDormantFiend(player)) {
                continue;
            }
            Identifier side = sideOf(player, game);
            if (side != null) {
                sides.add(side);
            }
        }
        if (!FurandoruRules.lastStandMayStart(finalMoment, finalMomentLooseEndAlive)
                || !FurandoruRules.lastStand(sides.size())) {
            // Never while Last Stand's Final Moment decides: it would cut the moment's own clock (owner: the Final
            // Moment comes first). / 背水一战的终局时刻裁定期间绝不触发：否则会缩短它自己的倒计时（所有者：终局时刻优先）。
            return;
        }
        ServerPlayerEntity trigger = null;
        for (ServerPlayerEntity sister : sisters) {
            if (!SparkTraitsApi.isRoleSkillBlocked(sister)) {
                trigger = sister;
                break;
            }
        }
        if (trigger == null || !round.startLastStand()) {
            return;
        }
        GameTimeComponent clock = GameTimeComponent.KEY.get(world);
        int left = clock.getTime();
        int cut = FurandoruRules.lastStandClock(left);
        if (cut != left) {
            clock.setTime(cut);
        }
        for (ServerPlayerEntity sister : sisters) {
            // Vanilla Glowing: the outline every client draws, through walls. / 原版发光：每个客户端都会画出的轮廓，可穿墙。
            sister.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING,
                    FurandoruRules.LAST_STAND_GLOW_TICKS, 0, false, false));
        }
        Text line = Text.translatable(FurandoruRules.LAST_STAND_MESSAGE_KEY).formatted(Formatting.GOLD, Formatting.BOLD);
        for (ServerPlayerEntity viewer : world.getPlayers()) {
            viewer.sendMessage(line, false);
        }
        GameRecordManager.recordGlobalEvent(world, FurandoruRules.LAST_STAND_EVENT, trigger, null);
    }

    /**
     * Alive in the round, whatever the game mode: a swallowed player and a Rift Gate occupant are in spectator mode
     * and alive, and dropping them would cut the clock while their side is still there.
     * 在局中存活，不看游戏模式：被吞下的玩家与裂隙门内的玩家处于旁观模式却仍然活着，漏掉他们会在其阵营仍在场时缩短倒计时。
     */
    private static boolean counts(ServerPlayerEntity player) {
        return GameFunctions.isPlayerPlayingAndAlive(player);
    }

    /** The side {@code player} counts as now, null for a neutral. / {@code player} 此刻所属的一方，中立返回 null。 */
    private static @Nullable Identifier sideOf(ServerPlayerEntity player, GameWorldComponent game) {
        Identifier effective = SparkFactionApi.resolveEffectiveFaction(player, game);
        FactionCategory bucket = SparkFactionApi.factionCategory(game.getRole(player));
        Identifier bucketId = bucket == FactionCategory.CIVILIAN ? FactionIds.CIVILIAN
                : bucket == FactionCategory.KILLER ? FactionIds.KILLER : null;
        return FurandoruRules.side(effective, SparkFactionApi.isThirdFaction(effective), bucketId);
    }
}
