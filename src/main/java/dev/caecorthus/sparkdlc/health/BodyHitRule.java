package dev.caecorthus.sparkdlc.health;

/**
 * A rule another feature registers to answer a hit on the body-health pool BEFORE it lands: an immunity
 * ({@link BodyDamageService#registerImmunity}) or a shield ({@link BodyDamageService#registerShield}). The owner's
 * rule (2026-11-30): a shield takes one whole hit, whatever its size, in the wearer's place and is consumed by it;
 * the protected player is not hurt. The health feature names no protection; each one registers here.
 *
 * <p><b>When a rule is asked.</b> Once per hit, on the server thread, after the hit is known as a whole
 * ({@link BodyHit}) and before anything of it has touched the pool, the armour or the kill. Only for a hit that
 * carries damage on a victim who is not a spectator. The two lists are two stages, each in registration order
 * ({@link BodyHitDispatch}):</p>
 * <ol>
 *     <li>every immunity, for every hit, whoever or whatever caused it; the first {@link BodyHitAnswer#voided()}
 *     ends the hit and nothing after it is asked, so no shield is ever spent on a hit an immunity stops;</li>
 *     <li>every shield, only for a hit that is {@linkplain BodyHit#offeredToShields() offered to shields}: one a
 *     player answers for or a weapon dealt, of any size, down to a 0.1 click. Damage nobody answers for and no
 *     weapon dealt (a fall, fire, drowning) is not offered and lands as it always did, and neither is a hit that
 *     {@linkplain BodyHit#ignoresShields() ignores shields}. The first answer that stops the hit ends it; a spent
 *     layer and a scaling let the next shield be asked.</li>
 * </ol>
 * <p>A stage is a place in the order and a scope, not a limit on the answers: every {@link BodyHitAnswer} means the
 * same in both. A consumable layer belongs in the shield list, or a fall would consume it.</p>
 *
 * <p>Every caller lands a hit only where the pool applies to the victim ({@link BodyDamageService#applies}), so a
 * rule is never asked with health mode off or for a player outside a round.</p>
 *
 * <p><b>What a rule may do while answering.</b> Read anything. Spend its own layer, and show and record that as the
 * protection does: by the time it answers {@link BodyHitAnswer#absorbed()}, {@link BodyHitAnswer#blocked()} or
 * {@link BodyHitAnswer#spent()} the layer is gone, whatever the dispatcher then makes of the hit (a piercing hit
 * goes on through an absorbing layer, and that layer stays spent). A rule that answered {@code absorbed} to a hit
 * that still pierces is asked again at once about the same hit, for its next layer, until it answers something
 * else: each ask spends one real layer or passes ({@link BodyHitDispatch}). Its kill hook is not asked again: while
 * the kill of a lethal hit runs, {@link BodyHitScope#shieldsAnswered} says so, and a kill hook of the same
 * protection answers "not mine" there.</p>
 *
 * <p><b>What a rule must not do.</b> Write the pool ({@link BodyHealthComponent}), wear armour, call
 * {@code GameFunctions.killPlayer} or anything else that kills, revives or removes the victim before it returns, or
 * land another hit on the same victim. Spend anything when it answers {@link BodyHitAnswer#pass()} or
 * {@link BodyHitAnswer#voided()}. Decide by the size of the hit whether a layer is worth spending: every offered hit
 * costs a layer. Look at {@link BodyHit#pierce()} to decide its answer: piercing is the dispatcher's.</p>
 *
 * <p><b>The death reason.</b> {@link BodyHit#deathReason()} is the very object the kill of this hit passes to Wathe.
 * NoellesRoles compares some reasons by reference, so a rule compares it with {@code equals} against its own tables
 * and hands it on as it is; it never rebuilds an {@code Identifier} to pass along.</p>
 *
 * 其他功能注册的规则，用来在一次受击落到部位血量池<b>之前</b>作答：免疫（{@link BodyDamageService#registerImmunity}）或护盾
 * （{@link BodyDamageService#registerShield}）。所有者的规则（2026-11-30）：护盾替佩戴者承受一整次受击，无论大小，并被它消耗；
 * 被护者不会受伤。血量功能不涉及任何保护；每种保护都在此注册。
 *
 * <p><b>何时询问规则。</b>每次受击一次，在服务端线程上，在这一击已作为整体确定（{@link BodyHit}）之后、其任何部分触及血量池、
 * 护甲或击杀之前。只针对带有伤害、且受害者不是旁观者的受击。两张列表即两个阶段，各自按注册顺序进行
 * （{@link BodyHitDispatch}）：</p>
 * <ol>
 *     <li>所有免疫，针对每一次受击，不论由谁或由什么造成；第一个 {@link BodyHitAnswer#voided()} 即结束这一击，其后不再询问
 *     任何规则，因此被免疫挡下的受击绝不会消耗护盾；</li>
 *     <li>所有护盾，只针对{@linkplain BodyHit#offeredToShields() 交给护盾}的受击：有玩家为之负责、或由武器造成的受击，无论
 *     大小，哪怕是 0.1 的一次点击。无人负责且并非武器造成的伤害（摔落、火焰、溺水）不交给护盾，照旧落下；
 *     {@linkplain BodyHit#ignoresShields() 无视护盾}的受击同样不交给护盾。第一个挡下这一击的答复即结束它；被消耗的一层与缩放
 *     则让下一个护盾继续被询问。</li>
 * </ol>
 * <p>阶段只是顺序中的位置与适用范围，并不限制答复的种类：每种 {@link BodyHitAnswer} 在两个阶段含义相同。可消耗的护盾层应当
 * 注册在护盾列表里，否则一次摔落也会消耗它。</p>
 *
 * <p>所有调用方都只在血量池适用于受害者时（{@link BodyDamageService#applies}）才让受击落下，因此血量模式关闭时、或对于对局
 * 之外的玩家，规则从不会被询问。</p>
 *
 * <p><b>规则作答时可以做什么。</b>读取任何东西。扣除自己的那一层，并像该保护一贯的那样表现与记录：当它答复
 * {@link BodyHitAnswer#absorbed()}、{@link BodyHitAnswer#blocked()} 或 {@link BodyHitAnswer#spent()} 时，那一层已经没了，
 * 不论分发器随后如何处置这一击（带穿透的一击会穿过吸收它的那一层继续，而那一层仍然算已消耗）。对仍有穿透的受击答复了
 * {@code absorbed} 的规则，会立即就同一次受击、为其下一层再次被询问，直到它给出别的答复：每次询问要么扣掉真实的一层，要么放行
 * （{@link BodyHitDispatch}）。它的击杀钩子不会再被询问：致死受击的击杀执行期间，{@link BodyHitScope#shieldsAnswered} 会说明
 * 这一点，同一保护的击杀钩子在那里应回答“与我无关”。</p>
 *
 * <p><b>规则不得做什么。</b>写入血量池（{@link BodyHealthComponent}）、损耗护甲、在返回之前调用
 * {@code GameFunctions.killPlayer} 或任何其他会击杀、复活或移除受害者的逻辑，或对同一受害者再落下一次受击。在答复
 * {@link BodyHitAnswer#pass()} 或 {@link BodyHitAnswer#voided()} 时消耗任何东西。根据受击的大小来决定是否值得消耗一层：
 * 每一次交给它的受击都要花掉一层。查看 {@link BodyHit#pierce()} 来决定答复：穿透由分发器处理。</p>
 *
 * <p><b>死因。</b>{@link BodyHit#deathReason()} 就是这一击的击杀传给 Wathe 的那个对象本身。NoellesRoles 对部分死因按引用
 * 比较，因此规则用 {@code equals} 与自己的表比较，并原样向后传递；绝不重新构造一个 {@code Identifier} 再传下去。</p>
 */
@FunctionalInterface
public interface BodyHitRule {
    /**
     * The rule's answer to {@code hit}; never null. See the interface comment for what it may and may not do.
     * 规则对 {@code hit} 的答复；不得为 null。可以做与不得做的事见接口注释。
     */
    BodyHitAnswer answer(BodyHit hit);
}
