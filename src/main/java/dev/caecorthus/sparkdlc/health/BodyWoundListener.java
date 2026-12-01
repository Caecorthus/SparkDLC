package dev.caecorthus.sparkdlc.health;

/**
 * Told what a hit really did to the body, once it has settled: registered with
 * {@link BodyDamageService#registerWoundListener} by a feature that reads wounds (the body conditions,
 * {@code health.condition}), so the core names no such feature. Called on the server thread from the landing point
 * ({@link BodyDamageService#land(BodyHit, Runnable)}, step 8), after the hit's kill and rollback, never for a hit
 * that was voided or absorbed and never for the damage of a condition ({@link BodyHit#condition()}).
 *
 * <p>{@code lost} is indexed by {@link BodyPart#ordinal()}: the body points each part lost to this hit and still
 * lacks now (0 for a part it left whole; a victim who died has a restored pool and so lacks nothing; a kill that was
 * taken back lacks what the rollback did not give back). At least one entry is positive. The array is the listener's
 * own. A listener must not land another hit from inside this call; it records what it needs and acts later.</p>
 *
 * 在一次受击结算完毕后，被告知它对身体实际造成了什么：由读取伤口的功能（伤病状态，{@code health.condition}）通过
 * {@link BodyDamageService#registerWoundListener} 注册，因此核心不点名任何此类功能。在服务端线程上由落点调用
 * （{@link BodyDamageService#land(BodyHit, Runnable)} 第 8 步），位于这一击的击杀与回滚之后；被判无效或被吸收的受击绝不会
 * 调用，伤病状态造成的伤害（{@link BodyHit#condition()}）也绝不会调用。
 *
 * <p>{@code lost} 以 {@link BodyPart#ordinal()} 为下标：每个部位因这一击失去、且此刻仍然缺少的部位伤害点数（未受影响的部位为
 * 0；死亡的受害者血量池已恢复，因此不缺少任何血量；被取消的击杀只剩回滚没有补回的部分）。至少有一项为正。该数组归监听器所有。
 * 监听器不得在这次调用内部再落下另一击；它只记录所需内容，稍后再行动。</p>
 */
@FunctionalInterface
public interface BodyWoundListener {
    void onWound(BodyHit hit, int[] lost);
}
