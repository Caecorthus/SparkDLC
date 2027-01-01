package dev.caecorthus.sparkdlc.role.civilian.conductor;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesRoleIds;
import dev.caecorthus.sparkdlc.role.ActiveSkillGate;
import dev.doctor4t.wathe.api.Role;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Rules of the Conductor's door control (owner 2026-12-09, "列车长 加强"). The Conductor is a NoellesRoles role
 * ({@code noellesroles:conductor}); this skill is the mod's addition to it. One skill with two variants: the shared
 * ability key (G) forces every door of the train open, Role Skill 2 (N) forces them shut, steel train doors ("铁门")
 * included and whatever their lock or jam; a door a crowbar already broke is out of the Conductor's hands. For the
 * 20 s the control lasts nobody can do anything to a door (open, close, lock, jam, pry, repair, chop down). 120 s
 * cooldown, shared by both variants and counted from the cast; a 30 s opening cooldown is set at role assignment. Every
 * number and every pure decision is here, so they
 * can be tested without a round. Safe on both sides.
 * 列车长车门控制的规则（所有者 2026-12-09，“列车长 加强”）。列车长是 NoellesRoles 的职业（{@code noellesroles:conductor}），
 * 这个技能是本模组给它加的。一个技能两种用法：共享技能键（G）强行打开全车的门，职业技能 2（N）强行关上，包含钢制车厢门
 * （“铁门”），不管门有没有锁或被卡住；已经被撬棍破坏的门不归列车长管。控制持续的 20 秒里，任何人都不能对门做任何事（开、关、
 * 锁、卡、撬、修、拆）。冷却 120 秒，两种用法共用，自施放起算；分配职业时带 30 秒开局冷却。全部数值与纯判定都在这里，无需对局即可测试。两端可用。
 */
public final class ConductorRules {
    /** Forced-cooldown store id and replay skill id. / 强制冷却存储 id 与回放技能 id。 */
    public static final Identifier DOOR_CONTROL_SKILL_ID = SparkDLC.id("conductor_door_control");
    /** "持续20s". */
    public static final int DOOR_CONTROL_TICKS = 20 * 20;
    /** "冷却120s", counted from the cast. / 自施放起算。 */
    public static final int DOOR_CONTROL_COOLDOWN_TICKS = 120 * 20;
    /** Opening cooldown set at role assignment: the skill is ready 30 s after the round starts. / 分配职业时设定的开局冷却：开局 30 秒后就绪。 */
    public static final int OPENING_COOLDOWN_TICKS = 30 * 20;
    /** NoellesRoles' own identity colour of the Conductor (#FFCD54). / NoellesRoles 的列车长身份色。 */
    public static final int ROLE_COLOR = 0xFFCD54;

    private ConductorRules() {
    }

    /** What the running control holds every door to. / 当前控制让所有门保持的状态。 */
    public enum DoorMode {
        NONE, OPEN, CLOSED;

        private static final DoorMode[] VALUES = values();

        /** Tolerant wire decoding: an unknown ordinal reads as no control. / 宽容的线路解码：未知序号读作没有控制。 */
        public static DoorMode byOrdinal(int ordinal) {
            return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : NONE;
        }

        public static DoorMode of(boolean open) {
            return open ? OPEN : CLOSED;
        }
    }

    public static boolean isConductorId(@Nullable Identifier roleId) {
        return NoellesRoleIds.CONDUCTOR.equals(roleId);
    }

    /** The raw role only: neither the Black Raven's disguise nor the Coroner's gets the skill. / 只看真实职业：黑鸦与验尸官的伪装都得不到这个技能。 */
    public static boolean isConductor(@Nullable Role role) {
        return role != null && isConductorId(role.identifier());
    }

    /** Outcome of a door-control request. / 车门控制请求的结果。 */
    public enum Verdict {
        /** Start the control and the cooldown. / 开始控制并进入冷却。 */
        START,
        /** Refused silently; costs nothing. / 静默拒绝，不消耗任何东西。 */
        REFUSE,
        /** Still cooling down; the player is told how long. / 仍在冷却，提示剩余时间。 */
        COOLING_DOWN,
        /** Another control is still running; the player is told. / 已有一次控制在进行，给出提示。 */
        BUSY,
        /** Refused by Grand Witch Fear; the player is told why. / 被大魔女恐惧拒绝，并提示原因。 */
        FEARED
    }

    /**
     * The gate, in order (the Maid Sakuya's set, plus the NoellesRoles silence): the real Conductor in an ACTIVE round,
     * playing, alive and no spectator, not swallowed, not stunned, not role-skill blocked, not silenced; then the
     * cooldown with its hint; then a control already running (another Conductor's: one's own is still cooling down);
     * Fear last, so its message appears only when the skill would otherwise fire.
     * 门槛，按顺序（与女仆长咲夜相同，另加 NoellesRoles 的沉默）：ACTIVE 回合中的真实列车长，在局存活且不是旁观者，未被吞下、未被
     * 眩晕、未被职业技能封锁、未被沉默；然后是冷却及其提示；然后是已有控制在进行（只可能是另一名列车长的：自己的还在冷却）；恐惧
     * 最后检查，使其提示只在本可生效时出现。
     */
    public static Verdict verdict(boolean conductor, boolean roundActive, boolean playingAndAlive, boolean swallowed,
                                  boolean stunned, boolean roleSkillBlocked, boolean silenced, boolean ready,
                                  boolean controlRunning, boolean feared) {
        ActiveSkillGate gate = ActiveSkillGate.of(conductor, roundActive, playingAndAlive, swallowed,
                stunned, roleSkillBlocked, ready, feared);
        return verdict(gate, silenced, controlRunning);
    }

    static Verdict verdict(ActiveSkillGate gate, boolean silenced, boolean controlRunning) {
        if (!gate.eligible() || silenced) {
            return Verdict.REFUSE;
        }
        if (!gate.ready()) {
            return Verdict.COOLING_DOWN;
        }
        if (controlRunning) {
            return Verdict.BUSY;
        }
        return gate.feared() ? Verdict.FEARED : Verdict.START;
    }

    /** The ready tick after a cast at {@code now}; never earlier than a forced one. / 在 now 施放后的就绪刻；绝不早于强制冷却。 */
    public static long readyTickAfterCast(long now, long currentReadyTick) {
        return Math.max(currentReadyTick, now + DOOR_CONTROL_COOLDOWN_TICKS);
    }

    /**
     * Whether the control moves this door now: never a door a crowbar broke ("已经被撬棍破坏的门无法被列车长控制"),
     * and only one that is not already as the mode wants it.
     * 控制此刻是否要动这扇门：被撬棍破坏的门永远不动（“已经被撬棍破坏的门无法被列车长控制”），并且只动状态与要求不符的门。
     */
    public static boolean shouldToggle(DoorMode mode, boolean open, boolean blasted) {
        return mode != DoorMode.NONE && !blasted && open != (mode == DoorMode.OPEN);
    }

    /**
     * Whether a door interaction is refused: any while a control runs, for everyone but a creative player (map makers;
     * Wathe lets them through every lock too).
     * 是否拒绝一次对门的交互：控制期间一律拒绝，创造模式玩家除外（地图作者；Wathe 的所有门锁也都放行他们）。
     */
    public static boolean blocksInteraction(DoorMode mode, boolean creative) {
        return mode != DoorMode.NONE && !creative;
    }
}
