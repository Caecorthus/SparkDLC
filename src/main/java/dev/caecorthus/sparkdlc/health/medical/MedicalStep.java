package dev.caecorthus.sparkdlc.health.medical;

import dev.caecorthus.sparkdlc.health.BodyPart;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * The one thing a medkit does in one second ({@link MedicalRules#medkitStep}), pure. {@link Type#STOP_BLEEDING}
 * lowers {@link #part()}'s bleeding from {@link #tier()} to {@code tier - 1}; {@link Type#HEAL_FRACTURE} heals
 * {@link #part()}'s fracture; {@link Type#HEAL} adds {@link #heal(BodyPart)} to each part; {@link #cost()} is the
 * durability it spends. {@link Type#DONE}: the whole body is healthy as far as this kit can tell;
 * {@link Type#OUT_OF_USES}: something is left that this kit could treat, but not with what is left of it.
 *
 * 急救包一秒内所做的一件事（{@link MedicalRules#medkitStep}），纯数据。{@link Type#STOP_BLEEDING} 把 {@link #part()} 的出血从
 * {@link #tier()} 降到 {@code tier - 1}；{@link Type#HEAL_FRACTURE} 治愈 {@link #part()} 的骨折；{@link Type#HEAL} 为每个部位
 * 加上 {@link #heal(BodyPart)}；{@link #cost()} 是消耗的耐久。{@link Type#DONE}：就此急救包所能判断的而言全身已健康；
 * {@link Type#OUT_OF_USES}：仍有此急救包能治疗的伤势，但剩余次数不够。
 */
public record MedicalStep(Type type, @Nullable BodyPart part, int tier, int cost, int[] healPoints) {
    public enum Type {
        STOP_BLEEDING,
        HEAL_FRACTURE,
        HEAL,
        DONE,
        OUT_OF_USES
    }

    public static final MedicalStep DONE = new MedicalStep(Type.DONE, null, 0, 0, new int[BodyPart.values().length]);
    public static final MedicalStep OUT_OF_USES =
            new MedicalStep(Type.OUT_OF_USES, null, 0, 0, new int[BodyPart.values().length]);

    public MedicalStep {
        healPoints = healPoints.clone();
    }

    static MedicalStep stopBleeding(BodyPart part, int tier, int cost) {
        return new MedicalStep(Type.STOP_BLEEDING, part, tier, cost, new int[BodyPart.values().length]);
    }

    static MedicalStep healFracture(BodyPart part, int cost) {
        return new MedicalStep(Type.HEAL_FRACTURE, part, 0, cost, new int[BodyPart.values().length]);
    }

    static MedicalStep heal(int[] points) {
        int cost = 0;
        for (int each : points) {
            cost += each;
        }
        return new MedicalStep(Type.HEAL, null, 0, cost, points);
    }

    /** Nothing more to do this second or after (DONE or OUT_OF_USES). / 此刻及之后无事可做（DONE 或 OUT_OF_USES）。 */
    public boolean finished() {
        return type == Type.DONE || type == Type.OUT_OF_USES;
    }

    /** Points a HEAL step gives {@code part}. / HEAL 步骤给 {@code part} 的点数。 */
    public int heal(BodyPart part) {
        return healPoints[part.ordinal()];
    }

    @Override
    public int[] healPoints() {
        return healPoints.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof MedicalStep that && type == that.type && part == that.part && tier == that.tier
                && cost == that.cost && Arrays.equals(healPoints, that.healPoints);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * (31 * (31 * type.hashCode() + (part == null ? 0 : part.hashCode())) + tier) + cost)
                + Arrays.hashCode(healPoints);
    }

    @Override
    public String toString() {
        return "MedicalStep[" + type + (part == null ? "" : " " + part) + (tier == 0 ? "" : " tier " + tier)
                + " cost " + cost + (type == Type.HEAL ? " " + Arrays.toString(healPoints) : "") + "]";
    }
}
