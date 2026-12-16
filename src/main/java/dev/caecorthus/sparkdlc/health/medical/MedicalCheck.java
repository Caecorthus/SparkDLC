package dev.caecorthus.sparkdlc.health.medical;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Whether a medical use would do something ({@link #OK}) or why not. The same answer serves the server, which says
 * the reason on the action bar and spends nothing, and the client's inventory tooltip; both come from
 * {@link MedicalRules#check}, except {@link #VITALITY} and {@link #NOT_READY} (the item is cooling down, e.g. sealed
 * by a duel), which {@link MedicalTreatments#gate} adds. Each refusal has the stable lang key
 * {@code message.sparkdlc.medical.refused.<reason>}.
 *
 * 一次医疗使用是否会起作用（{@link #OK}），或者为何不会。同一个答复既供服务端使用（在动作栏说明原因，不消耗任何东西），也供客户端
 * 背包提示使用；两者都来自 {@link MedicalRules#check}，只有 {@link #VITALITY} 与 {@link #NOT_READY}（物品冷却中，
 * 例如被决斗封印）由 {@link MedicalTreatments#gate} 另行加上。每种拒绝都有稳定的语言键 {@code message.sparkdlc.medical.refused.<reason>}。
 */
public enum MedicalCheck {
    OK,
    /** Health mode is off: every medical item refuses. / 血量模式关闭：所有医疗物品都拒绝。 */
    HEALTH_MODE_OFF,
    /** Not playing and alive in a running round, or a spectator. / 不在进行中的对局里存活，或是旁观者。 */
    NOT_ELIGIBLE,
    /** The player's life is one number, which no medical item is for. / 玩家的生命是单一数值，任何医疗物品都不适用。 */
    VITALITY,
    /** The item is cooling down. / 物品冷却中。 */
    NOT_READY,
    /** Nothing this item treats, here or anywhere. / 此处（或全身）没有这件物品能治疗的伤势。 */
    NOTHING_TO_TREAT,
    /** The part bleeds worse than this item can stop. / 该部位出血超出此物品能止住的程度。 */
    BLEEDING_TOO_HEAVY,
    /** The part bleeds too lightly for this item (tourniquet, hemostatic). / 出血太轻，不适用此物品（止血带、止血剂）。 */
    BLEEDING_TOO_LIGHT,
    /** Only on an arm, a leg or a foot. / 只能用于手臂、腿或脚。 */
    LIMB_ONLY,
    /** Surgery: only on the abdomen, an arm, a leg or a foot. / 手术：只能用于腹部、手臂、腿或脚。 */
    ABDOMEN_OR_LIMB_ONLY,
    /** Surgery: the part is not destroyed. / 手术：该部位没有损毁。 */
    NOT_DESTROYED,
    /** What is left of the item does not pay for the use. / 物品剩余次数不足以支付这次使用。 */
    NOT_ENOUGH_USES;

    private static final String KEY_PREFIX = "message.sparkdlc.medical.refused.";

    private final String reason = name().toLowerCase(Locale.ROOT);

    public boolean ok() {
        return this == OK;
    }

    /** The snake_case reason, e.g. {@code limb_only}. / 蛇形命名的原因，例如 {@code limb_only}。 */
    public String reason() {
        return reason;
    }

    /**
     * {@code message.sparkdlc.medical.refused.<reason>}; null for {@link #OK}.
     * {@code message.sparkdlc.medical.refused.<reason>}；{@link #OK} 为 null。
     */
    public @Nullable String translationKey() {
        return ok() ? null : KEY_PREFIX + reason;
    }
}
