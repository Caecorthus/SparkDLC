package dev.caecorthus.sparkdlc.attack.api;

/**
 * Transitional (2026-12-03, mode parity, core step): a pierce budget that a weapon still keeps in a scope of its own
 * around its classic kill call (the AXMC's and the Dream's {@code UsecShieldPierce} scope), which the native and the
 * not yet converted layers still spend directly. A classic attack spends its own budget first and then asks the
 * reserves in registration order ({@link Protections#registerClassicPierceReserve}), so a converted protection and an
 * unconverted one draw on the same budget for one kill. Removed once those weapons declare their pierce on the attack
 * ({@link Attacks#strike}). Never asked on the pool, where the hit carries its pierce.
 * 过渡用（2026-12-03，模式互通核心步骤）：武器仍在其原模式击杀调用外围、以自己的作用域保存的穿透额度（AXMC 与巨幕的
 * {@code UsecShieldPierce} 作用域），原生层与尚未转换的护盾层仍直接花费它。原模式攻击先花自己的额度，再按注册顺序询问这些储备
 * （{@link Protections#registerClassicPierceReserve}），因此同一次击杀中已转换与未转换的保护花的是同一份额度。待这些武器在攻击上
 * 声明穿透（{@link Attacks#strike}）后移除。血量池上从不询问：受击自带穿透。
 */
@FunctionalInterface
public interface ClassicPierceReserve {
    /** Spends one pierce of {@code attack} from this reserve; true if one was left. / 从本储备为 {@code attack} 花一次穿透；有剩余时为 true。 */
    boolean trySpend(Attack attack);
}
