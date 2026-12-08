package dev.caecorthus.sparkdlc.item.blade;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.health.VanillaHit;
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

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;

/**
 * The blows of a blade ({@link BladeRules}), and the one way every weapon of the blade-and-melee family strikes
 * ({@link #strike(Attack, boolean, Runnable)}). Server only; names no weapon and no role.
 *
 * <p><b>One entry point (2026-12-03, mode parity).</b> A weapon of the family builds its attack once (victim, attacker,
 * death reason, what it deals on the body-health pool, its pierce, and what it owes: {@code BodyHit.Builder}'s
 * {@code whenKillIsPaid}, {@code whenVictimDies}, {@code onOutcome}) and strikes with it through
 * {@code attack.api.Attacks.strike}, with its own kill call as the kill. The core picks the landing: the kill at once in
 * classic mode, the pool on a victim health mode covers, where the kill runs only for a lethal pool. No weapon asks the
 * mode itself. What the attack owes is settled by the core once its outcome is final, the same way in both modes, and
 * a wound that bleeds out later pays it by itself (owner ruling 5). A weapon pays what a kill costs (its cooldown, a
 * counted use) when the attack {@code AttackOutcome.costsAKill()}: the kill ran, or a shield took the attack whole
 * (owner, 2026-11-30); an attack an immunity voided costs nothing, in either mode.</p>
 *
 * <p><b>Stand-ins.</b> A victim reached through a stand-in that one blow ends (a Raven Form crow resolved to its owner)
 * keeps the outright kill it always had, also with health mode on. That is decided here and nowhere else: the weapon
 * says {@code throughStandIn}, and the strike runs with the pool exclusion {@link #STAND_IN_EXCLUSION} keeping that
 * one attack off the pool, so the core lands it as a classic kill. How a weapon learns that its victim is a stand-in's
 * owner stays the weapon's own (its target resolution); what follows from it is this one rule.</p>
 *
 * <p><b>The stab.</b> A blade keeps its own stab path (its packet, its targeting, its vetoes, its record, sound and
 * swing) and changes two things in it. Before anything is spent it asks the mechanic's gate ({@link #gate}, through
 * {@link #refusesStab}): a stab the pool would take is accepted only from the blade's stance. And where it used to call
 * {@code GameFunctions.killPlayer} it strikes with {@link #stab}, its kill call passed as the kill: the stab deals the
 * profile's stab damage to the body part its ray strikes, through the victim's armour, from the ray's start. A stab does
 * not go through {@code LivingEntity.damage}: the victim's hurt invulnerability neither stops it nor is started by it,
 * and it does not knock back, so stabs can follow each other; a stab that lands shows the vanilla hurt (the hit's
 * default, {@code health.BodyHurt}: the hurt packet with an attacker-less source, which names no striker; the
 * victim's camera tilt towards the ray's start, as vanilla tilts towards an attacker; the hurt sound for everybody
 * around). A blow that costs what a kill costs ends the striker's
 * stance; a wound and a voided blow do not.</p>
 *
 * <p><b>The plain click</b> is a vanilla attack; {@link #register} tells the health feature what it is worth (the
 * attack damage of the blade's stack, {@code health.MeleeAttackDamage}), why its victim dies
 * ({@code health.VanillaHitRule}) and what it owes ({@code VanillaHit.declare}), for every registered profile.</p>
 *
 * 刀刃的各种打击（{@link BladeRules}），以及刀刃与近战一族的每件武器出手的唯一方式（{@link #strike(Attack, boolean, Runnable)}）。
 * 仅服务端；不涉及任何武器或职业。
 *
 * <p><b>唯一入口（2026-12-03，模式互通）。</b>这一族的武器只构造一次攻击（受害者、攻击者、死因、在部位血量池上造成什么、穿透、
 * 以及它欠下什么：{@code BodyHit.Builder} 的 {@code whenKillIsPaid}、{@code whenVictimDies}、{@code onOutcome}），经
 * {@code attack.api.Attacks.strike} 出手，以自己的击杀调用作为击杀。由核心选择落地方式：原模式立即击杀；血量模式覆盖受害者时落在
 * 血量池上，只有血量池致死才执行击杀。没有武器自己询问模式。攻击欠下的东西由核心在结局确定后结算，两种模式方式相同，之后流血
 * 致死的伤口会自行支付（所有者裁决 5）。攻击 {@code AttackOutcome.costsAKill()} 时武器付出击杀的代价（冷却、计次）：击杀已执行，
 * 或护盾整个接下了攻击（所有者，2026-11-30）；被免疫判为无效的攻击在两种模式下都不付出任何代价。</p>
 *
 * <p><b>替身。</b>经由“一击即结束”的替身触及的受害者（被解析为其主人的化鸦乌鸦）保持其一贯的直接击杀，血量模式开启时同样
 * 如此。这一点只在这里决定：武器给出 {@code throughStandIn}，出手时由池外规则 {@link #STAND_IN_EXCLUSION} 让这一次攻击不进入
 * 血量池，于是核心把它作为原模式击杀落下。武器如何得知其受害者是替身的主人仍归武器自己（其选目标逻辑）；由此得出的结果只有这一条
 * 规则。</p>
 *
 * <p><b>刺击。</b>刀刃保留自己的刺击路径（数据包、选目标、各项否决、记录、音效与挥手），只改动其中两处。在消耗任何东西之前询问
 * 机制的关口（{@link #gate}，经由 {@link #refusesStab}）：血量池会接下的刺击只能从刀的架势中接受。原先调用
 * {@code GameFunctions.killPlayer} 的地方改为以 {@link #stab} 出手，把那次击杀调用作为击杀传入：这一刺对其射线击中的部位、经
 * 受害者的护甲造成配置的刺击伤害，来源为射线起点。刺击不经过 {@code LivingEntity.damage}：受害者的受击无敌既挡不住它，也不会因它
 * 而开始，并且没有击退，因此可以连续刺出；落下的刺击表现原版受击（受击的默认表现，{@code health.BodyHurt}：使用无攻击者来源的受击数据包，不点名出手者；受害者
 * 的镜头朝射线起点倾斜，正如原版朝攻击者倾斜；给周围每个人的受击音）。付出击杀代价的
 * 一击结束出手者的架势；伤势与被判无效的一击不会。</p>
 *
 * <p><b>普通左键</b>是一次原版攻击；{@link #register} 为每个已登记的配置告知血量功能它折合多少伤害（刀所在物品堆的攻击伤害，
 * {@code health.MeleeAttackDamage}）、受害者因何而死（{@code health.VanillaHitRule}）以及它欠下什么
 * （{@code VanillaHit.declare}）。</p>
 */
public final class BladeStrike {
    /**
     * The pool exclusion of a strike through a stand-in ({@link #strike(Attack, boolean, Runnable)}). An id of the
     * attack core's registry: not saved, not on the wire. / 经由替身出手的池外规则（{@link #strike(Attack, boolean, Runnable)}）。
     * 攻击核心登记表中的 id：不保存，也不上线路。
     */
    public static final Identifier STAND_IN_EXCLUSION = SparkDLC.id("stand_in_outright");

    /**
     * The victim of the stand-in strike whose landing is being chosen on this thread, else unset.
     * 本线程上正在选择落地方式的替身出手的受害者；没有时不设置。
     */
    private static final ThreadLocal<ServerPlayerEntity> STAND_IN = new ThreadLocal<>();

    private static boolean registered;

    private BladeStrike() {
    }

    /**
     * What the blade mechanic makes of one stab ({@link #gate}). / 刀刃机制对一次刺击的判定（{@link #gate}）。
     */
    public enum StabGate {
        /**
         * The mechanic does not govern the stab: it would not land on the pool (health mode off, a victim outside the
         * round, a stand-in), or the mechanic does not exist for the striker (health mode off for the striker while a
         * coverage rule puts the victim on the pool, {@code health.BodyPoolCoverage}). Nothing was touched; the stab
         * is what it always was.
         * 机制不管辖这一刺：它不会落在血量池上（血量模式关闭、受害者不在对局中、替身），或刀刃机制对出手者不存在（血量模式对出手者
         * 关闭，而覆盖规则把受害者放上了血量池，{@code health.BodyPoolCoverage}）。没有改动任何状态；这一刺与以往相同。
         */
        UNGOVERNED,
        /** The mechanic accepted the stab and took it ({@link #accepts}). / 机制接受了这一刺并占用了它（{@link #accepts}）。 */
        TAKEN,
        /** The mechanic refused the stab: drop it. / 机制拒绝了这一刺：丢弃它。 */
        REFUSED
    }

    /**
     * Registered once from {@code SparkDLC#onInitialize}: the plain click of every blade, as a rule of the health
     * feature, and the stand-in pool exclusion. A direct melee hit by a player whose main hand holds a registered blade
     * is worth the attack damage of that stack ({@code MeleeAttackDamage.of}, its tooltip value) and kills with the
     * profile's death reason; one that costs what a kill costs (a lethal one, or one a shield absorbed) ends the stance,
     * and the weapon's own {@link BladeProfile.PlainClick} is told so, at once or, for a wound, when the victim bleeds out
     * of it. The plain click stays the main hand's although the rest of the mechanic takes the off hand too (owner,
     * 2026-12-01): a left-click is a vanilla attack, which is made with the main hand, and Wathe lets it land only for
     * what that hand holds. An off-hand blade's left-click is its stance stab; outside the stance the click is the main
     * hand's own. The exclusion only keeps an attack off the pool, and any one exclusion does, so registering it here
     * moves nothing.
     * 由 {@code SparkDLC#onInitialize} 注册一次：把每把刀的普通左键登记为血量功能的一条规则，以及替身的池外规则。主手持有已登记
     * 刀刃的玩家的直接近战命中，按该物品堆的攻击伤害（{@code MeleeAttackDamage.of}，即其提示中的数值）计算，并以配置的死因击杀；
     * 付出击杀代价的一击（致命，或被护盾吸收）会结束架势，并告知武器自身的 {@link BladeProfile.PlainClick}——立即告知，伤势则在受害者
     * 因它流血而死时告知。尽管机制的其余部分同样接入副手（所有者，2026-12-01），普通左键仍属于主手：左键是原版攻击，由主手发出，
     * 而 Wathe 只依那只手中的物品决定它能否命中。副手刀的左键就是它在架势中的刺击；架势之外，左键是主手自己的。池外规则只会让攻击
     * 不进入血量池，且任一条都会如此，因此在这里注册不会移动任何东西。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BodyDamageService.registerVanillaHitRule(BladeStrike::plainClickOf);
        Attacks.registerPoolExclusion(STAND_IN_EXCLUSION, (victim, killer, reason) -> STAND_IN.get() == victim);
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
     * The one strike of the family: {@code attack} through {@code Attacks.strike}, with {@code kill} the weapon's own
     * kill call for its victim. With {@code throughStandIn} the victim was reached through a stand-in one blow ends (a
     * Raven Form crow resolved to its owner): the attack is kept off the pool ({@link #STAND_IN_EXCLUSION}) and lands as
     * the outright kill it always was, its consequences settled as for any classic attack. Only this attack: a strike
     * started inside its kill is decided on its own. Returns what became of the attack.
     * 这一族唯一的出手：经 {@code Attacks.strike} 打出 {@code attack}，{@code kill} 是武器针对其受害者自己的击杀调用。
     * {@code throughStandIn} 为真时，受害者是经由“一击即结束”的替身触及的（被解析为其主人的化鸦乌鸦）：这次攻击不进入血量池
     * （{@link #STAND_IN_EXCLUSION}），作为一贯的直接击杀落下，其后果与任何原模式攻击一样结算。只针对这一次攻击：在其击杀之内开始
     * 的出手各自另行决定。返回这次攻击的结局。
     */
    public static AttackOutcome strike(Attack attack, boolean throughStandIn, Runnable kill) {
        if (!throughStandIn) {
            return Attacks.strike(attack, kill);
        }
        ServerPlayerEntity outer = STAND_IN.get();
        STAND_IN.set(attack.victim());
        try {
            return Attacks.strike(attack, () -> {
                // The landing is chosen by now. / 此时落地方式已经选定。
                restore(outer);
                kill.run();
            });
        } finally {
            restore(outer);
        }
    }

    private static void restore(@Nullable ServerPlayerEntity outer) {
        if (outer == null) {
            STAND_IN.remove();
        } else {
            STAND_IN.set(outer);
        }
    }

    /**
     * The blade mechanic's gate of a stab of {@code attacker} at {@code victim} with the blade of {@code profile}, from
     * the hand the mechanic reads ({@link BladeStance#bladeHand}). The mechanic governs a stab that would land on the
     * body-health pool ({@code Attacks.landsOnPool} with the profile's death reason) and does not reach its victim
     * through a stand-in; such a stab is taken when {@link #accepts} accepts it, else refused. Ask once per stab, after
     * the weapon's own target checks and before anything that a refused stab must not spend (a parry, a record, a use).
     * 刀刃机制对 {@code attacker} 用 {@code profile} 的刀、从机制读取的那只手（{@link BladeStance#bladeHand}）刺向 {@code victim}
     * 的一刺的关口。机制管辖会落在部位血量池上（以配置的死因询问 {@code Attacks.landsOnPool}）、且不经由替身触及受害者的刺击；
     * 这样的一刺在 {@link #accepts} 接受时被占用，否则被拒绝。每次刺击询问一次，位于武器自身的目标检查之后、任何不应被一次遭拒的
     * 刺击消耗的东西（格挡、记录、次数）之前。
     */
    public static StabGate gate(ServerPlayerEntity attacker, ServerPlayerEntity victim, BladeProfile profile,
                                boolean throughStandIn) {
        return gate(attacker, victim, profile, throughStandIn, BladeStance.bladeHand(attacker));
    }

    /**
     * {@link #gate(ServerPlayerEntity, ServerPlayerEntity, BladeProfile, boolean)} for a blade held in {@code hand}, for
     * a weapon whose own path knows the hand (the Kunai). / 针对握在 {@code hand} 中的刀的
     * {@link #gate(ServerPlayerEntity, ServerPlayerEntity, BladeProfile, boolean)}，供自身路径知道是哪只手的武器使用（苦无）。
     */
    public static StabGate gate(ServerPlayerEntity attacker, ServerPlayerEntity victim, BladeProfile profile,
                                boolean throughStandIn, Hand hand) {
        // A holder for whom the mechanic does not exist (health mode off for them: a classic round whose victim a
        // coverage rule alone puts on the pool) stabs as in classic mode; the stab still lands on the victim's pool.
        // 刀刃机制对其不存在的持有者（血量模式对其关闭：只有受害者被覆盖规则放上血量池的原模式对局）照原模式刺出；这一刺
        // 仍落在受害者的血量池上。
        if (throughStandIn || !Attacks.landsOnPool(victim, attacker, profile.deathReason())
                || !BodyPoolCoverage.healthModeFor(attacker)) {
            return StabGate.UNGOVERNED;
        }
        return accepts(attacker, profile, hand) ? StabGate.TAKEN : StabGate.REFUSED;
    }

    /**
     * Whether the blade mechanic refuses the stab ({@link #gate} is {@link StabGate#REFUSED}); a stab it governs and
     * accepts is taken by asking. / 刀刃机制是否拒绝这一刺（{@link #gate} 为 {@link StabGate#REFUSED}）；它管辖并接受的一刺
     * 在询问时即被占用。
     */
    public static boolean refusesStab(ServerPlayerEntity attacker, ServerPlayerEntity victim, BladeProfile profile,
                                      boolean throughStandIn) {
        return gate(attacker, victim, profile, throughStandIn) == StabGate.REFUSED;
    }

    /**
     * {@link #refusesStab(ServerPlayerEntity, ServerPlayerEntity, BladeProfile, boolean)} for a blade held in
     * {@code hand}. / 针对握在 {@code hand} 中的刀的 {@link #refusesStab(ServerPlayerEntity, ServerPlayerEntity, BladeProfile, boolean)}。
     */
    public static boolean refusesStab(ServerPlayerEntity attacker, ServerPlayerEntity victim, BladeProfile profile,
                                      boolean throughStandIn, Hand hand) {
        return gate(attacker, victim, profile, throughStandIn, hand) == StabGate.REFUSED;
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
     * Starts the stab of {@code attacker} at {@code victim} with the blade of {@code profile}, along the attacker's look
     * and rewound for the attacker's client; see {@link Stab}. / 开始构造 {@code attacker} 用 {@code profile} 的刀刺向
     * {@code victim} 的一刺，沿攻击者视线、按攻击者客户端回溯；见 {@link Stab}。
     */
    public static Stab stab(ServerPlayerEntity attacker, ServerPlayerEntity victim, BladeProfile profile) {
        return new Stab(attacker, victim, profile);
    }

    /**
     * One stab, built once and struck through {@link BladeStrike#strike(Attack, boolean, Runnable)}: the attack of
     * {@code attacker} on {@code victim} with the profile's death reason and the attacker's attack as its source; on the
     * pool, the profile's stab damage on the part the stab's ray strikes ({@code BodyHitboxes.resolve}, rewound for the
     * ray's shooter; a null shooter rewinds only the view delay, for a stab no real client aimed), through the armour over
     * it, from the ray's start, with the vanilla hurt shown only by a blow that lands; and what the weapon owes for it.
     * A blow that costs what a kill costs ends the attacker's stance before the weapon's own consequences are settled.
     * 一次刺击：只构造一次，经 {@link BladeStrike#strike(Attack, boolean, Runnable)} 出手。它是 {@code attacker} 对 {@code victim}
     * 的攻击，死因取配置的死因，来源为攻击者的攻击；在血量池上，对刺击射线击中的部位（{@code BodyHitboxes.resolve}，按射线的射手回溯；
     * 射手为 null 时只回溯视图滞后，用于并非由真实客户端瞄准的刺击）经其上护甲造成配置的刺击伤害，来源位置为射线起点，只有落下的
     * 一击才表现原版受击；以及武器为它欠下的东西。付出击杀代价的一击先结束攻击者的架势，再结算武器自己的后果。
     */
    public static final class Stab {
        private final ServerPlayerEntity attacker;
        private final ServerPlayerEntity victim;
        private final BladeProfile profile;
        private @Nullable ServerPlayerEntity shooter;
        private Vec3d start;
        private Vec3d direction;
        private boolean throughStandIn;
        private final List<Consumer<BodyHit.Builder>> owed = new ArrayList<>(2);

        private Stab(ServerPlayerEntity attacker, ServerPlayerEntity victim, BladeProfile profile) {
            this.attacker = attacker;
            this.victim = victim;
            this.profile = profile;
            this.shooter = attacker;
            this.start = attacker.getEyePos();
            this.direction = attacker.getRotationVec(1.0F);
        }

        /**
         * The stab's ray starts at {@code start} and runs along {@code direction} (the profile's reach long), rewound
         * for {@code shooter} (null: nobody aims it right now, the Magician's replay). / 刺击射线自 {@code start} 起沿
         * {@code direction} 延伸（长度为配置的距离），按 {@code shooter} 回溯（null：此刻无人瞄准，魔术师的回放）。
         */
        public Stab along(@Nullable ServerPlayerEntity shooter, Vec3d start, Vec3d direction) {
            this.shooter = shooter;
            this.start = start;
            this.direction = direction;
            return this;
        }

        /** See {@link BladeStrike#strike(Attack, boolean, Runnable)}. / 见 {@link BladeStrike#strike(Attack, boolean, Runnable)}。 */
        public Stab throughStandIn(boolean throughStandIn) {
            this.throughStandIn = throughStandIn;
            return this;
        }

        /** See {@code BodyHit.Builder.whenKillIsPaid}. / 见 {@code BodyHit.Builder.whenKillIsPaid}。 */
        public Stab whenKillIsPaid(Runnable cost) {
            owed.add(hit -> hit.whenKillIsPaid(cost));
            return this;
        }

        /** See {@code BodyHit.Builder.whenVictimDies}. / 见 {@code BodyHit.Builder.whenVictimDies}。 */
        public Stab whenVictimDies(Runnable consequence) {
            owed.add(hit -> hit.whenVictimDies(consequence));
            return this;
        }

        /** See {@code BodyHit.Builder.onOutcome}. / 见 {@code BodyHit.Builder.onOutcome}。 */
        public Stab onOutcome(Consumer<AttackOutcome> listener) {
            owed.add(hit -> hit.onOutcome(listener));
            return this;
        }

        /**
         * Builds the attack and strikes with it; {@code kill} is the weapon's own
         * {@code GameFunctions.killPlayer(victim, …, attacker, profile.deathReason())} with those same objects (a weapon
         * may do right before it what it always did right before its kill, the Swordfish's consumption).
         * 构造这次攻击并以它出手；{@code kill} 是武器自己的、使用这同一组对象的
         * {@code GameFunctions.killPlayer(victim, …, attacker, profile.deathReason())}（武器可在其前做它一贯在击杀之前所做的事，
         * 例如剑鱼的消耗）。
         */
        public AttackOutcome strike(Runnable kill) {
            ServerWorld world = victim.getServerWorld();
            boolean ownStab = shooter == attacker;
            Vec3d end = start.add(direction.multiply(profile.reach()));
            BodyPart part = BodyHitboxes.resolve(shooter, victim, start, end).part();
            BodyHit.Builder hit = BodyHit
                    .of(victim, world.getDamageSources().playerAttack(attacker), attacker, profile.deathReason())
                    .on(EnumSet.of(part), profile.stabDamage())
                    .from(start)
                    // Owner, 2026-11-30: a blow that costs a kill ends the stance; a wound and a voided blow do not.
                    // It is the stance's own kill, which leaves no stance price, only when the attacker aimed this
                    // stab now (a replay has no shooter).
                    // 所有者，2026-11-30：付出击杀代价的一击结束架势；伤势与被判无效的一击不会。只有攻击者此刻亲手瞄准的
                    // 这一刺才算架势自己的击杀，不留架势代价（回放没有射手）。
                    .onOutcome(outcome -> {
                        if (outcome.costsAKill()) {
                            BladeStance.endAfterAKill(attacker, profile, ownStab);
                        }
                    });
            for (Consumer<BodyHit.Builder> consequence : owed) {
                consequence.accept(hit);
            }
            return BladeStrike.strike(hit.build(), throughStandIn, kill);
        }
    }

    /** The plain click of one blade on one victim. / 某把刀对某名受害者的普通左键。 */
    private static final class PlainClickHit implements VanillaHit {
        private final ServerPlayerEntity attacker;
        private final ServerPlayerEntity victim;
        private final BladeProfile profile;
        private final float amount;
        /** Null until the click is settled ({@link #beforeLanding}). / 在左键被结算之前为 null（{@link #beforeLanding}）。 */
        private BladeProfile.PlainClick.@Nullable Landed landed;
        /** The caller has settled the click ({@link #landed}). / 调用方已结算这一下左键（{@link #landed}）。 */
        private boolean settled;
        /** What a kill costs has been paid for this click. / 这一下左键已付出击杀的代价。 */
        private boolean paid;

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

        /**
         * Owner 2026-12-02: a victim who bleeds out of the click costs the weapon what a kill costs, then (the stance of
         * that day is not this click's to end). Declared on the blow, so the bleed-out of its own wound pays it by
         * itself (owner ruling 5); at the click itself the cost is {@link #landed}'s, so the declared one pays only
         * later, and never after a kill's cost was paid (a repeat behind a vanilla shield that blocked the click).
         * 所有者 2026-12-02：受害者因这一下左键流血而死时，武器在那时付出一次击杀的代价（届时的架势不归这一下左键结束）。它声明在这一击上，
         * 因此其自身伤口的流血致死会自行支付（所有者裁决 5）；左键当时的代价归 {@link #landed}，所以声明的那份只在之后支付，且在已付出
         * 击杀代价之后（原版盾挡下左键后的重复一击）绝不再付。
         */
        @Override
        public void declare(BodyHit.Builder blow) {
            blow.whenKillIsPaid(() -> {
                if (settled && !paid && landed != null) {
                    paid = true;
                    landed.landed(true);
                }
            });
        }

        @Override
        public void beforeLanding() {
            landed = profile.beginPlainClick(attacker, victim);
        }

        /**
         * Owner, 2026-11-30: a click a shield absorbed (a vanilla shield's block included) costs what a lethal one costs
         * and ends the stance; a voided one and a wound cost nothing then.
         * 所有者，2026-11-30：被护盾吸收的左键（含原版盾的格挡）与致命的左键付出同样的代价并结束架势；被判无效的左键与伤势当时不付出
         * 任何代价。
         */
        @Override
        public void landed(AttackOutcome outcome) {
            if (landed == null) {
                return;
            }
            boolean costsAKill = outcome.costsAKill();
            if (costsAKill) {
                paid = true;
            }
            landed.landed(costsAKill);
            if (costsAKill) {
                BladeStance.endAfterAKill(attacker, profile, true);
            }
            settled = true;
        }
    }
}
