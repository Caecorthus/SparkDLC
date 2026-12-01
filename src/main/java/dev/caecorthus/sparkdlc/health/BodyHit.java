package dev.caecorthus.sparkdlc.health;

import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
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
 * themselves.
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
    /** Vanilla points on each part, indexed by {@link BodyPart#ordinal()}. / 各部位上的原版点数，以 {@link BodyPart#ordinal()} 为下标。 */
    private final float[] amounts;
    private final float amount;
    /** The parts a shared hit names; null for a hit with an amount of its own per part. / 分担式受击指明的部位；逐部位给值的受击为 null。 */
    private final @Nullable Set<BodyPart> sharedTargets;
    /** The body points of a shared hit. / 分担式受击的部位伤害点数。 */
    private final int sharedPoints;
    private final boolean armored;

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
        this.amounts = amounts;
        this.amount = amount;
        this.sharedTargets = builder.sharedTargets;
        this.sharedPoints = builder.sharedPoints;
        this.armored = builder.armored;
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
        return !ignoresShields && (killer != null || weapon);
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

    void runOnLanding() {
        onLanding.run();
    }

    /** Whether there is anything to land. / 是否有任何东西可落下。 */
    boolean carriesDamage() {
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
        private @Nullable Set<BodyPart> sharedTargets;
        private int sharedPoints;
        private float sharedAmount;
        private float @Nullable [] eachAmounts;
        private boolean armored = true;
        private boolean shaped;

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
            return shared(targets, BodyDamageRules.fromVanilla(amount), amount, true);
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
            this.armored = armored;
            this.shaped = true;
            return this;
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
         * next layer after those absorbs it whole. A barrier ({@link BodyHitAnswer#blocked()}) stops it at any
         * budget. {@code Integer.MAX_VALUE} spends one unit of every layer it meets.
         * 这一击最多击穿 {@code layers} 层吸收护盾并各消耗一层，之后全额落下；再往后的一层会把它整个吸收。屏障
         * （{@link BodyHitAnswer#blocked()}）无论额度多少都能挡下它。{@code Integer.MAX_VALUE} 会让途中每种护盾各消耗一层。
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
         * hit. This is where a caller shows what a struck victim shows (the hurt packet). It must not touch the
         * pool or kill.
         * 在这一击写入血量池之前执行一次，且仅在那时执行：无效或被吸收的受击不会执行。调用方在这里做出被击中的受害者应有的表现
         * （受击数据包）。它不得触碰血量池，也不得击杀。
         */
        public Builder onLanding(Runnable shown) {
            this.onLanding = Objects.requireNonNull(shown, "shown");
            return this;
        }

        /** Reads the pool once, for the shares of a shared hit. / 读取一次血量池，用于计算分担式受击的份额。 */
        public BodyHit build() {
            if (!shaped) {
                throw new IllegalStateException("a body hit lands something: call on, onEachPart or unarmored");
            }
            if (eachAmounts != null) {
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
         * among all the targets, and with no target at all over the whole body, by their maxima, which is where
         * overflow goes.
         * 分担式受击在各部位上的量：在仍有血量的目标部位之间的份额；目标部位全部归零时在全部目标之间、没有任何目标时在全身
         * 范围内按上限分配，即溢出的去向。
         */
        private float[] sharedAmounts() {
            float[] amounts = new float[PARTS.length];
            if (sharedPoints <= 0) {
                return amounts;
            }
            int[] shares = BodyHealthComponent.KEY.get(victim).targetShares(sharedTargets, sharedPoints);
            if (isEmpty(shares)) {
                shares = BodyDamageRules.targetShares(full(), sharedTargets, sharedPoints);
            }
            if (isEmpty(shares)) {
                shares = BodyDamageRules.targetShares(full(), EVERY_PART, sharedPoints);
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

        private static int[] full() {
            int[] pool = new int[PARTS.length];
            for (BodyPart part : PARTS) {
                pool[part.ordinal()] = part.maxHealth();
            }
            return pool;
        }
    }
}
