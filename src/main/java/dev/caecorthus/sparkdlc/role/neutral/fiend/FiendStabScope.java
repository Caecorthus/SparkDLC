package dev.caecorthus.sparkdlc.role.neutral.fiend;

import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Marks a hand-held knife stab (D5). Every hand-held stab resolves inside Wathe's {@code KnifeStabPayload} receiver:
 * Wathe's charged stab, the NoellesRoles Scavenger, and the Veteran, Silencer and Coroner HEAD handlers.
 * The main hand cannot prove it, because the Veteran's last stab removes the knife before {@code killPlayer}, and the
 * Black Raven feather-mark {@code wathe:knife_stab} runs from a server tick outside any receiver. Server thread only;
 * scoped only while the payload targets a Fiend.
 * 标记手持刀刺击（D5）。所有手持刺击都在 Wathe 的 {@code KnifeStabPayload} 接收器内结算：Wathe 蓄力刺、NoellesRoles
 * 拾荒者，以及老兵、沉默者、验尸官的 HEAD 处理器。主手无法证明这一点：老兵的最后一刺会在
 * {@code killPlayer} 前移除刀，而黑羽鸦羽毛标记的 {@code wathe:knife_stab} 由服务端刻触发、不在任何接收器内。
 * 仅服务端线程；只在数据包目标为魔人时建立作用域。
 */
public final class FiendStabScope {
    private static final ThreadLocal<UUID> STABBER = new ThreadLocal<>();

    private FiendStabScope() {
    }

    /**
     * Called only by {@code KnifeStabPayloadFiendStabScopeMixin}: runs the receiver exactly once, scoped when the target
     * is a Fiend. / 仅由 {@code KnifeStabPayloadFiendStabScopeMixin} 调用：恰好执行一次接收器，目标为魔人时建立作用域。
     */
    public static void runStab(ServerPlayerEntity attacker, int targetId, Runnable receiver) {
        Entity target = attacker.getServerWorld().getEntityById(targetId);
        if (!(target instanceof PlayerEntity victim) || !FiendParticipation.isFiend(victim)) {
            receiver.run();
            return;
        }
        UUID previous = STABBER.get();
        STABBER.set(attacker.getUuid());
        try {
            receiver.run();
        } finally {
            if (previous == null) {
                STABBER.remove();
            } else {
                STABBER.set(previous);
            }
        }
    }

    /** Whether this killer is resolving a hand-held knife stab right now. / 该击杀者当前是否正在结算手持刀刺击。 */
    public static boolean isStabbing(@Nullable PlayerEntity killer) {
        return killer != null && killer.getUuid().equals(STABBER.get());
    }

    /**
     * Whether {@code hit} is the plain click of a Wathe knife in health mode: a melee attack of the killer's own hand
     * ({@code player_attack}, the killer is both attacker and direct source) with the knife in the main hand, which
     * is what the blade's plain-click rule takes as a knife hit. The click is a vanilla attack and never passes
     * through the stab receiver, so the scope above cannot see it.
     * {@code hit} 是否为血量模式下 Wathe 小刀的普通左键：凶手亲手发起的近战攻击（{@code player_attack}，凶手同时是攻击者与直接
     * 来源），主手持小刀，即刀刃的普通左键规则认作刀击的那种攻击。左键是原版攻击，从不经过刺击接收器，因此上方的作用域看不到它。
     */
    public static boolean isKnifeClick(BodyHit hit) {
        ServerPlayerEntity killer = hit.killer();
        DamageSource source = hit.source();
        return killer != null && source.isOf(DamageTypes.PLAYER_ATTACK) && source.getAttacker() == killer
                && source.getSource() == killer && killer.getMainHandStack().isOf(WatheItems.KNIFE);
    }
}
