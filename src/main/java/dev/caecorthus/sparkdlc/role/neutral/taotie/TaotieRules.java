package dev.caecorthus.sparkdlc.role.neutral.taotie;

import dev.doctor4t.wathe.api.Role;
import org.jetbrains.annotations.Nullable;

/**
 * Pure rules of the reworked NoellesRoles Taotie (owner request 2026-12-13): the swallow cooldown that shrinks with
 * every swallow, no sanity drain inside a stomach, task pay and money visibility (the Pathogen model), and the
 * 本能透视 (instinct sight) shop row. The head launch keeps its own numbers in {@link TaotieHeadRules}. Inputs in,
 * values out, no world access.
 * 重做后的 NoellesRoles 饕餮的纯规则（所有者 2026-12-13 要求）：随每次吞噬缩短的吞噬冷却、肚子里不掉理智、任务收入与金币
 * 可见性（沿用病原体的模式），以及商店的「本能透视」条目。发射头颅的数值仍在 {@link TaotieHeadRules}。只接收输入、返回结果，
 * 不访问世界。
 */
public final class TaotieRules {
    /**
     * Opening swallow cooldown, written by NoellesRoles itself at role assignment ({@code setSwallowCooldown(60 s)});
     * kept here for the docs and the test only.
     * 开局吞噬冷却，由 NoellesRoles 在分配身份时自行写入（{@code setSwallowCooldown(60 秒)}）；此处只供文档与测试使用。
     */
    public static final int OPENING_SWALLOW_COOLDOWN_TICKS = 60 * 20;
    /** Swallow cooldown before any swallow, whatever the player count. / 尚未吞人时的吞噬冷却，与人数无关。 */
    public static final int BASE_SWALLOW_COOLDOWN_TICKS = 45 * 20;
    /** Taken off the cooldown per successful swallow this round. / 本局每成功吞下一人减少的冷却。 */
    public static final int SWALLOW_COOLDOWN_STEP_TICKS = 7 * 20;
    /** The cooldown never goes below this. / 冷却的下限。 */
    public static final int MIN_SWALLOW_COOLDOWN_TICKS = 5 * 20;

    /** Coins per completed (fake) task, the Pathogen's number. / 每完成一个（假）任务的金币，与病原体相同。 */
    public static final int TASK_MONEY_REWARD = 50;

    /** Shop entry id of 本能透视; unique to the Taotie's shop. / 「本能透视」的商店条目 id，只出现在饕餮的商店。 */
    public static final String INSTINCT_ENTRY_ID = "sparkdlc_taotie_instinct";
    /** Name key of the shop row; its lore is the {@code .description} key. / 商店条目名称键；说明为 {@code .description} 键。 */
    public static final String INSTINCT_NAME_KEY = "shop.sparkdlc.taotie_instinct";
    public static final int INSTINCT_PRICE = 50;
    /** Added to the window by every purchase. / 每次购买为透视时段增加的时长。 */
    public static final int INSTINCT_EXTENSION_TICKS = 10 * 20;
    /** Outline reach, centre to centre. / 描边距离，按中心距离计算。 */
    public static final double INSTINCT_RANGE = 20.0D;
    public static final double INSTINCT_RANGE_SQUARED = INSTINCT_RANGE * INSTINCT_RANGE;
    /** Opaque outline colour: NoellesRoles' Taotie brown. / 不透明描边颜色：NoellesRoles 的饕餮棕色。 */
    public static final int INSTINCT_OUTLINE_COLOR = 0xFF000000 | 0x8B4513;
    /**
     * Below Wathe's {@code skip()} (100), like Koko's and the witch instinct: Last Stand, a hidden Survival Master, a
     * floating Hanna and every other hard skip still win.
     * 低于 Wathe 的 {@code skip()}（100），与可可及魔女本能相同：背水一战、被遮挡的生存大师、浮游中的汉娜等硬跳过仍然优先。
     */
    public static final int INSTINCT_OUTLINE_PRIORITY = 90;

    private TaotieRules() {
    }

    /** Exactly NoellesRoles' Taotie. / 恰为 NoellesRoles 的饕餮。 */
    public static boolean isTaotie(@Nullable Role role) {
        return TaotieHeadRules.isTaotie(role);
    }

    /**
     * Swallow cooldown after {@code swallows} successful swallows this round (the one just made included):
     * {@code max(5 s, 45 s - 7 s * swallows)}, so 45 s before any swallow, 38 s after the first, 10 s after the fifth and
     * 5 s from the sixth on. A negative count reads as zero.
     * 本局已成功吞下 {@code swallows} 人（含刚吞下的这一人）后的吞噬冷却：{@code max(5 秒, 45 秒 - 7 秒 × 吞噬数)}，即吞人前
     * 45 秒、第一次后 38 秒、第五次后 10 秒、第六次起 5 秒。负数按零计。
     */
    public static int swallowCooldownTicks(int swallows) {
        long reduced = (long) BASE_SWALLOW_COOLDOWN_TICKS - (long) SWALLOW_COOLDOWN_STEP_TICKS * Math.max(0, swallows);
        return (int) Math.max(MIN_SWALLOW_COOLDOWN_TICKS, reduced);
    }

    /**
     * Wathe's per-task drain constant for a player: zero inside a Taotie's stomach, untouched otherwise.
     * 玩家的 Wathe 单任务理智消耗常量：在饕餮肚子里为零，否则不变。
     */
    public static float stomachMoodDrain(float drain, boolean swallowed) {
        return swallowed ? 0.0F : drain;
    }

    /**
     * Task pay: an active, living, participating Taotie that is neither spectating nor in creative.
     * 任务收入：处于 ACTIVE、存活且参与对局、非旁观/创造的饕餮。
     */
    public static boolean earnsTaskMoney(boolean active, boolean playingAndAlive, @Nullable Role role,
                                         boolean spectator, boolean creative) {
        return active && playingAndAlive && isTaotie(role) && !spectator && !creative;
    }

    /**
     * Money visibility for the exact Taotie role: {@code TRUE} (ALLOW) while not dead, {@code FALSE} (DENY) once dead,
     * {@code null} (no answer) for every other role. No running-state check, as for the Pathogen: SparkTraits offers
     * Task Master to FAKE-mood roles during STARTING only on ALLOW, and a dead Taotie must not keep the counter through
     * Wathe's {@code canAccessShop} fallback (its shop is built from the role alone).
     * 精确饕餮身份的金币可见性：未死亡为 {@code TRUE}（ALLOW），死亡后为 {@code FALSE}（DENY），其他身份为 {@code null}
     * （不作答）。与病原体一样不检查对局运行状态：任务大师词条只在此处于 STARTING 阶段答 ALLOW 时才提供给假理智职业；死亡的
     * 饕餮也不能经由 Wathe 的 {@code canAccessShop} 兜底继续看到金币（它的商店只按职业构建）。
     */
    public static @Nullable Boolean moneyVisible(@Nullable Role role, boolean dead) {
        if (!isTaotie(role)) {
            return null;
        }
        return !dead;
    }

    /**
     * New end tick of the instinct window after one purchase: {@code max(now, currentEnd) + 10 s}, so a purchase while
     * the window is open extends it and one after it closed opens a fresh 10 s.
     * 购买一次后透视时段的新结束刻：{@code max(now, currentEnd) + 10 秒}；时段未结束时购买会顺延，结束后购买则重新开启 10 秒。
     */
    public static long extendedInstinctEnd(long now, long currentEnd) {
        return Math.max(now, currentEnd) + INSTINCT_EXTENSION_TICKS;
    }

    /** Ticks left in the window, never negative. / 透视时段剩余刻数，不为负。 */
    public static long instinctRemainingTicks(long now, long end) {
        return Math.max(0L, end - now);
    }

    /** Whole seconds shown for the remaining ticks, rounded up. / 剩余刻数向上取整后显示的秒数。 */
    public static int instinctRemainingSeconds(long now, long end) {
        return (int) ((instinctRemainingTicks(now, end) + 19L) / 20L);
    }

    /** Whether a target this far away (squared, centre to centre) is in reach. / 该距离（平方，中心距离）的目标是否在范围内。 */
    public static boolean inInstinctRange(double squaredDistance) {
        return squaredDistance <= INSTINCT_RANGE_SQUARED;
    }
}
