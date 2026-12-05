package dev.caecorthus.sparkdlc.role.special.operator;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;

/**
 * The Operator (干员): the one role of the team fight mode ({@code gamemode.teamfight}), whose win follows the
 * player's team. Never dealt by a draw (the appearance condition is false and it is a special role); only the mode
 * hands it out. Neither innocent nor killer on purpose: an innocent victim would add round time and bring the
 * innocent-kill punishments, a killer would get Wathe's kill income and the killer channel. No mood, so no sanity
 * and no tasks; unlimited sprint, as Wathe's killers have (owner 2026-12-05: "无限体力 + 无理智"); it sees the timer.
 * 干员：团队战模式（{@code gamemode.teamfight}）的唯一身份，胜负跟随玩家所在的队伍。任何抽取都不会发到它（出现条件恒为 false，且属于
 * 特殊身份），只由该模式发放。有意既非平民也非杀手：平民受害者会增加对局时间并触发误杀惩罚，杀手则会得到 Wathe 的击杀收入与杀手频道。
 * 没有情绪，因而没有理智与任务；体力无限，与 Wathe 的杀手相同（所有者 2026-12-05：“无限体力 + 无理智”）；可以看到计时。
 */
public final class OperatorRole {
    private static final int COLOR = 0x6FA8DC;
    /** Wathe's value for a sprint that never runs out. / Wathe 中表示冲刺永不耗尽的数值。 */
    private static final int UNLIMITED_SPRINT = -1;
    public static final Role ROLE = new Role(
            SparkDLC.id("operator"),
            COLOR,
            false,
            false,
            Role.MoodType.NONE,
            UNLIMITED_SPRINT,
            true,
            context -> false
    );

    private OperatorRole() {
    }
}
