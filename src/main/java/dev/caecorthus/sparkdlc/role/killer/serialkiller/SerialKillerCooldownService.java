package dev.caecorthus.sparkdlc.role.killer.serialkiller;

import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.serialkiller.SerialKillerPlayerComponent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A Serial Killer who kills their current target gets half of the knife and revolver cooldowns back: each weapon's
 * remaining (natural) cooldown is halved once, after the kill's own weapon cooldown is written.
 * 连环杀手亲手击杀当前目标后返还刀与左轮一半的冷却：在击杀本身的武器冷却写入之后，各自剩余的（自然）冷却减半一次。
 */
public final class SerialKillerCooldownService {
    /**
     * Pending refunds: ticks left in the window, and whether the halving already ran. Wathe writes the weapon cooldown
     * right after the kill in the same handler, so the halving runs at the first tick after the kill. The window then
     * stays open a few ticks only to drop the delayed "half knife cooldown" NoellesRoles queues for a target knife
     * kill, which would otherwise land on top of this refund (see {@link #suppressNoellesKnifeOverride}).
     * 待处理的返还：窗口剩余 tick，以及是否已减半。Wathe 在同一处理器中击杀后立即写入武器冷却，因此减半在击杀后的第一个
     * tick 执行。之后窗口再保留数个 tick，只为丢弃 NoellesRoles 在刀杀目标后排队的延迟“刀冷却减半”写入，否则它会叠加在
     * 本返还之上（见 {@link #suppressNoellesKnifeOverride}）。
     */
    private static final Map<UUID, PendingRefund> PENDING_RESET = new HashMap<>();
    /** BEFORE 看到的“击杀当前目标”候选（连环杀手 → 目标），等 AFTER 确认击杀成立。Guarded by PENDING_RESET. */
    private static final Map<UUID, UUID> TARGET_KILL_CANDIDATES = new HashMap<>();
    private static final int RESET_RETRY_TICKS = 4;
    /** Share of the remaining cooldown a target kill keeps: half. / 击杀目标后保留的剩余冷却比例：一半。 */
    private static final int REFUND_DIVISOR = 2;
    private static boolean registered;

    private SerialKillerCooldownService() {}

    public static void register() {
        if (registered) return;
        registered = true;
        // BEFORE 先记录旧目标：NoellesRoles 自身的 AFTER 会立即重分配目标，
        // 若在 AFTER 才读取 currentTarget，看到的可能已经是新 UUID。
        // This listener only observes, so it must defer with null: BEFORE stops at the first non-null result, and
        // returning allow() silently skipped every protection listener registered after it.
        // 本监听器只做记录，必须返回 null：BEFORE 取第一个非 null 结果，返回 allow() 会让之后注册的所有免死监听器失效。
        KillPlayer.BEFORE.register((victim, killer, reason) -> {
            if (killer == null || !(killer.getWorld() instanceof ServerWorld)) return null;
            boolean targetKill = isLivingSerialKiller(killer)
                    && SerialKillerPlayerComponent.KEY.get(killer).isCurrentTarget(victim.getUuid());
            synchronized (PENDING_RESET) {
                if (targetKill) {
                    TARGET_KILL_CANDIDATES.put(killer.getUuid(), victim.getUuid());
                } else {
                    TARGET_KILL_CANDIDATES.remove(killer.getUuid());
                }
            }
            return null;
        });
        // A later protection listener may still cancel the kill, so the refund waits for AFTER, which only fires for a
        // kill that went through. / 之后的免死监听器仍可能取消击杀，所以要等到只在击杀成立时触发的 AFTER 再标记返还。
        KillPlayer.AFTER.register((victim, killer, reason) -> {
            if (killer == null) return;
            synchronized (PENDING_RESET) {
                if (victim.getUuid().equals(TARGET_KILL_CANDIDATES.remove(killer.getUuid()))) {
                    PENDING_RESET.put(killer.getUuid(), new PendingRefund(RESET_RETRY_TICKS));
                }
            }
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_WORLD_TICK.register(world -> {
            synchronized (PENDING_RESET) {
                PENDING_RESET.entrySet().removeIf(entry -> {
                    PlayerEntity player = world.getPlayerByUuid(entry.getKey());
                    if (player == null) {
                        // END_WORLD_TICK 会对每个维度分别触发；玩家在其它维度时不能误删标记。
                        // 只有确认玩家已离线，才丢弃无法再处理的标记。
                        return world.getServer().getPlayerManager().getPlayer(entry.getKey()) == null;
                    }
                    if (player.getWorld() != world) return false;
                    PendingRefund pending = entry.getValue();
                    halveOnce(player, pending);
                    return --pending.ticksLeft <= 0;
                });
            }
        });
    }

    /**
     * True while a refund is pending for this player: the NoellesRoles Serial Killer component must then drop its own
     * delayed knife cooldown write, because this refund already decides the knife cooldown of the target kill.
     * 该玩家有待处理的返还时为 true：此时 NoellesRoles 连环杀手组件须丢弃其延迟的刀冷却写入，因为本返还已决定这次击杀
     * 目标后的刀冷却。
     */
    public static boolean suppressNoellesKnifeOverride(PlayerEntity player) {
        if (player == null) return false;
        synchronized (PENDING_RESET) {
            return PENDING_RESET.containsKey(player.getUuid());
        }
    }

    /**
     * Runs the halving after the NoellesRoles Serial Killer component's own serverTick, the first point after a kill
     * handled by a packet; the world-tick listener covers a kill that happened later in the tick.
     * 在 NoellesRoles 连环杀手组件自己的 serverTick 之后执行减半，这是由数据包处理的击杀之后的第一个时点；
     * 在 tick 稍后发生的击杀由世界 tick 监听器处理。
     */
    public static void applyComponentTickReset(PlayerEntity player) {
        if (player == null) return;
        synchronized (PENDING_RESET) {
            PendingRefund pending = PENDING_RESET.get(player.getUuid());
            if (pending != null) halveOnce(player, pending);
        }
    }

    private static boolean isLivingSerialKiller(PlayerEntity killer) {
        return GameFunctions.isPlayerPlayingAndAlive(killer)
                && Noellesroles.SERIAL_KILLER.equals(GameWorldComponent.KEY.get(killer.getWorld()).getRole(killer));
    }

    private static void halveOnce(PlayerEntity player, PendingRefund pending) {
        if (pending.halved || !(player instanceof ServerPlayerEntity serverPlayer)) return;
        pending.halved = true;
        halve(serverPlayer, WatheItems.KNIFE);
        halve(serverPlayer, WatheItems.REVOLVER);
    }

    private static void halve(ServerPlayerEntity player, Item item) {
        // Only the natural knife/revolver cooldowns are cut: penalties other features forced through ForcedCooldowns
        // keep running. / 只削减刀与左轮的自然冷却：其他功能经 ForcedCooldowns 强制施加的惩罚继续生效。
        int remaining = ForcedCooldowns.itemRemainingTicks(player, item);
        if (remaining <= 0) return;
        ForcedCooldowns.shortenItemKeepingForced(player, item, remaining / REFUND_DIVISOR);
    }

    /** Guarded by PENDING_RESET. / 由 PENDING_RESET 保护。 */
    private static final class PendingRefund {
        private int ticksLeft;
        private boolean halved;

        private PendingRefund(int ticksLeft) {
            this.ticksLeft = ticksLeft;
        }
    }
}
