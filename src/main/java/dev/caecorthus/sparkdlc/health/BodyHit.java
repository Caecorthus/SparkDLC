package dev.caecorthus.sparkdlc.health;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.ProtectionRule;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxRules;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * One whole hit on the body-health pool, as it is before it lands: everything a {@link ProtectionRule} judges it by,
 * and what {@link BodyDamageService#land} then writes. Immutable. Built by whoever deals the damage
 * ({@link #of}), right before landing it; the three older entry points of {@link BodyDamageService} build one
 * themselves. A weapon that strikes along a ray, a projectile's flight or the shooter's look has the struck part
 * resolved for it ({@link Builder#onRay}, {@link Builder#onProjectile}, {@link Builder#onLook}).
 *
 * <p>What a rule reads:</p>
 * <ul>
 *     <li>{@link #victim()}, and {@link #killer()}: the player who answers for the hit, null when nobody does;</li>
 *     <li>{@link #deathReason()}: the very object the kill of this hit passes to Wathe. Identity matters:
 *     NoellesRoles compares some reasons by reference. Compare it with {@code equals}, hand it on unchanged, never
 *     rebuild it;</li>
 *     <li>{@link #source()}: the vanilla damage source (it decides whether armour is bypassed);</li>
 *     <li>{@link #weapon()}: whether the hit has a weapon identity, i.e. its death reason was chosen by what dealt
 *     it. False only for vanilla damage that no {@link VanillaHitRule} names (a fall, fire, an unnamed punch), whose
 *     reason is the placeholder {@code wathe:vanilla_death};</li>
 *     <li>{@link #amount()} and {@link #amount(BodyPart)}: the vanilla damage points of the hit, in all and on each
 *     part, before any rule and before armour (×10 on the pool). For a hit shared over a set of parts the amount of
 *     a part is its share as the pool stood when the hit was built;</li>
 *     <li>{@link #origin()}: where the hit comes from (the striker's eyes, the blast centre), when its caller knows;
 *     null means unknown, and a rule that needs a direction decides what that is worth;</li>
 *     <li>{@link #pierce()} and {@link #ignoresShields()}: how the hit treats shields. They are the dispatcher's
 *     business ({@code attack.ProtectionDispatch}), shown for records and presentation only.</li>
 * </ul>
 *
 * <p>Shields are asked only about a hit {@link #offeredToShields()} (owner, 2026-11-30): every hit a player answers
 * for or a weapon dealt, down to a 0.1 click; not damage nobody answers for and no weapon dealt.</p>
 *
 * <p>A hit is the pool's {@link Attack} ({@link #classic()} false): the one entry point {@code Attacks.strike} lands
 * it here where the pool covers the victim, and a weapon declares on its builder what the attack costs or earns
 * ({@link Builder#whenVictimDies}, {@link Builder#whenKillIsPaid}, {@link Builder#punishment}, {@link Builder#onOutcome});
 * the entry point settles them once the outcome is final (classic mode {@link #settled}, the pool {@link #settledOnPool})
 * and the pool hands what a wound still owes to a later bleed-out by itself. The same built hit is the attack in both
 * modes: in classic mode its pool damage is simply never written.</p>
 *
 * 落到部位血量池上的一整次受击在落下之前的样子：{@link ProtectionRule} 据以评判的一切，以及 {@link BodyDamageService#land} 随后
 * 写入的内容。不可变。由造成伤害的一方在落下之前构造（{@link #of}）；{@link BodyDamageService} 原有的三个入口会自行构造。
 * 沿射线、投射物飞行轨迹或射手视线命中的武器可由此求出被击中的部位（{@link Builder#onRay}、{@link Builder#onProjectile}、
 * {@link Builder#onLook}）。
 *
 * <p>规则读取的内容：</p>
 * <ul>
 *     <li>{@link #victim()} 与 {@link #killer()}：为这一击负责的玩家，无人负责时为 null；</li>
 *     <li>{@link #deathReason()}：这一击的击杀传给 Wathe 的那个对象本身。对象身份很重要：NoellesRoles 对部分死因按引用比较。
 *     用 {@code equals} 比较，原样向后传递，绝不重新构造；</li>
 *     <li>{@link #source()}：原版伤害来源（决定是否无视护甲）；</li>
 *     <li>{@link #weapon()}：这一击是否有武器身份，即其死因是由造成它的东西选定的。只有没有任何 {@link VanillaHitRule} 为之
 *     命名的原版伤害（摔落、火焰、未命名的拳击）才为 false，其死因是占位用的 {@code wathe:vanilla_death}；</li>
 *     <li>{@link #amount()} 与 {@link #amount(BodyPart)}：这一击的原版伤害点数，总量与各部位上的量，尚未经过任何规则与护甲
 *     （落到血量池时 ×10）。对于由一组部位分担的受击，某部位的量是构造这一击时按当时血量池算出的份额；</li>
 *     <li>{@link #origin()}：这一击来自何处（出手者的眼睛、爆心），调用方知道时才有；null 表示未知，需要方向的规则自行决定
 *     如何对待；</li>
 *     <li>{@link #pierce()} 与 {@link #ignoresShields()}：这一击如何对待护盾。它们由分发器处理（{@code attack.ProtectionDispatch}），
 *     在此仅供记录与表现使用。</li>
 * </ul>
 *
 * <p>只有 {@link #offeredToShields()} 的受击才会询问护盾（所有者，2026-11-30）：凡是有玩家负责或由武器造成的受击，哪怕是
 * 0.1 的一次点击；无人负责且并非武器造成的伤害不在此列。</p>
 *
 * <p>一次受击就是血量池的 {@link Attack}（{@link #classic()} 为 false）：唯一的入口 {@code Attacks.strike} 在血量池覆盖受害者时
 * 让它落在这里；武器在构造器上声明这次攻击的代价或收益（{@link Builder#whenVictimDies}、{@link Builder#whenKillIsPaid}、
 * {@link Builder#punishment}、{@link Builder#onOutcome}），入口在结局确定后结算它们（原模式 {@link #settled}，血量池
 * {@link #settledOnPool}），血量池并自行把伤势仍欠下的部分交给之后的流血致死。构造好的同一次受击在两种模式下都是这次攻击：原模式下
 * 只是从不写入其血量池伤害。</p>
 */
public final class BodyHit implements Attack {
    private static final BodyPart[] PARTS = BodyPart.values();
    private static final Set<BodyPart> EVERY_PART = Collections.unmodifiableSet(EnumSet.allOf(BodyPart.class));
    private static final Runnable NOTHING = () -> {
    };

    private final ServerPlayerEntity victim;
    private final DamageSource source;
    private final @Nullable ServerPlayerEntity killer;
    private final Identifier deathReason;
    private final boolean weapon;
    private final @Nullable Vec3d origin;
    private final int pierce;
    private final boolean ignoresShields;
    private final boolean outright;
    private final Runnable onLanding;
    private final boolean showsHurt;
    private final boolean hurtSound;
    /** The consequences declared on the builder, in declaration order. / 构造器上声明的后果，按声明顺序。 */
    private final List<Consequence> consequences;
    /** Vanilla points on each part, indexed by {@link BodyPart#ordinal()}. / 各部位上的原版点数，以 {@link BodyPart#ordinal()} 为下标。 */
    private final float[] amounts;
    private final float amount;
    /** The parts a shared hit names; null for a hit with an amount of its own per part. / 分担式受击指明的部位；逐部位给值的受击为 null。 */
    private final @Nullable Set<BodyPart> sharedTargets;
    /** The body points of a shared hit. / 分担式受击的部位伤害点数。 */
    private final int sharedPoints;
    private final boolean armored;
    /** The body points of a condition, per part; null for a hit. / 伤病状态逐部位的部位伤害点数；受击为 null。 */
    private final int @Nullable [] conditionPoints;
    /**
     * The registered protection that voided this hit, once the core has said so ({@link #voidedBy}); the one field
     * set after building. / 判这一击无效的已注册保护，由核心告知后记下（{@link #voidedBy}）；构造后唯一会被写入的字段。
     */
    private @Nullable Identifier voidedBy;

    private BodyHit(Builder builder, float[] amounts, float amount) {
        this.victim = builder.victim;
        this.source = builder.source;
        this.killer = builder.killer;
        this.deathReason = builder.deathReason;
        this.weapon = builder.weapon;
        this.origin = builder.origin;
        this.pierce = builder.pierce;
        this.ignoresShields = builder.ignoresShields;
        this.outright = builder.outright;
        // Unless the builder said otherwise, a hit that lands shows the vanilla hurt (2026-12-03, one default for the
        // ~24 weapons that each wrote it; owner 2026-12-03: with vanilla's sound and tilt, BodyHurt). / 除非构造器另有
        // 说明，落下的受击都表现原版受击（2026-12-03，替代约 24 把武器各写一遍的同一段代码；所有者 2026-12-03：带原版的受击音与
        // 镜头倾斜，见 BodyHurt）。
        this.onLanding = builder.onLanding;
        this.showsHurt = builder.showsHurt;
        this.hurtSound = builder.hurtSound;
        this.consequences = List.copyOf(builder.consequences);
        this.amounts = amounts;
        this.amount = amount;
        this.sharedTargets = builder.sharedTargets;
        this.sharedPoints = builder.sharedPoints;
        this.armored = builder.armored;
        this.conditionPoints = builder.conditionPoints;
    }

    /**
     * Starts a hit on {@code victim} from {@code source} that {@code killer} answers for (null: nobody) and whose
     * victim would die of {@code deathReason}, which is passed to Wathe as this very instance. The hit has a weapon
     * identity unless {@link Builder#withoutWeapon()} says otherwise; what it lands is set by one of
     * {@link Builder#on}, {@link Builder#onEachPart} and {@link Builder#unarmored}.
     * 开始构造一次落在 {@code victim} 身上、来自 {@code source} 的受击：由 {@code killer} 负责（null 表示无人负责），受害者
     * 将因 {@code deathReason} 而死，该对象会原样传给 Wathe。除非调用 {@link Builder#withoutWeapon()}，这一击具有武器身份；
     * 它落下什么由 {@link Builder#on}、{@link Builder#onEachPart} 与 {@link Builder#unarmored} 之一设定。
     */
    public static Builder of(ServerPlayerEntity victim, DamageSource source, @Nullable ServerPlayerEntity killer,
                             Identifier deathReason) {
        return new Builder(Objects.requireNonNull(victim, "victim"), Objects.requireNonNull(source, "source"), killer,
                Objects.requireNonNull(deathReason, "deathReason"));
    }

    @Override
    public ServerPlayerEntity victim() {
        return victim;
    }

    @Override
    public DamageSource source() {
        return source;
    }

    /** The player who answers for the hit, or null. / 为这一击负责的玩家，没有则为 null。 */
    @Override
    public @Nullable ServerPlayerEntity killer() {
        return killer;
    }

    /**
     * The death reason, as the very object the kill passes on (class comment). / 死因，即击杀所传递的那个对象本身（见类注释）。
     */
    @Override
    public Identifier deathReason() {
        return deathReason;
    }

    /** Whether what dealt the hit named it (class comment). / 造成这一击的东西是否为它命名（见类注释）。 */
    @Override
    public boolean weapon() {
        return weapon;
    }

    /** Where the hit comes from, or null when its caller does not know. / 这一击来自何处；调用方不知道时为 null。 */
    @Override
    public @Nullable Vec3d origin() {
        return origin;
    }

    /**
     * How many absorbing layers this hit breaks through before one stops it; 0 for an ordinary hit. / 这一击在被挡下之前
     * 能击穿多少层吸收护盾；普通受击为 0。
     */
    @Override
    public int pierce() {
        return pierce;
    }

    /**
     * Whether the hit goes past every shield without spending any; immunities still answer it. / 这一击是否越过所有护盾且
     * 不消耗它们；免疫仍会作答。
     */
    @Override
    public boolean ignoresShields() {
        return ignoresShields;
    }

    /**
     * Whether the shield stage is asked about this hit: it does not ignore shields, and a player answers for it or
     * a weapon dealt it. Environment damage, with neither, is not offered. Decided here, once, for every rule.
     * 是否就这一击询问护盾阶段：它没有无视护盾，并且有玩家为之负责或由武器造成。两者皆无的环境伤害不交给护盾。在此统一判定一次，
     * 对所有规则生效。
     */
    @Override
    public boolean offeredToShields() {
        return conditionPoints == null && !ignoresShields && (killer != null || weapon);
    }

    /**
     * Whether this is the damage of a condition rather than a hit ({@link Builder#asCondition}): a bleed tick or the
     * strain of a broken limb. No rule is asked about it, it meets no armour, nothing overflows from it and it is
     * never a wound ({@link BodyWoundListener}).
     * 这是否是伤病状态造成的伤害而非一次受击（{@link Builder#asCondition}）：出血跳伤或骨折肢体的劳损。不就它询问任何规则，
     * 它不经过护甲、不产生溢出，也绝不算作伤口（{@link BodyWoundListener}）。
     */
    public boolean condition() {
        return conditionPoints != null;
    }

    /** Never: a hit on the pool is not a forced kill. / 从不：血量池上的受击不是强制击杀。 */
    @Override
    public boolean forced() {
        return false;
    }

    /** Never: a hit is the pool's attack. / 从不：受击是血量池的攻击。 */
    @Override
    public boolean classic() {
        return false;
    }

    /**
     * Whether this attack lands as the kill it always was in both modes ({@link Builder#outright}). / 这次攻击是否在两种
     * 模式下都按一贯的击杀落下（{@link Builder#outright}）。
     */
    @Override
    public boolean outright() {
        return outright;
    }

    /**
     * Whether the punishment declared on this attack ({@link Builder#punishment}) is paid when it is struck (classic
     * mode, and an {@linkplain #outright() outright} attack) rather than only on its victim's death (the pool, owner
     * 2026-11-30). Ask it before striking, while the victim is alive: it is the same gate {@code Attacks.strike} reads.
     * A weapon whose classic punishment replaces the attack itself (a backfire: the gun blows up instead of firing)
     * asks this to know whether the attack is struck at all; nothing else needs it.
     * 这次攻击上声明的惩罚（{@link Builder#punishment}）是在出手时支付（原模式，以及{@linkplain #outright() 直接击杀}的攻击），
     * 还是只在受害者死亡时支付（血量池，所有者 2026-11-30）。在出手之前、受害者仍存活时询问：它与 {@code Attacks.strike} 读取的
     * 是同一个关口。原模式惩罚会取代攻击本身的武器（走火：枪炸膛而不是射出）借此得知是否出手；其他地方都不需要它。
     */
    public boolean paysPunishmentAtOnce() {
        return paysPunishmentAtOnce(victim, killer, deathReason, outright);
    }

    /**
     * {@link #paysPunishmentAtOnce()} of an attack not built yet, for a receiver that decides its punishment before it
     * builds the shot (Wathe's gun receiver). / 尚未构造的攻击的 {@link #paysPunishmentAtOnce()}，供在构造这一枪之前就判定惩罚的
     * 接收器使用（Wathe 的枪械接收器）。
     */
    public static boolean paysPunishmentAtOnce(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                               Identifier deathReason, boolean outright) {
        return outright || !Attacks.landsOnPool(victim, killer, deathReason);
    }

    /**
     * Settles the consequences declared on the builder for a classic kill attempt: called by {@code Attacks.strike}
     * once the attempt has returned (never by a rule), in declaration order: {@link Builder#onOutcome} with the
     * outcome; {@link Builder#whenVictimDies} when the victim died of it; {@link Builder#whenKillIsPaid} when it
     * {@link AttackOutcome#costsAKill()} (the kill ran, or a shield took it whole: the owner's rule of 2026-11-30, now in
     * both modes); {@link Builder#punishment} always, as classic mode punishes the attack itself. A classic attack
     * leaves no wound, so nothing is handed to a bleed-out. The pool settles through {@link #settledOnPool}.
     * 为一次原模式击杀尝试结算构造器上声明的后果：由 {@code Attacks.strike} 在该尝试返回后调用（规则绝不调用），按声明顺序：
     * {@link Builder#onOutcome} 以结局调用；{@link Builder#whenVictimDies} 在受害者因它而死时执行；{@link Builder#whenKillIsPaid}
     * 在它 {@link AttackOutcome#costsAKill()} 时执行（击杀已执行，或护盾整个接下了它：所有者 2026-11-30 的规则，如今两种模式皆然）；
     * {@link Builder#punishment} 总是执行，因为原模式惩罚的是攻击本身。原模式攻击不留伤口，因此不向流血致死交出任何东西。血量池经
     * {@link #settledOnPool} 结算。
     */
    @Override
    public void settled(AttackOutcome outcome) {
        for (Consequence consequence : consequences) {
            switch (consequence.kind()) {
                case ON_OUTCOME -> consequence.onOutcome().accept(outcome);
                case WHEN_VICTIM_DIES -> {
                    if (outcome.victimDied(victim)) {
                        consequence.run().run();
                    }
                }
                case WHEN_KILL_IS_PAID -> {
                    if (outcome.costsAKill()) {
                        consequence.run().run();
                    }
                }
                case PUNISHMENT -> consequence.run().run();
                case WHEN_VOIDED_BY -> runIfVoidedBy(consequence, outcome);
            }
        }
    }

    /**
     * Settles the consequences declared on the builder, in declaration order, once the pool's landing knows the
     * outcome (called by {@link BodyDamageService}, never by a rule): {@link Builder#onOutcome} with the outcome;
     * {@link Builder#whenVictimDies} and {@link Builder#punishment} at once when the victim died of the hit, handed to a
     * later bleed-out when the hit landed and the victim lives; {@link Builder#whenKillIsPaid} at once when the hit
     * {@link AttackOutcome#costsAKill()}, handed to a later bleed-out when it only wounded. What is handed over is paid
     * only if the bleeding this very hit caused kills the victim, credited to the same attacker
     * ({@code BodyConditions.oweOnBleedOut}, owner 2026-12-02); a hit nobody answers for owes nothing.
     * 在血量池的落点知道结局后按声明顺序结算构造器上声明的后果（由 {@link BodyDamageService} 调用，规则绝不调用）：
     * {@link Builder#onOutcome} 以结局调用；{@link Builder#whenVictimDies} 与 {@link Builder#punishment} 在受害者因这一击而死时
     * 立即执行，这一击落下而受害者存活时交给之后的流血致死；{@link Builder#whenKillIsPaid} 在这一击
     * {@link AttackOutcome#costsAKill()} 时立即执行，只造成伤势时交给之后的流血致死。交出的部分只在这一击本身引发的出血杀死受害者、
     * 并记在同一攻击者名下时才支付（{@code BodyConditions.oweOnBleedOut}，所有者 2026-12-02）；无人负责的受击不欠任何东西。
     */
    void settledOnPool(AttackOutcome outcome) {
        for (Consequence consequence : consequences) {
            switch (consequence.kind()) {
                case ON_OUTCOME -> consequence.onOutcome().accept(outcome);
                case WHEN_VICTIM_DIES, PUNISHMENT -> {
                    if (outcome.victimDied(victim)) {
                        consequence.run().run();
                    } else if (outcome.landed()) {
                        BodyConditions.oweOnBleedOut(this, consequence.run());
                    }
                }
                case WHEN_KILL_IS_PAID -> {
                    if (outcome.costsAKill()) {
                        consequence.run().run();
                    } else if (outcome == AttackOutcome.WOUNDED) {
                        BodyConditions.oweOnBleedOut(this, consequence.run());
                    }
                }
                case WHEN_VOIDED_BY -> runIfVoidedBy(consequence, outcome);
            }
        }
    }

    /**
     * Notes the registered protection whose answer voided this hit (the core calls it before settling; never a rule).
     * 记下以其答复判这一击无效的已注册保护（由核心在结算之前调用；规则绝不调用）。
     */
    @Override
    public void voidedBy(Identifier protection) {
        voidedBy = protection;
    }

    private void runIfVoidedBy(Consequence consequence, AttackOutcome outcome) {
        if (outcome == AttackOutcome.VOIDED && Objects.equals(consequence.protection(), voidedBy)) {
            consequence.run().run();
        }
    }

    /** One declared consequence. / 一项声明的后果。 */
    private record Consequence(Kind kind, Runnable run, Consumer<AttackOutcome> onOutcome,
                               @Nullable Identifier protection) {
        enum Kind {
            WHEN_VICTIM_DIES,
            WHEN_KILL_IS_PAID,
            PUNISHMENT,
            ON_OUTCOME,
            WHEN_VOIDED_BY
        }
    }

    /** The vanilla damage points of the whole hit. / 整次受击的原版伤害点数。 */
    public float amount() {
        return amount;
    }

    /** The vanilla damage points on {@code part}; 0 for a part the hit does not strike. / {@code part} 上的原版伤害点数；未击中的部位为 0。 */
    public float amount(BodyPart part) {
        return amounts[part.ordinal()];
    }

    /** Whether any of the hit is on {@code part}. / 这一击是否有落在 {@code part} 上的部分。 */
    public boolean strikes(BodyPart part) {
        return amounts[part.ordinal()] > 0.0F;
    }

    // ---- For BodyDamageService / 供 BodyDamageService 使用 ----

    @Nullable Set<BodyPart> sharedTargets() {
        return sharedTargets;
    }

    int sharedPoints() {
        return sharedPoints;
    }

    /** Whether armour is asked at all (a source may still bypass it). / 是否询问护甲（来源仍可能无视它）。 */
    boolean armored() {
        return armored;
    }

    /** The condition's body points per part, a copy; null for a hit. / 伤病状态逐部位的部位伤害点数（副本）；受击为 null。 */
    int @Nullable [] conditionPoints() {
        return conditionPoints == null ? null : conditionPoints.clone();
    }

    /**
     * Whether the vanilla hurt this hit shows includes the hurt sound for the players around. / 这一击表现的原版受击
     * 是否包括给周围玩家的受击音。
     */
    boolean hurtSound() {
        return hurtSound;
    }

    /**
     * The landing's presentation, right before the hit is written: the vanilla hurt first unless the builder said
     * {@link Builder#withoutHurtShown()} ({@code BodyHurt}), then the caller's own {@link Builder#onLanding}.
     * 落下时的表现，在这一击写入之前：除非构造器声明了 {@link Builder#withoutHurtShown()}，先表现原版受击（{@code BodyHurt}），
     * 再执行调用方自己的 {@link Builder#onLanding}。
     */
    void runOnLanding() {
        if (showsHurt) {
            BodyHurt.show(this);
        }
        onLanding.run();
    }

    /** Whether there is anything to land. / 是否有任何东西可落下。 */
    boolean carriesDamage() {
        if (conditionPoints != null) {
            for (int points : conditionPoints) {
                if (points > 0) {
                    return true;
                }
            }
            return false;
        }
        if (sharedTargets != null) {
            return sharedPoints > 0;
        }
        return carriesDamage(amounts);
    }

    static boolean carriesDamage(float[] amounts) {
        for (float value : amounts) {
            if (BodyDamageRules.fromVanilla(value) > 0) {
                return true;
            }
        }
        return false;
    }

    /** The amount on each part, a copy, each times its factor when {@code factors} is given. / 各部位上的量（副本），给出 {@code factors} 时各自乘以其系数。 */
    float[] amountsScaledBy(float @Nullable [] factors) {
        float[] scaled = amounts.clone();
        if (factors != null) {
            for (int part = 0; part < scaled.length; part++) {
                scaled[part] *= factors[part];
            }
        }
        return scaled;
    }

    /** Builds a {@link BodyHit}. / 构造 {@link BodyHit}。 */
    public static final class Builder {
        private final ServerPlayerEntity victim;
        private final DamageSource source;
        private final @Nullable ServerPlayerEntity killer;
        private final Identifier deathReason;
        private boolean weapon = true;
        private @Nullable Vec3d origin;
        private int pierce;
        private boolean ignoresShields;
        private boolean outright;
        private Runnable onLanding = NOTHING;
        /** True: the default, the vanilla hurt ({@code BodyHurt}). / true：默认，原版受击（{@code BodyHurt}）。 */
        private boolean showsHurt = true;
        private boolean hurtSound = true;
        private final List<Consequence> consequences = new ArrayList<>(2);
        private @Nullable Set<BodyPart> sharedTargets;
        private int sharedPoints;
        private float sharedAmount;
        private float @Nullable [] eachAmounts;
        private boolean armored = true;
        private boolean shaped;
        private int @Nullable [] conditionPoints;

        private Builder(ServerPlayerEntity victim, DamageSource source, @Nullable ServerPlayerEntity killer,
                        Identifier deathReason) {
            this.victim = victim;
            this.source = source;
            this.killer = killer;
            this.deathReason = deathReason;
        }

        /**
         * A hit of the vanilla damage {@code amount} shared over {@code targets}, through the armour the victim
         * wears: what {@link BodyDamageService#damageThroughArmor} lands. / 原版伤害量为 {@code amount}、由 {@code targets}
         * 分担并经过受害者所穿护甲的一击：即 {@link BodyDamageService#damageThroughArmor} 所落下的内容。
         */
        public Builder on(Set<BodyPart> targets, float amount) {
            // Capped at the victim's whole pool (its current maxima). 以受害者的整个血量池（其当前上限之和）封顶。
            return shared(targets, BodyDamageRules.fromVanilla(amount,
                    BodyHealthComponent.KEY.get(victim).totalMaxHealth()), amount, true);
        }

        /**
         * A hit that lands its own vanilla damage amount on each part ({@code amounts} indexed by
         * {@link BodyPart#ordinal()}, 0 for a part it does not strike), through armour: what
         * {@link BodyDamageService#damageEachPartThroughArmor} lands. / 在每个部位各落下一个原版伤害量的一击
         * （{@code amounts} 以 {@link BodyPart#ordinal()} 为下标，未击中的部位为 0），经过护甲：即
         * {@link BodyDamageService#damageEachPartThroughArmor} 所落下的内容。
         */
        public Builder onEachPart(float[] amounts) {
            if (amounts.length != PARTS.length) {
                throw new IllegalArgumentException("one amount per body part: " + amounts.length);
            }
            float[] each = new float[PARTS.length];
            for (int part = 0; part < each.length; part++) {
                each[part] = BodyDamageRules.fromVanilla(amounts[part]) > 0 ? amounts[part] : 0.0F;
            }
            this.eachAmounts = each;
            this.sharedTargets = null;
            this.conditionPoints = null;
            this.armored = true;
            this.shaped = true;
            return this;
        }

        /**
         * A hit of {@code points} body points shared over {@code targets} that meets no armour and wears nothing:
         * what {@link BodyDamageService#damage} lands. / {@code points} 点部位伤害由 {@code targets} 分担、不经过护甲也不造成
         * 损耗的一击：即 {@link BodyDamageService#damage} 所落下的内容。
         */
        public Builder unarmored(Set<BodyPart> targets, int points) {
            int landing = Math.max(0, points);
            return shared(targets, landing, landing / (float) BodyDamageRules.VANILLA_DAMAGE_SCALE, false);
        }

        /**
         * A hit that lands its own {@code points} body points on each part ({@code points} indexed by
         * {@link BodyPart#ordinal()}, 0 for a part it does not strike) and meets no armour, no protection enchantment
         * and wears nothing: the per-part form of {@link #unarmored} (2026-12-04, 夏目安安's Book Fangs: 20 points on
         * each leg and foot as one hit). Unlike {@link #asCondition} it is a hit like any other: the rules and shields
         * are asked, overflow goes on as for {@link #onEachPart}, and it is reported as a wound.
         * 在每个部位各落下自己的 {@code points} 点部位伤害（{@code points} 以 {@link BodyPart#ordinal()} 为下标，未击中的部位为
         * 0）、不经过护甲与保护类附魔也不造成损耗的一击：{@link #unarmored} 的逐部位形式（2026-12-04，夏目安安的书页尖牙：
         * 双腿与双脚各 20 点，作为一击）。与 {@link #asCondition} 不同，它与其他受击一样：询问规则与护盾，溢出与
         * {@link #onEachPart} 相同，并作为伤口报告。
         */
        public Builder unarmoredOnEachPart(int[] points) {
            if (points.length != PARTS.length) {
                throw new IllegalArgumentException("one amount per body part: " + points.length);
            }
            float[] each = new float[PARTS.length];
            for (int part = 0; part < each.length; part++) {
                each[part] = Math.max(0, points[part]) / (float) BodyDamageRules.VANILLA_DAMAGE_SCALE;
            }
            this.eachAmounts = each;
            this.sharedTargets = null;
            this.conditionPoints = null;
            this.armored = false;
            this.shaped = true;
            return this;
        }

        private Builder shared(Set<BodyPart> targets, int points, float amount, boolean armored) {
            this.sharedTargets = Objects.requireNonNull(targets, "targets");
            this.sharedPoints = points;
            this.sharedAmount = points > 0 ? amount : 0.0F;
            this.eachAmounts = null;
            this.conditionPoints = null;
            this.armored = armored;
            this.shaped = true;
            return this;
        }

        /**
         * The damage of a condition, not a hit: each part loses its own {@code points} body points (indexed by
         * {@link BodyPart#ordinal()}, 0 for a part it leaves alone) down to zero and no further, nothing overflows to
         * another part, and no armour is met ({@link BodyDamageRules#applyContained}). {@link BodyDamageService#land}
         * asks no immunity and no shield about it: a bleed tick or a broken limb's strain is the victim's own state,
         * not somebody's blow, so nothing that answers a blow (a shield's layer, an immunity that voids or is paid
         * for a blocked hit, an interrupt) is spent or triggered by it. A kill it causes is still an ordinary Wathe
         * kill, so every kill veto, death-saver and kill hook still answers that kill, as for environment damage,
         * and a kill they take back is rolled back. It is never reported as a wound ({@link BodyWoundListener}), so a
         * condition never rolls a new condition. The amounts a rule could read are {@code points / 10}.
         * 伤病状态造成的伤害，而非一次受击：每个部位各自失去 {@code points} 中自己的部位伤害点数（以 {@link BodyPart#ordinal()}
         * 为下标，不受影响的部位为 0），扣到零为止，不会溢出到其他部位，也不经过护甲（{@link BodyDamageRules#applyContained}）。
         * {@link BodyDamageService#land} 不就它询问任何免疫或护盾：出血跳伤或骨折肢体的劳损是受害者自身的状态，并非某人的一击，
         * 因此任何应对“一击”的东西（护盾的一层、判为无效或因挡下一击而获得报酬的免疫、打断）都不会因它被消耗或触发。它造成的
         * 击杀仍是一次普通的 Wathe 击杀，所以每一项击杀否决、救死机制与击杀钩子照常回应这次击杀（与环境伤害相同），被取消的
         * 击杀照常回滚。它绝不会作为伤口报告（{@link BodyWoundListener}），因此伤病状态绝不会掷出新的伤病状态。规则可读到的
         * 数值为 {@code points / 10}。
         */
        public Builder asCondition(int[] points) {
            if (points.length != PARTS.length) {
                throw new IllegalArgumentException("one amount per body part: " + points.length);
            }
            int[] each = new int[PARTS.length];
            float[] amounts = new float[PARTS.length];
            for (int part = 0; part < each.length; part++) {
                each[part] = Math.max(0, points[part]);
                amounts[part] = each[part] / (float) BodyDamageRules.VANILLA_DAMAGE_SCALE;
            }
            this.conditionPoints = each;
            this.eachAmounts = amounts;
            this.sharedTargets = null;
            this.armored = false;
            this.weapon = false;
            this.shaped = true;
            return this;
        }

        /**
         * A ray hit: the part of the victim the ray {@code start → end} strikes takes the vanilla damage
         * {@code amount} through the armour over it ({@link #on}), and the hit comes {@linkplain #from from}
         * {@code start}. Call it after the weapon's own targeting has decided that the victim is hit, with the ray of
         * that hit. The part is resolved by {@link BodyHitboxes#resolve}, lag-compensated for {@code shooter}, the
         * player whose client aimed the ray (rewound by that player's ping, the window the hitscan targeting uses);
         * with a null {@code shooter} (a ray no client aimed: a trap, a server-side effect) against the
         * victim's current pose only. A ray that enters no part box (a weapon's aim margin, a lag-compensated volume a
         * little larger than the part) lands on the part nearest to it: this never misses.
         * 射线受击：射线 {@code start → end} 击中的受害者部位经其上的护甲承受原版伤害 {@code amount}（{@link #on}），这一击
         * {@linkplain #from 来自} {@code start}。在武器自身的瞄准逻辑已判定受害者被击中之后、以该次命中的射线调用。部位由
         * {@link BodyHitboxes#resolve} 求出：按 {@code shooter}（其客户端瞄准这条射线的玩家）做延迟补偿，按该玩家的延迟回溯，
         * 即即时射线瞄准所用的窗口；{@code shooter} 为 null 时（没有客户端瞄准的射线：陷阱、服务端效果）只对受害者的
         * 当前姿态求解。未进入任何部位箱体的射线（武器的瞄准余量、略大于部位的延迟补偿体积）落在离它最近的部位：它从不落空。
         */
        public Builder onRay(@Nullable ServerPlayerEntity shooter, Vec3d start, Vec3d end, float amount) {
            BodyPart part = shooter == null
                    ? BodyHitboxRules.resolve(BodyHitboxes.currentPose(victim), start, end).part()
                    : BodyHitboxes.resolve(shooter, victim, start, end).part();
            return on(EnumSet.of(part), amount).from(start);
        }

        /**
         * A projectile's hit: {@link #onRay} for the ray one step of its flight long on either side of
         * {@code position} ({@code position - motion → position + motion}), against the victim's current pose, and
         * the hit comes from one step back ({@code position - motion}). The projectile's collision is the server's
         * own, so nothing is rewound. Pass the position and the motion (blocks per tick) the projectile had when it
         * struck; either convention for the position, before or after that tick's move, finds the part it entered.
         * A projectile that does not move is a point and finds the nearest part.
         * 投射物的受击：对以 {@code position} 为中心、前后各一步飞行距离的射线（{@code position - motion → position + motion}）
         * 在受害者当前姿态上执行 {@link #onRay}，这一击来自后退一步处（{@code position - motion}）。投射物的碰撞由服务端自身
         * 判定，因此不做任何回溯。传入投射物命中时的位置与速度（格 / 刻）；位置取该刻移动之前或之后均可，都能找到它进入的部位。
         * 不移动的投射物视为一个点，取最近的部位。
         */
        public Builder onProjectile(Vec3d position, Vec3d motion, float amount) {
            Vec3d back = position.subtract(motion);
            return onRay(null, back, position.add(motion), amount);
        }

        /**
         * A hitscan hit whose kill site knows only who shot and who was hit (the target was picked by the shooter's
         * client, e.g. Wathe's {@code GunShootPayload}, which carries only a target id): {@link #onRay} for the ray
         * from {@code shooter}'s eyes along its look, lag-compensated for {@code shooter}, long enough to pass through
         * the victim (the distance from the eyes to the centre of the victim's box plus that box's diagonal). The
         * server's look trails the client's by up to a tick and the client may have picked on a lagging view, so the
         * look can miss every part box although the target was hit; it then lands on the part nearest to the look, as
         * {@link BodyHitboxes#resolve} answers for any ray that misses.
         * 击杀处只知道射手与被击中者的即时射线受击（目标由射手的客户端选定，例如 Wathe 的 {@code GunShootPayload} 只携带目标
         * id）：对自 {@code shooter} 眼睛起、沿其视线、按 {@code shooter} 做延迟补偿、长度足以穿过受害者（眼睛到受害者碰撞箱
         * 中心的距离加上该箱体的对角线）的射线执行 {@link #onRay}。服务端的视线最多落后客户端一刻，客户端也可能是在滞后的画面上
         * 选的目标，因此尽管目标被击中，视线仍可能不经过任何部位箱体；此时落在离视线最近的部位，与 {@link BodyHitboxes#resolve}
         * 对任何落空射线的答复一致。
         */
        public Builder onLook(ServerPlayerEntity shooter, float amount) {
            Vec3d eyes = shooter.getEyePos();
            Box box = victim.getBoundingBox();
            double reach = eyes.distanceTo(box.getCenter())
                    + Math.sqrt(box.getLengthX() * box.getLengthX() + box.getLengthY() * box.getLengthY()
                    + box.getLengthZ() * box.getLengthZ());
            return onRay(shooter, eyes, eyes.add(shooter.getRotationVec(1.0F).multiply(reach)), amount);
        }

        /**
         * The hit has no weapon identity: vanilla damage that nothing named, whose death reason is a placeholder.
         * Without a killer either, it is environment damage and no shield is asked about it.
         * 这一击没有武器身份：没有任何东西为之命名的原版伤害，其死因只是占位。若同时没有凶手，它就是环境伤害，不会就它询问
         * 任何护盾。
         */
        public Builder withoutWeapon() {
            this.weapon = false;
            return this;
        }

        /** Where the hit comes from, when the caller knows; null is "unknown". / 这一击来自何处（调用方知道时）；null 即“未知”。 */
        public Builder from(@Nullable Vec3d origin) {
            this.origin = origin;
            return this;
        }

        /**
         * The hit breaks through up to {@code layers} absorbing layers, spending each, and then lands in full; the
         * next layer after those absorbs it whole. A protection with several layers (whiskey levels, psycho armour)
         * is several layers: it is asked again after each one the hit pierces ({@code attack.ProtectionDispatch}). A barrier
         * ({@link ProtectionAnswer#blocked()}) stops it at any budget. {@code Integer.MAX_VALUE} breaks through every
         * absorbing layer it meets; a protection that a weapon should cost only one layer answers
         * {@link ProtectionAnswer#spent()} for that weapon's hits.
         * 这一击最多击穿 {@code layers} 层吸收护盾并各消耗一层，之后全额落下；再往后的一层会把它整个吸收。拥有多层的保护（威士忌
         * 的层数、疯魔护甲）就是多层：这一击每击穿其中一层，就再询问它一次（{@code attack.ProtectionDispatch}）。屏障
         * （{@link ProtectionAnswer#blocked()}）无论额度多少都能挡下它。{@code Integer.MAX_VALUE} 会击穿途中遇到的每一层吸收护盾；
         * 某件武器只应让某项保护消耗一层时，该保护对这件武器的受击答复 {@link ProtectionAnswer#spent()}。
         */
        public Builder piercing(int layers) {
            this.pierce = Math.max(0, layers);
            return this;
        }

        /**
         * No shield is asked about this hit and none is spent; immunities still answer. / 不就这一击询问任何护盾，也不消耗
         * 任何护盾；免疫仍会作答。
         */
        public Builder ignoringShields() {
            this.ignoresShields = true;
            return this;
        }

        /**
         * Runs once, right before the hit is written to the pool, and only then: never for a voided or an absorbed
         * hit, never in classic mode (no hit is written there); after the vanilla hurt the hit shows by default
         * ({@link #withoutHurtShown()}). This is where a caller shows what else a struck victim shows (the bat's push),
         * or, after {@link #withoutHurtShown()}, its own hurt instead (the rope's choke). It must not touch the pool or
         * kill.
         * 在这一击写入血量池之前执行一次，且仅在那时执行：无效或被吸收的受击不会执行，原模式下也从不执行（那里没有受击写入）；
         * 在这一击默认表现的原版受击之后执行（{@link #withoutHurtShown()}）。调用方在这里做出被击中的受害者另外应有的表现（球棒的
         * 击退），或在 {@link #withoutHurtShown()} 之后改为自己的受击表现（绳索的勒颈）。它不得触碰血量池，也不得击杀。
         */
        public Builder onLanding(Runnable shown) {
            this.onLanding = Objects.requireNonNull(shown, "shown");
            return this;
        }

        /**
         * The hit shows no vanilla hurt when it lands. By default every hit shows it as {@code LivingEntity.damage}
         * would have (owner 2026-12-03: every damage in health mode, a broken leg's strain too, sounds and looks like
         * vanilla damage; {@code BodyHurt}): the hurt packet, the camera tilt towards {@link #from} for a source vanilla
         * knocks back with, and the hurt sound for everybody around; nothing changes on the server (no hurt cooldown,
         * no knockback). Only these say otherwise: vanilla damage, which shows its own; a condition that takes nothing
         * ({@link BodyDamageService#damageByCondition}); and the rope, whose choke shows its own in {@link #onLanding}
         * (the victim's hurt packet and the public choke sound, a drowning hurt).
         * 这一击落下时不表现原版受击。默认情况下每一击都像 {@code LivingEntity.damage} 本会表现的那样表现它（所有者 2026-12-03：
         * 血量模式下的每一种伤害，包括骨折的腿的劳损，听起来、看起来都像原版伤害；{@code BodyHurt}）：受击数据包，对原版会造成击退
         * 的来源朝 {@link #from} 倾斜镜头，以及给周围每个人的受击音；服务端什么都不改变（没有受击冷却，没有击退）。只有以下几种另行
         * 说明：自带受击表现的原版伤害；什么都没扣到的伤病状态（{@link BodyDamageService#damageByCondition}）；以及绳索，其勒颈在
         * {@link #onLanding} 中做出自己的表现（受害者的受击数据包与公开的窒息声，即溺水受击音）。
         */
        public Builder withoutHurtShown() {
            this.showsHurt = false;
            return this;
        }

        /**
         * The vanilla hurt without the hurt sound, for a blow whose sound vanilla's {@code damage} has already played to
         * everybody around (a hit vanilla's shield blocked, landed again by an {@code AttackRepeat}).
         * 不带受击音的原版受击，用于原版的 {@code damage} 已经向周围每个人播放过受击音的打击（被原版盾牌挡下、又由
         * {@code AttackRepeat} 再落一次的受击）。
         */
        Builder showingHurtHeardAlready() {
            this.showsHurt = true;
            this.hurtSound = false;
            return this;
        }

        /**
         * The attack lands as the kill it always was in both modes, never on the pool ({@link Attack#outright()}): the
         * weapon reached the victim through a stand-in one blow ends (a Raven Form crow resolved to its owner), or the
         * attack carries no pool damage at all (a victim a blast cast no rays at). The one home of that decision
         * (2026-12-03): a weapon says it here instead of keeping a branch of its own around its kill.
         * 这次攻击在两种模式下都按一贯的击杀落下、从不进入血量池（{@link Attack#outright()}）：武器经由一击即结束的替身触及受害者
         * （被解析为其主人的化鸦乌鸦），或这次攻击根本不带血量池伤害（爆炸未向其投射线的受害者）。这一决定唯一的归属（2026-12-03）：
         * 武器在这里说明，而不是在自己的击杀外围保留一个分支。
         */
        public Builder outright(boolean outright) {
            this.outright = outright;
            return this;
        }

        /** {@link #outright(boolean)} with true. / 即 {@link #outright(boolean)} 传入 true。 */
        public Builder outright() {
            return outright(true);
        }

        /**
         * What the weapon does only when the victim really died of this hit (a friendly-fire punishment, a kill
         * reward): run once the outcome is final if {@link AttackOutcome#victimDied}, carried to a later bleed-out of
         * this hit's own wound otherwise when the hit landed ({@link BodyHit#settled}). Never for a voided or an
         * absorbed hit. It must stand being late: the attacker may be dead or hold something else by then.
         * 武器只在受害者真的因这一击而死时才做的事（误杀惩罚、击杀奖励）：结局确定后若 {@link AttackOutcome#victimDied} 则执行，
         * 否则在这一击已落下时带到这一击自身伤口之后的流血致死（{@link BodyHit#settled}）。无效或被吸收的受击永不执行。它必须经得起
         * 迟到：届时攻击者可能已死或手持别的物品。
         */
        public Builder whenVictimDies(Runnable consequence) {
            consequences.add(new Consequence(Consequence.Kind.WHEN_VICTIM_DIES,
                    Objects.requireNonNull(consequence, "consequence"), ignored -> {
            }, null));
            return this;
        }

        /**
         * What the weapon pays for a kill (its cooldown, a counted use): run once the outcome is final if the hit
         * {@link AttackOutcome#costsAKill()}, carried to a later bleed-out of this hit's own wound when it only wounded
         * ({@link BodyHit#settled}); never for a voided hit.
         * 武器为一次击杀付出的代价（冷却、计次）：结局确定后若这一击 {@link AttackOutcome#costsAKill()} 则执行，只造成伤势时带到
         * 这一击自身伤口之后的流血致死（{@link BodyHit#settled}）；无效的受击永不执行。
         */
        public Builder whenKillIsPaid(Runnable cost) {
            consequences.add(new Consequence(Consequence.Kind.WHEN_KILL_IS_PAID,
                    Objects.requireNonNull(cost, "cost"), ignored -> {
            }, null));
            return this;
        }

        /**
         * The attacker's punishment for this attack, decided by the weapon when it builds the attack (Wathe's
         * {@code ShouldPunishGunShooter}, a friendly-fire rule): its timing is the one consequence that differs by mode,
         * written here once instead of per weapon. In classic mode, and for an {@linkplain #outright outright} attack,
         * it is paid as soon as the attack has been struck, whatever became of it, as classic always punished the
         * attack itself ({@link BodyHit#settled}); on the pool only when the victim died of this hit, at once or at the
         * later bleed-out of its own wound (owner 2026-11-30 and 2026-12-02, {@link BodyHit#settledOnPool}), like
         * {@link #whenVictimDies}. A weapon whose classic punishment replaces the attack (a backfire) asks
         * {@link BodyHit#paysPunishmentAtOnce()} before striking. It must stand being late.
         * 攻击者为这次攻击受到的惩罚，由武器在构造攻击时判定（Wathe 的 {@code ShouldPunishGunShooter}、误伤规则）：它的时机是唯一按
         * 模式区分的后果，在此只写一次，不再每把武器各写一遍。原模式下以及{@linkplain #outright 直接击杀}的攻击，出手之后立即支付，
         * 无论结局如何，因为原模式惩罚的一向是攻击本身（{@link BodyHit#settled}）；血量池上只在受害者因这一击而死时支付，当场或在其
         * 自身伤口之后的流血致死时（所有者 2026-11-30 与 2026-12-02，{@link BodyHit#settledOnPool}），与 {@link #whenVictimDies} 相同。
         * 原模式惩罚会取代攻击本身的武器（走火）在出手之前询问 {@link BodyHit#paysPunishmentAtOnce()}。它必须经得起迟到。
         */
        public Builder punishment(Runnable punishment) {
            consequences.add(new Consequence(Consequence.Kind.PUNISHMENT,
                    Objects.requireNonNull(punishment, "punishment"), ignored -> {
            }, null));
            return this;
        }

        /**
         * Told the outcome once it is final, whatever it is (presentation, records). / 结局确定后被告知，无论结局如何（表现、
         * 记录）。
         */
        public Builder onOutcome(Consumer<AttackOutcome> listener) {
            consequences.add(new Consequence(Consequence.Kind.ON_OUTCOME, NOTHING,
                    Objects.requireNonNull(listener, "listener"), null));
            return this;
        }

        /**
         * What the weapon does when the registered protection {@code protection} voided this hit, and no other: run once
         * the outcome is final if it is {@link AttackOutcome#VOIDED} and that protection's answer is what voided it
         * ({@link BodyHit#voidedBy}), the same in both modes. A hit an earlier immunity voided, or one turned away before
         * any rule was asked, never runs it.
         * 武器在这一击被已注册保护 {@code protection}（且仅被它）判为无效时所做的事：结局确定后，若结局为
         * {@link AttackOutcome#VOIDED} 且判其无效的正是该保护的答复（{@link BodyHit#voidedBy}），则执行，两种模式相同。被更早的免疫判为
         * 无效、或在询问任何规则之前就被挡在外面的受击永不执行。
         */
        public Builder whenVoidedBy(Identifier protection, Runnable consequence) {
            consequences.add(new Consequence(Consequence.Kind.WHEN_VOIDED_BY,
                    Objects.requireNonNull(consequence, "consequence"), ignored -> {
            }, Objects.requireNonNull(protection, "protection")));
            return this;
        }

        /** Reads the pool once, for the shares of a shared hit. / 读取一次血量池，用于计算分担式受击的份额。 */
        public BodyHit build() {
            if (!shaped) {
                throw new IllegalStateException("a body hit lands something: call on, onEachPart or unarmored");
            }
            if (eachAmounts != null) {
                // asCondition keeps its exact amounts (onEachPart already dropped what lands nothing).
                // asCondition 保留其精确数值（onEachPart 已去掉不造成伤害的部分）。
                float total = 0.0F;
                for (float value : eachAmounts) {
                    total += value;
                }
                return new BodyHit(this, eachAmounts, total);
            }
            return new BodyHit(this, sharedAmounts(), sharedAmount);
        }

        /**
         * A shared hit's amount on each part: its share among the targets that still have health; when none has,
         * among all the targets, and with no target at all over the whole body, by the victim's current maxima, which
         * is where overflow goes.
         * 分担式受击在各部位上的量：在仍有血量的目标部位之间的份额；目标部位全部归零时在全部目标之间、没有任何目标时在全身
         * 范围内按受害者的当前上限分配，即溢出的去向。
         */
        private float[] sharedAmounts() {
            float[] amounts = new float[PARTS.length];
            if (sharedPoints <= 0) {
                return amounts;
            }
            BodyHealthComponent pool = BodyHealthComponent.KEY.get(victim);
            int[] shares = pool.targetShares(sharedTargets, sharedPoints);
            if (isEmpty(shares)) {
                int[] max = pool.maxSnapshot();
                shares = BodyDamageRules.targetShares(full(max), max, sharedTargets, sharedPoints);
                if (isEmpty(shares)) {
                    shares = BodyDamageRules.targetShares(full(max), max, EVERY_PART, sharedPoints);
                }
            }
            for (int part = 0; part < amounts.length; part++) {
                amounts[part] = sharedAmount * shares[part] / sharedPoints;
            }
            return amounts;
        }

        private static boolean isEmpty(int[] shares) {
            for (int share : shares) {
                if (share > 0) {
                    return false;
                }
            }
            return true;
        }

        /** A pool with every part full under {@code max}; a copy. / 每个部位都按 {@code max} 满血的血量池；返回副本。 */
        private static int[] full(int[] max) {
            return max.clone();
        }
    }
}
