package dev.caecorthus.sparkdlc.health;

import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * What became of one hit on the body-health pool ({@link BodyDamageService#land}); every entry point that deals body
 * damage returns it. Exactly one value per hit:
 * <ul>
 *     <li>{@link #VOIDED}: nothing happened and nothing was stopped by a shield. An immunity said the hit does
 *     nothing ({@link BodyHitAnswer#voided()}), or the victim is not there to be hit (a spectator), or the hit
 *     carried no damage (also after a rule scaled it down to nothing). The pool, the armour and every shield are as
 *     they were.</li>
 *     <li>{@link #ABSORBED}: a shield took the whole hit in the victim's place and paid for it
 *     ({@link BodyHitAnswer#absorbed()} with no pierce left, or {@link BodyHitAnswer#blocked()}). The pool and the
 *     armour are as they were.</li>
 *     <li>{@link #WOUNDED}: the hit was written to the pool, armour wore, the victim lives and no kill ran.</li>
 *     <li>{@link #LETHAL}: the hit left the pool lethal and the kill ran. What the kill did is not said here: the
 *     death was committed, or something turned it into something else and restored the pool itself, or the victim
 *     was never in a round. For a kill the caller makes later ({@link BodyDamageService#KILL_LATER}) it means "this
 *     victim is yours to kill".</li>
 *     <li>{@link #KILL_TAKEN_BACK}: the hit left the pool lethal, the kill ran, and afterwards the victim was still
 *     playing and alive with the pool still lethal: something cancelled the kill. The pool was rolled back to what
 *     it was before this hit ("a blow that was cancelled did not happen"); the armour wear of the hit stays.</li>
 * </ul>
 * The owner's rule for weapons (2026-11-30) is {@link #costsAKill()}: a hit a shield absorbed costs the attacker
 * what a kill costs, exactly as a kill absorbed by a shield always did; a voided hit and a wound cost nothing. A
 * wound costs nothing then: when its victim later dies of the bleeding it caused, credited to the attacker, the
 * weapon pays what the kill would have cost at that death (owner 2026-12-02), which is why a weapon hands the
 * consequences it did not run to the body conditions ({@code health.condition.BodyConditions#whenVictimDies} /
 * {@code #whenKillIsPaid}) instead of dropping them.
 *
 * 部位血量池上一次受击的结果（{@link BodyDamageService#land}）；所有造成部位伤害的入口都返回它。每次受击恰好对应一个值：
 * <ul>
 *     <li>{@link #VOIDED}：什么都没有发生，也没有护盾挡下它。某项免疫表示这一击无效（{@link BodyHitAnswer#voided()}），或者
 *     受害者并不在场（旁观者），或者这一击不带任何伤害（包括被规则缩放到零的情况）。血量池、护甲与所有护盾保持原样。</li>
 *     <li>{@link #ABSORBED}：某个护盾替受害者承受了这一整击并为之付出代价（没有剩余穿透时的
 *     {@link BodyHitAnswer#absorbed()}，或 {@link BodyHitAnswer#blocked()}）。血量池与护甲保持原样。</li>
 *     <li>{@link #WOUNDED}：这一击已写入血量池，护甲有损耗，受害者存活，没有执行击杀。</li>
 *     <li>{@link #LETHAL}：这一击让血量池进入致死状态，击杀已执行。击杀的结局不在此说明：死亡已落定，或被某种机制转化为别的
 *     结果并自行恢复了血量池，或受害者根本不在对局中。对于由调用方稍后发起的击杀（{@link BodyDamageService#KILL_LATER}），
 *     它表示“这名受害者交给你来击杀”。</li>
 *     <li>{@link #KILL_TAKEN_BACK}：这一击让血量池进入致死状态，击杀已执行，而之后受害者仍在局中存活且血量池仍为致死状态：
 *     击杀被取消了。血量池已回滚到这一击之前的状态（“被取消的一击等于没有发生”）；这一击造成的护甲损耗保留。</li>
 * </ul>
 * 所有者为武器定下的规则（2026-11-30）即 {@link #costsAKill()}：被护盾吸收的一击让攻击者付出与一次击杀相同的代价，与以往
 * 击杀被护盾吸收时完全一样；无效的一击与未致死的伤害不付出任何代价。未致死的伤害只是当时不付出代价：其受害者之后因它引发的出血
 * 而死并记在攻击者名下时，武器在那次死亡时付出这次击杀本应付出的代价（所有者 2026-12-02）；因此武器把它没有执行的后果交给伤病
 * 状态（{@code health.condition.BodyConditions#whenVictimDies} / {@code #whenKillIsPaid}），而不是直接丢弃。
 */
public enum BodyHitOutcome {
    VOIDED,
    ABSORBED,
    WOUNDED,
    LETHAL,
    KILL_TAKEN_BACK;

    /**
     * Whether the hit left the pool lethal and therefore reached the kill: the kill callback ran (whatever became of
     * the death), or is the caller's to make ({@link BodyDamageService#KILL_LATER}). This is what the former
     * {@code boolean lethal} of the entry points said.
     * 这一击是否让血量池进入致死状态并因此走到了击杀：击杀回调已执行（无论死亡结局如何），或留给调用方发起
     * （{@link BodyDamageService#KILL_LATER}）。它就是各入口原先返回的 {@code boolean lethal}。
     */
    public boolean killRan() {
        return this == LETHAL || this == KILL_TAKEN_BACK;
    }

    /**
     * Whether the hit was written to the pool: the victim was struck, shows it, and worn armour wore. False for a
     * voided and for an absorbed hit, which left the victim untouched.
     * 这一击是否写入了血量池：受害者被击中、有受击表现，穿戴的护甲有损耗。无效与被吸收的一击为 false，受害者毫发无损。
     */
    public boolean landed() {
        return this == WOUNDED || killRan();
    }

    /**
     * Whether a weapon pays for this hit what it pays for a kill (its cooldown, a counted use, its stance): the kill
     * ran, or a shield absorbed the hit. Owner, 2026-11-30.
     * 武器是否要为这一击付出一次击杀的代价（冷却、计次、架势）：击杀已执行，或护盾吸收了这一击。所有者，2026-11-30。
     */
    public boolean costsAKill() {
        return this == ABSORBED || killRan();
    }

    /**
     * Whether the hit's {@code victim} really died of it: the kill ran ({@link #LETHAL}) and the victim is no longer
     * playing and alive. False for a kill that was taken back, for a death that was turned into something else and
     * restored the pool ("died and came back"), and for every hit that did not reach the kill. The owner's rule
     * (2026-11-30): what a weapon does "on a kill" (a friendly-fire punishment, a kill reward, a kill sound or
     * record) happens only when this is true; a wound or an absorbed hit does none of it. Ask it after the kill has
     * run: for a hit landed with {@link BodyDamageService#KILL_LATER} that is after the caller's own kill.
     * 这一击的 {@code victim} 是否真的因它而死：击杀已执行（{@link #LETHAL}）且受害者不再在局中存活。被取消的击杀、被转化为
     * 别的结果并恢复了血量池的死亡（“死而复返”）以及所有没走到击杀的受击均为 false。所有者的规则（2026-11-30）：武器“击杀时”
     * 做的事（误杀惩罚、击杀奖励、击杀音效或记录）只在此为 true 时发生；造成伤势或被吸收的受击一概不做。在击杀执行之后询问：
     * 以 {@link BodyDamageService#KILL_LATER} 落下的受击，要在调用方自己的击杀之后询问。
     */
    public boolean victimDied(ServerPlayerEntity victim) {
        return this == LETHAL && !GameFunctions.isPlayerPlayingAndAlive(victim);
    }
}
