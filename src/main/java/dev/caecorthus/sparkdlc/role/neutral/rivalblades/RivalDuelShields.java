package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.health.LethalOverflow;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.role.special.wraith.conversion.WraithRoomDestination;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.config.datapack.RoomConfig;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * The Rival Blades' shields and the duel's protection from every other death: one death-saver, a
 * {@code KillPlayer.BEFORE} listener in its own phase before the default one (so the duel answers a duellist's death
 * before any trait or role saver), and a second phase after it for a winner's shields (so other protections answer
 * first). A shield is no {@code Protections} shield: the blow lands, and the death it causes
 * costs a shield instead (lead's call 2026-12-08).
 * <ul>
 *   <li>DUELING, killed by the rival (the attacker of {@link DeathCause#of}, so a wound's bleed-out counts for the
 *   rival too): one shield breaks, the body pool is refilled to its (×1.5) maxima and the death is cancelled. A pool
 *   kill whose lethal hit went past zero on a vital part ({@link BodyHealthComponent#lastLethalOverflow}) keeps
 *   breaking shields while what is left of the overflow empties that part's maximum again, and the rest lands on the
 *   refilled part (StarRailExpress's one long health bar). A classic or outright kill costs exactly one. Without
 *   shields enough, the death goes through.</li>
 *   <li>DUELING, any other death ("宿敌未死前你不会被强制击杀"): cancelled for free, except a terminal death reason
 *   ({@code SparkTraitsApi.isTerminalDeathReason}, the out-of-combat drain among them) and a forced kill (which
 *   ignores every {@code BEFORE} answer). A fall off the train is a rescue instead: the room spawn
 *   ({@link WraithRoomDestination}), one shield (free at none), the pool refilled.</li>
 *   <li>After the duel, the winner's shields (1, +1 for the civilian or neutral choice) each save one death the same
 *   way, the pool refilled when it covers him; with none the death goes through. A bleed-out is not saved (owner
 *   2026-12-03: shields never answer a bleed-out), nor the 小脑 punishment ({@code wathe:shot_innocent}).</li>
 * </ul>
 * Every broken shield: an action-bar line, Wathe's psycho-armour sound and the {@code EVENT_SHIELD_BREAK} screen cue
 * to the victim.
 *
 * 对立双刃的护盾，以及决斗对其他一切死亡的保护：一个死亡拯救，即位于默认阶段之前的自有阶段中的 {@code KillPlayer.BEFORE} 监听
 * （因此决斗先于任何词条或职业的拯救回应决斗者的死亡），胜者的护盾则在默认阶段之后的第二个阶段回应（让其他保护先回应）。护盾不是 {@code Protections} 护盾：攻击照常落下，由它造成的死亡改为消耗
 * 一层护盾（负责人 2026-12-08 的决定）。
 * <ul>
 *   <li>决斗中、被宿敌杀死（{@link DeathCause#of} 的攻击者，因此伤口导致的流血致死也算宿敌的）：碎一层护盾，部位血量池回满到其
 *   （×1.5）上限，取消死亡。致死一击在要害部位上越过零点的血量池击杀（{@link BodyHealthComponent#lastLethalOverflow}），只要剩余的
 *   溢出仍能再次清空该部位上限就继续碎盾，余下部分落在回满的部位上（StarRailExpress 的一整条长血条）。原模式或直接击杀恰好消耗一层。
 *   护盾不够时死亡照常发生。</li>
 *   <li>决斗中、其他任何死亡（“宿敌未死前你不会被强制击杀”）：免费取消，终结死因（{@code SparkTraitsApi.isTerminalDeathReason}，
 *   脱战惩罚也在其中）与强制击杀（它无视所有 {@code BEFORE} 回答）除外。坠出列车改为救回：房间出生点（{@link WraithRoomDestination}），
 *   一层护盾（没有护盾时免费），血量池回满。</li>
 *   <li>决斗之后，胜者的护盾（1 层，选平民或中立再 +1）以同样方式每层救一次死亡，血量池覆盖他时回满；没有护盾时死亡照常发生。
 *   流血致死不救（所有者 2026-12-03：护盾绝不回应流血致死），小脑惩罚（{@code wathe:shot_innocent}）也不救。</li>
 * </ul>
 * 每碎一层护盾：动作栏提示、Wathe 疯魔护甲音效，并向受害者发送 {@code EVENT_SHIELD_BREAK} 屏幕提示。
 */
public final class RivalDuelShields {
    /**
     * The saver's own phase of {@code KillPlayer.BEFORE}, before the default one. / 该拯救在 {@code KillPlayer.BEFORE}
     * 中的自有阶段，排在默认阶段之前。
     */
    static final Identifier SAVER_PHASE = SparkDLC.id("rival_blades_shields");
    /**
     * The winner's shields answer after the default phase, so the classic hooks of other protections (Guardian Angel,
     * Pig God, Ninja, Stands Firm…) are asked first, as they are at {@code Attacks.strike} in health mode; a DUELING
     * duellist is always on the pool, so his saver stays early. / 胜者的护盾在默认阶段之后回应，让其他保护（守护天使、
     * 猪神、忍者、立场坚定……）的经典钩子先被询问，与血量模式下 {@code Attacks.strike} 的顺序一致；决斗中的决斗者总在血量池上，
     * 其拯救仍在前面。
     */
    static final Identifier WINNER_PHASE = SparkDLC.id("rival_blades_winner_shields");
    static final String SHIELD_BREAK_KEY = "message.sparkdlc.rival_blades.shield_break";
    static final String RESCUED_KEY = "message.sparkdlc.rival_blades.rescued";

    private static boolean registered;

    private RivalDuelShields() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        KillPlayer.BEFORE.addPhaseOrdering(SAVER_PHASE, Event.DEFAULT_PHASE);
        KillPlayer.BEFORE.addPhaseOrdering(Event.DEFAULT_PHASE, WINNER_PHASE);
        KillPlayer.BEFORE.register(SAVER_PHASE, (victim, killer, reason) -> beforeKill(victim, killer, reason, true));
        KillPlayer.BEFORE.register(WINNER_PHASE, (victim, killer, reason) -> beforeKill(victim, killer, reason, false));
    }

    /**
     * {@code duelPhase}: the early call answers DUELING rows only, the late one only the winners'.
     * {@code duelPhase}：前面的调用只回应决斗中的行，后面的只回应胜者的行。
     */
    static @Nullable KillPlayer.KillResult beforeKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                                      Identifier reason, boolean duelPhase) {
        Duellist row = RivalDuelWorldComponent.entry(victim);
        if (row == null || row.dueling() != duelPhase || reason == null || !GameFunctions.isPlayerPlayingAndAlive(victim)
                || SparkTraitsApi.isTerminalDeathReason(reason)
                // A leaver's death (Wathe's ESCAPED kill) is never saved. / 离开者的死亡（Wathe 的 ESCAPED 击杀）从不拯救。
                || GameConstants.DeathReasons.ESCAPED.equals(reason)) {
            return null;
        }
        RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(victim);
        if (isTrainHazard(reason)) {
            return rescue(victim, row, state, row.dueling());
        }
        DeathCause cause = DeathCause.of(victim, reason);
        if (row.dueling()) {
            ServerPlayerEntity attacker = cause.attacker() != null ? cause.attacker() : killer;
            if (attacker == null || !attacker.getUuid().equals(row.rival())) {
                // "宿敌未死前你不会被强制击杀": no one but the rival kills a duellist. / 除宿敌外无人能杀死决斗者。
                return KillPlayer.KillResult.cancel();
            }
            RivalDuelService.markCombat(victim, attacker);
            return spendForDeath(victim, state);
        }
        if (cause.ofCondition() || GameConstants.DeathReasons.SHOT_INNOCENT.equals(reason)) {
            return null;
        }
        return spendForDeath(victim, state);
    }

    /** Wathe's deaths of the train itself (falling off, drowning). / Wathe 列车本身造成的死亡（坠车、溺水）。 */
    static boolean isTrainHazard(Identifier reason) {
        return GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(reason)
                || GameConstants.DeathReasons.DROWNED.equals(reason);
    }

    /**
     * Spends the shields this death costs, refills the pool and cancels; null (the death goes through) when the shields
     * are not enough. / 消耗这次死亡所需的护盾、回满血量池并取消死亡；护盾不够时返回 null（死亡照常发生）。
     */
    private static @Nullable KillPlayer.KillResult spendForDeath(ServerPlayerEntity victim,
                                                                 RivalBladesPlayerComponent state) {
        int shields = state.shields();
        if (shields <= 0) {
            return null;
        }
        BodyHealthComponent pool = BodyHealthComponent.KEY.get(victim);
        boolean covered = BodyPoolCoverage.covers(victim);
        int[] refill = pool.maxSnapshot();
        LethalOverflow overflow = covered ? pool.lastLethalOverflow() : null;
        int cost = 1;
        if (overflow != null) {
            int partMax = refill[overflow.part().ordinal()];
            int[] outcome = overflowCost(overflow.points(), partMax, shields);
            if (outcome == null) {
                // The blow is bigger than every shield: they are all gone, and so is he.
                // 这一击超过了全部护盾：护盾全碎，人也倒下。
                state.setShields(0);
                state.sync();
                breakFeedback(victim, shields, 0);
                return null;
            }
            cost = outcome[0];
            refill[overflow.part().ordinal()] = outcome[1];
        }
        state.setShields(shields - cost);
        state.sync();
        if (covered) {
            pool.restore(refill);
        }
        breakFeedback(victim, cost, shields - cost);
        return KillPlayer.KillResult.cancel();
    }

    /**
     * Pure: the shields a lethal pool hit costs and the health left on the struck part, given the points the hit went
     * past zero, that part's maximum and the shields held: the first shield refills the part, each further shield
     * answers one more full maximum of overflow, and what is left lands on the refilled part. Null when the shields are
     * not enough. / 纯规则：给定越过零点的点数、该部位上限与所持护盾，一次致死的血量池受击所消耗的护盾与受击部位剩余的血量：
     * 第一层护盾使该部位回满，之后每层护盾抵消一整个上限的溢出，余下部分落在回满的部位上。护盾不够时为 null。
     */
    public static int @Nullable [] overflowCost(int overflowPoints, int partMax, int shields) {
        if (shields <= 0 || partMax <= 0) {
            return null;
        }
        int cost = 1;
        int rest = Math.max(0, overflowPoints);
        while (rest >= partMax) {
            if (cost >= shields) {
                return null;
            }
            cost++;
            rest -= partMax;
        }
        return new int[]{cost, partMax - rest};
    }

    /**
     * A fall off the train (or drowning) of a duellist or a winner: back to the room spawn (else beside the rival),
     * one shield (free while DUELING with none), the pool refilled, the death cancelled. A winner with no shield, or
     * nowhere to go, dies. / 决斗者或胜者坠出列车（或溺水）：回到房间出生点（否则到宿敌身边），消耗一层护盾（决斗中没有护盾时免费），
     * 血量池回满，取消死亡。没有护盾的胜者或无处可去时照常死亡。
     */
    private static @Nullable KillPlayer.KillResult rescue(ServerPlayerEntity victim, Duellist row,
                                                          RivalBladesPlayerComponent state, boolean freeAtNone) {
        int shields = state.shields();
        if (shields <= 0 && !freeAtNone) {
            return null;
        }
        if (!moveToSafety(victim, row)) {
            return null;
        }
        int cost = shields > 0 ? RivalBladesRules.FALL_SHIELD_COST : 0;
        if (cost > 0) {
            state.setShields(shields - cost);
            state.sync();
            breakFeedback(victim, cost, shields - cost);
        }
        BodyHealthComponent pool = BodyHealthComponent.KEY.get(victim);
        if (BodyPoolCoverage.covers(victim)) {
            pool.restore(pool.maxSnapshot());
        }
        victim.extinguish();
        victim.sendMessage(Text.translatable(RESCUED_KEY, state.shields()).formatted(Formatting.AQUA), false);
        return KillPlayer.KillResult.cancel();
    }

    private static boolean moveToSafety(ServerPlayerEntity victim, Duellist row) {
        victim.stopRiding();
        RoomConfig.SpawnPoint spawn = WraithRoomDestination.resolve(victim);
        if (spawn != null) {
            WraithRoomDestination.placeInRoom(victim, spawn);
            return true;
        }
        // No room on this map (legacy maps): beside the rival, when the rival stands above the fall line.
        // 本地图没有房间（旧地图）：到宿敌身边，前提是宿敌站在坠落线之上。
        ServerPlayerEntity rival = row.rival() == null ? null
                : victim.getServer().getPlayerManager().getPlayer(row.rival());
        Box playArea = MapVariablesWorldComponent.KEY.get(victim.getServerWorld()).getPlayArea();
        if (rival == null || rival == victim || !GameFunctions.isPlayerPlayingAndAlive(rival)
                || rival.getServerWorld() != victim.getServerWorld()
                || playArea != null && rival.getY() < playArea.minY) {
            return false;
        }
        Vec3d at = rival.getPos();
        victim.teleport(rival.getServerWorld(), at.x, at.y, at.z, Set.of(), victim.getYaw(), victim.getPitch());
        victim.setVelocity(Vec3d.ZERO);
        victim.velocityModified = true;
        victim.fallDistance = 0.0F;
        return true;
    }

    /**
     * {@code broken} shields just broke on {@code victim}, {@code left} remain: the action bar, Wathe's psycho-armour
     * sound and the screen cue. / {@code victim} 刚碎了 {@code broken} 层护盾，剩 {@code left} 层：动作栏、Wathe 疯魔护甲音效与屏幕提示。
     */
    static void breakFeedback(ServerPlayerEntity victim, int broken, int left) {
        if (broken <= 0) {
            return;
        }
        victim.sendMessage(Text.translatable(SHIELD_BREAK_KEY, broken, left).formatted(Formatting.YELLOW), true);
        victim.playSoundToPlayer(WatheSounds.ITEM_PSYCHO_ARMOUR, SoundCategory.MASTER, 4.0F, 1.0F);
        RivalBladesPresentation.shieldBreak(victim, Math.min(1.0F, 0.4F + 0.2F * broken));
    }
}
