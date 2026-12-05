package dev.caecorthus.sparkdlc.role.civilian.blind.kit;

import dev.caecorthus.sparkdlc.item.BoundItemRules;
import dev.caecorthus.sparkdlc.util.GiveCommandDropScope;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Drop interception for the Blind's bound kit: true means the drop is cancelled, so neither item ever becomes an item
 * entity. Some callers have already removed the stack from its slot while others still reference it, so both items
 * use move semantics (emptied in place, then handed back to a living holder of any role, owner 2026-12-01) and can
 * neither duplicate nor silently vanish from their holder: the ComTac returns to the headset slot first, the cane
 * through {@code BoundItemRules.keepRefusedDrop} (a Blind's loadout would restore his single cane anyway).
 * 盲人绑定道具的丢弃拦截：返回 true 表示取消丢弃，因此两件物品都不会变成物品实体。有些调用方已把物品堆移出栏位，
 * 另一些仍在栏位中引用它，因此两件物品都采用移动语义（原地清空后还给任何职业的存活持有者，所有者 2026-12-01），既不会
 * 复制也不会从持有者身上悄悄消失：ComTac 优先放回耳机槽，盲杖经 {@code BoundItemRules.keepRefusedDrop} 放回
 * （盲人的装备服务本来也会恢复其唯一的盲杖）。
 */
public final class BlindItemDrops {
    private BlindItemDrops() {
    }

    /**
     * Called at the HEAD of {@code PlayerEntity.dropItem} on both sides; on the client only the prediction is
     * cancelled and the server decides. The copy of a dying player, or of a match participant who is not playing and
     * alive, is destroyed, as stripping would remove it anyway.
     * 在双端的 {@code PlayerEntity.dropItem} HEAD 处调用；客户端只取消预测，由服务端裁定。濒死玩家以及不在局或已死亡的
     * 对局参与者的副本被销毁，因为清理本来也会移除它。
     * Exception: vanilla {@code /give}'s cosmetic count-1 copy ({@link GiveCommandDropScope}) is only cancelled, never
     * re-delivered or emptied, so a give yields exactly the requested count and its success message keeps the item name.
     * 例外：原版 {@code /give} 的装饰性数量为 1 的副本（{@link GiveCommandDropScope}）只取消丢弃，既不重新交付也不清空，
     * 因此一次给予恰好得到所请求的数量，成功提示也保留物品名称。
     */
    public static boolean intercept(PlayerEntity player, ItemStack stack) {
        if (!BlindInventoryRules.isBound(stack)) {
            return false;
        }
        if (BlindInventoryRules.isComTac(stack) && player instanceof ServerPlayerEntity serverPlayer) {
            if (GiveCommandDropScope.isCosmeticCopy(stack)) {
                return true;
            }
            ItemStack moved = stack.copy();
            // Move semantics: empty the passed stack before anything is re-delivered. / 移动语义：重新交付前先清空传入的物品堆。
            stack.setCount(0);
            if (BoundItemRules.keepsRefusedDrop(serverPlayer.isAlive(), OffMatchUse.isMatchParticipant(serverPlayer),
                    GameFunctions.isPlayerPlayingAndAlive(serverPlayer))) {
                BlindLoadoutService.redeliverComTac(serverPlayer, moved);
            }
        } else if (BlindInventoryRules.isCane(stack)) {
            BoundItemRules.keepRefusedDrop(player, stack);
        }
        return true;
    }
}
