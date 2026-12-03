package dev.caecorthus.sparkdlc.item.blade;

import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyHitOutcome;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.health.VanillaHit;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * The blows of a blade ({@link BladeRules}). Server only; names no weapon and no role.
 *
 * <p><b>The stab.</b> A weapon keeps its own stab path (its packet, its targeting, its vetoes, its record, sound and
 * swing) and changes two things in it. Before anything is spent it asks {@link #accepts} when the pool applies to
 * the victim ({@link #poolApplies}). And where it used to call {@code GameFunctions.killPlayer} it calls
 * {@link #strike} with that very call as {@code kill}: where the pool does not apply the call runs unchanged, where
 * it applies the stab deals the profile's stab damage to the body part its ray strikes, through the victim's armour.
 * The weapon then pays what a kill costs (cooldown, a counted use) only if {@link Result#costsAKill()}.</p>
 *
 * <p>A stab does not go through {@code LivingEntity.damage}: the victim's hurt invulnerability neither stops it nor
 * is started by it, and it does not knock back, so stabs can follow each other. What that call would have done and
 * still matters is done here: the hurt animation and sound (the vanilla hurt packet, with an attacker-less source so
 * that nothing about the striker is sent). The Last Escape window of either player, which that call refused, is an
 * immunity of the health feature now and voids the blow like any other hit. Whatever else answers a stab before it
 * lands in the weapon's own path (a parry, a role's target limits, the packet guards) stays where it is, ahead of
 * this call.</p>
 *
 * <p>A blow is one hit of the health feature ({@code BodyDamageService.land}), so it is offered to the registered
 * immunities and shields before it lands, with the ray's start as its origin. A lethal blow is one that leaves the
 * pool lethal and therefore calls {@code killPlayer}, whether that death is then committed, taken back or turned
 * into a fake death. A blow that costs what a kill costs (owner, 2026-11-30: a lethal one, and one a shield absorbed
 * whole, {@code BodyHitOutcome.costsAKill}) ends the striker's stance; a wound and a blow an immunity voided cost
 * nothing.</p>
 *
 * <p><b>The plain click</b> is a vanilla attack; {@link #register} tells the health feature what it is worth (the
 * attack damage of the blade's stack, {@code health.MeleeAttackDamage}) and why its victim dies
 * ({@code health.VanillaHitRule}), for every registered profile.</p>
 *
 * 刀刃的各种打击（{@link BladeRules}）。仅服务端；不涉及任何武器或职业。
 *
 * <p><b>刺击。</b>武器保留自己的刺击路径（数据包、选目标、各项否决、记录、音效与挥手），只改动其中两处。在消耗任何东西之前，
 * 若血量池适用于受害者（{@link #poolApplies}），先询问 {@link #accepts}。原先调用 {@code GameFunctions.killPlayer} 的地方改为调用
 * {@link #strike}，并把那次调用本身作为 {@code kill} 传入：血量池不适用时该调用原样执行；适用时，这一刺对其射线击中的部位造成
 * 配置规定的刺击伤害，并经过受害者的护甲。之后只有在 {@link Result#costsAKill()} 时，武器才支付一次击杀的代价（冷却、计次）。</p>
 *
 * <p>刺击不经过 {@code LivingEntity.damage}：受害者的受击无敌既挡不住它，也不会因它而开始，并且没有击退，因此可以连续刺出。
 * 那次调用本会做而仍然重要的事在这里补上：受击动画与音效（原版受击数据包，使用无攻击者的来源，不发送任何关于出手者的信息）。
 * 那次调用会拒绝的任一方的脱险窗口，如今是血量功能的一项免疫，与其他受击一样把这一击判为无效。武器自身路径中其余在刺击落下之前
 * 作答的逻辑（格挡、职业的目标限制、数据包守卫）仍留在原处，即本调用之前的位置。</p>
 *
 * <p>一击就是血量功能的一次受击（{@code BodyDamageService.land}），因此在落下之前会交给已注册的免疫与护盾，并以射线起点作为
 * 来源位置。致命一击指让血量池进入致死状态、因而调用 {@code killPlayer} 的一击，无论该死亡随后落定、被取消还是变为假死。
 * 付出击杀代价的一击（所有者，2026-11-30：致命一击，以及被护盾整个吸收的一击，{@code BodyHitOutcome.costsAKill}）会结束
 * 出手者的架势；未致死的伤害与被免疫判为无效的一击不付出任何代价。</p>
 *
 * <p><b>普通左键</b>是一次原版攻击；{@link #register} 为每个已登记的配置告知血量功能它折合多少伤害（刀所在物品堆的攻击伤害，
 * {@code health.MeleeAttackDamage}）、受害者因何而死（{@code health.VanillaHitRule}）。</p>
 */
public final class BladeStrike {
    private static boolean registered;

    private BladeStrike() {
    }

    /** What a stab did. / 一次刺击的结果。 */
    public enum Result {
        /** The pool did not apply: the weapon's own kill call ran. / 血量池不适用：执行了武器自身的击杀调用。 */
        KILLED_OUTRIGHT,
        /**
         * Body damage that left the pool lethal: Wathe's kill ran, whether the death was committed or taken back.
         * 部位伤害使血量池致死：已执行 Wathe 的击杀，无论死亡落定还是被取消。
         */
        LETHAL,
        /**
         * A shield took the whole blow in the victim's place and was consumed by it; the victim is not hurt.
         * 护盾替受害者承受了这一整击并被其消耗；受害者没有受伤。
         */
        ABSORBED,
        /** Body damage the victim survived. / 受害者承受住的部位伤害。 */
        WOUNDED,
        /**
         * Refused before any damage, or voided by an immunity; nothing happened and nothing was spent.
         * 在造成伤害前被拒绝，或被免疫判为无效；什么都没有发生，也没有消耗任何东西。
         */
        REFUSED;

        /**
         * Whether the weapon pays what it pays for a kill ({@link BladeRules#costsAKill}): the kill ran, or a shield
         * absorbed the blow (owner, 2026-11-30).
         * 武器是否要支付一次击杀的代价（{@link BladeRules#costsAKill}）：击杀已执行，或护盾吸收了这一击（所有者，2026-11-30）。
         */
        public boolean costsAKill() {
            return this == KILLED_OUTRIGHT || this == LETHAL || this == ABSORBED;
        }

        /** The result of a blow that was settled on the pool. / 在血量池上结算的一击所对应的结果。 */
        static Result of(BodyHitOutcome outcome) {
            return switch (outcome) {
                case VOIDED -> REFUSED;
                case ABSORBED -> ABSORBED;
                case WOUNDED -> WOUNDED;
                case LETHAL, KILL_TAKEN_BACK -> LETHAL;
            };
        }
    }

    /**
     * Registered once from {@code SparkDLC#onInitialize}: the plain click of every blade, as a rule of the health
     * feature. A direct melee hit by a player whose main hand holds a registered blade is worth the attack damage
     * of that stack ({@code MeleeAttackDamage.of}, its tooltip value) and kills with the profile's death reason; one
     * that costs what a kill costs (a lethal one, or one a shield absorbed) ends the stance, and the weapon's own
     * {@link BladeProfile.PlainClick} is told so. The plain click stays the main hand's although the rest of the
     * mechanic takes the off hand too (owner, 2026-12-01): a left-click is a vanilla attack, which is made with the
     * main hand, and Wathe lets it land only for what that hand holds. An off-hand blade's left-click is its stance
     * stab; outside the stance the click is the main hand's own.
     * 由 {@code SparkDLC#onInitialize} 注册一次：把每把刀的普通左键登记为血量功能的一条规则。主手持有已登记刀刃的玩家的直接近战
     * 命中，按该物品堆的攻击伤害（{@code MeleeAttackDamage.of}，即其提示中的数值）计算，并以配置的死因击杀；付出击杀代价的
     * 一击（致命，或被护盾吸收）会结束架势，并告知武器自身的 {@link BladeProfile.PlainClick}。尽管机制的其余部分同样
     * 接入副手（所有者，2026-12-01），普通左键仍属于主手：左键是原版攻击，由主手发出，而 Wathe 只依那只手中的物品决定
     * 它能否命中。副手刀的左键就是它在架势中的刺击；架势之外，左键是主手自己的。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BodyDamageService.registerVanillaHitRule(BladeStrike::plainClickOf);
        // A blade's plain click is its stack's attack damage, so every blade must be a weapon that carries one: a
        // profile whose item was given none would hit as a bare hand, and that is caught at start-up instead.
        // 刀刃的普通左键即其物品堆的攻击伤害，因此每把刀都必须是带有该属性的武器：物品没有该属性的配置会按空手命中，这一点改在
        // 启动时发现。
        MeleeAttackDamage.requireWeapons("a blade of the blade mechanic", stack -> BladeProfiles.of(stack) != null);
    }

    private static @Nullable VanillaHit plainClickOf(ServerPlayerEntity victim, DamageSource source) {
        if (!source.isOf(DamageTypes.PLAYER_ATTACK) || !(source.getAttacker() instanceof ServerPlayerEntity attacker)
                || source.getSource() != attacker || attacker == victim) {
            return null;
        }
        ItemStack blade = attacker.getMainHandStack();
        BladeProfile profile = BladeProfiles.of(blade);
        return profile == null ? null : new PlainClickHit(attacker, victim, profile, MeleeAttackDamage.of(blade));
    }

    /**
     * Whether a stab at {@code victim} is settled on the body-health pool: the pool applies to the victim and the
     * stab is not {@code outright}. A weapon passes {@code outright} for a victim it reached through a stand-in that
     * one stab ends (a Raven Form crow resolved to its owner), whose outcome stays the kill it always was.
     * 刺向 {@code victim} 的一刺是否在部位血量池上结算：血量池适用于受害者，且这一刺不是 {@code outright}。受害者是经由“一刺即
     * 结束”的替身命中时（解析为其主人的化鸦乌鸦），武器传入 {@code outright}，其结果仍是一直以来的直接击杀。
     */
    public static boolean poolApplies(ServerPlayerEntity victim, boolean outright) {
        return !outright && BodyDamageService.applies(victim);
    }

    /**
     * Whether {@code attacker} may stab a victim the pool covers right now, and if so takes the stab: the profile's
     * blade is in the hand the mechanic reads ({@link BladeStance#bladeHand}: the main hand, or the off hand when only
     * it holds a blade) and not cooling down, the attacker is in the stance raised with it in that hand or always
     * ready, the stance has a stab left ({@link BladeRules#STABS_PER_STANCE}; an accepted stance stab is counted), and
     * the attacker has not stabbed since the last server tick ({@link BladeRules#acceptsStab}). A stab that arrives while
     * the blade's charge is still held and would be complete at a release raises the stance first
     * ({@link BladeStanceComponent#stabbed}). An accepted stab ends
     * the item use the blade may still be held in, as the release that used to precede a stab did; the stance goes
     * on, until the server tick after its last stab. Call once per stab, after the weapon's own target checks and before anything that a refused stab must not
     * spend (a parry, a record, a use). A stab packet names no hand (Wathe's {@code KnifeStabPayload} has only a
     * target), so the hand is the one the stance was raised in.
     * {@code attacker} 此刻能否刺向血量池覆盖的受害者；可以时同时占用这一刺：配置对应的刀在机制读取的那只手中
     * （{@link BladeStance#bladeHand}：主手，或只有副手持刀时的副手）且未在冷却，攻击者处于在那只手中用它举起的架势中或随时可刺，
     * 该架势还剩刺击次数（{@link BladeRules#STABS_PER_STANCE}；被接受的架势刺击会被计数），并且自上一个服务端刻以来尚未刺过
     * （{@link BladeRules#acceptsStab}）。刀的蓄力仍被按住、且在松手时已算完成时到达的刺击，
     * 会先举起架势（{@link BladeStanceComponent#stabbed}）。被接受的刺击会结束刀可能仍处于的物品使用，如同以往
     * 刺击之前的松手；架势继续，直到其最后一刺之后的那个服务端刻。每次刺击调用一次，位于武器自身的目标检查之后、任何不应被一次遭拒的刺击消耗的东西（格挡、记录、
     * 次数）之前。刺击数据包不携带手（Wathe 的 {@code KnifeStabPayload} 只有目标），因此出刺的手就是举起架势的那只手。
     */
    public static boolean accepts(ServerPlayerEntity attacker, BladeProfile profile) {
        return accepts(attacker, profile, BladeStance.bladeHand(attacker));
    }

    /**
     * {@link #accepts(ServerPlayerEntity, BladeProfile)} for a blade held in {@code hand}, for a weapon whose own
     * path knows the hand (the Kunai, whose use key stabs from either hand as it always did). A stance stab is
     * accepted only from the hand the stance was raised in.
     * 针对握在 {@code hand} 中的刀的 {@link #accepts(ServerPlayerEntity, BladeProfile)}，供自身路径知道是哪只手的武器使用（苦无：
     * 其使用键一如既往地可从任一只手刺出）。架势中的刺击只接受来自举起架势那只手的。
     */
    public static boolean accepts(ServerPlayerEntity attacker, BladeProfile profile, Hand hand) {
        BladeStanceComponent stance = BladeStanceComponent.KEY.get(attacker);
        ItemStack held = attacker.getStackInHand(hand);
        // A stab sent the moment the client's own count of a held charge was full raises the stance it stands for.
        // 客户端对按住的蓄力刚计满时发出的一刺，会举起它所代表的架势。
        stance.stabbed(profile, hand);
        boolean fromStance = stance.isRaisedWith(profile, hand);
        if (!BladeRules.acceptsStab(
                profile.matches(held),
                attacker.getItemCooldownManager().isCoolingDown(held.getItem()),
                fromStance,
                stance.hasStabsLeft(),
                profile.alwaysReady(attacker),
                stance.struckThisTick())) {
            return false;
        }
        stance.takeStrike();
        if (fromStance) {
            // One of the stance's three stabs, whatever then answers it (a parry, an immunity, a wound, a kill).
            // 架势三刺中的一刺，无论随后由什么作答（格挡、免疫、致伤、击杀）。
            stance.countStab();
        }
        if (attacker.isUsingItem() && profile.matches(attacker.getActiveItem())) {
            // An ordinary end of the use: the stance survives it (BladeStance). / 以正常方式结束使用：架势不受影响（BladeStance）。
            attacker.stopUsingItem();
        }
        return true;
    }

    /**
     * A stab of {@code attacker} at {@code victim} along the attacker's look. See the class comment and
     * {@link #strike(ServerPlayerEntity, ServerPlayerEntity, BladeProfile, ServerPlayerEntity, Vec3d, Vec3d, boolean, Runnable)}.
     * {@code attacker} 沿自身视线刺向 {@code victim} 的一刺。见类注释与
     * {@link #strike(ServerPlayerEntity, ServerPlayerEntity, BladeProfile, ServerPlayerEntity, Vec3d, Vec3d, boolean, Runnable)}。
     */
    public static Result strike(ServerPlayerEntity attacker, ServerPlayerEntity victim, BladeProfile profile,
                                boolean outright, Runnable kill) {
        return strike(attacker, victim, profile, attacker, attacker.getEyePos(), attacker.getRotationVec(1.0F),
                outright, kill);
    }

    /**
     * A stab at {@code victim} that {@code attacker} answers for, along the ray from {@code start} in
     * {@code direction} (the profile's reach long). Where the pool does not apply ({@link #poolApplies}) {@code kill}
     * runs and that is all. Where it applies, the victim shows a hurt, the part the ray strikes ({@code BodyHitboxes.resolve}, rewound for
     * {@code shooter}; null rewinds only the view delay, for a stab no real client aimed) takes the profile's stab
     * damage through the armour over it, and a lethal pool is killed by {@code kill} itself, the weapon's own call
     * {@code GameFunctions.killPlayer(victim, true, attacker, profile.deathReason())} with those same objects (a
     * weapon may do right before it what it always did right before its kill, the Swordfish's consumption). The hurt is shown only by a
     * blow that lands: one an immunity voids ({@link Result#REFUSED}) or a shield absorbs ({@link Result#ABSORBED})
     * leaves the victim untouched. A blow that {@link Result#costsAKill()} ends the attacker's stance.
     * 由 {@code attacker} 负责的、刺向 {@code victim} 的一刺，沿自 {@code start} 起、方向为 {@code direction} 的射线（长度为配置的
     * 距离）。血量池不适用时（{@link #poolApplies}）只执行 {@code kill}。适用时受害者表现一次受击，射线击中的部位（{@code BodyHitboxes.resolve}，按 {@code shooter} 回溯；传 null 时只回溯视图滞后，用于并非由真实
     * 客户端瞄准的刺击）经其上的护甲承受配置的刺击伤害；血量池致死时由 {@code kill} 本身击杀，即武器自己的、使用这同一组对象的
     * {@code GameFunctions.killPlayer(victim, true, attacker, profile.deathReason())} 调用（武器可在其前做它一贯在击杀之前所做
     * 的事，例如剑鱼的消耗）。只有落下的一击才有受击表现：
     * 被免疫判为无效（{@link Result#REFUSED}）或被护盾吸收（{@link Result#ABSORBED}）的一击不会触及受害者。
     * {@link Result#costsAKill()} 的一击会结束攻击者的架势。
     */
    public static Result strike(ServerPlayerEntity attacker, ServerPlayerEntity victim, BladeProfile profile,
                                @Nullable ServerPlayerEntity shooter, Vec3d start, Vec3d direction, boolean outright,
                                Runnable kill) {
        if (!poolApplies(victim, outright)) {
            kill.run();
            return Result.KILLED_OUTRIGHT;
        }
        ServerWorld world = victim.getServerWorld();
        Vec3d end = start.add(direction.multiply(profile.reach()));
        BodyPart part = BodyHitboxes.resolve(shooter, victim, start, end).part();
        BodyHitOutcome outcome = BodyDamageService.land(BodyHit
                .of(victim, world.getDamageSources().playerAttack(attacker), attacker, profile.deathReason())
                .on(EnumSet.of(part), profile.stabDamage())
                .from(start)
                .onLanding(() -> world.sendEntityDamage(victim, world.getDamageSources().generic()))
                .build(), kill);
        Result result = Result.of(outcome);
        if (result.costsAKill()) {
            // The stance's own kill only when the attacker aimed this stab now (a replay passes no shooter).
            // 只有攻击者此刻亲手瞄准的这一刺才算架势自己的击杀（回放不传入 shooter）。
            BladeStance.endAfterAKill(attacker, profile, shooter == attacker);
        }
        return result;
    }

    /**
     * What a blade pays for a kill (its cooldown, a counted use), for a blow that was settled through
     * {@link #strike}: {@code cost} runs at once for a blow that {@link Result#costsAKill()}; for one the victim
     * survived ({@link Result#WOUNDED}) it is handed over for the day the victim dies of the bleeding that blow caused
     * (owner 2026-12-02, {@code BodyConditions.oweOnBleedOut}), so it must stand being late: the blade may no longer
     * be in hand, and a cooldown is the item's, wherever the blade is. A refused blow never pays.
     * 刀为一次击杀付出的代价（冷却、计次），用于经 {@link #strike} 结算的一击：{@link Result#costsAKill()} 的一击立即执行
     * {@code cost}；受害者承受住的一击（{@link Result#WOUNDED}）把它交出，留待受害者因这一击引发的出血而死的那一天（所有者
     * 2026-12-02，{@code BodyConditions.oweOnBleedOut}），因此它必须经得起迟到：刀可能已不在手中，而冷却属于物品本身，无论刀在
     * 哪里。被拒绝的一击永不付出。
     */
    public static void whenKillIsPaid(Result blow, ServerPlayerEntity attacker, ServerPlayerEntity victim,
                                      Runnable cost) {
        if (blow.costsAKill()) {
            cost.run();
        } else if (blow == Result.WOUNDED) {
            BodyConditions.oweOnBleedOut(attacker, victim, cost);
        }
    }

    /** The plain click of one blade on one victim. / 某把刀对某名受害者的普通左键。 */
    private static final class PlainClickHit implements VanillaHit {
        private final ServerPlayerEntity attacker;
        private final ServerPlayerEntity victim;
        private final BladeProfile profile;
        private final float amount;
        private BladeProfile.PlainClick.Landed landed = BladeProfile.PlainClick.NOTHING;

        PlainClickHit(ServerPlayerEntity attacker, ServerPlayerEntity victim, BladeProfile profile, float amount) {
            this.attacker = attacker;
            this.victim = victim;
            this.profile = profile;
            this.amount = amount;
        }

        @Override
        public float amount() {
            return amount;
        }

        @Override
        public Identifier deathReason() {
            return profile.deathReason();
        }

        @Override
        public void beforeLanding() {
            landed = profile.beginPlainClick(attacker, victim);
        }

        @Override
        public void landed(BodyHitOutcome outcome) {
            // Owner, 2026-11-30: a click a shield absorbed costs what a lethal one costs; a voided one costs nothing.
            // 所有者，2026-11-30：被护盾吸收的左键与致命的左键付出同样的代价；被判无效的左键不付出任何代价。
            boolean costsAKill = outcome.costsAKill();
            landed.landed(costsAKill);
            if (costsAKill) {
                BladeStance.endAfterAKill(attacker, profile, true);
            } else if (outcome == BodyHitOutcome.WOUNDED) {
                // Owner 2026-12-02: a victim who bleeds out of this click costs the weapon what a kill costs, then.
                // The stance of that day is not this click's to end.
                // 所有者 2026-12-02：受害者因这一下左键流血而死时，武器在那时付出一次击杀的代价。届时的架势不归这一下左键结束。
                BladeProfile.PlainClick.Landed owed = landed;
                BodyConditions.oweOnBleedOut(attacker, victim, () -> owed.landed(true));
            }
        }
    }
}
