package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Who the Sack Ghost's powers and the ghost arts can touch. Two questions, never mixed:
 * <ul>
 * <li>{@link #roleEnemy}: the role's own powers (erosion, soul devour, realm melee, pressure, gun warning, the target
 * line). It reads the ghost's side: an enemy is anyone whose effective faction is not the killers'.</li>
 * <li>{@link #artTarget}: a ghost art, for whoever holds it (iron rule: an item never reads its holder's role). Only
 * the pairwise faction protection every any-holder item asks decides.</li>
 * </ul>
 * Both want another connected player of the same world who is playing, alive, no spectator or creative, no active
 * Wraith and not swallowed by the Taotie.
 *
 * 布袋鬼的能力与诡物能作用于谁。两个问题，互不混用：{@link #roleEnemy} 用于职业自身的能力（侵蚀、魂噬、里世界近战、压迫、枪械警示、
 * 目标行），它读取布袋鬼一方：有效阵营不是杀手的人都是敌人；{@link #artTarget} 用于诡物，谁持有都一样（铁令：物品从不读取持有者的职业），
 * 只由每件任意持有者物品都会询问的成对阵营保护决定。两者都要求目标是同一世界中另一名在线、在局、存活、非旁观非创造、不是激活冤魂、
 * 也没有被饕餮吞下的玩家。
 */
public final class SackGhostTargets {
    /**
     * Player-affect action of the role's own powers, all area or passive: never a "direct" skill.
     * 职业自身能力的玩家影响行为，全部是范围或被动效果：不是“单体”技能。
     */
    public static final Identifier HAUNT_ACTION_ID = SparkDLC.id("sack_ghost_haunt");
    /** Player-affect action of an area art (Veil, Push, Effigy, Echo, Wail). / 范围诡物的玩家影响行为。 */
    public static final Identifier ART_ACTION_ID = SparkDLC.id("ghost_art");
    /**
     * Player-affect action of an art that picks one player (Parasite, Seize): classified as a direct single-target
     * skill, so the policies that refuse only those (a camouflaged Stowaway) answer it.
     * 点选单个玩家的诡物（寄生、夺魄）的玩家影响行为：归类为单体技能，因此只拒绝单体技能的策略（伪装中的偷渡者）会对它作答。
     */
    public static final Identifier ART_DIRECT_ACTION_ID =
            SparkFactionApi.directPlayerSkill(SparkDLC.id("ghost_art_direct"));

    private SackGhostTargets() {
    }

    /** The action id an art asks the faction core with. / 诡物询问阵营核心时所用的行为 id。 */
    public static Identifier artActionId(GhostArt art) {
        return art.singleTarget() ? ART_DIRECT_ACTION_ID : ART_ACTION_ID;
    }

    /**
     * Whether {@code target} is an enemy the Sack Ghost's own powers reach: a round participant (see the class note),
     * not of the killers' effective faction (Remilia's servant counts as a killer), and not protected from the ghost
     * by a player-affect policy.
     * {@code target} 是否是布袋鬼自身能力可及的敌人：对局参与者（见类说明）、有效阵营不是杀手（蕾米莉亚的仆从算杀手），且没有被玩家
     * 影响策略保护而免受布袋鬼影响。
     */
    public static boolean roleEnemy(ServerPlayerEntity ghost, @Nullable ServerPlayerEntity target,
                                    GameWorldComponent game) {
        return participant(ghost, target, game)
                && !FactionIds.KILLER.equals(SparkFactionApi.resolveEffectiveFaction(target, game))
                && SparkFactionApi.canAffectPlayer(ghost, target, HAUNT_ACTION_ID, game);
    }

    /**
     * Whether an area art used by {@code holder} reaches {@code target}; the holder's role is never read.
     * {@code holder} 使用的范围诡物是否作用于 {@code target}；从不读取持有者的职业。
     */
    public static boolean artTarget(ServerPlayerEntity holder, @Nullable ServerPlayerEntity target,
                                    GameWorldComponent game) {
        return artTarget(holder, target, game, ART_ACTION_ID);
    }

    /** {@link #artTarget(ServerPlayerEntity, ServerPlayerEntity, GameWorldComponent)} for one art. / 针对某种诡物的版本。 */
    public static boolean artTarget(ServerPlayerEntity holder, @Nullable ServerPlayerEntity target,
                                    GameWorldComponent game, GhostArt art) {
        return artTarget(holder, target, game, artActionId(art));
    }

    private static boolean artTarget(ServerPlayerEntity holder, @Nullable ServerPlayerEntity target,
                                     GameWorldComponent game, Identifier actionId) {
        return participant(holder, target, game) && SparkFactionApi.allowsPlayerAction(holder, target, actionId);
    }

    /**
     * Another connected player of the actor's world who takes part in the round: playing and alive, no spectator or
     * creative, no active Wraith, with a role, and not swallowed.
     * 与行为者同一世界的另一名在线对局参与者：在局且存活、非旁观非创造、不是激活冤魂、有职业，且没有被吞下。
     */
    public static boolean participant(ServerPlayerEntity actor, @Nullable ServerPlayerEntity target,
                                      GameWorldComponent game) {
        return target != null && target != actor && target.getWorld() == actor.getWorld()
                && RoundParticipants.CONNECTED_ROLE_HOLDER.test(target, game)
                && !NoellesTaotieSeekerBridge.isSwallowed(target);
    }
}
