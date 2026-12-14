package dev.caecorthus.sparkdlc.role.special.vengefulspirit;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;

/**
 * The Vengeful Spirit (怨灵, owner 2026-12-13): a role of the Rain-Prayer Village mode only
 * ({@code gamemode.rainvillage}), on the Vengeful Souls' side next to the one Sack Ghost. Never dealt by a draw (the
 * appearance condition is false and it is a special role); only the mode hands it out. Built like the Operator:
 * neither innocent nor killer, so it brings neither the innocent-kill punishments nor Wathe's kill income, killer
 * shop and killer channel; no mood, so no sanity and no tasks; unlimited sprint; it sees the timer. It has no skill,
 * no item and no shop yet: the owner adds its mechanics later.
 * 怨灵（所有者 2026-12-13）：仅属于祈雨村模式（{@code gamemode.rainvillage}）的身份，与唯一的布袋鬼同属怨魂阵营。任何抽取都不会
 * 发到它（出现条件恒为 false，且属于特殊身份），只由该模式发放。构造与干员相同：既非平民也非杀手，因此既不触发误杀惩罚，也不带来
 * Wathe 的击杀收入、杀手商店与杀手频道；没有情绪，因而没有理智与任务；体力无限；可以看到计时。它目前没有技能、物品与商店：
 * 机制由所有者日后添加。
 */
public final class VengefulSpiritRole {
    /**
     * An ashen violet. At least CIEDE2000 ΔE 10 from every other role of the game (the rule of
     * {@code docs/roles/CONTEXT.md}): 12.0 from the nearest, Koko, when it was chosen (2026-12-13).
     * 灰紫色。与游戏中其他所有身份的 CIEDE2000 色差均不小于 10（{@code docs/roles/CONTEXT.md} 中的规则）：选定时（2026-12-13）
     * 与最近的泽渡可可相差 12.0。
     */
    private static final int COLOR = 0xBCA8BC;
    /** Wathe's value for a sprint that never runs out. / Wathe 中表示冲刺永不耗尽的数值。 */
    private static final int UNLIMITED_SPRINT = -1;
    public static final Role ROLE = new Role(
            SparkDLC.id("vengeful_spirit"),
            COLOR,
            false,
            false,
            Role.MoodType.NONE,
            UNLIMITED_SPRINT,
            true,
            context -> false
    );

    private VengefulSpiritRole() {
    }
}
