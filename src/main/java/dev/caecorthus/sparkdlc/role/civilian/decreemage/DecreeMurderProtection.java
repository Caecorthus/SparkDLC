/*
 * Derived from StarRailExpress DecreeService (the ALLOW_KILL_AFTER_ATTRIBUTION listener and isDelayedDamage) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.item.tofana.TofanaRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.Set;

/**
 * 禁止杀人 ("阻止受约束者杀人。若此前玩家已经受到中毒、流血与延迟伤害则死亡不会被阻挡"): an immunity that voids every
 * attack whose answering player ({@link Attack#killer()}) is bound by a 禁止杀人 domain when the attack lands, whatever
 * the weapon, the victim and the damage mode (in health mode the hit is voided before it reaches the pool, so it does
 * not wound either). It reads where the attacker stands, never a role, and nothing of the victim: a victim inside the
 * domain still dies to an attacker outside it. It passes, so the death is not stopped:
 * <ul>
 *     <li>an attack nobody answers for, or the victim's own;</li>
 *     <li>a forced attack and a trait-terminal reason (the deaths of a rule: timeouts, penalties, curses that settle);</li>
 *     <li>harm set up earlier that only settles now ({@link #DELAYED_REASONS}): poison, a bleed-out, the Tofana
 *     backlash, fused and timed explosives, burning areas, placed traps, curses and drains.</li>
 * </ul>
 * Judged when the attack lands: a bullet, a thrown blade or a Charon's held kill replayed later is voided when its
 * attacker stands in the domain at that moment, and lands when the attacker has left it or the domain has ended, no
 * matter where the attacker stood when it was fired. The last immunity of the registry (after the Barbarian's wild
 * guard, before the medical resistance); its classic hook is a KillPlayer.BEFORE listener of the roles' step registered
 * after the Barbarian's, the last line of {@code DecreeMageFeatureService}. With a two-mode parity fixture.
 *
 * “禁止杀人”（“阻止受约束者杀人。若此前玩家已经受到中毒、流血与延迟伤害则死亡不会被阻挡”）：一项免疫。攻击落下时，为它负责的玩家
 * （{@link Attack#killer()}）若被“禁止杀人”领域约束，这次攻击即判无效，不论武器、受害者与伤害模式（血量模式下这一击在进入血量池之前
 * 就被判无效，因此也不会造成伤势）。它读取攻击者所处的位置，从不读取职业，也不读取受害者的任何状态：身处领域内的受害者仍会死于领域
 * 外的攻击者。下列情况放行，死亡不被阻止：无人负责的攻击或受害者自己造成的；强制攻击与词条终结死因（规则造成的死亡：超时、惩罚、
 * 到期结算的诅咒）；此前已经种下、此刻才结算的伤害（{@link #DELAYED_REASONS}）：中毒、失血、托法娜反噬、带引信或定时的爆炸物、燃烧
 * 区域、已放置的陷阱、诅咒与吸取。判定时机是攻击落下之时：子弹、掷出的刀或卡戎扣住后重放的击杀，若其攻击者此刻站在领域内即无效，
 * 若攻击者已离开或领域已结束则照常落下，与出手时站在哪里无关。它是登记表中的最后一项免疫（在野人的野性抵挡之后、医疗抗性之前）；
 * 其原模式钩子是职业步骤中、在野人之后注册的 KillPlayer.BEFORE 监听，即 {@code DecreeMageFeatureService} 的最后一行。有双模式对照夹具。
 */
public final class DecreeMurderProtection {
    /** The protection id; not saved, not on the wire. / 保护 id；不保存，也不上线路。 */
    public static final Identifier PROTECTION = SparkDLC.id("decree_no_killing");

    /**
     * The reasons of harm that was set up before it kills (StarRailExpress' {@code isDelayedDamage}, which matches
     * "poison", "bleed", "burn", "fire_tick", "c4_explosion", "grenade", "infection", "curse", "delayed" in the reason's
     * path), listed one by one for this mod. A new reason of that kind is added here.
     * <ul>
     *     <li>{@code wathe:poison}: Wathe poison and everything that poisons with it (the poison needle, the poison
     *     gas, the Hunter's trap);</li>
     *     <li>{@code sparkdlc:bleed_out}: a wound that bleeds out in health mode;</li>
     *     <li>{@code sparkdlc:tofana_elixir}: the Tofana backlash;</li>
     *     <li>{@code wathe:grenade}: Wathe's grenade and the M67 (thrown first, exploding later);</li>
     *     <li>{@code noellesroles:bomb}: the timed bomb; {@code sparkdlc:drone_explosion}: the bomb drone, which
     *     passed the timed bomb's reason until 2026-12-14 and keeps passing this rule as it did;</li>
     *     <li>{@code sparkdlc:incendiary_grenade}, {@code sparkdlc:apprentice_fire_field}: burning in an area laid
     *     earlier;</li>
     *     <li>{@code sparkdlc:mischief_pencil}: a placed trap;</li>
     *     <li>{@code noellesroles:voodoo}: the Voodoo's curse; {@code sparkdlc:sack_ghost_parasite}: the Parasite art
     *     that drained its victim; {@code noellesroles:digested}: a swallowed player digested at the end;</li>
     *     <li>{@code noellesroles:bodyguard_sacrifice}: a Bodyguard dying in place of the player they guard. Not a
     *     new attack but where an attack this rule already let through ends; voiding it would save both.</li>
     * </ul>
     * 在致死之前就已种下的伤害的死因（StarRailExpress 的 {@code isDelayedDamage} 按死因路径匹配 "poison"、"bleed"、"burn"、
     * "fire_tick"、"c4_explosion"、"grenade"、"infection"、"curse"、"delayed"），在本模组中逐一列出；新增此类死因须加在这里。
     * {@code wathe:poison}：Wathe 的毒及一切以它下毒的东西（毒针、毒气、猎人陷阱）；{@code sparkdlc:bleed_out}：血量模式下
     * 伤口失血致死；{@code sparkdlc:tofana_elixir}：托法娜反噬；{@code wathe:grenade}：Wathe 手雷与 M67（先投出、后爆炸）；
     * {@code noellesroles:bomb}：定时炸弹；{@code sparkdlc:drone_explosion}：炸弹无人机，它在 2026-12-14 之前沿用定时炸弹的死因，
     * 并照旧放行；{@code sparkdlc:incendiary_grenade}、
     * {@code sparkdlc:apprentice_fire_field}：在此前铺下的区域中燃烧；{@code sparkdlc:mischief_pencil}：已放置的陷阱；
     * {@code noellesroles:voodoo}：巫毒的诅咒；{@code sparkdlc:sack_ghost_parasite}：把受害者吸干的寄生诡物；
     * {@code noellesroles:digested}：被吞下的玩家在结束时被消化；{@code noellesroles:bodyguard_sacrifice}：保镖替被保护者而死——
     * 它不是新的攻击，而是一次已被本规则放行的攻击的落点，判它无效会让两人都活下来。
     */
    public static final Set<Identifier> DELAYED_REASONS = Set.of(
            GameConstants.DeathReasons.POISON,
            SparkDlcDeathReasons.BLEED_OUT,
            TofanaRules.DEATH_REASON_ID,
            GameConstants.DeathReasons.GRENADE,
            Identifier.of("noellesroles", "bomb"),
            SparkDlcDeathReasons.DRONE_EXPLOSION,
            SparkDlcDeathReasons.INCENDIARY_GRENADE,
            SparkDlcDeathReasons.APPRENTICE_FIRE_FIELD,
            SparkDlcDeathReasons.MISCHIEF_PENCIL,
            Identifier.of("noellesroles", "voodoo"),
            SparkDlcDeathReasons.SACK_GHOST_PARASITE,
            Identifier.of("noellesroles", "digested"),
            Identifier.of("noellesroles", "bodyguard_sacrifice"));

    private DecreeMurderProtection() {
    }

    /** The rule (see the class comment). / 规则（见类注释）。 */
    public static ProtectionAnswer answer(Attack attack) {
        ServerPlayerEntity attacker = attack.killer();
        if (attacker == null || attacker == attack.victim() || !Decrees.isRestricted(attacker, Decree.MURDER)) {
            return ProtectionAnswer.pass();
        }
        Identifier reason = attack.deathReason();
        if (!voids(attack.forced(), SparkTraitsApi.isTerminalDeathReason(reason), isDelayed(reason))) {
            return ProtectionAnswer.pass();
        }
        Decrees.notifyBlocked(attacker);
        return ProtectionAnswer.voided();
    }

    /** Whether the reason is harm set up earlier ({@link #DELAYED_REASONS}). / 该死因是否属于此前已种下的伤害。 */
    public static boolean isDelayed(Identifier reason) {
        return reason != null && DELAYED_REASONS.contains(reason);
    }

    /**
     * Pure decision for an attack of a bound attacker on another player: whether it is voided.
     * 被约束的攻击者对另一名玩家的攻击的纯判定：是否判为无效。
     */
    public static boolean voids(boolean forced, boolean terminalReason, boolean delayedReason) {
        return !forced && !terminalReason && !delayedReason;
    }
}
