package dev.caecorthus.sparkdlc.item.blade;

import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * One weapon of the blade mechanic ({@link BladeRules}): which stacks it is, what its stab deals (its plain click
 * deals the attack damage its stack carries, {@code health.MeleeAttackDamage}), how far its stab reaches, the death
 * reason of its kills, how long it has to be held to be sharpened and for how long it then stays raised, who
 * sharpens it at once by pressing the use key, who stabs with it without any stance, what a lethal plain click costs,
 * what cooldown a kill with it costs (which prices the end of a stance, {@link BladeRules#stanceCooldownTicks}), and who
 * wields it in the round. A profile is data and callbacks; the shared code ({@link BladeStance},
 * {@link BladeStrike}) knows no weapon and no role. The weapon's own feature builds its profile and registers it in
 * {@link BladeProfiles} at start-up.
 *
 * <p>{@code deathReason} is handed to Wathe as this very instance: NoellesRoles compares
 * {@code GameConstants.DeathReasons} by reference, so a weapon that kills with one of them passes the constant.</p>
 *
 * 刀刃机制（{@link BladeRules}）中的一把武器：对应哪些物品堆、刺击造成多少伤害（普通左键造成其物品堆携带的攻击伤害，
 * {@code health.MeleeAttackDamage}）、刺击够得着多远、击杀所用的死因、
 * 需要按住多久才算磨好以及之后保持举起多久、谁按下使用键即可立刻磨好、谁不必进入架势即可刺出、致命的普通左键要付出什么、
 * 用它击杀一次要付出多少冷却（架势结束时据此计价，{@link BladeRules#stanceCooldownTicks}），以及谁在对局中持用它。
 * 配置只是数据与回调；共用代码
 * （{@link BladeStance}、{@link BladeStrike}）不涉及任何武器或职业。武器所属的功能在启动时构造配置并登记到
 * {@link BladeProfiles}。
 *
 * <p>{@code deathReason} 以原实例交给 Wathe：NoellesRoles 按引用比较 {@code GameConstants.DeathReasons}，因此以其中某个死因
 * 击杀的武器必须传入该常量本身。</p>
 */
public final class BladeProfile {
    private final Predicate<ItemStack> blade;
    private final float stabDamage;
    private final double reach;
    private final int stanceTicks;
    private final Identifier deathReason;
    private final Windup windup;
    private final Predicate<PlayerEntity> sharpensInstantly;
    private final Predicate<PlayerEntity> alwaysReady;
    private final BiPredicate<PlayerEntity, ItemStack> raisesInStance;
    private final Predicate<ItemStack> freeIdleStance;
    private final PlainClick plainClick;
    private final KillCooldown killCooldown;
    private final Predicate<PlayerEntity> wielder;

    private BladeProfile(Builder builder) {
        this.blade = builder.blade;
        this.stabDamage = builder.stabDamage;
        this.reach = builder.reach;
        this.stanceTicks = builder.stanceTicks;
        this.deathReason = builder.deathReason;
        this.windup = builder.windup;
        this.sharpensInstantly = builder.sharpensInstantly;
        this.alwaysReady = builder.alwaysReady;
        this.raisesInStance = builder.raisesInStance;
        this.freeIdleStance = builder.freeIdleStance;
        this.plainClick = builder.plainClick;
        this.killCooldown = builder.killCooldown;
        this.wielder = builder.wielder;
    }

    /** A profile for the stacks of one item. / 针对某一物品的物品堆的配置。 */
    public static Builder of(Item item, Identifier deathReason) {
        Objects.requireNonNull(item, "item");
        return of(stack -> stack.isOf(item), deathReason);
    }

    /** A profile for the stacks {@code blade} accepts. / 针对 {@code blade} 接受的物品堆的配置。 */
    public static Builder of(Predicate<ItemStack> blade, Identifier deathReason) {
        return new Builder(Objects.requireNonNull(blade, "blade"), Objects.requireNonNull(deathReason, "deathReason"));
    }

    public boolean matches(ItemStack stack) {
        return stack != null && !stack.isEmpty() && blade.test(stack);
    }

    /** Vanilla damage points of a stab. / 一次刺击的原版伤害点数。 */
    public float stabDamage() {
        return stabDamage;
    }

    /** The length of the ray that picks the body part a stab strikes. / 用于判定刺击命中部位的射线长度。 */
    public double reach() {
        return reach;
    }

    /** How long the blade stays raised once sharpened. / 磨好后保持举起的刻数。 */
    public int stanceTicks() {
        return stanceTicks;
    }

    public Identifier deathReason() {
        return deathReason;
    }

    /**
     * The first held tick on which {@code holder}'s charge of {@code stack} is complete; 0 or less when this weapon
     * is never sharpened. Both sides. / {@code holder} 对 {@code stack} 的蓄力完成的第一个按住刻；该武器不需要磨刀时为 0 或更小。
     * 两端通用。
     */
    public int windupTicks(PlayerEntity holder, ItemStack stack) {
        return windup.ticks(holder, stack);
    }

    /**
     * Whether {@code holder} sharpens this weapon at once: a press of the use key raises the stance without any
     * windup and without starting an item use ({@link BladeStance#sharpenAtOnce}). Such a holder still stabs only
     * from the stance. Both sides.
     * {@code holder} 是否能立刻磨好这把武器：按下使用键即举起架势，没有前摇，也不会开始物品使用
     * （{@link BladeStance#sharpenAtOnce}）。这类持有者同样只能在架势中刺出。两端通用。
     */
    public boolean sharpensInstantly(PlayerEntity holder) {
        return sharpensInstantly.test(holder);
    }

    /**
     * Whether {@code holder} stabs with this weapon without the stance at all: a weapon whose use key itself stabs
     * (the Kunai, {@code item.ninja.NinjaKnifeBlade}). Both sides.
     * {@code holder} 是否完全不必进入架势即可用这把武器刺出：使用键本身即刺出的武器（苦无，{@code item.ninja.NinjaKnifeBlade}）。
     * 两端通用。
     */
    public boolean alwaysReady(PlayerEntity holder) {
        return alwaysReady.test(holder);
    }

    /**
     * Whether {@code holder} may start using {@code stack} again while the stance runs, because holding it raised is
     * a state of its own for that holder (a guard, say); the stance is neither restarted nor extended by it. Both
     * sides. / 架势进行中 {@code holder} 是否仍可再次开始使用 {@code stack}——因为对该持有者而言，保持举起本身就是一种状态
     * （例如格挡）；这不会重新开始或延长架势。两端通用。
     */
    public boolean raisesInStance(PlayerEntity holder, ItemStack stack) {
        return raisesInStance.test(holder, stack);
    }

    /**
     * Whether {@code holder} wields this weapon in the round, i.e. may raise and keep its stance (health mode aside,
     * {@link BladeStance#maySharpen(PlayerEntity, BladeProfile)}): by default a holder Wathe counts as playing and
     * alive who is no spectator; a weapon whose holder Wathe records as dead (the Vendetta, a promoted Wraith) says
     * who else. Both sides.
     * {@code holder} 是否在对局中持用这把武器，即可以举起并保持其架势（血量模式另计，
     * {@link BladeStance#maySharpen(PlayerEntity, BladeProfile)}）：默认是 Wathe 认定在局中存活且不是旁观者的持有者；持有者被
     * Wathe 记为死亡的武器（仇杀客，即晋升的冤魂）自行说明还有谁。两端通用。
     */
    public boolean mayWield(PlayerEntity holder) {
        return holder != null && wielder.test(holder);
    }

    /**
     * The default of {@link #mayWield}: Wathe counts {@code holder} as playing and alive, and it is no spectator.
     * {@link #mayWield} 的默认规则：Wathe 认定 {@code holder} 在局中存活，且其不是旁观者。
     */
    public static boolean playingAndAlive(PlayerEntity holder) {
        return holder != null && GameFunctions.isPlayerPlayingAndAlive(holder) && !holder.isSpectator();
    }

    /**
     * Server only: the item cooldown, in ticks, that a kill with {@code blade} (a stack of this weapon) would cost
     * {@code holder} right now; 0 when a kill costs no item cooldown (a weapon that is spent, has none or keeps its own
     * timer, a holder who pays none). It prices the end of a stance ({@link BladeRules#stanceCooldownTicks}); the
     * weapon's own kill path still pays its kill.
     * 仅服务端：此刻 {@code holder} 用 {@code blade}（这把武器的一个物品堆）击杀一次所要付出的物品冷却刻数；击杀不付物品冷却时为 0
     * （会被消耗、没有冷却或使用自己计时的武器，不付冷却的持有者）。架势结束时据此计价（{@link BladeRules#stanceCooldownTicks}）；
     * 击杀本身仍由武器自己的击杀路径支付。
     */
    public int killCooldownTicks(ServerPlayerEntity holder, ItemStack blade) {
        return Math.max(0, killCooldown.ticks(holder, blade));
    }

    /** Price the stack that raised the stance, even after a swap. / 即使已经换手，也按举起架势的那把刀结算。 */
    int stanceCooldownTicks(ServerPlayerEntity holder, ItemStack blade, int stabs) {
        if (stabs == 0 && freeIdleStance.test(blade)) {
            return 0;
        }
        return BladeRules.stanceCooldownTicks(stabs, killCooldownTicks(holder, blade));
    }

    /** What a plain click of {@code attacker} on {@code victim} costs. / {@code attacker} 对 {@code victim} 的普通左键要付出什么。 */
    PlainClick.Landed beginPlainClick(ServerPlayerEntity attacker, ServerPlayerEntity victim) {
        return plainClick.begin(attacker, victim);
    }

    /** See {@link #windupTicks}. / 见 {@link #windupTicks}。 */
    @FunctionalInterface
    public interface Windup {
        int ticks(PlayerEntity holder, ItemStack stack);
    }

    /** See {@link #killCooldownTicks}. / 见 {@link #killCooldownTicks}。 */
    @FunctionalInterface
    public interface KillCooldown {
        int ticks(ServerPlayerEntity holder, ItemStack blade);
    }

    /**
     * The weapon's own consequences of a plain left-click that lands on the pool. {@link #begin} runs right before
     * the hit is settled (a kill may change what is read here: its listeners run inside the hit) and returns what
     * runs right after it, told whether the blow costs what a kill costs (it was lethal, or a shield absorbed it
     * whole), which is where a weapon pays the cooldown or the use that its stab path pays for a kill. The stance is
     * ended by the shared code.
     * 普通左键命中血量池后该武器自身的后果。{@link #begin} 在这次命中结算之前执行（击杀可能改变此处读取的内容：其监听器在命中
     * 过程中运行），并返回命中之后执行的动作——该动作会被告知这一击是否要付出击杀的代价（致命，或被护盾整个吸收），武器在此支付
     * 其刺击路径为一次击杀所付的冷却或次数。架势由共用代码结束。
     */
    @FunctionalInterface
    public interface PlainClick {
        Landed NOTHING = costsAKill -> {
        };

        Landed begin(ServerPlayerEntity attacker, ServerPlayerEntity victim);

        /** See {@link PlainClick}. / 见 {@link PlainClick}。 */
        @FunctionalInterface
        interface Landed {
            void landed(boolean costsAKill);
        }
    }

    /** Builds a {@link BladeProfile}; what is not set is "none". / 构造 {@link BladeProfile}；未设置的项即“没有”。 */
    public static final class Builder {
        private final Predicate<ItemStack> blade;
        private final Identifier deathReason;
        private float stabDamage;
        private double reach = 3.0;
        private int stanceTicks = BladeRules.STANCE_TICKS;
        private Windup windup = (holder, stack) -> 0;
        private Predicate<PlayerEntity> sharpensInstantly = holder -> false;
        private Predicate<PlayerEntity> alwaysReady = holder -> false;
        private BiPredicate<PlayerEntity, ItemStack> raisesInStance = (holder, stack) -> false;
        private Predicate<ItemStack> freeIdleStance = stack -> false;
        private PlainClick plainClick = (attacker, victim) -> PlainClick.NOTHING;
        private KillCooldown killCooldown = (holder, blade) -> 0;
        private Predicate<PlayerEntity> wielder = BladeProfile::playingAndAlive;

        private Builder(Predicate<ItemStack> blade, Identifier deathReason) {
            this.blade = blade;
            this.deathReason = deathReason;
        }

        /**
         * Vanilla damage points of the stab. The plain click is the attack-damage attribute of the blade's item
         * ({@code health.MeleeAttackDamage}). / 刺击的原版伤害点数。普通左键即刀所属物品的攻击伤害属性
         * （{@code health.MeleeAttackDamage}）。
         */
        public Builder stabDamage(float stabDamage) {
            this.stabDamage = stabDamage;
            return this;
        }

        public Builder reach(double reach) {
            this.reach = reach;
            return this;
        }

        public Builder stanceTicks(int stanceTicks) {
            this.stanceTicks = stanceTicks;
            return this;
        }

        /** The weapon is sharpened by holding it in use. / 该武器通过持续使用来磨刀。 */
        public Builder sharpenedAfter(Windup windup) {
            this.windup = Objects.requireNonNull(windup, "windup");
            return this;
        }

        /**
         * Who sharpens the weapon at once with a press of the use key, instead of holding it for its windup.
         * 谁按下使用键即可立刻磨好这把武器，而不必按住到前摇结束。
         */
        public Builder sharpenedAtOnceBy(Predicate<PlayerEntity> sharpensInstantly) {
            this.sharpensInstantly = Objects.requireNonNull(sharpensInstantly, "sharpensInstantly");
            return this;
        }

        /** Who stabs without the stance; everybody for a weapon that is never sharpened. / 谁不必进入架势即可刺出；不需要磨刀的武器对所有人如此。 */
        public Builder alwaysReadyFor(Predicate<PlayerEntity> alwaysReady) {
            this.alwaysReady = Objects.requireNonNull(alwaysReady, "alwaysReady");
            return this;
        }

        public Builder raisesInStance(BiPredicate<PlayerEntity, ItemStack> raisesInStance) {
            this.raisesInStance = Objects.requireNonNull(raisesInStance, "raisesInStance");
            return this;
        }

        /** Waive only the cooldown for zero stabs. / 只免去一刺未出时的架势冷却。 */
        public Builder freeIdleStanceWhen(Predicate<ItemStack> freeIdleStance) {
            this.freeIdleStance = Objects.requireNonNull(freeIdleStance, "freeIdleStance");
            return this;
        }

        public Builder plainClick(PlainClick plainClick) {
            this.plainClick = Objects.requireNonNull(plainClick, "plainClick");
            return this;
        }

        /**
         * The cooldown a kill with the weapon costs its holder ({@link BladeProfile#killCooldownTicks}); unset, none.
         * 用这把武器击杀一次要付出的冷却（{@link BladeProfile#killCooldownTicks}）；未设置即没有。
         */
        public Builder killCooldown(KillCooldown killCooldown) {
            this.killCooldown = Objects.requireNonNull(killCooldown, "killCooldown");
            return this;
        }

        /**
         * Who wields the weapon in the round ({@link BladeProfile#mayWield}), in place of the default "playing and
         * alive". / 谁在对局中持用这把武器（{@link BladeProfile#mayWield}），取代默认的“在局中存活”。
         */
        public Builder wieldedBy(Predicate<PlayerEntity> wielder) {
            this.wielder = Objects.requireNonNull(wielder, "wielder");
            return this;
        }

        public BladeProfile build() {
            if (!(stabDamage > 0.0F) || !(reach > 0.0) || stanceTicks <= 0) {
                throw new IllegalArgumentException("a blade deals damage, reaches somewhere and stays raised: stab "
                        + stabDamage + ", reach " + reach + ", stance " + stanceTicks);
            }
            return new BladeProfile(this);
        }
    }
}
