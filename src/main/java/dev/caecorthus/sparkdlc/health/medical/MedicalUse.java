package dev.caecorthus.sparkdlc.health.medical;

import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * What medical use a player is in the middle of, read the same way on both sides (owner 2026-12-01): the hold of a
 * timed item or a medkit in the hand is the vanilla item use ({@link #heldKind}), a use started on the inventory
 * portrait is the session the server syncs ({@link #sessionKind}, {@link MedicalUseComponent}). Nothing is stored
 * here, so nothing can be left behind: when the use or the session is gone, so is everything derived from it.
 *
 * <p><b>The surgery root</b> ({@link #rooted}). While a surgery kit ({@link MedicalRules#roots}) is being applied by
 * either route its user cannot walk, sprint or jump; looking around and every other action stay free. It is the Hunter
 * trap's root seam, {@code PlayerEntity.travel} with no movement input on the server and on the owner's client
 * ({@code mixin.health.medical.PlayerEntityMedicalRootMixin}, which also stops the momentum the player had, refuses
 * the jump and clears the sprint), so a push from outside (knockback, an explosion) still moves the player as it does
 * a trapped one; the owner's client also drops the movement keys' input
 * ({@code client.mixin.health.medical.ClientPlayerEntityMedicalRootMixin}). The owner's client knows a hand use at
 * once (it starts the item use itself) and an inventory use when the sync arrives; the open screen has taken the
 * movement keys away long before that, unless an inventory-walk mod lets them through for that moment. A skill that
 * moves its own user (a dash, a grappling hook) is refused while the root holds: those skills ask
 * {@code role.SelfMovementRoot}, which asks this.</p>
 *
 * 玩家正在进行哪一种医疗使用，两端以相同方式读取（所有者 2026-12-01）：手持计时物品或急救包的按住就是原版的物品使用
 * （{@link #heldKind}），在背包肖像上开始的使用是服务端同步的会话（{@link #sessionKind}、{@link MedicalUseComponent}）。这里不保存
 * 任何状态，因此不会有残留：使用或会话结束，由它推得的一切也随之结束。
 *
 * <p><b>手术的禁锢</b>（{@link #rooted}）。无论以哪种方式使用手术包（{@link MedicalRules#roots}），使用期间使用者都不能行走、疾跑或
 * 跳跃；转动视角与其他操作不受影响。它沿用猎人捕兽夹禁锢的接缝：服务端与本人客户端上的 {@code PlayerEntity.travel} 不接受移动输入
 * （{@code mixin.health.medical.PlayerEntityMedicalRootMixin}，它还会止住玩家已有的惯性、拒绝跳跃并清除疾跑），因此外力（击退、爆炸）
 * 仍会像推动被夹住的玩家那样推动他；本人客户端还会丢弃移动键的输入
 * （{@code client.mixin.health.medical.ClientPlayerEntityMedicalRootMixin}）。本人客户端对手持使用立即知情（物品使用由它自己开始），
 * 对背包使用则在同步到达时知情——打开的界面在此之前早已拿走了移动键，除非有背包行走模组在这一瞬间放行。会移动使用者自身的技能
 * （冲刺、钩爪）在禁锢期间被拒绝：这些技能询问 {@code role.SelfMovementRoot}，后者询问这里。</p>
 */
public final class MedicalUse {
    private MedicalUse() {
    }

    /**
     * The kind of the timed item or medkit {@code player} is holding the use key on, or null. A use whose time is up
     * no longer counts (a client waits a moment for the server to end it).
     * {@code player} 正在按住使用的计时物品或急救包的种类；没有则为 null。使用时间已到的使用不再算数（客户端要等服务端片刻才结束它）。
     */
    public static @Nullable MedicalKind heldKind(PlayerEntity player) {
        if (!player.isUsingItem() || player.getItemUseTimeLeft() <= 0) {
            return null;
        }
        return MedicalTreatments.kindOf(player.getActiveItem());
    }

    /**
     * The kind of the use {@code player} runs from the inventory, or null: the server's session, on a client what
     * the server last synced. / {@code player} 在背包中进行的使用的种类；没有则为 null：服务端的会话，在客户端则是服务端最近同步的值。
     */
    public static @Nullable MedicalKind sessionKind(PlayerEntity player) {
        return MedicalUseComponent.KEY.get(player).sessionKind();
    }

    /**
     * Whether {@code player} is rooted by a surgery in progress (class comment). False as soon as the surgery is over
     * by any path, and for a player the health mode no longer covers (mode off, round over, dead, spectator).
     * {@code player} 是否因进行中的手术而被禁锢（见类注释）。手术以任何方式结束后立即为 false；血量模式不再覆盖的玩家（模式关闭、
     * 对局结束、死亡、旁观）同样为 false。
     */
    public static boolean rooted(PlayerEntity player) {
        MedicalKind held = heldKind(player);
        if (held == null || !MedicalRules.roots(held)) {
            MedicalKind session = sessionKind(player);
            if (session == null || !MedicalRules.roots(session)) {
                return false;
            }
        }
        return HealthModeComponent.isEnabled(player.getWorld()) && GameFunctions.isPlayerPlayingAndAlive(player)
                && !player.isSpectator();
    }
}
