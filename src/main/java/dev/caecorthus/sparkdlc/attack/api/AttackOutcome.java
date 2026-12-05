package dev.caecorthus.sparkdlc.attack.api;

import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * What became of one attack ({@link Attacks#strike}, the pool's {@code BodyDamageService.land}); exactly one value per
 * attack:
 * <ul>
 *     <li>{@link #VOIDED}: nothing happened and nothing was stopped by a shield. An immunity said the attack does
 *     nothing ({@link ProtectionAnswer#voided()}), or the victim is not there to be hit (a spectator), or the hit
 *     carried no damage (also after a rule scaled it down to nothing), or a classic strike never reached its kill.
 *     Every shield is as it was.</li>
 *     <li>{@link #ABSORBED}: a shield took the whole attack in the victim's place and paid for it
 *     ({@link ProtectionAnswer#absorbed()} with no pierce left, or {@link ProtectionAnswer#blocked()}).</li>
 *     <li>{@link #WOUNDED}: (pool only) the hit was written to the pool, armour wore, the victim lives and no kill
 *     ran. A classic attack is never {@code WOUNDED}.</li>
 *     <li>{@link #LETHAL}: the kill ran (on the pool: the hit left the pool lethal). What the kill did is not said
 *     here: the death was committed, or something turned it into something else, or the victim was never in a round.
 *     For a pool kill the caller makes later ({@code BodyDamageService.KILL_LATER}) it means "this victim is yours to
 *     kill".</li>
 *     <li>{@link #KILL_TAKEN_BACK}: (pool only) the kill ran and afterwards the victim was still playing and alive
 *     with the pool still lethal: something cancelled the kill, and the pool was rolled back.</li>
 * </ul>
 * The owner's rule for weapons (2026-11-30) is {@link #costsAKill()}: an attack a shield absorbed costs the attacker
 * what a kill costs; a voided attack and a wound cost nothing then, and a wound pays at a later bleed-out credited to
 * the attacker (owner 2026-12-02), which the consequences declared on the attack carry by themselves.
 *
 * 一次攻击的结果（{@link Attacks#strike}、血量池的 {@code BodyDamageService.land}）；每次攻击恰好一个值：{@link #VOIDED}（什么都
 * 没有发生，也没有护盾挡下它：免疫判其无效、受害者不在场（旁观者）、不带伤害（含被缩放到零），或原模式的出手从未走到击杀；
 * 护盾一概原样）；{@link #ABSORBED}（护盾替受害者承受了整次攻击并为之付出代价）；{@link #WOUNDED}（仅血量池：写入了血量池、
 * 护甲有损耗、受害者存活、没有执行击杀；原模式攻击从不为此值）；{@link #LETHAL}（击杀已执行，血量池上即这一击让血量池致死；
 * 击杀的结局不在此说明；由调用方稍后发起的击杀表示“交给你来击杀”）；{@link #KILL_TAKEN_BACK}（仅血量池：击杀执行后受害者仍
 * 在局中存活且血量池仍致死：击杀被取消，血量池已回滚）。所有者为武器定下的规则（2026-11-30）即 {@link #costsAKill()}：被护盾
 * 吸收的攻击让攻击者付出一次击杀的代价；无效的攻击与伤势当时不付出代价，伤势在之后记在攻击者名下的流血致死时付出（所有者
 * 2026-12-02），攻击上声明的后果会自行带过去。
 */
public enum AttackOutcome {
    VOIDED,
    ABSORBED,
    WOUNDED,
    LETHAL,
    KILL_TAKEN_BACK;

    /**
     * Whether the attack reached its kill: the kill ran (whatever became of the death), or is the caller's to make.
     * 这次攻击是否走到了击杀：击杀已执行（无论死亡结局如何），或留给调用方发起。
     */
    public boolean killRan() {
        return this == LETHAL || this == KILL_TAKEN_BACK;
    }

    /**
     * Whether the attack landed on the victim: a pool hit was written to the pool, or a kill ran. False for a voided
     * and for an absorbed attack, which left the victim untouched.
     * 这次攻击是否落到了受害者身上：血量池受击已写入血量池，或击杀已执行。无效与被吸收的攻击为 false，受害者毫发无损。
     */
    public boolean landed() {
        return this == WOUNDED || killRan();
    }

    /**
     * Whether a weapon pays for this attack what it pays for a kill (its cooldown, a counted use, its stance): the kill
     * ran, or a shield absorbed the attack. Owner, 2026-11-30.
     * 武器是否要为这次攻击付出一次击杀的代价（冷却、计次、架势）：击杀已执行，或护盾吸收了它。所有者，2026-11-30。
     */
    public boolean costsAKill() {
        return this == ABSORBED || killRan();
    }

    /**
     * Whether the attack's {@code victim} really died of it: the kill ran ({@link #LETHAL}) and the victim is no longer
     * playing and alive. False for a kill that was taken back, for a death that was turned into something else, and
     * for every attack that did not reach the kill. What a weapon does "on a kill" (a friendly-fire punishment, a kill
     * reward) happens only when this is true. Ask it after the kill has run.
     * 这次攻击的 {@code victim} 是否真的因它而死：击杀已执行（{@link #LETHAL}）且受害者不再在局中存活。被取消的击杀、被转化为
     * 别的结果的死亡以及所有没走到击杀的攻击均为 false。武器“击杀时”做的事（误杀惩罚、击杀奖励）只在此为 true 时发生。在击杀
     * 执行之后询问。
     */
    public boolean victimDied(ServerPlayerEntity victim) {
        return this == LETHAL && !GameFunctions.isPlayerPlayingAndAlive(victim);
    }
}
