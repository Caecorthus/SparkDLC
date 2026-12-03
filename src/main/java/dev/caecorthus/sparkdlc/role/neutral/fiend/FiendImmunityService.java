package dev.caecorthus.sparkdlc.role.neutral.fiend;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Dormant Fiend kill immunity (D3), decided for {@code GameFunctionsFiendImmunityMixin} and, in health mode, for every
 * hit on the body-health pool ({@link #answerHit}). Server only. Every victim that is not a dormant Fiend returns at
 * once, so no other role, weapon or death reason reaches the reaction path.
 * 休眠魔人击杀免疫（D3），供 {@code GameFunctionsFiendImmunityMixin} 判定，血量模式下也对部位血量池上的每次受击判定
 * （{@link #answerHit}）。仅服务端。凡不是休眠魔人的受害者立即返回，因此其他职业、武器与死因都不会进入反应路径。
 */
public final class FiendImmunityService {
    /**
     * The dormant Fiend as a protection (an immunity that blocks). Not saved, not on the wire.
     * 休眠魔人作为一项保护（挡下受击的免疫）。不保存，也不上线路。
     */
    public static final Identifier DORMANT_PROTECTION = SparkDLC.id("dormant_fiend");

    private FiendImmunityService() {
    }

    /**
     * Returns true when the kill must be cancelled; the feign death and the hit reaction run only then (C3), and a
     * failing one never weakens the immunity. Every cancelled kill is lethal force (owner answer 2026-10-16): it starts
     * the 20 s feign death first, so the reaction's Speed III can wait for the revival. While the Fiend feigns, a fall
     * is cancelled too ({@link FiendFeignRules#shieldsWhileFeigning}).
     * 返回 true 表示必须取消此次击杀；仅在此时触发假死与受击反应（C3），且二者出错绝不削弱免疫。每次被取消的击杀都算致命武力
     * （所有者 2026-10-16 回答）：先开始 20 秒假死，受击反应的速度 III 才能等到复活时给予。魔人假死期间，坠落同样被取消
     * （{@link FiendFeignRules#shieldsWhileFeigning}）。
     */
    public static boolean interceptKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                        @Nullable Identifier deathReason, boolean force) {
        return intercept(victim, killer, deathReason, force, FiendStabScope.isStabbing(killer));
    }

    /**
     * The immunity on a hit of the body-health pool ({@code SparkDLC#registerProtections}): a barrier
     * ({@code blocked}), so the hit does nothing and its attacker pays what a kill costs, exactly as for a kill this
     * immunity cancels. It is {@link #interceptKill} itself, run once per hit: a hit it blocks starts the feign and
     * pays the Fiend by weapon class, once per blocked hit as once per blocked kill (owner's rule of 2026-11-30, a
     * blocked hit is a blocked kill attempt). It is registered among the immunities, in the place its kill hook has
     * among the kill vetoes (after the Otherworld void, before Stands Firm), so it is asked about every hit, an
     * un-attributed one included, as its kill hook is asked about every kill. A knife hit counts as a hand-held knife
     * when it is resolved in the stab scope ({@link FiendStabScope#isStabbing}: every stab through Wathe's receiver,
     * the raised stance's included) or is the plain click of the knife ({@link FiendStabScope#isKnifeClick}).
     * 部位血量池上一次受击的免疫（{@code SparkDLC#registerProtections}）：一道屏障（{@code blocked}），因此这一击不产生效果，其
     * 攻击者付出一次击杀的代价，与此免疫取消的击杀完全一样。它就是 {@link #interceptKill} 本身，每次受击执行一次：被挡下的受击开始
     * 假死，并按武器类别给魔人奖励，每挡下一击一次，与每挡下一次击杀一次相同（所有者 2026-11-30 的规则：被挡下的受击就是被挡下的
     * 击杀尝试）。它注册在免疫之中，位置与其击杀钩子在击杀否决中的位置相同（里世界作废之后、立场坚定之前），因此与其击杀钩子对
     * 每次击杀都被询问一样，它对每次受击（包括无归属的受击）都被询问。刀的受击在刺击作用域内结算时（{@link FiendStabScope#isStabbing}：
     * 经由 Wathe 接收器的每一次刺击，包括举刀架势的刺击），或者是小刀的普通左键时（{@link FiendStabScope#isKnifeClick}），算作手持刀。
     */
    public static ProtectionAnswer answerHit(Attack hit) {
        ServerPlayerEntity killer = hit.killer();
        boolean handHeldKnife = FiendStabScope.isStabbing(killer)
                || hit instanceof BodyHit bodyHit && FiendStabScope.isKnifeClick(bodyHit);
        return intercept(hit.victim(), killer, hit.deathReason(), false, handHeldKnife)
                ? ProtectionAnswer.blocked()
                : ProtectionAnswer.pass();
    }

    private static boolean intercept(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                     @Nullable Identifier deathReason, boolean force, boolean handHeldKnife) {
        if (!FiendParticipation.isDormantFiend(victim)) {
            return false;
        }
        if (!blocksDeath(true, deathReason, force)
                && !FiendFeignRules.shieldsWhileFeigning(FiendFeignService.isFeigning(victim), deathReason)) {
            return false;
        }
        try {
            FiendFeignService.onBlockedKill(victim, deathReason);
        } catch (RuntimeException exception) {
            SparkDLC.LOGGER.error("Fiend feign death failed; the kill stays cancelled.", exception);
        }
        try {
            FiendReactionService.onBlockedHit(victim, killer, deathReason, handHeldKnife);
        } catch (RuntimeException exception) {
            SparkDLC.LOGGER.error("Fiend hit reaction failed; the kill stays cancelled.", exception);
        }
        return true;
    }

    /**
     * Pure D3 decision. {@code force} is deliberately ignored: forced and piercing kills (bell toll, time curse,
     * gun punishment) are blocked too; only the {@link FiendRules#mayDie} reasons pass.
     * 纯 D3 判定。刻意忽略 {@code force}：强制与穿透击杀（丧钟、时间诅咒、误击惩罚）同样被拦截；只有
     * {@link FiendRules#mayDie} 的死因放行。
     */
    public static boolean blocksDeath(boolean dormantFiend, @Nullable Identifier deathReason, boolean force) {
        return dormantFiend && !FiendRules.mayDie(deathReason);
    }
}
