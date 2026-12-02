package dev.caecorthus.sparkdlc.round.start;

import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.UpdateSelectedSlotS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * Round-start empty hand, on the server. Wathe hides every player's round-start items only on the client: its client
 * selects hotbar slot 8 when it sees the round running, and the server learns of it from the client's next
 * selected-slot packet. Until then the server still holds the slot the player had selected in the lobby, where the
 * round start has just put a key, a knife, a gun or whatever the role is given, and broadcasts that stack as the
 * player's held item; with a slow connection everyone sees it once the fade lifts (bug T-0052). At Wathe's
 * {@code ON_FINISH_INITIALIZE} the server now selects slot 8 itself and tells the client, and for the fade-out after
 * the start it moves a stack that a later grant puts into that selected slot to a free hotbar slot.
 * 服务端的开局空手。Wathe 只在客户端隐藏开局物品：其客户端看到对局运行后选中 8 号快捷栏，服务端要等客户端下一次发送
 * 选中栏位数据包才知道。在此之前服务端仍以玩家在大厅时选中的栏位为准，而开局刚往那里放入了钥匙、刀、枪或职业发放的
 * 任何物品，并把它作为手持物品广播；网络慢时淡出结束后所有人都能看到（问题 T-0052）。现在服务端在 Wathe 的
 * {@code ON_FINISH_INITIALIZE} 自行选中 8 号栏并通知客户端，并在开局后的淡出期间把之后发放到该选中栏位的物品移到空快捷栏位。
 */
public final class RoundStartHandGuard {
    /** Player id to the last world tick of their guard. / 玩家 id 到其保护期最后一个世界 tick。 */
    private static final Map<UUID, Long> GUARDED = new HashMap<>();
    private static boolean registered;

    private RoundStartHandGuard() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                emptyHands(serverWorld, game);
            }
        });
        // END_WORLD_TICK runs after the world's components (Wathe's round start) and before the players' own tick,
        // which broadcasts the held item. / END_WORLD_TICK 位于世界组件（Wathe 开局）之后、玩家自身 tick（广播手持物品）之前。
        ServerTickEvents.END_WORLD_TICK.register(RoundStartHandGuard::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> GUARDED.clear());
    }

    private static void emptyHands(ServerWorld world, GameWorldComponent game) {
        long until = world.getTime() + RoundStartHandRules.GUARD_TICKS;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!game.hasAnyRole(player) || game.isPlayerDead(player.getUuid())) {
                continue;
            }
            player.getInventory().selectedSlot = RoundStartHandRules.HIDDEN_SLOT;
            player.networkHandler.sendPacket(new UpdateSelectedSlotS2CPacket(RoundStartHandRules.HIDDEN_SLOT));
            GUARDED.put(player.getUuid(), until);
            clearHiddenSlot(player);
        }
    }

    private static void tick(ServerWorld world) {
        if (GUARDED.isEmpty()) {
            return;
        }
        long now = world.getTime();
        for (ServerPlayerEntity player : world.getPlayers()) {
            Long until = GUARDED.get(player.getUuid());
            if (until == null) {
                continue;
            }
            if (now > until) {
                GUARDED.remove(player.getUuid());
                continue;
            }
            clearHiddenSlot(player);
        }
        // Players who left or changed worlds. / 已离开或切换世界的玩家。
        GUARDED.values().removeIf(until -> now > until + RoundStartHandRules.GUARD_TICKS);
    }

    /**
     * While the hidden slot is selected, moves a stack in it to a free hotbar slot; a slot the player chose is theirs.
     * 隐藏栏位被选中时，把其中的物品移到空快捷栏位；玩家自己选的栏位不受影响。
     */
    private static void clearHiddenSlot(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        if (inventory.selectedSlot != RoundStartHandRules.HIDDEN_SLOT) {
            return;
        }
        ItemStack held = inventory.getStack(RoundStartHandRules.HIDDEN_SLOT);
        if (held.isEmpty()) {
            return;
        }
        int destination = RoundStartHandRules.destinationSlot(slot -> inventory.getStack(slot).isEmpty());
        if (destination == RoundStartHandRules.NO_SLOT) {
            return;
        }
        inventory.setStack(destination, held);
        inventory.setStack(RoundStartHandRules.HIDDEN_SLOT, ItemStack.EMPTY);
        inventory.markDirty();
        player.currentScreenHandler.sendContentUpdates();
    }
}
