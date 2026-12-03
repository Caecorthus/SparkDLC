package dev.caecorthus.sparkdlc.item.blade;

/**
 * The numbers and the pure decisions of the blade mechanic, which exists only where the body-health pool applies
 * ({@code health.BodyDamageService.applies}): a plain left-click is a light flat hit, holding right-click sharpens
 * the blade, and a sharpened blade stays raised for a while in which every left-click stabs for its full damage.
 * Damage is in vanilla points (×10 on the pool). Each weapon is a {@link BladeProfile} that carries its own numbers
 * from here; nothing in this class knows a player, an item or a round.
 *
 * <p>The owner's numbers (damage sheet, 2026-11-30). Each stab is read by its profile, each plain click is the
 * main-hand attack-damage attribute of its item ({@code health.MeleeAttackDamage}); the five weapons: the Wathe knife
 * ({@code item.knife.WatheKnife}), the Kunai ({@code item.ninja.NinjaKnifeBlade}), the Vendetta knife
 * ({@code role.civilian.vendetta.VendettaKnifeService}), the Cross Sword ({@code role.civilian.knight.CrossSwordStabService})
 * and the Swordfish ({@code role.civilian.fisher.swordfish.SwordfishStabService}).</p>
 *
 * 刀刃机制的数值与纯判定。该机制只在部位血量池适用时存在（{@code health.BodyDamageService.applies}）：普通左键是一次轻微的
 * 固定伤害，按住右键是“磨刀”，磨好的刀会保持举起一段时间，其间每次左键都以全额伤害刺出。伤害以原版点数计（落到血量池时 ×10）。
 * 每把武器是一个 {@link BladeProfile}，从这里取得自己的数值；本类不涉及玩家、物品或对局。
 *
 * <p>以下为所有者给定的数值（伤害表，2026-11-30）。刺击由各自的配置读取，普通左键即其物品的主手攻击伤害属性
 * （{@code health.MeleeAttackDamage}）；五把武器为：Wathe 小刀（{@code item.knife.WatheKnife}）、苦无
 * （{@code item.ninja.NinjaKnifeBlade}）、复仇刀（{@code role.civilian.vendetta.VendettaKnifeService}）、十字剑
 * （{@code role.civilian.knight.CrossSwordStabService}）与剑鱼（{@code role.civilian.fisher.swordfish.SwordfishStabService}）。</p>
 */
public final class BladeRules {
    /** How long a sharpened blade stays raised: 10 s. / 磨好的刀保持举起的时长：10 秒。 */
    public static final int STANCE_TICKS = 200;

    /** Wathe knife, plain left-click: 1 body point. / Wathe 小刀普通左键：1 点部位伤害。 */
    public static final float KNIFE_PLAIN_DAMAGE = 0.1F;
    /** Wathe knife, a stab from the stance: 70 body points. / Wathe 小刀架势中的一刺：70 点部位伤害。 */
    public static final float KNIFE_STAB_DAMAGE = 7.0F;

    /**
     * Kunai ({@code sparkdlc:ninja_knife}), always ready (its use key stabs): poke 0.2 (2 body points), stab 10 (100);
     * owner's damage sheet, 2026-11-30. / 苦无，随时可刺（使用键即刺出）：普通左键 0.2（2 点部位伤害），刺击 10（100 点）；
     * 所有者伤害表，2026-11-30。
     */
    public static final float KUNAI_PLAIN_DAMAGE = 0.2F;
    public static final float KUNAI_STAB_DAMAGE = 10.0F;
    /**
     * Vendetta knife ({@code sparkdlc:vendetta_knife}): poke 0.1, stab 7; owner's damage sheet, 2026-11-30.
     * 复仇刀：普通左键 0.1，刺击 7；所有者伤害表，2026-11-30。
     */
    public static final float VENDETTA_KNIFE_PLAIN_DAMAGE = 0.1F;
    public static final float VENDETTA_KNIFE_STAB_DAMAGE = 7.0F;
    /**
     * Cross Sword ({@code sparkdlc:cross_sword}): poke 0.5, stab 12; owner's damage sheet, 2026-11-30.
     * 十字剑：普通左键 0.5，刺击 12；所有者伤害表，2026-11-30。
     */
    public static final float CROSS_SWORD_PLAIN_DAMAGE = 0.5F;
    public static final float CROSS_SWORD_STAB_DAMAGE = 12.0F;
    /**
     * Swordfish ({@code sparkdlc:swordfish}): poke 0.1, stab 7; owner's damage sheet, 2026-11-30.
     * 剑鱼：普通左键 0.1，刺击 7；所有者伤害表，2026-11-30。
     */
    public static final float SWORDFISH_PLAIN_DAMAGE = 0.1F;
    public static final float SWORDFISH_STAB_DAMAGE = 7.0F;

    private BladeRules() {
    }

    /**
     * Whether a blade held in use for {@code useTicks} is sharpened. {@code windupTicks} is the first held tick on
     * which the weapon's own charge counts (11 for the Wathe knife, less with its traits); a weapon that is never
     * sharpened passes 0 or less.
     * 已持续使用 {@code useTicks} 刻的刀是否已磨好。{@code windupTicks} 是该武器自身蓄力开始有效的第一个按住刻（Wathe 小刀为 11，
     * 有词条时更短）；不需要磨刀的武器传入 0 或更小的值。
     */
    public static boolean sharpened(int useTicks, int windupTicks) {
        return windupTicks > 0 && useTicks >= windupTicks;
    }

    /**
     * How many ticks short of its windup a charge may be when the server sees the use key released and still count
     * as complete: the client counts the charge on its own clock and releases the moment its own count is full, so
     * the release can reach the server before the server's count is (the Cross Sword and the Swordfish allow the
     * same two ticks).
     * 服务端看到使用键松开时，蓄力可以比前摇少多少刻仍算完成：客户端按自己的时钟计蓄力，并在自己的计数刚满时松手，因此松手可能
     * 先于服务端的计数到达（十字剑与剑鱼允许同样的两刻）。
     */
    public static final int RELEASE_TOLERANCE_TICKS = 2;

    /**
     * {@link #sharpened} for a charge that ends by a release of the use key: complete from
     * {@link #RELEASE_TOLERANCE_TICKS} before the windup on, but never before the first held tick.
     * 以松开使用键结束的蓄力所用的 {@link #sharpened}：自前摇之前 {@link #RELEASE_TOLERANCE_TICKS} 刻起算完成，但不早于按住的
     * 第一刻。
     */
    public static boolean sharpenedAtRelease(int useTicks, int windupTicks) {
        return windupTicks > 0 && useTicks >= Math.max(1, windupTicks - RELEASE_TOLERANCE_TICKS);
    }

    /**
     * Whether a completed charge raises the blade: once per item use ({@code chargeSpent} is set by the charge that
     * already did), never while a stance is running, and never for a holder who is always ready.
     * 蓄力完成后是否举起刀：每次使用只生效一次（已生效的蓄力会置位 {@code chargeSpent}），已处于架势时不生效，对随时可刺的
     * 持有者也不生效。
     */
    public static boolean raises(boolean sharpened, boolean chargeSpent, boolean inStance, boolean alwaysReady) {
        return sharpened && !chargeSpent && !inStance && !alwaysReady;
    }

    /**
     * Whether a press of the use key sharpens the blade at once, for a holder whose weapon needs no windup
     * ({@code instant}, {@link BladeProfile#sharpensInstantly}): the press itself raises the stance, under the
     * conditions a completed charge would ({@code maySharpen}), never while a stance already runs, never with the
     * blade cooling down and never while the holder's weapon action is blocked. Such a holder still stabs only from
     * the stance: outside it the left-click is the plain click.
     * 按下使用键是否立刻磨好刀——针对武器无需前摇的持有者（{@code instant}，{@link BladeProfile#sharpensInstantly}）：按键本身即
     * 举起架势，条件与蓄力完成时相同（{@code maySharpen}），已处于架势时不生效，刀在冷却中时不生效，持有者的武器动作被禁用时
     * 也不生效。这类持有者同样只能在架势中刺出：架势之外的左键仍是普通左键。
     */
    public static boolean sharpensAtOnce(boolean instant, boolean maySharpen, boolean inStance, boolean coolingDown,
                                         boolean actionBlocked) {
        return instant && maySharpen && !inStance && !coolingDown && !actionBlocked;
    }

    /**
     * Which hand the blade mechanic reads (owner, 2026-12-01: the blade rule takes the off hand too): the off hand
     * only when it holds a blade and the main hand holds none. With a blade in each hand the main hand wins, as
     * vanilla tries the main hand's use first; with none the answer is the main hand, so that every caller that
     * reads "the blade" finds nothing there, as before. Sharpening, the stance, its stab and its end all ask this
     * one rule ({@code BladeStance.bladeHand}).
     * 刀刃机制读取哪只手（所有者，2026-12-01：刀规则同样接入副手）：只有副手持刀且主手不持刀时才读副手。两只手都持刀时主手优先，
     * 与原版先尝试主手使用的顺序一致；都不持刀时答案为主手，因此读取“这把刀”的调用方在那里什么也找不到，与以往相同。磨刀、架势、
     * 架势中的刺击及其结束都只问这一条规则（{@code BladeStance.bladeHand}）。
     */
    public static boolean wieldsInOffHand(boolean mainHoldsBlade, boolean offHoldsBlade) {
        return !mainHoldsBlade && offHoldsBlade;
    }

    /**
     * Whether a running stance goes on: the body-health system is on, the holder still wields the blade in the round
     * (playing and alive, or the weapon's own rule, {@code BladeProfile.mayWield}), the
     * blade it was raised with is still in the hand it was raised in and that hand is still the one the mechanic
     * reads ({@code holdsBlade}; a hand swap moves it out, and a blade put into the main hand ends a stance of the
     * off hand), a main-hand blade is still in the hotbar slot it was raised from ({@code sameSlot}, always true for
     * the off hand), and it is not cooling down.
     * 进行中的架势是否继续：部位血量系统开启、持有者仍在对局中持用这把刀（在局中存活，或武器自身的规则，
     * {@code BladeProfile.mayWield}）、举起时所用的刀仍在举起它的那只手中且那只手仍是机制读取的手（{@code holdsBlade}；换手会把刀
     * 移走，而主手拿起一把刀会结束副手的架势）、主手的刀仍在原来的快捷栏格（{@code sameSlot}，副手恒为真）、并且没有进入冷却。
     */
    public static boolean keepsStance(boolean healthMode, boolean playingAndAlive, boolean holdsBlade,
                                      boolean sameSlot, boolean coolingDown) {
        return healthMode && playingAndAlive && holdsBlade && sameSlot && !coolingDown;
    }

    /**
     * Whether a stab at a victim the pool covers is accepted: the blade is in the hand that stabs (for a stance, the
     * hand it was raised in) and not cooling down,
     * the holder is in the stance or always ready, and has not stabbed in this server tick yet.
     * 刺向血量池覆盖的受害者的一刺是否被接受：刀在出刺的那只手中（架势须为举起它的那只手）且未在冷却、持有者处于架势或随时可刺，
     * 并且本服务端刻内尚未刺过。
     */
    public static boolean acceptsStab(boolean holdsBlade, boolean coolingDown, boolean inStance, boolean alwaysReady,
                                      boolean struckThisTick) {
        return holdsBlade && !coolingDown && (inStance || alwaysReady) && !struckThisTick;
    }

    /**
     * Whether a blow costs what a kill costs (the weapon's cooldown, a counted use, the stance): always where the
     * pool did not apply and the weapon killed as it always did; where it applied, only for a blow whose kill ran or
     * which a shield absorbed whole ({@code lethalOrAbsorbed}; owner, 2026-11-30).
     * 一击是否要付出击杀的代价（武器冷却、计次、架势）：血量池不适用、武器照旧直接击杀时总是如此；血量池适用时，只有执行了击杀
     * 或被护盾整个吸收的一击才是（{@code lethalOrAbsorbed}；所有者，2026-11-30）。
     */
    public static boolean costsAKill(boolean poolApplied, boolean lethalOrAbsorbed) {
        return !poolApplied || lethalOrAbsorbed;
    }

    /** The stance ticks left after one more server tick. / 再过一个服务端刻后剩余的架势刻数。 */
    public static int tickDown(int ticksLeft) {
        return Math.max(0, ticksLeft - 1);
    }
}
