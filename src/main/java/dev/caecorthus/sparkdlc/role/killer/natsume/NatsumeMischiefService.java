package dev.caecorthus.sparkdlc.role.killer.natsume;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.util.ShopEntry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * 夏目安安's Mischief (捣蛋鬼, owner 2026-12-04): her shop row and the reset sweep of the placed pencils. The pencil
 * itself (targeting, the stab, breaking, the round-end self-check) is {@link NatsumeMischiefPencilEntity}; the item is
 * {@link NatsumeMischiefPencilItem}. {@code NatsumeService} calls both methods: {@link #register()} from its own
 * register, {@link #addShopEntry} at the end of her shop rewrite on both sides.
 * 夏目安安的捣蛋鬼（所有者 2026-12-04）：她的商店条目，以及已放置铅笔的重置清扫。铅笔本身（选靶、出刺、损坏、回合结束自检）
 * 见 {@link NatsumeMischiefPencilEntity}；物品见 {@link NatsumeMischiefPencilItem}。{@code NatsumeService} 调用这两个方法：
 * 在自身注册时调用 {@link #register()}，在两端改写她的商店的最后调用 {@link #addShopEntry}。
 */
public final class NatsumeMischiefService {
    // Guest devices have no entry in the placer's Seeker state. / 访客设备不记入放置者的搜寻者状态。
    private static final Set<NatsumeMischiefPencilEntity> LOADED_PENCILS =
            Collections.newSetFromMap(new WeakHashMap<>());
    private static boolean registered;

    private NatsumeMischiefService() {
    }

    /** Called once from {@code NatsumeService.register}. / 由 {@code NatsumeService.register} 调用一次。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof NatsumeMischiefPencilEntity pencil) {
                LOADED_PENCILS.add(pencil);
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof NatsumeMischiefPencilEntity pencil) {
                LOADED_PENCILS.remove(pencil);
            }
        });
        ServerWorldEvents.UNLOAD.register((server, world) ->
                LOADED_PENCILS.removeIf(pencil -> pencil.getWorld() == world));
        // A reset player's pencils go with their round (the round sweep and the pencil's own match check catch the
        // rest). / 被重置玩家的铅笔随其对局一同消失（其余由回合清扫与铅笔自身的对局检查处理）。
        ResetPlayer.EVENT.register(player -> {
            if (player.getServer() != null) {
                discardPlacedBy(player.getServer(), player.getUuid());
            }
        });
    }

    /**
     * Appends the Mischief row: 15 coins, {@code TOOL}, no stock limit, no cooldown. Built only from ids and
     * constants, so both sides build the same row at the same index (Wathe resolves a purchase by index).
     * 追加捣蛋鬼条目：15 金币、{@code TOOL}、不限库存、没有冷却。只由 id 与常量构建，因此两端在同一下标构建出相同的条目
     * （Wathe 按下标解析购买）。
     */
    public static void addShopEntry(List<ShopEntry> entries) {
        entries.add(new ShopEntry.Builder(NatsumeShopRules.MISCHIEF_ENTRY_ID,
                new ItemStack(SparkDlcItems.mischiefPencil()), NatsumeShopRules.MISCHIEF_PRICE, ShopEntry.Type.TOOL)
                .actualStack(new ItemStack(SparkDlcItems.mischiefPencil()))
                .build());
    }

    /** Silently removes every pencil {@code placer} placed, in every world. / 静默移除 {@code placer} 在所有世界放置的铅笔。 */
    static void discardPlacedBy(MinecraftServer server, UUID placer) {
        if (LOADED_PENCILS.isEmpty()) {
            return;
        }
        // Discard fires ENTITY_UNLOAD synchronously. / 丢弃会同步触发 ENTITY_UNLOAD。
        for (NatsumeMischiefPencilEntity pencil : List.copyOf(LOADED_PENCILS)) {
            if (pencil.getServer() == server && pencil.isOwnedBy(placer)) {
                pencil.discard();
            }
        }
    }
}
