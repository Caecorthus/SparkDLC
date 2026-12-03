package dev.caecorthus.sparkdlc.health;

import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import net.minecraft.util.Identifier;

/**
 * What a {@link VanillaHitRule} says about one vanilla hit on the body-health pool: how many vanilla damage points
 * it is worth instead of what vanilla worked out, and the death reason of the kill it causes. The two callbacks
 * bracket the settling of the hit ({@link BodyDamageService#onVanillaDamage}: the rules asked about it, the pool
 * and the kill), so the feature that owns the weapon can read what a kill is about to change and settle what the
 * blow costs once its outcome is known; both do nothing by default.
 * {@link VanillaHitRule} 对落在部位血量池上的一次原版受击给出的说明：它折合多少点原版伤害（取代原版自行算出的数值），以及由它
 * 造成的击杀所用的死因。两个回调分别在这次受击结算之前与之后调用（{@link BodyDamageService#onVanillaDamage}：就它询问
 * 规则、写入血量池以及击杀），让拥有该武器的功能得以读取击杀即将改变的状态，并在得知结局后结算这一击的代价；默认均不做任何事。
 */
public interface VanillaHit {
    /**
     * The vanilla damage points of this hit, before the hurt cooldown. / 这次受击的原版伤害点数（受击冷却结算之前）。
     */
    float amount();

    /**
     * The death reason of a kill by this hit, passed to Wathe as this very instance. / 这次受击致死时的死因，原实例传给 Wathe。
     */
    Identifier deathReason();

    /**
     * Declares on the blow this hit is about to become what the weapon owes for it ({@link BodyHit.Builder#whenKillIsPaid},
     * {@link BodyHit.Builder#whenVictimDies}, {@link BodyHit.Builder#onOutcome}), so that the landing settles it once the
     * outcome is final and a wound that bleeds out later pays it by itself (owner ruling 5, 2026-12-03). Called once
     * per blow, while it is built, before {@link #beforeLanding}; also for a blow that only repeats one a vanilla shield
     * stopped ({@code BodyDamageService.landAfterVanillaBlock}), which {@link #beforeLanding} is never called for. Does
     * nothing by default.
     * 在这次受击即将成为的那一击上声明武器为它欠下的东西（{@link BodyHit.Builder#whenKillIsPaid}、
     * {@link BodyHit.Builder#whenVictimDies}、{@link BodyHit.Builder#onOutcome}），由落点在结局确定后结算，之后流血致死的伤口
     * 也会自行支付（所有者裁决 5，2026-12-03）。每一击在构造时调用一次，早于 {@link #beforeLanding}；只是重复一次被原版盾挡下的
     * 受击时（{@code BodyDamageService.landAfterVanillaBlock}）同样调用，而那时从不调用 {@link #beforeLanding}。默认不做任何事。
     */
    default void declare(BodyHit.Builder blow) {
    }

    /**
     * Right before the hit is settled: before any {@link ProtectionRule} is asked about it and before it lands on the
     * pool. Also called for a hit that is then voided or absorbed.
     * 这次受击结算之前：早于就它询问任何 {@link ProtectionRule}，也早于它落到血量池。之后被判无效或被吸收的受击同样会调用。
     */
    default void beforeLanding() {
    }

    /**
     * Right after the hit was settled; {@code outcome} is what {@link BodyDamageService#land} answered: voided,
     * absorbed by a shield, a wound, or lethal, in which case the Wathe kill, whether it was committed or taken
     * back, has already run.
     * 这次受击结算之后；{@code outcome} 即 {@link BodyDamageService#land} 的返回值：无效、被护盾吸收、受伤或致死——致死时
     * Wathe 的击杀（无论落定还是被取消）此时已经执行。
     */
    default void landed(AttackOutcome outcome) {
    }
}
