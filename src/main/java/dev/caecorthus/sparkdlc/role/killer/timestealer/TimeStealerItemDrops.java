package dev.caecorthus.sparkdlc.role.killer.timestealer;

import dev.caecorthus.sparkdlc.item.BoundItemRules;
import dev.caecorthus.sparkdlc.util.GiveCommandDropScope;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Drop interception for bound items: true means the drop is cancelled. Every bound item uses move semantics (the
 * passed stack is emptied, then handed back to a living holder of any role) so no drop path can duplicate or silently
 * lose it; the holder's role is never read (owner 2026-12-01).
 * 绑定物品的丢弃拦截：返回 true 表示取消丢弃。所有绑定物品都采用移动语义（先清空传入的物品堆，再还给任何职业的存活
 * 持有者），因此任何丢弃路径都不会复制或悄悄丢失它们；从不读取持有者的职业（所有者 2026-12-01）。
 */
public final class TimeStealerItemDrops {
    private TimeStealerItemDrops() {
    }

    /**
     * Called at the HEAD of the player drop method on both sides. Some callers (the server's selected-slot drop, the
     * full-inventory fallback of an offer) have already removed the stack from its slot, while others still reference
     * it from a slot; zeroing it first covers both without a duplicate. The Clock and the Gift Watch go straight
     * back into the holder's inventory ({@link BoundItemRules#keepRefusedDrop}; the Time Stealer's loadout would restore
     * its own on the next tick, another holder has no such reconcile); stamps are re-delivered hotbar-first. The copy
     * of a match participant who is not playing and alive is destroyed, as the sweep strips it anyway. On the client
     * only the prediction is cancelled; the server decides.
     * 在双端的玩家丢弃方法 HEAD 处调用。有些调用方（服务端丢弃选中栏位、放入背包失败时的回退）已把物品堆移出栏位，
     * 另一些仍在栏位中引用它；先清零即可同时覆盖两种情况且不产生复制。时钟与赠时怀表直接放回持有者背包
     * （{@link BoundItemRules#keepRefusedDrop}；窃时者的装备服务本会在下一 tick 恢复自己的那一块，其他持有者没有这种校正）；
     * 邮票按快捷栏优先重新发放。不在局或已死亡的对局参与者的副本被销毁，清扫本来也会收走。客户端只取消预测，由服务端裁定。
     * Exception: vanilla {@code /give}'s cosmetic count-1 copy ({@link GiveCommandDropScope}) is only cancelled, never
     * re-delivered or emptied, so a give yields exactly the requested count and its success message keeps the item name.
     * 例外：原版 {@code /give} 的装饰性数量为 1 的副本（{@link GiveCommandDropScope}）只取消丢弃，既不重新发放也不清空，
     * 因此一次给予恰好得到所请求的数量，成功提示也保留物品名称。
     */
    public static boolean intercept(PlayerEntity player, ItemStack stack) {
        if (!TimeStealerInventoryRules.isBound(stack)) {
            return false;
        }
        if (TimeStealerInventoryRules.isClock(stack) || TimeStealerInventoryRules.isGiftWatch(stack)) {
            BoundItemRules.keepRefusedDrop(player, stack);
            return true;
        }
        if (player instanceof ServerPlayerEntity serverPlayer) {
            if (GiveCommandDropScope.isCosmeticCopy(stack)) {
                return true;
            }
            int count = stack.getCount();
            // Move semantics: empty the passed stack before anything is re-delivered. / 移动语义：重新发放前先清空传入的物品堆。
            stack.setCount(0);
            // A dying player's stamps, and those of a participant who is not playing and alive, are destroyed: death
            // clears stamps anyway. / 濒死玩家以及不在局或已死亡的参与者的邮票被销毁：死亡本来就会清空邮票。
            if (BoundItemRules.keepsRefusedDrop(serverPlayer.isAlive(), OffMatchUse.isMatchParticipant(serverPlayer),
                    GameFunctions.isPlayerPlayingAndAlive(serverPlayer))) {
                TimeStealerStampService.redeliver(serverPlayer, count);
            }
        }
        return true;
    }
}
