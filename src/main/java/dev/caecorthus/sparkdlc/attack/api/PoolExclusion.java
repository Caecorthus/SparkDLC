package dev.caecorthus.sparkdlc.attack.api;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * A rule that keeps an attack the pool would cover off the pool, so that it stays the classic kill it always was (the
 * Saint's gun shot, which never kills and roots its victim). Registered with an id by the feature that owns it
 * ({@link Attacks#registerPoolExclusion}); any yes keeps the attack off. It only reads.
 * 一条让血量池本会覆盖的攻击不进入血量池、保持一贯原模式击杀的规则（圣徒的一枪：从不致死，禁锢受害者）。由拥有它的功能带 id 注册
 * （{@link Attacks#registerPoolExclusion}）；任一答“是”即不进入。只读取。
 */
@FunctionalInterface
public interface PoolExclusion {
    /** Whether the attack on {@code victim} stays off the pool. / 对 {@code victim} 的攻击是否不进入血量池。 */
    boolean keepsOffPool(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier deathReason);
}
