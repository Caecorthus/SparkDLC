/*
 * Derived from StarRailExpress TomatoHeadRoleData (registerEvents) at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.tomatohead;

import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.item.tomato.TomatoRules;
import dev.doctor4t.wathe.api.event.AllowPlayerPunching;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * "任意玩家都可以左键把你击退" (owner 2026-12-09): in an ACTIVE round a living participant's left click on a living
 * Tomato Head knocks it back, {@link TomatoHeadRules#PUNCH_KNOCKBACK} horizontally away from the attacker, at most
 * once per attacker in {@link TomatoHeadRules#PUNCH_GATE_TICKS}. No damage, in either damage mode: this is no attack.
 *
 * <p>Wathe seam: Wathe wraps {@code PlayerEntity.attack} and lets a click on a player through only for a creative
 * attacker, its knife, or an item an {@code AllowPlayerPunching} listener allows; every other click does nothing. The
 * knockback takes exactly the clicks that would do nothing ({@link TomatoHeadRules#punchKnocksBack}): a default-phase
 * {@link AttackEntityCallback} listener registered with the role, after every weapon's own listener and after the
 * lock phases (a stunned, dazed, controlled or tomato-form attacker never reaches it), which answers SUCCESS on the
 * server so the refused vanilla attack is not even called. A click with a weapon (an item Wathe lets through, or one
 * carrying its own main-hand attack damage: bat, blades, tomahawk ...) passes and stays that weapon's. The attacker's
 * item is read, never anyone's role but the victim's. Works on a Tomato Head in tomato form too.</p>
 * “任意玩家都可以左键把你击退”（所有者 2026-12-09）：ACTIVE 回合中，存活参与者对存活特码头的左键会将其击退，水平方向背离攻击者，
 * 强度 {@link TomatoHeadRules#PUNCH_KNOCKBACK}，每名攻击者每 {@link TomatoHeadRules#PUNCH_GATE_TICKS} 刻至多一次。两种伤害模式下
 * 都不造成伤害：这不是攻击。
 *
 * <p>Wathe 接缝：Wathe 包装了 {@code PlayerEntity.attack}，只有创造模式攻击者、它的小刀或被 {@code AllowPlayerPunching} 监听器放行
 * 的物品才能对玩家点击生效；其余点击什么也不做。击退恰好接管这些本来无效的点击（{@link TomatoHeadRules#punchKnocksBack}）：随职业
 * 注册的默认阶段 {@link AttackEntityCallback} 监听器，排在所有武器自己的监听器与各锁阶段之后（被眩晕、晕眩、控制或处于西红柿形态的
 * 攻击者到不了这里），在服务端返回 SUCCESS，于是那次本会被拒绝的原版攻击根本不会被调用。持武器的点击（被 Wathe 放行的物品，或自带
 * 主手攻击伤害的物品：球棒、各类刀、战斧……）直接放行，仍归该武器。读取的是攻击者的物品，除受害者外不读任何人的职业。对处于西红柿
 * 形态的特码头同样有效。</p>
 */
public final class TomatoHeadPunchService {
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
        AttackEntityCallback.EVENT.register((attacker, world, hand, entity, hitResult) ->
                punch(attacker, world, entity) ? ActionResult.SUCCESS : ActionResult.PASS);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> NEXT_PUNCH.clear());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> NEXT_PUNCH.clear());
    }

    /**
     * Server only: knocks {@code target} back when {@code attacker}'s left click is the Tomato Head knockback; true
     * when it did. / 仅服务端：当 {@code attacker} 的左键属于特码头击退时击退 {@code target}；击退发生时返回 true。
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
        Long next = NEXT_PUNCH.get(attacker.getUuid());
        ItemStack held = attacker.getMainHandStack();
        if (!TomatoHeadRules.punchKnocksBack(true,
                game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE,
                TomatoRules.PARTICIPANT.test(serverAttacker),
                TomatoRules.PARTICIPANT.test(victim),
                attacker == victim,
                attacker.isCreative() || held.isOf(WatheItems.KNIFE)
                        || AllowPlayerPunching.EVENT.invoker().allowPunching(attacker, victim),
                heldItemAttacks(held),
                next == null || now >= next)) {
            return false;
        }
        NEXT_PUNCH.put(attacker.getUuid(), now + TomatoHeadRules.PUNCH_GATE_TICKS);
        double dx = victim.getX() - attacker.getX();
        double dz = victim.getZ() - attacker.getZ();
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 1.0E-4) {
            // On top of each other: along the attacker's look. / 两人重叠：沿攻击者的朝向。
            float yaw = attacker.getYaw() * MathHelper.RADIANS_PER_DEGREE;
            dx = -MathHelper.sin(yaw);
            dz = MathHelper.cos(yaw);
            length = 1.0;
        }
        // takeKnockback pushes against the direction it is given. / takeKnockback 沿所给方向的反方向推。
        victim.takeKnockback(TomatoHeadRules.PUNCH_KNOCKBACK, -dx / length, -dz / length);
        victim.velocityModified = true;
        return true;
    }

    /**
     * Whether {@code held} has a melee attack of its own: it carries a main-hand attack-damage modifier (every melee
     * weapon of the mod and of Wathe does, {@code health.MeleeAttackDamage}), so its click is the weapon's.
     * {@code held} 是否自带近战攻击：带有主手攻击伤害修饰符（本模组与 Wathe 的每件近战武器都有，见
     * {@code health.MeleeAttackDamage}），因此这次点击归该武器。
     */
    static boolean heldItemAttacks(ItemStack held) {
        return !held.isEmpty() && MeleeAttackDamage.of(held) != MeleeAttackDamage.of(ItemStack.EMPTY);
    }
}
