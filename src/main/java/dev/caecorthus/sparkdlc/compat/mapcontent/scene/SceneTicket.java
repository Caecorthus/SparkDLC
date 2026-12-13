/*
 * The pass a ticket office sells: a sheet of paper carrying the gate identity and its remaining
 * uses inside custom data, both copied verbatim from the office's archived block entity. Paper
 * because the conversion registers no ticket item of its own and this package may add none; the
 * identity check is what keeps the pass honest, since the uuid pair a gate demands cannot be
 * reproduced by any item a player can craft or rename.
 *
 * 售票处售出的通行票：一张纸，自定义数据中携带来自售票处归档方块实体逐字复制的闸机身份与剩余
 * 次数。选纸是因为转换没有注册专属票据物品，而本包也不能新增；真正让票据诚实的是身份校验——
 * 闸机要求的 uuid 对无法由玩家能合成或重命名的任何物品复现。
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;

/**
 * Creation and inspection of scene tickets. A ticket is {@code minecraft:paper} with custom data
 * keys {@code TicketGateId} (the office's {@code TicketId} string, verbatim) and
 * {@code TicketUses} (the office's {@code Uses}, the rides the pass still pays for). A positive
 * {@code Uses} is decremented once per opening and the last use consumes the sheet; a missing
 * or non-positive {@code Uses} means the office never metered the pass and it rides open-ended.
 * <p>
 * 场景票据的创建与查验。票据是 {@code minecraft:paper}，自定义数据含 {@code TicketGateId}（售票处
 * {@code TicketId} 字符串，逐字）与 {@code TicketUses}（售票处的 {@code Uses}，该票仍能支付的通行
 * 次数）。正数 {@code Uses} 每次开闸减一，最后一次用尽时消耗这张纸；缺失或非正的 {@code Uses} 表示
 * 售票处从未计量该票，可无限通行。
 */
final class SceneTicket {
    static final String ID_KEY = "TicketGateId";
    static final String USES_KEY = "TicketUses";

    private SceneTicket() {
    }

    /** A fresh pass for {@code ticketId} with {@code usesPerTicket} openings of credit. / 一张新通行票，按 {@code usesPerTicket} 次开闸额度。 */
    static ItemStack create(String ticketId, int usesPerTicket, String ticketName) {
        ItemStack stack = new ItemStack(Items.PAPER);
        // Each pass keeps its own credit; stacking would share one balance. / 每张票自带额度，叠放会共用一份余额。
        stack.set(DataComponentTypes.MAX_STACK_SIZE, 1);
        NbtCompound data = new NbtCompound();
        data.putString(ID_KEY, ticketId);
        data.putInt(USES_KEY, usesPerTicket);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(data));
        if (!ticketName.isEmpty()) {
            stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal(ticketName));
        }
        return stack;
    }

    /** Whether {@code stack} is a pass the gate {@code gateId} accepts. / {@code stack} 是否为闸机 {@code gateId} 接受的通行票。 */
    static boolean matches(ItemStack stack, String gateId) {
        if (!stack.isOf(Items.PAPER) || gateId.isEmpty()) {
            return false;
        }
        NbtComponent component = stack.get(DataComponentTypes.CUSTOM_DATA);
        return component != null && gateId.equals(component.copyNbt().getString(ID_KEY));
    }

    /**
     * The pass in either of the player's hands matching {@code gateId}, or null. / 玩家任意一只手中
     * 匹配 {@code gateId} 的通行票；没有则为 null。
     */
    static ItemStack inHand(ServerPlayerEntity player, String gateId) {
        for (Hand hand : Hand.values()) {
            ItemStack stack = player.getStackInHand(hand);
            if (matches(stack, gateId)) {
                return stack;
            }
        }
        return null;
    }

    /**
     * Spends one opening's credit on {@code ticket}: a metered pass ticks down and its last use
     * shrinks the stack by one sheet; an unmetered pass never wears out. Returns true when the
     * opening was paid for. 为 {@code ticket} 支付一次开闸额度：计量的票减一计数，最后一次用尽时整叠
     * 少一张纸；未计量的票永不磨损。开闸费用支付成功时返回 true。
     */
    static boolean consumeUse(ItemStack ticket) {
        NbtComponent component = ticket.get(DataComponentTypes.CUSTOM_DATA);
        if (component == null) {
            return false;
        }
        NbtCompound data = component.copyNbt();
        if (!data.contains(USES_KEY)) {
            return true;
        }
        int uses = data.getInt(USES_KEY);
        if (uses <= 0) {
            // An unmetered pass (non-positive Uses in the archive) never wears out either.
            // 未计量的票（归档中 Uses 非正）同样永不磨损。
            return true;
        }
        if (uses == 1) {
            ticket.decrement(1);
        } else {
            data.putInt(USES_KEY, uses - 1);
            ticket.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(data));
        }
        return true;
    }
}
