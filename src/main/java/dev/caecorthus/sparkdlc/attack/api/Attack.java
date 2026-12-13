package dev.caecorthus.sparkdlc.attack.api;

import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * One attempt by a player, a weapon or the world to hurt a player in a round, the same object in both damage modes: in
 * classic mode a kill attempt (one {@code GameFunctions.killPlayer} call, {@code attack.ClassicAttack}), in health mode a
 * hit on the body-health pool ({@code health.BodyHit}). The protections ({@link ProtectionRule}) judge an attack by
 * what this interface shows; a rule that needs the pool's detail (which part a hit strikes, its amounts) tests
 * {@code attack instanceof BodyHit} in its own feature. Immutable as far as a rule can tell.
 *
 * <p>What it shows:</p>
 * <ul>
 *     <li>{@link #victim()} and {@link #killer()}: the player who answers for the attack, null when nobody does;</li>
 *     <li>{@link #deathReason()}: the very object the kill of this attack passes to Wathe. Identity matters
 *     (NoellesRoles compares some reasons by reference): compare it with {@code equals}, hand it on unchanged;</li>
 *     <li>{@link #source()}: the vanilla damage source (a classic attack that was not declared by a weapon carries a
 *     stand-in: the killer's attack, else a generic source);</li>
 *     <li>{@link #weapon()}: whether what dealt the attack named its reason (false only for unnamed vanilla damage on
 *     the pool, whose reason is the placeholder {@code wathe:vanilla_death}; every classic kill names its reason);</li>
 *     <li>{@link #origin()}: where it comes from when its caller knows, else null;</li>
 *     <li>{@link #pierce()}, {@link #ignoresShields()} and {@link #offeredToShields()}: how it treats shields. These
 *     are the dispatcher's business, never the rule's;</li>
 *     <li>{@link #forced()}: a forced kill (Wathe's {@code force}), whose cancel Wathe ignores;</li>
 *     <li>{@link #classic()}: a classic kill attempt rather than a pool hit.</li>
 * </ul>
 *
 * 一次攻击：玩家、武器或环境在对局中伤害某名玩家的一次尝试，在两种伤害模式下是同一个对象：原模式下是一次击杀尝试（一次
 * {@code GameFunctions.killPlayer} 调用，{@code attack.ClassicAttack}），血量模式下是落到部位血量池上的一击
 * （{@code health.BodyHit}）。各项保护（{@link ProtectionRule}）按本接口所示内容评判一次攻击；需要血量池细节（击中哪个部位、
 * 数值）的规则在自己的功能里判断 {@code attack instanceof BodyHit}。对规则而言不可变。
 *
 * <p>所示内容：受害者与 {@link #killer()}（为攻击负责的玩家，无人时为 null）；{@link #deathReason()}（这次攻击的击杀传给 Wathe
 * 的那个对象本身，用 {@code equals} 比较、原样传递）；{@link #source()}（原版伤害来源；并非由武器声明的原模式攻击带一个替代来源：
 * 凶手的攻击，否则为通用来源）；{@link #weapon()}（造成它的东西是否为其命名了死因：只有血量池上未命名的原版伤害为 false，
 * 原模式的每次击杀都命名了死因）；{@link #origin()}（调用方知道时的来源位置）；{@link #pierce()}、{@link #ignoresShields()} 与
 * {@link #offeredToShields()}（如何对待护盾，归分发器处理，绝不由规则处理）；{@link #forced()}（强制击杀，Wathe 会忽略其取消）；
 * {@link #classic()}（原模式的击杀尝试而非血量池受击）。</p>
 */
public interface Attack {
    ServerPlayerEntity victim();

    /** The player who answers for the attack, or null. / 为这次攻击负责的玩家，没有则为 null。 */
    @Nullable ServerPlayerEntity killer();

    /** The death reason, as the very object the kill passes on. / 死因，即击杀所传递的那个对象本身。 */
    Identifier deathReason();

    /** The vanilla damage source. / 原版伤害来源。 */
    DamageSource source();

    /** Whether what dealt the attack named its reason. / 造成这次攻击的东西是否为其命名了死因。 */
    boolean weapon();

    /** Where the attack comes from, or null when unknown. / 这次攻击来自何处；未知时为 null。 */
    @Nullable Vec3d origin();

    /**
     * How many absorbing layers the attack itself breaks through; the budget at the shield stage is this raised by
     * the registered {@link PierceFloor}s ({@link Protections#pierceOf}). / 这次攻击自身能击穿多少层吸收护盾；护盾阶段的
     * 额度是它经已注册的 {@link PierceFloor} 提升后的值（{@link Protections#pierceOf}）。
     */
    int pierce();

    /** Whether the attack goes past every shield; immunities still answer it. / 是否越过所有护盾；免疫仍会作答。 */
    boolean ignoresShields();

    /**
     * Whether the shield stage is asked about this attack. / 是否就这次攻击询问护盾阶段。
     */
    boolean offeredToShields();

    /** Whether this is a forced kill (Wathe ignores a cancel). / 是否是强制击杀（Wathe 忽略取消）。 */
    boolean forced();

    /** Whether this is a classic kill attempt rather than a pool hit. / 是否是原模式的击杀尝试而非血量池受击。 */
    boolean classic();

    /**
     * Whether the attack lands as the kill it always was in both modes, never on the pool ({@link Attacks#strike}): it
     * reached its victim through a stand-in that one blow ends (a Raven Form crow resolved to its owner, the knife's
     * precedent), or it carries nothing the pool could take. Its protections still answer it, through the classic
     * hooks, as they answer every kill. Decided by the weapon, once, on the attack (2026-12-03, mode parity): no
     * weapon keeps a stand-in branch of its own.
     * 这次攻击是否在两种模式下都按一贯的击杀落下、从不进入血量池（{@link Attacks#strike}）：它经由一击即结束的替身触及受害者
     * （被解析为其主人的化鸦乌鸦，沿用小刀的先例），或它不带任何血量池可承受的东西。各项保护仍经原模式钩子对它作答，与对待每次击杀
     * 相同。由武器在攻击上一次性决定（2026-12-03，模式互通）：没有武器再保留自己的替身分支。
     */
    default boolean outright() {
        return false;
    }

    /**
     * Called once by {@link Attacks#strike} when the attack it landed in classic mode (or {@linkplain #outright
     * outright}) has its final {@code outcome}: runs the consequences the attack declared, with classic timing. Never
     * called by a rule. The pool's landing settles the attacks it lands itself, with the pool's timing (for a
     * {@code health.BodyHit}, which hands to a later bleed-out what a wound leaves owed; 2026-12-03).
     * 由 {@link Attacks#strike} 在其以原模式（或{@linkplain #outright 直接击杀}）落下的攻击得出最终 {@code outcome} 时调用一次：以原模式的
     * 时机执行这次攻击声明的后果。规则绝不调用它。血量池的落点自行结算它所落下的攻击，采用血量池的时机（{@code health.BodyHit}
     * 会把伤势尚欠的部分交给之后的流血致死；2026-12-03）。
     */
    default void settled(AttackOutcome outcome) {
    }

    /**
     * Told, before the attack is settled, the id of the registered protection whose {@link ProtectionAnswer#voided()}
     * ended it, so a consequence can tell one immunity's void from another's: in classic mode by {@link Attacks#strike}
     * (the protection the classic attack recorded as its stop), on the pool by {@link Protections#decide}. Never called
     * for an attack no registered protection voided (one that landed, was absorbed, or was turned away before any rule
     * was asked). Never called by a rule.
     * 在攻击结算之前，被告知以 {@link ProtectionAnswer#voided()} 结束它的已注册保护的 id，使后果能够区分是哪一项免疫判其无效：
     * 原模式下由 {@link Attacks#strike} 告知（原模式攻击记录为其挡下者的保护），血量池上由 {@link Protections#decide} 告知。
     * 没有被已注册保护判为无效的攻击（已落下、被吸收、或在询问任何规则之前就被挡在外面）永不被告知。规则绝不调用它。
     */
    default void voidedBy(Identifier protection) {
    }
}
