package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx.SackGhostFxRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffect;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;

/**
 * 布袋鬼 the Sack Ghost's world effects, the part that is not drawing ({@code client.role.killer.sackghost.fx
 * .SackGhostFxRules}, pure client rules a server can load): StarRailExpress's limits kept as they were (48 living
 * effects, 48 / 24 / 12 drawn per frame and 48 / 32 / 20 blocks of reach by the particle setting, the realm hit and
 * the Push always seen from 48), the lifetime caps, which parameter is whose entity id, what a new effect replaces
 * and what a cancel removes, the fades, the Parasite's growth, the Effigy's split distance and the private screen
 * feedback. The geometry itself has no executable test; it is read against the StarRailExpress source.
 * 布袋鬼世界特效中与绘制无关的部分（{@code client.role.killer.sackghost.fx.SackGhostFxRules}，服务端也能加载的纯客户端规则）：
 * 原样保留 StarRailExpress 的上限（48 个存活特效，按粒子设置每帧绘制 48 / 24 / 12 个、可见距离 48 / 32 / 20 格，里世界命中与推走
 * 始终在 48 格内可见）、寿命上限、哪个参数是谁的实体 id、新特效替换什么、取消包移除什么、淡入淡出、寄生体的成长、草人裂开的距离以及
 * 私有屏幕反馈。几何体本身没有可执行的测试，只能对照 StarRailExpress 源码审阅。
 */
public final class SackGhostFxRulesGameTest implements FabricGameTest {
    private static final float EPSILON = 1.0E-4F;

    /** Budget, reach and detail by the particle setting. / 按粒子设置决定的预算、可见距离与细节。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void budgetAndReachFollowTheParticleSetting(TestContext context) {
        check(SackGhostFxRules.MAX_EFFECTS == 48, "at most 48 effects live");
        check(SackGhostFxRules.renderBudget(2) == 48 && SackGhostFxRules.renderBudget(1) == 24
                && SackGhostFxRules.renderBudget(0) == 12, "48 / 24 / 12 effects drawn per frame");
        for (SackGhostEffect effect : SackGhostEffect.values()) {
            boolean always = effect == SackGhostEffect.REALM_HIT || effect == SackGhostEffect.PUSH;
            check(SackGhostFxRules.cullRange(effect, 2) == 48
                            && SackGhostFxRules.cullRange(effect, 1) == (always ? 48 : 32)
                            && SackGhostFxRules.cullRange(effect, 0) == (always ? 48 : 20),
                    effect + " is seen from 48 / 32 / 20 blocks, a realm hit and a Push always from 48");
        }
        check(SackGhostFxRules.detailAt(2, 24.0D * 24.0D) == 2 && SackGhostFxRules.detailAt(2, 24.01D * 24.01D) == 0
                && SackGhostFxRules.detailAt(1, 100.0D) == 1 && SackGhostFxRules.detailAt(0, 0.0D) == 0,
                "past 24 blocks an effect is drawn at minimal detail");
        check(SackGhostFxRules.ringSegments(2) == 48 && SackGhostFxRules.ringSegments(1) == 32
                && SackGhostFxRules.ringSegments(0) == 20, "a ring has 48 / 32 / 20 segments");
        check(SackGhostFxRules.withinReceiveRange(64.0D * 64.0D) && !SackGhostFxRules.withinReceiveRange(64.01D * 64.01D),
                "an effect arriving further than 64 blocks from the camera is not kept");
        context.complete();
    }

    /** Lifetime caps, expiry, the orphan grace and the fades. / 寿命上限、到期、失联宽限与淡入淡出。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lifetimesAreCappedPerEffect(TestContext context) {
        int[] caps = {60, 25, 25, 160, 25, 100, 300, 10, 240, 25, 25, 20};
        SackGhostEffect[] effects = SackGhostEffect.values();
        check(effects.length == caps.length, "twelve effects");
        for (int i = 0; i < effects.length; i++) {
            check(SackGhostFxRules.maxDuration(effects[i]) == caps[i], effects[i] + " lives at most " + caps[i]);
            check(SackGhostFxRules.duration(effects[i], 100_000) == caps[i]
                    && SackGhostFxRules.duration(effects[i], 5) == 5, effects[i] + " takes the shorter of the two");
        }
        check(SackGhostFxRules.duration(SackGhostEffect.REALM_HIT, 16) == 16, "the realm hit's 16 ticks fit its cap");
        check(!SackGhostFxRules.expired(15, 16) && SackGhostFxRules.expired(16, 16) && SackGhostFxRules.expired(17, 16),
                "an effect is over when its age reaches its duration");
        check(!SackGhostFxRules.orphaned(10, true) && SackGhostFxRules.orphaned(11, true)
                && !SackGhostFxRules.orphaned(200, false), "an effect waits ten ticks for an entity it does not know");
        check(near(SackGhostFxRules.fade(0.0F, 25), 0.0F) && near(SackGhostFxRules.fade(1.5F, 25), 0.5F)
                        && near(SackGhostFxRules.fade(3.0F, 25), 1.0F) && near(SackGhostFxRules.fade(20.0F, 25), 1.0F)
                        && near(SackGhostFxRules.fade(22.5F, 25), 0.5F) && near(SackGhostFxRules.fade(25.0F, 25), 0.0F)
                        && near(SackGhostFxRules.fade(30.0F, 25), 0.0F),
                "three ticks in, five ticks out, never negative");
        check(near(SackGhostFxRules.progress(5.0F, 20), 0.25F) && near(SackGhostFxRules.progress(50.0F, 20), 1.0F)
                && near(SackGhostFxRules.progress(1.0F, 0), 1.0F), "progress runs 0..1 over the life");
        context.complete();
    }

    /** The parameter layout of {@code SackGhostEffect}. / {@code SackGhostEffect} 的参数布局。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void parametersAreReadAsTheServerSendsThem(TestContext context) {
        for (SackGhostEffect effect : SackGhostEffect.values()) {
            int owner = switch (effect) {
                case VEIL -> -1;
                case PUSH, PARASITE, SEIZE, REALM_HIT -> 1;
                default -> 0;
            };
            int target = switch (effect) {
                case PARASITE, SEIZE, REALM_HIT -> 0;
                case EFFIGY -> 1;
                default -> -1;
            };
            check(SackGhostFxRules.ownerIndex(effect) == owner && SackGhostFxRules.targetIndex(effect) == target,
                    effect + " carries its caster at " + owner + " and its victim at " + target);
        }
        float[] hit = {41.0F, 7.0F, 1.0F};
        check(SackGhostFxRules.entityId(hit, 0) == 41 && SackGhostFxRules.entityId(hit, 1) == 7
                        && SackGhostFxRules.entityId(hit, 3) == -1 && SackGhostFxRules.entityId(hit, -1) == -1
                        && SackGhostFxRules.entityId(new float[]{Float.NaN}, 0) == -1
                        && SackGhostFxRules.entityId(new float[]{-1.0F}, 0) == -1,
                "an entity id is the float's whole number; absent, NaN or -1 is nobody");
        check(SackGhostFxRules.marked(SackGhostEffect.REALM_HIT, hit)
                        && !SackGhostFxRules.marked(SackGhostEffect.REALM_HIT, new float[]{41.0F, 7.0F, 0.0F})
                        && !SackGhostFxRules.marked(SackGhostEffect.REALM_HIT, new float[]{41.0F, 7.0F})
                        && !SackGhostFxRules.marked(SackGhostEffect.SEIZE, hit),
                "only a realm hit whose third parameter is 1 marks");
        check(near(SackGhostFxRules.radius(SackGhostEffect.VEIL, new float[]{5.0F}), 5.0F)
                        && near(SackGhostFxRules.radius(SackGhostEffect.VEIL, new float[0]), 5.0F)
                        && near(SackGhostFxRules.radius(SackGhostEffect.PUSH, new float[]{7.0F, 3.0F}), 7.0F)
                        && near(SackGhostFxRules.radius(SackGhostEffect.PUSH, new float[0]), 7.0F)
                        && near(SackGhostFxRules.radius(SackGhostEffect.WAIL, new float[]{3.0F, 10.0F}), 10.0F)
                        && near(SackGhostFxRules.radius(SackGhostEffect.WAIL, new float[]{3.0F}), 10.0F)
                        && near(SackGhostFxRules.radius(SackGhostEffect.ECHO_RETURN, new float[]{3.0F, 4.0F}), 4.0F)
                        && near(SackGhostFxRules.radius(SackGhostEffect.ECHO_RETURN, new float[]{3.0F}), 4.0F)
                        && near(SackGhostFxRules.radius(SackGhostEffect.REALM_HIT, hit), 2.0F),
                "the radius comes from its own parameter, else the effect's default");
        check(near(SackGhostFxRules.radius(SackGhostEffect.VEIL, new float[]{900.0F}), 16.0F)
                        && near(SackGhostFxRules.radius(SackGhostEffect.VEIL, new float[]{0.0F}), 0.5F)
                        && near(SackGhostFxRules.radius(SackGhostEffect.VEIL, new float[]{Float.NaN}), 5.0F),
                "a radius is kept within 0.5..16 and a NaN falls back");
        check(SackGhostFxRules.followsOwner(SackGhostEffect.WAIL) && SackGhostFxRules.followsOwner(SackGhostEffect.ESCAPE)
                        && SackGhostFxRules.followsTarget(SackGhostEffect.PARASITE)
                        && SackGhostFxRules.followsTarget(SackGhostEffect.SEIZE)
                        && SackGhostFxRules.followsTarget(SackGhostEffect.REALM_HIT)
                        && !SackGhostFxRules.followsOwner(SackGhostEffect.ECHO_DEPART)
                        && !SackGhostFxRules.followsTarget(SackGhostEffect.ECHO_DEPART)
                        && !SackGhostFxRules.followsOwner(SackGhostEffect.PUSH)
                        && !SackGhostFxRules.followsTarget(SackGhostEffect.EFFIGY),
                "the Wail and the shade follow the caster, Parasite, Seize and the realm hit their victim");
        context.complete();
    }

    /** What a new effect replaces and what a cancel removes. / 新特效替换什么、取消包移除什么。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aNewEffectReplacesAndACancelRemoves(TestContext context) {
        for (SackGhostEffect single : new SackGhostEffect[]{SackGhostEffect.WAIL, SackGhostEffect.ECHO_DEPART,
                SackGhostEffect.ESCAPE}) {
            check(SackGhostFxRules.replaces(single, 7, -1, single, 7, -1)
                    && !SackGhostFxRules.replaces(single, 7, -1, single, 8, -1), "one " + single + " per caster");
        }
        check(SackGhostFxRules.replaces(SackGhostEffect.PARASITE, 7, 41, SackGhostEffect.PARASITE, 7, 41)
                        && !SackGhostFxRules.replaces(SackGhostEffect.PARASITE, 7, 41, SackGhostEffect.PARASITE, 7, 42)
                        && !SackGhostFxRules.replaces(SackGhostEffect.PARASITE, 7, 41, SackGhostEffect.PARASITE, 8, 41),
                "one Parasite per caster and victim");
        check(SackGhostFxRules.replaces(SackGhostEffect.ECHO_RETURN, 7, -1, SackGhostEffect.ECHO_DEPART, 7, -1)
                        && !SackGhostFxRules.replaces(SackGhostEffect.ECHO_RETURN, 7, -1, SackGhostEffect.ECHO_DEPART, 8, -1)
                        && !SackGhostFxRules.replaces(SackGhostEffect.ECHO_RETURN, 7, -1, SackGhostEffect.ECHO_RETURN, 7, -1),
                "a returning Echo ends its caster's afterimage and nothing else");
        for (SackGhostEffect stacking : new SackGhostEffect[]{SackGhostEffect.VEIL, SackGhostEffect.PUSH,
                SackGhostEffect.EFFIGY, SackGhostEffect.SEIZE, SackGhostEffect.REALM_DEPART,
                SackGhostEffect.REALM_RETURN, SackGhostEffect.REALM_HIT}) {
            check(!SackGhostFxRules.replaces(stacking, 7, 41, stacking, 7, 41), stacking + " stacks");
        }
        check(!SackGhostFxRules.replaces(SackGhostEffect.WAIL, 7, -1, SackGhostEffect.ESCAPE, 7, -1),
                "an effect never replaces another kind");

        check(SackGhostFxRules.cancels(SackGhostEffect.ECHO_DEPART, 7, -1, SackGhostEffect.ECHO_DEPART, 7, -1)
                        && SackGhostFxRules.cancels(SackGhostEffect.ESCAPE, 7, -1, SackGhostEffect.ESCAPE, 7, -1)
                        && !SackGhostFxRules.cancels(SackGhostEffect.ESCAPE, 7, -1, SackGhostEffect.ESCAPE, 8, -1)
                        && !SackGhostFxRules.cancels(SackGhostEffect.ESCAPE, 7, -1, SackGhostEffect.WAIL, 7, -1),
                "a cancel removes the same kind of the same caster");
        check(SackGhostFxRules.cancels(SackGhostEffect.PARASITE, 7, 41, SackGhostEffect.PARASITE, 7, 41)
                        && !SackGhostFxRules.cancels(SackGhostEffect.PARASITE, 7, 41, SackGhostEffect.PARASITE, 7, 42),
                "a Parasite's cancel names its victim");
        context.complete();
    }

    /** The Parasite's growth, the Effigy's split and the screen feedback. / 寄生体成长、草人裂开与屏幕反馈。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void growthSplitAndScreenFeedback(TestContext context) {
        check(near(SackGhostFxRules.parasitePressure(1.0F), 0.0F) && near(SackGhostFxRules.parasitePressure(0.25F), 0.75F)
                        && near(SackGhostFxRules.parasitePressure(0.0F), 1.0F)
                        && near(SackGhostFxRules.parasitePressure(-1.0F), 1.0F)
                        && near(SackGhostFxRules.parasitePressure(Float.NaN), 0.5F),
                "the parasite grows as the mood falls");
        check(near(SackGhostFxRules.parasitePressureByTime(0.0F, 300), 0.0F)
                        && near(SackGhostFxRules.parasitePressureByTime(150.0F, 300), 0.5F)
                        && near(SackGhostFxRules.parasitePressureByTime(400.0F, 300), 1.0F),
                "a viewer who cannot know the mood sees it grow with the Parasite's time");

        check(near(SackGhostFxRules.effigySplit(4.0F), 0.0F) && near(SackGhostFxRules.effigySplit(3.2F), 0.0F)
                        && near(SackGhostFxRules.effigySplit(2.3F), 0.5F) && near(SackGhostFxRules.effigySplit(1.4F), 1.0F)
                        && near(SackGhostFxRules.effigySplit(0.0F), 1.0F)
                        && near(SackGhostFxRules.effigySplit(Float.NaN), 0.0F),
                "the effigy splits from 3.2 blocks and is open at 1.4");
        check(SackGhostFxRules.EFFIGY_RENDER_RANGE == 48.0D, "the effigy is drawn within 48 blocks");

        check(near(SackGhostFxRules.feedbackPulse(-1.0F), 0.0F) && near(SackGhostFxRules.feedbackPulse(0.0F), 0.5F)
                        && near(SackGhostFxRules.feedbackPulse(1.0F), 11.0F / 12.0F)
                        && near(SackGhostFxRules.feedbackPulse(6.0F), 0.5F)
                        && near(SackGhostFxRules.feedbackPulse(12.0F), 0.0F)
                        && near(SackGhostFxRules.feedbackPulse(40.0F), 0.0F),
                "the screen feedback peaks at once and is gone after twelve ticks");
        check(near(SackGhostFxRules.MARKED_FEEDBACK, 1.15F), "a marking hit is 1.15 times as strong");
        check(SackGhostFxRules.flashTriggers(0, 1) && SackGhostFxRules.flashTriggers(5, 6)
                        && SackGhostFxRules.flashTriggers(126, 127) && !SackGhostFxRules.flashTriggers(3, 3)
                        && !SackGhostFxRules.flashTriggers(9, 0) && !SackGhostFxRules.flashTriggers(127, 0),
                "a changed hit counter is a hit, the cleared counter is not");

        float ramp = 0.0F;
        for (int i = 0; i < 10; i++) {
            ramp = SackGhostFxRules.shakeRamp(ramp, true);
        }
        check(near(ramp, 1.0F) && near(SackGhostFxRules.shakeRamp(ramp, true), 1.0F)
                        && near(SackGhostFxRules.shakeRamp(0.05F, false), 0.0F),
                "the sway comes and goes over ten ticks");
        float yawPeak = 0.0F;
        float pitchPeak = 0.0F;
        for (int tick = 0; tick < 4000; tick++) {
            yawPeak = Math.max(yawPeak, Math.abs(SackGhostFxRules.shakeYaw(tick)));
            pitchPeak = Math.max(pitchPeak, Math.abs(SackGhostFxRules.shakePitch(tick)));
        }
        check(yawPeak > 0.5F && yawPeak <= 1.05F && pitchPeak > 0.3F && pitchPeak <= 0.62F,
                "the sway stays within about a degree: yaw " + yawPeak + ", pitch " + pitchPeak);
        context.complete();
    }

    private static boolean near(float actual, float expected) {
        return Math.abs(actual - expected) <= EPSILON;
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
