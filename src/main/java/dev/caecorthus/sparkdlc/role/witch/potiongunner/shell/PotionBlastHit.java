package dev.caecorthus.sparkdlc.role.witch.potiongunner.shell;

import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * One player caught by a blast. {@code ring} 0 is the centre ring; {@code factor} is the falloff in (0, 1].
 * {@code ally} marks a witch-faction member and {@code self} the gunner; only TR ever reports either.
 * 被一次爆炸波及的一名玩家。{@code ring} 为 0 表示中心环；{@code factor} 为衰减系数，取值 (0, 1]。
 * {@code ally} 表示魔女阵营成员，{@code self} 表示药炮手本人；只有 TR 会报告这两种。
 *
 * <p>{@code bodyRays} is set only by a TR blast on a target the body-health pool covers: the rays that struck each
 * body part (indexed by {@code BodyPart.ordinal()}), which TR lands as body damage instead of killing outright; null
 * everywhere else, where the hit is what it always was. {@code crow} is set only together with it: the target's
 * Raven Form crow that the same blast caught. A crow is a stand-in that one blast ends, so after the body damage the
 * target is still killed outright through that crow, as a crow hit alone would; the substitution is armed only then.
 * A crow hit without a body hit carries the already substituted owner as {@code target} and both fields null.</p>
 *
 * <p>只有 TR 爆炸、且目标由部位血量池覆盖时才会设置 {@code bodyRays}：击中各身体部位的射线数（以 {@code BodyPart.ordinal()}
 * 为下标），TR 把它们作为部位伤害落下，而不是直接击杀；其余情况均为 null，命中与以往完全相同。{@code crow} 只会与它一同设置：
 * 同一次爆炸波及的、该目标的化鸦乌鸦。乌鸦是一次爆炸即结束的替身，因此在部位伤害之后，目标仍会经由这只乌鸦被直接击杀，
 * 与单独命中乌鸦时一样；主人替身也到那时才装好。没有身体命中的乌鸦命中，其 {@code target} 是已装好替身的主人，两个字段均为
 * null。</p>
 */
public record PotionBlastHit(ServerPlayerEntity target, int ring, double factor, boolean ally, boolean self,
                             int @Nullable [] bodyRays, BlackRavenCrowTargets.@Nullable Target crow) {
    /** A hit that kills outright, as every hit did before the body-health pool. / 直接击杀的命中，与血量池出现之前的所有命中相同。 */
    public PotionBlastHit(ServerPlayerEntity target, int ring, double factor, boolean ally, boolean self) {
        this(target, ring, factor, ally, self, null, null);
    }

    /** This hit with the target's crow caught as well. / 同时波及目标乌鸦的本次命中。 */
    public PotionBlastHit withCrow(BlackRavenCrowTargets.Target crow) {
        return new PotionBlastHit(target, ring, factor, ally, self, bodyRays, crow);
    }

    /** Counts for the +15 hit reward. / 是否计入每人 +15 奖励。 */
    public boolean rewarded() {
        return !ally && !self;
    }
}
