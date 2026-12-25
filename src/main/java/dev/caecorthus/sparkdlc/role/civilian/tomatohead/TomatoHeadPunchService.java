/*
 * Derived from StarRailExpress TomatoHeadRoleData (registerEvents) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.event.RoundStateReset;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.health.VanillaHit;
import dev.caecorthus.sparkdlc.item.InnocentKillPunishment;
import dev.caecorthus.sparkdlc.item.firepoker.FirePokerFallAttributionService;
import dev.caecorthus.sparkdlc.item.tomato.TomatoRules;
import dev.doctor4t.wathe.api.event.AllowPlayerPunching;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * "任意玩家都可以左键把你击退" (owner 2026-12-09): in an ACTIVE round a living participant's left click on a living
 * Tomato Head knocks it back, {@link TomatoHeadRules#PUNCH_KNOCKBACK} horizontally away from the attacker, at most
 * once per attacker in {@link TomatoHeadRules#PUNCH_GATE_TICKS}. Vanilla decides the victim's hurt cooldown and
 * whether to knock back. The body pool takes the same hit through {@link VanillaHit}.
 *
 * <p>Wathe seam: Wathe wraps {@code PlayerEntity.attack} and lets a click on a player through only for a creative
 * attacker, its knife, or an item an {@code AllowPlayerPunching} listener allows; every other click does nothing. The
 * knockback takes exactly the clicks that would do nothing ({@link TomatoHeadRules#punchKnocksBack}): an
 * {@link AttackEntityCallback} listener in a phase of its own, {@link #PUNCH_PHASE}, ordered after Fabric's default
 * phase. Registration order decides nothing: every default-phase listener (each weapon's own, wherever in start-up it
 * registers; the Rival Longblade registers after the roles and carries no attack damage) and every lock phase before
 * it (a stunned, dazed, controlled or tomato-form attacker) has answered first, and the knockback only sees a click
 * all of them passed. It then answers SUCCESS on the server so the refused vanilla attack is not even called. A second
 * net for a weapon with no listener of its own: a click with an item Wathe lets through, or one carrying its own
 * main-hand attack damage (bat, blades, tomahawk ...), passes and stays that weapon's. The attacker's item is read,
 * never anyone's role but the victim's. Works on a Tomato Head in tomato form too.</p>
 * “任意玩家都可以左键把你击退”（所有者 2026-12-09）：ACTIVE 回合中，存活参与者对存活特码头的左键会将其击退，水平方向背离攻击者，
 * 强度 {@link TomatoHeadRules#PUNCH_KNOCKBACK}，每名攻击者每 {@link TomatoHeadRules#PUNCH_GATE_TICKS} 刻至多一次。
 * 受击间隔和是否击退由原版决定，部位血量池经 {@link VanillaHit} 结算同一击。
 *
 * <p>Wathe 接缝：Wathe 包装了 {@code PlayerEntity.attack}，只有创造模式攻击者、它的小刀或被 {@code AllowPlayerPunching} 监听器放行
 * 的物品才能对玩家点击生效；其余点击什么也不做。击退恰好接管这些本来无效的点击（{@link TomatoHeadRules#punchKnocksBack}）：
 * {@link AttackEntityCallback} 监听器位于自己的阶段 {@link #PUNCH_PHASE}，排在 Fabric 默认阶段之后。注册顺序不起任何作用：所有默认
 * 阶段的监听器（各武器自己的监听器，无论它在启动流程的何处注册；对立长刀在职业之后注册且不带攻击伤害）以及更早的各锁阶段（被眩晕、
 * 晕眩、控制或处于西红柿形态的攻击者）都已先行作答，击退只会看到它们全部放行的点击。随后它在服务端返回 SUCCESS，于是那次本会被拒绝
 * 的原版攻击根本不会被调用。针对没有自己监听器的武器还有第二道网：持有被 Wathe 放行的物品，或自带主手攻击伤害的物品（球棒、各类刀、
 * 战斧……）的点击直接放行，仍归该武器。读取的是攻击者的物品，除受害者外不读任何人的职业。对处于西红柿形态的特码头同样有效。</p>
 */
public final class TomatoHeadPunchService {
    /**
     * The knockback's own {@link AttackEntityCallback} phase, after {@link Event#DEFAULT_PHASE}: the last word on a
     * click nothing else took. / 击退自己的 {@link AttackEntityCallback} 阶段，位于 {@link Event#DEFAULT_PHASE} 之后：
     * 只对没有任何其他监听器接管的点击作最后回答。
     */
    public static final Identifier PUNCH_PHASE = SparkDLC.id("tomato_head_punch");
    /** Attacker → the first world tick it may knock back again; server thread. / 攻击者 → 可再次击退的最早世界刻；仅服务端线程。 */
    private static final Map<UUID, Long> NEXT_PUNCH = new HashMap<>();
    private static boolean registered;

    private TomatoHeadPunchService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        AttackEntityCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, PUNCH_PHASE);
        AttackEntityCallback.EVENT.register(PUNCH_PHASE, (attacker, world, hand, entity, hitResult) ->
                punch(attacker, world, entity) ? ActionResult.SUCCESS : ActionResult.PASS);
        BodyDamageService.registerVanillaHitRule((victim, source) ->
                source instanceof Punch punch && punch.victim == victim ? punch : null);
        RoundStateReset.registerEndAndStop(NEXT_PUNCH::clear);
    }

    /**
     * True when vanilla accepted the punch, including a damage difference without a shove.
     * 原版受理这一拳时返回 true，包括只补伤害差额而不击退的情况。
     */
    public static boolean punch(PlayerEntity attacker, World world, Entity target) {
        if (world.isClient() || !(attacker instanceof ServerPlayerEntity serverAttacker)
                || !(target instanceof ServerPlayerEntity victim)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!TomatoHeadRules.isTomatoHead(game.getRole(victim))) {
            return false;
        }
        long now = world.getTime();
        ItemStack held = attacker.getMainHandStack();
        if (!TomatoHeadRules.punchKnocksBack(true,
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                TomatoRules.PARTICIPANT.test(serverAttacker),
                TomatoRules.PARTICIPANT.test(victim),
                attacker == victim,
                attacker.isCreative() || held.isOf(WatheItems.KNIFE)
                        || AllowPlayerPunching.EVENT.invoker().allowPunching(attacker, victim),
                heldItemAttacks(held),
                now >= NEXT_PUNCH.getOrDefault(attacker.getUuid(), 0L))) {
            return false;
        }
        Punch punch = new Punch(serverAttacker, victim);
        if (!victim.damage(punch, punch.amount())) {
            return false;
        }
        NEXT_PUNCH.put(attacker.getUuid(), now + TomatoHeadRules.PUNCH_GATE_TICKS);
        if (punch.knockedBack && GameFunctions.isPlayerPlayingAndAlive(victim)) {
            // AIR identifies the bare punch even with bread in hand; a later weapon push replaces it.
            // 手持面包也算空手，用 AIR 标记这一拳；后续武器推击会覆盖这次归因。
            FirePokerFallAttributionService.recordPush(serverAttacker, victim, Items.AIR);
        }
        return true;
    }

    /** Only vanilla's knockback branch gives a punch fall credit. / 只有进入原版击退分支的拳击才记录坠车归因。 */
    public static double knockbackStrength(DamageSource source, double vanilla) {
        if (source instanceof Punch punch) {
            punch.knockedBack = true;
            return TomatoHeadRules.PUNCH_KNOCKBACK;
        }
        return vanilla;
    }

    /** A player attack scoped to this click, not every melee hit against a Tomato Head.
     * 只标记这次点击的玩家攻击，不影响其他打向特码头的近战攻击。 */
    private static final class Punch extends DamageSource implements VanillaHit {
        private final ServerPlayerEntity attacker;
        private final ServerPlayerEntity victim;
        private boolean knockedBack;

        private Punch(ServerPlayerEntity attacker, ServerPlayerEntity victim) {
            super(attacker.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(DamageTypes.PLAYER_ATTACK), attacker);
            this.attacker = attacker;
            this.victim = victim;
        }

        @Override
        public float amount() {
            return MeleeAttackDamage.BARE_HAND;
        }

        @Override
        public Identifier deathReason() {
            return GameConstants.DeathReasons.VANILLA_DEATH;
        }

        @Override
        public void declare(BodyHit.Builder blow) {
            blow.withoutWeapon().whenVictimDies(InnocentKillPunishment.before(attacker, victim));
        }
    }

    /**
     * Whether {@code held} has a melee attack of its own: it carries a main-hand attack-damage modifier
     * ({@code health.MeleeAttackDamage}), so its click is the weapon's. Not every melee weapon does (the Rival
     * Longblade has none and answers in its own listener, which the phase lets go first); this is the second net.
     * {@code held} 是否自带近战攻击：带有主手攻击伤害修饰符（见 {@code health.MeleeAttackDamage}），因此这次点击归该武器。并非每件
     * 近战武器都有（对立长刀没有，它在自己的监听器中作答，阶段顺序保证其先行）；这里是第二道网。
     */
    public static boolean heldItemAttacks(ItemStack held) {
        return !held.isEmpty() && MeleeAttackDamage.of(held) != MeleeAttackDamage.of(ItemStack.EMPTY);
    }
}
