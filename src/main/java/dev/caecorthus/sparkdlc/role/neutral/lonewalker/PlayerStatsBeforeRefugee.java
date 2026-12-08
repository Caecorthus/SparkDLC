package dev.caecorthus.sparkdlc.role.neutral.lonewalker;

import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * A player's state at the instant the Lone Walker came back, ported from StarRailExpress's
 * {@code PlayerStatsBeforeRefugee}. Everything the round rewinds on the Lone Walker's death is stored here: where the
 * player stood, what they carried, what they were worth and how sane they were.
 * 孤行者归来的那一刻，某名玩家身上的状态；移植自 StarRailExpress 的 {@code PlayerStatsBeforeRefugee}。
 * 孤行者死亡时整局回溯的内容都存在这里：站在哪、带着什么、有多少钱、理智多少。
 *
 * @param pos          feet position at the moment the snapshot was taken / 快照时刻的脚底坐标
 * @param money        wallet balance / 钱包余额
 * @param inventory    deep copy of the full inventory (hotbar, main, armour, offhand) / 整个背包的深拷贝
 * @param yaw          body yaw / 身体朝向
 * @param pitch        head pitch / 视角俯仰
 * @param isAlive      whether the player was alive when captured; corpses are never restored / 记录时是否存活；死者不还原
 * @param mood         Wathe sanity, {@code 0..1} / Wathe 理智，0..1
 * @param shieldAmount shield layers, only meaningful for the Lone Walker / 护盾层数，只有孤行者有意义
 * @param health       health points at capture / 记录时的生命值
 * @param foodLevel    hunger bar value / 饥饿值
 * @param role         identity at capture, restored so a mid-Moment re-weave is undone / 记录时的身份，用于撤销时刻中的重织
 */
public record PlayerStatsBeforeRefugee(Vec3d pos, int money, List<ItemStack> inventory, float yaw, float pitch,
                                       boolean isAlive, float mood, int shieldAmount, float health, int foodLevel,
                                       Role role) {

    /** Capture one living player. / 拍摄一名存活玩家的状态。 */
    public static PlayerStatsBeforeRefugee saveFromPlayer(ServerPlayerEntity player, boolean isAlive) {
        PlayerInventory inventory = player.getInventory();
        List<ItemStack> stacks = new ArrayList<>(inventory.size());
        for (int slot = 0; slot < inventory.size(); slot++) {
            stacks.add(inventory.getStack(slot).copy());
        }
        return new PlayerStatsBeforeRefugee(
                player.getPos(),
                PlayerShopComponent.KEY.get(player).getBalance(),
                stacks,
                player.getYaw(),
                player.getPitch(),
                isAlive,
                PlayerMoodComponent.KEY.get(player).getMood(),
                LoneWalkerService.shieldLayersOf(player),
                player.getHealth(),
                player.getHungerManager().getFoodLevel(),
                GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    /**
     * Put the player back exactly where the snapshot left them. Ported behaviour: clear the inventory and reload the
     * copy, drop any pose the moment gave them, teleport and face the old direction, then restore money, sanity and
     * shield. Revival itself (spectator to adventure) is the caller's job because it also has to clear Wathe's dead
     * list.
     * 把玩家放回快照里的样子：清空并重新载入背包、解除时刻期间获得的姿态、传送并恢复朝向，最后还原金币、理智与护盾。
     * 复活本身（旁观转冒险）由调用方处理，因为还要清 Wathe 的死亡名单。
     */
    public static void loadToPlayer(ServerPlayerEntity player, PlayerStatsBeforeRefugee stats) {
        if (stats == null || !stats.isAlive()) {
            return;
        }
        PlayerInventory inventory = player.getInventory();
        inventory.clear();
        for (int slot = 0; slot < stats.inventory().size() && slot < inventory.size(); slot++) {
            inventory.setStack(slot, stats.inventory().get(slot).copy());
        }
        inventory.markDirty();

        player.stopRiding();
        player.stopFallFlying();
        player.setSwimming(false);
        player.setSneaking(false);
        player.extinguish();

        player.teleport(player.getServerWorld(), stats.pos().x, stats.pos().y, stats.pos().z,
                java.util.Set.of(), stats.yaw(), stats.pitch());
        player.setYaw(stats.yaw());
        player.setPitch(stats.pitch());

        // Identity is part of the round, not just the body: a player re-woven mid-Moment goes back to who they were.
        // 身份属于这一局，不只是身体：时刻中被重织的人要退回原来的身份。
        if (stats.role() != null) {
            GameWorldComponent gameComponent = GameWorldComponent.KEY.get(player.getWorld());
            if (gameComponent.getRole(player) != stats.role()) {
                gameComponent.addRole(player, stats.role());
            }
        }
        PlayerShopComponent.KEY.get(player).setBalance(stats.money());
        PlayerMoodComponent.KEY.get(player).setMood(stats.mood());
        LoneWalkerService.setShieldLayers(player, stats.shieldAmount());
        player.setHealth(Math.max(1.0F, Math.min(player.getMaxHealth(), stats.health())));
        player.getHungerManager().setFoodLevel(stats.foodLevel());
    }
}
