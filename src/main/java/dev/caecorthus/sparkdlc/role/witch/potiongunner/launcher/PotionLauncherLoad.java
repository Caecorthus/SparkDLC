package dev.caecorthus.sparkdlc.role.witch.potiongunner.launcher;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionGunnerInventoryRules;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionShellType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * The single loaded shell, stored as a stable key in the launcher's CUSTOM_DATA so it survives sync and reloads.
 * Reading never trusts an unknown key: it reads as empty.
 * 唯一的已装填炮弹，以稳定 key 存在炮筒的 CUSTOM_DATA 中，随同步与重载保留。读取时未知 key 一律视为未装填。
 */
public final class PotionLauncherLoad {
    /** Stable NBT key; do not rename. / 稳定的 NBT 键名，不得改名。 */
    public static final String LOADED_SHELL_KEY = "LoadedShell";

    private PotionLauncherLoad() {
    }

    public static Optional<PotionShellType> loaded(ItemStack launcher) {
        NbtComponent customData = launcher.get(DataComponentTypes.CUSTOM_DATA);
        if (customData == null) {
            return Optional.empty();
        }
        NbtCompound nbt = customData.copyNbt();
        return nbt.contains(LOADED_SHELL_KEY) ? PotionShellType.byKey(nbt.getString(LOADED_SHELL_KEY)) : Optional.empty();
    }

    public static boolean isLoaded(ItemStack launcher) {
        return loaded(launcher).isPresent();
    }

    /**
     * Only a TR actually spent from the opening stock stays spent on rewind. Count before the blast can strip a
     * dead shooter; purchases during the Moment roll back with the wallet and must not cost an extra spare.
     * 回溯只扣除开场时已有且确实用掉的 TR 弹。在爆炸可能清空射手背包前计数；时刻内新买的弹随钱包一起回溯，不多扣备用弹。
     */
    public static void spendFiredTr(List<ItemStack> openingInventory, ServerPlayerEntity shooter) {
        int remaining = trCount(shooter.currentScreenHandler.getCursorStack());
        for (int slot = 0; slot < shooter.getInventory().size(); slot++) {
            remaining += trCount(shooter.getInventory().getStack(slot));
        }
        int opening = 0;
        ItemStack spent = ItemStack.EMPTY;
        int selected = shooter.getInventory().selectedSlot;
        for (int slot = 0; slot < openingInventory.size(); slot++) {
            ItemStack stack = openingInventory.get(slot);
            int count = trCount(stack);
            if (count == 0) {
                continue;
            }
            opening += count;
            if (spent.isEmpty() || PotionGunnerInventoryRules.isLauncher(stack)
                    && (slot == selected || !PotionGunnerInventoryRules.isLauncher(spent))) {
                spent = stack;
            }
        }
        if (opening <= remaining) {
            return;
        }
        if (PotionGunnerInventoryRules.isLauncher(spent)) {
            setLoaded(spent, null);
        } else {
            spent.decrement(1);
        }
    }

    private static int trCount(ItemStack stack) {
        if (stack.isOf(SparkDlcItems.trShell())) {
            return stack.getCount();
        }
        return PotionGunnerInventoryRules.isLauncher(stack) && loaded(stack).orElse(null) == PotionShellType.TR ? 1 : 0;
    }

    public static void setLoaded(ItemStack launcher, @Nullable PotionShellType type) {
        NbtComponent customData = launcher.get(DataComponentTypes.CUSTOM_DATA);
        NbtCompound nbt = customData == null ? new NbtCompound() : customData.copyNbt();
        if (type == null) {
            nbt.remove(LOADED_SHELL_KEY);
        } else {
            nbt.putString(LOADED_SHELL_KEY, type.key());
        }
        if (nbt.isEmpty()) {
            launcher.remove(DataComponentTypes.CUSTOM_DATA);
        } else {
            launcher.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
        }
    }
}
