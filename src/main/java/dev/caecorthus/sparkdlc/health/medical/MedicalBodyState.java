package dev.caecorthus.sparkdlc.health.medical;

import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionRules;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;

import java.util.Arrays;

/**
 * A snapshot of what {@link MedicalRules} needs to know about one player, pure and immutable: each part's health and
 * this player's current maximum, each part's bleeding tier, the fractured limbs, the sedation left (infinite under the
 * {@code last_stand} effect, which sedates as {@code BodyConditions#isSedated} counts it), whether health mode is on
 * and whether the player may be treated at all (in a running round, playing and alive, not a spectator). Arrays are
 * indexed by {@link BodyPart#ordinal()} and copied in and out.
 *
 * <p>{@link #of} reads the components and works on the server and on the owner's client, which is sent its own pool,
 * maxima, fractures and effects (other clients know only another player's bleeding, so a snapshot of someone else
 * on a client is incomplete and is not taken).</p>
 *
 * {@link MedicalRules} 需要了解的某名玩家的状态快照，纯数据且不可变：各部位血量与该玩家的当前上限、各部位出血等级、骨折的肢体、
 * 剩余镇静时间（带有 {@code last_stand} 效果时为无限：{@code BodyConditions#isSedated} 同样把它算作镇静）、血量模式是否
 * 开启，以及该玩家能否接受治疗（对局进行中、在局且存活、不是旁观者）。数组以 {@link BodyPart#ordinal()} 为下标，进出都复制。
 *
 * <p>{@link #of} 读取组件，在服务端与拥有者本人的客户端上都可用：后者会收到自己的血量池、上限、骨折与效果（其他客户端只知道别人的
 * 出血，因此不在客户端为他人取快照）。</p>
 */
public record MedicalBodyState(int[] health, int[] max, int[] bleeding, boolean[] fractured, int sedationTicks,
                               boolean healthMode, boolean eligible) {
    private static final BodyPart[] PARTS = BodyPart.values();

    public MedicalBodyState {
        if (health.length != PARTS.length || max.length != PARTS.length || bleeding.length != PARTS.length
                || fractured.length != PARTS.length) {
            throw new IllegalArgumentException("one entry per body part");
        }
        health = health.clone();
        max = max.clone();
        bleeding = bleeding.clone();
        fractured = fractured.clone();
    }

    /**
     * What {@code player} is now, read from its components (server, or the owner's own client).
     * {@code player} 当前的状态，从其组件读取（服务端，或拥有者自己的客户端）。
     */
    public static MedicalBodyState of(PlayerEntity player) {
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        int[] health = new int[PARTS.length];
        int[] max = new int[PARTS.length];
        int[] bleeding = new int[PARTS.length];
        boolean[] fractured = new boolean[PARTS.length];
        for (BodyPart part : PARTS) {
            health[part.ordinal()] = body.health(part);
            max[part.ordinal()] = body.maxHealth(part);
            bleeding[part.ordinal()] = BodyConditions.bleedingTier(player, part);
            fractured[part.ordinal()] = BodyConditionRules.isLimb(part) && BodyConditions.isFractured(player, part);
        }
        StatusEffectInstance sedation = player.getStatusEffect(BodyConditionEffects.sedation());
        // Last Stand's infinite last_stand sedates like sedation (BodyConditions#isSedated), so a sedative adds nothing.
        // 背水一战的无限 last_stand 与镇静效果一样带来镇静（BodyConditions#isSedated），镇静药品因此不会增加任何东西。
        int sedationTicks = player.hasStatusEffect(BodyConditionEffects.lastStand()) ? Integer.MAX_VALUE
                : sedation == null ? 0 : sedation.isInfinite() ? Integer.MAX_VALUE : sedation.getDuration();
        boolean eligible = GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator();
        return new MedicalBodyState(health, max, bleeding, fractured, sedationTicks,
                HealthModeComponent.isEnabled(player.getWorld()), eligible);
    }

    /**
     * A healthy body at the base maxima, health mode on and eligible: the start of a pure test.
     * 处于基础上限的健康身体，血量模式开启且可接受治疗：纯测试的起点。
     */
    public static MedicalBodyState healthy() {
        int[] full = new int[PARTS.length];
        for (BodyPart part : PARTS) {
            full[part.ordinal()] = part.maxHealth();
        }
        return new MedicalBodyState(full, full, new int[PARTS.length], new boolean[PARTS.length], 0, true, true);
    }

    public int health(BodyPart part) {
        return health[part.ordinal()];
    }

    public int max(BodyPart part) {
        return max[part.ordinal()];
    }

    public int bleeding(BodyPart part) {
        return bleeding[part.ordinal()];
    }

    public boolean fractured(BodyPart part) {
        return fractured[part.ordinal()];
    }

    /** At 0 health. / 血量为 0。 */
    public boolean destroyed(BodyPart part) {
        return health[part.ordinal()] <= 0;
    }

    /** Whether any part bleeds. / 是否有部位在出血。 */
    public boolean anyBleeding() {
        for (int tier : bleeding) {
            if (tier > 0) {
                return true;
            }
        }
        return false;
    }

    /** A copy with {@code part} at {@code value} health. / {@code part} 血量为 {@code value} 的副本。 */
    public MedicalBodyState withHealth(BodyPart part, int value) {
        int[] next = health.clone();
        next[part.ordinal()] = value;
        return new MedicalBodyState(next, max, bleeding, fractured, sedationTicks, healthMode, eligible);
    }

    /** A copy with {@code part}'s current maximum at {@code value}. / {@code part} 当前上限为 {@code value} 的副本。 */
    public MedicalBodyState withMax(BodyPart part, int value) {
        int[] next = max.clone();
        next[part.ordinal()] = value;
        return new MedicalBodyState(health, next, bleeding, fractured, sedationTicks, healthMode, eligible);
    }

    /** A copy with {@code part} bleeding at {@code tier}. / {@code part} 出血等级为 {@code tier} 的副本。 */
    public MedicalBodyState withBleeding(BodyPart part, int tier) {
        int[] next = bleeding.clone();
        next[part.ordinal()] = tier;
        return new MedicalBodyState(health, max, next, fractured, sedationTicks, healthMode, eligible);
    }

    /** A copy with {@code part} fractured or not. / {@code part} 骨折与否的副本。 */
    public MedicalBodyState withFractured(BodyPart part, boolean value) {
        boolean[] next = fractured.clone();
        next[part.ordinal()] = value;
        return new MedicalBodyState(health, max, bleeding, next, sedationTicks, healthMode, eligible);
    }

    /** A copy with {@code ticks} of sedation left. / 剩余镇静 {@code ticks} 刻的副本。 */
    public MedicalBodyState withSedationTicks(int ticks) {
        return new MedicalBodyState(health, max, bleeding, fractured, ticks, healthMode, eligible);
    }

    /** A copy with health mode and eligibility set. / 设置血量模式与可治疗与否的副本。 */
    public MedicalBodyState withAccess(boolean healthModeOn, boolean eligibleNow) {
        return new MedicalBodyState(health, max, bleeding, fractured, sedationTicks, healthModeOn, eligibleNow);
    }

    @Override
    public int[] health() {
        return health.clone();
    }

    @Override
    public int[] max() {
        return max.clone();
    }

    @Override
    public int[] bleeding() {
        return bleeding.clone();
    }

    @Override
    public boolean[] fractured() {
        return fractured.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof MedicalBodyState that && Arrays.equals(health, that.health)
                && Arrays.equals(max, that.max) && Arrays.equals(bleeding, that.bleeding)
                && Arrays.equals(fractured, that.fractured) && sedationTicks == that.sedationTicks
                && healthMode == that.healthMode && eligible == that.eligible;
    }

    @Override
    public int hashCode() {
        int result = Arrays.hashCode(health);
        result = 31 * result + Arrays.hashCode(max);
        result = 31 * result + Arrays.hashCode(bleeding);
        result = 31 * result + Arrays.hashCode(fractured);
        result = 31 * result + Integer.hashCode(sedationTicks);
        result = 31 * result + Boolean.hashCode(healthMode);
        return 31 * result + Boolean.hashCode(eligible);
    }

    @Override
    public String toString() {
        return "MedicalBodyState[health=" + Arrays.toString(health) + ", max=" + Arrays.toString(max)
                + ", bleeding=" + Arrays.toString(bleeding) + ", fractured=" + Arrays.toString(fractured)
                + ", sedationTicks=" + sedationTicks + ", healthMode=" + healthMode + ", eligible=" + eligible + "]";
    }
}
