package dev.caecorthus.sparkdlc.role.neutral.fiend;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Dormant Fiend kill immunity (D3), one rule ({@link #answer}) asked about every attack in both damage modes: on the
 * pool before the hit lands, in classic mode by {@code GameFunctionsFiendImmunityMixin}. Server only. Every victim
 * that is not a dormant Fiend returns at once, so no other role, weapon or death reason reaches the reaction path.
 * 休眠魔人击杀免疫（D3），一条规则（{@link #answer}），两种伤害模式下都就每次攻击询问：血量池在受击落下前询问，原模式由
 * {@code GameFunctionsFiendImmunityMixin} 询问。仅服务端。凡不是休眠魔人的受害者立即返回，因此其他职业、武器与死因都不会进入反应路径。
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
     * The immunity as a barrier, the same in both damage modes ({@code SparkDLC#registerProtections}): {@code blocked},
     * so the attack does nothing and its attacker pays what a kill costs. The feign death and the hit reaction run only
     * when it blocks (C3), and a failing one never weakens the immunity; every blocked attack is lethal force (owner
     * answer 2026-10-16): it starts the 20 s feign death first, so the reaction's Speed III can wait for the revival,
     * and it pays the Fiend by weapon class, once per blocked attack (owner's rule of 2026-11-30, a blocked hit is a
     * blocked kill attempt). While the Fiend feigns, a fall is blocked too ({@link FiendFeignRules#shieldsWhileFeigning}).
     * It is asked about every attack, an un-attributed one included, in the place its kill hook has among the immunity
     * hooks (HEAD 1090, after the Otherworld void, before the Charon's pardon); the hook,
     * {@code GameFunctionsFiendImmunityMixin}, asks it through {@code ClassicProtection}. A knife attack counts as a
     * hand-held knife when it is resolved in the stab scope ({@link FiendStabScope#isStabbing}: every stab through
     * Wathe's receiver, the raised stance's included) or is the plain click of the knife on the pool
     * ({@link FiendStabScope#isKnifeClick}). {@code force} is ignored ({@link #blocksDeath}).
     * 免疫作为一道屏障，两种伤害模式相同（{@code SparkDLC#registerProtections}）：答复 {@code blocked}，因此这次攻击不产生效果，其
     * 攻击者付出一次击杀的代价。假死与受击反应仅在挡下时触发（C3），且二者出错绝不削弱免疫；每次被挡下的攻击都算致命武力（所有者
     * 2026-10-16 回答）：先开始 20 秒假死，受击反应的速度 III 才能等到复活时给予；并按武器类别给魔人奖励，每挡下一次攻击一次（所有者
     * 2026-11-30 的规则：被挡下的受击就是被挡下的击杀尝试）。魔人假死期间，坠落同样被挡下（{@link FiendFeignRules#shieldsWhileFeigning}）。
     * 它就每次攻击（包括无归属的攻击）被询问，位置与其击杀钩子在免疫钩子中的位置相同（HEAD 1090，里世界作废之后、卡戎宽恕之前）；
     * 钩子 {@code GameFunctionsFiendImmunityMixin} 经 {@code ClassicProtection} 询问它。刀的攻击在刺击作用域内结算时
     * （{@link FiendStabScope#isStabbing}：经由 Wathe 接收器的每一次刺击，包括举刀架势的刺击），或者是血量池上小刀的普通左键时
     * （{@link FiendStabScope#isKnifeClick}），算作手持刀。不看 {@code force}（{@link #blocksDeath}）。
     */
    public static ProtectionAnswer answer(Attack attack) {
        ServerPlayerEntity killer = attack.killer();
        boolean handHeldKnife = FiendStabScope.isStabbing(killer)
                || attack instanceof BodyHit bodyHit && FiendStabScope.isKnifeClick(bodyHit);
        return intercept(attack.victim(), killer, attack.deathReason(), attack.forced(), handHeldKnife)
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
