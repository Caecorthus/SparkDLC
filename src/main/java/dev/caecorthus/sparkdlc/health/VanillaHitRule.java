package dev.caecorthus.sparkdlc.health;

import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * A rule another feature registers ({@link BodyDamageService#registerVanillaHitRule}) to say what a vanilla hit is
 * worth on the body-health pool and why its victim dies: without one, a vanilla hit is worth what vanilla worked out
 * and kills with {@code wathe:vanilla_death}. The health feature names no weapon; a weapon whose plain click is a
 * vanilla attack registers here. Asked only while the pool applies to the victim
 * ({@link BodyDamageService#applies}), in registration order, and the first rule that answers wins. A rule is asked
 * more than once for one hit (when the attack is made and when its damage lands), so answering must change nothing.
 * 其他功能注册的规则（{@link BodyDamageService#registerVanillaHitRule}），用来说明一次原版受击在部位血量池上折合多少伤害、
 * 受害者因何而死：没有规则时，原版受击按原版算出的数值计算，并以 {@code wathe:vanilla_death} 击杀。血量功能不涉及任何武器；
 * 普通左键即原版攻击的武器在此注册。只在血量池适用于受害者时询问（{@link BodyDamageService#applies}），按注册顺序进行，
 * 第一个作答的规则生效。同一次受击会被询问不止一次（发起攻击时与伤害落下时），因此作答不得改变任何状态。
 */
@FunctionalInterface
public interface VanillaHitRule {
    /** What this hit is, or null when the rule does not cover it. / 这次受击的说明；规则不涉及它时返回 null。 */
    @Nullable VanillaHit hitOf(ServerPlayerEntity victim, DamageSource source);
}
