package dev.caecorthus.sparkdlc.cooldown;

import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownSlot;
import dev.caecorthus.sparkdlc.cooldown.api.ItemCooldownNominalProvider;
import dev.caecorthus.sparkdlc.cooldown.api.RoleSkillCooldownStore;
import dev.caecorthus.sparkdlc.mixin.cooldown.ItemCooldownEntryAccessor;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.collection.DefaultedList;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Predicate;

/**
 * Runtime behind {@code api/cooldown/ForcedCooldowns}. Registration may happen from any thread during mod
 * initialization. Every method that takes a player is server-side only and throws {@link IllegalStateException}
 * when the player's server is missing or the caller is not on that server's thread; a {@code null} player, slot or
 * kind throws {@link NullPointerException}. Slots list role-skill stores (registration order) before carried items
 * (main inventory, offhand, armor). Writes are monotonic and re-validate the live state: a ROLE_SKILL write
 * re-checks {@code appliesTo && mayForce}; an ITEM write re-checks the exemption and that the item is still carried,
 * and records its forced part on the live vanilla entry ({@link ForcedItemLedger}) for {@code clearItemKeepingForced}.
 * {@code ForcedCooldowns} 的运行时实现。注册可在模组初始化期间于任意线程进行。所有接收玩家的方法仅限服务端：
 * 玩家无服务器或调用方不在该服务器线程时抛出 {@link IllegalStateException}；玩家、slot 或类别为 null 时抛出 NPE。
 * slots 先列职业技能存储（注册顺序），再列携带物品（主背包、副手、盔甲）。写入单调且会重新校验实时状态：职业技能写入
 * 重新检查 appliesTo 与 mayForce；物品写入重新检查豁免以及玩家是否仍携带该物品，并在实时原版条目上记录强制部分
 * （{@link ForcedItemLedger}），供 {@code clearItemKeepingForced} 使用。
 */
public final class ForcedCooldownRegistry {
    private static final IsolatedFailures FAILURES = new IsolatedFailures();
    private static final RoleSkillStoreRegistry ROLE_SKILLS = new RoleSkillStoreRegistry(FAILURES);
    // Lambdas keep Registries and Wathe GameConstants lazy until the first lookup.
    // 使用 lambda，使 Registries 与 Wathe GameConstants 直到首次查找时才加载。
    private static final ItemCooldownCatalog<Item> ITEMS = new ItemCooldownCatalog<>(
            item -> Registries.ITEM.getId(item),
            item -> GameConstants.ITEM_COOLDOWNS.get(item),
            FAILURES
    );
    private static final ForcedItemLedger FORCED_ITEMS = new ForcedItemLedger();

    private ForcedCooldownRegistry() {
    }

    public static void registerRoleSkillStore(RoleSkillCooldownStore store) {
        ROLE_SKILLS.register(store);
    }

    public static void registerItemNominalProvider(ItemCooldownNominalProvider provider) {
        Objects.requireNonNull(provider, "provider");
        ITEMS.registerProvider(provider::nominalTicks);
    }

    public static void registerItemExemption(Predicate<Item> exemption) {
        ITEMS.registerExemption(exemption);
    }

    public static List<CooldownSlot> slots(ServerPlayerEntity player) {
        return Collections.unmodifiableList(collect(requireServerThread(player), null));
    }

    public static List<CooldownSlot> slots(ServerPlayerEntity player, CooldownKind kind) {
        Objects.requireNonNull(kind, "kind");
        return Collections.unmodifiableList(collect(requireServerThread(player), kind));
    }

    public static boolean raise(ServerPlayerEntity player, CooldownSlot slot, int ticks) {
        return write(requireServerThread(player), Objects.requireNonNull(slot, "slot"), ticks, false);
    }

    public static boolean extend(ServerPlayerEntity player, CooldownSlot slot, int ticks) {
        return write(requireServerThread(player), Objects.requireNonNull(slot, "slot"), ticks, true);
    }

    /** {@code kind == null} means every kind. / kind 为 null 表示全部类别。 */
    public static int raiseAll(ServerPlayerEntity player, CooldownKind kind, int ticks) {
        requireServerThread(player);
        int written = 0;
        for (CooldownSlot slot : collect(player, kind)) {
            if (write(player, slot, ticks, false)) {
                written++;
            }
        }
        return written;
    }

    public static OptionalInt itemNominalTicks(Item item) {
        return ITEMS.nominalTicks(item);
    }

    public static int itemRemainingTicks(ServerPlayerEntity player, Item item) {
        requireServerThread(player);
        return item == null ? 0 : ExactItemCooldowns.remainingTicks(player.getItemCooldownManager(), item);
    }

    private static List<CooldownSlot> collect(ServerPlayerEntity player, CooldownKind kind) {
        List<CooldownSlot> slots = new ArrayList<>();
        if (kind == null || kind == CooldownKind.ROLE_SKILL) {
            slots.addAll(ROLE_SKILLS.slots(player));
        }
        if (kind == null || kind == CooldownKind.ITEM) {
            for (Item item : carriedItems(player)) {
                slots.add(new CooldownSlot(
                        CooldownKind.ITEM,
                        Registries.ITEM.getId(item),
                        ExactItemCooldowns.remainingTicks(player.getItemCooldownManager(), item),
                        ITEMS.nominalTicks(item)
                ));
            }
        }
        return slots;
    }

    private static boolean write(ServerPlayerEntity player, CooldownSlot slot, int ticks, boolean extend) {
        if (slot.kind() == CooldownKind.ROLE_SKILL) {
            return extend ? ROLE_SKILLS.extend(player, slot.id(), ticks) : ROLE_SKILLS.raise(player, slot.id(), ticks);
        }
        Optional<Item> resolved = Registries.ITEM.getOrEmpty(slot.id());
        if (resolved.isEmpty()) {
            return false;
        }
        Item item = resolved.get();
        // The slot is only a snapshot: exemptions and possession are re-checked against the live player.
        // slot 只是快照：豁免与持有状态需对照实时玩家重新检查。
        if (ITEMS.isExempt(item) || !carries(player, item) || ticks <= 0) {
            return false;
        }
        // Record the forced part on the live entry for clearItemKeepingForced: a raise is a floor from now (recorded
        // even when a longer natural cooldown covers it), an extend is appended after the `current` ticks.
        // 在实时条目上记录强制部分，供 clearItemKeepingForced 使用：raise 是自此刻起的下限（即使更长的自然冷却已覆盖
        // 也会记录），extend 追加在原有 `current` tick 之后。
        return extend ? extendItem(player, item, ticks) : installFloor(player, item, ticks) == FloorResult.WRITTEN;
    }

    // A covered floor counts as restored after remove, but not as a write for raise or raiseAll.
    // 已被覆盖的下限在 remove 后算恢复成功，但不计入 raise 或 raiseAll 的写入次数。
    private enum FloorResult {
        WRITTEN, COVERED, FAILED
    }

    private static FloorResult installFloor(ServerPlayerEntity player, Item item, int ticks) {
        ItemCooldownManager manager = player.getItemCooldownManager();
        int current = ExactItemCooldowns.remainingTicks(manager, item);
        OptionalInt target = ForcedCooldownRules.raiseTarget(current, ticks);
        if (target.isPresent() && !ExactItemCooldowns.overwriteInPlace(player, item, target.getAsInt())) {
            return FloorResult.FAILED;
        }
        ItemCooldownEntryAccessor entry = ExactItemCooldowns.liveEntry(manager, item);
        if (entry == null) {
            return FloorResult.FAILED;
        }
        FORCED_ITEMS.raised(entry, ExactItemCooldowns.tick(manager), ticks);
        return target.isPresent() ? FloorResult.WRITTEN : FloorResult.COVERED;
    }

    private static boolean extendItem(ServerPlayerEntity player, Item item, int ticks) {
        ItemCooldownManager manager = player.getItemCooldownManager();
        int current = ExactItemCooldowns.remainingTicks(manager, item);
        OptionalInt target = ForcedCooldownRules.extendTarget(current, ticks);
        if (target.isEmpty() || !ExactItemCooldowns.overwriteInPlace(player, item, target.getAsInt())) {
            return false;
        }
        ItemCooldownEntryAccessor entry = ExactItemCooldowns.liveEntry(manager, item);
        if (entry != null) {
            FORCED_ITEMS.extended(entry, current, ticks);
        }
        return true;
    }

    /**
     * Plain {@code remove} (owner remove hooks run and release their own timers), then the forced part that was still
     * covering the item is installed again exactly, never shortening a cooldown a hook just set.
     * 先普通 {@code remove}（所属功能的 remove 钩子照常运行并释放自有计时），再精确重装仍覆盖该物品的强制部分；
     * 绝不缩短钩子刚设置的冷却。
     */
    public static int clearItemKeepingForced(ServerPlayerEntity player, Item item) {
        requireServerThread(player);
        Objects.requireNonNull(item, "item");
        ItemCooldownManager manager = player.getItemCooldownManager();
        int kept = keptTicks(manager, item);
        manager.remove(item);
        if (kept <= 0) {
            return 0;
        }
        return installFloor(player, item, kept) == FloorResult.FAILED ? 0 : kept;
    }

    /**
     * Rewrites the live entry in place, so the forced record keyed on it stays valid (the target is never below the
     * forced part); a target of 0 is a plain {@link #clearItemKeepingForced}.
     * 原地改写实时条目，以其为键的强制记录仍然有效（目标绝不低于强制部分）；目标为 0 时即普通的 clearItemKeepingForced。
     */
    public static int shortenItemKeepingForced(ServerPlayerEntity player, Item item, int ticks) {
        requireServerThread(player);
        Objects.requireNonNull(item, "item");
        ItemCooldownManager manager = player.getItemCooldownManager();
        int current = ExactItemCooldowns.remainingTicks(manager, item);
        OptionalInt target = ForcedCooldownRules.shortenTarget(current, ticks, keptTicks(manager, item));
        if (target.isEmpty()) {
            return current;
        }
        if (target.getAsInt() <= 0) {
            return clearItemKeepingForced(player, item);
        }
        return ExactItemCooldowns.overwriteInPlace(player, item, target.getAsInt()) ? target.getAsInt() : current;
    }

    private static int keptTicks(ItemCooldownManager manager, Item item) {
        ItemCooldownEntryAccessor entry = ExactItemCooldowns.liveEntry(manager, item);
        return entry == null ? 0 : FORCED_ITEMS.keptTicks(
                entry, entry.sparkdlc$getEndTick(), ExactItemCooldowns.tick(manager));
    }

    private static List<Item> carriedItems(ServerPlayerEntity player) {
        return ForcedCooldownRules.distinctCarriedItems(sections(player.getInventory()), ItemStack::isEmpty,
                ItemStack::getItem, ITEMS::isExempt);
    }

    private static boolean carries(ServerPlayerEntity player, Item item) {
        return ForcedCooldownRules.carries(sections(player.getInventory()), ItemStack::isEmpty, ItemStack::getItem, item);
    }

    // Public slot order: main inventory, then offhand, then armor. / 公开的槽位顺序：主背包、副手、盔甲。
    private static List<DefaultedList<ItemStack>> sections(PlayerInventory inventory) {
        return List.of(inventory.main, inventory.offHand, inventory.armor);
    }

    private static ServerPlayerEntity requireServerThread(ServerPlayerEntity player) {
        Objects.requireNonNull(player, "player");
        MinecraftServer server = player.getServer();
        if (server == null || !server.isOnThread()) {
            throw new IllegalStateException("ForcedCooldowns must be called on the server thread");
        }
        return player;
    }
}
