package dev.caecorthus.sparkdlc.attack.api;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * The landing of health mode, which the body-health feature registers at start-up ({@link Attacks#registerPoolLanding});
 * the core names no feature. It says which victims it covers and lands an attack on the pool: it asks the protections
 * once ({@link Protections#decide}), writes the hit, runs {@code kill} only when the pool is lethal (inside
 * {@link AttackScope#runAnswered}), and settles the attack's consequences itself, with the pool's timing (not
 * through {@link Attack#settled}, which is classic mode's).
 * 血量模式的落点，由部位血量功能在启动时注册（{@link Attacks#registerPoolLanding}）；核心不点名任何功能。它说明覆盖哪些受害者，
 * 并让一次攻击落到血量池上：询问各项保护一次（{@link Protections#decide}），写入这一击，仅在血量池致死时执行 {@code kill}（在
 * {@link AttackScope#runAnswered} 之内），并以血量池的时机自行结算攻击的后果（不经 {@link Attack#settled}，那是原模式的）。
 */
public interface PoolLanding {
    /** Whether damage to {@code victim} goes to the pool now. / 此刻对 {@code victim} 的伤害是否计入血量池。 */
    boolean covers(ServerPlayerEntity victim);

    /** Lands {@code attack} on the pool, {@code kill} being its kill. / 让 {@code attack} 落到血量池上，{@code kill} 为其击杀。 */
    AttackOutcome land(Attack attack, Runnable kill);
}
