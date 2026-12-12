package dev.caecorthus.sparkdlc.role.civilian.junker;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.component.WraithRoundComponent;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.Component;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server-only, never synced, per-world ledger of the 拾荒者's corpse loot: where a corpse's items come from, which
 * corpses were already searched, and removals still owed by offline owners. Nothing client-side reads it, so syncing
 * it would only leak that a ragpicker exists and which bodies were searched.
 * <p>An online spectator yields their live inventory. For offline owners the end-of-tick snapshot is a fallback,
 * with matching removals on rejoin. When someone becomes a Wraith, the same snapshot instead owns the original
 * stacks outright. The Wraith's new inventory is never read or charged, including on disconnect and reconnect.
 * 仅服务端的尸体记录。在线旁观者直接转交物品，离线时使用刻末快照，重连时扣除取走的物品。
 * 转为冤魂时，原物品已经移入尸体记录，后续搜刮、断线、重连都不再读写冤魂的新背包。
 */
public final class JunkerLootWorldComponent implements Component {
    public static final ComponentKey<JunkerLootWorldComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("ragpicker_loot"),
            JunkerLootWorldComponent.class
    );

    private final World world;
    private final Map<UUID, List<ItemStack>> snapshots = new HashMap<>();
    private final Set<UUID> searched = new HashSet<>();
    /** Stacks taken from an offline owner's snapshot, owed by their saved inventory. / 从离线主人快照取走、其存档背包尚欠的物品。 */
    private final Map<UUID, List<ItemStack>> pendingRemovals = new HashMap<>();

    public JunkerLootWorldComponent(World world) {
        this.world = world;
    }

    /** Server only: the deferred death snapshot (end of the death's server tick). / 仅服务端：延后的死亡快照（死亡所在刻末尾）。 */
    public void recordDeath(ServerPlayerEntity victim) {
        // Conversion may already have moved the stacks this tick. / 本刻转化可能已经移走了原物品。
        if (converted(victim.getUuid())) return;
        snapshots.put(victim.getUuid(), copyLootable(victim.getInventory()));
        searched.remove(victim.getUuid());
    }

    /** After death drops and kit removal, immediately before conversion clears the inventory.
     * 死亡掉落与专属道具清理完毕，转化清包之前，将可搜刮的物品移交尸体。 */
    public void detachWraithLoot(ServerPlayerEntity victim) {
        UUID uuid = victim.getUuid();
        PlayerInventory inventory = victim.getInventory();
        List<ItemStack> loot = new ArrayList<>();
        for (int slot : lootSlots(inventory)) {
            loot.add(inventory.removeStack(slot));
        }
        snapshots.put(uuid, loot);
        searched.remove(uuid);
        pendingRemovals.remove(uuid);
    }

    /** Refresh the offline fallback only for a normal spectator. / 仅普通旁观者下线时重拍快照。 */
    public void refreshSnapshot(ServerPlayerEntity owner) {
        UUID uuid = owner.getUuid();
        if (converted(uuid) || !snapshots.containsKey(uuid)) {
            return;
        }
        if (yieldsLoot(uuid, owner)) {
            snapshots.put(uuid, copyLootable(owner.getInventory()));
        } else {
            snapshots.remove(uuid);
        }
    }

    /**
     * Server only: an owner who joins again loses the stacks taken from their snapshot while they were away, one equal
     * stack (item and components) per entry, wherever it now sits in main or off hand.
     * 仅服务端：重新进入的主人失去其离线期间从快照中取走的物品，每项移除一组物品与组件都相同的堆叠，不论它现在在主背包还是副手。
     */
    public void applyPendingRemovals(ServerPlayerEntity owner) {
        List<ItemStack> owed = pendingRemovals.remove(owner.getUuid());
        if (owed == null || owed.isEmpty() || converted(owner.getUuid())) {
            return;
        }
        PlayerInventory inventory = owner.getInventory();
        boolean changed = false;
        for (ItemStack stack : owed) {
            for (int slot : lootSlots(inventory)) {
                if (ItemStack.areItemsAndComponentsEqual(inventory.getStack(slot), stack)) {
                    inventory.removeStack(slot);
                    changed = true;
                    break;
                }
            }
        }
        if (changed) {
            inventory.markDirty();
        }
    }

    /**
     * Server only: whether the corpse of {@code ownerUuid} still has anything to take, from the same source
     * {@link #takeLoot} uses.
     * 仅服务端：该尸体是否还有东西可拿，来源与 {@link #takeLoot} 相同。
     */
    public boolean hasLoot(UUID ownerUuid) {
        ServerPlayerEntity owner = inventoryOwner(ownerUuid);
        if (!yieldsLoot(ownerUuid, owner)) {
            return false;
        }
        if (owner != null) {
            return !lootSlots(owner.getInventory()).isEmpty();
        }
        List<ItemStack> loot = snapshots.get(ownerUuid);
        return loot != null && !loot.isEmpty();
    }

    /**
     * Transfer one random whole stack from the same source as {@link #listLoot}.
     * 从与 {@link #listLoot} 相同的来源随机转移一整组物品。
     */
    public ItemStack takeLoot(UUID ownerUuid, Random random) {
        ServerPlayerEntity owner = inventoryOwner(ownerUuid);
        if (!yieldsLoot(ownerUuid, owner)) {
            return ItemStack.EMPTY;
        }
        if (owner != null) {
            PlayerInventory inventory = owner.getInventory();
            List<Integer> slots = lootSlots(inventory);
            if (slots.isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = inventory.removeStack(slots.get(random.nextInt(slots.size())));
            // The owner's screen handler resends the emptied slot. / 主人的界面处理器会重发被清空的槽位。
            inventory.markDirty();
            return taken;
        }
        List<ItemStack> loot = snapshots.get(ownerUuid);
        if (loot == null || loot.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return takeStored(ownerUuid, loot, random.nextInt(loot.size()));
    }

    /**
     * Server only: copies of everything {@link #takeLoot} could return for this corpse, in a stable order (empty when
     * the owner is not lootable). The Dissection Bag shows this list.
     * 仅服务端：该尸体上 {@link #takeLoot} 可能给出的全部物品的副本，顺序稳定（主人不可搜刮时为空）。解剖袋展示这份列表。
     */
    public List<ItemStack> listLoot(UUID ownerUuid) {
        ServerPlayerEntity owner = inventoryOwner(ownerUuid);
        if (!yieldsLoot(ownerUuid, owner)) {
            return List.of();
        }
        if (owner != null) {
            return copyLootable(owner.getInventory());
        }
        List<ItemStack> loot = snapshots.get(ownerUuid);
        List<ItemStack> copies = new ArrayList<>();
        if (loot != null) {
            for (ItemStack stack : loot) {
                copies.add(stack.copy());
            }
        }
        return copies;
    }

    /**
     * Server only: like {@link #takeLoot}, but takes the first stack equal to {@code wanted} (item, components and
     * count) instead of a random one; empty when the corpse no longer holds such a stack.
     * 仅服务端：与 {@link #takeLoot} 相同，但取走第一组与 {@code wanted} 相同（物品、组件与数量）的物品而不是随机一组；
     * 尸体上已没有这样一组物品时返回空。
     */
    public ItemStack takeLoot(UUID ownerUuid, ItemStack wanted) {
        ServerPlayerEntity owner = inventoryOwner(ownerUuid);
        if (wanted.isEmpty() || !yieldsLoot(ownerUuid, owner)) {
            return ItemStack.EMPTY;
        }
        if (owner != null) {
            PlayerInventory inventory = owner.getInventory();
            for (int slot : lootSlots(inventory)) {
                if (ItemStack.areEqual(inventory.getStack(slot), wanted)) {
                    ItemStack taken = inventory.removeStack(slot);
                    inventory.markDirty();
                    return taken;
                }
            }
            return ItemStack.EMPTY;
        }
        List<ItemStack> loot = snapshots.get(ownerUuid);
        if (loot == null) {
            return ItemStack.EMPTY;
        }
        for (int i = 0; i < loot.size(); i++) {
            if (ItemStack.areEqual(loot.get(i), wanted)) {
                return takeStored(ownerUuid, loot, i);
            }
        }
        return ItemStack.EMPTY;
    }

    public boolean wasSearched(UUID deadPlayerUuid) {
        return searched.contains(deadPlayerUuid);
    }

    public void markSearched(UUID deadPlayerUuid) {
        searched.add(deadPlayerUuid);
    }

    /** Round initialization. / 回合初始化。 */
    public void reset() {
        snapshots.clear();
        searched.clear();
        pendingRemovals.clear();
    }

    private boolean yieldsLoot(UUID ownerUuid, @Nullable ServerPlayerEntity owner) {
        return JunkerSearchRules.ownerYieldsLoot(
                GameWorldComponent.KEY.get(world).isPlayerDead(ownerUuid),
                converted(ownerUuid),
                owner != null,
                owner != null && owner.isSpectator(),
                owner != null && WraithStateService.isActive(owner));
    }

    private boolean converted(UUID ownerUuid) {
        return WraithRoundComponent.KEY.get(world).hasConverted(ownerUuid);
    }

    // Both search methods consume the very same stored stacks. Only an offline spectator owes a removal.
    // 两种搜刮共用同一份物品，只有离线旁观者需要在重连时扣除。
    private ItemStack takeStored(UUID ownerUuid, List<ItemStack> loot, int index) {
        ItemStack taken = loot.remove(index);
        if (!converted(ownerUuid)) {
            pendingRemovals.computeIfAbsent(ownerUuid, uuid -> new ArrayList<>()).add(taken.copy());
        }
        return taken;
    }

    @Nullable
    private ServerPlayerEntity inventoryOwner(UUID ownerUuid) {
        if (converted(ownerUuid)) return null;
        return world instanceof ServerWorld serverWorld
                ? serverWorld.getServer().getPlayerManager().getPlayer(ownerUuid)
                : null;
    }

    /**
     * Non-empty main and off-hand slots, without the stacks {@link JunkerLoot#isUseless} names; armour is never loot.
     * The live inventory, the offline snapshot and the owed removals all read this one list.
     * 非空的主背包与副手槽位，不含 {@link JunkerLoot#isUseless} 点名的物品；盔甲永远不是战利品。实时背包、离线快照与
     * 待移除项都读这同一份列表。
     */
    private static List<Integer> lootSlots(PlayerInventory inventory) {
        List<Integer> slots = new ArrayList<>();
        for (int slot = 0; slot < inventory.main.size(); slot++) {
            if (!inventory.main.get(slot).isEmpty() && !JunkerLoot.isUseless(inventory.main.get(slot))) {
                slots.add(slot);
            }
        }
        if (!inventory.offHand.get(0).isEmpty() && !JunkerLoot.isUseless(inventory.offHand.get(0))) {
            slots.add(PlayerInventory.OFF_HAND_SLOT);
        }
        return slots;
    }

    private static List<ItemStack> copyLootable(PlayerInventory inventory) {
        List<ItemStack> loot = new ArrayList<>();
        for (int slot : lootSlots(inventory)) {
            loot.add(inventory.getStack(slot).copy());
        }
        return loot;
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        readStacks(tag.getCompound("snapshots"), lookup, snapshots);
        readStacks(tag.getCompound("pendingRemovals"), lookup, pendingRemovals);
        searched.clear();
        NbtList list = tag.getList("searched", NbtElement.STRING_TYPE);
        for (int i = 0; i < list.size(); i++) {
            try {
                searched.add(UUID.fromString(list.getString(i)));
            } catch (IllegalArgumentException ignored) {
                // Skip a malformed entry rather than dropping the whole ledger. / 跳过损坏的项，不因此丢掉整本记录。
            }
        }
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup lookup) {
        tag.put("snapshots", writeStacks(snapshots, lookup));
        tag.put("pendingRemovals", writeStacks(pendingRemovals, lookup));
        NbtList list = new NbtList();
        for (UUID uuid : searched) {
            list.add(NbtString.of(uuid.toString()));
        }
        tag.put("searched", list);
    }

    private static void readStacks(NbtCompound all, RegistryWrapper.WrapperLookup lookup,
                                   Map<UUID, List<ItemStack>> into) {
        into.clear();
        for (String key : all.getKeys()) {
            try {
                UUID uuid = UUID.fromString(key);
                NbtList list = all.getList(key, NbtElement.COMPOUND_TYPE);
                List<ItemStack> stacks = new ArrayList<>();
                for (int i = 0; i < list.size(); i++) {
                    ItemStack stack = ItemStack.fromNbt(lookup, list.getCompound(i)).orElse(ItemStack.EMPTY);
                    if (!stack.isEmpty()) {
                        stacks.add(stack);
                    }
                }
                into.put(uuid, stacks);
            } catch (IllegalArgumentException ignored) {
                // Skip a malformed key rather than dropping the whole ledger. / 跳过损坏的键，不因此丢掉整本记录。
            }
        }
    }

    private static NbtCompound writeStacks(Map<UUID, List<ItemStack>> stacks, RegistryWrapper.WrapperLookup lookup) {
        NbtCompound all = new NbtCompound();
        stacks.forEach((uuid, list) -> {
            NbtList encoded = new NbtList();
            for (ItemStack stack : list) {
                encoded.add(stack.encodeAllowEmpty(lookup));
            }
            all.put(uuid.toString(), encoded);
        });
        return all;
    }
}
