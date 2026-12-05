package dev.caecorthus.sparkdlc.health.medical;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * What medical use a player is in the middle of, read the same way on both sides (owner 2026-12-01): the hold of a
 * timed item or a medkit in the hand is the vanilla item use ({@link #heldKind}), a use started on the inventory
 * portrait is the session the server syncs ({@link #sessionKind}, {@link MedicalUseComponent}). Nothing is stored
 * here, so nothing can be left behind: when the use or the session is gone, so is everything derived from it.
 *
 * <p><b>Moving</b> (owner 2026-12-02: "手术应该是一动就打断。使用医疗物品应该和使用食物、拉弓一样会有减速").</p>
 * <ul>
 *   <li>Every use that takes time slows its user as vanilla slows a player who eats or draws a bow
 *   ({@link #movementFactor}): the movement input is scaled and there is no sprinting. As in vanilla it is the owner's
 *   client that does it ({@code client.mixin.health.medical.ClientPlayerEntityMedicalUseSlowdownMixin}); the server
 *   changes no speed, so nothing can rubber-band and nobody else's client is involved.</li>
 *   <li>A surgery kit ({@link MedicalRules#interruptedByMoving}, {@link #surgery}) is applied standing still: the
 *   surgery is not a root, its user may move at any time, and the surgery ends when they do
 *   ({@link #interruptSurgery}), exactly as if they had let go: "interrupted", nothing spent. The server decides,
 *   from the position it holds for the player: {@link MedicalUseComponent} remembers where the surgery was first seen
 *   and ends it once the player is farther than {@link MedicalRules#SURGERY_STILL_DISTANCE} from there, whatever
 *   carried them (their own steps, a dash, a grappling hook's pull, a vehicle, a push or knockback from outside: the
 *   server sees displacement, not its cause), and {@code mixin.health.medical.PlayerEntitySurgeryJumpMixin} ends it on
 *   a jump. Turning the head, sneaking in place and a hit that does not move the player change no position and
 *   interrupt nothing.</li>
 * </ul>
 *
 * 玩家正在进行哪一种医疗使用，两端以相同方式读取（所有者 2026-12-01）：手持计时物品或急救包的按住就是原版的物品使用
 * （{@link #heldKind}），在背包肖像上开始的使用是服务端同步的会话（{@link #sessionKind}、{@link MedicalUseComponent}）。这里不保存
 * 任何状态，因此不会有残留：使用或会话结束，由它推得的一切也随之结束。
 *
 * <p><b>移动</b>（所有者 2026-12-02：“手术应该是一动就打断。使用医疗物品应该和使用食物、拉弓一样会有减速”）。</p>
 * <ul>
 *   <li>凡是需要时间的使用，都像原版对进食或拉弓的玩家那样让使用者减速（{@link #movementFactor}）：移动输入被缩小，且不能疾跑。
 *   与原版一样，这由本人的客户端完成（{@code client.mixin.health.medical.ClientPlayerEntityMedicalUseSlowdownMixin}）；服务端不改
 *   任何速度，因此不会回弹，也与其他人的客户端无关。</li>
 *   <li>手术包（{@link MedicalRules#interruptedByMoving}、{@link #surgery}）要站着不动使用：手术不是禁锢，使用者随时可以移动，
 *   一动手术就结束（{@link #interruptSurgery}），与松开完全相同：提示“治疗被打断”，不消耗任何东西。由服务端依据它为该玩家保存的
 *   位置判定：{@link MedicalUseComponent} 记住第一次见到这场手术时的位置，玩家离开那里超过
 *   {@link MedicalRules#SURGERY_STILL_DISTANCE} 就结束手术，不论是什么带动了他（自己走动、冲刺、钩爪的拉拽、载具、外来的推挤或
 *   击退：服务端看到的是位移，而不是原因）；{@code mixin.health.medical.PlayerEntitySurgeryJumpMixin} 则在跳跃时结束它。转动视角、
 *   原地潜行以及没有推动玩家的受击都不改变位置，也就不打断任何东西。</li>
 * </ul>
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
     * The surgery kit {@code player} is applying by either route, or null: the one kind of use that moving
     * interrupts (class comment). / {@code player} 正以任一方式使用的手术包；没有则为 null：唯一会被移动打断的使用（见类注释）。
     */
    public static @Nullable MedicalKind surgery(PlayerEntity player) {
        MedicalKind held = heldKind(player);
        if (held != null && MedicalRules.interruptedByMoving(held)) {
            return held;
        }
        MedicalKind session = sessionKind(player);
        return session != null && MedicalRules.interruptedByMoving(session) ? session : null;
    }

    /**
     * The factor on {@code player}'s movement input while a medical use runs by either route, 1 when none does
     * ({@link MedicalRules#useMovementFactor}). Read by the owner's client.
     * 医疗使用以任一方式进行期间 {@code player} 移动输入的系数，没有使用时为 1（{@link MedicalRules#useMovementFactor}）。由本人的
     * 客户端读取。
     */
    public static float movementFactor(PlayerEntity player) {
        return MedicalRules.useMovementFactor(heldKind(player), sessionKind(player));
    }

    /**
     * Server: {@code player} moved (class comment). Ends the surgery they are applying, by whichever route, the way a
     * release does: a hold in the hand through vanilla's {@code stopUsingItem} (the item says "interrupted" and spends
     * nothing; the owner's client ends its own use when the cleared living flags arrive), an inventory use through
     * {@link MedicalSessions#interrupt}. Returns whether there was a surgery; any other use is left alone.
     * 服务端：{@code player} 移动了（见类注释）。以与松开相同的方式结束其正在进行的手术，无论哪种方式：手中的按住经由原版的
     * {@code stopUsingItem}（物品提示“治疗被打断”且不消耗；本人的客户端在被清除的生物标志位到达时结束自己的使用），背包中的使用经由
     * {@link MedicalSessions#interrupt}。返回是否存在手术；其他使用不受影响。
     */
    public static boolean interruptSurgery(ServerPlayerEntity player) {
        boolean interrupted = false;
        MedicalKind held = heldKind(player);
        if (held != null && MedicalRules.interruptedByMoving(held)) {
            player.stopUsingItem();
            interrupted = true;
        }
        MedicalKind session = sessionKind(player);
        if (session != null && MedicalRules.interruptedByMoving(session)) {
            MedicalSessions.interrupt(player);
            interrupted = true;
        }
        return interrupted;
    }
}
