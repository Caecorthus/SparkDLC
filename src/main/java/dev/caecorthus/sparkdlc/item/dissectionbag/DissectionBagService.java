package dev.caecorthus.sparkdlc.item.dissectionbag;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.net.DissectionBagPickC2SPacket;
import dev.caecorthus.sparkdlc.net.OpenDissectionBagS2CPacket;
import dev.caecorthus.sparkdlc.role.FeigningVictims;
import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerLoot;
import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerLootWorldComponent;
import dev.caecorthus.sparkdlc.role.civilian.junker.JunkerReplay;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Server half of the 解剖袋 Dissection Bag: the open on a corpse and the pick of one stack.
 * <p>What the corpse holds comes from the Ragpicker's corpse ledger ({@link JunkerLootWorldComponent}), the same
 * source the Ragpicker's search takes from, so a stack is transferred, never copied. The bag is its own thing beside
 * that search: it ignores (and never sets) the corpse's "already searched" flag, the search cooldown and the carry
 * limit. The stack taken is marked as loot ({@link JunkerLoot#mark}), so one real use spends it for any holder.
 * <p>Iron rule (owner 2026-12-01): nothing here reads the holder's role. The gates are {@link #mayUse}: an ACTIVE
 * round, playing and alive, no spectator, the bag in the main hand; then the target rules (a real corpse within
 * {@link #REACH}).
 * 解剖袋的服务端部分：对尸体打开，以及拿走一组物品。
 * <p>尸体上的物品来自拾荒者的尸体记录（{@link JunkerLootWorldComponent}），与拾荒者搜刮的来源相同，因此物品是转移而不是
 * 复制。解剖袋与搜刮各自独立：它不看（也绝不设置）尸体的“已搜刮”标记、搜刮冷却与携带上限。拿到的物品会被标记为战利品
 * （{@link JunkerLoot#mark}），因此不论谁持有，真正用过一次就会消耗。
 * <p>铁令（所有者 2026-12-01）：这里从不读取持有者的职业。门槛是 {@link #mayUse}：进行中的对局、参与且存活、非旁观、
 * 主手持有解剖袋；其后是目标规则（{@link #REACH} 内的真实尸体）。
 */
public final class DissectionBagService {
    /** Furthest the corpse may be from the holder when a stack is picked. / 拿取物品时尸体与持有者的最大距离。 */
    public static final double REACH = 4.5D;

    private DissectionBagService() {
    }

    /** Payload types and the pick receiver; called from {@code net.SparkDlcPackets}. / 数据包类型与拿取接收器；由 {@code net.SparkDlcPackets} 调用。 */
    public static void registerPayloads() {
        PayloadTypeRegistry.playS2C().register(OpenDissectionBagS2CPacket.ID, OpenDissectionBagS2CPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(DissectionBagPickC2SPacket.ID, DissectionBagPickC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DissectionBagPickC2SPacket.ID,
                (payload, context) -> pick(context.player(), payload.bodyUuid(), payload.wanted()));
    }

    /**
     * Holder gate shared by both sides (the client screen asks it to stay open): never the role.
     * 两端共用的持有者门槛（客户端界面据此保持打开）：从不读取职业。
     */
    public static boolean mayUse(PlayerEntity player) {
        return GameWorldComponent.KEY.get(player.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(player)
                && !player.isSpectator()
                && player.getMainHandStack().isOf(SparkDlcItems.dissectionBag())
                // The registered weapon-action blocks (the Decree Mage's 禁止使用物品, by where the holder stands; the
                // Handcuffs), never the role; the open screen closes too.
                // 已登记的武器动作封锁（律令法师的“禁止使用物品”，按持有者所处位置判定；手铐），从不读取职业；已打开的界面也随之关闭。
                && !SparkTraitsApi.blocksWeaponActionByRule(player, player.getMainHandStack());
    }

    /**
     * The right-click on a corpse. Sends the corpse's stacks to the holder, or the "nothing here" line for an empty
     * corpse; spends nothing either way. False when the use is refused (gate, fake corpse, out of reach).
     * 对尸体右键。把尸体上的物品发给持有者；空尸体则提示“什么也没有”；两种情况都不消耗任何东西。使用被拒绝（门槛、假尸体、
     * 超出距离）时返回 false。
     */
    public static boolean open(ServerPlayerEntity player, PlayerBodyEntity body) {
        UUID ownerUuid = mayUse(player) ? reachableOwner(player, body) : null;
        if (ownerUuid == null) {
            return false;
        }
        List<ItemStack> stacks = JunkerLootWorldComponent.KEY.get(player.getServerWorld()).listLoot(ownerUuid);
        if (stacks.isEmpty()) {
            actionBar(player, Text.translatable("tip.sparkdlc.ragpicker.empty"));
        } else {
            ServerPlayNetworking.send(player, new OpenDissectionBagS2CPacket(body.getUuid(), stacks));
        }
        return true;
    }

    /**
     * One pick, on the server thread; every gate is checked again against server state. Takes the corpse's first stack
     * equal to {@code wanted}, marks it as loot, puts it into an empty hotbar slot and spends one bag. A full hotbar
     * refuses and keeps the bag, unless the bag is the last of its stack: then its own slot takes the loot. A stack
     * that is gone meanwhile costs nothing and shows the corpse again as it is now.
     * 一次拿取，在服务端线程执行；每个门槛都按服务端状态重新检查。取走尸体上第一组与 {@code wanted} 相同的物品，标记为
     * 战利品，放入空的快捷栏格并消耗一个袋子。快捷栏已满则拒绝并保留袋子，除非这是该格里的最后一个袋子：此时战利品放进袋子
     * 自己的格子。期间已不在的物品不消耗任何东西，并按尸体现在的样子重新展示。
     */
    public static void pick(ServerPlayerEntity player, UUID bodyUuid, ItemStack wanted) {
        // 禁止使用物品 (Decree Mage) and the Handcuffs: a pick from a screen opened before the decree or the cuffs is
        // refused and the holder told; nothing is taken and the bag is kept.
        // “禁止使用物品”（律令法师）与手铐：在律令或手铐之前打开的界面里的拿取被拒绝并提示持有者；不拿走任何东西，袋子保留。
        if (player != null && SparkTraitsApi.refusesWeaponActionByRule(player, player.getMainHandStack())) {
            return;
        }
        if (player == null || bodyUuid == null || wanted == null || wanted.isEmpty() || !mayUse(player)) {
            return;
        }
        ServerWorld world = player.getServerWorld();
        if (!(world.getEntity(bodyUuid) instanceof PlayerBodyEntity body)) {
            return;
        }
        UUID ownerUuid = reachableOwner(player, body);
        if (ownerUuid == null) {
            return;
        }
        ItemStack bag = player.getMainHandStack();
        boolean spendsBag = !player.isCreative();
        int slot = JunkerLoot.findEmptyHotbarSlot(player);
        if (slot < 0 && spendsBag && bag.getCount() == 1) {
            // The last bag leaves its slot in this same step. / 最后一个袋子在这同一步里让出自己的格子。
            slot = player.getInventory().selectedSlot;
        }
        if (slot < 0) {
            actionBar(player, Text.translatable("tip.sparkdlc.ragpicker.hotbar_full"));
            return;
        }
        ItemStack reward = JunkerLootWorldComponent.KEY.get(world).takeLoot(ownerUuid, wanted);
        if (reward.isEmpty()) {
            open(player, body);
            return;
        }
        JunkerLoot.mark(reward);
        // The search's own "found" line, before the insert. / 沿用搜刮的“搜刮获得”回放记录，在放入之前记录。
        JunkerReplay.recordFound(player, ownerUuid, reward);
        Text found = reward.getName().copy().formatted(Formatting.GREEN);
        if (spendsBag) {
            bag.decrement(1);
        }
        player.getInventory().setStack(slot, reward);
        actionBar(player, Text.translatable("tip.sparkdlc.ragpicker.found", found));
    }

    /**
     * The dead owner of a corpse the holder can reach, else null. The fake corpse of a 二阶堂希罗 victim has no owner
     * to take from and is refused silently, like the Ragpicker's search does.
     * 持有者够得到的尸体的死者，否则为 null。二阶堂希罗受害者的假尸体没有可拿取的主人，与拾荒者的搜刮一样静默拒绝。
     */
    @Nullable
    private static UUID reachableOwner(ServerPlayerEntity player, PlayerBodyEntity body) {
        if (body.isRemoved() || body.getWorld() != player.getWorld() || FeigningVictims.isFakeBody(body)
                || body.squaredDistanceTo(player) > REACH * REACH) {
            return null;
        }
        return body.getPlayerUuid();
    }

    private static void actionBar(ServerPlayerEntity player, Text text) {
        player.sendMessage(text, true);
    }
}
