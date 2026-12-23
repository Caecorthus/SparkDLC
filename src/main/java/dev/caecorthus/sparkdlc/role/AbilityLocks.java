package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesSilenceBridge;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunnedPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaGrappleService;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Named "this player can't act right now" locks. Each ability passes the exact set it honours; the sets differ on
 * purpose (which ability ignores which lock is a gameplay rule), so there is no default set.
 * 具名的“此刻不能行动”锁。每个能力传入它遵守的确切集合；各集合有意不同（哪个能力无视哪种锁属于玩法规则），因此没有默认集合。
 */
public final class AbilityLocks {
    /**
     * Engineer stun, the trait role-skill block and a pending Last Stand: the Vulture's skateboard (refuses a ride
     * and ends one in progress) and Super Curse, and the Party Animal's summon.
     * 工程师定身、词条的职业技能封锁与待决的背水一战：秃鹫的滑板（拒绝上板并结束进行中的滑行）与超级骂，以及派对狂的召唤。
     */
    public static final Set<Lock> ROLE_SKILL = of(Lock.ENGINEER_STUN, Lock.ROLE_SKILL_BLOCK, Lock.LAST_STAND_PENDING);

    private static final Lock[] LOCKS = Lock.values();

    private AbilityLocks() {
    }

    /** Unmodifiable set of {@code locks}, for a caller's constant. / 由 {@code locks} 组成的不可变集合，供调用方作常量。 */
    public static Set<Lock> of(Lock first, Lock... rest) {
        return Collections.unmodifiableSet(EnumSet.of(first, rest));
    }

    /**
     * True when any lock in {@code locks} holds for {@code player}. Only the locks in the set are read.
     * {@code locks} 中任一锁对该玩家成立时为 true。只读取集合内的锁。
     */
    public static boolean isLocked(ServerPlayerEntity player, Set<Lock> locks) {
        for (Lock lock : LOCKS) {
            if (locks.contains(lock) && lock.holds.test(player)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Swallowed by a Taotie, stunned by a Control Expert, or role-skill-blocked by a trait (Last Escape, a silenced
     * effective killer). The other locks are payload or interaction guards that run before this code.
     * 被饕餮吞下、被控场专家眩晕，或被词条禁用职业技能（脱险、被沉默的有效杀手）。其余锁定是先于本代码运行的数据包
     * 或交互拦截。
     */
    public static boolean isControlled(PlayerEntity player) {
        return NoellesTaotieSeekerBridge.isSwallowed(player)
                || ControlExpertStun.isStunned(player)
                || SparkTraitsApi.isRoleSkillBlocked(player);
    }

    /**
     * Opt-in gate for living participants: unlike {@link #ROLE_SKILL}, NoellesRoles silence stops even non-killers.
     * Callers keep round state, any role requirement and Fear feedback separate so items need no role.
     * 存活参与者按需使用的门槛：与 {@link #ROLE_SKILL} 不同，NoellesRoles 沉默也拦截非杀手。
     * 对局状态、必要的职业限制和恐惧提示由调用方另行处理，物品不要求职业。
     */
    public static boolean passesHoldAndSilenceGate(ServerPlayerEntity player) {
        return GameFunctions.isPlayerPlayingAndAlive(player)
                && !player.isSpectator()
                && !GameFunctions.isPlayerSpectatingOrCreative(player)
                && !NoellesTaotieSeekerBridge.isSwallowed(player)
                && !NinjaGrappleService.isHeld(player)
                && !NoellesSilenceBridge.isSilenced(player)
                && !SparkTraitsApi.isRoleSkillBlocked(player);
    }

    public enum Lock {
        /** Engineer capture stun. / 工程师定身。 */
        ENGINEER_STUN(player -> EngineerStunnedPlayerComponent.KEY.get(player).isStunned()),
        /** Control Expert stun. / 控场专家眩晕。 */
        CONTROL_EXPERT_STUN(SparkRoleApi::isControlExpertStunned),
        /** Taotie head daze. / 饕餮眩晕。 */
        TAOTIE_DAZE(TaotieHeadDaze::isDazed),
        /** Swallowed by the NoellesRoles Taotie. / 被 NoellesRoles 饕餮吞下。 */
        SWALLOWED(SwallowedPlayerComponent::isPlayerSwallowed),
        /** Trait role-skill block (Last Escape, silenced killer ...). / 词条的职业技能封锁（脱险、被沉默的杀手等）。 */
        ROLE_SKILL_BLOCK(SparkTraitsApi::isRoleSkillBlocked),
        /** Trait killer-interaction block. / 词条的杀手交互封锁。 */
        KILLER_INTERACTION_BLOCK(SparkTraitsApi::isKillerInteractionBlocked),
        /** A pending Last Stand (trait). / 待决的背水一战（词条）。 */
        LAST_STAND_PENDING(SparkTraitsApi::isLastStandPending);

        private final Predicate<ServerPlayerEntity> holds;

        Lock(Predicate<ServerPlayerEntity> holds) {
            this.holds = holds;
        }
    }
}
