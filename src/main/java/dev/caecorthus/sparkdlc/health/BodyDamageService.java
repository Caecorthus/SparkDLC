package dev.caecorthus.sparkdlc.health;

import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.DamageUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * What deals damage to the body-health pool and kills on it. Server only.
 *
 * <p>Vanilla damage: Wathe cancels {@code PlayerEntity.applyDamage} for a player of a running round, so vanilla
 * health never moves there. With {@link HealthModeComponent} on, {@code mixin.health.PlayerEntityBodyDamageMixin}
 * hands that same amount to {@link #onVanillaDamage} first, which turns it into body damage
 * ({@link BodyDamageRules#fromVanilla}, ×10) on the parts the source names ({@link #targetsOf}). Everything that
 * already vetoes or shapes vanilla damage before {@code applyDamage} still does (invulnerability and the hurt
 * cooldown, the damage game rules, a blocking shield, the {@code ALLOW_DAMAGE} listeners and the cancels on
 * {@code damage()}); absorption is not applied, and neither is vanilla's own Resistance
 * step: the effect reaches the pool as a registered immunity that scales every hit by vanilla's factor (registered
 * last in {@code SparkDLC#registerBodyHitRules}, owner revision 2026-12-01). A difficulty-scaled source
 * (explosions, mobs) is already 0 in Wathe's PEACEFUL round. A feature whose weapon hits by a vanilla attack says
 * through a {@link VanillaHitRule} what that hit is worth and why its victim dies; this class names no weapon.</p>
 *
 * <p>Armour is per part ({@link #damageThroughArmor}). A part is protected only by the piece worn in the equipment
 * slot that covers it ({@link BodyArmorSlot}: head; chest for chest, abdomen and both arms; legs; feet for both
 * feet), by the vanilla armour and armour toughness that stack's own attribute
 * modifiers give in that slot ({@link BodyArmor#of}; owner 2026-12-01: any worn piece counts, vanilla armour too, and
 * a piece that gives neither protects nothing). The piece's base values, scaled by its durability left and its slot's
 * coefficients, go through vanilla's armour formula on the vanilla amount of the hit
 * ({@link BodyDamageRules#passThrough}), and each target part's share of the body damage is multiplied by its own
 * factor. A source in {@code BYPASSES_ARMOR} (fall,
 * drowning, burning, magic, …) ignores armour and wears nothing, as in vanilla. A piece that reduced a share loses
 * one durability per vanilla damage point that landed on what it covers ({@link BodyDamageRules#armorWear}), by
 * vanilla's {@code ItemStack.damage}, so it breaks like any armour; the reduction of a hit is from the durability
 * before that hit's wear, and the wear comes before the kill. Vanilla never reduces or wears for the same hit: the
 * hook cancels {@code applyDamage}, and with it vanilla's {@code applyArmorToDamage} and {@code damageArmor}, for
 * every player the pool covers; the one vanilla wear left ahead of that, {@code damageHelmet} in {@code damage()}, is
 * kept off any piece the pool counts as armour ({@link #keepsVanillaWearOff},
 * {@code mixin.health.LivingEntityBodyArmorWearMixin}). Vanilla's own quarter off a helmeted head for an anvil or a falling block (also in {@code damage()}, for any head
 * item) still comes first, as it always did.</p>
 *
 * <p>Protection enchantments (owner 2026-12-01) come after the armour, as vanilla's enchantment step in
 * {@code modifyAppliedDamage} does ({@link #enchantmentPassThrough}): vanilla's protection of everything worn, boots
 * included, one factor for the whole body that shrinks the body points of an armoured hit, Projectile, Blast and Fire
 * Protection and Feather Falling for their own sources, a source in {@code BYPASSES_ARMOR} included. The armour
 * formula and the wear keep the vanilla amount. A hit that meets no armour by design
 * ({@link BodyHit.Builder#unarmored}, a condition) meets no enchantment either, nor does a source in
 * {@code BYPASSES_EFFECTS} or {@code BYPASSES_ENCHANTMENTS}.</p>
 *
 * <p>A hit with an amount of its own for each part ({@link #damageEachPartThroughArmor}) is what an area weapon
 * calls, once per victim, with everything about the hit in that one call; its armour is the same, on the sum of the
 * amounts, and its kill is the caller's own kill call.</p>
 *
 * <p>Before it lands, a hit is judged as a whole. {@link #land} is the one point through which every entry writes
 * the pool, and it asks first: a victim in spectator mode is not there to be hit; then every registered immunity,
 * and, for a hit a player answers for or a weapon dealt, every registered shield ({@link BodyHitRule},
 * {@link BodyHitDispatch}). A hit they void or absorb touches neither the pool nor the armour, and the entry says
 * what happened ({@link BodyHitOutcome}). This class names no protection: the features register theirs
 * ({@link #registerImmunity}, {@link #registerShield}) from {@code SparkDLC#registerBodyHitRules}, whose order is
 * the order they are asked in.</p>
 *
 * <p>Death: once a vital part is at zero the victim is killed by an ordinary, non-forced Wathe kill, so every
 * immunity, attribution rule and death-saver of a kill still answers; the shields, which have answered the hit
 * already, can tell from {@link BodyHitScope}. A kill that was taken back (afterwards the victim is still playing
 * and alive and the pool still lethal) rolls the pool back to what it was before that hit: a blow that was
 * cancelled did not happen, so a later scratch does not kill. The armour wear of the hit stays. Whatever turns a
 * death into a return restores the pool itself ({@code BodyHealthComponent.restoreAll}) and is not rolled back.</p>
 *
 * 对部位血量池造成伤害并据此击杀的逻辑。仅服务端。
 *
 * <p>原版伤害：Wathe 会对对局中的玩家取消 {@code PlayerEntity.applyDamage}，因此原版血量在局中从不变化。
 * {@link HealthModeComponent} 开启时，{@code mixin.health.PlayerEntityBodyDamageMixin} 先把同一个伤害量交给
 * {@link #onVanillaDamage}，由它折算为部位伤害（{@link BodyDamageRules#fromVanilla}，×10），落在伤害来源指明的部位上
 * （{@link #targetsOf}）。凡是在 {@code applyDamage} 之前就否决或改变原版伤害的逻辑依然有效（无敌与受击冷却、伤害类游戏
 * 规则、举起的盾牌、{@code ALLOW_DAMAGE} 监听器以及对 {@code damage()} 的取消）；伤害吸收不参与计算，原版自身的
 * 抗性提升步骤也不参与：该效果以一项已注册的免疫作用于血量池，按原版系数缩放每一击（在
 * {@code SparkDLC#registerBodyHitRules} 中最后注册，所有者修订 2026-12-01）。
 * 随难度缩放的来源（爆炸、怪物）在 Wathe 的和平难度对局中本来就是 0。武器以原版攻击命中的功能通过 {@link VanillaHitRule}
 * 说明这次受击折合多少伤害、受害者因何而死；本类不涉及任何武器。</p>
 *
 * <p>护甲按部位计算（{@link #damageThroughArmor}）。一个部位只受覆盖它的装备槽里那一件穿戴物保护（{@link BodyArmorSlot}：
 * 头部；胸部槽覆盖胸、腹与双臂；腿部；脚部槽覆盖双脚），数值取该物品堆自身属性修饰符在这个槽位给出的原版
 * 护甲与护甲韧性（{@link BodyArmor#of}；所有者 2026-12-01：任何穿戴物都算，包括原版护甲；两者皆无的穿戴物不提供防护）。穿戴物的基础值按剩余耐久与槽位系数
 * 缩放后，连同这次受击的原版伤害量代入原版护甲公式（{@link BodyDamageRules#passThrough}），每个目标部位分到的部位伤害再乘以各自
 * 的系数。属于 {@code BYPASSES_ARMOR} 的来源（摔落、溺水、着火、魔法等）无视护甲，也不损耗耐久，与原版一致。减免过份额的穿戴物，
 * 每有一点原版伤害落在其覆盖的部位上就损耗一点耐久（{@link BodyDamageRules#armorWear}），经由原版 {@code ItemStack.damage}，
 * 因此会像普通护甲一样损坏；一次受击的减免按这次损耗之前的耐久计算，损耗先于击杀。原版不会对同一击再减免或损耗一次：对血量池
 * 覆盖的每名玩家，钩子取消了 {@code applyDamage}，连同其中原版的 {@code applyArmorToDamage} 与 {@code damageArmor}；在此之前唯一
 * 剩下的原版损耗，即 {@code damage()} 中的 {@code damageHelmet}，不作用于血量池视为护甲的任何穿戴物（{@link #keepsVanillaWearOff}，
 * {@code mixin.health.LivingEntityBodyArmorWearMixin}）。原版对戴着头部物品时铁砧或下落方块伤害先减去四分之一（同在
 * {@code damage()} 中，任何头部物品都会触发）仍一如既往地先行生效。</p>
 *
 * <p>保护类附魔（所有者 2026-12-01）在护甲之后生效，与原版 {@code modifyAppliedDamage} 中的附魔步骤一致
 * （{@link #enchantmentPassThrough}）：按原版统计全身穿戴（包括靴子）的保护值，以一个作用于全身的系数缩小带护甲受击的部位伤害
 * 点数；弹射物保护、爆炸保护、火焰保护与摔落缓冲只对各自的来源生效，属于 {@code BYPASSES_ARMOR} 的来源同样适用。护甲公式与
 * 损耗看到的仍是原版数值。按设计不经过护甲的受击（{@link BodyHit.Builder#unarmored}、伤病状态）同样不经过附魔，属于
 * {@code BYPASSES_EFFECTS} 或 {@code BYPASSES_ENCHANTMENTS} 的来源也不经过。</p>
 *
 * <p>为每个部位各给一个数值的受击（{@link #damageEachPartThroughArmor}）供范围武器调用：每名受害者一次，这一击的全部信息都在
 * 这一次调用里；护甲规则相同，按各数值之和计算，击杀则是调用方自己的击杀调用。</p>
 *
 * <p>受击在落下之前先作为整体接受评判。{@link #land} 是所有入口写入血量池的唯一途径，它会先行询问：处于旁观模式的受害者并不
 * 在场；然后是所有已注册的免疫，以及——对于有玩家负责或由武器造成的受击——所有已注册的护盾（{@link BodyHitRule}、
 * {@link BodyHitDispatch}）。被它们判为无效或吸收的受击既不触碰血量池也不触碰护甲，入口会说明发生了什么
 * （{@link BodyHitOutcome}）。本类不涉及任何保护：各功能在 {@code SparkDLC#registerBodyHitRules} 中注册自己的规则
 * （{@link #registerImmunity}、{@link #registerShield}），那里的书写顺序就是询问顺序。</p>
 *
 * <p>死亡：要害部位归零后，受害者以一次普通的、非强制的 Wathe 击杀死亡，因此击杀的所有免疫、归因规则与救死机制照常生效；
 * 已经就这一击作过答的护盾可以从 {@link BodyHitScope} 得知这一点。被取消的击杀（之后受害者仍在局中存活且血量池仍为致死状态）
 * 会让血量池回滚到这一击之前的状态：被取消的一击等于没有发生，因此之后的轻微伤害不会致死。这一击造成的护甲损耗保留。凡是把
 * 死亡变为“归来”的机制都会自行恢复血量池（{@code BodyHealthComponent.restoreAll}），不会被回滚。</p>
 */
public final class BodyDamageService {
    private static final Set<BodyPart> EVERY_PART = Collections.unmodifiableSet(EnumSet.allOf(BodyPart.class));
    private static final Set<BodyPart> LEGS_AND_FEET = Collections.unmodifiableSet(EnumSet.of(
            BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG, BodyPart.LEFT_FOOT, BodyPart.RIGHT_FOOT));
    private static final Set<BodyPart> HEAD = Collections.unmodifiableSet(EnumSet.of(BodyPart.HEAD));

    /** How far past a striker's eyes or a projectile the part ray runs. / 部位射线越过攻击者眼睛或投射物的长度。 */
    private static final double STRIKE_RAY_LENGTH = 16.0;
    private static final double MOVING_SPEED_SQUARED = 1.0E-6;
    private static final BodyArmorSlot[] ARMOR_SLOTS = BodyArmorSlot.values();
    private static final BodyPart[] PARTS = BodyPart.values();
    private static final int PART_COUNT = PARTS.length;
    private static final List<VanillaHitRule> VANILLA_HIT_RULES = new CopyOnWriteArrayList<>();
    private static final List<BodyHitRule> IMMUNITIES = new CopyOnWriteArrayList<>();
    private static final List<BodyHitRule> SHIELDS = new CopyOnWriteArrayList<>();
    private static final List<BodyHitRepeat> REPEATS = new CopyOnWriteArrayList<>();
    private static final List<BodyHitPierceFloor> PIERCE_FLOORS = new CopyOnWriteArrayList<>();
    private static final List<BodyWoundListener> WOUND_LISTENERS = new CopyOnWriteArrayList<>();
    /** True while a repeated hit lands, so the repeat is never repeated. / 重复的一击落下期间为真，使其不再被重复。 */
    private static final ThreadLocal<Boolean> REPEATING = ThreadLocal.withInitial(() -> false);
    /** The open frames of {@link #runWithDeferredKills}, innermost first. / {@link #runWithDeferredKills} 已打开的帧，最内层在前。 */
    private static final ThreadLocal<ArrayDeque<List<DeferredKill>>> DEFERRED_KILLS =
            ThreadLocal.withInitial(ArrayDeque::new);

    /**
     * Passed as the {@code kill} of a hit whose kill is made later by code the caller does not own (a foreign kill
     * loop that is handed the victims): nothing runs now, the outcome of a lethal hit is {@link BodyHitOutcome#LETHAL}
     * ("yours to kill"), and the hit stays open until the enclosing {@link #runWithDeferredKills} ends, which is
     * when it is rolled back if that later kill was taken back. Compared by identity.
     * 作为受击的 {@code kill} 传入，表示其击杀将由调用方并不拥有的代码稍后发起（接收受害者名单的外部击杀循环）：此刻不执行任何
     * 东西，致死受击的结果为 {@link BodyHitOutcome#LETHAL}（“交给你来击杀”），这一击保持未结状态直到外层的
     * {@link #runWithDeferredKills} 结束——那时若稍后的击杀已被取消，才进行回滚。按对象身份比较。
     */
    public static final Runnable KILL_LATER = () -> {
    };
    /** No armour anywhere; never written. / 全身无护甲；从不写入。 */
    private static final float[] UNARMORED = unarmored();

    private BodyDamageService() {
    }

    /**
     * Adds a rule that says what a vanilla hit is worth and why its victim dies ({@link VanillaHitRule}). Called at
     * start-up by the feature that owns the weapon; rules are asked in registration order and the first answer wins.
     * 添加一条规则，说明一次原版受击折合多少伤害、受害者因何而死（{@link VanillaHitRule}）。由拥有该武器的功能在启动时调用；
     * 规则按注册顺序询问，第一个作答者生效。
     */
    public static void registerVanillaHitRule(VanillaHitRule rule) {
        VANILLA_HIT_RULES.add(rule);
    }

    /**
     * Adds an immunity ({@link BodyHitRule}): asked about every hit, before any shield, in registration order; the
     * first that voids a hit ends it and nothing is spent on it. Called at start-up, from
     * {@code SparkDLC#registerBodyHitRules}, by the feature that owns the immunity.
     * 添加一项免疫（{@link BodyHitRule}）：每次受击都会询问，先于任何护盾，按注册顺序进行；第一个判其无效者即结束这一击，且不会
     * 为它消耗任何东西。由拥有该免疫的功能在启动时经 {@code SparkDLC#registerBodyHitRules} 调用。
     */
    public static void registerImmunity(BodyHitRule rule) {
        IMMUNITIES.add(Objects.requireNonNull(rule, "rule"));
    }

    /**
     * Adds a shield ({@link BodyHitRule}): asked, after every immunity and in registration order, about every hit
     * that is {@linkplain BodyHit#offeredToShields() offered to shields}; the first that takes the hit ends it.
     * Registration order is therefore the order in which a victim's protections are spent. Called at start-up, from
     * {@code SparkDLC#registerBodyHitRules}, by the feature that owns the shield.
     * 添加一个护盾（{@link BodyHitRule}）：在所有免疫之后、按注册顺序，就每一次{@linkplain BodyHit#offeredToShields() 交给护盾}
     * 的受击被询问；第一个接下这一击者即结束它。因此注册顺序就是受害者各项保护被消耗的顺序。由拥有该护盾的功能在启动时经
     * {@code SparkDLC#registerBodyHitRules} 调用。
     */
    public static void registerShield(BodyHitRule rule) {
        SHIELDS.add(Objects.requireNonNull(rule, "rule"));
    }

    /**
     * Adds a repeat ({@link BodyHitRepeat}): asked about a hit a shield has just taken whole; a yes lands the same
     * hit once more at once ({@link #land(BodyHit, Runnable)}, step 3). Called at start-up, from
     * {@code SparkDLC#registerBodyHitRules}, by the feature that owns it.
     * 添加一条重复规则（{@link BodyHitRepeat}）：就刚被护盾整个接下的受击询问；答“是”时同一击立刻再落一次
     * （{@link #land(BodyHit, Runnable)} 第 3 步）。由拥有它的功能在启动时经 {@code SparkDLC#registerBodyHitRules} 调用。
     */
    public static void registerRepeat(BodyHitRepeat rule) {
        REPEATS.add(Objects.requireNonNull(rule, "rule"));
    }

    /**
     * Adds a pierce floor ({@link BodyHitPierceFloor}): asked once about every hit the rules are asked about; the
     * hit's pierce budget at the shield stage is the largest of its own {@link BodyHit#pierce()} and every floor. The
     * order does not matter. Called at start-up, from {@code SparkDLC#registerBodyHitRules}, by the feature that owns
     * it.
     * 添加一条穿透下限（{@link BodyHitPierceFloor}）：凡询问规则的受击都会就它询问一次；护盾阶段这一击的穿透额度取其自身的
     * {@link BodyHit#pierce()} 与所有下限中的最大值。顺序无关紧要。由拥有它的功能在启动时经 {@code SparkDLC#registerBodyHitRules}
     * 调用。
     */
    public static void registerPierceFloor(BodyHitPierceFloor rule) {
        PIERCE_FLOORS.add(Objects.requireNonNull(rule, "rule"));
    }

    /** The hit's own pierce, raised to the largest floor. / 这一击自身的穿透，提升到最大的下限。 */
    private static int pierceOf(BodyHit hit) {
        int pierce = hit.pierce();
        for (BodyHitPierceFloor rule : PIERCE_FLOORS) {
            pierce = Math.max(pierce, rule.floor(hit));
        }
        return pierce;
    }

    /**
     * Adds a wound listener ({@link BodyWoundListener}): told, in registration order, what each hit that landed
     * left its victim lacking once the hit has settled ({@link #land(BodyHit, Runnable)}, step 8). Called at start-up
     * by the feature that reads wounds; this class names none.
     * 添加一个伤口监听器（{@link BodyWoundListener}）：每次落下的受击结算完毕后（{@link #land(BodyHit, Runnable)} 第 8 步），按
     * 注册顺序告知它这一击让受害者缺少了多少血量。由读取伤口的功能在启动时调用；本类不点名任何功能。
     */
    public static void registerWoundListener(BodyWoundListener listener) {
        WOUND_LISTENERS.add(Objects.requireNonNull(listener, "listener"));
    }

    /**
     * What the registered rules say about this vanilla hit on {@code victim}, or null when none covers it. Not gated
     * ({@link #applies}). / 已注册的规则对 {@code victim} 所受这次原版受击的说明；没有规则涉及它时为 null。不做开关判断
     * （{@link #applies}）。
     */
    public static @Nullable VanillaHit vanillaHitOf(ServerPlayerEntity victim, DamageSource source) {
        for (VanillaHitRule rule : VANILLA_HIT_RULES) {
            VanillaHit hit = rule.hitOf(victim, source);
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    /**
     * The vanilla damage a player's attack passes to {@code target.damage}: the amount a {@link VanillaHitRule}
     * gives the hit while the pool applies to the target, otherwise {@code amount} unchanged. Asked by
     * {@code mixin.health.PlayerEntityVanillaHitAmountMixin} where the attack is made, ahead of the hurt cooldown,
     * so that vanilla's invulnerability frames and everything else that reads the amount see the rule's value.
     * 玩家攻击传给 {@code target.damage} 的原版伤害量：血量池适用于目标时取 {@link VanillaHitRule} 给出的数值，否则原样返回
     * {@code amount}。由 {@code mixin.health.PlayerEntityVanillaHitAmountMixin} 在发起攻击处询问，早于受击冷却，因此原版无敌帧
     * 以及其余读取该数值的逻辑看到的都是规则给出的值。
     */
    public static float vanillaHitAmount(Entity target, DamageSource source, float amount) {
        if (target instanceof ServerPlayerEntity victim && applies(victim)) {
            VanillaHit hit = vanillaHitOf(victim, source);
            if (hit != null) {
                return hit.amount();
            }
        }
        return amount;
    }

    /**
     * Whether damage to {@code victim} goes to the body-health pool: health mode is on and Wathe counts the player
     * as playing and alive, which is exactly when Wathe discards the vanilla health loss. This is the gate every
     * caller asks before it lands a hit, so a player outside a round, or a dead one, never takes body damage. It
     * does not look at the game mode: a player who is alive to Wathe but in spectator mode (a feigned death, a
     * spectre, a swallowed player) is covered, and the landing point itself turns a hit on such a player into
     * nothing ({@link #land}).
     * 对 {@code victim} 的伤害是否计入部位血量池：血量模式已开启，且 Wathe 认定该玩家在局中存活——这正是 Wathe 丢弃原版
     * 扣血的条件。所有调用方在让受击落下之前都会询问这个开关，因此对局之外或已死亡的玩家绝不会受到部位伤害。它不查看游戏模式：
     * 在 Wathe 看来存活却处于旁观模式的玩家（假死、幽灵形态、被吞噬者）仍被覆盖，落点自身会让针对这类玩家的受击化为乌有
     * （{@link #land}）。
     */
    public static boolean applies(ServerPlayerEntity victim) {
        return HealthModeComponent.isEnabled(victim.getWorld()) && GameFunctions.isPlayerPlayingAndAlive(victim);
    }

    /**
     * The vanilla damage {@code amount} that reached {@code applyDamage} of {@code victim}, as body damage. Returns
     * whether the pool took it over ({@link #applies}), whatever the amount and whatever became of the hit; false
     * leaves vanilla to itself. A hit a {@link VanillaHitRule} covers is worth at most the rule's amount (what is
     * left of it after the hurt cooldown arrives here smaller, never larger) and kills with the rule's death reason;
     * any other hit kills with {@code wathe:vanilla_death} and has no weapon identity, so with no attacking player
     * either it is environment damage, about which no shield is asked. The hit's origin is the source's position.
     * A voided or absorbed hit leaves the pool whole, but vanilla has already decided to show the hurt and to knock
     * the victim back; that is not taken back here.
     * 把到达 {@code victim} 的 {@code applyDamage} 的原版伤害 {@code amount} 折算为部位伤害。返回血量池是否接管了这次伤害
     * （{@link #applies}），与伤害量及这一击的结局无关；返回 false 时原版流程保持原样。{@link VanillaHitRule} 涉及的受击至多按
     * 规则给出的数值计算（经过受击冷却后到达这里的只会更小，不会更大），并以规则的死因击杀；其余受击以
     * {@code wathe:vanilla_death} 击杀且没有武器身份，若同时没有发起攻击的玩家，它就是环境伤害，不会就它询问任何护盾。这一击的
     * 来源位置取伤害来源的位置。无效或被吸收的受击不会动血量池，但原版此时已经决定播放受击表现并击退受害者；这里不会撤回。
     */
    public static boolean onVanillaDamage(ServerPlayerEntity victim, DamageSource source, float amount) {
        if (!applies(victim)) {
            return false;
        }
        VanillaHit hit = vanillaHitOf(victim, source);
        float landing = hit == null ? amount : Math.min(amount, hit.amount());
        if (BodyDamageRules.fromVanilla(landing) > 0 && !victim.isInvulnerableTo(source)) {
            BodyHit blow = vanillaBlow(victim, source, landing, hit).build();
            if (hit == null) {
                land(blow);
            } else {
                hit.beforeLanding();
                hit.landed(land(blow));
            }
        }
        return true;
    }

    /**
     * Lands {@code hit} with Wathe's ordinary kill:
     * {@code GameFunctions.killPlayer(victim, true, hit.killer(), hit.deathReason())}. See
     * {@link #land(BodyHit, Runnable)}.
     * 以 Wathe 的普通击杀让 {@code hit} 落下：{@code GameFunctions.killPlayer(victim, true, hit.killer(), hit.deathReason())}。
     * 见 {@link #land(BodyHit, Runnable)}。
     */
    public static BodyHitOutcome land(BodyHit hit) {
        return land(hit, () -> GameFunctions.killPlayer(hit.victim(), true, hit.killer(), hit.deathReason()));
    }

    /**
     * The landing point: the one place where a hit is judged and written to the pool. Every entry of this class
     * ends here; a weapon that needs more than the older entries offer (an origin, piercing, a hit that ignores
     * shields) builds its {@link BodyHit} and calls this. Not gated on {@link #applies}: the caller asks that first.
     * In order:
     * <ol>
     *     <li>A hit that carries no damage is {@link BodyHitOutcome#VOIDED}.</li>
     *     <li>The generic gate: a victim in spectator mode is not there to be hit, {@code VOIDED}, and no rule is
     *     asked. This is what {@link #applies} lets through (a player alive to Wathe but spectating); a dead player
     *     is a spectator too. The one exception is a source vanilla lets hurt a spectator
     *     ({@code BYPASSES_INVULNERABILITY}: the void, {@code /kill}), which lands as before.</li>
     *     <li>The rules ({@link BodyHitDispatch}): immunities, then shields if the hit is offered to them. A voided
     *     hit is {@code VOIDED}, an absorbed one {@link BodyHitOutcome#ABSORBED}; neither touches the pool, the
     *     armour or the kill, and {@link BodyHit.Builder#onLanding} does not run. A hit a shield took whole lands
     *     once more, every step again, when a {@link BodyHitRepeat} says so (never the repeat itself); the outcome is then
     *     the repeat's if its kill ran, otherwise still {@code ABSORBED}.</li>
     *     <li>Factors a rule gave ({@link BodyHitAnswer#scaled}) multiply the amount on each part
     *     ({@link BodyHit#amount(BodyPart)}); the hit then is a hit of those amounts, each on its own part, and the
     *     armour formula and the wear see the reduced amounts. A shared hit ({@link BodyHit.Builder#on},
     *     {@link BodyHit.Builder#unarmored}) whose factor is the same on every part (vanilla Resistance) stays shared
     *     instead: its whole amount is multiplied, turned into body points once and shared as before, so a small hit
     *     spread over several parts is not rounded up to a point per part. Scaled down to nothing, it is
     *     {@code VOIDED}.</li>
     *     <li>The pool is remembered, the vanilla hurt shows ({@link BodyHit.Builder#showingHurt}) and
     *     {@code onLanding} runs, the hit is written through the armour and the pieces wear. A pool that is not
     *     lethal afterwards: {@link BodyHitOutcome#WOUNDED}.</li>
     *     <li>A lethal pool: {@code kill} runs, inside {@link BodyHitScope} if the shields were asked about the hit.
     *     It is the caller's own kill call for this victim, expected to be
     *     {@code GameFunctions.killPlayer(victim, …, hit.killer(), hit.deathReason())} with these same objects.</li>
     *     <li>The rollback: if after {@code kill} the victim is still playing and alive and the pool is still lethal,
     *     the kill was taken back, and the pool is restored to what was remembered in step 5, with every vital part
     *     at least 1 so that a pool which was lethal before the hit cannot stay so
     *     ({@link BodyDamageRules#rolledBack}): {@link BodyHitOutcome#KILL_TAKEN_BACK}. The armour wear stays.
     *     Otherwise {@link BodyHitOutcome#LETHAL}: the victim died, or is outside any round, or something restored
     *     the pool itself while the kill ran ("died and came back"), which this never undoes.</li>
     *     <li>The wound: what each part lost to the hit and still lacks once it has settled (the pool before the
     *     hit minus the pool now, never below 0; nothing for a victim who died, whose pool is restored, or for a
     *     kill that was taken back) is told to every {@link BodyWoundListener}, when any part lacks something.</li>
     * </ol>
     * With {@link #KILL_LATER} as {@code kill}, steps 6 to 8 wait for the end of {@link #runWithDeferredKills}.
     * The damage of a condition ({@link BodyHit#condition()}) skips step 3 (no rule is asked, see
     * {@link BodyHit.Builder#asCondition}) and step 8, and is written contained ({@link BodyDamageRules#applyContained}).
     *
     * 落点：受击接受评判并写入血量池的唯一位置。本类的所有入口最终都到这里；需要原有入口所不提供的东西（来源位置、穿透、无视
     * 护盾的受击）的武器，自行构造 {@link BodyHit} 并调用它。不按 {@link #applies} 做开关判断：由调用方先行询问。依次为：
     * <ol>
     *     <li>不带伤害的受击为 {@link BodyHitOutcome#VOIDED}。</li>
     *     <li>通用关卡：处于旁观模式的受害者并不在场，结果为 {@code VOIDED}，且不询问任何规则。这正是 {@link #applies} 放行的
     *     那种情况（在 Wathe 看来存活却在旁观的玩家）；死亡的玩家同样是旁观者。唯一的例外是原版允许伤及旁观者的来源
     *     （{@code BYPASSES_INVULNERABILITY}：虚空、{@code /kill}），它们照旧落下。</li>
     *     <li>规则（{@link BodyHitDispatch}）：先是免疫，受击交给护盾时再是护盾。被判无效的受击为 {@code VOIDED}，被吸收的为
     *     {@link BodyHitOutcome#ABSORBED}；两者都不触碰血量池、护甲与击杀，{@link BodyHit.Builder#onLanding} 也不会执行。
     *     被护盾整个接下的受击，在某条 {@link BodyHitRepeat} 这样说时重新走一遍全部步骤、再落一次（重复的那一次本身不再重复）；此时若其
     *     击杀执行了，结局取它的结局，否则仍为 {@code ABSORBED}。</li>
     *     <li>规则给出的系数（{@link BodyHitAnswer#scaled}）乘到各部位的数值上（{@link BodyHit#amount(BodyPart)}）；此后这一击
     *     就是按这些数值、各落各部位的一击，护甲公式与损耗看到的都是削弱后的数值。分担式受击（{@link BodyHit.Builder#on}、
     *     {@link BodyHit.Builder#unarmored}）在每个部位上的系数都相同时（原版抗性提升）仍保持分担：其总量乘以系数、只换算一次部位
     *     点数，再照常分担，因此分摊到多个部位的小额受击不会被每个部位各进位到 1 点。被缩放到零时为 {@code VOIDED}。</li>
     *     <li>记下血量池，表现原版受击（{@link BodyHit.Builder#showingHurt}）并执行 {@code onLanding}，这一击经护甲写入，
     *     穿戴物损耗。之后血量池未致死：{@link BodyHitOutcome#WOUNDED}。</li>
     *     <li>血量池致死：执行 {@code kill}；若护盾曾就这一击被询问，则在 {@link BodyHitScope} 之内执行。它是调用方针对这名
     *     受害者自己的击杀调用，应当是使用这同一组对象的
     *     {@code GameFunctions.killPlayer(victim, …, hit.killer(), hit.deathReason())}。</li>
     *     <li>回滚：若 {@code kill} 之后受害者仍在局中存活且血量池仍为致死状态，说明击杀被取消，血量池恢复为第 5 步记下的
     *     状态，且每个要害部位至少为 1，使得在这一击之前就已致死的血量池不会继续如此（{@link BodyDamageRules#rolledBack}）：
     *     {@link BodyHitOutcome#KILL_TAKEN_BACK}。护甲损耗保留。否则为 {@link BodyHitOutcome#LETHAL}：受害者已死亡，或不在
     *     任何对局中，或在击杀执行期间有逻辑自行恢复了血量池（“死而复返”），这里绝不会撤销它。</li>
     *     <li>伤口：每个部位因这一击失去、且在其结算后仍然缺少的血量（这一击之前的血量池减去现在的血量池，不低于 0；受害者已死亡
     *     而血量池被恢复、或击杀被取消时为零）在有任何部位缺少血量时告知每个 {@link BodyWoundListener}。</li>
     * </ol>
     * 以 {@link #KILL_LATER} 作为 {@code kill} 时，第 6 至 8 步推迟到 {@link #runWithDeferredKills} 结束时进行。
     * 伤病状态造成的伤害（{@link BodyHit#condition()}）跳过第 3 步（不询问任何规则，见 {@link BodyHit.Builder#asCondition}）
     * 与第 8 步，并以受限方式写入（{@link BodyDamageRules#applyContained}）。
     */
    public static BodyHitOutcome land(BodyHit hit, Runnable kill) {
        ServerPlayerEntity victim = hit.victim();
        if (!hit.carriesDamage()
                || victim.isSpectator() && !hit.source().isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return BodyHitOutcome.VOIDED;
        }
        if (hit.condition()) {
            return landCondition(hit, kill);
        }
        BodyHitDispatch.Decision decision = BodyHitDispatch.decide(IMMUNITIES, SHIELDS, hit, pierceOf(hit));
        if (decision.verdict() == BodyHitDispatch.Verdict.VOIDED) {
            return BodyHitOutcome.VOIDED;
        }
        if (decision.verdict() == BodyHitDispatch.Verdict.ABSORBED) {
            // Only the shield stage can end a hit as ABSORBED once it has been asked: an immunity's block ends the
            // hit before the shields are asked. / 护盾阶段一经询问，只有它能以 ABSORBED 结束受击：免疫的挡下发生在询问护盾之前。
            return decision.shieldsAsked() ? landAgainIfRepeated(hit, kill) : BodyHitOutcome.ABSORBED;
        }
        BodyHealthComponent pool = BodyHealthComponent.KEY.get(victim);
        float[] factors = decision.factors();
        // A shared hit scaled alike on every part stays shared (step 4): one rounding for the whole hit.
        // 每个部位系数相同的分担式受击保持分担（第 4 步）：整击只取整一次。
        float sharedFactor = factors != null && hit.sharedTargets() != null ? uniformFactor(factors) : Float.NaN;
        float[] scaled = null;
        float sharedAmount = 0.0F;
        int sharedPoints = 0;
        if (!Float.isNaN(sharedFactor)) {
            sharedAmount = hit.amount() * sharedFactor;
            sharedPoints = BodyDamageRules.fromVanilla(sharedAmount, pool.totalMaxHealth());
            if (sharedPoints <= 0) {
                return BodyHitOutcome.VOIDED;
            }
        } else if (factors != null) {
            scaled = hit.amountsScaledBy(factors);
            if (!BodyHit.carriesDamage(scaled)) {
                return BodyHitOutcome.VOIDED;
            }
        }
        int[] before = pool.snapshot();
        hit.runOnLanding();
        boolean lethal;
        if (!Float.isNaN(sharedFactor)) {
            lethal = strikeShared(hit, pool, sharedPoints, sharedAmount);
        } else if (scaled != null) {
            lethal = strikeEachPart(hit, pool, scaled);
        } else if (hit.sharedTargets() != null) {
            lethal = strikeShared(hit, pool, hit.sharedPoints(), hit.amount());
        } else {
            lethal = strikeEachPart(hit, pool, hit.amountsScaledBy(null));
        }
        if (!lethal) {
            settled(hit, pool, before);
            return BodyHitOutcome.WOUNDED;
        }
        if (kill == KILL_LATER) {
            List<DeferredKill> frame = DEFERRED_KILLS.get().peek();
            if (frame != null) {
                if (decision.shieldsAsked()) {
                    BodyHitScope.open(hit);
                }
                frame.add(new DeferredKill(hit, pool, before, decision.shieldsAsked()));
                return BodyHitOutcome.LETHAL;
            }
        }
        if (decision.shieldsAsked()) {
            BodyHitScope.run(hit, kill);
        } else {
            kill.run();
        }
        BodyHitOutcome outcome = takeBack(victim, pool, before) ? BodyHitOutcome.KILL_TAKEN_BACK : BodyHitOutcome.LETHAL;
        settled(hit, pool, before);
        return outcome;
    }

    /**
     * Steps 5 to 7 of {@link #land(BodyHit, Runnable)} for the damage of a condition: no rule, contained, no wound.
     * {@link #KILL_LATER} is treated as a kill that did nothing (a condition is never part of a foreign kill loop).
     * {@link #land(BodyHit, Runnable)} 针对伤病状态伤害的第 5 至 7 步：不询问规则、受限写入、不报告伤口。{@link #KILL_LATER}
     * 视为什么都没做的击杀（伤病状态从不属于外部击杀循环）。
     */
    private static BodyHitOutcome landCondition(BodyHit hit, Runnable kill) {
        ServerPlayerEntity victim = hit.victim();
        BodyHealthComponent pool = BodyHealthComponent.KEY.get(victim);
        int[] before = pool.snapshot();
        hit.runOnLanding();
        if (!pool.damageContained(hit.conditionPoints())) {
            return BodyHitOutcome.WOUNDED;
        }
        kill.run();
        return takeBack(victim, pool, before) ? BodyHitOutcome.KILL_TAKEN_BACK : BodyHitOutcome.LETHAL;
    }

    /**
     * The damage of a condition on {@code victim}: {@code points} body points per part (indexed by
     * {@link BodyPart#ordinal()}), contained, asked of no rule ({@link BodyHit.Builder#asCondition}), with the
     * ordinary Wathe kill {@code GameFunctions.killPlayer(victim, true, killer, deathReason)} when the pool is lethal
     * afterwards, rolled back like any hit when that kill is taken back. {@code killer} is who is credited with such a
     * death (null: nobody). It shows vanilla's hurt ({@link BodyHit.Builder#showingHurt}; owner 2026-12-03: a broken
     * leg's strain sounds and looks like vanilla damage), with no camera direction, as vanilla's generic damage,
     * whenever it takes something from the pool: a tick on parts that are all at 0 already shows nothing. Not gated
     * ({@link #applies}).
     * {@code victim} 所受的伤病状态伤害：每个部位 {@code points} 中的部位伤害点数（以 {@link BodyPart#ordinal()} 为下标），受限
     * 写入，不询问任何规则（{@link BodyHit.Builder#asCondition}）；之后血量池若处于致死状态，则以普通的 Wathe 击杀
     * {@code GameFunctions.killPlayer(victim, true, killer, deathReason)} 击杀，击杀被取消时与任何受击一样回滚。{@code killer}
     * 是这种死亡记在谁名下（null：无人）。只要它从血量池中扣掉了东西，就表现原版受击（{@link BodyHit.Builder#showingHurt}；所有者
     * 2026-12-03：骨折的腿的劳损听起来、看起来都要像原版伤害），与原版的 generic 伤害一样不带镜头方向；落在全部已为 0 的部位上的一跳
     * 什么都不表现。不做开关判断（{@link #applies}）。
     */
    public static BodyHitOutcome damageByCondition(ServerPlayerEntity victim, int[] points,
                                                   @Nullable ServerPlayerEntity killer, Identifier deathReason) {
        BodyHit.Builder hit = BodyHit.of(victim, victim.getDamageSources().generic(), killer, deathReason)
                .asCondition(points);
        if (takesAnything(BodyHealthComponent.KEY.get(victim), points)) {
            hit.showingHurt();
        }
        return land(hit.build());
    }

    /**
     * Whether contained condition damage of {@code points} takes anything from {@code pool}: some part it names is
     * above 0. / 受限写入的 {@code points} 伤病状态伤害是否会从 {@code pool} 中扣掉任何东西：它指明的某个部位高于 0。
     */
    private static boolean takesAnything(BodyHealthComponent pool, int[] points) {
        for (int part = 0; part < PART_COUNT; part++) {
            if (points[part] > 0 && pool.health(PARTS[part]) > 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * The factor every part has in {@code factors}, or NaN when they differ. / {@code factors} 中所有部位共同的系数；
     * 各不相同时为 NaN。
     */
    private static float uniformFactor(float[] factors) {
        float first = factors[0];
        for (float factor : factors) {
            if (factor != first) {
                return Float.NaN;
            }
        }
        return first;
    }

    /**
     * Step 8 of {@link #land(BodyHit, Runnable)}: tells the wound listeners what the hit left lacking.
     * {@link #land(BodyHit, Runnable)} 第 8 步：告知伤口监听器这一击留下的缺损。
     */
    private static void settled(BodyHit hit, BodyHealthComponent pool, int[] before) {
        if (WOUND_LISTENERS.isEmpty()) {
            return;
        }
        int[] lost = null;
        for (int part = 0; part < PART_COUNT; part++) {
            int lacking = before[part] - pool.health(PARTS[part]);
            if (lacking > 0) {
                if (lost == null) {
                    lost = new int[PART_COUNT];
                }
                lost[part] = lacking;
            }
        }
        if (lost == null) {
            return;
        }
        for (BodyWoundListener listener : WOUND_LISTENERS) {
            listener.onWound(hit, lost.clone());
        }
    }

    /**
     * Runs {@code loop}, a stretch of code inside which somebody else kills the victims of hits landed with
     * {@link #KILL_LATER} (Wathe's own grenade loop, which is handed the players its blast left lethal). Until it
     * returns, each of those hits stays open: {@link BodyHitScope} keeps saying that the shields have answered it,
     * so the later kill does not ask them again, and the pool stays lethal. When {@code loop} is done every such hit
     * is closed and, if its victim is still playing and alive with the pool still lethal, rolled back exactly as in
     * {@link #land(BodyHit, Runnable)}. A hit landed with {@code KILL_LATER} outside any such call is settled at
     * once as if its kill had done nothing: rolled back, {@link BodyHitOutcome#KILL_TAKEN_BACK}.
     * 执行 {@code loop}——一段由他人击杀以 {@link #KILL_LATER} 落下的受击的受害者的代码（Wathe 自身的手雷循环，它拿到的是爆炸
     * 之后处于致死状态的玩家）。在它返回之前，这些受击都保持未结状态：{@link BodyHitScope} 持续表明护盾已就其作答，因此稍后的
     * 击杀不会再次询问护盾，血量池也保持致死。{@code loop} 结束后，每一次这样的受击都会被关闭；若其受害者仍在局中存活且血量池
     * 仍为致死状态，则与 {@link #land(BodyHit, Runnable)} 完全一样地回滚。不在任何此类调用之内、却以 {@code KILL_LATER} 落下
     * 的受击会立即结算，视同其击杀什么都没做：回滚，结果为 {@link BodyHitOutcome#KILL_TAKEN_BACK}。
     */
    public static void runWithDeferredKills(Runnable loop) {
        ArrayDeque<List<DeferredKill>> frames = DEFERRED_KILLS.get();
        List<DeferredKill> frame = new ArrayList<>();
        frames.push(frame);
        try {
            loop.run();
        } finally {
            frames.pop();
            for (DeferredKill deferred : frame) {
                if (deferred.shieldsAsked()) {
                    BodyHitScope.close(deferred.hit());
                }
                takeBack(deferred.hit().victim(), deferred.pool(), deferred.before());
                settled(deferred.hit(), deferred.pool(), deferred.before());
            }
        }
    }

    /**
     * A hit a shield has just taken whole: lands it once more when a {@link BodyHitRepeat} says so and this is not
     * already the repeat. The outcome is the repeat's when its kill ran (the attacker got through), otherwise
     * {@link BodyHitOutcome#ABSORBED}: a shield was spent on the attacker's blow either way, and the attacker pays for
     * that as for any absorbed hit, even when the repeat only wounds.
     * 刚被护盾整个接下的一击：当某条 {@link BodyHitRepeat} 这样说、且这一次本身不是重复时，让它再落一次。重复的那一次执行了
     * 击杀（攻击者打穿了）时结局取它的结局，否则为 {@link BodyHitOutcome#ABSORBED}：无论如何都有一层护盾为攻击者的这一击
     * 消耗了，攻击者为此付出的代价与任何被吸收的受击相同，即使重复的那一次只造成了伤势。
     */
    private static BodyHitOutcome landAgainIfRepeated(BodyHit hit, Runnable kill) {
        if (REPEATING.get() || !repeats(hit)) {
            return BodyHitOutcome.ABSORBED;
        }
        REPEATING.set(true);
        BodyHitOutcome again;
        try {
            again = land(hit, kill);
        } finally {
            REPEATING.set(false);
        }
        return again.killRan() ? again : BodyHitOutcome.ABSORBED;
    }

    private static boolean repeats(BodyHit hit) {
        for (BodyHitRepeat rule : REPEATS) {
            if (rule.repeats(hit)) {
                return true;
            }
        }
        return false;
    }

    /**
     * A vanilla hit on {@code victim} that vanilla's own raised shield has just stopped (the Democracy Shield's
     * {@code BLOCK} use action, before {@code applyDamage} is ever reached), as a hit the shield took whole: when a
     * {@link BodyHitRepeat} says so, the same blow lands once more through {@link #land(BodyHit)}, where the shield,
     * if it still stands, is asked again like every other. Returns what became of it, {@link BodyHitOutcome#ABSORBED}
     * when nothing repeats it. Not gated: the caller asks {@link #applies} first. {@code amount} is what vanilla was
     * dealing; a hit a {@link VanillaHitRule} covers is worth at most the rule's amount. A repeat that lands shows
     * the hurt the block did not show, the hurt packet and the camera tilt, but no hurt sound: vanilla's
     * {@code damage} already played that to everybody around for the blocked hit
     * ({@link BodyHit.Builder#showingHurtHeardAlready}).
     * {@code victim} 所受、刚被原版自身举起的盾挡下的一次原版受击（民主盾牌的 {@code BLOCK} 使用动作，在到达
     * {@code applyDamage} 之前），作为一次被盾整个接下的受击：当某条 {@link BodyHitRepeat} 这样说时，同一击经
     * {@link #land(BodyHit)} 再落一次，盾若仍在，就和其他护盾一样被再次询问。返回它的结局；没有规则重复它时为
     * {@link BodyHitOutcome#ABSORBED}。不做开关判断：调用方先询问 {@link #applies}。{@code amount} 是原版本要造成的伤害；
     * {@link VanillaHitRule} 涉及的受击至多按规则给出的数值计算。落下的重复一击补上格挡没有表现的受击，即受击数据包与镜头倾斜，
     * 但不播受击音：原版的 {@code damage} 已经为被挡下的那一击向周围每个人播放过了
     * （{@link BodyHit.Builder#showingHurtHeardAlready}）。
     */
    public static BodyHitOutcome landAfterVanillaBlock(ServerPlayerEntity victim, DamageSource source, float amount) {
        VanillaHit named = vanillaHitOf(victim, source);
        float landing = named == null ? amount : Math.min(amount, named.amount());
        if (BodyDamageRules.fromVanilla(landing) <= 0 || victim.isInvulnerableTo(source)) {
            return BodyHitOutcome.ABSORBED;
        }
        BodyHit hit = vanillaBlow(victim, source, landing, named).showingHurtHeardAlready().build();
        if (REPEATING.get() || !hit.offeredToShields() || !repeats(hit)) {
            return BodyHitOutcome.ABSORBED;
        }
        REPEATING.set(true);
        BodyHitOutcome again;
        try {
            again = land(hit);
        } finally {
            REPEATING.set(false);
        }
        return again.killRan() ? again : BodyHitOutcome.ABSORBED;
    }

    /**
     * The hit a vanilla blow of {@code landing} makes ({@link #onVanillaDamage}): its attacking player as killer, the
     * parts the source strikes, the source's position as origin; the rule's death reason, or
     * {@code wathe:vanilla_death} and no weapon identity when no rule covers it. It shows no hurt of its own: vanilla's
     * {@code damage} shows it.
     * 一次 {@code landing} 的原版打击构成的受击（{@link #onVanillaDamage}）：发起攻击的玩家为凶手，来源击中的部位，来源位置
     * 为来源点；死因取规则的死因，没有规则涉及时为 {@code wathe:vanilla_death} 且不带武器身份。它自身不表现受击：由原版的
     * {@code damage} 表现。
     */
    private static BodyHit.Builder vanillaBlow(ServerPlayerEntity victim, DamageSource source, float landing,
                                               @Nullable VanillaHit named) {
        ServerPlayerEntity killer = source.getAttacker() instanceof ServerPlayerEntity attacker
                && attacker != victim ? attacker : null;
        Identifier deathReason = named == null ? GameConstants.DeathReasons.VANILLA_DEATH : named.deathReason();
        BodyHit.Builder blow = BodyHit.of(victim, source, killer, deathReason)
                .on(targetsOf(victim, source), landing)
                .from(source.getPosition());
        return named == null ? blow.withoutWeapon() : blow;
    }

    /** A lethal hit whose kill somebody else makes later. / 击杀由他人稍后发起的一次致死受击。 */
    private record DeferredKill(BodyHit hit, BodyHealthComponent pool, int[] before, boolean shieldsAsked) {
    }

    /**
     * The rollback of a hit whose kill was taken back ({@link #land(BodyHit, Runnable)}, step 7); returns whether it
     * acted. / 击杀被取消的受击的回滚（{@link #land(BodyHit, Runnable)} 第 7 步）；返回是否执行了回滚。
     */
    private static boolean takeBack(ServerPlayerEntity victim, BodyHealthComponent pool, int[] before) {
        if (!GameFunctions.isPlayerPlayingAndAlive(victim) || !pool.isLethal()) {
            return false;
        }
        pool.restore(BodyDamageRules.rolledBack(before, pool.maxSnapshot()));
        return true;
    }

    /**
     * Deals {@code damage} points to {@code targets} of {@code victim} ({@link BodyDamageRules#apply}) and, when the
     * pool is lethal afterwards, kills by {@code GameFunctions.killPlayer(victim, true, killer, deathReason)}. No
     * armour: the points land as they are and nothing worn wears ({@link #damageThroughArmor} is the armoured hit).
     * Not gated: the caller decides whether health mode applies ({@link #applies}). A hit like any other
     * ({@link #land(BodyHit, Runnable)}, with a generic damage source and a weapon identity): the rules are asked
     * first and the outcome says what happened. It shows vanilla's hurt when it lands
     * ({@link BodyHit.Builder#showingHurt}), as the two entries below do.
     * 对 {@code victim} 的 {@code targets} 造成 {@code damage} 点伤害（{@link BodyDamageRules#apply}），之后血量池若处于致死
     * 状态，则以 {@code GameFunctions.killPlayer(victim, true, killer, deathReason)} 击杀。不计护甲：这些点数原样落下，穿戴物
     * 也不损耗（带护甲的受击见 {@link #damageThroughArmor}）。不做开关判断：是否适用血量模式由调用方决定（{@link #applies}）。
     * 与其他受击一样（{@link #land(BodyHit, Runnable)}，使用通用伤害来源并带武器身份）：先询问规则，返回值说明发生了什么。
     * 落下时表现原版受击（{@link BodyHit.Builder#showingHurt}），下面两个入口同样如此。
     */
    public static BodyHitOutcome damage(ServerPlayerEntity victim, Set<BodyPart> targets, int damage,
                                        @Nullable ServerPlayerEntity killer, Identifier deathReason) {
        return land(BodyHit.of(victim, victim.getDamageSources().generic(), killer, deathReason)
                .unarmored(targets, damage)
                .showingHurt()
                .build());
    }

    /**
     * A hit of the vanilla damage {@code amount} from {@code source} on {@code targets} of {@code victim}, through
     * the armour the victim wears (see the class comment): {@link BodyDamageRules#fromVanilla} body points, each
     * target's share behind its own pass-through factor ({@link #armorPassThrough}), then the wear of every piece
     * that reduced a share, then the kill as in {@link #damage} when the pool is lethal. Protection enchantments shrink
     * the body points first (see the class comment). A source in {@code BYPASSES_ARMOR} meets the enchantments alone;
     * a victim who wears no piece that protects ({@link BodyArmor#protects}) and no protection enchantment that answers
     * the source takes exactly {@link #damage} of the same body points. {@code source} decides only whether armour and enchantments apply; who the
     * killer is and why are the caller's {@code killer} and {@code deathReason}. Not gated ({@link #applies}); this
     * is what a weapon that deals body damage calls when it has nothing more to say about its hit (no origin, no
     * piercing: otherwise {@link #land(BodyHit, Runnable)}). The rules are asked first and the outcome says what
     * happened.
     * 来自 {@code source}、原版伤害量为 {@code amount} 的一击落在 {@code victim} 的 {@code targets} 上，并经过其穿戴的护甲
     * （见类注释）：折算为 {@link BodyDamageRules#fromVanilla} 点部位伤害，每个目标部位的份额先乘以各自的穿透系数
     * （{@link #armorPassThrough}），然后损耗每件减免过份额的穿戴物，最后在血量池致死时按 {@link #damage} 的方式击杀。
     * 保护类附魔先缩小部位伤害点数（见类注释）。来源属于 {@code BYPASSES_ARMOR} 时只经过附魔；受害者既没有穿戴任何提供
     * 防护的物品（{@link BodyArmor#protects}），也没有对该来源生效的保护类附魔时，与同等点数的 {@link #damage} 完全一致。{@code source} 只决定护甲与附魔
     * 是否适用；凶手与死因由调用方的 {@code killer} 与 {@code deathReason}
     * 给出。不做开关判断（{@link #applies}）；造成部位伤害的武器在对这一击没有更多说明时调用它（没有来源位置、没有穿透：否则用
     * {@link #land(BodyHit, Runnable)}）。先询问规则，返回值说明发生了什么。
     */
    public static BodyHitOutcome damageThroughArmor(ServerPlayerEntity victim, Set<BodyPart> targets, float amount,
                                                    DamageSource source, @Nullable ServerPlayerEntity killer,
                                                    Identifier deathReason) {
        return land(BodyHit.of(victim, source, killer, deathReason).on(targets, amount).showingHurt().build());
    }

    /**
     * One hit that lands a different vanilla damage amount on each part of {@code victim}: {@code amounts} is
     * indexed by {@link BodyPart#ordinal()}, and a part the hit did not strike holds 0. It carries everything that
     * judges the hit as a whole: the victim, what lands on each part, the {@code source}, the player who answers for
     * it ({@code killer}) and the very death-reason object its victim would die of. Nothing of the hit has touched
     * the pool before this call. A caller that also knows the hit's origin builds the same hit itself
     * ({@link BodyHit.Builder#onEachPart}) and calls {@link #land(BodyHit, Runnable)}.
     *
     * <p>The hit is ONE hit of the sum of its amounts: that sum goes into the armour formula
     * ({@link #armorPassThrough}), each part takes its own amount ({@link BodyDamageRules#fromVanilla}) behind its
     * own factor ({@link BodyDamageRules#applyEach(int[], int[], float[])}: a part already at zero meets no armour,
     * overflow is not reduced again), and each piece that reduced something loses one durability per vanilla point
     * that landed on the parts it covers which still had health ({@link BodyDamageRules#armorWear}). A source in
     * {@code BYPASSES_ARMOR} ignores armour and wears nothing. The pieces wear before the kill.</p>
     *
     * <p>When the pool is lethal afterwards {@code kill} runs: the caller's own kill call for this victim, made by
     * the caller so that whatever wraps that call there (attribution, scopes, another feature's hooks on it) still
     * wraps it; a caller whose kill is made later by code it does not own passes {@link #KILL_LATER} and reads the
     * outcome. The call is expected to be {@code GameFunctions.killPlayer(victim, …, killer, deathReason)} with
     * these same objects. Not gated ({@link #applies}). The rules are asked first and the outcome says what
     * happened; {@link BodyHitOutcome#VOIDED}, with nothing done, when no amount is positive.</p>
     *
     * 对 {@code victim} 的各个部位落下不同原版伤害量的一击：{@code amounts} 以 {@link BodyPart#ordinal()} 为下标，未被击中的
     * 部位为 0。它带有把这一击作为整体来评判所需的一切：受害者、各部位承受的量、{@code source}、对其负责的玩家
     * （{@code killer}），以及受害者将因之而死的那个死因对象本身。在本次调用之前，这一击没有触碰过血量池。还知道这一击来源位置
     * 的调用方自行构造同样的受击（{@link BodyHit.Builder#onEachPart}）并调用 {@link #land(BodyHit, Runnable)}。
     *
     * <p>这是数值总和为一击的受击：总和代入护甲公式（{@link #armorPassThrough}），每个部位隔着各自的系数承受自己的数值
     * （{@link BodyDamageRules#fromVanilla}；{@link BodyDamageRules#applyEach(int[], int[], float[])}：已归零的部位不经过
     * 护甲，溢出不再减免），每件减免过伤害的穿戴物，按落在其覆盖且当时仍有血量的部位上的原版伤害点数损耗耐久
     * （{@link BodyDamageRules#armorWear}）。属于 {@code BYPASSES_ARMOR} 的来源无视护甲，也不损耗耐久。损耗先于击杀。</p>
     *
     * <p>之后血量池若处于致死状态，则执行 {@code kill}：即调用方针对这名受害者自己的击杀调用，由调用方发起，使那里包裹该调用
     * 的一切（归因、作用域、其他功能挂在其上的钩子）依然生效；击杀由调用方并不拥有的代码稍后发起时，传入 {@link #KILL_LATER}
     * 并读取返回值。该调用应当是使用这同一组对象的 {@code GameFunctions.killPlayer(victim, …, killer, deathReason)}。不做开关
     * 判断（{@link #applies}）。先询问规则，返回值说明发生了什么；没有任何正数值时什么都不做，结果为
     * {@link BodyHitOutcome#VOIDED}。</p>
     */
    public static BodyHitOutcome damageEachPartThroughArmor(ServerPlayerEntity victim, float[] amounts,
                                                            DamageSource source, @Nullable ServerPlayerEntity killer,
                                                            Identifier deathReason, Runnable kill) {
        return land(BodyHit.of(victim, source, killer, deathReason).onEachPart(amounts).showingHurt().build(), kill);
    }

    /**
     * Writes a hit shared over a set of parts to the pool and wears the armour; returns whether the pool is lethal.
     * {@code damage} body points are shared over the hit's targets, and {@code amount} is the vanilla amount the armour
     * formula and the wear see: the hit's own, or both scaled by a factor alike on every part ({@link #land}, step 4).
     * 把由一组部位分担的受击写入血量池并损耗护甲；返回血量池是否处于致死状态。{@code damage} 点部位伤害由这一击的目标分担，
     * {@code amount} 是护甲公式与损耗看到的原版数值：受击自身的，或两者按各部位相同的系数缩放后的（{@link #land} 第 4 步）。
     */
    private static boolean strikeShared(BodyHit hit, BodyHealthComponent pool, int damage, float amount) {
        ServerPlayerEntity victim = hit.victim();
        Set<BodyPart> targets = hit.sharedTargets();
        // Protection enchantments shrink the body points of the whole hit (one rounding, overflow included); the
        // armour formula and the wear keep seeing the vanilla amount, as vanilla's enchantment step comes after both.
        // 保护类附魔缩小整击的部位伤害点数（只取整一次，溢出也包括在内）；护甲公式与损耗看到的仍是原版数值，因为原版的附魔
        // 步骤在两者之后。
        float enchantments = hit.armored() ? enchantmentPassThrough(victim, hit.source()) : 1.0F;
        if (enchantments < 1.0F) {
            damage = BodyDamageRules.fromVanilla(amount * enchantments, pool.totalMaxHealth());
        }
        float[] passThrough = hit.armored() && !hit.source().isIn(DamageTypeTags.BYPASSES_ARMOR)
                ? armorPassThrough(victim, amount)
                : null;
        if (passThrough == null) {
            return pool.damage(targets, damage);
        }
        // The shares and the factors are those of the pool and the durability before this hit; the pieces are worn
        // before the kill, which may clear or drop what the victim wears.
        // 份额与系数都取自这次受击之前的血量池与耐久；穿戴物的损耗先于击杀，因为击杀可能清空或掉落受害者的穿戴物。
        int[] shares = pool.targetShares(targets, damage);
        boolean lethal = pool.damage(targets, damage, passThrough);
        for (BodyArmorSlot slot : ARMOR_SLOTS) {
            int covered = 0;
            boolean reduced = false;
            for (BodyPart part : slot.parts()) {
                covered += shares[part.ordinal()];
                reduced |= passThrough[part.ordinal()] < 1.0F;
            }
            if (reduced) {
                wear(victim, slot, BodyDamageRules.armorWear(amount, covered, damage));
            }
        }
        return lethal;
    }

    /**
     * Writes a hit with an amount of its own on each part ({@code amounts}, vanilla points, at least one worth a
     * body point) to the pool and wears the armour; returns whether the pool is lethal.
     * 把每个部位各有一个数值的受击（{@code amounts}，原版点数，至少有一项折合得出部位伤害点）写入血量池并损耗护甲；返回血量池
     * 是否处于致死状态。
     */
    private static boolean strikeEachPart(BodyHit hit, BodyHealthComponent pool, float[] amounts) {
        ServerPlayerEntity victim = hit.victim();
        int[] damage = new int[PART_COUNT];
        float amount = 0.0F;
        int damageInAll = 0;
        int wholePool = pool.totalMaxHealth();
        // As in strikeShared: the enchantments shrink each part's body points, the armour sees the vanilla amounts.
        // 与 strikeShared 相同：附魔缩小每个部位的部位伤害点数，护甲看到的是原版数值。
        float enchantments = hit.armored() ? enchantmentPassThrough(victim, hit.source()) : 1.0F;
        for (int part = 0; part < PART_COUNT; part++) {
            if (BodyDamageRules.fromVanilla(amounts[part], wholePool) > 0) {
                damage[part] = BodyDamageRules.fromVanilla(amounts[part] * enchantments, wholePool);
                amount += amounts[part];
                damageInAll += damage[part];
            }
        }
        float[] passThrough = hit.armored() && !hit.source().isIn(DamageTypeTags.BYPASSES_ARMOR)
                ? armorPassThrough(victim, amount)
                : null;
        if (passThrough == null) {
            return pool.damageEach(damage, UNARMORED);
        }
        // What lands where, and on which piece, is read from the pool and the durability before this hit.
        // 落在何处、落在哪件穿戴物上，均按这次受击之前的血量池与耐久读取。
        int[] covered = new int[ARMOR_SLOTS.length];
        for (BodyArmorSlot slot : ARMOR_SLOTS) {
            boolean reduced = false;
            for (BodyPart part : slot.parts()) {
                reduced |= passThrough[part.ordinal()] < 1.0F;
                if (pool.health(part) > 0) {
                    covered[slot.ordinal()] += damage[part.ordinal()];
                }
            }
            if (!reduced) {
                covered[slot.ordinal()] = 0;
            }
        }
        boolean lethal = pool.damageEach(damage, passThrough);
        for (BodyArmorSlot slot : ARMOR_SLOTS) {
            wear(victim, slot, BodyDamageRules.armorWear(amount, covered[slot.ordinal()], damageInAll));
        }
        return lethal;
    }

    /**
     * Takes {@code wear} durability off the piece worn in {@code slot} by vanilla's {@code ItemStack.damage}; nothing
     * for no wear or a piece without durability.
     * 经由原版 {@code ItemStack.damage} 让 {@code slot} 中的穿戴物损耗 {@code wear} 点耐久；无损耗或穿戴物没有耐久时不做任何事。
     */
    private static void wear(ServerPlayerEntity victim, BodyArmorSlot slot, int wear) {
        if (wear <= 0) {
            return;
        }
        EquipmentSlot equipmentSlot = equipmentSlot(slot);
        ItemStack piece = victim.getEquippedStack(equipmentSlot);
        if (piece.isDamageable()) {
            // Never more than the piece has: ItemStack.damage adds without an overflow check.
            // 不超过该穿戴物的耐久上限：ItemStack.damage 做加法时不检查溢出。
            piece.damage(Math.min(wear, piece.getMaxDamage()), victim, equipmentSlot);
        }
    }

    /**
     * The pass-through factor of each part of {@code victim} (indexed by {@link BodyPart#ordinal()}) for a hit of
     * the vanilla damage {@code amount} that does not bypass armour, from what is worn right now: 1 for a part whose
     * slot holds no piece that protects ({@link BodyArmor#of} of the stack in that slot),
     * {@link BodyDamageRules#passThrough} of the piece's base values and durability left otherwise. Null when no part
     * is protected. Reads only; wears nothing.
     * {@code victim} 各部位（以 {@link BodyPart#ordinal()} 为下标）对一次不无视护甲、原版伤害量为 {@code amount} 的受击的穿透
     * 系数，按此刻的穿戴计算：所在槽位没有提供防护的物品（该槽位物品堆的 {@link BodyArmor#of}）时为 1，否则为该物品基础值与剩余耐久代入
     * {@link BodyDamageRules#passThrough} 的结果。没有任何部位受保护时返回 null。只读，不损耗任何东西。
     */
    public static float @Nullable [] armorPassThrough(ServerPlayerEntity victim, float amount) {
        float[] passThrough = null;
        for (BodyArmorSlot slot : ARMOR_SLOTS) {
            EquipmentSlot equipmentSlot = equipmentSlot(slot);
            ItemStack piece = victim.getEquippedStack(equipmentSlot);
            BodyArmor armor = BodyArmor.of(piece, equipmentSlot);
            if (!armor.protects()) {
                continue;
            }
            float ratio = piece.isDamageable()
                    ? BodyDamageRules.durabilityRatio(piece.getMaxDamage(), piece.getDamage())
                    : 1.0F;
            float factor = BodyDamageRules.passThrough(slot, armor.armor(), armor.toughness(), ratio, amount);
            if (!(factor < 1.0F)) {
                continue;
            }
            if (passThrough == null) {
                passThrough = new float[PART_COUNT];
                Arrays.fill(passThrough, 1.0F);
            }
            for (BodyPart part : slot.parts()) {
                passThrough[part.ordinal()] = factor;
            }
        }
        return passThrough;
    }

    /**
     * The share of a hit from {@code source} that {@code victim}'s protection enchantments let through, {@code 0.2..1}:
     * vanilla's enchantment step of {@code LivingEntity.modifyAppliedDamage}. The protection is
     * {@code EnchantmentHelper.getProtectionAmount} over everything worn, each enchantment counting in the slots it
     * names itself, so boots count for the whole body as in vanilla (Protection on any piece, Projectile, Blast and
     * Fire Protection for their sources, Feather Falling for a fall); the factor is
     * {@code DamageUtil.getInflictedDamage}'s {@code 1 − min(20, protection) / 25}. Unlike armour it is not scaled by
     * durability, as in vanilla. 1 for a source in {@code BYPASSES_EFFECTS} or {@code BYPASSES_ENCHANTMENTS}, the two
     * tags vanilla skips this step for. Reads only.
     * 来自 {@code source} 的一击中，{@code victim} 的保护类附魔放过的比例，{@code 0.2..1}：即原版
     * {@code LivingEntity.modifyAppliedDamage} 中的附魔步骤。保护值为 {@code EnchantmentHelper.getProtectionAmount} 对全身穿戴的
     * 统计，每个附魔只在它自己指定的槽位生效，因此靴子与原版一样为全身提供保护（任意部位上的保护、对应来源的弹射物保护、爆炸保护、
     * 火焰保护、摔落时的摔落缓冲）；系数为 {@code DamageUtil.getInflictedDamage} 的 {@code 1 − min(20, 保护值) / 25}。与护甲不同，
     * 它与原版一样不随耐久缩放。来源属于 {@code BYPASSES_EFFECTS} 或 {@code BYPASSES_ENCHANTMENTS}（原版跳过这一步的两个标签）时
     * 为 1。只读。
     */
    private static float enchantmentPassThrough(ServerPlayerEntity victim, DamageSource source) {
        if (source.isIn(DamageTypeTags.BYPASSES_EFFECTS) || source.isIn(DamageTypeTags.BYPASSES_ENCHANTMENTS)) {
            return 1.0F;
        }
        float protection = EnchantmentHelper.getProtectionAmount(victim.getServerWorld(), victim, source);
        return protection > 0.0F ? DamageUtil.getInflictedDamage(1.0F, protection) : 1.0F;
    }

    /**
     * Whether vanilla's own armour wear ({@code LivingEntity.damageEquipment}) must leave {@code stack}, worn by
     * {@code wearer} in {@code slot}, alone, so that every piece is worn exactly once per hit: always for a
     * {@link WornOnlyByBodyDamage} item; and, for a player the pool covers ({@link #applies}), for any piece the pool
     * counts as armour in a slot it reads ({@link BodyArmor#protects}), since body damage wears that piece for the
     * same hit. Only {@code damageHelmet} can reach such a player (the hook cancels {@code applyDamage}, and with it
     * {@code damageArmor}). Everywhere else vanilla armour wears as in vanilla. Side-safe; false on the client.
     * 原版自身的护甲损耗（{@code LivingEntity.damageEquipment}）是否必须放过 {@code wearer} 穿在 {@code slot} 的 {@code stack}，
     * 使每件穿戴物每次受击只损耗一次：{@link WornOnlyByBodyDamage} 物品始终如此；对血量池覆盖的玩家（{@link #applies}），凡是
     * 在血量池读取的槽位中被视为护甲的穿戴物（{@link BodyArmor#protects}）也如此，因为部位伤害会为同一击损耗它。能落到这类玩家
     * 身上的只有 {@code damageHelmet}（钩子取消了 {@code applyDamage}，连同 {@code damageArmor}）。其余情况下原版护甲照原版损耗。
     * 两端安全；客户端恒为 false。
     */
    public static boolean keepsVanillaWearOff(LivingEntity wearer, ItemStack stack, EquipmentSlot slot) {
        if (stack.getItem() instanceof WornOnlyByBodyDamage) {
            return true;
        }
        return wearer instanceof ServerPlayerEntity player
                && (slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST || slot == EquipmentSlot.LEGS
                        || slot == EquipmentSlot.FEET)
                && applies(player)
                && BodyArmor.of(stack, slot).protects();
    }

    private static float[] unarmored() {
        float[] factors = new float[PART_COUNT];
        Arrays.fill(factors, 1.0F);
        return factors;
    }

    /** The vanilla equipment slot of a body-armour slot. / 部位护甲槽对应的原版装备槽。 */
    private static EquipmentSlot equipmentSlot(BodyArmorSlot slot) {
        return switch (slot) {
            case HEAD -> EquipmentSlot.HEAD;
            case CHEST -> EquipmentSlot.CHEST;
            case LEGS -> EquipmentSlot.LEGS;
            case FEET -> EquipmentSlot.FEET;
        };
    }

    /**
     * The parts a vanilla damage source lands on: a fall on both legs and both feet (shared by their maxima,
     * 65 : 65 : 20 : 20; owner 2026-12-01); what vanilla lets a helmet soften (an anvil,
     * a falling block, a stalactite) on the head; a direct hit by an entity that is not an explosion on the one part
     * its ray strikes ({@link BodyHitboxes#resolve}: along the look of a living striker, lag-compensated for a
     * player, or along the flight of anything else); every other source (fire, drowning, magic, explosions, …) on
     * the whole body.
     * 原版伤害来源所落的部位：摔落落在双腿与双脚（按上限 65 : 65 : 20 : 20 分担；所有者 2026-12-01）；原版允许头盔减免的伤害（铁砧、下落方块、钟乳石）落在头部；非爆炸的实体直接
     * 命中落在其射线击中的那一个部位（{@link BodyHitboxes#resolve}：生物攻击者沿其视线，玩家带延迟补偿；其他实体沿其飞行
     * 方向）；其余来源（火、溺水、魔法、爆炸等）落在全身。
     */
    public static Set<BodyPart> targetsOf(ServerPlayerEntity victim, DamageSource source) {
        if (source.isIn(DamageTypeTags.IS_FALL)) {
            return LEGS_AND_FEET;
        }
        if (source.isIn(DamageTypeTags.DAMAGES_HELMET)) {
            return HEAD;
        }
        Entity direct = source.getSource();
        if (direct == null || direct == victim || source.isIn(DamageTypeTags.IS_EXPLOSION)) {
            return EVERY_PART;
        }
        Vec3d start;
        Vec3d direction;
        if (direct instanceof LivingEntity striker) {
            start = striker.getEyePos();
            direction = striker.getRotationVec(1.0F);
        } else {
            start = direct.getBoundingBox().getCenter();
            Vec3d velocity = direct.getVelocity();
            direction = velocity.lengthSquared() > MOVING_SPEED_SQUARED
                    ? velocity.normalize()
                    : victim.getBoundingBox().getCenter().subtract(start).normalize();
        }
        ServerPlayerEntity shooter = direct instanceof ServerPlayerEntity player ? player : null;
        Vec3d end = start.add(direction.multiply(STRIKE_RAY_LENGTH));
        return EnumSet.of(BodyHitboxes.resolve(shooter, victim, start, end).part());
    }
}
