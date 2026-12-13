/*
 * Drink accounting ported from StarRailExpress's MapStatusBarRuntime.onFinishUsingItem,
 * licensed GPL-3.0 by their authors; original: https://github.com/catmoon-train/StarRailExpress
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.potion.Potions;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

/**
 * Initial hand-outs and vanilla drink detection. The initialItems rows of the source settings
 * ({@code "namespace:path;count"}) resolve through the live item registry, so the
 * {@code noellesroles:area_map} the wiring owner registers arrives exactly once per player per
 * round — except the literal area-map row, which keeps its original identity when present and
 * falls back to a pre-filled vanilla map of the play area when the registration is absent.
 * <p>
 * 开局物品发放与原版饮品侦测。源设置的 initialItems 行（"namespace:path;count"）经由实时物品注册表解析，
 * 因此接线方注册的 noellesroles:area_map 会每局每人恰好发放一次——除区域地图行外一切照常；该行在原物品存在时
 * 按原样发放，缺失时回退为一张按游戏区预填充的原版地图。
 * <p>
 * Drinks restore thirst by inventory diff: a potion/milk/honey slot becoming a glass bottle (or
 * empty) in one tick is one drink — water potions count as a full bottle of water, everything
 * else as a generic drink, mirroring the original amounts. 饮品通过库存差分结算口渴：一瓶药水/奶/蜜
 * 在一 tick 内变成玻璃瓶（或消失）记为一次饮用——水状药水记作整瓶水，其余记作普通饮品，量与原版一致。
 */
final class SceneItems {
    private static final String AREA_MAP = "noellesroles:area_map";

    private final ServerWorld world;
    private final List<ItemStack> grants = new ArrayList<>();
    private final Map<UUID, ItemStack[]> snapshots = new HashMap<>();
    private final Map<UUID, Boolean> granted = new HashMap<>();
    private final int mapCenterX;
    private final int mapCenterZ;
    private boolean drinksActive;

    SceneItems(ServerWorld world, NbtCompound settings, double centerX, double centerZ) {
        this.world = world;
        this.mapCenterX = (int) centerX;
        this.mapCenterZ = (int) centerZ;
        NbtCompound source = settings;
        net.minecraft.nbt.NbtList list = source.getList("initialItems", NbtElement.STRING_TYPE);
        for (int i = 0; i < list.size(); i++) {
            ItemStack stack = parseRow(list.getString(i));
            if (stack != null && !stack.isEmpty()) grants.add(stack);
        }
    }

    private ItemStack parseRow(String row) {
        String[] parts = row.split(";");
        Identifier id = Identifier.tryParse(parts[0].trim());
        if (id == null) return null;
        int count = 1;
        if (parts.length > 1) {
            try {
                count = Math.max(1, Math.min(64, Integer.parseInt(parts[1].trim())));
            } catch (NumberFormatException ignored) { }
        }
        Item item = Registries.ITEM.getOrEmpty(id).orElse(null);
        if (item != null) {
            return new ItemStack(item, count);
        }
        if (AREA_MAP.equals(id.toString())) {
            // The original area map is absent: hand out the server-native vanilla substitute.
            // 原区域地图缺失：发放服务器原生的原版替代品。
            return net.minecraft.item.FilledMapItem.createMap(world, mapCenterX, mapCenterZ, (byte) 1, true, true);
        }
        return null;
    }

    void setDrinkAccounting(boolean active) {
        this.drinksActive = active;
    }

    void tick(List<ServerPlayerEntity> players, SceneBars bars) {
        for (ServerPlayerEntity player : players) {
            if (!grants.isEmpty() && !granted.getOrDefault(player.getUuid(), false)) {
                granted.put(player.getUuid(), true);
                for (ItemStack grant : grants) {
                    player.getInventory().offerOrDrop(grant.copy());
                }
            }
            if (drinksActive) diffDrinks(player, bars);
        }
    }

    private void diffDrinks(ServerPlayerEntity player, SceneBars bars) {
        var inventory = player.getInventory();
        ItemStack[] previous = snapshots.computeIfAbsent(player.getUuid(), id -> new ItemStack[inventory.size()]);
        int waterGone = 0;
        int otherGone = 0;
        int appeared = 0;
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack before = previous[slot];
            ItemStack now = inventory.getStack(slot);
            if (before != null && !before.isEmpty() && consumed(before, now)) {
                if (isWaterPotion(before)) waterGone += before.getCount();
                else otherGone += before.getCount();
            } else if (isDrink(now) && (before == null || before.isEmpty() || !isDrink(before))) {
                // A drink appearing in a slot that held none is stock moving in, not drinking.
                // 空槽出现饮品是搬入库存，不是饮用。
                appeared += now.getCount();
            }
            // Only drink slots need a snapshot copy; anything else can never retroactively count.
            // 只有饮品格需要快照副本；其余槽位永远不可能追溯计入。
            previous[slot] = isDrink(now) ? now.copy() : ItemStack.EMPTY;
        }
        // Inventory shuffling both removes and adds drinks in one tick; only the net disappearance
        // is a real drink, so bottle juggling inside the inventory can never feed anyone.
        // 库存整理在同一 tick 内既减少又增加饮品；只有净减少算真实饮用，纯搬运永远无法补水。
        int net = waterGone + otherGone - appeared;
        if (net <= 0) return;
        int water = Math.min(waterGone, net);
        int other = Math.min(otherGone, net - water);
        for (int i = 0; i < water; i++) bars.drinkWater(player);
        for (int i = 0; i < other; i++) bars.drinkOther(player);
    }

    private static boolean consumed(ItemStack before, ItemStack now) {
        if (!isDrink(before)) return false;
        if (now.isEmpty()) return true;
        if (now.isOf(Items.GLASS_BOTTLE) && (before.isOf(Items.POTION) || before.isOf(Items.HONEY_BOTTLE))) return true;
        if (now.isOf(Items.BUCKET) && before.isOf(Items.MILK_BUCKET)) return true;
        return !ItemStack.areItemsEqual(before, now);
    }

    private static boolean isDrink(ItemStack stack) {
        return stack.isOf(Items.POTION) || stack.isOf(Items.MILK_BUCKET) || stack.isOf(Items.HONEY_BOTTLE);
    }

    static boolean isWaterPotion(ItemStack stack) {
        if (!stack.isOf(Items.POTION)) return false;
        PotionContentsComponent contents = stack.get(DataComponentTypes.POTION_CONTENTS);
        return contents != null && contents.matches(Potions.WATER);
    }

    void close() {
        snapshots.clear();
        granted.clear();
    }
}
