package dev.caecorthus.sparkdlc.client.role.civilian.barbarian;

import dev.caecorthus.sparkdlc.item.barbarianknife.BarbarianKnifeItem;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;

/**
 * Keeps the blade in the local player's hand during the berserk form. Wathe's psycho pins the selected slot to the
 * bat on both sides; the form has no bat, so the server still refuses every slot change (its lock needs a bat slot to
 * switch to), but Wathe's client lock does nothing and the local selection could scroll away from the server's. While
 * the local player's form runs with Wathe's psycho, the end of each client tick selects the hotbar slot that holds a
 * Barbarian Blade. This reads the form's state, not a role, and nothing of the item's use depends on it.
 * 在魔了形态期间让本地玩家手里保持利刃。Wathe 的疯魔在两端都把选中格固定在球棒上；形态没有球棒，因此服务端仍拒绝每一次切格
 * （它的锁需要有球棒格才允许切换），但 Wathe 的客户端锁不起作用，本地选中格可能滚离服务端的选中格。本地玩家的形态与 Wathe 疯魔同时
 * 进行时，每个客户端刻末选中装有野人利刃的快捷栏格。这里读取的是形态状态而非职业，物品的使用不依赖于它。
 */
public final class BarbarianBerserkClient {
    private static boolean registered;

    private BarbarianBerserkClient() {
    }

    /** Registered once from {@code SparkDLCClient}. / 由 {@code SparkDLCClient} 注册一次。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(BarbarianBerserkClient::holdBlade);
    }

    private static void holdBlade(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || !SparkDlcServerConnection.isConfirmedServer()
                || !BarbarianComponent.KEY.get(player).isBerserk()
                || PlayerPsychoComponent.KEY.get(player).getPsychoTicks() <= 0) {
            return;
        }
        PlayerInventory inventory = player.getInventory();
        if (BarbarianKnifeItem.isBlade(inventory.getMainHandStack())) {
            return;
        }
        for (int slot = 0; slot < PlayerInventory.getHotbarSize(); slot++) {
            if (BarbarianKnifeItem.isBlade(inventory.getStack(slot))) {
                inventory.selectedSlot = slot;
                return;
            }
        }
    }
}
