package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.caecorthus.sparkdlc.compat.tacz.TaczGuns;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorPiece;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GearItem;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunChoice;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryRows;
import dev.doctor4t.wathe.util.ShopEntry;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Hands an Operator their loadout and takes it back, and the two refills of the Operator shop. Server only. Guns are
 * built by {@link TaczGuns} from the ids of the loadout, never from a stack a client sent, and carry their reserve as
 * TACZ dummy ammo, so ammunition takes no inventory slot. Armor pieces are copies of the stacks the administrator
 * uploaded into the set.
 * 向干员发放并收回其配装，以及干员商店的两项补充。仅服务端。枪械由 {@link TaczGuns} 依据配装中的 id 生成，从不使用客户端发来的物品堆；
 * 备弹以 TACZ 虚拟弹药的形式携带，因此弹药不占物品栏位。护甲部件是管理员上传到护甲套中的物品堆的副本。
 */
public final class TeamFightKit {
    private static final ArmorPiece[] PIECES = ArmorPiece.values();

    private TeamFightKit() {
    }

    /** Gives {@code loadout} on top of what the player holds. / 在玩家现有物品之上发放 {@code loadout}。 */
    public static void give(ServerPlayerEntity player, Loadout loadout, List<ArmorSet> armorSets) {
        loadout.primary().ifPresent(gun -> put(player, gun(player, gun)));
        loadout.secondary().ifPresent(gun -> put(player, gun(player, gun)));
        for (GearItem item : GearItem.values()) {
            int count = loadout.count(item);
            if (count > 0) {
                put(player, gear(item, count));
            }
        }
        ArmorSet set = TeamFightLoadouts.find(armorSets, loadout.armorSet());
        if (set != null) {
            for (ArmorPiece piece : PIECES) {
                // A place the set leaves empty keeps what the player wears there. / 护甲套留空的位置保留玩家原本穿戴的物品。
                ItemStack stack = set.piece(piece);
                if (!stack.isEmpty()) {
                    wear(player, piece, stack);
                }
            }
        }
    }

    /**
     * Takes back everything {@link #give} can hand out, whatever loadout it came from: every TACZ gun, every
     * {@link GearItem}, the four armor slots and the headset. The tablet and bought medical items stay.
     * 收回 {@link #give} 可能发放的一切，无论出自哪份配装：所有 TACZ 枪械、所有 {@link GearItem}、四个护甲槽与耳机。平板与购买的医疗
     * 物品保留。
     */
    public static void strip(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (!stack.isEmpty() && (TaczGuns.isGun(stack) || isGear(stack.getItem()))) {
                inventory.setStack(slot, ItemStack.EMPTY);
            }
        }
        for (ArmorPiece piece : PIECES) {
            wear(player, piece, ItemStack.EMPTY);
        }
    }

    /**
     * The shop's "refill all weapon ammunition": every gun the player carries gets a full magazine and its type's
     * full reserve. False when that changed nothing: the player carries no gun ({@link #carriesGun}) or every gun was
     * already full.
     * 商店的“补充所有武器弹药”：玩家携带的每把枪都装满弹匣并恢复其类型的全额备弹。没有带来任何变化时返回 false：玩家没有枪
     * （{@link #carriesGun}），或每把枪本来就是满的。
     */
    public static boolean refillAmmo(ServerPlayerEntity player) {
        boolean any = false;
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            TaczGuns.Gun gun = stack.isEmpty() ? null : TaczGuns.gunOf(stack);
            if (gun != null) {
                // TACZ keeps a gun's rounds in its custom data; a copy before and after says whether it was full.
                // TACZ 把枪的弹药存在自定义数据里；补充前后各取一份副本即可得知它原本是否已满。
                NbtCompound before = data(stack);
                TaczGuns.refill(stack, TeamFightRules.reserveFor(typeOf(gun), gun.magazine()));
                any |= !before.equals(data(stack));
            }
        }
        return any;
    }

    /** Whether the player carries a TACZ gun. / 玩家是否携带 TACZ 枪械。 */
    public static boolean carriesGun(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (!stack.isEmpty() && TaczGuns.isGun(stack)) {
                return true;
            }
        }
        return false;
    }

    private static NbtCompound data(ItemStack stack) {
        return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
    }

    /**
     * The shop's "refill own armor": every piece of the player's armor set is worn again at full durability, a broken
     * or missing one replaced. False when that changed nothing: the loadout has no armor set, the set no piece, or
     * every piece is worn undamaged.
     * 商店的“补充自身护甲”：玩家护甲套的每个部件都恢复为满耐久并重新穿上，损毁或缺失的部件会补发。没有带来任何变化时返回 false：
     * 配装没有护甲套、护甲套没有任何部件，或每个部件都完好地穿在身上。
     */
    public static boolean refillArmor(ServerPlayerEntity player, Loadout loadout, List<ArmorSet> armorSets) {
        ArmorSet set = TeamFightLoadouts.find(armorSets, loadout.armorSet());
        if (set == null) {
            return false;
        }
        boolean any = false;
        for (ArmorPiece piece : PIECES) {
            ItemStack fresh = set.piece(piece);
            // The headset has no durability and nothing breaks it; only the armor is refilled.
            // 耳机没有耐久，也不会损坏；只补充护甲。
            if (!fresh.isEmpty() && piece.slot() != null
                    && !ItemStack.areEqual(player.getEquippedStack(piece.slot()), fresh)) {
                wear(player, piece, fresh);
                any = true;
            }
        }
        return any;
    }

    private static ItemStack gun(ServerPlayerEntity player, GunChoice choice) {
        ItemStack stack = TaczGuns.gunStack(choice.gunId(), choice.attachmentsByName(), player.getRegistryManager());
        TaczGuns.Gun gun = stack.isEmpty() ? null : TaczGuns.gunOf(stack);
        if (gun != null) {
            TaczGuns.refill(stack, TeamFightRules.reserveFor(typeOf(gun), gun.magazine()));
        }
        return stack;
    }

    private static String typeOf(TaczGuns.Gun gun) {
        return gun.type().toLowerCase(java.util.Locale.ROOT);
    }

    private static boolean isGear(Item item) {
        for (GearItem gear : GearItem.values()) {
            if (gear.item() == item) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@code count} of a gear item as one stack. An item that normally does not stack that far (the M67 is a stack of
     * one) gets the stack size as a component of this stack, so the consumables of a kit take one slot each.
     * 把 {@code count} 个道具做成一个物品堆。平时堆不到这个数量的物品（M67 的堆叠上限为一）会在这个物品堆上以组件声明堆叠上限，
     * 这样一套装备里的每种消耗品只占一个栏位。
     */
    private static ItemStack gear(GearItem item, int count) {
        ItemStack stack = new ItemStack(item.item());
        if (count > stack.getMaxCount()) {
            stack.set(DataComponentTypes.MAX_STACK_SIZE, count);
        }
        stack.setCount(count);
        return stack;
    }

    private static void wear(ServerPlayerEntity player, ArmorPiece piece, ItemStack stack) {
        @Nullable EquipmentSlot slot = piece.slot();
        if (slot == null) {
            HeadsetSlots.set(player, stack);
        } else {
            player.equipStack(slot, stack);
        }
    }

    /**
     * Into the first empty hotbar slot, else the first empty slot of the second row Wathe's limited inventory shows
     * (27-35), else anywhere, else dropped at the player's feet. Not through {@code LimitedInventoryDelivery}, whose
     * second-row half waits for the round's HUD state: the kit is handed out while the round is still starting.
     * 放进第一个空快捷栏位；否则放进 Wathe 受限物品栏显示的第二行（27-35）第一个空位；再否则任意空位；最后丢在玩家脚下。不经过
     * {@code LimitedInventoryDelivery}，因为其第二行部分依赖对局的 HUD 状态，而装备是在对局仍处于开局阶段时发放的。
     */
    private static void put(ServerPlayerEntity player, ItemStack stack) {
        if (stack.isEmpty() || ShopEntry.insertStackInFreeSlot(player, stack)) {
            return;
        }
        PlayerInventory inventory = player.getInventory();
        int slot = LimitedInventoryRows.firstEmptySecondRowSlot(index -> inventory.getStack(index).isEmpty());
        if (slot >= 0) {
            inventory.setStack(slot, stack);
        } else if (!inventory.insertStack(stack)) {
            player.dropItem(stack, false);
        }
    }
}
