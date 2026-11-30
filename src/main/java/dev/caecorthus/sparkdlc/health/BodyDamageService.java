package dev.caecorthus.sparkdlc.health;

import dev.caecorthus.sparkdlc.SparkDlcDataComponents;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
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

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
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
 * {@code damage()}); protection enchantments, resistance and absorption are not applied. A difficulty-scaled source
 * (explosions, mobs) is already 0 in Wathe's PEACEFUL round. A feature whose weapon hits by a vanilla attack says
 * through a {@link VanillaHitRule} what that hit is worth and why its victim dies; this class names no weapon.</p>
 *
 * <p>Armour is per part ({@link #damageThroughArmor}). A part is protected only by the piece worn in the equipment
 * slot that covers it ({@link BodyArmorSlot}: head; chest for chest, abdomen and both arms; legs; the feet slot
 * covers nothing, the pool has no feet), and only if that stack carries {@code sparkdlc:body_armor}
 * ({@link BodyArmor}); vanilla armour points and the armour attributes are not read, they stay 0 so the vanilla
 * armour bar stays empty. The piece's base values, scaled by its durability left and its slot's coefficients, go
 * through vanilla's armour formula on the vanilla amount of the hit ({@link BodyDamageRules#passThrough}), and each
 * target part's share of the body damage is multiplied by its own factor. A source in {@code BYPASSES_ARMOR} (fall,
 * drowning, burning, magic, …) ignores armour and wears nothing, as in vanilla. A piece that reduced a share loses
 * one durability per vanilla damage point that landed on what it covers ({@link BodyDamageRules#armorWear}), by
 * vanilla's {@code ItemStack.damage}, so it breaks like any armour; the reduction of a hit is from the durability
 * before that hit's wear, and the wear comes before the kill. Nothing else wears such a piece:
 * {@code mixin.health.LivingEntityBodyArmorWearMixin} keeps vanilla's own armour wear off it.</p>
 *
 * <p>A hit with an amount of its own for each part ({@link #damageEachPartThroughArmor}) is what an area weapon
 * calls, once per victim, with everything about the hit in that one call; its armour is the same, on the sum of the
 * amounts, and its kill is the caller's own kill call.</p>
 *
 * <p>Death: once a vital part is at zero the victim is killed by an ordinary, non-forced Wathe kill, so every shield,
 * immunity and attribution rule of a kill still answers. A kill that something absorbed leaves the part at zero, and
 * the next damage of any size tries again.</p>
 *
 * 对部位血量池造成伤害并据此击杀的逻辑。仅服务端。
 *
 * <p>原版伤害：Wathe 会对对局中的玩家取消 {@code PlayerEntity.applyDamage}，因此原版血量在局中从不变化。
 * {@link HealthModeComponent} 开启时，{@code mixin.health.PlayerEntityBodyDamageMixin} 先把同一个伤害量交给
 * {@link #onVanillaDamage}，由它折算为部位伤害（{@link BodyDamageRules#fromVanilla}，×10），落在伤害来源指明的部位上
 * （{@link #targetsOf}）。凡是在 {@code applyDamage} 之前就否决或改变原版伤害的逻辑依然有效（无敌与受击冷却、伤害类游戏
 * 规则、举起的盾牌、{@code ALLOW_DAMAGE} 监听器以及对 {@code damage()} 的取消）；保护附魔、抗性与伤害吸收不参与计算。
 * 随难度缩放的来源（爆炸、怪物）在 Wathe 的和平难度对局中本来就是 0。武器以原版攻击命中的功能通过 {@link VanillaHitRule}
 * 说明这次受击折合多少伤害、受害者因何而死；本类不涉及任何武器。</p>
 *
 * <p>护甲按部位计算（{@link #damageThroughArmor}）。一个部位只受覆盖它的装备槽里那一件穿戴物保护（{@link BodyArmorSlot}：
 * 头部；胸部槽覆盖胸、腹与双臂；腿部；脚部槽不覆盖任何部位，血量池没有脚），并且该物品堆必须带有 {@code sparkdlc:body_armor}
 * （{@link BodyArmor}）；原版护甲点数与护甲属性不参与，它们保持为 0，原版护甲条因此保持为空。穿戴物的基础值按剩余耐久与槽位系数
 * 缩放后，连同这次受击的原版伤害量代入原版护甲公式（{@link BodyDamageRules#passThrough}），每个目标部位分到的部位伤害再乘以各自
 * 的系数。属于 {@code BYPASSES_ARMOR} 的来源（摔落、溺水、着火、魔法等）无视护甲，也不损耗耐久，与原版一致。减免过份额的穿戴物，
 * 每有一点原版伤害落在其覆盖的部位上就损耗一点耐久（{@link BodyDamageRules#armorWear}），经由原版 {@code ItemStack.damage}，
 * 因此会像普通护甲一样损坏；一次受击的减免按这次损耗之前的耐久计算，损耗先于击杀。除此之外没有任何东西会损耗这类穿戴物：
 * {@code mixin.health.LivingEntityBodyArmorWearMixin} 把原版自身的护甲损耗挡在它之外。</p>
 *
 * <p>为每个部位各给一个数值的受击（{@link #damageEachPartThroughArmor}）供范围武器调用：每名受害者一次，这一击的全部信息都在
 * 这一次调用里；护甲规则相同，按各数值之和计算，击杀则是调用方自己的击杀调用。</p>
 *
 * <p>死亡：要害部位归零后，受害者以一次普通的、非强制的 Wathe 击杀死亡，因此击杀的所有护盾、免疫与归因规则照常生效。
 * 被吸收的击杀会让该部位停留在零，之后任意大小的伤害都会再次尝试。</p>
 */
public final class BodyDamageService {
    private static final Set<BodyPart> EVERY_PART = Collections.unmodifiableSet(EnumSet.allOf(BodyPart.class));
    private static final Set<BodyPart> LEGS =
            Collections.unmodifiableSet(EnumSet.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG));
    private static final Set<BodyPart> HEAD = Collections.unmodifiableSet(EnumSet.of(BodyPart.HEAD));

    /** How far past a striker's eyes or a projectile the part ray runs. / 部位射线越过攻击者眼睛或投射物的长度。 */
    private static final double STRIKE_RAY_LENGTH = 16.0;
    private static final double MOVING_SPEED_SQUARED = 1.0E-6;
    private static final BodyArmorSlot[] ARMOR_SLOTS = BodyArmorSlot.values();
    private static final int PART_COUNT = BodyPart.values().length;
    private static final List<VanillaHitRule> VANILLA_HIT_RULES = new CopyOnWriteArrayList<>();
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
     * as playing and alive, which is exactly when Wathe discards the vanilla health loss.
     * 对 {@code victim} 的伤害是否计入部位血量池：血量模式已开启，且 Wathe 认定该玩家在局中存活——这正是 Wathe 丢弃原版
     * 扣血的条件。
     */
    public static boolean applies(ServerPlayerEntity victim) {
        return HealthModeComponent.isEnabled(victim.getWorld()) && GameFunctions.isPlayerPlayingAndAlive(victim);
    }

    /**
     * The vanilla damage {@code amount} that reached {@code applyDamage} of {@code victim}, as body damage. Returns
     * whether the pool took it over ({@link #applies}), whatever the amount; false leaves vanilla to itself. A hit a
     * {@link VanillaHitRule} covers is worth at most the rule's amount (what is left of it after the hurt cooldown
     * arrives here smaller, never larger) and kills with the rule's death reason; any other hit kills with
     * {@code wathe:vanilla_death}.
     * 把到达 {@code victim} 的 {@code applyDamage} 的原版伤害 {@code amount} 折算为部位伤害。返回血量池是否接管了这次伤害
     * （{@link #applies}），与伤害量无关；返回 false 时原版流程保持原样。{@link VanillaHitRule} 涉及的受击至多按规则给出的数值
     * 计算（经过受击冷却后到达这里的只会更小，不会更大），并以规则的死因击杀；其余受击以 {@code wathe:vanilla_death} 击杀。
     */
    public static boolean onVanillaDamage(ServerPlayerEntity victim, DamageSource source, float amount) {
        if (!applies(victim)) {
            return false;
        }
        VanillaHit hit = vanillaHitOf(victim, source);
        float landing = hit == null ? amount : Math.min(amount, hit.amount());
        if (BodyDamageRules.fromVanilla(landing) > 0 && !victim.isInvulnerableTo(source)) {
            ServerPlayerEntity killer = source.getAttacker() instanceof ServerPlayerEntity attacker
                    && attacker != victim ? attacker : null;
            Set<BodyPart> targets = targetsOf(victim, source);
            if (hit == null) {
                damageThroughArmor(victim, targets, landing, source, killer, GameConstants.DeathReasons.VANILLA_DEATH);
            } else {
                hit.beforeLanding();
                hit.landed(damageThroughArmor(victim, targets, landing, source, killer, hit.deathReason()));
            }
        }
        return true;
    }

    /**
     * Deals {@code damage} points to {@code targets} of {@code victim} ({@link BodyDamageRules#apply}) and, when the
     * pool is lethal afterwards, kills by {@code GameFunctions.killPlayer(victim, true, killer, deathReason)}. No
     * armour: the points land as they are and nothing worn wears ({@link #damageThroughArmor} is the armoured hit).
     * Not gated: the caller decides whether health mode applies ({@link #applies}). Returns whether the pool is
     * lethal.
     * 对 {@code victim} 的 {@code targets} 造成 {@code damage} 点伤害（{@link BodyDamageRules#apply}），之后血量池若处于致死
     * 状态，则以 {@code GameFunctions.killPlayer(victim, true, killer, deathReason)} 击杀。不计护甲：这些点数原样落下，穿戴物
     * 也不损耗（带护甲的受击见 {@link #damageThroughArmor}）。不做开关判断：是否适用血量模式由调用方决定（{@link #applies}）。
     * 返回血量池是否处于致死状态。
     */
    public static boolean damage(ServerPlayerEntity victim, Set<BodyPart> targets, int damage,
                                 @Nullable ServerPlayerEntity killer, Identifier deathReason) {
        boolean lethal = BodyHealthComponent.KEY.get(victim).damage(targets, damage);
        if (lethal) {
            GameFunctions.killPlayer(victim, true, killer, deathReason);
        }
        return lethal;
    }

    /**
     * A hit of the vanilla damage {@code amount} from {@code source} on {@code targets} of {@code victim}, through
     * the armour the victim wears (see the class comment): {@link BodyDamageRules#fromVanilla} body points, each
     * target's share behind its own pass-through factor ({@link #armorPassThrough}), then the wear of every piece
     * that reduced a share, then the kill as in {@link #damage} when the pool is lethal. A source in
     * {@code BYPASSES_ARMOR}, or a victim who wears no {@code sparkdlc:body_armor} piece, is exactly
     * {@link #damage} of the same body points. {@code source} decides only whether armour is bypassed; who the
     * killer is and why are the caller's {@code killer} and {@code deathReason}. Not gated ({@link #applies}); this
     * is what a weapon that deals body damage calls. Returns whether the pool is lethal.
     * 来自 {@code source}、原版伤害量为 {@code amount} 的一击落在 {@code victim} 的 {@code targets} 上，并经过其穿戴的护甲
     * （见类注释）：折算为 {@link BodyDamageRules#fromVanilla} 点部位伤害，每个目标部位的份额先乘以各自的穿透系数
     * （{@link #armorPassThrough}），然后损耗每件减免过份额的穿戴物，最后在血量池致死时按 {@link #damage} 的方式击杀。
     * 来源属于 {@code BYPASSES_ARMOR}，或受害者没有穿戴任何带 {@code sparkdlc:body_armor} 的物品时，与同等点数的
     * {@link #damage} 完全一致。{@code source} 只决定是否无视护甲；凶手与死因由调用方的 {@code killer} 与 {@code deathReason}
     * 给出。不做开关判断（{@link #applies}）；造成部位伤害的武器应调用它。返回血量池是否处于致死状态。
     */
    public static boolean damageThroughArmor(ServerPlayerEntity victim, Set<BodyPart> targets, float amount,
                                             DamageSource source, @Nullable ServerPlayerEntity killer,
                                             Identifier deathReason) {
        int damage = BodyDamageRules.fromVanilla(amount);
        float[] passThrough = damage > 0 && !source.isIn(DamageTypeTags.BYPASSES_ARMOR)
                ? armorPassThrough(victim, amount)
                : null;
        if (passThrough == null) {
            return damage(victim, targets, damage, killer, deathReason);
        }
        BodyHealthComponent pool = BodyHealthComponent.KEY.get(victim);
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
        if (lethal) {
            GameFunctions.killPlayer(victim, true, killer, deathReason);
        }
        return lethal;
    }

    /**
     * One hit that lands a different vanilla damage amount on each part of {@code victim}: {@code amounts} is
     * indexed by {@link BodyPart#ordinal()}, and a part the hit did not strike holds 0. This is the single entry of
     * such a hit into the pool, and it carries everything that judges the hit as a whole: the victim, what lands on
     * each part, the {@code source}, the player who answers for it ({@code killer}) and the very death-reason object
     * its victim would die of. Nothing of the hit has touched the pool before this call.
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
     * wraps it; a caller whose kill is made later by code it does not own passes a no-op and reads the result. The
     * call is expected to be {@code GameFunctions.killPlayer(victim, …, killer, deathReason)} with these same
     * objects. Not gated ({@link #applies}). Returns whether the pool is lethal; false, with nothing done, when no
     * amount is positive.</p>
     *
     * 对 {@code victim} 的各个部位落下不同原版伤害量的一击：{@code amounts} 以 {@link BodyPart#ordinal()} 为下标，未被击中的
     * 部位为 0。这是此类受击进入血量池的唯一入口，并带有把这一击作为整体来评判所需的一切：受害者、各部位承受的量、
     * {@code source}、对其负责的玩家（{@code killer}），以及受害者将因之而死的那个死因对象本身。在本次调用之前，这一击没有
     * 触碰过血量池。
     *
     * <p>这是数值总和为一击的受击：总和代入护甲公式（{@link #armorPassThrough}），每个部位隔着各自的系数承受自己的数值
     * （{@link BodyDamageRules#fromVanilla}；{@link BodyDamageRules#applyEach(int[], int[], float[])}：已归零的部位不经过
     * 护甲，溢出不再减免），每件减免过伤害的穿戴物，按落在其覆盖且当时仍有血量的部位上的原版伤害点数损耗耐久
     * （{@link BodyDamageRules#armorWear}）。属于 {@code BYPASSES_ARMOR} 的来源无视护甲，也不损耗耐久。损耗先于击杀。</p>
     *
     * <p>之后血量池若处于致死状态，则执行 {@code kill}：即调用方针对这名受害者自己的击杀调用，由调用方发起，使那里包裹该调用
     * 的一切（归因、作用域、其他功能挂在其上的钩子）依然生效；击杀由调用方并不拥有的代码稍后发起时，传入空操作并读取返回值。
     * 该调用应当是使用这同一组对象的 {@code GameFunctions.killPlayer(victim, …, killer, deathReason)}。不做开关判断
     * （{@link #applies}）。返回血量池是否处于致死状态；没有任何正数值时什么都不做并返回 false。</p>
     */
    public static boolean damageEachPartThroughArmor(ServerPlayerEntity victim, float[] amounts, DamageSource source,
                                                     @Nullable ServerPlayerEntity killer, Identifier deathReason,
                                                     Runnable kill) {
        int[] damage = new int[PART_COUNT];
        float amount = 0.0F;
        int damageInAll = 0;
        for (int part = 0; part < PART_COUNT; part++) {
            damage[part] = BodyDamageRules.fromVanilla(amounts[part]);
            if (damage[part] > 0) {
                amount += amounts[part];
                damageInAll += damage[part];
            }
        }
        if (damageInAll <= 0) {
            return false;
        }
        BodyHealthComponent pool = BodyHealthComponent.KEY.get(victim);
        float[] passThrough = source.isIn(DamageTypeTags.BYPASSES_ARMOR) ? null : armorPassThrough(victim, amount);
        boolean lethal;
        if (passThrough == null) {
            lethal = pool.damageEach(damage, UNARMORED);
        } else {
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
            lethal = pool.damageEach(damage, passThrough);
            for (BodyArmorSlot slot : ARMOR_SLOTS) {
                wear(victim, slot, BodyDamageRules.armorWear(amount, covered[slot.ordinal()], damageInAll));
            }
        }
        if (lethal) {
            kill.run();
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
     * slot holds no {@code sparkdlc:body_armor} piece, {@link BodyDamageRules#passThrough} of the piece's base
     * values and durability left otherwise. Null when no part is protected. Reads only; wears nothing.
     * {@code victim} 各部位（以 {@link BodyPart#ordinal()} 为下标）对一次不无视护甲、原版伤害量为 {@code amount} 的受击的穿透
     * 系数，按此刻的穿戴计算：所在槽位没有带 {@code sparkdlc:body_armor} 的物品时为 1，否则为该物品基础值与剩余耐久代入
     * {@link BodyDamageRules#passThrough} 的结果。没有任何部位受保护时返回 null。只读，不损耗任何东西。
     */
    public static float @Nullable [] armorPassThrough(ServerPlayerEntity victim, float amount) {
        float[] passThrough = null;
        for (BodyArmorSlot slot : ARMOR_SLOTS) {
            ItemStack piece = victim.getEquippedStack(equipmentSlot(slot));
            BodyArmor armor = piece.get(SparkDlcDataComponents.BODY_ARMOR);
            if (armor == null) {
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
        };
    }

    /**
     * The parts a vanilla damage source lands on: a fall on both legs; what vanilla lets a helmet soften (an anvil,
     * a falling block, a stalactite) on the head; a direct hit by an entity that is not an explosion on the one part
     * its ray strikes ({@link BodyHitboxes#resolve}: along the look of a living striker, lag-compensated for a
     * player, or along the flight of anything else); every other source (fire, drowning, magic, explosions, …) on
     * the whole body.
     * 原版伤害来源所落的部位：摔落落在双腿；原版允许头盔减免的伤害（铁砧、下落方块、钟乳石）落在头部；非爆炸的实体直接
     * 命中落在其射线击中的那一个部位（{@link BodyHitboxes#resolve}：生物攻击者沿其视线，玩家带延迟补偿；其他实体沿其飞行
     * 方向）；其余来源（火、溺水、魔法、爆炸等）落在全身。
     */
    public static Set<BodyPart> targetsOf(ServerPlayerEntity victim, DamageSource source) {
        if (source.isIn(DamageTypeTags.IS_FALL)) {
            return LEGS;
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
