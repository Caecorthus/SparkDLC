package dev.caecorthus.sparkdlc.attack.api;

/**
 * A protection: answers an {@link Attack} BEFORE it lands, in one fixed order, once per attack, the same way in both
 * damage modes. Registered with an id by the feature that owns it, as an immunity ({@link Protections#registerImmunity})
 * or a shield ({@link Protections#registerShield}). The owner's rule (2026-11-30): a shield takes one whole attack,
 * whatever its size, in the wearer's place and is consumed by it; the protected player is not hurt.
 *
 * <p><b>When a rule is asked.</b> Once per attack, on the server thread, before anything of it has landed. The two
 * lists are two stages, each in registration order ({@code attack.ProtectionDispatch}):</p>
 * <ol>
 *     <li>every immunity, for every attack, whoever or whatever caused it; the first {@link ProtectionAnswer#voided()}
 *     ends the attack and nothing after it is asked, so no shield is ever spent on an attack an immunity stops;</li>
 *     <li>every shield, only for an attack {@linkplain Attack#offeredToShields() offered to shields}. The first answer
 *     that stops the attack ends it; a spent layer and a scaling let the next shield be asked.</li>
 * </ol>
 * <p>On the body-health pool the landing asks both lists in one go before the hit lands. In classic mode each
 * protection keeps its kill hook where it always was (that order is Wathe's and is behaviour), and the hook's body is
 * one line, {@link ClassicProtection#cancels} / {@link ClassicProtection#before}, which asks this same rule about the
 * current classic attack with the same arithmetic on the attack's one pierce budget.</p>
 *
 * <p>A stage is a place in the order and a scope, not a limit on the answers: every {@link ProtectionAnswer} means the
 * same in both. A consumable layer belongs in the shield list, or a fall would consume it on the pool.</p>
 *
 * <p><b>What a rule may do while answering.</b> Read anything. Spend its own layer, and show and record that as the
 * protection does: by the time it answers {@link ProtectionAnswer#absorbed()}, {@link ProtectionAnswer#blocked()} or
 * {@link ProtectionAnswer#spent()} the layer is gone, whatever the dispatcher then makes of the attack. A rule that
 * answered {@code absorbed} to an attack that still pierces is asked again at once about the same attack, for its next
 * layer, until it answers something else. Its kill hook is not asked again: while the kill of a pool hit the rules
 * have answered runs, {@link AttackScope#answered} says so and the adapter stands down.</p>
 *
 * <p><b>What a rule must not do.</b> Write the pool, wear armour, call {@code GameFunctions.killPlayer} or anything
 * else that kills, revives or removes the victim before it returns, or start another attack on the same victim.
 * Spend anything when it answers {@link ProtectionAnswer#pass()} or {@link ProtectionAnswer#voided()}. Decide by the
 * size of the attack whether a layer is worth spending. Look at {@link Attack#pierce()} to decide its answer:
 * piercing is the dispatcher's.</p>
 *
 * <p><b>The death reason.</b> {@link Attack#deathReason()} is the very object the kill passes to Wathe; a rule compares
 * it with {@code equals} and hands it on as it is.</p>
 *
 * 一项保护：在一次 {@link Attack} 落下<b>之前</b>作答，顺序固定，每次攻击只问一次，两种伤害模式下方式相同。由拥有它的功能带 id
 * 注册为免疫（{@link Protections#registerImmunity}）或护盾（{@link Protections#registerShield}）。所有者的规则（2026-11-30）：
 * 护盾替佩戴者承受一整次攻击，无论大小，并被它消耗；被护者不会受伤。
 *
 * <p><b>何时询问。</b>每次攻击一次，在服务端线程上，在它的任何部分落下之前。两张列表即两个阶段，各自按注册顺序
 * （{@code attack.ProtectionDispatch}）：先是所有免疫，针对每一次攻击，第一个 {@link ProtectionAnswer#voided()} 即结束它，护盾
 * 不会为被免疫挡下的攻击消耗；然后是所有护盾，只针对{@linkplain Attack#offeredToShields() 交给护盾}的攻击，第一个挡下它的答复
 * 即结束它，被消耗的一层与缩放则让下一个护盾继续被询问。血量池在受击落下之前一次问完两张列表。原模式下每项保护的击杀钩子留在
 * 原处（那是 Wathe 的顺序，即行为），钩子体只有一行 {@link ClassicProtection#cancels} / {@link ClassicProtection#before}，
 * 以同样的算术、在这次攻击唯一的穿透额度上，就当前的原模式攻击询问这同一条规则。</p>
 *
 * <p>阶段只是顺序中的位置与范围，不限制答复种类。可消耗的护盾层应注册在护盾列表里，否则血量池上的一次摔落也会消耗它。</p>
 *
 * <p><b>作答时可以做什么。</b>读取任何东西；扣除自己的那一层并照常表现与记录：答复 {@code absorbed}、{@code blocked} 或
 * {@code spent} 时那一层已经没了。对仍有穿透的攻击答复了 {@code absorbed} 的规则会立即就同一次攻击、为下一层再被询问，直到
 * 给出别的答复。它的击杀钩子不会再被问：血量池上规则已作答的受击，其击杀执行期间 {@link AttackScope#answered} 会说明这一点，
 * 适配器随即让位。</p>
 *
 * <p><b>不得做什么。</b>写入血量池、损耗护甲、在返回前调用 {@code GameFunctions.killPlayer} 或其他会击杀、复活或移除受害者的
 * 逻辑，或对同一受害者发起另一次攻击；答复 {@code pass} 或 {@code voided} 时消耗任何东西；按攻击大小决定是否值得消耗一层；
 * 查看 {@link Attack#pierce()} 来决定答复（穿透归分发器处理）。</p>
 *
 * <p><b>死因。</b>{@link Attack#deathReason()} 就是击杀传给 Wathe 的那个对象本身；规则用 {@code equals} 比较并原样传递。</p>
 */
@FunctionalInterface
public interface ProtectionRule {
    /**
     * The rule's answer to {@code attack}; never null. / 规则对 {@code attack} 的答复；不得为 null。
     */
    ProtectionAnswer answer(Attack attack);
}
