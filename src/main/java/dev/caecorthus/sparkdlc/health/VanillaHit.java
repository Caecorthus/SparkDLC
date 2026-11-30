package dev.caecorthus.sparkdlc.health;

import net.minecraft.util.Identifier;

/**
 * What a {@link VanillaHitRule} says about one vanilla hit on the body-health pool: how many vanilla damage points
 * it is worth instead of what vanilla worked out, and the death reason of the kill it causes. The two callbacks
 * bracket the moment the hit lands on the pool ({@link BodyDamageService#onVanillaDamage}), so the feature that owns
 * the weapon can read what a kill is about to change and settle what a lethal blow costs; both do nothing by
 * default.
 * {@link VanillaHitRule} 对落在部位血量池上的一次原版受击给出的说明：它折合多少点原版伤害（取代原版自行算出的数值），以及由它
 * 造成的击杀所用的死因。两个回调分别在这次受击落到血量池之前与之后调用（{@link BodyDamageService#onVanillaDamage}），
 * 让拥有该武器的功能得以读取击杀即将改变的状态，并结算一次致命一击的代价；默认均不做任何事。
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

    /** Right before the hit lands on the pool. / 这次受击落到血量池之前。 */
    default void beforeLanding() {
    }

    /**
     * Right after the hit landed; {@code lethal} is what {@link BodyDamageService#damageThroughArmor} answered, so
     * the Wathe kill, whether it was committed or absorbed, has already run.
     * 这次受击落下之后；{@code lethal} 即 {@link BodyDamageService#damageThroughArmor} 的返回值，因此 Wathe 的击杀（无论落定还是
     * 被吸收）此时已经执行。
     */
    default void landed(boolean lethal) {
    }
}
