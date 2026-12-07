package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.medical.MedicalEffects;
import java.util.Set;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;

/**
 * The body conditions an inventory case of {@code ./gradlew runHudSnapshot} gives the player (listed in the tooltip
 * of the body figure's parts beside the equipment slots): heavy bleeding on some parts, fractures on some limbs and the input effects. Staged on the server
 * through the public condition API ({@link HudSnapshotRound#stageConditions}); pain, tremor and the mirror effects then
 * follow from {@code BodyConditionService}'s own server tick, and the client checks all of it before the picture.
 * {@code ./gradlew runHudSnapshot} 的背包用例给玩家的伤病状态（列在装备槽位旁身体示意图部位的提示框中）：若干部位重度出血、若干肢体骨折，以及
 * 输入效果。在服务端经由公开的伤病接口布置（{@link HudSnapshotRound#stageConditions}）；疼痛、战栗与镜像效果随后由
 * {@code BodyConditionService} 自身的服务端 tick 跟进，客户端在拍摄前逐项确认。
 *
 * @param bleeding  parts that bleed, all at {@link #HEAVY_TIER} / 出血的部位，全部为 {@link #HEAVY_TIER}
 * @param fractures fractured limbs and feet / 骨折的肢体与脚
 * @param effects   input effects given with infinite duration / 以无限时长给予的输入效果
 */
record HudSnapshotConditions(Set<BodyPart> bleeding, Set<BodyPart> fractures, Set<Effect> effects) {
    /** No condition at all: what every other case expects. / 没有任何伤病：其余所有用例的期望。 */
    static final HudSnapshotConditions NONE = new HudSnapshotConditions(Set.of(), Set.of(), Set.of());

    /**
     * Heavy bleeding: the one tier that never stops by itself (minor and moderate stop after 15 and 60 s, longer than
     * a case may take but not than a whole run).
     * 重度出血：唯一不会自行止住的等级（小流血与中等出血分别在 15 与 60 秒后止住，比单个用例长，但不比整次运行长）。
     */
    static final int HEAVY_TIER = 3;

    /**
     * The input effects a case can give; the mirror effects are the service's alone. The vanilla ones fill the
     * bottom-left effect row of {@code hud_effects} and the effects screen of {@code inv_effects_screen} with every colour
     * family and several tiers; none of them hurts or changes what the camera sees.
     * 用例可以给予的输入效果；镜像效果只由服务给出。原版效果用于让 {@code hud_effects} 的左下角效果行与 {@code inv_effects_screen} 的
     * 效果界面出现所有色系与多个档位；它们都不造成伤害，也不改变镜头所见。
     */
    enum Effect {
        SEDATION, LAST_STAND, FEAR, BLOODLUST, VIGOR,
        SPEED_II(1), STRENGTH_IV(3), NIGHT_VISION, SLOWNESS, WEAKNESS_III(2), MINING_FATIGUE_IV(3), BAD_OMEN_II(1);

        private final int amplifier;

        Effect() {
            this(0);
        }

        Effect(int amplifier) {
            this.amplifier = amplifier;
        }

        int amplifier() {
            return amplifier;
        }

        /** Looked up when used: the effects are registered by the mod initializer. / 使用时才查找：效果由模组初始化器注册。 */
        RegistryEntry<StatusEffect> entry() {
            return switch (this) {
                case SEDATION -> BodyConditionEffects.sedation();
                case LAST_STAND -> BodyConditionEffects.lastStand();
                case FEAR -> BodyConditionEffects.fear();
                case BLOODLUST -> BodyConditionEffects.bloodlust();
                case VIGOR -> MedicalEffects.vigor();
                case SPEED_II -> StatusEffects.SPEED;
                case STRENGTH_IV -> StatusEffects.STRENGTH;
                case NIGHT_VISION -> StatusEffects.NIGHT_VISION;
                case SLOWNESS -> StatusEffects.SLOWNESS;
                case WEAKNESS_III -> StatusEffects.WEAKNESS;
                case MINING_FATIGUE_IV -> StatusEffects.MINING_FATIGUE;
                case BAD_OMEN_II -> StatusEffects.BAD_OMEN;
            };
        }
    }

    HudSnapshotConditions {
        bleeding = Set.copyOf(bleeding);
        fractures = Set.copyOf(fractures);
        effects = Set.copyOf(effects);
        for (BodyPart limb : fractures) {
            if (!BodyConditionRules.isLimb(limb) && !foot(limb)) {
                throw new IllegalArgumentException("only a limb or a foot can be fractured, not " + limb);
            }
        }
    }

    /** Heavy bleeding on {@code parts}, nothing else yet. / {@code parts} 重度出血，其余暂无。 */
    static HudSnapshotConditions heavyBleeding(BodyPart... parts) {
        return new HudSnapshotConditions(Set.of(parts), Set.of(), Set.of());
    }

    HudSnapshotConditions fractured(BodyPart... limbs) {
        return new HudSnapshotConditions(bleeding, Set.of(limbs), effects);
    }

    HudSnapshotConditions with(Effect... given) {
        return new HudSnapshotConditions(bleeding, fractures, Set.of(given));
    }

    boolean none() {
        return bleeding.isEmpty() && fractures.isEmpty() && effects.isEmpty();
    }

    /** The worst bleeding tier the player ends up with. / 玩家最终最严重的出血等级。 */
    int tier() {
        return bleeding.isEmpty() ? 0 : HEAVY_TIER;
    }

    /** The bleeding tier {@code part} ends up with (bleeding is per part). / {@code part} 最终的出血等级（出血按部位计）。 */
    int tier(BodyPart part) {
        return bleeding.contains(part) ? HEAVY_TIER : 0;
    }

    /**
     * Whether the player ends up with {@code effect}: given by the case, or, for {@link Effect#SEDATION}, kept by the
     * player's side ({@code sedatedBySide}, {@link HudSnapshotRound#sedatedBySide}: a killer case in health mode has
     * it with no condition at all).
     * 玩家最终是否带有 {@code effect}：由用例给予，或者对 {@link Effect#SEDATION} 而言由玩家所属的一方保持（{@code sedatedBySide}，
     * {@link HudSnapshotRound#sedatedBySide}：健康模式下的杀手用例即使没有任何伤病也带有它）。
     */
    boolean shows(Effect effect, boolean sedatedBySide) {
        return effects.contains(effect) || effect == Effect.SEDATION && sedatedBySide;
    }

    /**
     * Sedation or Last Stand, as {@code BodyConditions.isSedated} reads them, the side's sedation included.
     * 镇静或背水一战，与 {@code BodyConditions.isSedated} 一致，包括所属一方给予的镇静。
     */
    boolean sedated(boolean sedatedBySide) {
        return shows(Effect.SEDATION, sedatedBySide) || shows(Effect.LAST_STAND, sedatedBySide);
    }

    /**
     * Pain follows a fracture unless sedated. The case's health has no part at 0 ({@code HudSnapshotCase} refuses
     * one), so no destroyed limb or stomach adds to it.
     * 有骨折且未镇静即有疼痛。用例的血量没有为 0 的部位（{@code HudSnapshotCase} 拒绝这种用例），因此不会有损毁的肢体或胃部额外
     * 带来疼痛。
     */
    boolean pain(boolean sedatedBySide) {
        return !sedated(sedatedBySide) && !fractures.isEmpty();
    }

    /**
     * Tremor follows Fear at once, or 200 ticks of pain, unless sedated.
     * 恐惧立即带来战栗，持续疼痛 200 刻亦然；镇静时都没有。
     */
    boolean tremor(boolean sedatedBySide) {
        return !sedated(sedatedBySide) && (effects.contains(Effect.FEAR) || pain(sedatedBySide));
    }

    /**
     * The one fracture effect follows any fracture: the case's health has no part at 0, so every fracture counts.
     * 任何骨折都带来唯一的骨折效果：用例的血量没有为 0 的部位，因此每处骨折都计入。
     */
    boolean brokenBone() {
        return !fractures.isEmpty();
    }

    private static boolean foot(BodyPart part) {
        return part == BodyPart.LEFT_FOOT || part == BodyPart.RIGHT_FOOT;
    }
}
