package dev.caecorthus.sparkdlc.health;

import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxRules;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * One whole hit on the body-health pool, as it is before it lands: everything a {@link BodyHitRule} judges it by,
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
 *     business ({@link BodyHitDispatch}), shown for records and presentation only.</li>
 * </ul>
 *
 * <p>Shields are asked only about a hit {@link #offeredToShields()} (owner, 2026-11-30): every hit a player answers
 * for or a weapon dealt, down to a 0.1 click; not damage nobody answers for and no weapon dealt.</p>
 *
 * 落到部位血量池上的一整次受击在落下之前的样子：{@link BodyHitRule} 据以评判的一切，以及 {@link BodyDamageService#land} 随后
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
 *     <li>{@link #pierce()} 与 {@link #ignoresShields()}：这一击如何对待护盾。它们由分发器处理（{@link BodyHitDispatch}），
 *     在此仅供记录与表现使用。</li>
 * </ul>
 *
 * <p>只有 {@link #offeredToShields()} 的受击才会询问护盾（所有者，2026-11-30）：凡是有玩家负责或由武器造成的受击，哪怕是
 * 0.1 的一次点击；无人负责且并非武器造成的伤害不在此列。</p>
 */
public final class BodyHit {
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
    private final Runnable onLanding;
    private final boolean showsHurt;
    private final boolean hurtSound;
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

    private BodyHit(Builder builder, float[] amounts, float amount) {
        this.victim = builder.victim;
        this.source = builder.source;
        this.killer = builder.killer;
        this.deathReason = builder.deathReason;
        this.weapon = builder.weapon;
        this.origin = builder.origin;
        this.pierce = builder.pierce;
        this.ignoresShields = builder.ignoresShields;
        this.onLanding = builder.onLanding;
        this.showsHurt = builder.showsHurt;
        this.hurtSound = builder.hurtSound;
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

    public ServerPlayerEntity victim() {
        return victim;
    }

    public DamageSource source() {
        return source;
    }

    /** The player who answers for the hit, or null. / 为这一击负责的玩家，没有则为 null。 */
    public @Nullable ServerPlayerEntity killer() {
        return killer;
    }

    /**
     * The death reason, as the very object the kill passes on (class comment). / 死因，即击杀所传递的那个对象本身（见类注释）。
     */
    public Identifier deathReason() {
        return deathReason;
    }

    /** Whether what dealt the hit named it (class comment). / 造成这一击的东西是否为它命名（见类注释）。 */
    public boolean weapon() {
        return weapon;
    }

    /** Where the hit comes from, or null when its caller does not know. / 这一击来自何处；调用方不知道时为 null。 */
    public @Nullable Vec3d origin() {
        return origin;
    }

    /**
     * How many absorbing layers this hit breaks through before one stops it; 0 for an ordinary hit. / 这一击在被挡下之前
     * 能击穿多少层吸收护盾；普通受击为 0。
     */
    public int pierce() {
        return pierce;
    }

    /**
     * Whether the hit goes past every shield without spending any; immunities still answer it. / 这一击是否越过所有护盾且
     * 不消耗它们；免疫仍会作答。
     */
    public boolean ignoresShields() {
        return ignoresShields;
    }

    /**
     * Whether the shield stage is asked about this hit: it does not ignore shields, and a player answers for it or
     * a weapon dealt it. Environment damage, with neither, is not offered. Decided here, once, for every rule.
     * 是否就这一击询问护盾阶段：它没有无视护盾，并且有玩家为之负责或由武器造成。两者皆无的环境伤害不交给护盾。在此统一判定一次，
     * 对所有规则生效。
     */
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
     * The landing's presentation, right before the hit is written: the vanilla hurt first when the hit shows one
     * ({@link Builder#showingHurt}), then the caller's own {@link Builder#onLanding}.
     * 落下时的表现，在这一击写入之前：这一击表现受击时先表现原版受击（{@link Builder#showingHurt}），再执行调用方自己的
     * {@link Builder#onLanding}。
     */
    /**
     * Whether the vanilla hurt this hit shows includes the hurt sound for the players around. / 这一击表现的原版受击
     * 是否包括给周围玩家的受击音。
     */
    boolean hurtSound() {
        return hurtSound;
    }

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
        private Runnable onLanding = NOTHING;
        private boolean showsHurt;
        private boolean hurtSound;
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
         * victim's current pose only. A ray that enters no part box (a hit the vanilla box accepted but the part boxes
         * miss) lands on the part nearest to it: this never misses.
         * 射线受击：射线 {@code start → end} 击中的受害者部位经其上的护甲承受原版伤害 {@code amount}（{@link #on}），这一击
         * {@linkplain #from 来自} {@code start}。在武器自身的瞄准逻辑已判定受害者被击中之后、以该次命中的射线调用。部位由
         * {@link BodyHitboxes#resolve} 求出：按 {@code shooter}（其客户端瞄准这条射线的玩家）做延迟补偿，按该玩家的延迟回溯，
         * 即即时射线瞄准所用的窗口；{@code shooter} 为 null 时（没有客户端瞄准的射线：陷阱、服务端效果）只对受害者的
         * 当前姿态求解。未进入任何部位箱体的射线（原版碰撞箱接受、部位箱体却没碰到的命中）落在离它最近的部位：它从不落空。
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
         * is several layers: it is asked again after each one the hit pierces ({@link BodyHitDispatch}). A barrier
         * ({@link BodyHitAnswer#blocked()}) stops it at any budget. {@code Integer.MAX_VALUE} breaks through every
         * absorbing layer it meets; a protection that a weapon should cost only one layer answers
         * {@link BodyHitAnswer#spent()} for that weapon's hits.
         * 这一击最多击穿 {@code layers} 层吸收护盾并各消耗一层，之后全额落下；再往后的一层会把它整个吸收。拥有多层的保护（威士忌
         * 的层数、疯魔护甲）就是多层：这一击每击穿其中一层，就再询问它一次（{@link BodyHitDispatch}）。屏障
         * （{@link BodyHitAnswer#blocked()}）无论额度多少都能挡下它。{@code Integer.MAX_VALUE} 会击穿途中遇到的每一层吸收护盾；
         * 某件武器只应让某项保护消耗一层时，该保护对这件武器的受击答复 {@link BodyHitAnswer#spent()}。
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
         * hit; after the vanilla hurt when the hit shows one ({@link #showingHurt}). This is where a caller shows what
         * else a struck victim shows (the bat's push). It must not touch the pool or kill.
         * 在这一击写入血量池之前执行一次，且仅在那时执行：无效或被吸收的受击不会执行；这一击表现受击时在原版受击之后执行
         * （{@link #showingHurt}）。调用方在这里做出被击中的受害者另外应有的表现（球棒的击退）。它不得触碰血量池，也不得击杀。
         */
        public Builder onLanding(Runnable shown) {
            this.onLanding = Objects.requireNonNull(shown, "shown");
            return this;
        }

        /**
         * The hit shows vanilla's hurt when it lands, as {@code LivingEntity.damage} would have shown it: the hurt
         * packet, the camera tilt towards {@link #from} for a source vanilla knocks back with, and the hurt sound for
         * everybody around ({@code BodyHurt}). Every hit that lands without going through {@code damage} shows it
         * (owner 2026-12-03): a weapon's, a condition's ({@link BodyDamageService#damageByCondition}), the older
         * entries of {@link BodyDamageService}. The one exception is the rope, whose choke keeps its own (the victim's
         * hurt packet and the public choke sound, a drowning hurt). Like {@link #onLanding}, never for a voided or an
         * absorbed hit. Nothing on the server changes (no hurt cooldown, no knockback).
         * 这一击落下时表现原版受击，与 {@code LivingEntity.damage} 本会表现的一样：受击数据包，对原版会造成击退的来源朝 {@link #from}
         * 倾斜镜头，以及给周围每个人的受击音（{@code BodyHurt}）。每一次不经过 {@code damage} 而落下的受击都表现它（所有者
         * 2026-12-03）：武器的、伤病状态的（{@link BodyDamageService#damageByCondition}）、{@link BodyDamageService} 原有的入口。
         * 唯一的例外是绳索，其勒颈保留自己的表现（受害者的受击数据包与公开的窒息声，即溺水受击音）。与 {@link #onLanding} 一样，
         * 无效或被吸收的受击不会表现。服务端什么都不改变（没有受击冷却，没有击退）。
         */
        public Builder showingHurt() {
            this.showsHurt = true;
            this.hurtSound = true;
            return this;
        }

        /**
         * {@link #showingHurt} without the hurt sound, for a blow whose sound vanilla's {@code damage} has already
         * played to everybody around (a hit vanilla's shield blocked, landed again by a {@link BodyHitRepeat}).
         * 不带受击音的 {@link #showingHurt}，用于原版的 {@code damage} 已经向周围每个人播放过受击音的打击（被原版盾牌挡下、又由
         * {@link BodyHitRepeat} 再落一次的受击）。
         */
        Builder showingHurtHeardAlready() {
            this.showsHurt = true;
            this.hurtSound = false;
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
